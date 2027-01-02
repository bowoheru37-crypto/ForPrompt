package com.example.data.github

import android.content.Context
import android.os.Build
import android.os.storage.StorageManager
import com.example.core.getOrElsePreservingCancellation
import com.example.core.runCatchingPreservingCancellation
import com.example.data.ClonedFileEntry
import com.example.data.ClonedRepoSummary
import com.example.data.io.copyBoundedStreamBlocking
import com.example.data.network.EndpointPolicy
import com.example.data.network.awaitResponse
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.Dns
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/**
 * Downloads and safely extracts public GitHub repositories into app-private storage.
 * Enforces Zip-Slip protection, ZIP-bomb compression-ratio checks, entry/file/disk caps,
 * per-repo concurrency locking, and atomic swap with rollback for low-entry devices.
 */
class GitHubRepoCloner(
    private val context: Context,
    dnsDelegate: Dns = Dns.SYSTEM
) {

    private val client = createHttpClient(dnsDelegate)

    private val reposRoot: File
        get() = File(context.filesDir, "cloned_repos").apply { mkdirs() }

    companion object {
        internal const val MAX_ARCHIVE_BYTES = 25L * 1024L * 1024L // 25 MB safety cap
        internal const val MAX_EXTRACTED_BYTES = 35L * 1024L * 1024L // 35 MB safety cap
        internal const val MAX_FILES = 450
        internal const val MAX_ZIP_ENTRIES = 2_000
        internal const val MAX_COMPRESSION_RATIO = 100L
        internal const val MIN_FREE_SPACE_BYTES = 8L * 1024L * 1024L // 8 MB headroom
        private const val MAX_READ_BYTES = 160 * 1024 // 160 KB cap for smooth mobile editing
        private val SLUG_REGEX = Regex("^[A-Za-z0-9._-]+$")
        private val UNSAFE_DIR_REGEX = Regex("[^A-Za-z0-9._-]")
        private val DRIVE_PREFIX_REGEX = Regex("^[A-Za-z]:")
        private val repoLocks = ConcurrentHashMap<String, Mutex>()
        private val BINARY_EXTENSIONS = setOf(
            "png", "jpg", "jpeg", "webp", "gif", "ico", "bmp", "svgz",
            "mp3", "wav", "ogg", "m4a", "flac", "mp4", "webm", "mov",
            "zip", "tar", "gz", "jar", "apk", "aab", "so", "dex",
            "ttf", "otf", "woff", "woff2", "pdf", "class", "pyc", "bin", "exe"
        )

        private fun lockForRepo(repoId: String): Mutex =
            repoLocks.computeIfAbsent(repoId) { Mutex() }

        /**
         * Builds the archive download client with guarded DNS (applied to both initial
         * and redirected hosts), TLS-downgrade redirects disabled, and per-hop public-HTTPS checks.
         * Always wraps [systemDns] so callers and tests cannot bypass the DNS guard.
         */
        internal fun createHttpClient(systemDns: Dns = Dns.SYSTEM): OkHttpClient =
            EndpointPolicy.createGuardedHttpClient(
                systemDns = systemDns,
                allowStrictLoopback = false,
                connectTimeoutSeconds = 15L,
                readTimeoutSeconds = 45L
            )

        internal fun archiveEntryExceedsCompressionRatio(
            uncompressedBytes: Long,
            compressedBytes: Long,
            maxRatio: Long = MAX_COMPRESSION_RATIO
        ): Boolean {
            require(maxRatio > 0L) { "Maximum archive compression ratio must be positive." }
            if (uncompressedBytes <= 0L || compressedBytes <= 0L) return false
            val quotient = uncompressedBytes / compressedBytes
            val remainder = uncompressedBytes % compressedBytes
            return quotient > maxRatio || (quotient == maxRatio && remainder > 0L)
        }

        internal fun friendlyStorageError(error: IOException): String {
            val msg = error.message.orEmpty().lowercase()
            return if (msg.contains("enospc") || msg.contains("no space") || msg.contains("disk full")) {
                "Not enough storage space to save repository."
            } else {
                error.localizedMessage ?: "Storage write error."
            }
        }

        /**
         * Extracts [archiveFile] into [stagingDir] while enforcing:
         * - Zip-Slip canonical boundary checks, null-byte/drive-prefix/segment traversal rejection
         * - Entry count, file count, extracted byte cap, and compression-ratio ZIP-bomb guards
         * - Cooperative coroutine cancellation inside extraction loops
         */
        internal suspend fun extractArchiveSafely(
            archiveFile: File,
            stagingDir: File,
            stripTopFolder: Boolean = true,
            maxFiles: Int = MAX_FILES,
            maxExtractedBytes: Long = MAX_EXTRACTED_BYTES,
            maxZipEntries: Int = MAX_ZIP_ENTRIES,
            maxCompressionRatio: Long = MAX_COMPRESSION_RATIO
        ): Pair<Int, Long> {
            val canonicalRoot = stagingDir.canonicalPath + File.separator
            val archiveSize = maxOf(archiveFile.length(), 16L * 1024L)
            var fileCount = 0
            var totalEntries = 0
            var extractedBytes = 0L
            val buf = ByteArray(8192)

            ZipInputStream(archiveFile.inputStream().buffered()).use { zis ->
                var entry = zis.nextEntry
                while (entry != null && fileCount < maxFiles) {
                    coroutineContext.ensureActive()
                    totalEntries++
                    if (totalEntries > maxZipEntries) {
                        throw SecurityException("Archive contains too many entries (limit $maxZipEntries).")
                    }
                    val rawName = entry.name
                    if (rawName.contains('\u0000')) {
                        throw SecurityException("Blocked invalid archive entry name.")
                    }
                    val normalized = rawName.replace('\\', '/')
                    if (normalized.startsWith("/") || DRIVE_PREFIX_REGEX.containsMatchIn(normalized)) {
                        throw SecurityException("Blocked absolute path in archive: $rawName")
                    }
                    if (normalized.split('/').any { it == ".." || it == "." }) {
                        entry = zis.nextEntry
                        continue
                    }
                    val relative = if (stripTopFolder) {
                        val slashIdx = normalized.indexOf('/')
                        if (slashIdx >= 0 && slashIdx + 1 < normalized.length) {
                            normalized.substring(slashIdx + 1)
                        } else {
                            entry = zis.nextEntry
                            continue
                        }
                    } else {
                        normalized
                    }

                    if (relative.isBlank()) {
                        entry = zis.nextEntry
                        continue
                    }

                    val outFile = File(stagingDir, relative)
                    val canonicalOut = outFile.canonicalPath
                    if (!canonicalOut.startsWith(canonicalRoot)) {
                        throw SecurityException("Blocked unsafe path in archive: $relative")
                    }

                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        var entryBytes = 0L
                        val compressedHint = entry.compressedSize
                        FileOutputStream(outFile).use { fos ->
                            var read = zis.read(buf)
                            while (read != -1) {
                                coroutineContext.ensureActive()
                                entryBytes += read
                                extractedBytes += read
                                if (extractedBytes > maxExtractedBytes) {
                                    throw IllegalStateException("Extracted size exceeds ${maxExtractedBytes / (1024 * 1024)} MB limit.")
                                }
                                if (entryBytes > 512L * 1024L && compressedHint > 0L &&
                                    archiveEntryExceedsCompressionRatio(
                                        entryBytes,
                                        maxOf(compressedHint, 1024L),
                                        maxCompressionRatio
                                    )
                                ) {
                                    throw SecurityException("Blocked suspicious compression ratio (possible ZIP bomb).")
                                }
                                if (extractedBytes > 1024L * 1024L &&
                                    archiveEntryExceedsCompressionRatio(
                                        extractedBytes,
                                        archiveSize,
                                        maxCompressionRatio
                                    )
                                ) {
                                    throw SecurityException("Blocked archive expansion ratio (possible ZIP bomb).")
                                }
                                fos.write(buf, 0, read)
                                read = zis.read(buf)
                            }
                        }
                        fileCount++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
            return fileCount to extractedBytes
        }

        /**
         * Atomically swaps [stagingDir] into [targetDir] using [backupDir], restoring [backupDir]
         * if replacement fails for any reason.
         */
        internal fun swapWithRollback(targetDir: File, stagingDir: File, backupDir: File) {
            val hadExisting = targetDir.exists()
            if (hadExisting) {
                if (backupDir.exists()) backupDir.deleteRecursively()
                check(targetDir.renameTo(backupDir)) {
                    "Could not prepare existing repository directory for update."
                }
            }
            if (!stagingDir.renameTo(targetDir)) {
                if (hadExisting && backupDir.exists() && !targetDir.exists()) {
                    backupDir.renameTo(targetDir)
                }
                throw IllegalStateException("Could not finalize extracted repository directory.")
            }
            if (backupDir.exists()) backupDir.deleteRecursively()
        }
    }

    suspend fun cloneRepository(
        fullName: String,
        branch: String,
        onProgress: (String) -> Unit
    ): Result<ClonedRepoSummary> = withContext(Dispatchers.IO) {
        val parts = fullName.trim('/').split("/")
        if (parts.size != 2 || !SLUG_REGEX.matches(parts[0]) || !SLUG_REGEX.matches(parts[1])) {
            return@withContext Result.failure(IllegalArgumentException("Invalid repository slug: $fullName"))
        }
        val safeDirName = "${parts[0]}__${parts[1]}".replace(UNSAFE_DIR_REGEX, "_")
        lockForRepo(safeDirName).withLock {
            runCatching {
                val safeBranch = branch.trim().ifBlank { "main" }
                val encodedBranch = URLEncoder.encode(safeBranch, "UTF-8")
                val targetDir = File(reposRoot, safeDirName)
                val stamp = System.nanoTime()
                val stagingDir = File(reposRoot, "$safeDirName.staging_$stamp")
                val backupDir = File(reposRoot, "$safeDirName.bak_$stamp")
                val tempZip = File(context.cacheDir, "gh_${safeDirName}_$stamp.zip")

                try {
                    val freeBytes = availableStorageBytes(reposRoot)
                    if (freeBytes in 1 until MIN_FREE_SPACE_BYTES) {
                        throw IOException("Not enough storage space to clone repository (free ${freeBytes / (1024 * 1024)} MB).")
                    }
                    onProgress("Downloading $fullName ($safeBranch)…")
                    val urls = listOf(
                        "https://codeload.github.com/${parts[0]}/${parts[1]}/zip/refs/heads/$encodedBranch",
                        "https://api.github.com/repos/${parts[0]}/${parts[1]}/zipball/$encodedBranch"
                    )
                    var downloaded = false
                    var lastErr = "Download failed"
                    for (url in urls) {
                        val req = Request.Builder()
                            .url(url)
                            .header("User-Agent", "ForgeStudio-Android")
                            .build()
                        val ok = runCatchingPreservingCancellation {
                            client.newCall(req).awaitResponse().use { res ->
                                if (!res.isSuccessful) {
                                    lastErr = "GitHub returned HTTP ${res.code}"
                                    return@use false
                                }
                                val body = res.body ?: return@use false
                                val limitMessage = "Repository archive exceeds 25 MB mobile limit."
                                val contentLen = body.contentLength()
                                if (contentLen > MAX_ARCHIVE_BYTES) {
                                    throw IllegalStateException(limitMessage)
                                }
                                val totalRead = body.byteStream().use { input ->
                                    FileOutputStream(tempZip).use { output ->
                                        copyBoundedStreamBlocking(
                                            input = input,
                                            output = output,
                                            maxBytes = MAX_ARCHIVE_BYTES,
                                            limitErrorMessage = limitMessage,
                                            checkActive = { coroutineContext.ensureActive() }
                                        )
                                    }
                                }
                                totalRead > 0L
                            }
                        }.getOrElsePreservingCancellation { ex ->
                            lastErr = if (ex is IOException) friendlyStorageError(ex) else ex.localizedMessage ?: lastErr
                            false
                        }
                        if (ok) {
                            downloaded = true
                            break
                        }
                    }
                    if (!downloaded) throw IllegalStateException(lastErr)

                    if (stagingDir.exists()) stagingDir.deleteRecursively()
                    check(stagingDir.mkdirs()) { "Unable to create staging directory for extraction." }

                    onProgress("Extracting files safely…")
                    val (fileCount, extractedBytes) = try {
                        extractArchiveSafely(tempZip, stagingDir, stripTopFolder = true)
                    } catch (io: IOException) {
                        throw IOException(friendlyStorageError(io), io)
                    }

                    swapWithRollback(targetDir, stagingDir, backupDir)

                    ClonedRepoSummary(
                        id = safeDirName,
                        fullName = fullName,
                        branch = safeBranch,
                        localPath = targetDir.absolutePath,
                        fileCount = fileCount,
                        totalBytes = extractedBytes,
                        clonedAtMs = System.currentTimeMillis()
                    )
                } finally {
                    if (tempZip.exists()) tempZip.delete()
                    if (stagingDir.exists()) stagingDir.deleteRecursively()
                    if (backupDir.exists()) {
                        if (!targetDir.exists()) {
                            backupDir.renameTo(targetDir)
                        } else {
                            backupDir.deleteRecursively()
                        }
                    }
                }
            }.onFailure { if (it is CancellationException) throw it }
        }
    }

    suspend fun listClonedRepos(): List<ClonedRepoSummary> = withContext(Dispatchers.IO) {
        val dirs = reposRoot.listFiles()?.filter {
            it.isDirectory && !it.name.contains(".staging_") && !it.name.contains(".bak_")
        } ?: return@withContext emptyList()
        dirs.map { dir ->
            var fileCount = 0
            var totalBytes = 0L
            dir.walkTopDown().forEach { f ->
                if (f.isFile) {
                    fileCount++
                    totalBytes += f.length()
                }
            }
            ClonedRepoSummary(
                id = dir.name,
                fullName = dir.name.replace("__", "/"),
                branch = "local",
                localPath = dir.absolutePath,
                fileCount = fileCount,
                totalBytes = totalBytes,
                clonedAtMs = dir.lastModified()
            )
        }.sortedByDescending { it.clonedAtMs }
    }

    suspend fun listFiles(repoId: String): List<ClonedFileEntry> = withContext(Dispatchers.IO) {
        val dir = File(reposRoot, repoId)
        val reposCanon = reposRoot.canonicalPath + File.separator
        if (!dir.canonicalPath.startsWith(reposCanon) || !dir.exists() || !dir.isDirectory) {
            return@withContext emptyList()
        }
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
            runCatching {
                val dir = File(reposRoot, repoId)
                val reposCanon = reposRoot.canonicalPath + File.separator
                if (!dir.canonicalPath.startsWith(reposCanon)) {
                    throw SecurityException("Invalid repository path")
                }
                val target = File(dir, relativePath)
                val rootCanon = dir.canonicalPath + File.separator
                val targetCanon = target.canonicalPath
                if (!targetCanon.startsWith(rootCanon) || !target.isFile) {
                    throw SecurityException("Invalid file path")
                }
                val ext = target.extension.lowercase()
                if (ext in BINARY_EXTENSIONS) {
                    throw IllegalStateException("Binary file (.$ext) cannot be opened in text editor.")
                }
                val bytes = target.inputStream().use { input ->
                    val out = ByteArrayOutputStream()
                    val chunk = ByteArray(8192)
                    while (out.size() < MAX_READ_BYTES) {
                        val toRead = minOf(chunk.size, MAX_READ_BYTES - out.size())
                        val read = input.read(chunk, 0, toRead)
                        if (read == -1) break
                        out.write(chunk, 0, read)
                    }
                    out.toByteArray()
                }
                val text = String(bytes, Charsets.UTF_8)
                if (target.length() > MAX_READ_BYTES) {
                    text + "\n\n/* Truncated at 160 KB for mobile editor performance */"
                } else text
            }.onFailure { if (it is CancellationException) throw it }
        }

    suspend fun deleteRepo(repoId: String): Boolean = withContext(Dispatchers.IO) {
        val dir = File(reposRoot, repoId)
        val rootCanon = reposRoot.canonicalPath + File.separator
        if (!dir.canonicalPath.startsWith(rootCanon)) return@withContext false
        lockForRepo(dir.name).withLock {
            if (dir.exists()) dir.deleteRecursively() else true
        }
    }

    internal fun availableStorageBytes(dir: File): Long =
        Companion.queryAvailableStorageBytes(context, dir)
}

internal fun GitHubRepoCloner.Companion.queryAvailableStorageBytes(context: Context, dir: File): Long {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val sm = context.getSystemService(StorageManager::class.java)
        if (sm != null) {
            val allocatable = runCatching {
                sm.getAllocatableBytes(sm.getUuidForPath(dir))
            }.getOrNull()
            if (allocatable != null && allocatable >= 0L) {
                return allocatable
            }
        }
    }
    return dir.usableSpace
}
