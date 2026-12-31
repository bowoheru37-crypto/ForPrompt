package com.example.data.runtime

import android.annotation.SuppressLint
import android.content.Context
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject


internal const val MAX_SANDBOX_BRIDGE_RESULT_CHARS = 64 * 1024

/**
 * Bound the untrusted JavaScript-to-native bridge response before JSON parsing or retention.
 * Oversized payloads become a small structured failure rather than consuming UI memory.
 */
internal fun boundSandboxBridgeResult(raw: String): String {
    if (raw.length <= MAX_SANDBOX_BRIDGE_RESULT_CHARS) return raw
    return """{"ok":false,"stdout":"","stderr":"Sandbox result exceeds the 64 KiB bridge response limit.","ms":0}"""
}

/**
 * Pure-Kotlin template definition for quick JavaScript/Node.js sandbox testing inside Codex.
 */
data class JsDebugTemplate(
    val id: String,
    val label: String,
    val code: String,
    val probeExpr: String
)

/**
 * Ephemeral, sandboxed offscreen Chromium WebView runner executing:
 * 1. JavaScript / Node.js-compatible code (with lightweight Node shims: Buffer, path, process,
 *    util, events, assert, os, url, querystring, require) plus quick-debug console & probe eval.
 * 2. Real binary WebAssembly modules via native WebAssembly.instantiate()
 *
 * Security & Low-Entry Safety:
 * - Zero file/content/network access, mixed content disabled, cache disabled.
 * - Bounded log entries/bytes inside JS to protect low-RAM devices (e.g., itel A70).
 * - Clamped async timers (<= 250ms, max 16) and hard 5s timeout with guaranteed destroy().
 */
class JsWasmSandboxRunner(private val appContext: Context) {

    companion object {
        private const val MAX_HTML_CHARS = 512 * 1024
        private const val MAX_WASM_HTML_CHARS = 6 * 1024 * 1024
        internal const val MAX_WASM_BYTES = 4 * 1024 * 1024
        internal const val MAX_NODE_SOURCE_CHARS = 64 * 1024
        internal const val MAX_NODE_STDIN_CHARS = 16 * 1024
        internal const val MAX_NODE_PROBE_CHARS = 4 * 1024
        private const val MAX_LOG_ENTRIES = 250
        private const val MAX_LOG_BYTES = 48_000
        private const val MAX_TIMERS = 16
        private const val MAX_TIMER_MS = 250
        private const val ASYNC_WAIT_CAP_MS = 4_200

        private val SCRIPT_TAG_REGEX = Regex(
            pattern = "<script(\\s[^>]*)?>([\\s\\S]*?)</script>",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        private val SRC_ATTR_REGEX = Regex(
            pattern = "\\bsrc\\s*=",
            options = setOf(RegexOption.IGNORE_CASE)
        )
        private val NON_JS_TYPE_REGEX = Regex(
            pattern = "\\btype\\s*=\\s*[\"']?(application/(?:ld\\+)?json|importmap|text/(?:plain|html|template|css))[\"']?",
            options = setOf(RegexOption.IGNORE_CASE)
        )

        val DEBUG_TEMPLATES: List<JsDebugTemplate> = listOf(
            JsDebugTemplate(
                id = "assert",
                label = "Assert",
                code = """
                    function sum(nums) {
                      return nums.reduce((acc, n) => acc + n, 0);
                    }
                    const assert = require('assert');
                    assert.strictEqual(sum([2, 3, 5]), 10, 'sum mismatch');
                    console.log('sum([2,3,5]) =', sum([2, 3, 5]));
                    console.table([
                      { item: 'alpha', value: 12 },
                      { item: 'beta', value: 28 }
                    ]);
                    module.exports = { sum };
                """.trimIndent(),
                probeExpr = "module.exports.sum([10, 20, 30])"
            ),
            JsDebugTemplate(
                id = "node",
                label = "Node APIs",
                code = """
                    const path = require('path');
                    const qs = require('querystring');
                    const { URL } = require('url');
                    const { EventEmitter } = require('events');

                    const target = new URL('https://example.org/app/run?mode=fast&v=2');
                    console.log('joined:', path.join('/workspace', 'src', 'index.js'));
                    console.log('query:', qs.parse(target.search.slice(1)));
                    console.log('b64:', Buffer.from('forge-ok').toString('base64'));

                    const bus = new EventEmitter();
                    bus.on('ping', (msg) => console.info('event:', msg));
                    bus.emit('ping', 'sandbox ready');
                    module.exports = { host: target.host, mode: target.searchParams.get('mode') };
                """.trimIndent(),
                probeExpr = "module.exports"
            ),
            JsDebugTemplate(
                id = "async",
                label = "Async/Time",
                code = """
                    console.time('task');
                    console.count('step');
                    const delay = (ms, val) => new Promise((res) => setTimeout(() => res(val), ms));
                    return (async () => {
                      const a = await delay(25, 19);
                      console.count('step');
                      const b = await delay(25, 23);
                      console.log('async total:', a + b);
                      console.timeEnd('task');
                      return a + b;
                    })();
                """.trimIndent(),
                probeExpr = ""
            )
        )

        /**
         * Extracts inline executable JavaScript from an HTML document, skipping external
         * `<script src="...">` tags and non-JS data blocks (`application/json`, `importmap`, etc.).
         */
        fun extractInlineScripts(html: String): String {
            val blocks = mutableListOf<String>()
            SCRIPT_TAG_REGEX.findAll(html).forEach { match ->
                val attrs = match.groupValues[1]
                val body = match.groupValues[2].trim()
                if (body.isEmpty()) return@forEach
                if (SRC_ATTR_REGEX.containsMatchIn(attrs)) return@forEach
                if (NON_JS_TYPE_REGEX.containsMatchIn(attrs)) return@forEach
                blocks.add(body)
            }
            return when (blocks.size) {
                0 -> ""
                1 -> blocks.first()
                else -> blocks.mapIndexed { idx, code ->
                    "// --- <script #${idx + 1}> ---\n$code"
                }.joinToString("\n\n")
            }
        }

        internal fun validateJsInputs(code: String, stdin: String, probeExpr: String): Result<Unit> = runCatching {
            require(code.length <= MAX_NODE_SOURCE_CHARS) {
                "Node.js source exceeds the 64 KiB on-device execution limit."
            }
            require(stdin.length <= MAX_NODE_STDIN_CHARS) {
                "Node.js stdin exceeds the 16 KiB on-device execution limit."
            }
            require(probeExpr.length <= MAX_NODE_PROBE_CHARS) {
                "Node.js probe exceeds the 4 KiB on-device execution limit."
            }
        }

        internal fun validateWasmBinary(wasmBytes: ByteArray): Result<Unit> = runCatching {
            require(wasmBytes.size in 8..MAX_WASM_BYTES) {
                "WASM binary must be between 8 bytes and 4 MiB."
            }
            require(wasmBytes.copyOfRange(0, 4).contentEquals(byteArrayOf(0, 0x61, 0x73, 0x6D))) {
                "WASM binary magic header is invalid."
            }
            require(wasmBytes.copyOfRange(4, 8).contentEquals(byteArrayOf(1, 0, 0, 0))) {
                "Unsupported WebAssembly binary version."
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    suspend fun runNodeJs(
        code: String,
        stdin: String = "",
        probeExpr: String = ""
    ): ExecutionResult {
        val inputLimitMessage = validateJsInputs(code, stdin, probeExpr).exceptionOrNull()?.message
        if (inputLimitMessage != null) {
            return ExecutionResult(
                language = RuntimeLanguage.NODE_JS,
                modeUsed = "ON-DEVICE",
                compilerName = "Chromium V8 + Node.js Shims",
                stdout = "",
                stderr = inputLimitMessage,
                exitCode = 1,
                elapsedMs = 0L,
                ok = false
            )
        }
        val encodedCode = Base64.encodeToString(code.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val encodedStdin = Base64.encodeToString(stdin.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val encodedProbe = Base64.encodeToString(probeExpr.trim().toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val html = """
            <!DOCTYPE html><html><head><meta charset="utf-8"></head><body><script>
            (function(){
              var _out = [], _err = [], _outBytes = 0, _errBytes = 0;
              var _outTrunc = false, _errTrunc = false;
              var _MAX_ENTRIES = $MAX_LOG_ENTRIES, _MAX_BYTES = $MAX_LOG_BYTES;
              var _MAX_TIMERS = $MAX_TIMERS, _MAX_TIMER_MS = $MAX_TIMER_MS;
              var _t0 = performance.now(), _finished = false;
              var _pendingTimers = 0, _timerSeq = 0, _activeTimers = {}, _timersUsed = 0;
              var _counts = {}, _timers = {};
              var _scriptDone = false;

              function _b64(b){
                if (!b) return '';
                var bin = atob(b);
                if (typeof TextDecoder !== 'undefined') {
                  var bytes = new Uint8Array(bin.length);
                  for (var i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
                  return new TextDecoder('utf-8').decode(bytes);
                }
                return decodeURIComponent(escape(bin));
              }

              function _pushOut(line){
                var s = String(line);
                if (_out.length >= _MAX_ENTRIES || _outBytes + s.length > _MAX_BYTES) {
                  if (!_outTrunc) { _outTrunc = true; _out.push('[stdout truncated]'); }
                  return;
                }
                _out.push(s);
                _outBytes += s.length + 1;
              }
              function _pushErr(line){
                var s = String(line);
                if (_err.length >= _MAX_ENTRIES || _errBytes + s.length > _MAX_BYTES) {
                  if (!_errTrunc) { _errTrunc = true; _err.push('[stderr truncated]'); }
                  return;
                }
                _err.push(s);
                _errBytes += s.length + 1;
              }

              function _fmtVal(x, seen, depth){
                if (x === null) return 'null';
                if (x === undefined) return 'undefined';
                var t = typeof x;
                if (t === 'string') return depth === 0 ? x : JSON.stringify(x);
                if (t === 'bigint') return x.toString() + 'n';
                if (t === 'function') return '[Function: ' + (x.name || 'anonymous') + ']';
                if (t === 'symbol') return x.toString();
                if (t !== 'object') return String(x);
                if (x instanceof Error) return (x.name || 'Error') + ': ' + (x.message || '');
                if (x instanceof RegExp) return x.toString();
                if (x instanceof Date) return isNaN(x.getTime()) ? 'Invalid Date' : x.toISOString();
                if (depth > 4) return '[Object]';
                seen = seen || [];
                if (seen.indexOf(x) !== -1) return '[Circular]';
                var nextSeen = seen.concat([x]);
                if (x instanceof Map) {
                  var mItems = [];
                  x.forEach(function(v, k){ mItems.push(_fmtVal(k, nextSeen, depth + 1) + ' => ' + _fmtVal(v, nextSeen, depth + 1)); });
                  return 'Map(' + x.size + ') { ' + mItems.join(', ') + ' }';
                }
                if (x instanceof Set) {
                  var sItems = [];
                  x.forEach(function(v){ sItems.push(_fmtVal(v, nextSeen, depth + 1)); });
                  return 'Set(' + x.size + ') { ' + sItems.join(', ') + ' }';
                }
                if (Array.isArray(x)) {
                  var limit = Math.min(x.length, 40);
                  var aItems = [];
                  for (var i = 0; i < limit; i++) aItems.push(_fmtVal(x[i], nextSeen, depth + 1));
                  if (x.length > limit) aItems.push('... +' + (x.length - limit));
                  return '[ ' + aItems.join(', ') + ' ]';
                }
                try {
                  var keys = Object.keys(x);
                  var kLimit = Math.min(keys.length, 40);
                  var pairs = [];
                  for (var j = 0; j < kLimit; j++) {
                    var k = keys[j];
                    pairs.push(k + ': ' + _fmtVal(x[k], nextSeen, depth + 1));
                  }
                  if (keys.length > kLimit) pairs.push('... +' + (keys.length - kLimit));
                  return '{ ' + pairs.join(', ') + ' }';
                } catch(e) { return String(x); }
              }
              function _fmt(args){
                return Array.prototype.slice.call(args).map(function(v){ return _fmtVal(v, [], 0); }).join(' ');
              }
              function _fmtError(e){
                if (!e) return 'Unknown error';
                var header = (e.name ? e.name + ': ' : '') + (e.message !== undefined ? String(e.message) : String(e));
                if (e.stack) {
                  var m = String(e.stack).match(/<anonymous>:(\d+):(\d+)/);
                  if (m) {
                    var line = Math.max(1, parseInt(m[1], 10) - 2);
                    return '[line ' + line + ':' + m[2] + '] ' + header;
                  }
                }
                return header;
              }

              var console = {
                log: function(){ _pushOut(_fmt(arguments)); },
                info: function(){ _pushOut(_fmt(arguments)); },
                debug: function(){ _pushOut('[debug] ' + _fmt(arguments)); },
                warn: function(){ _pushErr('[warn] ' + _fmt(arguments)); },
                error: function(){ _pushErr(_fmt(arguments)); },
                dir: function(obj){ _pushOut(_fmtVal(obj, [], 1)); },
                table: function(data){
                  if (Array.isArray(data)) {
                    var rows = data.slice(0, 25).map(function(r, i){ return i + ' | ' + _fmtVal(r, [], 1); });
                    if (data.length > 25) rows.push('... +' + (data.length - 25) + ' rows');
                    _pushOut(rows.join('\n'));
                  } else {
                    _pushOut(_fmtVal(data, [], 1));
                  }
                },
                count: function(label){
                  var k = label === undefined ? 'default' : String(label);
                  _counts[k] = (_counts[k] || 0) + 1;
                  _pushOut(k + ': ' + _counts[k]);
                },
                countReset: function(label){
                  var k = label === undefined ? 'default' : String(label);
                  _counts[k] = 0;
                },
                time: function(label){
                  var k = label === undefined ? 'default' : String(label);
                  _timers[k] = performance.now();
                },
                timeEnd: function(label){
                  var k = label === undefined ? 'default' : String(label);
                  if (_timers[k] === undefined) { _pushErr('[warn] Timer "' + k + '" does not exist'); return; }
                  _pushOut(k + ': ' + (performance.now() - _timers[k]).toFixed(2) + 'ms');
                  delete _timers[k];
                },
                trace: function(msg){
                  var err = new Error(msg || 'Trace');
                  var lines = err.stack ? String(err.stack).split('\n').slice(1, 5).join('\n') : 'Trace';
                  _pushOut('[trace] ' + (msg ? msg + '\n' : '') + lines);
                },
                assert: function(ok, msg){ if(!ok) _pushErr('Assertion failed: ' + (msg || '')); },
                clear: function(){ _out = []; _outBytes = 0; _outTrunc = false; }
              };

              function _finish(){
                if (_finished) return;
                _finished = true;
                var payload = {
                  ok: _err.length === 0,
                  stdout: _out.join('\n'),
                  stderr: _err.join('\n'),
                  ms: Math.round(performance.now() - _t0)
                };
                ForgeBridge.done(JSON.stringify(payload));
              }
              function _maybeFinish(){
                if (_scriptDone && _pendingTimers === 0) _finish();
              }

              var _rawSetTimeout = window.setTimeout.bind(window);
              var _rawClearTimeout = window.clearTimeout.bind(window);
              _rawSetTimeout(function(){ _finish(); }, $ASYNC_WAIT_CAP_MS);

              function _sandboxSetTimeout(fn, delay){
                if (typeof fn !== 'function') return 0;
                if (_timersUsed >= _MAX_TIMERS) { _pushErr('[warn] Timer limit (' + _MAX_TIMERS + ') reached'); return 0; }
                _timersUsed++;
                var args = Array.prototype.slice.call(arguments, 2);
                var ms = Math.min(_MAX_TIMER_MS, Math.max(0, Number(delay) || 0));
                var id = ++_timerSeq;
                _pendingTimers++;
                _activeTimers[id] = _rawSetTimeout(function(){
                  delete _activeTimers[id];
                  try { fn.apply(null, args); }
                  catch(e) { _pushErr(_fmtError(e)); }
                  finally { _pendingTimers--; _maybeFinish(); }
                }, ms);
                return id;
              }
              function _sandboxClearTimeout(id){
                if (_activeTimers[id] !== undefined) {
                  _rawClearTimeout(_activeTimers[id]);
                  delete _activeTimers[id];
                  _pendingTimers = Math.max(0, _pendingTimers - 1);
                  _maybeFinish();
                }
              }
              function _sandboxSetImmediate(fn){
                return _sandboxSetTimeout.apply(null, [fn, 0].concat(Array.prototype.slice.call(arguments, 1)));
              }

              window.onerror = function(msg, src, line, col, err){
                _pushErr(_fmtError(err || msg));
                return true;
              };
              window.addEventListener('unhandledrejection', function(ev){
                _pushErr('UnhandledRejection: ' + _fmtError(ev.reason));
              });

              var _stdin = _b64('$encodedStdin');
              var process = {
                version: 'v20-forge-shim',
                platform: 'android-webview',
                env: { NODE_ENV: 'production', RUNTIME: 'ForgeStudio' },
                argv: ['node', 'script.js'],
                stdin: { read: function(){ return _stdin; } },
                nextTick: function(fn){ Promise.resolve().then(fn); },
                hrtime: { bigint: function(){ return BigInt(Math.round(performance.now() * 1e6)); } }
              };
              var Buffer = {
                from: function(s){
                  var str = String(s);
                  return {
                    length: str.length,
                    toString: function(fmt){
                      if (fmt === 'base64') return btoa(unescape(encodeURIComponent(str)));
                      if (fmt === 'hex') return Array.from(str).map(function(c){ return c.charCodeAt(0).toString(16).padStart(2,'0'); }).join('');
                      return str;
                    }
                  };
                }
              };
              var _assert = {
                strictEqual: function(a, b, m){ if(a !== b) throw new Error(m || (_fmtVal(a, [], 1) + ' !== ' + _fmtVal(b, [], 1))); },
                deepStrictEqual: function(a, b, m){
                  var ja = JSON.stringify(a), jb = JSON.stringify(b);
                  if (ja !== jb) throw new Error(m || (ja + ' !== ' + jb));
                },
                ok: function(v, m){ if(!v) throw new Error(m || 'Assertion failed'); },
                throws: function(fn, m){
                  var threw = false;
                  try { fn(); } catch(_) { threw = true; }
                  if (!threw) throw new Error(m || 'Expected function to throw');
                }
              };
              var _querystring = {
                parse: function(s){
                  var out = {};
                  new URLSearchParams(String(s || '').replace(/^\?/, '')).forEach(function(v, k){
                    if (Object.prototype.hasOwnProperty.call(out, k)) {
                      out[k] = Array.isArray(out[k]) ? out[k].concat([v]) : [out[k], v];
                    } else out[k] = v;
                  });
                  return out;
                },
                stringify: function(obj){
                  var sp = new URLSearchParams();
                  if (obj && typeof obj === 'object') {
                    Object.keys(obj).forEach(function(k){
                      var v = obj[k];
                      if (Array.isArray(v)) v.forEach(function(item){ sp.append(k, String(item)); });
                      else if (v !== undefined) sp.append(k, String(v));
                    });
                  }
                  return sp.toString();
                }
              };
              var _modules = {
                path: {
                  join: function(){ return Array.prototype.slice.call(arguments).join('/').replace(/\/+/g,'/'); },
                  basename: function(p){ return String(p).split('/').pop(); },
                  dirname: function(p){ var a = String(p).split('/'); a.pop(); return a.join('/') || '/'; },
                  extname: function(p){ var m = String(p).match(/\.[^./]+$/); return m ? m[0] : ''; }
                },
                util: {
                  format: function(){ return _fmt(arguments); },
                  inspect: function(o){ return _fmtVal(o, [], 1); }
                },
                assert: _assert,
                os: { platform: function(){ return 'android'; }, EOL: '\n' },
                url: { URL: URL, URLSearchParams: URLSearchParams },
                querystring: _querystring,
                events: {
                  EventEmitter: function(){
                    this._e = {};
                    this.on = function(k, fn){ (this._e[k] = this._e[k] || []).push(fn); return this; };
                    this.off = function(k, fn){ this._e[k] = (this._e[k] || []).filter(function(f){ return f !== fn; }); return this; };
                    this.emit = function(k){ var a = Array.prototype.slice.call(arguments, 1); (this._e[k] || []).forEach(function(fn){ fn.apply(null, a); }); };
                  }
                }
              };
              function require(name){
                var key = String(name).replace(/^node:/, '');
                if (_modules[key]) return _modules[key];
                throw new Error("Module '" + name + "' unavailable offline. Switch to Cloud Sandbox for full Node packages.");
              }
              var module = { exports: {} };
              var exports = module.exports;
              var _probe = _b64('$encodedProbe');

              function _runProbe(){
                if (!_probe) return Promise.resolve();
                try {
                  var _pFn = new Function(
                    'console','process','Buffer','require','module','exports','assert','setTimeout','clearTimeout','setImmediate',
                    'return (' + _probe + ');'
                  );
                  var _pVal = _pFn(console, process, Buffer, require, module, exports, _assert, _sandboxSetTimeout, _sandboxClearTimeout, _sandboxSetImmediate);
                  return Promise.resolve(_pVal).then(function(pv){
                    _pushOut('[eval] ' + _fmtVal(pv, [], 1));
                  }).catch(function(pe){
                    _pushErr('[eval error] ' + _fmtError(pe));
                  });
                } catch(pe) {
                  _pushErr('[eval error] ' + _fmtError(pe));
                  return Promise.resolve();
                }
              }

              try {
                var _src = _b64('$encodedCode');
                var _fn = new Function(
                  'console','process','Buffer','require','module','exports','setTimeout','clearTimeout','setImmediate',
                  _src
                );
                var _res = _fn(console, process, Buffer, require, module, exports, _sandboxSetTimeout, _sandboxClearTimeout, _sandboxSetImmediate);
                Promise.resolve(_res).then(function(r){
                  if (r !== undefined && _out.length === 0) _pushOut(_fmtVal(r, [], 0));
                  return _runProbe();
                }).catch(function(e){
                  _pushErr(_fmtError(e));
                }).then(function(){
                  _scriptDone = true;
                  _maybeFinish();
                });
              } catch(e) {
                _pushErr(_fmtError(e));
                _scriptDone = true;
                _finish();
              }
            })();
            </script></body></html>
        """.trimIndent()

        return evalHtml(
            html = html,
            language = RuntimeLanguage.NODE_JS,
            compilerName = "Chromium V8 + Node.js Shims"
        )
    }

    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    suspend fun runWasmBytes(wasmBytes: ByteArray): ExecutionResult {
        val invalidWasmMessage = validateWasmBinary(wasmBytes).exceptionOrNull()?.message
        if (invalidWasmMessage != null) {
            return ExecutionResult(
                language = RuntimeLanguage.WASM,
                modeUsed = "ON-DEVICE",
                compilerName = "Chromium WebAssembly Engine",
                stdout = "",
                stderr = invalidWasmMessage,
                exitCode = 1,
                elapsedMs = 0L,
                ok = false
            )
        }
        val b64 = Base64.encodeToString(wasmBytes, Base64.NO_WRAP)
        val html = """
            <!DOCTYPE html><html><head><meta charset="utf-8"></head><body><script>
            (async function(){
              var _t0 = performance.now();
              var _out = [];
              try {
                var raw = atob('$b64');
                var bytes = new Uint8Array(raw.length);
                for (var i = 0; i < raw.length; i++) bytes[i] = raw.charCodeAt(i);
                var mod = await WebAssembly.instantiate(bytes, { env: { print_i32: function(x){ _out.push(String(x)); } } });
                var exps = mod.instance.exports;
                var names = Object.keys(exps).filter(function(k){ return typeof exps[k] === 'function'; });
                _out.push('Loaded WASM (' + bytes.length + ' bytes) · Exports: ' + (names.join(', ') || 'none'));
                names.forEach(function(n){
                  var fn = exps[n];
                  var arity = fn.length;
                  if (arity === 0) _out.push(n + '() = ' + fn());
                  else if (arity === 1) _out.push(n + '(7) = ' + fn(7));
                  else if (arity === 2) _out.push(n + '(19, 23) = ' + fn(19, 23));
                  else _out.push(n + ' (arity ' + arity + ')');
                });
                ForgeBridge.done(JSON.stringify({ ok: true, stdout: _out.join('\n'), stderr: '', ms: Math.round(performance.now() - _t0) }));
              } catch(e) {
                ForgeBridge.done(JSON.stringify({ ok: false, stdout: _out.join('\n'), stderr: String(e && e.message ? e.message : e), ms: Math.round(performance.now() - _t0) }));
              }
            })();
            </script></body></html>
        """.trimIndent()

        return evalHtml(
            html = html,
            language = RuntimeLanguage.WASM,
            compilerName = "Chromium WebAssembly Engine",
            maxHtmlChars = MAX_WASM_HTML_CHARS,
            maxHtmlDescription = "6 MiB"
        )
    }

    @Suppress("DEPRECATION")
    @SuppressLint("SetJavaScriptEnabled", "AddJavascriptInterface")
    private suspend fun evalHtml(
        html: String,
        language: RuntimeLanguage,
        compilerName: String,
        maxHtmlChars: Int = MAX_HTML_CHARS,
        maxHtmlDescription: String = "512 KiB"
    ): ExecutionResult {
        if (html.length > maxHtmlChars) {
            return ExecutionResult(
                language = language,
                modeUsed = "ON-DEVICE",
                compilerName = compilerName,
                stdout = "",
                stderr = "Sandbox document exceeds the $maxHtmlDescription on-device execution limit.",
                exitCode = 1,
                elapsedMs = 0L,
                ok = false
            )
        }
        val deferred = CompletableDeferred<String>()
        var webView: WebView? = null
        return try {
            withContext(Dispatchers.Main) {
                val wv = WebView(appContext).apply {
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                    }
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = false
                    settings.databaseEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.allowFileAccessFromFileURLs = false
                    settings.allowUniversalAccessFromFileURLs = false
                    settings.blockNetworkLoads = true
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.javaScriptCanOpenWindowsAutomatically = false
                    settings.setSupportMultipleWindows(false)
                    addJavascriptInterface(object {
                        @JavascriptInterface
                        fun done(json: String) {
                            if (!deferred.isCompleted) {
                                deferred.complete(boundSandboxBridgeResult(json))
                            }
                        }
                    }, "ForgeBridge")
                    loadDataWithBaseURL("about:blank", html, "text/html", "UTF-8", null)
                }
                webView = wv
            }

            val raw = withTimeoutOrNull(5_000L) { deferred.await() }
            if (raw == null) {
                ExecutionResult(
                    language = language,
                    modeUsed = "ON-DEVICE",
                    compilerName = compilerName,
                    stdout = "",
                    stderr = "Execution timed out (5s safety limit).",
                    exitCode = 124,
                    elapsedMs = 5_000L,
                    ok = false
                )
            } else {
                val obj = JSONObject(raw)
                val ok = obj.optBoolean("ok", false)
                ExecutionResult(
                    language = language,
                    modeUsed = "ON-DEVICE",
                    compilerName = compilerName,
                    stdout = obj.optString("stdout").take(32_000),
                    stderr = obj.optString("stderr").take(16_000),
                    exitCode = if (ok) 0 else 1,
                    elapsedMs = obj.optLong("ms", 0L),
                    ok = ok
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ExecutionResult(
                language = language,
                modeUsed = "ON-DEVICE",
                compilerName = compilerName,
                stdout = "",
                stderr = e.localizedMessage ?: "Sandbox execution error",
                exitCode = 1,
                elapsedMs = 0L,
                ok = false
            )
        } finally {
            val target = webView
            if (target != null) {
                withContext(NonCancellable + Dispatchers.Main) {
                    runCatching {
                        target.removeJavascriptInterface("ForgeBridge")
                        target.stopLoading()
                        target.loadUrl("about:blank")
                        target.clearHistory()
                        target.removeAllViews()
                        target.destroy()
                    }
                }
            }
        }
    }
}

