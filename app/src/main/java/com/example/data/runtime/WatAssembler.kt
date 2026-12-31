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

    private const val MAX_SOURCE_CHARS = 128 * 1024
    private const val MAX_TOKENS = 16_384
    private const val MAX_NESTING_DEPTH = 128
    private const val MAX_FUNCTIONS = 256

    private const val I32: Byte = 0x7F
    private const val VOID: Byte = 0x40

    fun assemble(watSource: String): Result<ByteArray> = runCatching {
        require(watSource.length <= MAX_SOURCE_CHARS) {
            "WAT source exceeds the 128 KiB on-device assembly limit."
        }
        val tokens = tokenize(watSource)
        val cursor = intArrayOf(0)
        val root = parseList(tokens, cursor)
        require(cursor[0] == tokens.size) { "Unexpected trailing tokens after WAT module." }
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
                require(funcs.size < MAX_FUNCTIONS) {
                    "WAT module exceeds the $MAX_FUNCTIONS function safety limit."
                }
                val sig = parseFunc(item, funcs.size)
                if (sig.name != null) nameToIdx[sig.name] = sig.index
                funcs.add(sig)
            } else if (head == "export") {
                val expName = (item.items.getOrNull(1) as? SExpr.Atom)?.text?.trim('"')
                val desc = item.items.getOrNull(2) as? SExpr.ListNode
                if (expName != null && desc != null && desc.items.firstOrNull() == SExpr.Atom("func")) {
                    val ref = (desc.items.getOrNull(1) as? SExpr.Atom)?.text
                    if (ref != null) rawExports.add(expName to ref)
                }
            }
        }
        require(funcs.isNotEmpty()) { "WASM module must declare at least one (func ...)." }

        // Build WASM binary header
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x00, 0x61, 0x73, 0x6D)) // \0asm
        out.write(byteArrayOf(0x01, 0x00, 0x00, 0x00)) // version 1

        // Section 1: Type section. Identical signatures share one entry.
        val typeIndexBySignature = linkedMapOf<Pair<List<Byte>, List<Byte>>, Int>()
        funcs.forEach { function ->
            val signature = function.params.map { it.second } to function.results
            typeIndexBySignature.getOrPut(signature) { typeIndexBySignature.size }
        }
        val typeSec = ByteArrayOutputStream()
        writeULEB(typeSec, typeIndexBySignature.size)
        typeIndexBySignature.keys.forEach { (params, results) ->
            typeSec.write(0x60)
            writeULEB(typeSec, params.size)
            params.forEach { typeSec.write(it.toInt()) }
            writeULEB(typeSec, results.size)
            results.forEach { typeSec.write(it.toInt()) }
        }
        writeSection(out, 1, typeSec.toByteArray())

        // Section 3: Map each function to its deduplicated type index.
        val funcSec = ByteArrayOutputStream()
        writeULEB(funcSec, funcs.size)
        funcs.forEach { function ->
            val signature = function.params.map { it.second } to function.results
            writeULEB(funcSec, typeIndexBySignature.getValue(signature))
        }
        writeSection(out, 3, funcSec.toByteArray())

        // Section 7: Export section
        val allExports = mutableListOf<Pair<String, Int>>()
        funcs.forEach { f -> if (f.exportName != null) allExports.add(f.exportName to f.index) }
        rawExports.forEach { (expName, ref) ->
            val idx = ref.toIntOrNull() ?: nameToIdx[ref]
            if (idx != null && allExports.none { it.first == expName }) {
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
                    "export" -> {
                        exportName = (item.items.getOrNull(1) as? SExpr.Atom)?.text?.trim('"')
                        require(!exportName.isNullOrBlank()) { "WAT export names must not be blank." }
                    }
                    "param" -> {
                        val rest = item.items.drop(1).mapNotNull { (it as? SExpr.Atom)?.text }
                        var cursor = 0
                        while (cursor < rest.size) {
                            val name = rest[cursor]
                            if (name.startsWith("$")) {
                                require(rest.getOrNull(cursor + 1) == "i32") { "Only i32 parameters are supported." }
                                params.add(name to I32)
                                cursor += 2
                            } else {
                                require(name == "i32") { "Only i32 parameters are supported." }
                                params.add(null to I32)
                                cursor++
                            }
                        }
                    }
                    "result" -> {
                        val resultTypes = item.items.drop(1).mapNotNull { (it as? SExpr.Atom)?.text }
                        require(resultTypes.size <= 1 && resultTypes.all { it == "i32" }) {
                            "Only zero or one i32 result is supported."
                        }
                        if (resultTypes.isNotEmpty()) results.add(I32)
                    }
                    "local" -> {
                        val rest = item.items.drop(1).mapNotNull { (it as? SExpr.Atom)?.text }
                        var cursor = 0
                        while (cursor < rest.size) {
                            val name = rest[cursor]
                            if (name.startsWith("$")) {
                                require(rest.getOrNull(cursor + 1) == "i32") { "Only i32 locals are supported." }
                                locals.add(name to I32)
                                cursor += 2
                            } else {
                                require(name == "i32") { "Only i32 locals are supported." }
                                locals.add(null to I32)
                                cursor++
                            }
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
        val atoms = flattenBody(func.body)
        var i = 0
        while (i < atoms.size) {
            val op = atoms[i]
            when (op) {
                "i32.const" -> {
                    out.write(0x41)
                    writeSLEB(out, parseI32Literal(atoms.getOrElse(++i) { "0" }))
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

    private fun parseI32Literal(raw: String): Int {
        val token = raw.replace("_", "")
        val negative = token.startsWith("-")
        val unsignedToken = token.removePrefix("-").removePrefix("+")
        val radix = if (unsignedToken.startsWith("0x", ignoreCase = true)) 16 else 10
        val digits = if (radix == 16) unsignedToken.substring(2) else unsignedToken
        require(digits.isNotEmpty()) { "Invalid i32 constant: '$raw'." }
        val magnitude = digits.toLong(radix)
        val signedValue = if (negative) -magnitude else magnitude
        require(signedValue in Int.MIN_VALUE.toLong()..0xFFFF_FFFFL) {
            "i32 constant is outside the signed/unsigned 32-bit range: '$raw'."
        }
        return signedValue.toInt()
    }

    private fun resolveLabel(ref: String, stack: ArrayDeque<String?>): Int {
        ref.toIntOrNull()?.let { return it }
        val idx = stack.indexOfFirst { it == ref }
        if (idx < 0) throw IllegalArgumentException("Unknown label: $ref")
        return idx
    }

    private fun flattenBody(nodes: List<SExpr>): List<String> {
        val result = mutableListOf<String>()
        nodes.forEach { n ->
            when (n) {
                is SExpr.Atom -> result.add(n.text)
                is SExpr.ListNode -> {
                    // Folded S-expression (i32.add (local.get 0) (local.get 1))
                    val head = (n.items.firstOrNull() as? SExpr.Atom)?.text ?: return@forEach
                    if (head == "result") {
                        val resultType = (n.items.getOrNull(1) as? SExpr.Atom)?.text ?: "i32"
                        require(resultType == "i32") { "Only i32 block results are supported." }
                        result.addAll(listOf("(", "result", resultType, ")"))
                    } else if (head in setOf("i32.const", "local.get", "local.set", "local.tee", "call", "br", "br_if")) {
                        result.add(head)
                        n.items.drop(1).forEach { result.addAll(flattenBody(listOf(it))) }
                    } else {
                        n.items.drop(1).forEach { result.addAll(flattenBody(listOf(it))) }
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
        fun addToken(token: String) {
            require(out.size < MAX_TOKENS) { "WAT source exceeds the $MAX_TOKENS token safety limit." }
            out.add(token)
        }
        while (i < n) {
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
            if (c == '(' || c == ')') { addToken(c.toString()); i++; continue }
            if (c == '"') {
                val start = i++
                while (i < n && src[i] != '"') {
                    if (src[i] == '\\' && i + 1 < n) i++
                    i++
                }
                if (i < n) i++
                addToken(src.substring(start, i))
                continue
            }
            val start = i
            while (i < n && !src[i].isWhitespace() && src[i] != '(' && src[i] != ')') i++
            addToken(src.substring(start, i))
        }
        return out
    }

    private fun parseList(
        tokens: List<String>,
        cursor: IntArray,
        depth: Int = 0
    ): SExpr {
        require(depth <= MAX_NESTING_DEPTH) {
            "WAT module exceeds the $MAX_NESTING_DEPTH nesting safety limit."
        }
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
