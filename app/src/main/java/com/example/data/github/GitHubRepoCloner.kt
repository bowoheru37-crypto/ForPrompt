package com.example.data.github

import android.content.Context
import com.example.core.getOrElsePreservingCancellation
import com.example.data.ClonedFileEntry
import com.example.data.ClonedRepoSummary
import com.example.data.io.copyBoundedStreamBlocking
import com.example.data.io.readBoundedBytesBlocking
import com.example.data.network.RemoteEndpointPolicy
import com.example.data.network.awaitResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex

import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * Downloads and safely extracts public GitHub repositories into app-private storage.
 * Enforces Zip-Slip protection, archive-entry/path-complexity caps, file count caps, and disk size caps.
 */
private const val MIN_ARCHIVE_FREE_SPACE_BYTES = 8L * 1024L * 1024L
private const val MAX_ARCHIVE_COMPRESSION_RATIO = 1_000L

internal fun archiveEntryExceedsCompressionRatio(
    uncompressedBytes: Long,
    compressedBytes: Long,
    maxRatio: Long = MAX_ARCHIVE_COMPRESSION_RATIO
): Boolean {
    require(maxRatio > 0L) { "Maximum archive compression ratio must be positive." }
    if (uncompressedBytes <= 0L || compressedBytes <= 0L) return false
    val quotient = uncompressedBytes / compressedBytes
    val remainder = uncompressedBytes % compressedBytes
    return quotient > maxRatio || (quotient == maxRatio && remainder > 0L)
}

internal const val MAX_ARCHIVE_ENTRY_COUNT = 1_500
internal const val MAX_ARCHIVE_PATH_SEGMENTS = 6_000L

internal fun isWithinArchiveExtractionBudget(entryCount: Int, totalPathSegments: Long): Boolean =
    entryCount in 0..MAX_ARCHIVE_ENTRY_COUNT &&
        totalPathSegments in 0L..MAX_ARCHIVE_PATH_SEGMENTS

/**
 * Validates the full ZIP member path before removing GitHub's wrapper directory.
 * This prevents absolute, drive-prefixed and traversal paths from being normalized
 * into apparently safe relative paths.
 */
internal fun normalizeGitHubArchiveEntryPath(entryName: String): String? {
    val normalized = entryName.replace('\\', '/')
    if (normalized.isBlank() || '\u0000' in normalized ||
        normalized.startsWith('/') ||
        Regex("^[A-Za-z]:").containsMatchIn(normalized)
    ) {
        throw SecurityException("Blocked absolute, drive-prefixed or null-byte archive path.")
    }

    val trimmed = normalized.trimEnd('/')
    if (trimmed.isBlank()) return null
    val segments = trimmed.split('/')
    if (segments.any { it.isEmpty() || it == "." || it == ".." }) {
        throw SecurityException("Blocked traversal or malformed path in archive.")
    }
    if (segments.size < 2) return null
    return segments.drop(1).joinToString("/").takeIf { it.isNotBlank() }
}


/** Restore a previous clone only when the target path is still vacant. */
internal fun restoreCloneBackup(backupDir: File, targetDir: File): Boolean =
    backupDir.exists() && !targetDir.exists() && backupDir.renameTo(targetDir)

/** Keep GitHub archive redirects HTTPS-only and reject private/reserved DNS destinations. */
internal fun createGitHubCloneClient(systemDns: Dns = Dns.SYSTEM): OkHttpClient =
    OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(false)
        .dns(RemoteEndpointPolicy.guardedDns(systemDns))
        .build()

class GitHubRepoCloner(private val context: Context) {

    private val cloneMutex = Mutex()

    private val client = createGitHubCloneClient()

    private val reposRoot: File
        get() = File(context.filesDir, "cloned_repos").apply { mkdirs() }

    /**
     * Resolve only direct child directories created for owner__repo identifiers.
     * Canonical-parent validation also rejects a repository directory replaced by a symlink.
     */
    private fun resolveRepoDir(repoId: String): File? {
        if (!repoId.matches(Regex("[A-Za-z0-9._-]+__[A-Za-z0-9._-]+"))) return null
        return runCatching {
            val root = reposRoot.canonicalFile
            File(root, repoId).canonicalFile.takeIf { it.parentFile == root }
        }.getOrNull()
    }

    companion object {
        private const val MAX_ARCHIVE_BYTES = 25L * 1024L * 1024L // 25 MB safety cap
        private const val MAX_EXTRACTED_BYTES = 35L * 1024L * 1024L // 35 MB safety cap
        private const val MAX_FILES = 450
        private const val MAX_READ_BYTES = 160 * 1024 // 160 KB cap for smooth mobile editing
        private val BINARY_EXTENSIONS = setOf(
            "png", "jpg", "jpeg", "webp", "gif", "ico", "bmp", "svgz",
            "mp3", "wav", "ogg", "m4a", "flac", "mp4", "webm", "mov",
            "zip", "tar", "gz", "jar", "apk", "aab", "so", "dex",
            "ttf", "otf", "woff", "woff2", "pdf", "class", "pyc", "bin", "exe"
        )
    }

    suspend fun cloneRepository(
        fullName: String,
        branch: String,
        onProgress: (String) -> Unit
    ): Result<ClonedRepoSummary> = withContext(Dispatchers.IO) {
        val coroutineContext = currentCoroutineContext()
        cloneMutex.withLock {
        runCatchingNonCancellation {
            require(isSafeGitBranchName(branch)) { "Invalid Git branch name." }
            val parts = fullName.trim('/').split("/")
            require(parts.size == 2 && parts.all {
                it.isNotBlank() && it != "." && it != ".." && it.matches(Regex("[A-Za-z0-9._-]+"))
            }) { "Invalid repository slug: $fullName" }
            val safeDirName = "${parts[0]}__${parts[1]}"
            val targetDir = resolveRepoDir(safeDirName)
                ?: throw SecurityException("Invalid repository storage path")
            val stagingDir = File(reposRoot, ".${safeDirName}.staging-${System.currentTimeMillis()}")
            val tempZip = File(context.cacheDir, "gh_${safeDirName}.zip")

            try {
                onProgress("Downloading $fullName ($branch)…")
                val urls = listOf(
                    "https://codeload.github.com/$fullName/zip/refs/heads/$branch",
                    "https://api.github.com/repos/$fullName/zipball/$branch"
                )
                var downloaded = false
                var lastErr = "Download failed"
                for (url in urls) {
                    coroutineContext.ensureActive()
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "ForgeStudio-Android")
                        .build()
                    val ok = runCatchingNonCancellation {
                        client.newCall(req).awaitResponse().use { res ->
                            if (!res.isSuccessful) {
                                lastErr = "GitHub returned HTTP ${res.code}"
                                return@use false
                            }
                            val body = res.body ?: return@use false
                            val contentLen = body.contentLength()
                            if (contentLen > MAX_ARCHIVE_BYTES) {
                                throw IllegalStateException("Repository archive exceeds 25 MB mobile limit.")
                            }
                            val totalRead = body.byteStream().use { input ->
                                FileOutputStream(tempZip).use { output ->
                                    copyBoundedStreamBlocking(
                                        input = input,
                                        output = output,
                                        maxBytes = MAX_ARCHIVE_BYTES,
                                        limitErrorMessage = "Repository archive exceeds 25 MB mobile limit.",
                                        checkActive = {
                                            coroutineContext.ensureActive()
                                            if (context.cacheDir.usableSpace < MIN_ARCHIVE_FREE_SPACE_BYTES) {
                                                throw IllegalStateException("Insufficient free storage to download repository archive safely.")
                                            }
                                        }
                                    )
                                }
                            }
                            totalRead > 0L
                        }
                    }.getOrElsePreservingCancellation { ex ->
                        lastErr = ex.localizedMessage ?: lastErr
                        false
                    }
                    if (ok) {
                        downloaded = true
                        break
                    }
                }
                if (!downloaded) throw IllegalStateException(lastErr)

                // Extract into a sibling staging directory. Keep the previous clone intact
                // until the new archive has been fully validated and extracted.
                if (stagingDir.exists()) stagingDir.deleteRecursively()
                check(stagingDir.mkdirs()) { "Could not create repository staging directory." }

                onProgress("Extracting files safely…")
                val canonicalRoot = stagingDir.canonicalPath + File.separator
                var fileCount = 0
                var archiveEntryCount = 0
                var archivePathSegments = 0L
                var extractedBytes = 0L
                val seenArchivePaths = HashSet<String>()
                ZipInputStream(tempZip.inputStream().buffered()).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        coroutineContext.ensureActive()
                        archiveEntryCount++
                        if (archiveEntryExceedsCompressionRatio(entry.size, entry.compressedSize)) {
                            throw IllegalStateException("Archive entry compression ratio exceeds the safety limit.")
                        }
                        if (!isWithinArchiveExtractionBudget(archiveEntryCount, archivePathSegments)) {
                            throw IllegalStateException("Repository archive exceeds the 1,500-entry safety limit.")
                        }

                        // Validate the complete member before stripping the single GitHub wrapper folder.
                        // A malicious root component must never be discarded as part of normalization.
                        val normalizedRelative = normalizeGitHubArchiveEntryPath(entry.name)
                        if (normalizedRelative == null) {
                            entry = zis.nextEntry
                            continue
                        }
                        val segments = normalizedRelative.split('/')
                        archivePathSegments += segments.size
                        if (!isWithinArchiveExtractionBudget(archiveEntryCount, archivePathSegments)) {
                            throw IllegalStateException("Repository archive exceeds the path complexity safety limit.")
                        }
                        if (!seenArchivePaths.add(normalizedRelative)) {
                            throw SecurityException("Blocked duplicate path in archive.")
                        }

                        val outFile = File(stagingDir, normalizedRelative)
                        val canonicalOut = outFile.canonicalPath
                        if (!canonicalOut.startsWith(canonicalRoot)) {
                            throw SecurityException("Blocked unsafe path in archive.")
                        }

                        if (entry.isDirectory) {
                            check(outFile.mkdirs() || outFile.isDirectory) {
                                "Could not create extracted directory."
                            }
                        } else {
                            if (fileCount >= MAX_FILES) {
                                throw IllegalStateException("Repository contains more than 450 files; import rejected.")
                            }
                            val parent = outFile.parentFile
                            check(parent != null && (parent.mkdirs() || parent.isDirectory)) {
                                "Could not create extracted file directory."
                            }
                            val extractedFromEntry = FileOutputStream(outFile).use { fos ->
                                copyBoundedStreamBlocking(
                                    input = zis,
                                    output = fos,
                                    maxBytes = MAX_EXTRACTED_BYTES - extractedBytes,
                                    limitErrorMessage = "Extracted size exceeds 35 MB limit.",
                                    checkActive = {
                                        coroutineContext.ensureActive()
                                        if (stagingDir.usableSpace < MIN_ARCHIVE_FREE_SPACE_BYTES) {
                                            throw IllegalStateException("Insufficient free storage to extract repository safely.")
                                        }
                                    }
                                )
                            }
                            extractedBytes += extractedFromEntry
                            fileCount++
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }

                // Promote the complete clone. If promotion fails, restore the prior clone.
                val backupDir = File(reposRoot, ".${safeDirName}.backup-${System.currentTimeMillis()}")
                var oldCloneMoved = false
                if (targetDir.exists()) {
                    check(targetDir.renameTo(backupDir)) {
                        "Could not preserve the previous repository clone."
                    }
                    oldCloneMoved = true
                }
                if (!stagingDir.renameTo(targetDir)) {
                    if (oldCloneMoved && !restoreCloneBackup(backupDir, targetDir)) {
                        throw IllegalStateException(
                            "Could not activate the new clone or automatically restore the previous clone; " +
                                "the previous data remains preserved in " + backupDir.name + "."
                        )
                    }
                    throw IllegalStateException("Could not activate the new repository clone.")
                }
                if (oldCloneMoved) backupDir.deleteRecursively()

                ClonedRepoSummary(
                    id = safeDirName,
                    fullName = fullName,
                    branch = branch,
                    localPath = targetDir.absolutePath,
                    fileCount = fileCount,
                    totalBytes = extractedBytes,
                    clonedAtMs = System.currentTimeMillis()
                )
            } finally {
                if (tempZip.exists()) tempZip.delete()
                if (stagingDir.exists()) stagingDir.deleteRecursively()
            }
        }
        }
    }

    suspend fun listClonedRepos(): List<ClonedRepoSummary> = withContext(Dispatchers.IO) {
        val dirs = reposRoot.listFiles()?.filter {
            it.isDirectory && !it.name.startsWith(".") && resolveRepoDir(it.name) != null
        } ?: return@withContext emptyList()
        dirs.map { dir ->
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            val fullName = dir.name.replace("__", "/")
            ClonedRepoSummary(
                id = dir.name,
                fullName = fullName,
                branch = "local",
                localPath = dir.absolutePath,
                fileCount = files.size,
                totalBytes = files.sumOf { it.length() },
                clonedAtMs = dir.lastModified()
            )
        }.sortedByDescending { it.clonedAtMs }
    }

    suspend fun listFiles(repoId: String): List<ClonedFileEntry> = withContext(Dispatchers.IO) {
        val dir = resolveRepoDir(repoId) ?: return@withContext emptyList()
        if (!dir.exists() || !dir.isDirectory) return@withContext emptyList()
        val rootPath = dir.canonicalPath + File.separator
        dir.walkTopDown()
            .filter { it.absolutePath != dir.absolutePath }
            .take(600)
            .mapNotNull { f ->
                val canon = runCatching { f.canonicalPath }.getOrNull() ?: return@mapNotNull null
                if (!canon.startsWith(rootPath)) return@mapNotNull null
                val rel = canon.removePrefix(rootPath).replace('\\', '/')
                val depth = rel.count { it == '/' }
                val ext = f.extension.lowercase()
                ClonedFileEntry(
                    relativePath = rel,
                    name = f.name,
                    isDirectory = f.isDirectory,
                    depth = depth,
                    sizeBytes = if (f.isDirectory) 0L else f.length(),
                    isBinary = !f.isDirectory && ext in BINARY_EXTENSIONS
                )
            }
            .sortedWith(compareBy<ClonedFileEntry> { it.relativePath.lowercase() })
            .toList()
    }

    suspend fun readFileText(repoId: String, relativePath: String): Result<String> =
        withContext(Dispatchers.IO) {
            runCatchingNonCancellation {
                val dir = resolveRepoDir(repoId)
                    ?: throw SecurityException("Invalid repository identifier")
                val normalizedPath = relativePath.replace('\\', '/')
                require(normalizedPath.isNotBlank() && !normalizedPath.startsWith('/') &&
                    normalizedPath.split('/').none { it == "." || it == ".." }) {
                    "Invalid file path"
                }
                val target = File(dir, normalizedPath)
                val rootCanon = dir.canonicalPath + File.separator
                val targetCanon = target.canonicalPath
                if (!targetCanon.startsWith(rootCanon) || !target.isFile) {
                    throw SecurityException("Invalid file path")
                }
                val ext = target.extension.lowercase()
                if (ext in BINARY_EXTENSIONS) {
                    throw IllegalStateException("Binary file (.$ext) cannot be opened in text editor.")
                }
                val initialLength = target.length()
                val coroutineContext = currentCoroutineContext()
                val bytes = target.inputStream().use { input ->
                    readBoundedBytesBlocking(
                        input = input,
                        maxBytes = MAX_READ_BYTES,
                        rejectOversize = false,
                        checkActive = { coroutineContext.ensureActive() }
                    )
                }
                val text = String(bytes, Charsets.UTF_8)
                if (initialLength > MAX_READ_BYTES || target.length() > bytes.size) {
                    text + "\n\n/* Truncated at 160 KB for mobile editor performance */"
                } else text
            }
        }

    suspend fun deleteRepo(repoId: String): Boolean = withContext(Dispatchers.IO) {
        cloneMutex.withLock {
            val dir = resolveRepoDir(repoId) ?: return@withLock false
            if (dir.exists()) dir.deleteRecursively() else true
        }
    }
}

internal fun isSafeGitBranchName(branch: String): Boolean {
    if (branch.length !in 1..255 ||
        !branch.matches(Regex("[A-Za-z0-9][A-Za-z0-9._/-]*")) ||
        branch.contains("..") || branch.contains("//") || branch.endsWith("/")
    ) return false
    return branch.split('/').all { segment ->
        segment.isNotEmpty() && !segment.startsWith(".") && !segment.endsWith(".") &&
            !segment.endsWith(".lock", ignoreCase = true)
    }
}


internal suspend fun <T> runCatchingNonCancellation(
    block: suspend () -> T
): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    Result.failure(error)
}
