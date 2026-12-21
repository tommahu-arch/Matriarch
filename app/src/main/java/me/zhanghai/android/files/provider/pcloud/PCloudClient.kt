/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Collections
import java.util.WeakHashMap
import java8.nio.file.AccessDeniedException
import java8.nio.file.DirectoryNotEmptyException
import java8.nio.file.FileAlreadyExistsException
import java8.nio.file.FileSystemException
import java8.nio.file.NoSuchFileException
import java8.nio.file.Path as Java8Path
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.app.okHttpClient
import me.zhanghai.android.files.provider.common.DeferredUploadProgress
import me.zhanghai.android.files.provider.common.LocalWatchService
import me.zhanghai.android.files.provider.common.SourceTimes
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.Request
import okhttp3.RequestBody
import okio.buffer
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response
import org.json.JSONObject

/**
 * The pCloud HTTP API (https://docs.pcloud.com), addressed by path. Every call carries the access
 * token of the account as a Bearer header.
 */
internal object PCloudClient {
    /** Gives the access token of an account, or null if the account was removed. */
    @Volatile
    lateinit var tokenProvider: (PCloudAuthority) -> String?

    class Entry(
        val name: String,
        val isDirectory: Boolean,
        val size: Long,
        val modified: Instant,
        val created: Instant
    )

    private val ROOT_ENTRY = Entry("/", true, 0, Instant.EPOCH, Instant.EPOCH)

    // Listing a folder gives the attributes of all its members, so keep them for the attribute reads
    // that follow, as the WebDAV client does.
    private val entryCache = Collections.synchronizedMap(WeakHashMap<Java8Path, Entry>())

    private class Link(val url: String, val expiresAtMillis: Long)

    private val linkCache = mutableMapOf<String, Link>()

    @Throws(IOException::class)
    private fun newRequest(authority: PCloudAuthority, method: String, vararg params: Pair<String, String>):
        Request.Builder {
        val token = tokenProvider(authority)
            ?: throw AccessDeniedException(null, null, "pCloud account $authority was removed")
        val url = HttpUrl.Builder()
            .scheme("https")
            .host(authority.host)
            .addPathSegment(method)
            .apply { params.forEach { (name, value) -> addQueryParameter(name, value) } }
            .build()
        return Request.Builder().url(url).header("Authorization", "Bearer $token")
    }

    @Throws(IOException::class)
    private fun execute(request: Request): JSONObject {
        okHttpClient.newCall(request).execute().use { response ->
            val body = response.body.string()
            val json = try {
                JSONObject(body)
            } catch (e: Exception) {
                throw IOException("pCloud answered HTTP ${response.code}: ${body.take(200)}")
            }
            val result = json.optInt("result", -1)
            if (result != 0) {
                throw PCloudApiException(
                    result, "${json.optString("error", "pCloud error")} (pCloud error $result)"
                )
            }
            return json
        }
    }

    @Throws(IOException::class)
    private fun call(
        path: PCloudPath,
        method: String,
        vararg params: Pair<String, String>
    ): JSONObject = callBetween(path, null, method, *params)

    @Throws(IOException::class)
    private fun callBetween(
        path: PCloudPath,
        other: PCloudPath?,
        method: String,
        vararg params: Pair<String, String>
    ): JSONObject =
        try {
            execute(newRequest(path.authority, method, *params).build())
        } catch (e: PCloudApiException) {
            throw e.toFileSystemException(path.toString(), other?.toString())
        }

    private fun JSONObject.toEntry(): Entry {
        val isDirectory = optBoolean("isfolder")
        val modified = parseDate(optString("modified"))
        return Entry(
            optString("name"), isDirectory, if (isDirectory) 0 else optLong("size"), modified,
            parseDate(optString("created"), modified)
        )
    }

    private fun parseDate(date: String, default: Instant = Instant.EPOCH): Instant =
        try {
            Instant.from(DateTimeFormatter.RFC_1123_DATE_TIME.parse(date))
        } catch (e: Exception) {
            default
        }

    /** The account's user id and e-mail address, checking the token at the same time. */
    @Throws(IOException::class)
    fun userInfo(host: String, token: String): Pair<Long, String> {
        val url = HttpUrl.Builder().scheme("https").host(host).addPathSegment("userinfo").build()
        val json = execute(
            Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        )
        return json.getLong("userid") to json.optString("email")
    }

    /** Free and total bytes of the account (pCloud `userinfo`), or null. */
    fun getSpace(authority: PCloudAuthority): Pair<Long, Long>? =
        try {
            val json = execute(newRequest(authority, "userinfo").build())
            val quota = json.optLong("quota", 0)
            val used = json.optLong("usedquota", 0)
            if (quota <= 0) null else (quota - used).coerceAtLeast(0) to quota
        } catch (e: Exception) {
            null
        }

    @Throws(IOException::class)
    fun list(directory: PCloudPath): List<Pair<PCloudPath, Entry>> {
        val json = call(directory, "listfolder", "path" to directory.toString())
        val contents = json.getJSONObject("metadata").optJSONArray("contents")
            ?: return emptyList()
        return List(contents.length()) {
            val entry = contents.getJSONObject(it).toEntry()
            val path = directory.resolve(entry.name) as PCloudPath
            entryCache[path] = entry
            path to entry
        }
    }

    @Throws(IOException::class)
    fun stat(path: PCloudPath): Entry {
        entryCache.remove(path as Java8Path)?.let { return it }
        if (path.nameCount == 0) {
            return ROOT_ENTRY
        }
        return call(path, "stat", "path" to path.toString())
            .getJSONObject("metadata").toEntry()
    }

    @Throws(IOException::class)
    fun statOrNull(path: PCloudPath): Entry? =
        try {
            stat(path)
        } catch (e: NoSuchFileException) {
            null
        }

    @Throws(IOException::class)
    fun createDirectory(path: PCloudPath) {
        call(path, "createfolder", "path" to path.toString())
        LocalWatchService.onEntryCreated(path)
    }

    @Throws(IOException::class)
    fun delete(path: PCloudPath) {
        val entry = stat(path)
        if (entry.isDirectory) {
            call(path, "deletefolder", "path" to path.toString())
        } else {
            call(path, "deletefile", "path" to path.toString())
        }
        entryCache.remove(path)
        LocalWatchService.onEntryDeleted(path)
    }

    /** Replaces the target atomically if it is a file. */
    @Throws(IOException::class)
    fun move(source: PCloudPath, target: PCloudPath, isDirectory: Boolean) {
        if (source.authority != target.authority) {
            throw IOException("Paths aren't on the same account")
        }
        callBetween(
            source, target, if (isDirectory) "renamefolder" else "renamefile",
            "path" to source.toString(), "topath" to target.toString()
        )
        entryCache.remove(source)
        entryCache.remove(target)
        LocalWatchService.onEntryDeleted(source)
        LocalWatchService.onEntryCreated(target)
    }

    /** Copies a file on the server, overwriting the target. */
    @Throws(IOException::class)
    fun copyFile(source: PCloudPath, target: PCloudPath) {
        if (source.authority != target.authority) {
            throw IOException("Paths aren't on the same account")
        }
        callBetween(
            source, target, "copyfile", "path" to source.toString(),
            "topath" to target.toString()
        )
        entryCache.remove(target)
        LocalWatchService.onEntryCreated(target)
    }

    @Throws(IOException::class)
    private fun getLink(path: PCloudPath, forceRefresh: Boolean): String {
        val key = "${path.authority}$path"
        if (!forceRefresh) {
            synchronized(linkCache) { linkCache[key] }
                ?.takeIf { it.expiresAtMillis > System.currentTimeMillis() }
                ?.let { return it.url }
        }
        val json = call(path, "getfilelink", "path" to path.toString())
        val url = "https://" + json.getJSONArray("hosts").getString(0) + json.getString("path")
        synchronized(linkCache) {
            linkCache[key] = Link(url, System.currentTimeMillis() + LINK_VALID_MILLIS)
        }
        return url
    }

    /** Downloads the file, or its part from [position] on, going through a fresh link if needed. */
    @Throws(IOException::class)
    private fun download(path: PCloudPath, position: Long, size: Long?): Response {
        for (attempt in 0..1) {
            val builder = Request.Builder().url(getLink(path, attempt > 0))
            if (position > 0 || size != null) {
                val end = if (size != null) (position + size - 1).toString() else ""
                builder.header("Range", "bytes=$position-$end")
            }
            val response = okHttpClient.newCall(builder.build()).execute()
            if (response.isSuccessful || response.code == HTTP_RANGE_NOT_SATISFIABLE) {
                return response
            }
            response.close()
            if (attempt == 1 || response.code !in 400..499) {
                throw IOException("pCloud download failed with HTTP ${response.code}")
            }
        }
        throw AssertionError()
    }

    /**
     * A thumbnail made by pCloud (a JPEG fitting [width] x [height]), for images and videos. The
     * caller has to close the response.
     */
    @Throws(IOException::class)
    fun getThumbnail(path: PCloudPath, width: Int, height: Int): Response {
        // pCloud wants multiples of 4 within these ranges.
        val size = "${width.coerceIn(16, 2048) / 4 * 4}x${height.coerceIn(16, 1024) / 4 * 4}"
        val json = call(path, "getthumblink", "path" to path.toString(), "size" to size)
        val url = "https://" + json.getJSONArray("hosts").getString(0) + json.getString("path")
        val response = okHttpClient.newCall(Request.Builder().url(url).build()).execute()
        if (!response.isSuccessful) {
            response.close()
            throw IOException("pCloud thumbnail failed with HTTP ${response.code}")
        }
        return response
    }

    @Throws(IOException::class)
    fun openInputStream(path: PCloudPath): InputStream {
        if (stat(path).isDirectory) {
            throw FileSystemException(path.toString(), null, "Is a directory")
        }
        val response = download(path, 0, null)
        return response.body.byteStream()
    }

    /** Reads up to [size] bytes at [position]; an empty array means the end of the file. */
    @Throws(IOException::class)
    fun readRange(path: PCloudPath, position: Long, size: Int): ByteArray {
        download(path, position, size.toLong()).use { response ->
            if (response.code == HTTP_RANGE_NOT_SATISFIABLE) {
                return ByteArray(0)
            }
            val stream = response.body.byteStream()
            if (response.code != HTTP_PARTIAL_CONTENT && position > 0) {
                // The server ignored the range.
                var toSkip = position
                while (toSkip > 0) {
                    val skipped = stream.skip(toSkip)
                    if (skipped <= 0) {
                        return ByteArray(0)
                    }
                    toSkip -= skipped
                }
            }
            val buffer = ByteArray(size)
            var total = 0
            while (total < size) {
                val read = stream.read(buffer, total, size - total)
                if (read == -1) {
                    break
                }
                total += read
            }
            return buffer.copyOf(total)
        }
    }

    @Throws(IOException::class)
    fun upload(path: PCloudPath, file: File, expectedSha1: String? = null) {
        val parent = path.parent as PCloudPath?
            ?: throw FileSystemException(path.toString(), null, "Cannot write the root directory")
        val name = path.fileName.toString()
        // The copy that asked for this upload wants to know how much has really been sent; the
        // SHA-1 of what is sent is kept to compare with what pCloud says it has.
        val progress = DeferredUploadProgress.current.get()
        progress?.onUploadStart()
        val fileBody = UploadRequestBody(
            file.asRequestBody("application/octet-stream".toMediaType()), progress?.let { it::onSent }
        )
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", name, fileBody)
            .build()
        try {
            execute(
                newRequest(
                    path.authority, "uploadfile", "path" to parent.toString(), "filename" to name,
                    "nopartial" to "1",
                    // The date of the file being copied, if the copy gave one, else now.
                    "mtime" to (
                        SourceTimes.lastModified.get()?.toMillis()?.div(1000)?.takeIf { it > 0 }
                            ?: (System.currentTimeMillis() / 1000)
                        ).toString()
                ).post(body).build()
            )
        } catch (e: PCloudApiException) {
            throw e.toFileSystemException(path.toString())
        }
        entryCache.remove(path)
        LocalWatchService.onEntryCreated(path)
        val sent = fileBody.sha1Hex
        if (expectedSha1 != null && sent != expectedSha1) {
            throw IOException("The cached copy changed while it was uploaded ($sent, not $expectedSha1)")
        }
        verifyChecksum(path, sent)
    }

    /** Asks pCloud for the SHA-1 of the file it has stored and compares it with what was sent. */
    @Throws(IOException::class)
    private fun verifyChecksum(path: PCloudPath, sentSha1: String) {
        val stored = call(path, "checksumfile", "path" to path.toString()).optString("sha1")
        // Every API host documents sha1; if it is missing there is nothing to compare.
        if (stored.isNotEmpty() && !stored.equals(sentSha1, ignoreCase = true)) {
            throw IOException(
                "pCloud's copy of ${path.fileName} differs from what was sent " +
                    "(pCloud has $stored, sent $sentSha1)"
            )
        }
    }

    /**
     * pCloud cannot write into the middle of a file or stream an upload of unknown length, so
     * writes go to a temporary file which is uploaded when the stream is closed.
     */
    class UploadOutputStream(private val path: PCloudPath) : OutputStream() {
        val file: File = PCloudTempFiles.create()
        private val delegate = try {
            FileOutputStream(file)
        } catch (e: IOException) {
            PCloudTempFiles.wipe(file)
            throw e
        }
        private var closed = false

        private val digest = java.security.MessageDigest.getInstance("SHA-1")

        override fun write(b: Int) {
            delegate.write(b)
            digest.update(b.toByte())
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            digest.update(b, off, len)
        }

        override fun flush() = delegate.flush()

        override fun close() {
            if (closed) {
                return
            }
            closed = true
            var journalId: String? = null
            try {
                delegate.close()
                PCloudTempFiles.checkMayUpload()
                val sha1 = PCloudTempFiles.hex(digest.digest())
                journalId = PCloudUploadJournal.default.begin(
                    file.name, path.toUri().toString(), path.fileName.toString(), file.length(), sha1
                )
                upload(path, file, sha1)
            } finally {
                journalId?.let { PCloudUploadJournal.default.remove(it) }
                PCloudTempFiles.wipe(file)
            }
        }
    }

    private const val LINK_VALID_MILLIS = 5 * 60 * 1000L
    private const val HTTP_PARTIAL_CONTENT = 206
    private const val HTTP_RANGE_NOT_SATISFIABLE = 416
}

/**
 * The file body of an upload: reports the bytes handed to the connection (at most every 250 ms,
 * if [onBytes] is given) and keeps the SHA-1 of everything written, restarted whenever OkHttp
 * writes the body again (a retry or redirect).
 */
private class UploadRequestBody(
    private val delegate: RequestBody,
    private val onBytes: ((Long) -> Unit)?
) : RequestBody() {
    private var digest = java.security.MessageDigest.getInstance("SHA-1")

    /** The SHA-1 of the last complete write of the body. */
    var sha1Hex: String = ""
        private set

    override fun contentType() = delegate.contentType()

    override fun contentLength() = delegate.contentLength()

    override fun writeTo(sink: okio.BufferedSink) {
        digest = java.security.MessageDigest.getInstance("SHA-1")
        val digestStream = object : java.io.OutputStream() {
            override fun write(b: Int) = digest.update(b.toByte())

            override fun write(b: ByteArray, off: Int, len: Int) = digest.update(b, off, len)
        }
        var pending = 0L
        var lastMillis = System.currentTimeMillis()
        val counting = object : okio.ForwardingSink(sink) {
            override fun write(source: okio.Buffer, byteCount: Long) {
                // Before the bytes are taken out of the buffer.
                source.copyTo(digestStream, 0, byteCount)
                super.write(source, byteCount)
                pending += byteCount
                val now = System.currentTimeMillis()
                if (onBytes != null && now - lastMillis >= 250) {
                    onBytes(pending)
                    pending = 0
                    lastMillis = now
                }
            }
        }.buffer()
        delegate.writeTo(counting)
        counting.flush()
        if (onBytes != null && pending > 0) {
            onBytes(pending)
        }
        sha1Hex = PCloudTempFiles.hex(digest.digest())
    }
}

internal class PCloudApiException(val code: Int, message: String) : IOException(message)

internal fun PCloudApiException.toFileSystemException(
    file: String?,
    other: String? = null
): FileSystemException =
    when {
        code in listOf(1000, 2000, 2003, 2094) -> AccessDeniedException(file, other, message)
        code in listOf(2002, 2005, 2009, 2010) || message.orEmpty().contains("not found", true) ->
            NoSuchFileException(file, other, message)
        code == 2004 -> FileAlreadyExistsException(file, other, message)
        code == 2006 -> DirectoryNotEmptyException(file)
        else -> FileSystemException(file, other, message)
    }.apply { initCause(this@toFileSystemException) }
