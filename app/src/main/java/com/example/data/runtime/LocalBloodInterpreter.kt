package com.example.data.runtime

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Lightweight, zero-dependency, pure-Kotlin subset interpreter for the Blood programming language
 * (https://blood-lang.org), focused on algebraic effects and handlers (`effect`, `deep handler`,
 * `with ... handle { ... }`, `perform`, `resume`, `fn` with optional `/ {Effect}` annotations).
 *
 * This is a bounded on-device educational/sandbox subset — NOT the native LLVM Blood compiler.
 * Enforces strict step, recursion depth, output size, and wall-clock limits for low-entry phones.
 */
object LocalBloodInterpreter {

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
    private class AbortSignal(val handlerId: Int, val value: Any?) : RuntimeException(null, null, false, false)
    private class ResumeSignal(val value: Any?) : RuntimeException(null, null, false, false)

    private class Env(val parent: Env? = null) {
        val vars = HashMap<String, Any?>()
        val mutables = HashSet<String>()

        fun get(name: String): Any? = when {
            vars.containsKey(name) -> vars[name]
            parent != null -> parent.get(name)
            else -> throw IllegalStateException("Undefined identifier '$name'.")
        }

        fun has(name: String): Boolean = vars.containsKey(name) || parent?.has(name) == true

        fun define(name: String, value: Any?, mutable: Boolean) {
            vars[name] = value
            if (mutable) mutables.add(name) else mutables.remove(name)
        }

        fun assign(name: String, value: Any?) {
            when {
                vars.containsKey(name) -> {
                    if (!mutables.contains(name)) {
                        throw IllegalStateException("Cannot assign to immutable binding '$name'. Use 'let mut'.")
                    }
                    vars[name] = value
                }
                parent != null -> parent.assign(name, value)
                else -> throw IllegalStateException("Cannot assign to undefined variable '$name'.")
            }
        }
    }

    private data class BloodFunc(val name: String, val params: List<String>, val body: List<Token>, val closure: Env)
    private data class HandlerOp(val name: String, val params: List<String>, val body: List<Token>)
    private data class StateField(val name: String, val mutable: Boolean, val defaultExpr: List<Token>?)
    private data class HandlerDef(
        val name: String,
        val effectName: String?,
        val stateFields: List<StateField>,
        val returnParam: String?,
        val returnBody: List<Token>?,
        val ops: Map<String, HandlerOp>
    )

    private class ActiveHandler(
        val id: Int,
        val def: HandlerDef,
        val stateEnv: Env,
        val opClosure: Env
    )

    private enum class TKind { INT, FLOAT, STR, ID, KW, SYM, EOF }
    private data class Token(val kind: TKind, val text: String, val line: Int)

    private val KEYWORDS = setOf(
        "effect", "handler", "deep", "shallow", "for", "with", "handle", "perform", "resume",
        "op", "fn", "let", "mut", "return", "if", "else", "while", "break", "continue",
        "true", "false"
    )

    fun execute(source: String): ExecutionResult {
        val start = System.currentTimeMillis()
        val stdout = StringBuilder()
        var steps = 0
        var depth = 0
        var nextHandlerId = 1

        fun guard() {
            if (++steps > MAX_STEPS) {
                throw IllegalStateException("Execution halted: step budget ($MAX_STEPS) exceeded.")
            }
            if (System.currentTimeMillis() - start > TIMEOUT_MS) {
                throw IllegalStateException("Execution halted: timeout (${TIMEOUT_MS}ms) exceeded.")
            }
        }

        fun emit(text: String, newline: Boolean) {
            val remaining = MAX_OUTPUT_CHARS - stdout.length
            if (remaining <= 0) return
            stdout.append(text.take(remaining))
            if (newline && stdout.length < MAX_OUTPUT_CHARS) stdout.append('\n')
        }

        return try {
            require(source.length <= MAX_SOURCE_CHARS) { "Source exceeds max size ($MAX_SOURCE_CHARS chars)." }
            val tokens = tokenize(source)
            val global = Env()
            val handlers = HashMap<String, HandlerDef>()
            val effects = HashSet<String>()
            val handlerStack = ArrayDeque<ActiveHandler>()
            val builtins = buildBuiltins(::emit)

            val runner = Runner(
                tokens = tokens,
                global = global,
                handlers = handlers,
                effects = effects,
                handlerStack = handlerStack,
                builtins = builtins,
                guard = ::guard,
                getDepth = { depth },
                setDepth = { depth = it },
                allocHandlerId = { nextHandlerId++ }
            )
            runner.execProgram()
            ExecutionResult(
                language = RuntimeLanguage.BLOOD,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Blood Subset (Algebraic Effects)",
                stdout = stdout.toString().trimEnd(),
                stderr = "",
                exitCode = 0,
                elapsedMs = System.currentTimeMillis() - start,
                ok = true
            )
        } catch (e: ReturnSignal) {
            ExecutionResult(
                language = RuntimeLanguage.BLOOD,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Blood Subset (Algebraic Effects)",
                stdout = stdout.toString().trimEnd(),
                stderr = "",
                exitCode = 0,
                elapsedMs = System.currentTimeMillis() - start,
                ok = true
            )
        } catch (e: Exception) {
            ExecutionResult(
                language = RuntimeLanguage.BLOOD,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Blood Subset (Algebraic Effects)",
                stdout = stdout.toString().trimEnd(),
                stderr = e.message ?: "Blood runtime error.",
                exitCode = 1,
                elapsedMs = System.currentTimeMillis() - start,
                ok = false
            )
        }
    }

    private fun buildBuiltins(emit: (String, Boolean) -> Unit): Map<String, (List<Any?>) -> Any?> = mapOf(
        "println_int" to { args ->
            val v = args.firstOrNull()
            emit(formatNumber(toDouble(v)), true)
            Unit
        },
        "println_str" to { args ->
            emit(args.firstOrNull()?.let(::formatValue).orEmpty(), true)
            Unit
        },
        "println" to { args ->
            emit(formatArguments(args), true)
            Unit
        },
        "print" to { args ->
            emit(formatArguments(args), false)
            Unit
        },
        "int" to { args -> toDouble(args.firstOrNull()).toLong() },
        "float" to { args -> toDouble(args.firstOrNull()) },
        "str" to { args -> formatValue(args.firstOrNull()) },
        "len" to { args ->
            when (val x = args.firstOrNull()) {
                is String -> x.length.toLong()
                is List<*> -> x.size.toLong()
                else -> 0L
            }
        },
        "abs" to { args -> abs(toDouble(args.firstOrNull())) },
        "min" to { args -> min(toDouble(args.getOrNull(0)), toDouble(args.getOrNull(1))) },
        "max" to { args -> max(toDouble(args.getOrNull(0)), toDouble(args.getOrNull(1))) },
        "sqrt" to { args -> sqrt(max(0.0, toDouble(args.firstOrNull()))) },
        "floor" to { args -> floor(toDouble(args.firstOrNull())).toLong() },
        "ceil" to { args -> ceil(toDouble(args.firstOrNull())).toLong() },
        "push" to { args ->
            @Suppress("UNCHECKED_CAST")
            val list = args.getOrNull(0) as? MutableList<Any?>
                ?: throw IllegalStateException("push() expects an array as first argument.")
            if (list.size >= MAX_COLLECTION_ITEMS) throw IllegalStateException("List exceeds max size ($MAX_COLLECTION_ITEMS items).")
            list.add(args.getOrNull(1))
            list.size.toLong()
        }
    )

    private fun tokenize(src: String): List<Token> {
        val out = ArrayList<Token>(minOf(src.length / 4 + 16, MAX_TOKEN_COUNT))
        var nestingDepth = 0
        fun addToken(token: Token) {
            require(out.size < MAX_TOKEN_COUNT) { "Source exceeds max token count ($MAX_TOKEN_COUNT)." }
            if (token.kind == TKind.SYM) {
                when (token.text) {
                    "(", "{", "[" -> {
                        nestingDepth++
                        require(nestingDepth <= MAX_DEPTH) { "Syntax nesting exceeds $MAX_DEPTH levels." }
                    }
                    ")", "}", "]" -> nestingDepth = (nestingDepth - 1).coerceAtLeast(0)
                }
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
                c == '/' && i + 1 < src.length && src[i + 1] == '/' -> {
                    i += 2
                    while (i < src.length && src[i] != '\n') i++
                }
                c == '/' && i + 1 < src.length && src[i + 1] == '*' -> {
                    i += 2
                    while (i + 1 < src.length && !(src[i] == '*' && src[i + 1] == '/')) {
                        if (src[i] == '\n') line++
                        i++
                    }
                    if (i + 1 >= src.length) throw IllegalStateException("Line $line: Unterminated block comment.")
                    i += 2
                }
                c == '"' -> {
                    i++
                    val sb = StringBuilder(minOf(MAX_STRING_CHARS, 256))
                    while (i < src.length && src[i] != '"') {
                        require(sb.length < MAX_STRING_CHARS) { "String literal exceeds max size ($MAX_STRING_CHARS chars)." }
                        if (src[i] == '\\' && i + 1 < src.length) {
                            i++
                            sb.append(
                                when (src[i]) {
                                    'n' -> '\n'
                                    't' -> '\t'
                                    'r' -> '\r'
                                    '"' -> '"'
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
                    if (i >= src.length) throw IllegalStateException("Line $line: Unterminated string literal.")
                    i++
                    addToken(Token(TKind.STR, sb.toString(), line))
                }
                c.isDigit() -> {
                    val start = i
                    var isFloat = false
                    while (i < src.length && src[i].isDigit()) i++
                    if (i + 1 < src.length && src[i] == '.' && src[i + 1].isDigit()) {
                        isFloat = true
                        i++
                        while (i < src.length && src[i].isDigit()) i++
                    }
                    addToken(Token(if (isFloat) TKind.FLOAT else TKind.INT, src.substring(start, i), line))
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

    private val TWO_CHAR_SYMS = setOf(
        "->", "==", "!=", "<=", ">=", "&&", "||", "+=", "-=", "*=", "/=", "%="
    )

    private class Runner(
        private val tokens: List<Token>,
        private val global: Env,
        private val handlers: MutableMap<String, HandlerDef>,
        private val effects: MutableSet<String>,
        private val handlerStack: ArrayDeque<ActiveHandler>,
        private val builtins: Map<String, (List<Any?>) -> Any?>,
        private val guard: () -> Unit,
        private val getDepth: () -> Int,
        private val setDepth: (Int) -> Unit,
        private val allocHandlerId: () -> Int
    ) {
        private var pos = 0

        private fun peek(offset: Int = 0): Token =
            tokens.getOrElse(pos + offset) { tokens.last() }

        private fun advance(): Token = tokens.getOrElse(pos++) { tokens.last() }

        private fun matchSym(s: String): Boolean =
            if (peek().kind == TKind.SYM && peek().text == s) { pos++; true } else false

        private fun matchKw(k: String): Boolean =
            if (peek().kind == TKind.KW && peek().text == k) { pos++; true } else false

        private fun expectSym(s: String) {
            val t = peek()
            if (t.kind != TKind.SYM || t.text != s) {
                throw IllegalStateException("Line ${t.line}: Expected '$s' but found '${t.text}'.")
            }
            pos++
        }

        private fun expectIdent(): String {
            val t = peek()
            if (t.kind != TKind.ID && t.kind != TKind.KW) {
                throw IllegalStateException("Line ${t.line}: Expected identifier but found '${t.text}'.")
            }
            pos++
            return t.text
        }

        private fun skipOptionalType() {
            // Skip `: Type`, `: [Type]`, `: ()` cleanly until delimiter.
            if (!matchSym(":")) return
            var angle = 0
            var paren = 0
            var bracket = 0
            while (peek().kind != TKind.EOF) {
                val t = peek()
                when {
                    t.kind == TKind.SYM && t.text == "<" -> { angle++; pos++ }
                    t.kind == TKind.SYM && t.text == ">" && angle > 0 -> { angle--; pos++ }
                    t.kind == TKind.SYM && t.text == "(" -> { paren++; pos++ }
                    t.kind == TKind.SYM && t.text == ")" -> {
                        if (paren > 0) { paren--; pos++ } else return
                    }
                    t.kind == TKind.SYM && t.text == "[" -> { bracket++; pos++ }
                    t.kind == TKind.SYM && t.text == "]" -> {
                        if (bracket > 0) { bracket--; pos++ } else return
                    }
                    angle == 0 && paren == 0 && bracket == 0 &&
                        t.kind == TKind.SYM && t.text in setOf(",", "=", ";", "{", "->", "/") -> return
                    else -> pos++
                }
            }
        }

        private fun skipBalancedBlock(): List<Token> {
            expectSym("{")
            val start = pos
            var depth = 1
            while (depth > 0 && peek().kind != TKind.EOF) {
                val t = advance()
                if (t.kind == TKind.SYM && t.text == "{") depth++
                else if (t.kind == TKind.SYM && t.text == "}") depth--
            }
            if (depth != 0) throw IllegalStateException("Line ${peek().line}: Unclosed '{' block.")
            val slice = tokens.subList(start, pos - 1).toMutableList()
            slice.add(Token(TKind.EOF, "", tokens[pos - 1].line))
            return slice
        }

        private fun captureUntil(terminators: Set<String>): List<Token> {
            val out = ArrayList<Token>()
            var p = 0
            var b = 0
            var br = 0
            while (peek().kind != TKind.EOF) {
                val t = peek()
                if (p == 0 && b == 0 && br == 0 && t.kind == TKind.SYM && t.text in terminators) break
                if (t.kind == TKind.SYM) {
                    when (t.text) {
                        "(" -> p++
                        ")" -> if (p > 0) p--
                        "{" -> b++
                        "}" -> if (b > 0) b--
                        "[" -> br++
                        "]" -> if (br > 0) br--
                    }
                }
                out.add(advance())
            }
            out.add(Token(TKind.EOF, "", peek().line))
            return out
        }

        private fun spawn(slice: List<Token>): Runner = Runner(
            slice, global, handlers, effects, handlerStack, builtins, guard, getDepth, setDepth, allocHandlerId
        )

        fun execProgram() {
            // Pass 1: hoist top-level effect, handler, and fn declarations
            val saved = pos
            while (peek().kind != TKind.EOF) {
                guard()
                when {
                    peek().kind == TKind.KW && peek().text == "effect" -> parseEffectDecl()
                    peek().kind == TKind.KW && (peek().text == "deep" || peek().text == "shallow" || peek().text == "handler") ->
                        parseHandlerDecl()
                    peek().kind == TKind.KW && peek().text == "fn" -> parseFnDecl(global)
                    else -> pos++
                }
            }
            pos = saved

            // Pass 2: execute top-level statements
            while (peek().kind != TKind.EOF) {
                guard()
                when {
                    peek().kind == TKind.KW && peek().text == "effect" -> parseEffectDecl()
                    peek().kind == TKind.KW && (peek().text == "deep" || peek().text == "shallow" || peek().text == "handler") ->
                        parseHandlerDecl()
                    peek().kind == TKind.KW && peek().text == "fn" -> parseFnDecl(global)
                    else -> execStmt(global)
                }
            }

            // If user defined `fn main()`, invoke it automatically (matches blood-lang.org convention)
            if (global.has("main")) {
                (global.get("main") as? BloodFunc)?.let { callFunc(it, emptyList()) }
            }
        }

        private fun parseEffectDecl() {
            matchKw("effect")
            val name = expectIdent()
            effects.add(name)
            if (peek().kind == TKind.SYM && peek().text == "{") {
                skipBalancedBlock()
            }
        }

        private fun parseHandlerDecl() {
            matchKw("deep") || matchKw("shallow")
            if (!matchKw("handler")) {
                throw IllegalStateException("Line ${peek().line}: Expected 'handler'.")
            }
            val name = expectIdent()
            val effectName = if (matchKw("for")) expectIdent() else null
            expectSym("{")
            val stateFields = ArrayList<StateField>()
            val ops = HashMap<String, HandlerOp>()
            var returnParam: String? = null
            var returnBody: List<Token>? = null

            while (peek().kind != TKind.EOF && !(peek().kind == TKind.SYM && peek().text == "}")) {
                guard()
                when {
                    matchKw("let") -> {
                        val isMut = matchKw("mut")
                        val fieldName = expectIdent()
                        skipOptionalType()
                        val defaultExpr = if (matchSym("=")) captureUntil(setOf(";")) else null
                        matchSym(";")
                        stateFields.add(StateField(fieldName, isMut, defaultExpr))
                    }
                    matchKw("return") -> {
                        val param = if (matchSym("(")) {
                            val p = expectIdent()
                            skipOptionalType()
                            expectSym(")")
                            p
                        } else "x"
                        returnParam = param
                        returnBody = skipBalancedBlock()
                    }
                    matchKw("op") -> {
                        val opName = expectIdent()
                        val params = parseParamList()
                        skipOptionalType()
                        val body = skipBalancedBlock()
                        ops[opName] = HandlerOp(opName, params, body)
                    }
                    matchSym(";") -> {}
                    else -> {
                        // Allow shorthand op without `op` keyword if followed by `(`
                        val opName = expectIdent()
                        val params = parseParamList()
                        skipOptionalType()
                        val body = skipBalancedBlock()
                        ops[opName] = HandlerOp(opName, params, body)
                    }
                }
            }
            expectSym("}")
            handlers[name] = HandlerDef(name, effectName, stateFields, returnParam, returnBody, ops)
        }

        private fun parseFnDecl(env: Env) {
            matchKw("fn")
            val name = expectIdent()
            val params = parseParamList()
            if (matchSym("->")) {
                skipReturnTypeAndEffects()
            }
            if (matchSym("/")) {
                if (peek().kind == TKind.SYM && peek().text == "{") {
                    skipBalancedBlock()
                } else {
                    expectIdent()
                }
            }
            val body = skipBalancedBlock()
            env.define(name, BloodFunc(name, params, body, env), mutable = false)
        }

        private fun parseParamList(): List<String> {
            val params = ArrayList<String>()
            expectSym("(")
            while (peek().kind != TKind.EOF && !(peek().kind == TKind.SYM && peek().text == ")")) {
                val p = expectIdent()
                skipOptionalType()
                params.add(p)
                if (!matchSym(",")) break
            }
            expectSym(")")
            return params
        }

        private fun skipReturnTypeAndEffects() {
            var paren = 0
            var brace = 0
            var angle = 0
            while (peek().kind != TKind.EOF) {
                val t = peek()
                if (paren == 0 && brace == 0 && angle == 0 && t.kind == TKind.SYM && (t.text == "{" || t.text == "/")) return
                if (t.kind == TKind.SYM) {
                    when (t.text) {
                        "(" -> paren++
                        ")" -> if (paren > 0) paren--
                        "{" -> brace++
                        "}" -> if (brace > 0) brace--
                        "<" -> angle++
                        ">" -> if (angle > 0) angle--
                    }
                }
                pos++
            }
        }

        private fun execBlock(env: Env): Any? {
            val inner = Env(env)
            var last: Any? = Unit
            while (peek().kind != TKind.EOF) {
                guard()
                last = execStmt(inner)
            }
            return last
        }

        private fun execStmt(env: Env): Any? {
            guard()
            while (matchSym(";")) { /* skip empty */ }
            val t = peek()
            if (t.kind == TKind.EOF || (t.kind == TKind.SYM && t.text == "}")) return Unit
            return when {
                t.kind == TKind.KW && t.text == "fn" -> { parseFnDecl(env); Unit }
                t.kind == TKind.KW && t.text == "let" -> {
                    pos++
                    val isMut = matchKw("mut")
                    val name = expectIdent()
                    skipOptionalType()
                    val value = if (matchSym("=")) parseExpr(env) else Unit
                    matchSym(";")
                    env.define(name, value, isMut)
                    Unit
                }
                t.kind == TKind.KW && t.text == "return" -> {
                    pos++
                    val v = if (peek().kind == TKind.SYM && (peek().text == ";" || peek().text == "}")) {
                        Unit
                    } else if (peek().kind == TKind.EOF) {
                        Unit
                    } else {
                        parseExpr(env)
                    }
                    matchSym(";")
                    throw ReturnSignal(v)
                }
                t.kind == TKind.KW && t.text == "break" -> { pos++; matchSym(";"); throw BreakSignal() }
                t.kind == TKind.KW && t.text == "continue" -> { pos++; matchSym(";"); throw ContinueSignal() }
                t.kind == TKind.KW && t.text == "if" -> execIf(env)
                t.kind == TKind.KW && t.text == "while" -> { execWhile(env); Unit }
                t.kind == TKind.KW && t.text == "with" -> {
                    val v = evalWithHandle(env)
                    matchSym(";")
                    v
                }
                else -> {
                    val v = parseExpr(env)
                    matchSym(";")
                    v
                }
            }
        }

        private fun execIf(env: Env): Any? {
            matchKw("if")
            val cond = isTruthy(parseExpr(env))
            val thenBlock = skipBalancedBlock()
            val elseResult: Any? = if (matchKw("else")) {
                if (peek().kind == TKind.KW && peek().text == "if") {
                    if (!cond) execIf(env) else { skipIfTail(); Unit }
                } else {
                    val elseBlock = skipBalancedBlock()
                    if (!cond) spawn(elseBlock).execBlock(env) else Unit
                }
            } else Unit
            return if (cond) spawn(thenBlock).execBlock(env) else elseResult
        }

        private fun skipIfTail() {
            matchKw("if")
            while (peek().kind != TKind.EOF && !(peek().kind == TKind.SYM && peek().text == "{")) pos++
            skipBalancedBlock()
            if (matchKw("else")) {
                if (peek().kind == TKind.KW && peek().text == "if") skipIfTail()
                else skipBalancedBlock()
            }
        }

        private fun execWhile(env: Env) {
            matchKw("while")
            val condTokens = captureUntil(setOf("{"))
            val bodyTokens = skipBalancedBlock()
            while (isTruthy(spawn(condTokens).parseExpr(env))) {
                guard()
                try {
                    spawn(bodyTokens).execBlock(env)
                } catch (_: BreakSignal) {
                    break
                } catch (_: ContinueSignal) {
                    continue
                }
            }
        }

        private fun evalWithHandle(env: Env): Any? {
            matchKw("with")
            val handlerName = expectIdent()
            val def = handlers[handlerName]
                ?: throw IllegalStateException("Line ${peek().line}: Unknown handler '$handlerName'.")

            val stateEnv = Env(global)
            // Seed defaults
            def.stateFields.forEach { field ->
                val defaultVal = field.defaultExpr?.let { spawn(it).parseExpr(env) } ?: 0L
                stateEnv.define(field.name, defaultVal, mutable = field.mutable)
            }
            // Optional state initializer block: `with Counter { count: 10 }` or `with Counter(10)`
            when {
                matchSym("{") -> {
                    while (peek().kind != TKind.EOF && !(peek().kind == TKind.SYM && peek().text == "}")) {
                        val field = expectIdent()
                        if (!matchSym(":") && !matchSym("=")) {
                            throw IllegalStateException("Line ${peek().line}: Expected ':' or '=' in handler initializer.")
                        }
                        val v = parseExpr(env)
                        stateEnv.define(field, v, mutable = true)
                        matchSym(",") || matchSym(";")
                    }
                    expectSym("}")
                }
                matchSym("(") -> {
                    var idx = 0
                    while (peek().kind != TKind.EOF && !(peek().kind == TKind.SYM && peek().text == ")")) {
                        val v = parseExpr(env)
                        def.stateFields.getOrNull(idx)?.let { stateEnv.define(it.name, v, mutable = true) }
                        idx++
                        if (!matchSym(",")) break
                    }
                    expectSym(")")
                }
            }

            if (!matchKw("handle")) {
                throw IllegalStateException("Line ${peek().line}: Expected 'handle' after 'with $handlerName'.")
            }
            val bodyTokens = skipBalancedBlock()
            val active = ActiveHandler(allocHandlerId(), def, stateEnv, Env(stateEnv))
            handlerStack.addLast(active)
            return try {
                val rawResult = try {
                    spawn(bodyTokens).execBlock(env)
                } catch (ret: ReturnSignal) {
                    ret.value
                }
                val retBody = def.returnBody
                if (retBody != null && def.returnParam != null) {
                    val retEnv = Env(stateEnv)
                    retEnv.define(def.returnParam, rawResult, mutable = false)
                    try {
                        spawn(retBody).execBlock(retEnv)
                    } catch (ret: ReturnSignal) {
                        ret.value
                    }
                } else {
                    rawResult
                }
            } catch (abort: AbortSignal) {
                if (abort.handlerId == active.id) abort.value else throw abort
            } finally {
                handlerStack.removeLast()
            }
        }

        private fun parseExpr(env: Env): Any? = parseAssign(env)

        private fun parseAssign(env: Env): Any? {
            if (peek().kind == TKind.ID && peek(1).kind == TKind.SYM &&
                peek(1).text in setOf("=", "+=", "-=", "*=", "/=", "%=")
            ) {
                val name = advance().text
                val op = advance().text
                val rhs = parseAssign(env)
                val next = if (op == "=") rhs else applyCompound(op, env.get(name), rhs)
                env.assign(name, next)
                return next
            }
            return parseOr(env)
        }

        private fun applyCompound(op: String, lhs: Any?, rhs: Any?): Any? {
            if (op == "+=" && (lhs is String || rhs is String)) return concatText(lhs, rhs)
            val a = toDouble(lhs)
            val b = toDouble(rhs)
            val r = when (op) {
                "+=" -> a + b
                "-=" -> a - b
                "*=" -> a * b
                "/=" -> {
                    if (b == 0.0) throw IllegalStateException("Division by zero.")
                    a / b
                }
                else -> {
                    if (b == 0.0) throw IllegalStateException("Modulo by zero.")
                    a % b
                }
            }
            return wrapNumber(r, lhs, rhs)
        }

        private fun parseOr(env: Env): Any? {
            var v = parseAnd(env)
            while (matchSym("||")) {
                val r = parseAnd(env)
                v = isTruthy(v) || isTruthy(r)
            }
            return v
        }

        private fun parseAnd(env: Env): Any? {
            var v = parseEq(env)
            while (matchSym("&&")) {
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
            var v = parseAdd(env)
            while (peek().kind == TKind.SYM && peek().text in setOf("<", "<=", ">", ">=")) {
                val op = advance().text
                val r = parseAdd(env)
                val a = toDouble(v)
                val b = toDouble(r)
                v = when (op) {
                    "<" -> a < b
                    "<=" -> a <= b
                    ">" -> a > b
                    else -> a >= b
                }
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
                    else wrapNumber(toDouble(v) + toDouble(r), v, r)
                } else {
                    wrapNumber(toDouble(v) - toDouble(r), v, r)
                }
            }
            return v
        }

        private fun parseMul(env: Env): Any? {
            var v = parseUnary(env)
            while (peek().kind == TKind.SYM && peek().text in setOf("*", "/", "%")) {
                val op = advance().text
                val r = parseUnary(env)
                val a = toDouble(v)
                val b = toDouble(r)
                v = when (op) {
                    "*" -> wrapNumber(a * b, v, r)
                    "/" -> {
                        if (b == 0.0) throw IllegalStateException("Division by zero.")
                        if (v is Long && r is Long) v / r else a / b
                    }
                    else -> {
                        if (b == 0.0) throw IllegalStateException("Modulo by zero.")
                        wrapNumber(a % b, v, r)
                    }
                }
            }
            return v
        }

        private fun parseUnary(env: Env): Any? = when {
            matchSym("!") -> !isTruthy(parseUnary(env))
            matchSym("-") -> {
                val x = parseUnary(env)
                if (x is Long) -x else -toDouble(x)
            }
            else -> parsePostfix(env)
        }

        private fun parsePostfix(env: Env): Any? {
            var v = parsePrimary(env)
            while (peek().kind == TKind.SYM && peek().text == "[") {
                pos++
                val idx = toDouble(parseExpr(env)).toInt()
                expectSym("]")
                v = when (v) {
                    is List<*> -> v.getOrNull(idx) ?: Unit
                    is String -> v.getOrNull(idx)?.toString() ?: ""
                    else -> throw IllegalStateException("Value is not indexable.")
                }
            }
            return v
        }

        private fun parsePrimary(env: Env): Any? {
            val t = peek()
            return when {
                t.kind == TKind.INT -> { pos++; t.text.toLongOrNull() ?: 0L }
                t.kind == TKind.FLOAT -> { pos++; t.text.toDoubleOrNull() ?: 0.0 }
                t.kind == TKind.STR -> { pos++; t.text }
                t.kind == TKind.KW && t.text == "true" -> { pos++; true }
                t.kind == TKind.KW && t.text == "false" -> { pos++; false }
                t.kind == TKind.KW && t.text == "with" -> evalWithHandle(env)
                t.kind == TKind.KW && t.text == "perform" -> parsePerform(env)
                t.kind == TKind.KW && t.text == "resume" -> {
                    pos++
                    val args = parseArgList(env)
                    throw ResumeSignal(args.firstOrNull() ?: Unit)
                }
                t.kind == TKind.SYM && t.text == "(" -> {
                    pos++
                    if (matchSym(")")) return Unit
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
                        invokeByName(name, args, env)
                    } else {
                        env.get(name)
                    }
                }
                else -> throw IllegalStateException("Line ${t.line}: Unexpected token '${t.text}'.")
            }
        }

        private fun parsePerform(env: Env): Any? {
            matchKw("perform")
            val first = expectIdent()
            val (effectName, opName) = if (matchSym(".")) {
                first to expectIdent()
            } else {
                null to first
            }
            val args = parseArgList(env)
            // Find innermost matching handler on the stack
            for (idx in handlerStack.indices.reversed()) {
                val h = handlerStack[idx]
                val effectOk = effectName == null || h.def.effectName == null || h.def.effectName == effectName
                val op = h.def.ops[opName]
                if (effectOk && op != null) {
                    return invokeHandlerOp(h, op, args)
                }
            }
            val target = if (effectName != null) "$effectName.$opName" else opName
            throw IllegalStateException("Unhandled effect operation '$target'. Wrap call in 'with <Handler> handle { ... }'.")
        }

        private fun invokeHandlerOp(handler: ActiveHandler, op: HandlerOp, args: List<Any?>): Any? {
            val depth = getDepth()
            if (depth >= MAX_DEPTH) {
                throw IllegalStateException("Execution halted: recursion depth ($MAX_DEPTH) exceeded.")
            }
            setDepth(depth + 1)
            val opEnv = Env(handler.stateEnv)
            op.params.forEachIndexed { i, p -> opEnv.define(p, args.getOrNull(i) ?: Unit, mutable = false) }
            return try {
                val res = spawn(op.body).execBlock(opEnv)
                // If an op returns directly without calling resume(), treat it as aborting the handled body.
                throw AbortSignal(handler.id, res)
            } catch (resume: ResumeSignal) {
                resume.value
            } catch (ret: ReturnSignal) {
                throw AbortSignal(handler.id, ret.value)
            } finally {
                setDepth(depth)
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

        private fun invokeByName(name: String, args: List<Any?>, env: Env): Any? {
            builtins[name]?.let { return it(args) }
            val fn = env.get(name) as? BloodFunc
                ?: throw IllegalStateException("'$name' is not a callable function.")
            return callFunc(fn, args)
        }

        private fun callFunc(fn: BloodFunc, args: List<Any?>): Any? {
            val depth = getDepth()
            if (depth >= MAX_DEPTH) {
                throw IllegalStateException("Execution halted: recursion depth ($MAX_DEPTH) exceeded.")
            }
            setDepth(depth + 1)
            val callEnv = Env(fn.closure)
            fn.params.forEachIndexed { i, p -> callEnv.define(p, args.getOrNull(i) ?: Unit, mutable = false) }
            return try {
                spawn(fn.body).execBlock(callEnv)
            } catch (ret: ReturnSignal) {
                ret.value
            } finally {
                setDepth(depth)
            }
        }
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null, Unit, false -> false
        is Long -> v != 0L
        is Double -> v != 0.0
        is String -> v.isNotEmpty()
        else -> true
    }

    private fun toDouble(v: Any?): Double = when (v) {
        is Long -> v.toDouble()
        is Double -> v
        is Int -> v.toDouble()
        is Boolean -> if (v) 1.0 else 0.0
        is String -> v.trim().toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    private fun wrapNumber(r: Double, lhs: Any?, rhs: Any?): Any =
        if (lhs is Long && rhs is Long && r == r.toLong().toDouble()) r.toLong() else r

    private fun valuesEqual(a: Any?, b: Any?): Boolean = when {
        a is Number && b is Number -> a.toDouble() == b.toDouble()
        else -> a == b
    }

    private fun formatNumber(d: Double): String =
        if (d.isFinite() && d == floor(d) && abs(d) < 1e15) d.toLong().toString() else d.toString()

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
            null, Unit -> "()"
            is Long -> value.toString()
            is Double -> formatNumber(value)
            is Boolean -> value.toString()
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
