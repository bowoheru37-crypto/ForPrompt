package com.example

import com.example.data.EcosystemCatalog
import com.example.data.deploy.DeployTemplates
import com.example.data.network.IntegrationsClient
import com.example.data.runtime.LocalBloodInterpreter
import com.example.data.runtime.LocalLuaInterpreter
import com.example.data.runtime.LocalMungilInterpreter
import com.example.data.runtime.LocalPythonInterpreter
import com.example.data.runtime.RuntimeLanguage
import com.example.data.runtime.RuntimeTemplates
import com.example.data.runtime.WatAssembler
import com.example.data.DeployTarget
import com.example.ui.GenState
import com.example.ui.isBusy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ForgeCoreUnitTest {

    @Test
    fun luaStarterTemplate_runsCleanly() {
        val res = LocalLuaInterpreter.execute(RuntimeTemplates.starterCode(RuntimeLanguage.LUA))
        assertTrue("Expected ok=true, stderr=${res.stderr}", res.ok)
        assertTrue(res.stdout.contains("6! = 720"))
        assertTrue(res.stdout.contains("math.sqrt(144) = 12"))
    }

    @Test
    fun luaBreakInWhileAndRepeat_exitsCleanly() {
        val script = """
            local i = 0
            while true do
              i = i + 1
              if i == 3 then break end
            end
            print("w=" .. i)
            local j = 0
            repeat
              j = j + 1
              if j == 2 then break end
            until j == 10
            print("r=" .. j)
        """.trimIndent()
        val res = LocalLuaInterpreter.execute(script)
        assertTrue("Expected ok=true, stderr=${res.stderr}", res.ok)
        assertTrue(res.stdout.contains("w=3"))
        assertTrue(res.stdout.contains("r=2"))
    }

    @Test
    fun luaZeroStepFor_failsSafely() {
        val res = LocalLuaInterpreter.execute("for i = 1, 5, 0 do print(i) end")
        assertFalse(res.ok)
        assertTrue(res.stderr.contains("step cannot be 0"))
    }

    @Test
    fun pythonStarterTemplate_runsCleanly() {
        val res = LocalPythonInterpreter.execute(RuntimeTemplates.starterCode(RuntimeLanguage.PYTHON))
        assertTrue("Expected ok=true, stderr=${res.stderr}", res.ok)
        assertTrue(res.stdout.contains("fib(7) = 13"))
        assertTrue(res.stdout.contains("min: 76"))
    }

    @Test
    fun pythonPrefixKeywordsAndIndexAssign_workProperly() {
        val script = """
            password = "secret"
            return_val = 42
            arr = [10, 20, 30]
            arr[1] = 99
            meta = {"ok": "yes"}
            meta["lang"] = "py"
            print(f"{password}:{return_val}:{arr[1]}:{meta['lang']}")
        """.trimIndent()
        val res = LocalPythonInterpreter.execute(script)
        assertTrue("Expected ok=true, stderr=${res.stderr}", res.ok)
        assertEquals("secret:42:99:py", res.stdout)
    }

    @Test
    fun pythonInvalidDef_failsGracefully() {
        val res = LocalPythonInterpreter.execute("def broken:\n    print(1)")
        assertFalse(res.ok)
        assertTrue(res.stderr.contains("invalid function definition"))
    }

    @Test
    fun watAssembler_buildsValidWasmBinaryHeader() {
        val res = WatAssembler.assemble(RuntimeTemplates.starterCode(RuntimeLanguage.WASM))
        assertTrue("WAT assemble failed: ${res.exceptionOrNull()?.message}", res.isSuccess)
        val bytes = res.getOrThrow()
        assertTrue(bytes.size > 12)
        // Magic \0asm and version 1
        assertEquals(0x00.toByte(), bytes[0])
        assertEquals(0x61.toByte(), bytes[1])
        assertEquals(0x73.toByte(), bytes[2])
        assertEquals(0x6D.toByte(), bytes[3])
        assertEquals(0x01.toByte(), bytes[4])
    }

    @Test
    fun watAssembler_trailingBackslashDoesNotCrash() {
        val badWat = "(module (func (export \"a\\\") (result i32) i32.const 1))"
        val res = WatAssembler.assemble(badWat)
        assertTrue(res.isFailure)
    }

    @Test
    fun runtimeLanguageDetection_coversAllNineLanguages() {
        assertEquals(RuntimeLanguage.NODE_JS, RuntimeLanguage.fromFileName("index.js"))
        assertEquals(RuntimeLanguage.PYTHON, RuntimeLanguage.fromFileName("app.py"))
        assertEquals(RuntimeLanguage.LUA, RuntimeLanguage.fromFileName("game.lua"))
        assertEquals(RuntimeLanguage.GO, RuntimeLanguage.fromFileName("main.go"))
        assertEquals(RuntimeLanguage.RUST, RuntimeLanguage.fromFileName("lib.rs"))
        assertEquals(RuntimeLanguage.WASM, RuntimeLanguage.fromFileName("math.wat"))
        assertEquals(RuntimeLanguage.WASM, RuntimeLanguage.fromFileName("bin.wasm"))
        assertEquals(RuntimeLanguage.C_LANG, RuntimeLanguage.fromFileName("main.c"))
        assertEquals(RuntimeLanguage.BLOOD, RuntimeLanguage.fromFileName("counter.blood"))
        assertEquals(RuntimeLanguage.MUNGIL, RuntimeLanguage.fromFileName("halo.mgl"))
        assertEquals(RuntimeLanguage.MUNGIL, RuntimeLanguage.fromFileName("skrip.mungil"))
        assertEquals(RuntimeLanguage.GO, RuntimeLanguage.fromFileName("snippet.txt", "package main\nfunc main(){}"))
        assertEquals(
            RuntimeLanguage.BLOOD,
            RuntimeLanguage.fromFileName("snippet.txt", "effect Ask { op get() -> i32; }\ndeep handler H for Ask {}")
        )
        assertEquals(
            RuntimeLanguage.MUNGIL,
            RuntimeLanguage.fromFileName("snippet.txt", "jika benar maka\n cetak(1)\nakhir")
        )
        assertEquals(9, RuntimeLanguage.entries.size)
    }

    @Test
    fun gitHubSlugNormalization_stripsQueryFragmentAndSuffix() {
        val client = IntegrationsClient()
        assertEquals(
            "owner/repo",
            client.normalizeGitHubSlug("https://github.com/owner/repo.git?tab=readme#top")
        )
        assertEquals("google/compose-samples", client.normalizeGitHubSlug("github.com/google/compose-samples/tree/main"))
    }

    @Test
    fun ecosystemCatalog_hasNoDuplicates() {
        val endpoints = EcosystemCatalog.defaultPlugins.map { it.endpoint }
        assertEquals(endpoints.size, endpoints.toSet().size)
        val titles = EcosystemCatalog.allBrainSeeds.map { it.title.lowercase() }
        assertEquals(titles.size, titles.toSet().size)
    }

    @Test
    fun deployTemplates_dockerAdaptsToLanguage() {
        val pyDocker = DeployTemplates.generateConfig(DeployTarget.DOCKER, "bot.py")
        val goDocker = DeployTemplates.generateConfig(DeployTarget.DOCKER, "server.go")
        val rsDocker = DeployTemplates.generateConfig(DeployTarget.DOCKER, "api.rs")
        val cDocker = DeployTemplates.generateConfig(DeployTarget.DOCKER, "fast.c")
        val bloodDocker = DeployTemplates.generateConfig(DeployTarget.DOCKER, "counter.blood")
        val mungilDocker = DeployTemplates.generateConfig(DeployTarget.DOCKER, "skrip.mgl")
        assertTrue(pyDocker.contains("python"))
        assertTrue(goDocker.contains("golang"))
        assertTrue(rsDocker.contains("rust"))
        assertTrue(cDocker.contains("gcc"))
        assertTrue(bloodDocker.contains("blood-lang.org"))
        assertTrue(bloodDocker.contains("COPY counter.blood ./main.blood"))
        assertTrue(mungilDocker.contains("Mungil"))
        assertTrue(mungilDocker.contains("COPY skrip.mgl ./main.mgl"))
    }

    @Test
    fun deployTemplates_dockerSanitizesUnsafeFilename() {
        val docker = DeployTemplates.generateConfig(DeployTarget.DOCKER, "../evil\nRUN whoami\napp.py")
        assertFalse("Dockerfile should not contain injected RUN line", docker.contains("RUN whoami"))
        assertFalse("Dockerfile should not contain parent traversal", docker.contains("../"))
        assertTrue(docker.contains("COPY app.py ./main.py"))
    }

    @Test
    fun deployTemplates_zipManifestEscapesQuotesAndControlChars() {
        val out = java.io.ByteArrayOutputStream()
        DeployTemplates.writeProjectZip(
            outputStream = out,
            projectTitle = "Neon \"Runner\" \\ v2\nDemo",
            htmlOrCode = "<html></html>"
        )
        var manifest = ""
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(out.toByteArray())).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "manifest.json") {
                    manifest = zis.readBytes().toString(Charsets.UTF_8)
                    break
                }
                entry = zis.nextEntry
            }
        }
        assertTrue("Manifest should be extracted", manifest.isNotBlank())
        assertTrue(manifest.contains("\"name\": \"Neon \\\"Runner\\\" \\\\ v2\\nDemo\""))
    }

    @Test
    fun deployTemplates_htmlCommentStripsBreakoutSequence() {
        val header = DeployTemplates.generateConfig(DeployTarget.HTML_SINGLE, "app --> <script>alert(1)</script>\nline2")
        assertEquals(1, header.split("-->").count { it.contains("Exported from Forge Studio") })
        assertFalse(header.contains("app -->"))
    }

    @Test
    fun deployTemplates_extractCodeBlockStripsNonHtmlFences() {
        val raw = "Here is the fix:\n```python\nprint('ok')\n```\nDone!"
        assertEquals("print('ok')", DeployTemplates.extractCodeBlock(raw))
        assertEquals("plain code", DeployTemplates.extractCodeBlock("  plain code  "))
    }

    @Test
    fun genState_isBusyCoversLoadingAndStreamingOnly() {
        assertFalse(GenState.Idle.isBusy)
        assertTrue(GenState.Loading.isBusy)
        assertTrue(GenState.Streaming("part").isBusy)
        assertFalse(GenState.Success("done").isBusy)
        assertFalse(GenState.Error("fail").isBusy)
    }

    @Test
    fun jsSandbox_extractInlineScriptsFiltersExternalAndJsonBlocks() {
        val html = """
            <!DOCTYPE html>
            <html>
            <head>
              <script src="https://cdn.example.com/lib.js"></script>
              <script type="application/ld+json">{"@type":"WebSite"}</script>
              <script type="importmap">{"imports":{}}</script>
              <script>const greeting = "hi";</script>
            </head>
            <body>
              <script type="text/javascript">console.log(greeting);</script>
              <script>   </script>
            </body>
            </html>
        """.trimIndent()
        val extracted = com.example.data.runtime.JsWasmSandboxRunner.extractInlineScripts(html)
        assertTrue(extracted.contains("const greeting = \"hi\";"))
        assertTrue(extracted.contains("console.log(greeting);"))
        assertTrue(extracted.contains("// --- <script #1> ---"))
        assertTrue(extracted.contains("// --- <script #2> ---"))
        assertFalse(extracted.contains("@type"))
        assertFalse(extracted.contains("imports"))
        assertFalse(extracted.contains("cdn.example.com"))
    }

    @Test
    fun jsSandbox_debugTemplatesNonEmptyAndValid() {
        val templates = com.example.data.runtime.JsWasmSandboxRunner.DEBUG_TEMPLATES
        assertEquals(3, templates.size)
        assertEquals(templates.size, templates.map { it.id }.toSet().size)
        templates.forEach { tpl ->
            assertTrue("Template ${tpl.id} label empty", tpl.label.isNotBlank())
            assertTrue("Template ${tpl.id} code empty", tpl.code.isNotBlank())
        }
    }

    @Test
    fun bloodStarterTemplate_executesAlgebraicEffectHandler() {
        val res = LocalBloodInterpreter.execute(RuntimeTemplates.starterCode(RuntimeLanguage.BLOOD))
        assertTrue("Expected ok=true, stderr=${res.stderr}", res.ok)
        assertTrue("Expected Counter result in stdout=${res.stdout}", res.stdout.contains("Blood Counter result:"))
        assertTrue("Expected '3' in stdout=${res.stdout}", res.stdout.lines().any { it.trim() == "3" })
    }

    @Test
    fun bloodAbortAndStepCap_behaveSafely() {
        val abortScript = """
            effect Fail { op raise(msg: str) -> (); }
            deep handler Catch for Fail {
                return(x) { x }
                op raise(msg) { return "caught:" + msg; }
            }
            let out = with Catch handle {
                perform Fail.raise("boom");
                "unreachable"
            };
            println_str(out);
        """.trimIndent()
        val abortRes = LocalBloodInterpreter.execute(abortScript)
        assertTrue("Expected ok=true, stderr=${abortRes.stderr}", abortRes.ok)
        assertEquals("caught:boom", abortRes.stdout)

        val loopRes = LocalBloodInterpreter.execute("let mut x = 0; while true { x += 1; }")
        assertFalse(loopRes.ok)
        assertTrue("Expected step budget cap message, got: ${loopRes.stderr}", loopRes.stderr.contains("step budget"))
    }

    @Test
    fun mungilStarterTemplate_runsBilingualScriptCleanly() {
        val res = LocalMungilInterpreter.execute(RuntimeTemplates.starterCode(RuntimeLanguage.MUNGIL))
        assertTrue("Expected ok=true, stderr=${res.stderr}", res.ok)
        assertTrue("Expected greeting in stdout=${res.stdout}", res.stdout.contains("Halo dari Mungil di Forge Studio!"))
        assertTrue("Expected 5! = 120 in stdout=${res.stdout}", res.stdout.contains("5! = 120"))
        assertTrue("Expected sum 15 in stdout=${res.stdout}", res.stdout.contains("Jumlah 1..5: 15"))
        assertTrue("Expected panjang 4 and maks 100 in stdout=${res.stdout}", res.stdout.contains("panjang: 4 maks: 100"))
    }

    @Test
    fun mungilEnglishAliasesImmutabilityAndErrors_workSafely() {
        val enScript = """
            const pi = 3
            fn add(a, b)
                return a + b
            end
            let total = 0
            for i = 1..4 do
                total = add(total, i)
            end
            print("sum=" .. total .. ",pi=" .. pi)
        """.trimIndent()
        val enRes = LocalMungilInterpreter.execute(enScript)
        assertTrue("Expected ok=true, stderr=${enRes.stderr}", enRes.ok)
        assertEquals("sum=10,pi=3", enRes.stdout)

        val immutRes = LocalMungilInterpreter.execute("tetap x = 1\nx = 2")
        assertFalse(immutRes.ok)
        assertTrue(immutRes.stderr.contains("tetap"))

        val divZeroRes = LocalMungilInterpreter.execute("var z = 10 / 0")
        assertFalse(divZeroRes.ok)
        assertTrue(divZeroRes.stderr.contains("nol"))
    }
}
