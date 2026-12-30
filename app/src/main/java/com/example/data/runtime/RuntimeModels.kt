package com.example.data.runtime

/**
 * Supported programming runtimes in Forge Studio.
 * All 9 languages are integrated across Runtime Lab, Codex Editor, Knowledge/Skills, and Deploy configs.
 */
enum class RuntimeLanguage(
    val id: String,
    val label: String,
    val shortLabel: String,
    val extension: String,
    val wandboxFilter: String,
    val pistonName: String,
    val supportsOnDevice: Boolean,
    val onDeviceNote: String
) {
    NODE_JS(
        id = "nodejs",
        label = "Node.js / JS",
        shortLabel = "Node",
        extension = "js",
        wandboxFilter = "nodejs",
        pistonName = "javascript",
        supportsOnDevice = true,
        onDeviceNote = "On-device V8 + Node shims (offline)"
    ),
    PYTHON(
        id = "python",
        label = "Python",
        shortLabel = "Python",
        extension = "py",
        wandboxFilter = "cpython",
        pistonName = "python",
        supportsOnDevice = true,
        onDeviceNote = "On-device Python-Lite engine (offline) · Full CPython in Cloud"
    ),
    LUA(
        id = "lua",
        label = "Lua",
        shortLabel = "Lua",
        extension = "lua",
        wandboxFilter = "lua",
        pistonName = "lua",
        supportsOnDevice = true,
        onDeviceNote = "On-device Lua core engine (offline)"
    ),
    GO(
        id = "go",
        label = "Go",
        shortLabel = "Go",
        extension = "go",
        wandboxFilter = "go",
        pistonName = "go",
        supportsOnDevice = false,
        onDeviceNote = "Compiled via Cloud Sandbox (Wandbox / Custom Piston)"
    ),
    RUST(
        id = "rust",
        label = "Rust",
        shortLabel = "Rust",
        extension = "rs",
        wandboxFilter = "rust",
        pistonName = "rust",
        supportsOnDevice = false,
        onDeviceNote = "Compiled via Cloud Sandbox (Wandbox / Custom Piston)"
    ),
    WASM(
        id = "wasm",
        label = "WebAssembly",
        shortLabel = "WASM",
        extension = "wat",
        wandboxFilter = "",
        pistonName = "",
        supportsOnDevice = true,
        onDeviceNote = "On-device WAT assembler & Chromium WebAssembly.instantiate"
    ),
    C_LANG(
        id = "c",
        label = "C",
        shortLabel = "C",
        extension = "c",
        wandboxFilter = "gcc",
        pistonName = "c",
        supportsOnDevice = false,
        onDeviceNote = "Compiled via Cloud Sandbox (GCC / Custom Piston)"
    ),
    BLOOD(
        id = "blood",
        label = "Blood",
        shortLabel = "Blood",
        extension = "blood",
        wandboxFilter = "",
        pistonName = "",
        supportsOnDevice = true,
        onDeviceNote = "On-device algebraic effects subset (blood-lang.org inspired)"
    ),
    MUNGIL(
        id = "mungil",
        label = "Mungil",
        shortLabel = "Mungil",
        extension = "mgl",
        wandboxFilter = "",
        pistonName = "",
        supportsOnDevice = true,
        onDeviceNote = "On-device bilingual (ID/EN) micro-scripting language"
    );

    companion object {
        fun fromFileName(fileName: String, content: String = ""): RuntimeLanguage? {
            val lower = fileName.lowercase()
            return when {
                lower.endsWith(".js") || lower.endsWith(".mjs") || lower.endsWith(".cjs") -> NODE_JS
                lower.endsWith(".py") -> PYTHON
                lower.endsWith(".lua") -> LUA
                lower.endsWith(".go") -> GO
                lower.endsWith(".rs") -> RUST
                lower.endsWith(".wat") || lower.endsWith(".wasm") -> WASM
                lower.endsWith(".c") || lower.endsWith(".h") -> C_LANG
                lower.endsWith(".blood") -> BLOOD
                lower.endsWith(".mgl") || lower.endsWith(".mungil") -> MUNGIL
                content.contains("package main") && content.contains("func main") -> GO
                content.contains("effect ") && content.contains("handler ") -> BLOOD
                (content.contains("cetak(") || content.contains("jika ")) && content.contains("akhir") -> MUNGIL
                content.contains("fn main()") -> RUST
                content.contains("#include <stdio.h>") -> C_LANG
                content.trimStart().startsWith("(module") -> WASM
                else -> null
            }
        }

        fun byId(id: String?): RuntimeLanguage =
            entries.firstOrNull { it.id == id } ?: NODE_JS
    }
}

enum class ExecutionMode(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    ON_DEVICE("local", "On-Device"),
    CLOUD_SANDBOX("cloud", "Cloud")
}

data class ExecutionResult(
    val language: RuntimeLanguage,
    val modeUsed: String,
    val compilerName: String,
    val stdout: String,
    val stderr: String,
    val compilerOutput: String = "",
    val exitCode: Int,
    val elapsedMs: Long,
    val ok: Boolean
)

object RuntimeTemplates {
    fun starterCode(language: RuntimeLanguage): String = when (language) {
        RuntimeLanguage.NODE_JS -> """
            // Node.js / JS on Forge Studio (offline V8 + Node shims)
            const path = require('path');
            const items = ['Node.js', 'Python', 'Lua', 'Go', 'Rust', 'WASM', 'C', 'Blood', 'Mungil'];
            const info = {
              runtime: process.version,
              entry: path.join('forge', 'app.js'),
              encoded: Buffer.from('Forge Ready!').toString('base64')
            };
            console.log('Runtimes:', items.join(' · '));
            console.log('Info:', JSON.stringify(info, null, 2));
            console.log('Fibonacci(10):', [0, 1, 1, 2, 3, 5, 8, 13, 21, 34, 55][10]);
        """.trimIndent()

        RuntimeLanguage.PYTHON -> """
            # Python on Forge Studio (On-device Lite or Cloud CPython)
            def fib(n):
                a, b = 0, 1
                for i in range(n):
                    a, b = b, a + b
                return a

            runtimes = ["Node.js", "Python", "Lua", "Go", "Rust", "WASM", "C", "Blood", "Mungil"]
            print("Forge Studio Polyglot:", len(runtimes), "languages")
            for idx in range(8):
                print(f"fib({idx}) = {fib(idx)}")

            scores = [94, 88, 99, 76, 91]
            print("Summary -> min:", min(scores), "max:", max(scores), "sum:", sum(scores))
        """.trimIndent()

        RuntimeLanguage.LUA -> """
            -- Lua on Forge Studio (offline on-device engine)
            local function fact(n)
              if n <= 1 then return 1 end
              return n * fact(n - 1)
            end

            local langs = {"Node", "Python", "Lua", "Go", "Rust", "WASM", "C", "Blood", "Mungil"}
            print("Forge Lua Ready! Languages: " .. #langs)
            for i = 1, #langs do
              print(i .. ": " .. langs[i])
            end
            print("6! = " .. fact(6))
            print("math.sqrt(144) = " .. math.sqrt(144))
        """.trimIndent()

        RuntimeLanguage.GO -> """
            package main

            import "fmt"

            func fib(n int) int {
                a, b := 0, 1
                for i := 0; i < n; i++ {
                    a, b = b, a+b
                }
                return a
            }

            func main() {
                fmt.Println("Hello from Go inside Forge Studio!")
                for i := 0; i <= 10; i++ {
                    fmt.Printf("fib(%d) = %d\n", i, fib(i))
                }
            }
        """.trimIndent()

        RuntimeLanguage.RUST -> """
            fn fib(n: u32) -> u64 {
                let (mut a, mut b) = (0u64, 1u64);
                for _ in 0..n {
                    let next = a + b;
                    a = b;
                    b = next;
                }
                a
            }

            fn main() {
                println!("Hello from Rust inside Forge Studio!");
                let seq: Vec<u64> = (0..10).map(fib).collect();
                println!("Fibonacci: {:?}", seq);
            }
        """.trimIndent()

        RuntimeLanguage.WASM -> """
            ;; WebAssembly Text (WAT) - assembled & run natively on-device!
            (module
              (func (export "add") (param i32 i32) (result i32)
                local.get 0
                local.get 1
                i32.add)
              (func (export "square") (param i32) (result i32)
                local.get 0
                local.get 0
                i32.mul)
              (func (export "main") (result i32)
                i32.const 19
                i32.const 23
                i32.add)
            )
        """.trimIndent()

        RuntimeLanguage.C_LANG -> """
            #include <stdio.h>

            int fib(int n) {
                int a = 0, b = 1, t;
                for (int i = 0; i < n; i++) {
                    t = a + b;
                    a = b;
                    b = t;
                }
                return a;
            }

            int main(void) {
                printf("Hello from C inside Forge Studio!\n");
                for (int i = 0; i <= 10; i++) {
                    printf("fib(%d) = %d\n", i, fib(i));
                }
                return 0;
            }
        """.trimIndent()

        RuntimeLanguage.BLOOD -> """
            // Blood algebraic effects subset on Forge Studio (offline)
            effect Counter {
                op get() -> i32;
                op inc(n: i32) -> ();
            }

            deep handler LocalCounter for Counter {
                let mut count: i32 = 0;
                return(x) { x }
                op get() { resume(count) }
                op inc(n) {
                    count = count + n;
                    resume(())
                }
            }

            fn bump_twice() / {Counter} {
                perform Counter.inc(1);
                perform Counter.inc(2);
                return perform Counter.get();
            }

            fn main() {
                let total = with LocalCounter { count: 0 } handle {
                    bump_twice()
                };
                println_str("Blood Counter result:");
                println_int(total);
            }
        """.trimIndent()

        RuntimeLanguage.MUNGIL -> """
            # Mungil — bahasa skrip mikro dwibahasa (ID/EN) bawaan Forge Studio
            tetap nama = "Forge Studio"

            fungsi faktorial(n)
                jika n <= 1 maka
                    kembali 1
                akhir
                kembali n * faktorial(n - 1)
            akhir

            cetak("Halo dari Mungil di " .. nama .. "!")
            var total = 0
            untuk i = 1..5 lakukan
                total = total + i
                cetak("i=" .. i .. " -> " .. i .. "! = " .. faktorial(i))
            akhir

            var skor = [90, 82, 95]
            tambah(skor, 100)
            cetak("Jumlah 1..5:", total)
            cetak("Skor:", skor, "panjang:", panjang(skor), "maks:", maks(90, 82, 95, 100))
        """.trimIndent()
    }
}
