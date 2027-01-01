package com.example.data.runtime

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Lightweight pure-Kotlin Python 3 core interpreter for instant offline execution.
 * Covers variables, functions/recursion, if/elif/else, for/range/iterable, while, lists, dicts,
 * f-strings, arithmetic, comparisons, boolean ops, and common builtins.
 * For full CPython stdlib (numpy, requests, classes, etc.), switch Runtime Lab to Cloud mode.
 */
object LocalPythonInterpreter {

    private const val MAX_SOURCE_CHARS = 64 * 1024
    private const val MAX_STEPS = 50_000
    private const val MAX_DEPTH = 48
    private const val MAX_OUTPUT_CHARS = 32_000
    private const val MAX_STRING_CHARS = 16_000
    private const val MAX_COLLECTION_ITEMS = 5_000
    private const val TIMEOUT_MS = 2_500L

    private val FSTRING_REGEX = Regex("\\{([^}]+)\\}")

    private class ReturnSignal(val value: Any?) : RuntimeException(null, null, false, false)
    private class BreakSignal : RuntimeException(null, null, false, false)

    private class Env(val parent: Env? = null) {
        val vars = HashMap<String, Any?>()
        fun get(name: String): Any? =
            if (vars.containsKey(name)) vars[name] else parent?.get(name)
        fun set(name: String, value: Any?) { vars[name] = value }
    }

    private data class PyLine(val indent: Int, val text: String, val lineNo: Int)
    private data class PyFunc(val params: List<String>, val body: List<PyLine>, val closure: Env)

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
                "Python source exceeds the 64 KiB on-device execution limit."
            }
            val lines = source.lines().mapIndexedNotNull { idx, raw ->
                val cleaned = stripComment(raw.replace("\t", "    "))
                if (cleaned.isBlank()) null
                else {
                    val indent = cleaned.indexOfFirst { it != ' ' }.coerceAtLeast(0)
                    PyLine(indent, cleaned.trim(), idx + 1)
                }
            }
            val global = Env()
            seedBuiltins(global, ::emit)
            val exec = Exec(::guard, { depth }, { depth = it })
            exec.execBlock(lines, 0, lines.size, global)
            ExecutionResult(
                language = RuntimeLanguage.PYTHON,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Python-Lite (Kotlin)",
                stdout = stdout.toString().trimEnd(),
                stderr = "",
                exitCode = 0,
                elapsedMs = System.currentTimeMillis() - start,
                ok = true
            )
        } catch (e: Exception) {
            ExecutionResult(
                language = RuntimeLanguage.PYTHON,
                modeUsed = "ON-DEVICE",
                compilerName = "Forge Python-Lite (Kotlin)",
                stdout = stdout.toString().trimEnd(),
                stderr = e.message ?: "Python runtime error",
                exitCode = 1,
                elapsedMs = System.currentTimeMillis() - start,
                ok = false
            )
        }
    }

    private fun seedBuiltins(env: Env, emit: (String) -> Unit) {
        env.set("print", { a: List<Any?> ->
            emit(formatArguments(a))
            null
        })
        env.set("len", { a: List<Any?> ->
            when (val v = a.firstOrNull()) {
                is String -> v.length.toLong()
                is List<*> -> v.size.toLong()
                is Map<*, *> -> v.size.toLong()
                else -> 0L
            }
        })
        env.set("range", { a: List<Any?> ->
            val start = if (a.size >= 2) asNum(a[0]).toLong() else 0L
            val stop = if (a.size >= 2) asNum(a[1]).toLong() else asNum(a.getOrNull(0)).toLong()
            val step = if (a.size >= 3) asNum(a[2]).toLong() else 1L
            if (step == 0L) throw IllegalStateException("ValueError: range() arg 3 must not be zero")
            val out = ArrayList<Any?>(minOf(MAX_COLLECTION_ITEMS, 64))
            var cur = start
            var cap = 0
            while (if (step > 0L) cur < stop else cur > stop) {
                if (++cap > MAX_COLLECTION_ITEMS) break
                out.add(cur)
                if ((step > 0L && cur > Long.MAX_VALUE - step) ||
                    (step < 0L && cur < Long.MIN_VALUE - step)
                ) break
                cur += step
            }
            out
        })
        env.set("sum", { a: List<Any?> ->
            val list = a.firstOrNull() as? List<*> ?: emptyList<Any?>()
            list.sumOf { asNum(it) }.let { narrow(it) }
        })
        env.set("min", { a: List<Any?> ->
            val list = if (a.size == 1) (a[0] as? List<*>) ?: a else a
            narrow(list.minOfOrNull { asNum(it) } ?: 0.0)
        })
        env.set("max", { a: List<Any?> ->
            val list = if (a.size == 1) (a[0] as? List<*>) ?: a else a
            narrow(list.maxOfOrNull { asNum(it) } ?: 0.0)
        })
        env.set("abs", { a: List<Any?> -> narrow(abs(asNum(a.firstOrNull()))) })
        env.set("int", { a: List<Any?> ->
            when (val v = a.firstOrNull()) {
                is Number -> v.toLong()
                is String -> v.trim().toLongOrNull() ?: v.trim().toDoubleOrNull()?.toLong() ?: 0L
                is Boolean -> if (v) 1L else 0L
                else -> 0L
            }
        })
        env.set("float", { a: List<Any?> -> asNum(a.firstOrNull()) })
        env.set("str", { a: List<Any?> -> pyStr(a.firstOrNull()) })
        env.set("list", { a: List<Any?> ->
            when (val v = a.firstOrNull()) {
                is List<*> -> {
                    if (v.size > MAX_COLLECTION_ITEMS) throw IllegalStateException("MemoryError: list exceeds $MAX_COLLECTION_ITEMS items")
                    v.toMutableList()
                }
                is String -> {
                    if (v.length > MAX_COLLECTION_ITEMS) throw IllegalStateException("MemoryError: list conversion exceeds $MAX_COLLECTION_ITEMS items")
                    v.map { it.toString() }.toMutableList()
                }
                else -> mutableListOf<Any?>()
            }
        })
        env.set("sorted", { a: List<Any?> ->
            val source = a.firstOrNull() as? List<*> ?: emptyList<Any?>()
            if (source.size > MAX_COLLECTION_ITEMS) throw IllegalStateException("MemoryError: sorted input exceeds $MAX_COLLECTION_ITEMS items")
            source.sortedBy { pyStr(it, 256) }.toMutableList()
        })
        env.set("sqrt", { a: List<Any?> -> sqrt(asNum(a.firstOrNull())) })
        env.set("math", mapOf(
            "pi" to Math.PI,
            "sqrt" to { a: List<Any?> -> sqrt(asNum(a.firstOrNull())) },
            "floor" to { a: List<Any?> -> floor(asNum(a.firstOrNull())).toLong() },
            "pow" to { a: List<Any?> ->
                val result = asNum(a.getOrNull(0)).pow(asNum(a.getOrNull(1)))
                if (!result.isFinite()) throw IllegalStateException("OverflowError: result too large")
                result
            }
        ))
    }

    private fun stripComment(line: String): String {
        var inStr: Char? = null
        var escaped = false
        for (i in line.indices) {
            val c = line[i]
            if (escaped) { escaped = false; continue }
            if (c == '\\' && inStr != null) { escaped = true; continue }
            if ((c == '"' || c == '\'') && inStr == null) { inStr = c; continue }
            if (c == inStr) { inStr = null; continue }
            if (c == '#' && inStr == null) return line.substring(0, i)
        }
        return line
    }

    private class Exec(
        private val guard: () -> Unit,
        private val getDepth: () -> Int,
        private val setDepth: (Int) -> Unit
    ) {
        fun execBlock(lines: List<PyLine>, startIdx: Int, endIdx: Int, env: Env) {
            var i = startIdx
            while (i < endIdx) {
                guard()
                val line = lines[i]
                val s = line.text
                when {
                    s.startsWith("import ") || s.startsWith("from ") -> i++
                    s == "pass" -> i++
                    s == "break" -> throw BreakSignal()
                    s == "return" || s.startsWith("return ") -> {
                        val expr = s.removePrefix("return").trim()
                        throw ReturnSignal(if (expr.isEmpty()) null else evalExpr(expr, env))
                    }
                    s.startsWith("def ") && s.endsWith(":") -> {
                        val header = s.removePrefix("def ").removeSuffix(":").trim()
                        val open = header.indexOf('(')
                        val close = header.lastIndexOf(')')
                        if (open <= 0 || close <= open) {
                            throw IllegalStateException("Line ${line.lineNo}: invalid function definition")
                        }
                        val name = header.substring(0, open).trim()
                        val params = header.substring(open + 1, close)
                            .split(",").map { it.trim() }.filter { it.isNotBlank() }
                        val bodyEnd = findBlockEnd(lines, i + 1, endIdx, line.indent)
                        env.set(name, PyFunc(params, lines.subList(i + 1, bodyEnd), env))
                        i = bodyEnd
                    }
                    s.startsWith("if ") && s.endsWith(":") -> {
                        val branches = mutableListOf<Pair<String?, List<PyLine>>>()
                        var j = i
                        var cond: String? = s.removePrefix("if ").removeSuffix(":").trim()
                        while (true) {
                            val bEnd = findBlockEnd(lines, j + 1, endIdx, line.indent)
                            branches.add(cond to lines.subList(j + 1, bEnd))
                            j = bEnd
                            if (j < endIdx && lines[j].indent == line.indent) {
                                val nextText = lines[j].text
                                if (nextText.startsWith("elif ") && nextText.endsWith(":")) {
                                    cond = nextText.removePrefix("elif ").removeSuffix(":").trim()
                                    continue
                                } else if (nextText == "else:") {
                                    cond = null
                                    continue
                                }
                            }
                            break
                        }
                        for ((branchCond, body) in branches) {
                            if (branchCond == null || isTruthy(evalExpr(branchCond, env))) {
                                execBlock(body, 0, body.size, env)
                                break
                            }
                        }
                        i = j
                    }
                    s.startsWith("for ") && s.endsWith(":") -> {
                        val header = s.removePrefix("for ").removeSuffix(":").trim()
                        val inIdx = header.indexOf(" in ")
                        if (inIdx < 0) throw IllegalStateException("Line ${line.lineNo}: invalid for syntax")
                        val varName = header.substring(0, inIdx).trim()
                        val iterVal = evalExpr(header.substring(inIdx + 4).trim(), env)
                        val bodyEnd = findBlockEnd(lines, i + 1, endIdx, line.indent)
                        val body = lines.subList(i + 1, bodyEnd)
                        val items: List<Any?> = when (iterVal) {
                            is List<*> -> iterVal
                            is String -> iterVal.map { it.toString() }
                            is Map<*, *> -> iterVal.keys.toList()
                            else -> emptyList()
                        }
                        for (item in items) {
                            guard()
                            env.set(varName, item)
                            try { execBlock(body, 0, body.size, env) } catch (_: BreakSignal) { break }
                        }
                        i = bodyEnd
                    }
                    s.startsWith("while ") && s.endsWith(":") -> {
                        val condExpr = s.removePrefix("while ").removeSuffix(":").trim()
                        val bodyEnd = findBlockEnd(lines, i + 1, endIdx, line.indent)
                        val body = lines.subList(i + 1, bodyEnd)
                        while (isTruthy(evalExpr(condExpr, env))) {
                            guard()
                            try { execBlock(body, 0, body.size, env) } catch (_: BreakSignal) { break }
                        }
                        i = bodyEnd
                    }
                    else -> {
                        execAssignOrExpr(s, env)
                        i++
                    }
                }
            }
        }

        private fun findBlockEnd(lines: List<PyLine>, start: Int, end: Int, parentIndent: Int): Int {
            var j = start
            while (j < end && lines[j].indent > parentIndent) j++
            return j
        }

        private fun execAssignOrExpr(s: String, env: Env) {
            val eqIdx = findTopLevelAssign(s)
            if (eqIdx > 0) {
                val lhs = s.substring(0, eqIdx).trim()
                val rhs = s.substring(eqIdx + 1).trim()
                // Support tuple unpacking: a, b = b, a + b
                val lhsParts = splitTopLevel(lhs, ',')
                if (lhsParts.size > 1) {
                    val rhsParts = splitTopLevel(rhs, ',').map { evalExpr(it.trim(), env) }
                    lhsParts.forEachIndexed { idx, name ->
                        env.set(name.trim(), rhsParts.getOrNull(idx))
                    }
                    return
                }
                if (lhs.endsWith("]")) {
                    val open = findMatchingOpen(lhs, lhs.length - 1, '[', ']')
                    if (open > 0) {
                        val target = evalExpr(lhs.substring(0, open), env)
                        val key = evalExpr(lhs.substring(open + 1, lhs.length - 1), env)
                        val value = evalExpr(rhs, env)
                        when (target) {
                            is MutableList<*> -> {
                                @Suppress("UNCHECKED_CAST")
                                val list = target as MutableList<Any?>
                                val idx = asNum(key).toInt().let { if (it < 0) list.size + it else it }
                                if (idx in list.indices) list[idx] = value
                                else throw IndexOutOfBoundsException("list assignment index out of range: $idx")
                                return
                            }
                            is MutableMap<*, *> -> {
                                @Suppress("UNCHECKED_CAST")
                                (target as MutableMap<Any?, Any?>)[key] = value
                                return
                            }
                        }
                    }
                }
                env.set(lhs, evalExpr(rhs, env))
                return
            }
            // Compound assignment += -= *=
            for (op in listOf("+=", "-=", "*=")) {
                val idx = findTopLevelOp(s, op)
                if (idx > 0) {
                    val lhs = s.substring(0, idx).trim()
                    val rhs = evalExpr(s.substring(idx + 2).trim(), env)
                    val cur = env.get(lhs)
                    val updated = when (op) {
                        "+=" -> if (cur is String || rhs is String) concatBounded(pyStr(cur), pyStr(rhs)) else narrow(asNum(cur) + asNum(rhs))
                        "-=" -> narrow(asNum(cur) - asNum(rhs))
                        else -> narrow(asNum(cur) * asNum(rhs))
                    }
                    env.set(lhs, updated)
                    return
                }
            }
            evalExpr(s, env)
        }

        private fun evalExpr(raw: String, env: Env): Any? {
            val s = raw.trim()
            if (s.isEmpty()) return null

            // Outer parentheses check
            if (s.startsWith("(") && matchesOuter(s, '(', ')')) {
                return evalExpr(s.substring(1, s.length - 1), env)
            }

            // Boolean or / and
            splitTopLevelKeyword(s, "or")?.let { (l, r) ->
                val lv = evalExpr(l, env)
                return if (isTruthy(lv)) lv else evalExpr(r, env)
            }
            splitTopLevelKeyword(s, "and")?.let { (l, r) ->
                val lv = evalExpr(l, env)
                return if (isTruthy(lv)) evalExpr(r, env) else lv
            }
            if (s.startsWith("not ")) return !isTruthy(evalExpr(s.removePrefix("not "), env))

            // Comparisons
            for (op in listOf("==", "!=", "<=", ">=", "<", ">")) {
                val idx = findTopLevelOp(s, op)
                if (idx > 0) {
                    val l = evalExpr(s.substring(0, idx), env)
                    val r = evalExpr(s.substring(idx + op.length), env)
                    return when (op) {
                        "==" -> pyEq(l, r)
                        "!=" -> !pyEq(l, r)
                        "<" -> asNum(l) < asNum(r)
                        ">" -> asNum(l) > asNum(r)
                        "<=" -> asNum(l) <= asNum(r)
                        ">=" -> asNum(l) >= asNum(r)
                        else -> false
                    }
                }
            }

            // + / - (right-to-left outside quotes/brackets)
            findTopLevelAddSub(s)?.let { (idx, op) ->
                val l = evalExpr(s.substring(0, idx), env)
                val r = evalExpr(s.substring(idx + 1), env)
                return if (op == '+') {
                    if (l is String || r is String) concatBounded(pyStr(l), pyStr(r))
                    else narrow(asNum(l) + asNum(r))
                } else {
                    narrow(asNum(l) - asNum(r))
                }
            }

            // * // / %
            findTopLevelMulDiv(s)?.let { (idx, op) ->
                val l = evalExpr(s.substring(0, idx), env)
                val r = evalExpr(s.substring(idx + op.length), env)
                return when (op) {
                    "*" -> if (l is String) {
                        val requestedCount = asNum(r).toLong().coerceAtLeast(0L)
                        if (l.isNotEmpty() &&
                            requestedCount > MAX_STRING_CHARS.toLong() / l.length.toLong()
                        ) {
                            throw IllegalStateException("MemoryError: repeated string exceeds $MAX_STRING_CHARS chars")
                        }
                        l.repeat(if (l.isEmpty()) 0 else requestedCount.toInt())
                    } else narrow(asNum(l) * asNum(r))
                    "//" -> {
                        val denominator = asNum(r)
                        if (denominator == 0.0) throw IllegalStateException("ZeroDivisionError: integer division by zero")
                        floor(asNum(l) / denominator).toLong()
                    }
                    "/" -> {
                        val denominator = asNum(r)
                        if (denominator == 0.0) throw IllegalStateException("ZeroDivisionError: division by zero")
                        asNum(l) / denominator
                    }
                    else -> {
                        val denominator = asNum(r)
                        if (denominator == 0.0) throw IllegalStateException("ZeroDivisionError: modulo by zero")
                        narrow(asNum(l) % denominator)
                    }
                }
            }

            // Power **
            findTopLevelOp(s, "**").takeIf { it > 0 }?.let { idx ->
                val l = asNum(evalExpr(s.substring(0, idx), env))
                val r = asNum(evalExpr(s.substring(idx + 2), env))
                val result = l.pow(r)
                if (!result.isFinite()) throw IllegalStateException("OverflowError: result too large")
                return narrow(result)
            }

            // Unary minus
            if (s.startsWith("-")) return narrow(-asNum(evalExpr(s.substring(1), env)))

            // Literals
            when (s) {
                "True" -> return true
                "False" -> return false
                "None" -> return null
            }
            s.toLongOrNull()?.let { return it }
            s.toDoubleOrNull()?.let { return it }

            // f-string; build substitutions incrementally under a strict character budget.
            if ((s.startsWith("f\"") && s.endsWith("\"")) || (s.startsWith("f'") && s.endsWith("'"))) {
                val inner = s.substring(2, s.length - 1)
                val matches = FSTRING_REGEX.findAll(inner)
                val result = StringBuilder(minOf(inner.length, MAX_STRING_CHARS))
                var cursor = 0
                for (match in matches) {
                    val literal = inner.substring(cursor, match.range.first)
                    if (result.length.toLong() + literal.length > MAX_STRING_CHARS) {
                        throw IllegalStateException("MemoryError: f-string exceeds $MAX_STRING_CHARS chars")
                    }
                    result.append(literal)
                    val availableBudget = MAX_STRING_CHARS - result.length
                    if (availableBudget <= 0) {
                        throw IllegalStateException("MemoryError: f-string exceeds $MAX_STRING_CHARS chars")
                    }
                    val rendered = pyStr(evalExpr(match.groupValues[1], env), availableBudget)
                    if (rendered.length >= availableBudget ||
                        result.length.toLong() + rendered.length > MAX_STRING_CHARS
                    ) {
                        throw IllegalStateException("MemoryError: f-string exceeds $MAX_STRING_CHARS chars")
                    }
                    result.append(rendered)
                    cursor = match.range.last + 1
                }
                val suffix = inner.substring(cursor)
                if (result.length.toLong() + suffix.length > MAX_STRING_CHARS) {
                    throw IllegalStateException("MemoryError: f-string exceeds $MAX_STRING_CHARS chars")
                }
                result.append(suffix)
                return result.toString()
            }
            // String literal
            if ((s.startsWith("\"") && s.endsWith("\"") && matchesQuote(s, '"')) ||
                (s.startsWith("'") && s.endsWith("'") && matchesQuote(s, '\''))
            ) {
                return s.substring(1, s.length - 1).replace("\\n", "\n").replace("\\t", "\t")
            }

            // List literal
            if (s.startsWith("[") && s.endsWith("]") && matchesOuter(s, '[', ']')) {
                val inner = s.substring(1, s.length - 1).trim()
                if (inner.isEmpty()) return mutableListOf<Any?>()
                val items = splitTopLevel(inner, ',')
                if (items.size > MAX_COLLECTION_ITEMS) {
                    throw IllegalStateException("MemoryError: list literal exceeds $MAX_COLLECTION_ITEMS items")
                }
                return items.map { evalExpr(it, env) }.toMutableList()
            }

            // Dict literal
            if (s.startsWith("{") && s.endsWith("}") && matchesOuter(s, '{', '}')) {
                val inner = s.substring(1, s.length - 1).trim()
                val map = linkedMapOf<Any?, Any?>()
                if (inner.isNotEmpty()) {
                    val pairs = splitTopLevel(inner, ',')
                    if (pairs.size > MAX_COLLECTION_ITEMS) {
                        throw IllegalStateException("MemoryError: dict literal exceeds $MAX_COLLECTION_ITEMS items")
                    }
                    pairs.forEach { pair ->
                        val cIdx = findTopLevelOp(pair, ":")
                        if (cIdx > 0) {
                            map[evalExpr(pair.substring(0, cIdx), env)] = evalExpr(pair.substring(cIdx + 1), env)
                        }
                    }
                }
                return map
            }

            // Indexing obj[idx]
            if (s.endsWith("]")) {
                val open = findMatchingOpen(s, s.length - 1, '[', ']')
                if (open > 0) {
                    val target = evalExpr(s.substring(0, open), env)
                    val key = evalExpr(s.substring(open + 1, s.length - 1), env)
                    return when (target) {
                        is List<*> -> {
                            val idx = asNum(key).toInt().let { if (it < 0) target.size + it else it }
                            target.getOrNull(idx)
                        }
                        is Map<*, *> -> target[key]
                        is String -> {
                            val idx = asNum(key).toInt().let { if (it < 0) target.length + it else it }
                            target.getOrNull(idx)?.toString()
                        }
                        else -> null
                    }
                }
            }

            // Function / method call
            if (s.endsWith(")")) {
                val open = findMatchingOpen(s, s.length - 1, '(', ')')
                if (open > 0) {
                    val calleeExpr = s.substring(0, open).trim()
                    val argStr = s.substring(open + 1, s.length - 1).trim()
                    val args = if (argStr.isEmpty()) emptyList() else splitTopLevel(argStr, ',').map { evalExpr(it, env) }
                    if (calleeExpr.contains(".")) {
                        val dot = calleeExpr.lastIndexOf('.')
                        val obj = evalExpr(calleeExpr.substring(0, dot), env)
                        val method = calleeExpr.substring(dot + 1).trim()
                        if (obj is Map<*, *>) {
                            val m = obj[method]
                            if (m != null) return call(m, args)
                        }
                        if (obj is MutableList<*> && method == "append") {
                            if (obj.size >= MAX_COLLECTION_ITEMS) {
                                throw IllegalStateException("MemoryError: list exceeds $MAX_COLLECTION_ITEMS items")
                            }
                            @Suppress("UNCHECKED_CAST")
                            (obj as MutableList<Any?>).add(args.firstOrNull())
                            return null
                        }
                        if (obj is String) {
                            return when (method) {
                                "upper" -> obj.uppercase()
                                "lower" -> obj.lowercase()
                                "strip" -> obj.trim()
                                "join" -> {
                                    val items = args.firstOrNull() as? List<*> ?: return ""
                                    val joined = StringBuilder()
                                    for (i in items.indices) {
                                        if (i > 0) {
                                            if (joined.length.toLong() + obj.length > MAX_STRING_CHARS) {
                                                throw IllegalStateException("MemoryError: string exceeds $MAX_STRING_CHARS chars")
                                            }
                                            joined.append(obj)
                                        }
                                        val remaining = MAX_STRING_CHARS - joined.length
                                        val part = pyStr(items[i], budget = remaining + 1)
                                        if (joined.length.toLong() + part.length > MAX_STRING_CHARS) {
                                            throw IllegalStateException("MemoryError: string exceeds $MAX_STRING_CHARS chars")
                                        }
                                        joined.append(part)
                                    }
                                    joined.toString()
                                }
                                else -> throw IllegalStateException("Unsupported str method '$method'")
                            }
                        }
                    }
                    return call(evalExpr(calleeExpr, env), args)
                }
            }

            return env.get(s)
        }

        @Suppress("UNCHECKED_CAST")
        private fun call(callee: Any?, args: List<Any?>): Any? {
            guard()
            return when (callee) {
                is Function1<*, *> -> (callee as (List<Any?>) -> Any?).invoke(args)
                is PyFunc -> {
                    val d = getDepth()
                    if (d >= MAX_DEPTH) throw IllegalStateException("RecursionError: max depth $MAX_DEPTH")
                    setDepth(d + 1)
                    try {
                        val local = Env(callee.closure)
                        callee.params.forEachIndexed { idx, p -> local.set(p, args.getOrNull(idx)) }
                        try {
                            execBlock(callee.body, 0, callee.body.size, local)
                            null
                        } catch (r: ReturnSignal) {
                            r.value
                        }
                    } finally {
                        setDepth(d)
                    }
                }
                else -> throw IllegalStateException("TypeError: object is not callable")
            }
        }
    }

    private fun isTruthy(v: Any?): Boolean = when (v) {
        null -> false
        is Boolean -> v
        is Number -> v.toDouble() != 0.0
        is String -> v.isNotEmpty()
        is Collection<*> -> v.isNotEmpty()
        is Map<*, *> -> v.isNotEmpty()
        else -> true
    }

    private fun asNum(v: Any?): Double = when (v) {
        is Number -> v.toDouble()
        is Boolean -> if (v) 1.0 else 0.0
        is String -> v.trim().toDoubleOrNull() ?: 0.0
        else -> 0.0
    }

    private fun concatBounded(left: String, right: String): String {
        if (left.length.toLong() + right.length > MAX_STRING_CHARS) {
            throw IllegalStateException("MemoryError: string exceeds $MAX_STRING_CHARS chars")
        }
        return left + right
    }

    private fun narrow(d: Double): Any = if (d % 1.0 == 0.0 && abs(d) < 1e15) d.toLong() else d

    private fun pyEq(a: Any?, b: Any?): Boolean =
        if (a is Number && b is Number) a.toDouble() == b.toDouble() else a == b

    private fun formatArguments(args: List<Any?>): String = buildString(minOf(MAX_OUTPUT_CHARS - 1, 512)) {
        args.take(128).forEach { value ->
            if (length >= MAX_OUTPUT_CHARS - 1) return@forEach
            if (isNotEmpty()) append(' ')
            append(pyStr(value, MAX_OUTPUT_CHARS - 1 - length))
        }
    }

    private fun pyStr(v: Any?, budget: Int = MAX_STRING_CHARS, depth: Int = 0): String {
        if (budget <= 0) return ""
        if (depth >= 8 && (v is List<*> || v is Map<*, *>)) return "[…]".take(budget)
        return when (v) {
            null -> "None"
            true -> "True"
            false -> "False"
            is Double -> (if (v % 1.0 == 0.0 && abs(v) < 1e15) v.toLong().toString() else v.toString()).take(budget)
            is List<*> -> buildString(minOf(budget, 256)) {
                append('[')
                var first = true
                var seen = 0
                for (item in v) {
                    if (seen >= MAX_COLLECTION_ITEMS || length >= budget - 1) break
                    val separator = if (first) "" else ", "
                    if (length.toLong() + separator.length >= budget) break
                    append(separator)
                    first = false
                    val rendered = pyStr(item, (budget - length - 1).coerceAtLeast(0), depth + 1)
                    append(rendered)
                    seen++
                }
                if (v.size > seen && length < budget - 1) append(", …")
                if (length < budget) append(']')
            }.take(budget)
            is Map<*, *> -> buildString(minOf(budget, 256)) {
                append('{')
                var first = true
                var seen = 0
                for ((key, value) in v) {
                    if (seen >= MAX_COLLECTION_ITEMS || length >= budget - 1) break
                    val separator = if (first) "" else ", "
                    if (length.toLong() + separator.length >= budget) break
                    append(separator)
                    first = false
                    append(pyStr(key, (budget - length - 2).coerceAtLeast(0), depth + 1))
                    if (length < budget - 2) append(": ")
                    append(pyStr(value, (budget - length - 1).coerceAtLeast(0), depth + 1))
                    seen++
                }
                if (v.size > seen && length < budget - 1) append(", …")
                if (length < budget) append('}')
            }.take(budget)
            is String -> v.take(budget)
            else -> v.toString().take(budget)
        }
    }

    private fun splitTopLevel(s: String, sep: Char): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var inStr: Char? = null
        var start = 0
        for (i in s.indices) {
            val c = s[i]
            if (inStr != null) {
                if (c == inStr && (i == 0 || s[i - 1] != '\\')) inStr = null
                continue
            }
            when (c) {
                '"', '\'' -> inStr = c
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
                sep -> if (depth == 0) {
                    out.add(s.substring(start, i))
                    start = i + 1
                }
            }
        }
        out.add(s.substring(start))
        return out
    }

    private fun findTopLevelAssign(s: String): Int {
        var depth = 0
        var inStr: Char? = null
        for (i in s.indices) {
            val c = s[i]
            if (inStr != null) {
                if (c == inStr && (i == 0 || s[i - 1] != '\\')) inStr = null
                continue
            }
            when (c) {
                '"', '\'' -> inStr = c
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
                '=' -> if (depth == 0) {
                    val prev = s.getOrNull(i - 1)
                    val next = s.getOrNull(i + 1)
                    if (prev !in listOf('=', '!', '<', '>', '+', '-', '*') && next != '=') return i
                }
            }
        }
        return -1
    }

    private fun findTopLevelOp(s: String, op: String): Int {
        var depth = 0
        var inStr: Char? = null
        for (i in 0..s.length - op.length) {
            val c = s[i]
            if (inStr != null) {
                if (c == inStr && (i == 0 || s[i - 1] != '\\')) inStr = null
                continue
            }
            when (c) {
                '"', '\'' -> inStr = c
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (depth > 0) depth--
            }
            if (depth == 0 && s.regionMatches(i, op, 0, op.length)) {
                if (op == "<" || op == ">") {
                    if (s.getOrNull(i + 1) == '=') continue
                }
                if (op == "*") {
                    if (s.getOrNull(i + 1) == '*' || s.getOrNull(i - 1) == '*') continue
                }
                return i
            }
        }
        return -1
    }

    private fun findTopLevelAddSub(s: String): Pair<Int, Char>? {
        var depth = 0
        var inStr: Char? = null
        for (i in s.lastIndex downTo 1) {
            val c = s[i]
            if (inStr != null) {
                if (c == inStr && s[i - 1] != '\\') inStr = null
                continue
            }
            when (c) {
                '"', '\'' -> inStr = c
                ')', ']', '}' -> depth++
                '(', '[', '{' -> if (depth > 0) depth--
                '+', '-' -> if (depth == 0) {
                    val prev = s.substring(0, i).trimEnd().lastOrNull()
                    if (prev != null && prev !in listOf('+', '-', '*', '/', '%', '(', '[', ',', '=')) {
                        return i to c
                    }
                }
            }
        }
        return null
    }

    private fun findTopLevelMulDiv(s: String): Pair<Int, String>? {
        var depth = 0
        var inStr: Char? = null
        for (i in s.lastIndex downTo 1) {
            val c = s[i]
            if (inStr != null) {
                if (c == inStr && s[i - 1] != '\\') inStr = null
                continue
            }
            when (c) {
                '"', '\'' -> inStr = c
                ')', ']', '}' -> depth++
                '(', '[', '{' -> if (depth > 0) depth--
                '/' -> if (depth == 0) {
                    return if (s.getOrNull(i - 1) == '/') (i - 1) to "//" else i to "/"
                }
                '%' -> if (depth == 0) return i to "%"
                '*' -> if (depth == 0 && s.getOrNull(i - 1) != '*' && s.getOrNull(i + 1) != '*') return i to "*"
            }
        }
        return null
    }

    private fun splitTopLevelKeyword(s: String, kw: String): Pair<String, String>? {
        val needle = " $kw "
        val idx = findTopLevelOp(s, needle)
        return if (idx > 0) s.substring(0, idx) to s.substring(idx + needle.length) else null
    }

    private fun matchesQuote(s: String, q: Char): Boolean {
        var i = 1
        while (i < s.length - 1) {
            if (s[i] == '\\') { i += 2; continue }
            if (s[i] == q) return false
            i++
        }
        return true
    }

    private fun matchesOuter(s: String, open: Char, close: Char): Boolean {
        var d = 0
        var inStr: Char? = null
        for (i in s.indices) {
            val c = s[i]
            if (inStr != null) {
                if (c == inStr && s[i - 1] != '\\') inStr = null
                continue
            }
            when (c) {
                '"', '\'' -> inStr = c
                open -> d++
                close -> {
                    d--
                    if (d == 0 && i != s.lastIndex) return false
                }
            }
        }
        return d == 0
    }

    private fun findMatchingOpen(s: String, closeIdx: Int, open: Char, close: Char): Int {
        var d = 0
        var inStr: Char? = null
        for (i in closeIdx downTo 0) {
            val c = s[i]
            if (inStr != null) {
                if (c == inStr && (i == 0 || s[i - 1] != '\\')) inStr = null
                continue
            }
            when (c) {
                '"', '\'' -> inStr = c
                close -> d++
                open -> {
                    d--
                    if (d == 0) return i
                }
            }
        }
        return -1
    }
}
