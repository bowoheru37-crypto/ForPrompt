package com.example

import com.example.data.EcosystemCatalog
import com.example.data.deploy.DeployTemplates
import com.example.data.network.IntegrationsClient
import com.example.data.runtime.LocalLuaInterpreter
import com.example.data.runtime.LocalPythonInterpreter
import com.example.data.runtime.RuntimeLanguage
import com.example.data.runtime.RuntimeTemplates
import com.example.data.runtime.WatAssembler
import com.example.data.DeployTarget
import com.example.ui.ForgeViewModel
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
    fun runtimeLanguageDetection_coversAllSevenLanguages() {
        assertEquals(RuntimeLanguage.NODE_JS, RuntimeLanguage.fromFileName("index.js"))
        assertEquals(RuntimeLanguage.PYTHON, RuntimeLanguage.fromFileName("app.py"))
        assertEquals(RuntimeLanguage.LUA, RuntimeLanguage.fromFileName("game.lua"))
        assertEquals(RuntimeLanguage.GO, RuntimeLanguage.fromFileName("main.go"))
        assertEquals(RuntimeLanguage.RUST, RuntimeLanguage.fromFileName("lib.rs"))
        assertEquals(RuntimeLanguage.WASM, RuntimeLanguage.fromFileName("math.wat"))
        assertEquals(RuntimeLanguage.WASM, RuntimeLanguage.fromFileName("bin.wasm"))
        assertEquals(RuntimeLanguage.C_LANG, RuntimeLanguage.fromFileName("main.c"))
        assertEquals(RuntimeLanguage.GO, RuntimeLanguage.fromFileName("snippet.txt", "package main\nfunc main(){}"))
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
    fun providerKeyId_normalizesNamesDeterministically() {
        assertEquals("openai_compatible_provider", ForgeViewModel.providerKeyId("OpenAI compatible Provider"))
        assertEquals("provider_1", ForgeViewModel.providerKeyId("Provider 1"))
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
        assertTrue(pyDocker.contains("python"))
        assertTrue(goDocker.contains("golang"))
        assertTrue(rsDocker.contains("rust"))
        assertTrue(cDocker.contains("gcc"))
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
    fun watAssemblerDeduplicatesTypesAndSupportsSignedHexLiterals() {
        val wat = """
            (module
              (func (export "add") (param i32 i32) (result i32)
                (i32.add (local.get 0) (local.get 1)))
              (func (export "sub") (param i32 i32) (result i32)
                (i32.sub (local.get 0) (local.get 1)))
              (func (export "magic") (result i32) (i32.const 0x10))
              (func (export "negative") (result i32) (i32.const -0x04))
            )
        """.trimIndent()
        val bytes = com.example.data.runtime.WatAssembler.assemble(wat).getOrThrow()
        assertTrue(bytes.copyOfRange(0, 8).contentEquals(byteArrayOf(0, 0x61, 0x73, 0x6D, 1, 0, 0, 0)))
        assertEquals(1, bytes[8].toInt())
        assertEquals(2, bytes[10].toInt())
    }

    @Test
    fun watAssemblerRejectsUnsupportedTypesInvalidLiteralsExportsAndNesting() {
        assertTrue(com.example.data.runtime.WatAssembler.assemble("""(module (func (export "f") (param f32) (result f32) (i32.const 1)))""").isFailure)
        assertTrue(com.example.data.runtime.WatAssembler.assemble("""(module (func (export "f") (result i32) (i32.const abc)))""").isFailure)
        assertTrue(com.example.data.runtime.WatAssembler.assemble("""(module (func (export "  ") (result i32) (i32.const 0)))""").isFailure)
        assertTrue(com.example.data.runtime.WatAssembler.assemble("""(module (func (export "f") (result i32) (i32.const 1) if (result f64) (i32.const 1) else (i32.const 2) end))""").isFailure)
        val deep = "(".repeat(80) + "module" + ")".repeat(80)
        assertTrue(com.example.data.runtime.WatAssembler.assemble(deep).isFailure)
        assertTrue(com.example.data.runtime.WatAssembler.assemble("""(module (func (export "f") (result i32) (i32.const 0))) extra""").isFailure)
    }

    @Test
    fun wasmAndJsSandboxValidatorsEnforceBinaryAndInputBudgets() {
        val valid = com.example.data.runtime.WatAssembler.assemble("""(module (func (export "ok") (result i32) (i32.const 42)))""").getOrThrow()
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateWasmBinary(valid).isSuccess)
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateWasmBinary(ByteArray(0)).isFailure)
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateWasmBinary(byteArrayOf(0, 1, 2)).isFailure)
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateWasmBinary(byteArrayOf(0x7F, 0x45, 0x4C, 0x46, 1, 0, 0, 0)).isFailure)
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateWasmBinary(byteArrayOf(0, 0x61, 0x73, 0x6D, 2, 0, 0, 0)).isFailure)
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateWasmBinary(ByteArray(com.example.data.runtime.JsWasmSandboxRunner.MAX_WASM_BYTES + 1)).isFailure)
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateJsInputs("console.log(1)", "", "").isSuccess)
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateJsInputs("x".repeat(com.example.data.runtime.JsWasmSandboxRunner.MAX_NODE_SOURCE_CHARS + 1), "", "").isFailure)
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateJsInputs("1", "x".repeat(com.example.data.runtime.JsWasmSandboxRunner.MAX_NODE_STDIN_CHARS + 1), "").isFailure)
        assertTrue(com.example.data.runtime.JsWasmSandboxRunner.validateJsInputs("1", "", "x".repeat(com.example.data.runtime.JsWasmSandboxRunner.MAX_NODE_PROBE_CHARS + 1)).isFailure)
    }

    @Test
    fun firestoreUpdateMapsPreserveOwnerAndCreationTimestampInvariants() {
        val maps = listOf(
            com.example.data.ForgeProject(userId = "owner").toUpdateMap(),
            com.example.data.ChatMessage(userId = "owner").toUpdateMap(),
            com.example.data.BrainItem(userId = "owner").toUpdateMap(),
            com.example.data.ConnectorItem(userId = "owner", kind = "PLUGIN").toUpdateMap(),
            com.example.data.DeployRecord(userId = "owner").toUpdateMap()
        )
        maps.forEach { map ->
            assertTrue(!map.containsKey("userId"))
            assertTrue(!map.containsKey("createdAt"))
            assertTrue(map.containsKey("updatedAt"))
        }
        assertTrue(!maps[3].containsKey("kind"))
    }

}
