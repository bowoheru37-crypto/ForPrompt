package com.example.data.deploy

import com.example.data.DeployTarget
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object DeployTemplates {

    private val SAFE_NAME_REGEX = Regex("[^a-z0-9]+")
    private val UNSAFE_FILE_REGEX = Regex("[^A-Za-z0-9._-]+")
    private val FENCE_REGEX = Regex("```(?:html|htm)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
    private val ANY_FENCE_REGEX = Regex("```[a-zA-Z0-9_+-]*\\s*([\\s\\S]*?)```")

    private fun slugName(projectTitle: String): String =
        projectTitle.lowercase().replace(SAFE_NAME_REGEX, "-").trim('-').ifBlank { "forge-app" }

    private fun sanitizeFileToken(raw: String, fallbackExt: String): String {
        val lastLine = raw.replace("\r\n", "\n").replace('\r', '\n')
            .substringAfterLast('\n')
        val base = lastLine.substringAfterLast('/').substringAfterLast('\\').trim()
        val cleaned = base.replace(UNSAFE_FILE_REGEX, "_").trim('_', '.')
        return if (cleaned.isBlank()) "main.$fallbackExt" else cleaned.take(64)
    }

    private fun escapeJsonString(raw: String): String = buildString(raw.length + 8) {
        for (c in raw) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                else -> if (c.code < 0x20) append("\\u%04x".format(c.code)) else append(c)
            }
        }
    }

    fun generateConfig(target: DeployTarget, projectTitle: String): String {
        val safeName = slugName(projectTitle)
        return when (target) {
            DeployTarget.FIREBASE_HOSTING -> """
                {
                  "hosting": {
                    "public": "dist",
                    "ignore": ["firebase.json", "**/.*", "**/node_modules/**"],
                    "rewrites": [
                      { "source": "**", "destination": "/index.html" }
                    ]
                  }
                }
            """.trimIndent()

            DeployTarget.GITHUB_PAGES -> """
                name: Deploy $safeName
                on:
                  push:
                    branches: ["main"]
                permissions:
                  contents: read
                  pages: write
                  id-token: write
                jobs:
                  deploy:
                    environment:
                      name: github-pages
                    runs-on: ubuntu-latest
                    steps:
                      - uses: actions/checkout@v4
                      - uses: actions/upload-pages-artifact@v3
                        with:
                          path: ./dist
                      - uses: actions/deploy-pages@v4
            """.trimIndent()

            DeployTarget.DOCKER -> {
                val lower = projectTitle.trim().lowercase()
                when {
                    lower.endsWith(".js") || lower.endsWith(".mjs") -> {
                        val file = sanitizeFileToken(projectTitle, "js")
                        """
                        FROM node:20-alpine
                        WORKDIR /app
                        COPY $file ./index.js
                        CMD ["node", "index.js"]
                        """.trimIndent()
                    }
                    lower.endsWith(".py") -> {
                        val file = sanitizeFileToken(projectTitle, "py")
                        """
                        FROM python:3.12-slim
                        WORKDIR /app
                        COPY $file ./main.py
                        CMD ["python", "main.py"]
                        """.trimIndent()
                    }
                    lower.endsWith(".lua") -> {
                        val file = sanitizeFileToken(projectTitle, "lua")
                        """
                        FROM nickblah/lua:5.4-alpine
                        WORKDIR /app
                        COPY $file ./main.lua
                        CMD ["lua", "main.lua"]
                        """.trimIndent()
                    }
                    lower.endsWith(".go") -> {
                        val file = sanitizeFileToken(projectTitle, "go")
                        """
                        FROM golang:1.23-alpine
                        WORKDIR /app
                        COPY $file ./main.go
                        RUN go build -o app main.go
                        CMD ["./app"]
                        """.trimIndent()
                    }
                    lower.endsWith(".rs") -> {
                        val file = sanitizeFileToken(projectTitle, "rs")
                        """
                        FROM rust:1.82-alpine
                        WORKDIR /app
                        COPY $file ./main.rs
                        RUN rustc main.rs -O -o app
                        CMD ["./app"]
                        """.trimIndent()
                    }
                    lower.endsWith(".c") -> {
                        val file = sanitizeFileToken(projectTitle, "c")
                        """
                        FROM gcc:13-bookworm
                        WORKDIR /app
                        COPY $file ./main.c
                        RUN gcc main.c -O2 -o app
                        CMD ["./app"]
                        """.trimIndent()
                    }
                    lower.endsWith(".blood") -> {
                        val file = sanitizeFileToken(projectTitle, "blood")
                        """
                        # Blood has no official prebuilt Docker Hub runtime image.
                        # Forge Studio runs a bounded algebraic-effects subset on-device.
                        # For native builds, install the Blood toolchain from https://blood-lang.org
                        FROM debian:bookworm-slim
                        WORKDIR /app
                        COPY $file ./main.blood
                        CMD ["sh", "-c", "echo 'Run with native Blood compiler or Forge Studio on-device runner: ./main.blood'"]
                        """.trimIndent()
                    }
                    lower.endsWith(".mgl") || lower.endsWith(".mungil") -> {
                        val file = sanitizeFileToken(projectTitle, "mgl")
                        """
                        # Mungil is Forge Studio's built-in bilingual (ID/EN) micro-scripting language.
                        # Execute directly inside Forge Studio Runtime Lab (offline, zero setup).
                        FROM debian:bookworm-slim
                        WORKDIR /app
                        COPY $file ./main.mgl
                        CMD ["sh", "-c", "echo 'Open main.mgl in Forge Studio Runtime Lab (Mungil engine).'"]
                        """.trimIndent()
                    }
                    else -> """
                        FROM nginx:alpine
                        WORKDIR /usr/share/nginx/html
                        COPY index.html .
                        EXPOSE 80
                        CMD ["nginx", "-g", "daemon off;"]
                    """.trimIndent()
                }
            }

            DeployTarget.HTML_SINGLE -> {
                val safeComment = projectTitle.replace("-->", "").replace("\r", " ").replace("\n", " ").trim()
                """
                <!-- Exported from Forge Studio: $safeComment -->
                <!-- Save as index.html and open in any modern browser -->
                """.trimIndent()
            }

            DeployTarget.WEB_ZIP -> """
                # Bundle Contents for $safeName.zip
                - index.html (generated app/game source)
                - qengine-profile.json (QEngine Visual Lexicon v2 profile & Godot fallbacks)
                - firebase.json (Firebase Hosting config)
                - Dockerfile (Container deployment)
                - .github/workflows/deploy.yml (GitHub Pages CI/CD)
                - manifest.json (PWA metadata)
            """.trimIndent()
        }
    }

    fun writeProjectZip(
        outputStream: OutputStream,
        projectTitle: String,
        htmlOrCode: String,
        qengineProfileJson: String? = null
    ) {
        val safeName = slugName(projectTitle)
        val escapedTitle = escapeJsonString(projectTitle.trim().ifBlank { "Forge App" })
        val safeReadmeTitle = projectTitle.replace("\r", " ").replace("\n", " ").trim().ifBlank { "Forge App" }
        ZipOutputStream(outputStream).use { zip ->
            val files = linkedMapOf(
                "index.html" to htmlOrCode,
                "firebase.json" to generateConfig(DeployTarget.FIREBASE_HOSTING, projectTitle),
                "Dockerfile" to generateConfig(DeployTarget.DOCKER, projectTitle),
                ".github/workflows/deploy.yml" to generateConfig(DeployTarget.GITHUB_PAGES, projectTitle),
                "manifest.json" to """
                    {
                      "name": "$escapedTitle",
                      "short_name": "$safeName",
                      "start_url": "./index.html",
                      "display": "standalone",
                      "background_color": "#0B0E14",
                      "theme_color": "#22D3EE"
                    }
                """.trimIndent(),
                "README.md" to "# $safeReadmeTitle\n\nGenerated and exported with Forge Studio.\n\n## Quick Deploy\n- Open `index.html` directly in any browser\n- Or deploy with `firebase deploy --only hosting`\n- Or build container with `docker build -t $safeName .`\n"
            )
            if (!qengineProfileJson.isNullOrBlank()) {
                files["qengine-profile.json"] = qengineProfileJson
            }
            files.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
    }

    fun extractHtmlBlock(raw: String): String {
        val match = FENCE_REGEX.find(raw)
        if (match != null) return match.groupValues[1].trim()
        val idx = raw.indexOf("<!DOCTYPE", ignoreCase = true)
            .takeIf { it >= 0 } ?: raw.indexOf("<html", ignoreCase = true)
        return if (idx >= 0) raw.substring(idx).trim() else raw.trim()
    }

    fun extractCodeBlock(raw: String): String {
        val match = ANY_FENCE_REGEX.find(raw)
        if (match != null) return match.groupValues[1].trim()
        return raw.trim()
    }
}
