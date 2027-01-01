package com.example.data.runtime

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Forge Studio's built-in ultra-lightweight bilingual (Indonesian & English) micro-scripting language
 * designed for instant zero-overhead execution on low-entry Android devices.
 *
 * Supports dual keywords:
 * - Variables: `var`/`let` (mutable), `tetap`/`const` (immutable)
 * - Functions: `fungsi ... akhir` / `fn ... end`, `kembali`/`return`
 * - Control: `jika ... maka ... lain ... akhir` / `if ... then ... else ... end`
 * - Loops: `selama ... lakukan ... akhir` / `while ... do ... end`,
 *          `untuk i = 1..5 [langkah 2] lakukan ... akhir` / `for i = 1..5 [step 2] do ... end`,
 *          `untuk x dalam list lakukan ... akhir` / `for x in list do ... end`
 * - Literals: `benar`/`true`, `salah`/`false`, `kosong`/`nil`, lists `[1, 2, 3]`
 * - Comments: `# ...` and `// ...`
 */
object LocalMungilInterpreter {

    private const val MAX_STEPS = 40_000
    private const val MAX_DEPTH = 48
    private const val MAX_OUTPUT_CHARS = 32_000
    private const val MAX_SOURCE_CHARS = 64_000
    private const val MAX_TOKEN_COUNT = 16_000
    private const val MAX_STRING_CHARS = 16_000
    private const val MAX_COLLECTION_ITEMS = 4_096
    private const val MAX_CALL_ARGUMENTS = 128
    private const val MAX_FORMAT_DEPTH = 8
    private const val TIMEOUT_MS = 2_500L

    private class ReturnSignal(val value: Any?) : RuntimeException(null, null, false, false)
    private class BreakSignal : RuntimeException(null, null, false, false)
    private class ContinueSignal : RuntimeException(null, null, false, false)

    private class Env(val parent: Env? = null) {
        val vars = HashMap<String, Any?>()
        val consts = HashSet<String>()

        fun get(name: String): Any? = when {
            vars.containsKey(name) -> vars[name]
            parent != null -> parent.get(name)
            else -> throw IllegalStateException("Variabel '$name' belum didefinisikan (undefined variable).")
        }

        fun has(name: String): Boolean = vars.containsKey(name) || parent?.has(name) == true

        fun define(name: String, value: Any?, immutable: Boolean) {
            vars[name] = value
            if (immutable) consts.add(name) else consts.remove(name)
        }

        fun assign(name: String, value: Any?) {
            when {
                vars.containsKey(name) -> {
                    if (name in consts) {
                        throw IllegalStateException("Nilai tetap '$name' tidak dapat diubah (immutable const).")
                    }
                    vars[name] = value
                }
                parent != null && parent.has(name) -> parent.assign(name, value)
                else -> vars[name] = value
            }
        }
    }

    private data class MungilFunc(val name: String, val params: List<String>, val body: List<Token>, val closure: Env)

    private enum class TKind { NUM, STR, ID, KW, SYM, EOF }
    private data class Token(val kind: TKind, val text: String, val line: Int)

    private val KEYWORDS = setOf(
        // Indonesian
        "var", "tetap", "fungsi", "akhir", "jika", "maka", "lain", "selama", "untuk", "dalam",
        "langkah", "lakukan", "kembali", "henti", "lanjut", "benar", "salah", "kosong", "dan", "atau", "bukan",
        // English equivalents
        "let", "const", "fn", "end", "if", "then", "else", "elif", "while", "for", "in",
        "step", "do", "return", "break", "continue", "true", "false", "nil", "null", "and", "or", "not"
    )

    fun execute(source: String): ExecutionResult {
        val start = System.currentTimeMillis()
        val stdout = StringBuilder()
        var steps = 0
        var depth = 0

        fun guard() {
            if (++steps > MAX_STEPS) {
                throw IllegalStateException("Eksekusi dihentikan: batas langkah ($MAX_STEPS) terlampaui.")
            }
            if (System.currentTimeMillis() - start > TIMEOUT_MS) {
                throw IllegalStateException("Eksekusi dihentikan: batas waktu (${TIMEOUT_MS}ms) terlampaui.")
            }
        }

        fun emit(line: String) {
            if (stdout.length + line.length + 1 <= MAX_OUTPUT_CHARS) {
                stdout.append(line).append('\n')
            }
        }

        return try {
            require(source.length <= MAX_SOURCE_CHARS) { "Source exceeds max size ($MAX_SOURCE_CHARS chars)." }
            val tokens = tokenize(source)
            val global = Env()
            val builtins = buildBuiltins(::emit)
            val runner = Runner(tokens, builtins, ::guard, { depth }, { depth = it })
            runner.execBlock(global, stopAt = emptySet())
            ExecutionResult(
                language = RuntimeLanguage.MUNGIL,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Mungil (ID/EN Micro-Script)",
                stdout = stdout.toString().trimEnd(),
                stderr = "",
                exitCode = 0,
                elapsedMs = System.currentTimeMillis() - start,
                ok = true
            )
        } catch (e: ReturnSignal) {
            ExecutionResult(
                language = RuntimeLanguage.MUNGIL,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Mungil (ID/EN Micro-Script)",
                stdout = stdout.toString().trimEnd(),
                stderr = "",
                exitCode = 0,
                elapsedMs = System.currentTimeMillis() - start,
                ok = true
            )
        } catch (e: Exception) {
            ExecutionResult(
                language = RuntimeLanguage.MUNGIL,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Mungil (ID/EN Micro-Script)",
                stdout = stdout.toString().trimEnd(),
                stderr = e.message ?: "Mungil runtime error.",
                exitCode = 1,
                elapsedMs = System.currentTimeMillis() - start,
                ok = false
            )
        }
    }

    private fun buildBuiltins(emit: (String) -> Unit): Map<String, (List<Any?>) -> Any?> {
        val printFn: (List<Any?>) -> Any? = { args ->
            emit(formatArguments(args))
            null
        }
        val lenFn: (List<Any?>) -> Any? = { args ->
            when (val x = args.firstOrNull()) {
                is String -> x.length.toDouble()
                is List<*> -> x.size.toDouble()
                else -> 0.0
            }
        }
        val sqrtFn: (List<Any?>) -> Any? = { args ->
            sqrt(max(0.0, toNum(args.firstOrNull())))
        }
        val floorFn: (List<Any?>) -> Any? = { args -> floor(toNum(args.firstOrNull())) }
        val maxFn: (List<Any?>) -> Any? = { args ->
            args.maxOfOrNull(::toNum) ?: 0.0
        }
        val minFn: (List<Any?>) -> Any? = { args ->
            args.minOfOrNull(::toNum) ?: 0.0
        }
        val strFn: (List<Any?>) -> Any? = { args -> formatValue(args.firstOrNull()) }
        val numFn: (List<Any?>) -> Any? = { args -> toNum(args.firstOrNull()) }
        val pushFn: (List<Any?>) -> Any? = { args ->
            @Suppress("UNCHECKED_CAST")
            val list = args.getOrNull(0) as? MutableList<Any?>
                ?: throw IllegalStateException("tambah()/push() membutuhkan daftar (list) sebagai argumen pertama.")
            if (list.size >= MAX_COLLECTION_ITEMS) throw IllegalStateException("List exceeds max size ($MAX_COLLECTION_ITEMS items).")
            list.add(args.getOrNull(1))
            list.size.toDouble()
        }
        val typeFn: (List<Any?>) -> Any? = { args ->
            when (args.firstOrNull()) {
                null -> "kosong"
                is Boolean -> "boolean"
                is Double -> "angka"
                is String -> "teks"
                is List<*> -> "daftar"
                is MungilFunc -> "fungsi"
                else -> "nilai"
            }
        }
        return mapOf(
            "cetak" to printFn, "tulis" to printFn, "print" to printFn,
            "panjang" to lenFn, "len" to lenFn,
            "akar" to sqrtFn, "sqrt" to sqrtFn,
            "bulat" to floorFn, "floor" to floorFn,
            "maks" to maxFn, "max" to maxFn,
            "min" to minFn,
            "abs" to { args -> abs(toNum(args.firstOrNull())) },
            "teks" to strFn, "str" to strFn,
            "angka" to numFn, "num" to numFn,
            "tambah" to pushFn, "push" to pushFn,
            "tipe" to typeFn, "type" to typeFn
        )
    }

    private fun tokenize(src: String): List<Token> {
        val out = ArrayList<Token>(minOf(src.length / 4 + 16, MAX_TOKEN_COUNT))
        var nestingDepth = 0
        fun addToken(token: Token) {
            require(out.size < MAX_TOKEN_COUNT) { "Source exceeds max token count ($MAX_TOKEN_COUNT)." }
            when {
                token.kind == TKind.SYM && token.text in setOf("(", "{", "[") -> {
                    nestingDepth++
                    require(nestingDepth <= MAX_DEPTH) { "Kedalaman sintaks melebihi $MAX_DEPTH tingkat." }
                }
                token.kind == TKind.SYM && token.text in setOf(")", "}", "]") ->
                    nestingDepth = (nestingDepth - 1).coerceAtLeast(0)
                token.kind == TKind.KW && token.text in setOf("jika", "if", "selama", "while", "untuk", "for", "fungsi", "fn") -> {
                    nestingDepth++
                    require(nestingDepth <= MAX_DEPTH) { "Kedalaman blok melebihi $MAX_DEPTH tingkat." }
                }
                token.kind == TKind.KW && token.text in setOf("akhir", "end") ->
                    nestingDepth = (nestingDepth - 1).coerceAtLeast(0)
            }
            out.add(token)
        }
        var i = 0
        var line = 1
        while (i < src.length) {
            val c = src[i]
            when {
                c == '\n' -> { line++; i++ }
                c.isWhitespace() -> i++
                c == '#' || (c == '/' && i + 1 < src.length && src[i + 1] == '/') -> {
                    while (i < src.length && src[i] != '\n') i++
                }
                c == '"' || c == '\'' -> {
                    val quote = c
                    i++
                    val sb = StringBuilder(minOf(MAX_STRING_CHARS, 256))
                    while (i < src.length && src[i] != quote) {
                        require(sb.length < MAX_STRING_CHARS) { "String literal exceeds max size ($MAX_STRING_CHARS chars)." }
                        if (src[i] == '\\' && i + 1 < src.length) {
                            i++
                            sb.append(
                                when (src[i]) {
                                    'n' -> '\n'
                                    't' -> '\t'
                                    'r' -> '\r'
                                    quote -> quote
                                    '\\' -> '\\'
                                    else -> src[i]
                                }
                            )
                        } else {
                            if (src[i] == '\n') line++
                            sb.append(src[i])
                        }
                        i++
                    }
                    if (i >= src.length) throw IllegalStateException("Baris $line: Teks (string) tidak ditutup.")
                    i++
                    addToken(Token(TKind.STR, sb.toString(), line))
                }
                c.isDigit() -> {
                    val start = i
                    while (i < src.length && src[i].isDigit()) i++
                    // Do not swallow `..` range operator as decimal point!
                    if (i < src.length && src[i] == '.' && !(i + 1 < src.length && src[i + 1] == '.')) {
                        i++
                        while (i < src.length && src[i].isDigit()) i++
                    }
                    addToken(Token(TKind.NUM, src.substring(start, i), line))
                }
                c.isLetter() || c == '_' -> {
                    val start = i
                    while (i < src.length && (src[i].isLetterOrDigit() || src[i] == '_')) i++
                    val word = src.substring(start, i)
                    addToken(Token(if (word in KEYWORDS) TKind.KW else TKind.ID, word, line))
                }
                else -> {
                    val two = if (i + 1 < src.length) src.substring(i, i + 2) else ""
                    if (two in TWO_CHAR_SYMS) {
                        addToken(Token(TKind.SYM, two, line))
                        i += 2
                    } else {
                        addToken(Token(TKind.SYM, c.toString(), line))
                        i++
                    }
                }
            }
        }
        addToken(Token(TKind.EOF, "", line))
        return out
    }

    private val TWO_CHAR_SYMS = setOf("..", "==", "!=", "<=", ">=", "&&", "||")

    private class Runner(
        private val tokens: List<Token>,
        private val builtins: Map<String, (List<Any?>) -> Any?>,
        private val guard: () -> Unit,
        private val getDepth: () -> Int,
        private val setDepth: (Int) -> Unit
    ) {
        private var pos = 0

        private fun peek(offset: Int = 0): Token = tokens.getOrElse(pos + offset) { tokens.last() }
        private fun advance(): Token = tokens.getOrElse(pos++) { tokens.last() }
        private fun isKw(vararg kws: String): Boolean = peek().kind == TKind.KW && peek().text in kws
        private fun matchSym(s: String): Boolean =
            if (peek().kind == TKind.SYM && peek().text == s) { pos++; true } else false
        private fun matchKw(vararg kws: String): Boolean = if (isKw(*kws)) { pos++; true } else false

        private fun expectSym(s: String) {
            val t = peek()
            if (t.kind != TKind.SYM || t.text != s) {
                throw IllegalStateException("Baris ${t.line}: Diharapkan '$s', ditemukan '${t.text}'.")
            }
            pos++
        }

        private fun expectIdent(): String {
            val t = peek()
            if (t.kind != TKind.ID) {
                throw IllegalStateException("Baris ${t.line}: Diharapkan nama variabel/fungsi, ditemukan '${t.text}'.")
            }
            pos++
            return t.text
        }

        private fun spawn(slice: List<Token>): Runner = Runner(slice, builtins, guard, getDepth, setDepth)

        fun execBlock(env: Env, stopAt: Set<String>) {
            while (peek().kind != TKind.EOF && !(peek().kind == TKind.KW && peek().text in stopAt)) {
                guard()
                execStmt(env)
            }
        }

        private fun execStmt(env: Env) {
            guard()
            while (matchSym(";")) { /* ignore optional semicolons */ }
            if (peek().kind == TKind.EOF || isKw("akhir", "end", "lain", "else", "elif")) return
            when {
                matchKw("var", "let") -> {
                    val name = expectIdent()
                    expectSym("=")
                    val v = parseExpr(env)
                    env.define(name, v, immutable = false)
                }
                matchKw("tetap", "const") -> {
                    val name = expectIdent()
                    expectSym("=")
                    val v = parseExpr(env)
                    env.define(name, v, immutable = true)
                }
                matchKw("fungsi", "fn") -> {
                    val name = expectIdent()
                    val params = parseParamList()
                    val body = captureBlock()
                    env.define(name, MungilFunc(name, params, body, env), immutable = false)
                }
                matchKw("kembali", "return") -> {
                    val hasVal = peek().kind != TKind.EOF &&
                        !isKw("akhir", "end", "lain", "else", "elif") &&
                        !(peek().kind == TKind.SYM && peek().text == ";")
                    val v = if (hasVal) parseExpr(env) else null
                    throw ReturnSignal(v)
                }
                matchKw("henti", "break") -> throw BreakSignal()
                matchKw("lanjut", "continue") -> throw ContinueSignal()
                isKw("jika", "if") -> execIf(env)
                isKw("selama", "while") -> execWhile(env)
                isKw("untuk", "for") -> execFor(env)
                peek().kind == TKind.ID && peek(1).kind == TKind.SYM && peek(1).text == "=" -> {
                    val name = advance().text
                    advance() // '='
                    env.assign(name, parseExpr(env))
                }
                else -> parseExpr(env)
            }
            matchSym(";")
        }

        private fun parseParamList(): List<String> {
            val params = ArrayList<String>()
            expectSym("(")
            while (peek().kind != TKind.EOF && !(peek().kind == TKind.SYM && peek().text == ")")) {
                params.add(expectIdent())
                if (!matchSym(",")) break
            }
            expectSym(")")
            return params
        }

        private fun captureBlock(): List<Token> {
            val out = ArrayList<Token>()
            var nesting = 1
            while (peek().kind != TKind.EOF) {
                val t = advance()
                if (t.kind == TKind.KW) {
                    when (t.text) {
                        "jika", "if", "selama", "while", "untuk", "for", "fungsi", "fn" -> nesting++
                        "akhir", "end" -> {
                            nesting--
                            if (nesting == 0) {
                                out.add(Token(TKind.EOF, "", t.line))
                                return out
                            }
                        }
                    }
                }
                out.add(t)
            }
            throw IllegalStateException("Baris ${peek().line}: Blok tidak ditutup dengan 'akhir' / 'end'.")
        }

        private fun execIf(env: Env) {
            matchKw("jika", "if")
            val branches = ArrayList<Pair<List<Token>, List<Token>>>()
            var elseBody: List<Token>? = null

            var cond = captureUntilKw(setOf("maka", "then"))
            matchKw("maka", "then")
            branches.add(cond to captureBranchBody())

            while (isKw("elif") || (isKw("lain", "else") && peek(1).kind == TKind.KW && peek(1).text in setOf("jika", "if"))) {
                if (!matchKw("elif")) {
                    pos += 2 // consume `lain jika` / `else if`
                }
                cond = captureUntilKw(setOf("maka", "then"))
                matchKw("maka", "then")
                branches.add(cond to captureBranchBody())
            }
            if (matchKw("lain", "else")) {
                elseBody = captureBranchBody()
            }
            if (!matchKw("akhir", "end")) {
                throw IllegalStateException("Baris ${peek().line}: Diharapkan 'akhir' atau 'end' untuk menutup jika/if.")
            }

            for ((cTokens, bTokens) in branches) {
                if (isTruthy(spawn(cTokens).parseExpr(env))) {
                    spawn(bTokens).execBlock(Env(env), emptySet())
                    return
                }
            }
            elseBody?.let { spawn(it).execBlock(Env(env), emptySet()) }
        }

        private fun captureUntilKw(stop: Set<String>): List<Token> {
            val out = ArrayList<Token>()
            while (peek().kind != TKind.EOF && !(peek().kind == TKind.KW && peek().text in stop)) {
                out.add(advance())
            }
            out.add(Token(TKind.EOF, "", peek().line))
            return out
        }

        private fun captureBranchBody(): List<Token> {
            val out = ArrayList<Token>()
            var nesting = 0
            while (peek().kind != TKind.EOF) {
                val t = peek()
                if (t.kind == TKind.KW) {
                    if (nesting == 0 && t.text in setOf("akhir", "end", "lain", "else", "elif")) {
                        out.add(Token(TKind.EOF, "", t.line))
                        return out
                    }
                    when (t.text) {
                        "jika", "if", "selama", "while", "untuk", "for", "fungsi", "fn" -> nesting++
                        "akhir", "end" -> if (nesting > 0) nesting--
                    }
                }
                out.add(advance())
            }
            throw IllegalStateException("Baris ${peek().line}: Diharapkan 'akhir' atau 'end'.")
        }

        private fun execWhile(env: Env) {
            matchKw("selama", "while")
            val condTokens = captureUntilKw(setOf("lakukan", "do"))
            if (!matchKw("lakukan", "do")) {
                throw IllegalStateException("Baris ${peek().line}: Diharapkan 'lakukan' atau 'do'.")
            }
            val bodyTokens = captureBlock()
            while (isTruthy(spawn(condTokens).parseExpr(env))) {
                guard()
                try {
                    spawn(bodyTokens).execBlock(Env(env), emptySet())
                } catch (_: BreakSignal) {
                    break
                } catch (_: ContinueSignal) {
                    continue
                }
            }
        }

        private fun execFor(env: Env) {
            matchKw("untuk", "for")
            val iterName = expectIdent()
            if (matchKw("dalam", "in")) {
                val colTokens = captureUntilKw(setOf("lakukan", "do"))
                if (!matchKw("lakukan", "do")) {
                    throw IllegalStateException("Baris ${peek().line}: Diharapkan 'lakukan' atau 'do'.")
                }
                val bodyTokens = captureBlock()
                val collection = spawn(colTokens).parseExpr(env)
                val items: List<Any?> = when (collection) {
                    is List<*> -> collection
                    is String -> collection.map { it.toString() }
                    else -> throw IllegalStateException("Perulangan 'dalam/in' membutuhkan daftar atau teks.")
                }
                for (item in items) {
                    guard()
                    val loopEnv = Env(env)
                    loopEnv.define(iterName, item, immutable = false)
                    try {
                        spawn(bodyTokens).execBlock(loopEnv, emptySet())
                    } catch (_: BreakSignal) {
                        break
                    } catch (_: ContinueSignal) {
                        continue
                    }
                }
                return
            }

            expectSym("=")
            val startVal = toNum(parseAdd(env))
            expectSym("..")
            val endVal = toNum(parseAdd(env))
            val stepVal = if (matchKw("langkah", "step")) toNum(parseExpr(env)) else 1.0
            if (stepVal == 0.0) throw IllegalStateException("Langkah perulangan tidak boleh 0.")
            if (!matchKw("lakukan", "do")) {
                throw IllegalStateException("Baris ${peek().line}: Diharapkan 'lakukan' atau 'do'.")
            }
            val bodyTokens = captureBlock()

            var cur = startVal
            while (if (stepVal > 0) cur <= endVal else cur >= endVal) {
                guard()
                val loopEnv = Env(env)
                loopEnv.define(iterName, cur, immutable = false)
                try {
                    spawn(bodyTokens).execBlock(loopEnv, emptySet())
                } catch (_: BreakSignal) {
                    break
                } catch (_: ContinueSignal) {
                    cur += stepVal
                    continue
                }
                cur += stepVal
            }
        }

        private fun parseExpr(env: Env): Any? = parseOr(env)

        private fun parseOr(env: Env): Any? {
            var v = parseAnd(env)
            while (matchKw("atau", "or") || matchSym("||")) {
                val r = parseAnd(env)
                v = isTruthy(v) || isTruthy(r)
            }
            return v
        }

        private fun parseAnd(env: Env): Any? {
            var v = parseEq(env)
            while (matchKw("dan", "and") || matchSym("&&")) {
                val r = parseEq(env)
                v = isTruthy(v) && isTruthy(r)
            }
            return v
        }

        private fun parseEq(env: Env): Any? {
            var v = parseCmp(env)
            while (peek().kind == TKind.SYM && peek().text in setOf("==", "!=")) {
                val op = advance().text
                val r = parseCmp(env)
                v = if (op == "==") valuesEqual(v, r) else !valuesEqual(v, r)
            }
            return v
        }

        private fun parseCmp(env: Env): Any? {
            var v = parseConcat(env)
            while (peek().kind == TKind.SYM && peek().text in setOf("<", "<=", ">", ">=")) {
                val op = advance().text
                val r = parseConcat(env)
                val a = toNum(v)
                val b = toNum(r)
                v = when (op) {
                    "<" -> a < b
                    "<=" -> a <= b
                    ">" -> a > b
                    else -> a >= b
                }
            }
            return v
        }

        private fun parseConcat(env: Env): Any? {
            var v = parseAdd(env)
            while (peek().kind == TKind.SYM && peek().text == "..") {
                pos++
                val r = parseAdd(env)
                v = concatText(v, r)
            }
            return v
        }

        private fun parseAdd(env: Env): Any? {
            var v = parseMul(env)
            while (peek().kind == TKind.SYM && peek().text in setOf("+", "-")) {
                val op = advance().text
                val r = parseMul(env)
                v = if (op == "+") {
                    if (v is String || r is String) concatText(v, r)
                    else toNum(v) + toNum(r)
                } else {
                    toNum(v) - toNum(r)
                }
            }
            return v
        }

        private fun parseMul(env: Env): Any? {
            var v = parseUnary(env)
            while (peek().kind == TKind.SYM && peek().text in setOf("*", "/", "%")) {
                val op = advance().text
                val r = parseUnary(env)
                val a = toNum(v)
                val b = toNum(r)
                v = when (op) {
                    "*" -> a * b
                    "/" -> {
                        if (b == 0.0) throw IllegalStateException("Pembagian dengan nol (division by zero).")
                        a / b
                    }
                    else -> {
                        if (b == 0.0) throw IllegalStateException("Modulo dengan nol (modulo by zero).")
                        a % b
                    }
                }
            }
            return v
        }

        private fun parseUnary(env: Env): Any? = when {
            matchKw("bukan", "not") || matchSym("!") -> !isTruthy(parseUnary(env))
            matchSym("-") -> -toNum(parseUnary(env))
            else -> parsePostfix(env)
        }

        private fun parsePostfix(env: Env): Any? {
            var v = parsePrimary(env)
            while (peek().kind == TKind.SYM && peek().text == "[") {
                pos++
                val idx = toNum(parseExpr(env)).toInt()
                expectSym("]")
                v = when (v) {
                    is List<*> -> v.getOrNull(idx)
                    is String -> v.getOrNull(idx)?.toString()
                    else -> throw IllegalStateException("Nilai tidak bisa diindeks (not indexable).")
                }
            }
            return v
        }

        private fun parsePrimary(env: Env): Any? {
            val t = peek()
            return when {
                t.kind == TKind.NUM -> { pos++; t.text.toDoubleOrNull() ?: 0.0 }
                t.kind == TKind.STR -> { pos++; t.text }
                t.kind == TKind.KW && (t.text == "benar" || t.text == "true") -> { pos++; true }
                t.kind == TKind.KW && (t.text == "salah" || t.text == "false") -> { pos++; false }
                t.kind == TKind.KW && (t.text == "kosong" || t.text == "nil" || t.text == "null") -> { pos++; null }
                t.kind == TKind.SYM && t.text == "(" -> {
                    pos++
                    val inner = parseExpr(env)
                    expectSym(")")
                    inner
                }
                t.kind == TKind.SYM && t.text == "[" -> {
                    pos++
                    val list = ArrayList<Any?>()
                    while (peek().kind != TKind.EOF && !(peek().kind == TKind.SYM && peek().text == "]")) {
                        if (list.size >= MAX_COLLECTION_ITEMS) throw IllegalStateException("List exceeds max size ($MAX_COLLECTION_ITEMS items).")
                        list.add(parseExpr(env))
                        if (!matchSym(",")) break
                    }
                    expectSym("]")
                    list
                }
                t.kind == TKind.ID -> {
                    val name = advance().text
                    if (peek().kind == TKind.SYM && peek().text == "(") {
                        val args = parseArgList(env)
                        invoke(name, args, env)
                    } else {
                        env.get(name)
                    }
                }
                else -> throw IllegalStateException("Baris ${t.line}: Token tidak terduga '${t.text}'.")
            }
        }

        private fun parseArgList(env: Env): List<Any?> {
            val args = ArrayList<Any?>()
            expectSym("(")
            while (peek().kind != TKind.EOF && !(peek().kind == TKind.SYM && peek().text == ")")) {
                if (args.size >= MAX_CALL_ARGUMENTS) throw IllegalStateException("Call exceeds max arguments ($MAX_CALL_ARGUMENTS).")
                args.add(parseExpr(env))
                if (!matchSym(",")) break
            }
            expectSym(")")
            return args
        }

        private fun invoke(name: String, args: List<Any?>, env: Env): Any? {
            builtins[name]?.let { return it(args) }
            val fn = env.get(name) as? MungilFunc
                ?: throw IllegalStateException("Fungsi '$name' tidak ditemukan.")
            val depth = getDepth()
            if (depth >= MAX_DEPTH) {
                throw IllegalStateException("Eksekusi dihentikan: kedalaman rekursi ($MAX_DEPTH) terlampaui.")
            }
            setDepth(depth + 1)
            val callEnv = Env(fn.closure)
            fn.params.forEachIndexed { i, p -> callEnv.define(p, args.getOrNull(i), immutable = false) }
            return try {
                spawn(fn.body).execBlock(callEnv, emptySet())
                null
            } catch (ret: ReturnSignal) {
                ret.value
            } finally {
                setDepth(depth)
            }
        }
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null, false -> false
        is Double -> v != 0.0
        is String -> v.isNotEmpty()
        else -> true
    }

    private fun toNum(v: Any?): Double = when (v) {
        is Double -> v
        is Number -> v.toDouble()
        is Boolean -> if (v) 1.0 else 0.0
        is String -> v.trim().toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    private fun valuesEqual(a: Any?, b: Any?): Boolean = when {
        a is Number && b is Number -> a.toDouble() == b.toDouble()
        else -> a == b
    }

    private fun concatText(left: Any?, right: Any?): String {
        val first = formatValue(left, MAX_STRING_CHARS)
        val remaining = (MAX_STRING_CHARS - first.length).coerceAtLeast(0)
        return first + formatValue(right, remaining)
    }

    private fun formatArguments(args: List<Any?>): String = buildString(MAX_OUTPUT_CHARS) {
        args.take(MAX_CALL_ARGUMENTS).forEach { arg ->
            if (length >= MAX_OUTPUT_CHARS) return@forEach
            if (isNotEmpty()) append(' ')
            append(formatValue(arg, MAX_OUTPUT_CHARS - length))
        }
    }

    private fun formatValue(value: Any?, budget: Int = MAX_STRING_CHARS, depth: Int = 0): String {
        if (budget <= 0) return ""
        if (depth >= MAX_FORMAT_DEPTH && value is List<*>) return "[…]".take(budget)
        return when (value) {
            null -> "kosong"
            
            is Double -> if (value.isFinite() && value == floor(value) && abs(value) < 1e15) value.toLong().toString() else value.toString()
            is Boolean -> if (value) "benar" else "salah"
            is String -> value.take(budget)
            is List<*> -> buildString(minOf(budget, 256)) {
                append('[')
                var first = true
                for (item in value.take(MAX_COLLECTION_ITEMS)) {
                    if (length >= budget - 1) break
                    if (!first) append(", ")
                    first = false
                    append(formatValue(item, (budget - length - 1).coerceAtLeast(0), depth + 1))
                }
                if (value.size > MAX_COLLECTION_ITEMS && length < budget - 1) append(", …")
                if (length < budget) append(']')
            }.take(budget)
            else -> value.toString().take(budget)
        }
    }
}
