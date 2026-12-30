package com.example.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/**
 * Lightweight single-pass syntax highlighter designed for low-entry Android devices (Itel A70).
 * Caps styling work at MAX_HIGHLIGHT_CHARS to prevent ANR, GC thrash, or frame drops on large files.
 * Colors come from the active MaterialTheme ColorScheme (never hardcoded hex strings inside UI).
 */
@Immutable
data class SyntaxColors(
    val keyword: Color,
    val string: Color,
    val comment: Color,
    val number: Color,
    val tag: Color
)

class CodeSyntaxTransformation(
    private val colors: SyntaxColors,
    private val language: String
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty() || raw.length > MAX_HIGHLIGHT_CHARS) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val highlighted = highlightCode(raw, colors, language)
        return TransformedText(highlighted, OffsetMapping.Identity)
    }

    companion object {
        const val MAX_HIGHLIGHT_CHARS = 60_000
    }
}

private val KEYWORDS = setOf(
    // JS / Node / Kotlin / C / Go / Rust
    "const", "let", "var", "function", "return", "if", "else", "elif", "elseif", "for", "while",
    "switch", "case", "break", "continue", "class", "extends", "new", "try", "except",
    "catch", "finally", "async", "await", "import", "export", "from", "true", "True",
    "false", "False", "null", "None", "nil", "undefined", "fun", "val", "object", "data", "sealed",
    "when", "override", "private", "public", "suspend", "package", "this",
    // Python / Lua
    "def", "pass", "lambda", "in", "and", "or", "not", "local", "then", "end", "do", "repeat", "until",
    // Go / Rust / C
    "func", "go", "defer", "chan", "struct", "type", "interface", "fn", "mut", "pub", "impl", "match",
    "loop", "use", "mod", "enum", "int", "void", "char", "float", "double", "include", "define", "sizeof",
    // WASM / WAT
    "module", "param", "result", "i32", "i64", "f32", "f64", "call", "block",
    // Blood (algebraic effects)
    "effect", "handler", "deep", "shallow", "perform", "resume", "with", "handle", "op",
    "println_int", "println_str",
    // Mungil (Indonesian / English micro-script)
    "tetap", "fungsi", "akhir", "cetak", "tulis", "jika", "maka", "lain", "selama", "untuk",
    "dalam", "langkah", "lakukan", "kembali", "henti", "lanjut", "benar", "salah", "kosong",
    "dan", "atau", "bukan"
)

fun detectCodeLanguage(fileName: String, content: String): String {
    val lower = fileName.lowercase()
    return when {
        lower.endsWith(".html") || lower.endsWith(".htm") -> "html"
        lower.endsWith(".json") -> "json"
        lower.endsWith(".kt") || lower.endsWith(".kts") -> "kotlin"
        lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".cjs") || lower.endsWith(".ts") -> "js"
        lower.endsWith(".py") -> "python"
        lower.endsWith(".lua") -> "lua"
        lower.endsWith(".go") -> "go"
        lower.endsWith(".rs") -> "rust"
        lower.endsWith(".wat") || lower.endsWith(".wasm") -> "wat"
        lower.endsWith(".c") || lower.endsWith(".h") -> "c"
        lower.endsWith(".blood") -> "blood"
        lower.endsWith(".mgl") || lower.endsWith(".mungil") -> "mungil"
        lower.endsWith(".css") -> "css"
        lower.endsWith(".yml") || lower.endsWith(".yaml") -> "yaml"
        lower.endsWith(".md") -> "markdown"
        content.contains("<!DOCTYPE", ignoreCase = true) || content.contains("<html", ignoreCase = true) -> "html"
        content.contains("package main") && content.contains("func main") -> "go"
        content.contains("effect ") && content.contains("handler ") -> "blood"
        (content.contains("cetak(") || content.contains("jika ")) && content.contains("akhir") -> "mungil"
        content.contains("fn main()") -> "rust"
        content.contains("#include <") -> "c"
        content.trimStart().startsWith("(module") -> "wat"
        content.trimStart().startsWith("{") -> "json"
        else -> "code"
    }
}

private fun highlightCode(
    raw: String,
    colors: SyntaxColors,
    language: String
): AnnotatedString = buildAnnotatedString {
    append(raw)
    val keywordStyle = SpanStyle(color = colors.keyword)
    val stringStyle = SpanStyle(color = colors.string)
    val commentStyle = SpanStyle(color = colors.comment)
    val numberStyle = SpanStyle(color = colors.number)
    val tagStyle = SpanStyle(color = colors.tag)

    val n = raw.length
    var i = 0
    while (i < n) {
        val c = raw[i]

        // HTML comment <!-- ... -->
        if (c == '<' && i + 3 < n && raw[i + 1] == '!' && raw[i + 2] == '-' && raw[i + 3] == '-') {
            val end = raw.indexOf("-->", i + 4).let { if (it < 0) n else it + 3 }
            addStyle(commentStyle, i, end)
            i = end
            continue
        }

        // Line comment //
        if (c == '/' && i + 1 < n && raw[i + 1] == '/') {
            val end = raw.indexOf('\n', i + 2).let { if (it < 0) n else it }
            addStyle(commentStyle, i, end)
            i = end
            continue
        }

        // Block comment /* ... */
        if (c == '/' && i + 1 < n && raw[i + 1] == '*') {
            val end = raw.indexOf("*/", i + 2).let { if (it < 0) n else it + 2 }
            addStyle(commentStyle, i, end)
            i = end
            continue
        }

        // Lua line comment --
        if (c == '-' && i + 1 < n && raw[i + 1] == '-' && (language == "lua" || language == "code")) {
            val end = raw.indexOf('\n', i + 2).let { if (it < 0) n else it }
            addStyle(commentStyle, i, end)
            i = end
            continue
        }

        // WAT line comment ;;
        if (c == ';' && i + 1 < n && raw[i + 1] == ';' && (language == "wat" || language == "code")) {
            val end = raw.indexOf('\n', i + 2).let { if (it < 0) n else it }
            addStyle(commentStyle, i, end)
            i = end
            continue
        }

        // Markdown / YAML / Python / Mungil / C preprocessor #
        if (c == '#' && (language == "markdown" || language == "yaml" || language == "python" || language == "mungil" || language == "c")) {
            val isStart = i == 0 || raw[i - 1] == '\n'
            if (isStart || language == "python" || language == "mungil") {
                val end = raw.indexOf('\n', i + 1).let { if (it < 0) n else it }
                addStyle(if (language == "markdown" || language == "c") tagStyle else commentStyle, i, end)
                i = end
                continue
            }
        }

        // Strings: "...", '...', `...`
        if (c == '"' || c == '\'' || c == '`') {
            var j = i + 1
            while (j < n) {
                val sc = raw[j]
                if (sc == '\\') {
                    j += 2
                    continue
                }
                if (sc == c) {
                    j++
                    break
                }
                if (sc == '\n' && c != '`') break
                j++
            }
            addStyle(stringStyle, i, minOf(j, n))
            i = minOf(j, n)
            continue
        }

        // HTML tag name (<div, </body, <!DOCTYPE)
        if (c == '<' && (language == "html" || language == "code")) {
            val next = if (i + 1 < n) raw[i + 1] else ' '
            if (next.isLetter() || next == '/' || next == '!') {
                var j = i + 1
                if (j < n && (raw[j] == '/' || raw[j] == '!')) j++
                while (j < n && (raw[j].isLetterOrDigit() || raw[j] == '-' || raw[j] == ':')) j++
                if (j > i + 1) {
                    addStyle(tagStyle, i, j)
                    i = j
                    continue
                }
            }
        }

        // Numbers
        if (c.isDigit() && (i == 0 || !raw[i - 1].isLetterOrDigit() && raw[i - 1] != '_')) {
            var j = i + 1
            while (j < n && (raw[j].isDigit() || raw[j] == '.')) j++
            addStyle(numberStyle, i, j)
            i = j
            continue
        }

        // Identifiers / Keywords
        if (c.isLetter() || c == '_') {
            var j = i + 1
            while (j < n && (raw[j].isLetterOrDigit() || raw[j] == '_')) j++
            val word = raw.substring(i, j)
            if (word in KEYWORDS) {
                addStyle(keywordStyle, i, j)
            }
            i = j
            continue
        }

        i++
    }
}
