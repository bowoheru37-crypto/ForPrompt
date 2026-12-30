package com.example.data.runtime

import java.io.ByteArrayOutputStream

/**
 * Compact, zero-dependency WebAssembly Text (WAT) -> Binary (.wasm) assembler in pure Kotlin.
 * Supports modules, typed i32 functions, exports, params, locals, i32 arithmetic/bitwise/comparison
 * ops, block/loop/br/br_if, if/else/end, call, return, and drop — outputting valid WebAssembly v1 binary
 * ready for Chromium's native WebAssembly.instantiate().
 */
object WatAssembler {

    private sealed class SExpr {
        data class Atom(val text: String) : SExpr()
        data class ListNode(val items: List<SExpr>) : SExpr()
    }

    private data class FuncSig(
        val index: Int,
        val name: String?,
        val exportName: String?,
        val params: List<Pair<String?, Byte>>,
        val results: List<Byte>,
        val locals: List<Pair<String?, Byte>>,
        val body: List<SExpr>
    )

    private const val I32: Byte = 0x7F
    private const val VOID: Byte = 0x40
    private const val MAX_SOURCE_CHARS = 128_000
    private const val MAX_TOKENS = 20_000
    private const val MAX_AST_DEPTH = 64
    private const val MAX_FUNCS = 64

    fun assemble(watSource: String): Result<ByteArray> = runCatching {
        require(watSource.length <= MAX_SOURCE_CHARS) {
            "WAT source exceeds max size ($MAX_SOURCE_CHARS chars)."
        }
        val tokens = tokenize(watSource)
        require(tokens.isNotEmpty()) { "WAT source is empty." }
        val cursor = intArrayOf(0)
        val root = parseList(tokens, cursor, 0)
        require(cursor[0] == tokens.size) { "Unexpected trailing tokens after top-level module." }
        require(root is SExpr.ListNode && root.items.firstOrNull() == SExpr.Atom("module")) {
            "Expected top-level (module ...)"
        }

        val funcs = mutableListOf<FuncSig>()
        val nameToIdx = HashMap<String, Int>()
        val rawExports = mutableListOf<Pair<String, String>>() // exportName -> funcRef

        for (item in root.items.drop(1)) {
            if (item !is SExpr.ListNode) continue
            val head = (item.items.firstOrNull() as? SExpr.Atom)?.text ?: continue
            if (head == "func") {
                require(funcs.size < MAX_FUNCS) { "WAT module exceeds max function count ($MAX_FUNCS)." }
                val sig = parseFunc(item, funcs.size)
                if (sig.name != null) nameToIdx[sig.name] = sig.index
                funcs.add(sig)
            } else if (head == "export") {
                val expName = parseExportName((item.items.getOrNull(1) as? SExpr.Atom)?.text)
                val desc = item.items.getOrNull(2) as? SExpr.ListNode
                if (desc != null && desc.items.firstOrNull() == SExpr.Atom("func")) {
                    val ref = (desc.items.getOrNull(1) as? SExpr.Atom)?.text
                    require(ref != null) { "Export '$expName' is missing a target function reference." }
                    rawExports.add(expName to ref)
                }
            }
        }
        require(funcs.isNotEmpty()) { "WASM module must declare at least one (func ...)." }

        // Build WASM binary header
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x00, 0x61, 0x73, 0x6D)) // \0asm
        out.write(byteArrayOf(0x01, 0x00, 0x00, 0x00)) // version 1

        // Section 1: Type section (deduplicate identical param/result signatures)
        val uniqueTypes = mutableListOf<Pair<List<Byte>, List<Byte>>>()
        val typeKeyToIdx = HashMap<Pair<List<Byte>, List<Byte>>, Int>()
        val funcTypeIndices = funcs.map { f ->
            val key = f.params.map { it.second } to f.results
            typeKeyToIdx.getOrPut(key) {
                val idx = uniqueTypes.size
                uniqueTypes.add(key)
                idx
            }
        }
        val typeSec = ByteArrayOutputStream()
        writeULEB(typeSec, uniqueTypes.size)
        uniqueTypes.forEach { (paramTypes, resultTypes) ->
            typeSec.write(0x60) // func type
            writeULEB(typeSec, paramTypes.size)
            paramTypes.forEach { typeSec.write(it.toInt()) }
            writeULEB(typeSec, resultTypes.size)
            resultTypes.forEach { typeSec.write(it.toInt()) }
        }
        writeSection(out, 1, typeSec.toByteArray())

        // Section 3: Function section (map func -> deduplicated type index)
        val funcSec = ByteArrayOutputStream()
        writeULEB(funcSec, funcs.size)
        funcTypeIndices.forEach { writeULEB(funcSec, it) }
        writeSection(out, 3, funcSec.toByteArray())

        // Section 7: Export section
        val allExports = mutableListOf<Pair<String, Int>>()
        funcs.forEach { f -> if (f.exportName != null) allExports.add(f.exportName to f.index) }
        rawExports.forEach { (expName, ref) ->
            val idx = ref.toIntOrNull() ?: nameToIdx[ref]
                ?: throw IllegalArgumentException("Export '$expName' references unknown func: $ref")
            require(idx in funcs.indices) { "Export '$expName' func index out of range: $idx" }
            if (allExports.none { it.first == expName }) {
                allExports.add(expName to idx)
            }
        }
        if (allExports.isNotEmpty()) {
            val expSec = ByteArrayOutputStream()
            writeULEB(expSec, allExports.size)
            allExports.forEach { (name, idx) ->
                val nb = name.toByteArray(Charsets.UTF_8)
                writeULEB(expSec, nb.size)
                expSec.write(nb)
                expSec.write(0x00) // export kind: func
                writeULEB(expSec, idx)
            }
            writeSection(out, 7, expSec.toByteArray())
        }

        // Section 10: Code section
        val codeSec = ByteArrayOutputStream()
        writeULEB(codeSec, funcs.size)
        funcs.forEach { f ->
            val bodyBytes = compileFuncBody(f, nameToIdx)
            writeULEB(codeSec, bodyBytes.size)
            codeSec.write(bodyBytes)
        }
        writeSection(out, 10, codeSec.toByteArray())

        out.toByteArray()
    }

    private fun parseExportName(raw: String?): String {
        require(raw != null && raw.length >= 2 && raw.startsWith('"') && raw.endsWith('"')) {
            "Export name must be a non-empty quoted string."
        }
        val inner = raw.substring(1, raw.length - 1)
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
        require(inner.isNotBlank()) { "Export name must not be blank." }
        return inner
    }

    private fun requireI32Type(typeName: String, context: String): Byte {
        require(typeName == "i32") {
            "Unsupported $context type '$typeName' (only i32 is supported on-device)."
        }
        return I32
    }

    private fun parseFunc(node: SExpr.ListNode, index: Int): FuncSig {
        var name: String? = null
        var exportName: String? = null
        val params = mutableListOf<Pair<String?, Byte>>()
        val results = mutableListOf<Byte>()
        val locals = mutableListOf<Pair<String?, Byte>>()
        val body = mutableListOf<SExpr>()

        var i = 1
        while (i < node.items.size) {
            val item = node.items[i]
            if (i == 1 && item is SExpr.Atom && item.text.startsWith("$")) {
                name = item.text
                i++
                continue
            }
            if (item is SExpr.ListNode) {
                val h = (item.items.firstOrNull() as? SExpr.Atom)?.text
                when (h) {
                    "export" -> exportName = parseExportName((item.items.getOrNull(1) as? SExpr.Atom)?.text)
                    "param" -> {
                        val rest = item.items.drop(1).mapNotNull { (it as? SExpr.Atom)?.text }
                        require(rest.isNotEmpty()) { "(param ...) cannot be empty." }
                        if (rest[0].startsWith("$")) {
                            require(rest.size == 2) { "Named param '${rest[0]}' must specify exactly one type (i32)." }
                            params.add(rest[0] to requireI32Type(rest[1], "param"))
                        } else {
                            rest.forEach { params.add(null to requireI32Type(it, "param")) }
                        }
                    }
                    "result" -> {
                        val rest = item.items.drop(1).mapNotNull { (it as? SExpr.Atom)?.text }
                        require(rest.isNotEmpty()) { "(result ...) cannot be empty." }
                        rest.forEach { results.add(requireI32Type(it, "result")) }
                    }
                    "local" -> {
                        val rest = item.items.drop(1).mapNotNull { (it as? SExpr.Atom)?.text }
                        require(rest.isNotEmpty()) { "(local ...) cannot be empty." }
                        if (rest[0].startsWith("$")) {
                            require(rest.size == 2) { "Named local '${rest[0]}' must specify exactly one type (i32)." }
                            locals.add(rest[0] to requireI32Type(rest[1], "local"))
                        } else {
                            rest.forEach { locals.add(null to requireI32Type(it, "local")) }
                        }
                    }
                    else -> body.add(item)
                }
            } else {
                body.add(item)
            }
            i++
        }
        return FuncSig(index, name, exportName, params, results, locals, body)
    }

    private fun compileFuncBody(func: FuncSig, funcMap: Map<String, Int>): ByteArray {
        val localMap = HashMap<String, Int>()
        func.params.forEachIndexed { idx, p -> p.first?.let { localMap[it] = idx } }
        func.locals.forEachIndexed { idx, l -> l.first?.let { localMap[it] = func.params.size + idx } }

        val out = ByteArrayOutputStream()
        if (func.locals.isEmpty()) {
            writeULEB(out, 0)
        } else {
            writeULEB(out, 1)
            writeULEB(out, func.locals.size)
            out.write(I32.toInt())
        }

        val labelStack = ArrayDeque<String?>()
        val atoms = flattenBody(func.body, 0)
        var i = 0
        while (i < atoms.size) {
            val op = atoms[i]
            when (op) {
                "i32.const" -> {
                    out.write(0x41)
                    val rawLit = atoms.getOrNull(++i)
                        ?: throw IllegalArgumentException("Missing operand for i32.const.")
                    writeSLEB(out, parseI32Literal(rawLit))
                }
                "local.get" -> {
                    val ref = atoms.getOrElse(++i) { "0" }
                    out.write(0x20)
                    writeULEB(out, ref.toIntOrNull() ?: localMap[ref] ?: throw IllegalArgumentException("Unknown local: $ref"))
                }
                "local.set" -> {
                    val ref = atoms.getOrElse(++i) { "0" }
                    out.write(0x21)
                    writeULEB(out, ref.toIntOrNull() ?: localMap[ref] ?: throw IllegalArgumentException("Unknown local: $ref"))
                }
                "local.tee" -> {
                    val ref = atoms.getOrElse(++i) { "0" }
                    out.write(0x22)
                    writeULEB(out, ref.toIntOrNull() ?: localMap[ref] ?: throw IllegalArgumentException("Unknown local: $ref"))
                }
                "i32.add" -> out.write(0x6A)
                "i32.sub" -> out.write(0x6B)
                "i32.mul" -> out.write(0x6C)
                "i32.div_s" -> out.write(0x6D)
                "i32.rem_s" -> out.write(0x6F)
                "i32.and" -> out.write(0x71)
                "i32.or" -> out.write(0x72)
                "i32.xor" -> out.write(0x73)
                "i32.shl" -> out.write(0x74)
                "i32.shr_s" -> out.write(0x75)
                "i32.eqz" -> out.write(0x45)
                "i32.eq" -> out.write(0x46)
                "i32.ne" -> out.write(0x47)
                "i32.lt_s" -> out.write(0x48)
                "i32.gt_s" -> out.write(0x4A)
                "i32.le_s" -> out.write(0x4C)
                "i32.ge_s" -> out.write(0x4E)
                "drop" -> out.write(0x1A)
                "return" -> out.write(0x0F)
                "nop" -> out.write(0x01)
                "call" -> {
                    val ref = atoms.getOrElse(++i) { "0" }
                    out.write(0x10)
                    writeULEB(out, ref.toIntOrNull() ?: funcMap[ref] ?: throw IllegalArgumentException("Unknown func: $ref"))
                }
                "block" -> {
                    out.write(0x02)
                    val label = if (atoms.getOrNull(i + 1)?.startsWith("$") == true) atoms[++i] else null
                    labelStack.addFirst(label)
                    out.write(VOID.toInt())
                }
                "loop" -> {
                    out.write(0x03)
                    val label = if (atoms.getOrNull(i + 1)?.startsWith("$") == true) atoms[++i] else null
                    labelStack.addFirst(label)
                    out.write(VOID.toInt())
                }
                "if" -> {
                    out.write(0x04)
                    labelStack.addFirst(null)
                    if (atoms.getOrNull(i + 1) == "(" && atoms.getOrNull(i + 2) == "result") {
                        val resType = atoms.getOrNull(i + 3)
                        require(resType == "i32" && atoms.getOrNull(i + 4) == ")") {
                            "Malformed (result ...) on 'if': expected (result i32)."
                        }
                        out.write(I32.toInt())
                        i += 4
                    } else {
                        out.write(VOID.toInt())
                    }
                }
                "else" -> out.write(0x05)
                "end" -> {
                    out.write(0x0B)
                    if (labelStack.isNotEmpty()) labelStack.removeFirst()
                }
                "br" -> {
                    val ref = atoms.getOrElse(++i) { "0" }
                    out.write(0x0C)
                    writeULEB(out, resolveLabel(ref, labelStack))
                }
                "br_if" -> {
                    val ref = atoms.getOrElse(++i) { "0" }
                    out.write(0x0D)
                    writeULEB(out, resolveLabel(ref, labelStack))
                }
                else -> if (op.startsWith("$")) {
                    // ignore standalone label atom
                } else {
                    throw IllegalArgumentException("Unsupported WAT instruction: '$op'")
                }
            }
            i++
        }
        out.write(0x0B) // end of function
        return out.toByteArray()
    }

    private fun resolveLabel(ref: String, stack: ArrayDeque<String?>): Int {
        ref.toIntOrNull()?.let { return it }
        val idx = stack.indexOfFirst { it == ref }
        if (idx < 0) throw IllegalArgumentException("Unknown label: $ref")
        return idx
    }

    private fun parseI32Literal(raw: String): Int {
        val clean = raw.replace("_", "")
        return when {
            clean.startsWith("-0x", ignoreCase = true) -> {
                val mag = clean.substring(3).toLongOrNull(16)
                    ?: throw IllegalArgumentException("Invalid i32.const literal: '$raw'")
                require(mag in 0L..0x80000000L) { "i32.const out of range: '$raw'" }
                (-mag).toInt()
            }
            clean.startsWith("0x", ignoreCase = true) -> {
                val v = clean.substring(2).toLongOrNull(16)
                    ?: throw IllegalArgumentException("Invalid i32.const literal: '$raw'")
                require(v in 0L..0xFFFFFFFFL) { "i32.const out of range: '$raw'" }
                v.toInt()
            }
            else -> clean.toIntOrNull()
                ?: throw IllegalArgumentException("Invalid i32.const literal: '$raw'")
        }
    }

    private fun flattenBody(nodes: List<SExpr>, depth: Int): List<String> {
        require(depth <= MAX_AST_DEPTH) { "WAT expression nesting exceeds max depth ($MAX_AST_DEPTH)." }
        val result = mutableListOf<String>()
        nodes.forEach { n ->
            when (n) {
                is SExpr.Atom -> result.add(n.text)
                is SExpr.ListNode -> {
                    // Folded S-expression (i32.add (local.get 0) (local.get 1))
                    val head = (n.items.firstOrNull() as? SExpr.Atom)?.text ?: return@forEach
                    if (head == "result") {
                        result.addAll(listOf("(", "result", (n.items.getOrNull(1) as? SExpr.Atom)?.text ?: "", ")"))
                    } else if (head in setOf("i32.const", "local.get", "local.set", "local.tee", "call", "br", "br_if")) {
                        result.add(head)
                        n.items.drop(1).forEach { result.addAll(flattenBody(listOf(it), depth + 1)) }
                    } else {
                        n.items.drop(1).forEach { result.addAll(flattenBody(listOf(it), depth + 1)) }
                        result.add(head)
                    }
                }
            }
        }
        return result
    }

    private fun tokenize(src: String): List<String> {
        val out = mutableListOf<String>()
        var i = 0
        val n = src.length
        while (i < n) {
            if (out.size >= MAX_TOKENS) {
                throw IllegalArgumentException("WAT token count exceeds limit ($MAX_TOKENS).")
            }
            val c = src[i]
            if (c.isWhitespace()) { i++; continue }
            if (c == ';' && i + 1 < n && src[i + 1] == ';') {
                while (i < n && src[i] != '\n') i++
                continue
            }
            if (c == '(' && i + 1 < n && src[i + 1] == ';') {
                val end = src.indexOf(";)", i + 2)
                i = if (end < 0) n else end + 2
                continue
            }
            if (c == '(' || c == ')') { out.add(c.toString()); i++; continue }
            if (c == '"') {
                val start = i++
                while (i < n && src[i] != '"') {
                    if (src[i] == '\\' && i + 1 < n) i++
                    i++
                }
                if (i >= n) throw IllegalArgumentException("Unterminated string literal in WAT.")
                i++
                out.add(src.substring(start, i))
                continue
            }
            val start = i
            while (i < n && !src[i].isWhitespace() && src[i] != '(' && src[i] != ')') i++
            out.add(src.substring(start, i))
        }
        return out
    }

    private fun parseList(tokens: List<String>, cursor: IntArray, depth: Int): SExpr {
        require(depth <= MAX_AST_DEPTH) { "WAT nesting exceeds max depth ($MAX_AST_DEPTH)." }
        val tok = tokens.getOrElse(cursor[0]++) { throw IllegalArgumentException("Unexpected end of WAT") }
        if (tok != "(") return SExpr.Atom(tok)
        val items = mutableListOf<SExpr>()
        while (cursor[0] < tokens.size && tokens[cursor[0]] != ")") {
            items.add(parseList(tokens, cursor, depth + 1))
        }
        require(cursor[0] < tokens.size && tokens[cursor[0]] == ")") { "Unclosed '(' in WAT" }
        cursor[0]++
        return SExpr.ListNode(items)
    }

    private fun writeSection(out: ByteArrayOutputStream, id: Int, payload: ByteArray) {
        out.write(id)
        writeULEB(out, payload.size)
        out.write(payload)
    }

    private fun writeULEB(out: ByteArrayOutputStream, value: Int) {
        var v = value
        do {
            var b = v and 0x7F
            v = v ushr 7
            if (v != 0) b = b or 0x80
            out.write(b)
        } while (v != 0)
    }

    private fun writeSLEB(out: ByteArrayOutputStream, value: Int) {
        var v = value
        var more = true
        while (more) {
            var b = v and 0x7F
            v = v shr 7
            val signBit = (b and 0x40) != 0
            if ((v == 0 && !signBit) || (v == -1 && signBit)) {
                more = false
            } else {
                b = b or 0x80
            }
            out.write(b)
        }
    }
}
