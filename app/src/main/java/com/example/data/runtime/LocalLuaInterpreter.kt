package com.example.data.runtime

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Lightweight, zero-dependency, pure-Kotlin Lua 5.x core interpreter for instant offline execution.
 * Enforces strict step, recursion depth, output size, and wall-clock limits so low-entry devices
 * (e.g. Itel A70) never hit ANR, OOM, GC thrash, or overheating.
 */
object LocalLuaInterpreter {

    private const val MAX_SOURCE_CHARS = 64 * 1024
    private const val MAX_STEPS = 50_000
    private const val MAX_DEPTH = 48
    private const val MAX_OUTPUT_CHARS = 32_000
    private const val MAX_STRING_CHARS = 16_000
    private const val TIMEOUT_MS = 2_500L

    private class ReturnSignal(val value: Any?) : RuntimeException(null, null, false, false)
    private class BreakSignal : RuntimeException(null, null, false, false)

    private class Env(val parent: Env? = null) {
        val vars = HashMap<String, Any?>()
        fun get(name: String): Any? =
            if (vars.containsKey(name)) vars[name] else parent?.get(name)
        fun setLocal(name: String, value: Any?) { vars[name] = value }
        fun assign(name: String, value: Any?) {
            if (vars.containsKey(name)) {
                vars[name] = value
            } else if (parent != null && parent.has(name)) {
                parent.assign(name, value)
            } else {
                vars[name] = value
            }
        }
        fun has(name: String): Boolean = vars.containsKey(name) || parent?.has(name) == true
    }

    private data class LuaFunc(val params: List<String>, val body: List<Token>, val closure: Env)

    private enum class TKind { NUM, STR, ID, KW, SYM, EOF }
    private data class Token(val kind: TKind, val text: String, val line: Int)

    private val KEYWORDS = setOf(
        "and", "break", "do", "else", "elseif", "end", "false", "for", "function",
        "if", "in", "local", "nil", "not", "or", "repeat", "return", "then", "true", "until", "while"
    )

    fun execute(source: String): ExecutionResult {
        val start = System.currentTimeMillis()
        val stdout = StringBuilder()
        var steps = 0
        var depth = 0

        fun guard() {
            if (++steps > MAX_STEPS) throw IllegalStateException("Execution halted: step budget ($MAX_STEPS) exceeded.")
            if (System.currentTimeMillis() - start > TIMEOUT_MS) {
                throw IllegalStateException("Execution halted: timeout (${TIMEOUT_MS}ms) exceeded.")
            }
        }

        fun emit(line: String) {
            if (stdout.length + line.length + 1 <= MAX_OUTPUT_CHARS) {
                stdout.append(line).append('\n')
            }
        }

        return try {
            require(source.length <= MAX_SOURCE_CHARS) {
                "Lua source exceeds the 64 KiB on-device execution limit."
            }
            val tokens = tokenize(source)
            val global = Env()
            seedBuiltins(global, ::emit)
            val runner = Runner(tokens, global, ::guard, { depth }, { depth = it })
            runner.execBlock(stopAt = emptySet(), env = global)
            ExecutionResult(
                language = RuntimeLanguage.LUA,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Lua Core (Kotlin)",
                stdout = stdout.toString().trimEnd(),
                stderr = "",
                exitCode = 0,
                elapsedMs = System.currentTimeMillis() - start,
                ok = true
            )
        } catch (e: Exception) {
            ExecutionResult(
                language = RuntimeLanguage.LUA,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Lua Core (Kotlin)",
                stdout = stdout.toString().trimEnd(),
                stderr = e.message ?: "Lua runtime error",
                exitCode = 1,
                elapsedMs = System.currentTimeMillis() - start,
                ok = false
            )
        }
    }

    private fun seedBuiltins(env: Env, emit: (String) -> Unit) {
        env.setLocal("print", { args: List<Any?> ->
            emit(args.joinToString("\t") { luaToString(it) })
            null
        })
        env.setLocal("tostring", { args: List<Any?> -> luaToString(args.firstOrNull()) })
        env.setLocal("tonumber", { args: List<Any?> ->
            val v = args.firstOrNull()
            when (v) {
                is Number -> v.toDouble()
                is String -> v.trim().toDoubleOrNull()
                else -> null
            }
        })
        env.setLocal("type", { args: List<Any?> ->
            when (args.firstOrNull()) {
                null -> "nil"
                is Boolean -> "boolean"
                is Number -> "number"
                is String -> "string"
                is MutableMap<*, *> -> "table"
                else -> "function"
            }
        })
        val mathLib = linkedMapOf<Any, Any?>(
            "pi" to Math.PI,
            "abs" to { a: List<Any?> -> abs(asNum(a.firstOrNull())) },
            "sqrt" to { a: List<Any?> -> sqrt(asNum(a.firstOrNull())) },
            "floor" to { a: List<Any?> -> floor(asNum(a.firstOrNull())) },
            "ceil" to { a: List<Any?> -> ceil(asNum(a.firstOrNull())) },
            "min" to { a: List<Any?> -> a.minOfOrNull { asNum(it) } ?: 0.0 },
            "max" to { a: List<Any?> -> a.maxOfOrNull { asNum(it) } ?: 0.0 },
            "sin" to { a: List<Any?> -> kotlin.math.sin(asNum(a.firstOrNull())) },
            "cos" to { a: List<Any?> -> kotlin.math.cos(asNum(a.firstOrNull())) },
            "pow" to { a: List<Any?> -> asNum(a.getOrNull(0)).pow(asNum(a.getOrNull(1))) }
        )
        env.setLocal("math", mathLib)
        val stringLib = linkedMapOf<Any, Any?>(
            "len" to { a: List<Any?> -> luaToString(a.firstOrNull()).length.toDouble() },
            "upper" to { a: List<Any?> -> luaToString(a.firstOrNull()).uppercase() },
            "lower" to { a: List<Any?> -> luaToString(a.firstOrNull()).lowercase() },
            "rep" to { a: List<Any?> ->
                val s = luaToString(a.getOrNull(0))
                val n = asNum(a.getOrNull(1)).toInt().coerceIn(0, 500)
                if (s.length.toLong() * n > MAX_STRING_CHARS) {
                    throw IllegalStateException("string.rep output exceeds $MAX_STRING_CHARS chars")
                }
                s.repeat(n)
            },
            "sub" to { a: List<Any?> ->
                val s = luaToString(a.getOrNull(0))
                val startIdx = (asNum(a.getOrNull(1)).toInt() - 1).coerceIn(0, s.length)
                val endIdx = a.getOrNull(2)?.let { asNum(it).toInt().coerceIn(0, s.length) } ?: s.length
                if (endIdx < startIdx) "" else s.substring(startIdx, endIdx)
            }
        )
        env.setLocal("string", stringLib)
        val tableLib = linkedMapOf<Any, Any?>(
            "insert" to { a: List<Any?> ->
                @Suppress("UNCHECKED_CAST")
                val t = a.getOrNull(0) as? MutableMap<Any, Any?>
                if (t != null) {
                    val idx = luaLength(t) + 1
                    t[idx.toDouble()] = a.getOrNull(1)
                }
                null
            },
            "concat" to { a: List<Any?> ->
                @Suppress("UNCHECKED_CAST")
                val t = a.getOrNull(0) as? MutableMap<Any, Any?>
                val sep = a.getOrNull(1)?.let { luaToString(it) } ?: ""
                if (t == null) "" else {
                    val n = luaLength(t)
                    buildString(minOf(MAX_STRING_CHARS, 256)) {
                        for (index in 1..n) {
                            val value = luaToString(t[index.toDouble()])
                            val extra = value.length + if (index > 1) sep.length else 0
                            if (length.toLong() + extra > MAX_STRING_CHARS) {
                                throw IllegalStateException("table.concat output exceeds $MAX_STRING_CHARS chars")
                            }
                            if (index > 1) append(sep)
                            append(value)
                        }
                    }
                }
            }
        )
        env.setLocal("table", tableLib)
    }

    private fun tokenize(src: String): List<Token> {
        val out = mutableListOf<Token>()
        val n = src.length
        var i = 0
        var line = 1
        while (i < n) {
            val c = src[i]
            if (c == '\n') { line++; i++; continue }
            if (c.isWhitespace()) { i++; continue }
            if (c == '-' && i + 1 < n && src[i + 1] == '-') {
                i += 2
                if (i + 1 < n && src[i] == '[' && src[i + 1] == '[') {
                    val end = src.indexOf("]]", i + 2)
                    i = if (end < 0) n else end + 2
                } else {
                    while (i < n && src[i] != '\n') i++
                }
                continue
            }
            if (c == '"' || c == '\'') {
                val q = c
                val sb = StringBuilder()
                i++
                while (i < n && src[i] != q) {
                    require(sb.length < MAX_STRING_CHARS) {
                        "string literal exceeds $MAX_STRING_CHARS chars"
                    }
                    if (src[i] == '\\' && i + 1 < n) {
                        i++
                        sb.append(
                            when (src[i]) {
                                'n' -> '\n'; 't' -> '\t'; 'r' -> '\r'; '\\' -> '\\'; '\'' -> '\''; '"' -> '"'
                                else -> src[i]
                            }
                        )
                    } else sb.append(src[i])
                    i++
                }
                if (i < n) i++
                out.add(Token(TKind.STR, sb.toString(), line))
                continue
            }
            if (c.isDigit() || (c == '.' && i + 1 < n && src[i + 1].isDigit())) {
                val start = i
                var hasDot = false
                if (src[i] == '.') {
                    hasDot = true
                    i++
                }
                while (i < n) {
                    val ch = src[i]
                    when {
                        ch.isDigit() -> i++
                        ch == '.' && !hasDot && !(i + 1 < n && src[i + 1] == '.') -> {
                            hasDot = true
                            i++
                        }
                        else -> break
                    }
                }
                out.add(Token(TKind.NUM, src.substring(start, i), line))
                continue
            }
            if (c.isLetter() || c == '_') {
                val start = i
                while (i < n && (src[i].isLetterOrDigit() || src[i] == '_')) i++
                val word = src.substring(start, i)
                out.add(Token(if (word in KEYWORDS) TKind.KW else TKind.ID, word, line))
                continue
            }
            val two = if (i + 1 < n) src.substring(i, i + 2) else ""
            if (two in setOf("==", "~=", "<=", ">=", "..")) {
                out.add(Token(TKind.SYM, two, line))
                i += 2
                continue
            }
            out.add(Token(TKind.SYM, c.toString(), line))
            i++
        }
        out.add(Token(TKind.EOF, "", line))
        return out
    }

    private class Runner(
        private val tokens: List<Token>,
        private val rootEnv: Env,
        private val guard: () -> Unit,
        private val getDepth: () -> Int,
        private val setDepth: (Int) -> Unit
    ) {
        private var pos = 0
        private fun peek(offset: Int = 0): Token = tokens.getOrElse(pos + offset) { tokens.last() }
        private fun next(): Token = tokens.getOrElse(pos++) { tokens.last() }
        private fun matchSym(s: String): Boolean = if (peek().kind == TKind.SYM && peek().text == s) { pos++; true } else false
        private fun matchKw(k: String): Boolean = if (peek().kind == TKind.KW && peek().text == k) { pos++; true } else false
        private fun expectSym(s: String) {
            val t = next()
            if (t.kind != TKind.SYM || t.text != s) throw IllegalStateException("Line ${t.line}: expected '$s', got '${t.text}'")
        }
        private fun expectKw(k: String) {
            val t = next()
            if (t.kind != TKind.KW || t.text != k) throw IllegalStateException("Line ${t.line}: expected '$k', got '${t.text}'")
        }

        fun execBlock(stopAt: Set<String>, env: Env) {
            while (peek().kind != TKind.EOF && !(peek().kind == TKind.KW && peek().text in stopAt)) {
                guard()
                execStmt(env)
                matchSym(";")
            }
        }

        private fun execStmt(env: Env) {
            val t = peek()
            when {
                t.kind == TKind.KW && t.text == "local" -> {
                    next()
                    if (matchKw("function")) {
                        val name = next().text
                        val fn = parseFuncBody(env)
                        env.setLocal(name, fn)
                    } else {
                        val name = next().text
                        val v = if (matchSym("=")) parseExpr(env) else null
                        env.setLocal(name, v)
                    }
                }
                t.kind == TKind.KW && t.text == "function" -> {
                    next()
                    val name = next().text
                    val fn = parseFuncBody(env)
                    env.assign(name, fn)
                }
                t.kind == TKind.KW && t.text == "if" -> {
                    next()
                    val cond = parseExpr(env)
                    expectKw("then")
                    var taken = false
                    if (isTruthy(cond)) {
                        taken = true
                        execBlock(setOf("elseif", "else", "end"), Env(env))
                    } else {
                        skipBlock(setOf("elseif", "else", "end"))
                    }
                    while (matchKw("elseif")) {
                        val c2 = parseExpr(env)
                        expectKw("then")
                        if (!taken && isTruthy(c2)) {
                            taken = true
                            execBlock(setOf("elseif", "else", "end"), Env(env))
                        } else {
                            skipBlock(setOf("elseif", "else", "end"))
                        }
                    }
                    if (matchKw("else")) {
                        if (!taken) execBlock(setOf("end"), Env(env)) else skipBlock(setOf("end"))
                    }
                    expectKw("end")
                }
                t.kind == TKind.KW && t.text == "while" -> {
                    next()
                    val condPos = pos
                    while (true) {
                        guard()
                        pos = condPos
                        val c = parseExpr(env)
                        expectKw("do")
                        val bodyPos = pos
                        if (!isTruthy(c)) {
                            skipBlock(setOf("end"))
                            expectKw("end")
                            break
                        }
                        try {
                            execBlock(setOf("end"), Env(env))
                            expectKw("end")
                        } catch (_: BreakSignal) {
                            pos = bodyPos
                            skipBlock(setOf("end"))
                            matchKw("end")
                            break
                        }
                    }
                }
                t.kind == TKind.KW && t.text == "repeat" -> {
                    next()
                    val bodyPos = pos
                    while (true) {
                        guard()
                        pos = bodyPos
                        val scope = Env(env)
                        try {
                            execBlock(setOf("until"), scope)
                            expectKw("until")
                            if (isTruthy(parseExpr(scope))) break
                        } catch (_: BreakSignal) {
                            pos = bodyPos
                            skipBlock(setOf("until"))
                            if (matchKw("until")) skipUntilExpr()
                            break
                        }
                    }
                }
                t.kind == TKind.KW && t.text == "for" -> {
                    next()
                    val varName = next().text
                    expectSym("=")
                    val startV = asNum(parseExpr(env))
                    expectSym(",")
                    val endV = asNum(parseExpr(env))
                    val stepV = if (matchSym(",")) asNum(parseExpr(env)) else 1.0
                    if (!startV.isFinite() || !endV.isFinite() || !stepV.isFinite()) {
                        throw IllegalStateException("Line ${t.line}: 'for' limits and step must be finite numbers")
                    }
                    if (stepV == 0.0) throw IllegalStateException("Line ${t.line}: 'for' step cannot be 0")
                    expectKw("do")
                    val bodyPos = pos
                    var cur = startV
                    while (if (stepV >= 0) cur <= endV else cur >= endV) {
                        guard()
                        pos = bodyPos
                        val loopEnv = Env(env)
                        loopEnv.setLocal(varName, cur)
                        try {
                            execBlock(setOf("end"), loopEnv)
                            expectKw("end")
                        } catch (_: BreakSignal) {
                            break
                        }
                        cur += stepV
                    }
                    if (peek().kind != TKind.KW || peek().text != "end") {
                        pos = bodyPos
                        skipBlock(setOf("end"))
                    }
                    matchKw("end")
                }
                t.kind == TKind.KW && t.text == "return" -> {
                    next()
                    val stop = peek().kind == TKind.EOF || (peek().kind == TKind.KW && peek().text in setOf("end", "else", "elseif", "until"))
                    val valRet = if (stop || matchSym(";")) null else parseExpr(env)
                    throw ReturnSignal(valRet)
                }
                t.kind == TKind.KW && t.text == "break" -> {
                    next()
                    throw BreakSignal()
                }
                else -> {
                    // Assignment or expression statement (function call)
                    if (t.kind == TKind.ID) {
                        val save = pos
                        val name = next().text
                        if (matchSym("=")) {
                            val rhs = parseExpr(env)
                            env.assign(name, rhs)
                            return
                        }
                        if (matchSym("[")) {
                            val key = parseExpr(env)
                            expectSym("]")
                            if (matchSym("=")) {
                                val rhs = parseExpr(env)
                                @Suppress("UNCHECKED_CAST")
                                val tbl = env.get(name) as? MutableMap<Any, Any?>
                                    ?: throw IllegalStateException("Line ${t.line}: '$name' is not a table")
                                if (key != null) tbl[key] = rhs
                                return
                            }
                        } else if (matchSym(".")) {
                            val field = next().text
                            if (matchSym("=")) {
                                val rhs = parseExpr(env)
                                @Suppress("UNCHECKED_CAST")
                                val tbl = env.get(name) as? MutableMap<Any, Any?>
                                    ?: throw IllegalStateException("Line ${t.line}: '$name' is not a table")
                                tbl[field] = rhs
                                return
                            }
                        }
                        pos = save
                    }
                    parseExpr(env)
                }
            }
        }

        private fun parseFuncBody(env: Env): LuaFunc {
            expectSym("(")
            val params = mutableListOf<String>()
            if (!matchSym(")")) {
                do {
                    params.add(next().text)
                } while (matchSym(","))
                expectSym(")")
            }
            val start = pos
            skipBlock(setOf("end"))
            val bodyTokens = tokens.subList(start, pos).toMutableList()
            bodyTokens.add(Token(TKind.EOF, "", peek().line))
            expectKw("end")
            return LuaFunc(params, bodyTokens, env)
        }

        private fun skipBlock(stopAt: Set<String>) {
            var nesting = 0
            while (peek().kind != TKind.EOF) {
                val tk = peek()
                if (tk.kind == TKind.KW) {
                    if (nesting == 0 && tk.text in stopAt) return
                    when (tk.text) {
                        "if", "while", "for", "function", "repeat" -> nesting++
                        "end", "until" -> if (nesting > 0) nesting--
                    }
                }
                next()
            }
        }

        private fun skipUntilExpr() {
            var paren = 0
            val startLine = peek().line
            while (peek().kind != TKind.EOF) {
                val tk = peek()
                if (paren == 0 && tk.line > startLine) return
                if (paren == 0 && tk.kind == TKind.KW && tk.text in setOf("end", "else", "elseif", "until", "local", "if", "for", "while", "repeat", "return", "break", "function")) return
                if (tk.kind == TKind.SYM) {
                    when (tk.text) {
                        "(", "{", "[" -> paren++
                        ")", "}", "]" -> if (paren > 0) paren--
                        ";" -> if (paren == 0) { next(); return }
                    }
                }
                next()
            }
        }

        private fun parseExpr(env: Env): Any? = parseOr(env)

        private fun parseOr(env: Env): Any? {
            var left = parseAnd(env)
            while (matchKw("or")) {
                val right = parseAnd(env)
                left = if (isTruthy(left)) left else right
            }
            return left
        }

        private fun parseAnd(env: Env): Any? {
            var left = parseCmp(env)
            while (matchKw("and")) {
                val right = parseCmp(env)
                left = if (isTruthy(left)) right else left
            }
            return left
        }

        private fun parseCmp(env: Env): Any? {
            var left = parseConcat(env)
            while (peek().kind == TKind.SYM && peek().text in setOf("==", "~=", "<", ">", "<=", ">=")) {
                val op = next().text
                val right = parseConcat(env)
                left = when (op) {
                    "==" -> left == right
                    "~=" -> left != right
                    "<" -> asNum(left) < asNum(right)
                    ">" -> asNum(left) > asNum(right)
                    "<=" -> asNum(left) <= asNum(right)
                    ">=" -> asNum(left) >= asNum(right)
                    else -> false
                }
            }
            return left
        }

        private fun parseConcat(env: Env): Any? {
            val first = parseAdd(env)
            if (!matchSym("..")) return first

            var value = luaToString(first)
            do {
                val right = luaToString(parseAdd(env))
                if (value.length.toLong() + right.length > MAX_STRING_CHARS) {
                    throw IllegalStateException("string concatenation exceeds $MAX_STRING_CHARS chars")
                }
                value += right
            } while (matchSym(".."))
            return value
        }

        private fun parseAdd(env: Env): Any? {
            var left = parseMul(env)
            while (peek().kind == TKind.SYM && (peek().text == "+" || peek().text == "-")) {
                val op = next().text
                val right = parseMul(env)
                left = if (op == "+") asNum(left) + asNum(right) else asNum(left) - asNum(right)
            }
            return left
        }

        private fun parseMul(env: Env): Any? {
            var left = parseUnary(env)
            while (peek().kind == TKind.SYM && peek().text in setOf("*", "/", "%", "^")) {
                val op = next().text
                val right = parseUnary(env)
                left = when (op) {
                    "*" -> asNum(left) * asNum(right)
                    "/" -> asNum(left) / asNum(right)
                    "%" -> asNum(left) % asNum(right)
                    "^" -> asNum(left).pow(asNum(right))
                    else -> left
                }
            }
            return left
        }

        private fun parseUnary(env: Env): Any? = when {
            matchKw("not") -> !isTruthy(parseUnary(env))
            matchSym("-") -> -asNum(parseUnary(env))
            matchSym("#") -> {
                val v = parseUnary(env)
                when (v) {
                    is String -> v.length.toDouble()
                    is Map<*, *> -> luaLength(v).toDouble()
                    else -> 0.0
                }
            }
            else -> parsePostfix(env)
        }

        private fun parsePostfix(env: Env): Any? {
            var v = parsePrimary(env)
            while (true) {
                when {
                    matchSym(".") -> {
                        val field = next().text
                        @Suppress("UNCHECKED_CAST")
                        v = (v as? Map<Any, Any?>)?.get(field)
                    }
                    matchSym("[") -> {
                        val key = parseExpr(env)
                        expectSym("]")
                        @Suppress("UNCHECKED_CAST")
                        v = if (key != null) (v as? Map<Any, Any?>)?.get(key) else null
                    }
                    matchSym("(") -> {
                        val args = mutableListOf<Any?>()
                        if (!matchSym(")")) {
                            do { args.add(parseExpr(env)) } while (matchSym(","))
                            expectSym(")")
                        }
                        v = invokeCallable(v, args)
                    }
                    else -> return v
                }
            }
        }

        private fun parsePrimary(env: Env): Any? {
            val t = next()
            return when (t.kind) {
                TKind.NUM -> t.text.toDoubleOrNull() ?: 0.0
                TKind.STR -> t.text
                TKind.KW -> when (t.text) {
                    "true" -> true
                    "false" -> false
                    "nil" -> null
                    "function" -> parseFuncBody(env)
                    else -> throw IllegalStateException("Line ${t.line}: unexpected '${t.text}'")
                }
                TKind.ID -> env.get(t.text)
                TKind.SYM -> when (t.text) {
                    "(" -> {
                        val inner = parseExpr(env)
                        expectSym(")")
                        inner
                    }
                    "{" -> {
                        val tbl = linkedMapOf<Any, Any?>()
                        var idx = 1.0
                        if (!matchSym("}")) {
                            while (peek().kind != TKind.EOF && !matchSym("}")) {
                                if (peek().kind == TKind.ID && peek(1).kind == TKind.SYM && peek(1).text == "=") {
                                    val k = next().text
                                    next()
                                    tbl[k] = parseExpr(env)
                                } else {
                                    tbl[idx++] = parseExpr(env)
                                }
                                if (!matchSym(",") && !matchSym(";")) {
                                    matchSym("}")
                                    break
                                }
                            }
                        }
                        tbl
                    }
                    else -> throw IllegalStateException("Line ${t.line}: unexpected '${t.text}'")
                }
                TKind.EOF -> null
            }
        }

        @Suppress("UNCHECKED_CAST")
        private fun invokeCallable(callee: Any?, args: List<Any?>): Any? {
            guard()
            return when (callee) {
                is Function1<*, *> -> (callee as (List<Any?>) -> Any?).invoke(args)
                is LuaFunc -> {
                    val d = getDepth()
                    if (d >= MAX_DEPTH) throw IllegalStateException("Stack overflow (depth $MAX_DEPTH)")
                    setDepth(d + 1)
                    try {
                        val fnEnv = Env(callee.closure)
                        callee.params.forEachIndexed { idx, p ->
                            fnEnv.setLocal(p, args.getOrNull(idx))
                        }
                        val sub = Runner(callee.body, rootEnv, guard, getDepth, setDepth)
                        try {
                            sub.execBlock(emptySet(), fnEnv)
                            null
                        } catch (r: ReturnSignal) {
                            r.value
                        }
                    } finally {
                        setDepth(d)
                    }
                }
                else -> throw IllegalStateException("Attempt to call a non-function value")
            }
        }
    }

    private fun isTruthy(v: Any?): Boolean = v != null && v != false
    private fun asNum(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull() ?: 0.0
        else -> 0.0
    }
    private fun luaLength(map: Map<*, *>): Int {
        var i = 1
        while (map.containsKey(i.toDouble())) i++
        return i - 1
    }
    private fun luaToString(v: Any?): String = when (v) {
        null -> "nil"
        is Double -> if (v % 1.0 == 0.0 && abs(v) < 1e15) v.toLong().toString() else v.toString()
        is Map<*, *> -> "table(${v.size})"
        is LuaFunc -> "function"
        else -> v.toString()
    }
}
