package com.example.data.deploy

import com.example.data.DeployTarget
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object DeployTemplates {

    fun generateConfig(target: DeployTarget, projectTitle: String): String {
        val safeName = projectTitle.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "forge-app" }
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

            DeployTarget.DOCKER -> """
                FROM nginx:alpine
                WORKDIR /usr/share/nginx/html
                COPY index.html .
                EXPOSE 80
                CMD ["nginx", "-g", "daemon off;"]
            """.trimIndent()

            DeployTarget.HTML_SINGLE -> """
                <!-- Exported from Forge Studio: $projectTitle -->
                <!-- Save as index.html and open in any modern browser -->
            """.trimIndent()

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
        val safeName = projectTitle.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "forge-app" }
        ZipOutputStream(outputStream).use { zip ->
            val files = linkedMapOf(
                "index.html" to htmlOrCode,
                "firebase.json" to generateConfig(DeployTarget.FIREBASE_HOSTING, projectTitle),
                "Dockerfile" to generateConfig(DeployTarget.DOCKER, projectTitle),
                ".github/workflows/deploy.yml" to generateConfig(DeployTarget.GITHUB_PAGES, projectTitle),
                "manifest.json" to """
                    {
                      "name": "$projectTitle",
                      "short_name": "$safeName",
                      "start_url": "./index.html",
                      "display": "standalone",
                      "background_color": "#0B0E14",
                      "theme_color": "#22D3EE"
                    }
                """.trimIndent(),
                "README.md" to "# $projectTitle\n\nGenerated and exported with Forge Studio.\n\n## Quick Deploy\n- Open `index.html` directly in any browser\n- Or deploy with `firebase deploy --only hosting`\n- Or build container with `docker build -t $safeName .`\n"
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
        val fenceRegex = Regex("```(?:html|htm)?\\s*([\\s\\S]*?)```", RegexOption.IGNORE_CASE)
        val match = fenceRegex.find(raw)
        if (match != null) return match.groupValues[1].trim()
        val idx = raw.indexOf("<!DOCTYPE", ignoreCase = true)
            .takeIf { it >= 0 } ?: raw.indexOf("<html", ignoreCase = true)
        return if (idx >= 0) raw.substring(idx).trim() else raw.trim()
    }
}
