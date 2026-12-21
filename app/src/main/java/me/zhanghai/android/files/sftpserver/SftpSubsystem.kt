/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.sftpserver

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java8.nio.channels.SeekableByteChannel
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java8.nio.file.AccessDeniedException
import java8.nio.file.DirectoryNotEmptyException
import java8.nio.file.DirectoryStream
import java8.nio.file.FileAlreadyExistsException
import java8.nio.file.LinkOption
import java8.nio.file.NoSuchFileException
import java8.nio.file.OpenOption
import java8.nio.file.Path
import java8.nio.file.StandardCopyOption
import java8.nio.file.StandardOpenOption
import java8.nio.file.attribute.BasicFileAttributes
import java8.nio.file.attribute.FileTime
import me.zhanghai.android.files.provider.common.PosixFileModeBit
import me.zhanghai.android.files.provider.common.createDirectory
import me.zhanghai.android.files.provider.common.delete
import me.zhanghai.android.files.provider.common.exists
import me.zhanghai.android.files.provider.common.getMode
import me.zhanghai.android.files.provider.common.moveTo
import me.zhanghai.android.files.provider.common.newByteChannel
import me.zhanghai.android.files.provider.common.newDirectoryStream
import me.zhanghai.android.files.provider.common.readAttributes
import me.zhanghai.android.files.provider.common.readSymbolicLink
import me.zhanghai.android.files.provider.common.setLastModifiedTime
import me.zhanghai.android.files.provider.common.toInt
import org.apache.sshd.server.Environment
import org.apache.sshd.server.ExitCallback
import org.apache.sshd.server.channel.ChannelSession
import org.apache.sshd.server.command.Command
import org.apache.sshd.server.subsystem.SubsystemFactory

class SftpSubsystemFactory(
    private val home: Path,
    private val writable: Boolean
) : SubsystemFactory {
    override fun getName(): String = "sftp"

    override fun createSubsystem(channel: ChannelSession): Command = SftpSubsystem(home, writable)
}

/**
 * Version 3 of the SFTP protocol (draft-ietf-secsh-filexfer-02, what OpenSSH, FileZilla, WinSCP and
 * the others speak) over the app's file system providers, with [home] as the root. Written here
 * because the SFTP module of Apache SSHD works only on java.nio.file.
 *
 * Clients cannot leave [home] through "..", but a symbolic link inside it is followed.
 */
class SftpSubsystem(
    private val home: Path,
    private val writable: Boolean
) : Command {
    private lateinit var input: InputStream
    private lateinit var output: OutputStream
    private var exitCallback: ExitCallback? = null
    private var thread: Thread? = null

    // The session handles one request at a time, so these buffers can be reused between requests.
    private var requestBuffer = ByteArray(0)
    private var readPacket: ByteArray? = null

    private val handles = HashMap<Int, Handle>()
    private var nextHandle = 1

    override fun setInputStream(input: InputStream) {
        this.input = input
    }

    override fun setOutputStream(out: OutputStream) {
        output = out
    }

    override fun setErrorStream(err: OutputStream) {}

    override fun setExitCallback(callback: ExitCallback) {
        exitCallback = callback
    }

    override fun start(channel: ChannelSession, env: Environment) {
        thread = Thread({ run() }, "sftp-session").apply {
            isDaemon = true
            start()
        }
    }

    override fun destroy(channel: ChannelSession) {
        thread?.interrupt()
        closeAll()
    }

    private fun run() {
        try {
            val data = DataInputStream(input)
            while (true) {
                val length = try {
                    data.readInt()
                } catch (e: EOFException) {
                    break
                }
                if (length < 1 || length > MAX_PACKET) {
                    break
                }
                if (requestBuffer.size < length) {
                    requestBuffer = ByteArray(length.coerceAtLeast(INITIAL_REQUEST_BUFFER))
                }
                data.readFully(requestBuffer, 0, length)
                if (!handle(Reader(requestBuffer, length))) {
                    break
                }
            }
        } catch (e: Exception) {
            // The client went away or sent rubbish: end the session.
        } finally {
            closeAll()
            exitCallback?.onExit(0)
        }
    }

    private fun closeAll() {
        synchronized(handles) {
            for (handle in handles.values) {
                try {
                    handle.close()
                } catch (ignored: Exception) {
                }
            }
            handles.clear()
        }
    }

    /** Returns false to end the session. */
    private fun handle(packet: Reader): Boolean {
        val type = packet.byte()
        if (type == INIT) {
            // Version 3, no extensions of ours.
            send(
                    Writer(VERSION).int(3).string("posix-rename@openssh.com").string("1")
                        .string("statvfs@openssh.com").string("2")
                )
            return true
        }
        val id = packet.int()
        try {
            when (type) {
                OPEN -> open(id, packet)
                CLOSE -> close(id, packet)
                READ -> read(id, packet)
                WRITE -> write(id, packet)
                LSTAT -> sendAttrs(id, resolve(packet.string()).second, follow = false)
                STAT -> sendAttrs(id, resolve(packet.string()).second, follow = true)
                FSTAT -> sendAttrs(id, (handleOf(packet) as? FileHandle ?: throw badHandle()).path, true)
                SETSTAT -> setStat(id, resolve(packet.string()).second, packet)
                FSETSTAT -> setStat(id, (handleOf(packet) as? FileHandle ?: throw badHandle()).path, packet)
                OPENDIR -> openDirectory(id, packet)
                READDIR -> readDirectory(id, packet)
                REMOVE -> {
                    requireWritable()
                    resolve(packet.string()).second.let { path ->
                        if (isDirectory(path)) throw IOException("Is a directory")
                        path.delete()
                    }
                    status(id, OK)
                }
                MKDIR -> {
                    requireWritable()
                    resolve(packet.string()).second.createDirectory()
                    status(id, OK)
                }
                RMDIR -> {
                    requireWritable()
                    resolve(packet.string()).second.let { path ->
                        if (!isDirectory(path)) throw IOException("Not a directory")
                        path.delete()
                    }
                    status(id, OK)
                }
                REALPATH -> {
                    val (name, _) = resolve(packet.string())
                    send(Writer(NAME).int(id).int(1).string(name).string(name).int(0))
                }
                RENAME -> {
                    requireWritable()
                    val from = resolve(packet.string()).second
                    val to = resolve(packet.string()).second
                    // The protocol says an existing target is an error; clients that want to replace
                    // it use posix-rename@openssh.com.
                    if (to.exists(LinkOption.NOFOLLOW_LINKS)) {
                        throw FileAlreadyExistsException(to.toString())
                    }
                    from.moveTo(to)
                    status(id, OK)
                }
                READLINK -> {
                    val target = resolve(packet.string()).second.readSymbolicLink().toString()
                    send(
                        Writer(NAME).int(id).int(1).string(target).string(target).int(0)
                    )
                }
                SYMLINK -> status(id, OP_UNSUPPORTED, "Symbolic links cannot be created")
                EXTENDED -> extended(id, packet)
                else -> status(id, OP_UNSUPPORTED, "Unsupported request")
            }
        } catch (e: Exception) {
            if (e is InterruptedException) {
                return false
            }
            val (code, message) = when (e) {
                is NoSuchFileException -> NO_SUCH_FILE to "No such file"
                is AccessDeniedException, is SecurityException -> PERMISSION_DENIED to "Permission denied"
                is FileAlreadyExistsException -> FAILURE to "File exists"
                is DirectoryNotEmptyException -> FAILURE to "Directory not empty"
                is BadHandle -> FAILURE to "Bad handle"
                is ReadOnly -> PERMISSION_DENIED to "Read-only server"
                else -> FAILURE to (e.message ?: "Failed")
            }
            status(id, code, message)
        }
        return true
    }

    // The handle of an FSTAT, FSETSTAT, CLOSE, READ, WRITE or READDIR request.
    private fun handleOf(packet: Reader): Handle {
        val bytes = packet.bytes()
        if (bytes.size != 4) {
            throw badHandle()
        }
        val id = ByteBuffer.wrap(bytes).int
        return synchronized(handles) { handles[id] } ?: throw badHandle()
    }

    private fun badHandle() = BadHandle()

    private class BadHandle : IOException()

    private class ReadOnly : IOException()

    private fun requireWritable() {
        if (!writable) {
            throw ReadOnly()
        }
    }

    private fun open(id: Int, packet: Reader) {
        val path = resolve(packet.string()).second
        val flags = packet.int()
        val wantsWrite = flags and (FXF_WRITE or FXF_APPEND or FXF_CREAT or FXF_TRUNC) != 0
        if (wantsWrite) {
            requireWritable()
        }
        val options = HashSet<OpenOption>()
        if (flags and FXF_READ != 0 || !wantsWrite) {
            options += StandardOpenOption.READ
        }
        if (flags and FXF_WRITE != 0) {
            options += StandardOpenOption.WRITE
        }
        if (flags and FXF_APPEND != 0) {
            options += StandardOpenOption.WRITE
            options += StandardOpenOption.APPEND
        }
        if (flags and FXF_CREAT != 0) {
            options += if (flags and FXF_EXCL != 0) {
                StandardOpenOption.CREATE_NEW
            } else {
                StandardOpenOption.CREATE
            }
            options += StandardOpenOption.WRITE
        }
        if (flags and FXF_TRUNC != 0) {
            options += StandardOpenOption.TRUNCATE_EXISTING
            options += StandardOpenOption.WRITE
        }
        if (isDirectory(path)) {
            throw IOException("Is a directory")
        }
        val channel = path.newByteChannel(options)
        sendHandle(id, FileHandle(path, channel, flags and FXF_APPEND != 0))
    }

    private fun close(id: Int, packet: Reader) {
        val bytes = packet.bytes()
        val key = if (bytes.size == 4) ByteBuffer.wrap(bytes).int else throw badHandle()
        val handle = synchronized(handles) { handles.remove(key) } ?: throw badHandle()
        handle.close()
        status(id, OK)
    }

    private fun read(id: Int, packet: Reader) {
        val handle = handleOf(packet) as? FileHandle ?: throw badHandle()
        val offset = packet.long()
        val length = packet.int().coerceIn(0, MAX_READ)
        val reply = readPacket ?: ByteArray(DATA_HEADER_SIZE + MAX_READ).also { readPacket = it }
        // The file data is read straight into the packet, behind the room left for its header.
        val buffer = ByteBuffer.wrap(reply, DATA_HEADER_SIZE, length)
        handle.channel.position(offset)
        var total = 0
        while (buffer.hasRemaining()) {
            val count = handle.channel.read(buffer)
            if (count < 0) {
                break
            }
            total += count
        }
        if (total == 0 && length > 0) {
            status(id, EOF)
            return
        }
        ByteBuffer.wrap(reply, 0, DATA_HEADER_SIZE)
            .putInt(DATA_HEADER_SIZE - 4 + total).put(DATA.toByte()).putInt(id).putInt(total)
        synchronized(output) {
            output.write(reply, 0, DATA_HEADER_SIZE + total)
            output.flush()
        }
    }

    private fun write(id: Int, packet: Reader) {
        requireWritable()
        val handle = handleOf(packet) as? FileHandle ?: throw badHandle()
        val offset = packet.long()
        val buffer = packet.bytesView()
        if (!handle.append) {
            handle.channel.position(offset)
        }
        while (buffer.hasRemaining()) {
            handle.channel.write(buffer)
        }
        status(id, OK)
    }

    private fun openDirectory(id: Int, packet: Reader) {
        val path = resolve(packet.string()).second
        if (!isDirectory(path)) {
            throw NoSuchFileException(path.toString())
        }
        val stream = path.newDirectoryStream()
        sendHandle(id, DirectoryHandle(path, stream, stream.iterator()))
    }

    private fun readDirectory(id: Int, packet: Reader) {
        val handle = handleOf(packet) as? DirectoryHandle ?: throw badHandle()
        val entries = ArrayList<Pair<String, Attrs>>()
        while (entries.size < MAX_ENTRIES && handle.iterator.hasNext()) {
            val entry = handle.iterator.next()
            val name = entry.fileName?.toString() ?: continue
            try {
                entries += name to attrsOf(entry, follow = false)
            } catch (e: IOException) {
                // Vanished or unreadable meanwhile: leave it out.
            }
        }
        if (entries.isEmpty()) {
            status(id, EOF)
            return
        }
        val writer = Writer(NAME).int(id).int(entries.size)
        for ((name, attrs) in entries) {
            writer.string(name).string(longName(name, attrs)).attrs(attrs)
        }
        send(writer)
    }

    private fun sendAttrs(id: Int, path: Path, follow: Boolean) {
        send(Writer(ATTRS).int(id).attrs(attrsOf(path, follow)))
    }

    private fun setStat(id: Int, path: Path, packet: Reader) {
        requireWritable()
        val flags = packet.int()
        if (flags and ATTR_SIZE != 0) {
            val size = packet.long()
            path.newByteChannel(setOf(StandardOpenOption.WRITE)).use { it.truncate(size) }
        }
        if (flags and ATTR_UIDGID != 0) {
            packet.int()
            packet.int()
        }
        if (flags and ATTR_PERMISSIONS != 0) {
            // Permissions are not applied: shared storage has none worth changing, and clients
            // such as rsync set them after every upload.
            packet.int()
        }
        if (flags and ATTR_ACMODTIME != 0) {
            packet.int()
            val modified = packet.int().toLong() and 0xFFFFFFFFL
            try {
                path.setLastModifiedTime(FileTime.fromMillis(modified * 1000))
            } catch (e: IOException) {
                // Some storages cannot set times; the upload itself is fine.
            } catch (e: UnsupportedOperationException) {
            }
        }
        status(id, OK)
    }

    private fun extended(id: Int, packet: Reader) {
        when (packet.string()) {
            "posix-rename@openssh.com" -> {
                requireWritable()
                val from = resolve(packet.string()).second
                val to = resolve(packet.string()).second
                from.moveTo(to, StandardCopyOption.REPLACE_EXISTING)
                status(id, OK)
            }
            "statvfs@openssh.com" -> statvfs(id, resolve(packet.string()).second)
            else -> status(id, OP_UNSUPPORTED, "Unsupported request")
        }
    }

    // Free space for OpenSSH-style clients (including Matriarch's own SFTP storage), only for
    // paths on this device's own file systems; remote and archive paths have none to report.
    private fun statvfs(id: Int, path: Path) {
        if (path !is me.zhanghai.android.files.provider.linux.LinuxPath) {
            status(id, OP_UNSUPPORTED, "No file system information")
            return
        }
        val stat = try {
            android.system.Os.statvfs(path.toString())
        } catch (e: android.system.ErrnoException) {
            status(id, FAILURE, e.message ?: "statvfs failed")
            return
        }
        send(
            Writer(EXTENDED_REPLY).int(id).long(stat.f_bsize).long(stat.f_frsize)
                .long(stat.f_blocks).long(stat.f_bfree).long(stat.f_bavail).long(stat.f_files)
                .long(stat.f_ffree).long(stat.f_favail).long(stat.f_fsid).long(stat.f_flag)
                .long(stat.f_namemax)
        )
    }

    // Client path to the path under [home]; ".." never goes above the root.
    private fun resolve(clientPath: String): Pair<String, Path> {
        if (clientPath.indexOf('\u0000') >= 0) {
            throw IOException("Invalid path")
        }
        val parts = ArrayList<String>()
        for (part in clientPath.split('/')) {
            when (part) {
                "", "." -> {}
                ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.lastIndex)
                else -> parts += part
            }
        }
        var path = home
        for (part in parts) {
            path = path.resolve(part)
        }
        return "/" + parts.joinToString("/") to path
    }

    private fun isDirectory(path: Path): Boolean =
        try {
            path.readAttributes(BasicFileAttributes::class.java).isDirectory
        } catch (e: IOException) {
            false
        }

    private class Attrs(val size: Long, val mode: Int, val accessed: Long, val modified: Long) {
        val isDirectory: Boolean
            get() = mode and S_IFMT == S_IFDIR
    }

    private fun attrsOf(path: Path, follow: Boolean): Attrs {
        val options = if (follow) emptyArray() else arrayOf(LinkOption.NOFOLLOW_LINKS)
        val attributes = path.readAttributes(BasicFileAttributes::class.java, *options)
        val permissions = try {
            path.getMode(*options)?.toInt()
        } catch (e: Exception) {
            null
        }
        val type = when {
            attributes.isDirectory -> S_IFDIR
            attributes.isSymbolicLink -> S_IFLNK
            attributes.isRegularFile -> S_IFREG
            else -> 0
        }
        val defaultPermissions = if (attributes.isDirectory) 0b111_101_101 else 0b110_100_100
        val permissionBits = (permissions ?: defaultPermissions) and 0xFFF
        return Attrs(
            attributes.size(), type or permissionBits,
            attributes.lastAccessTime().toMillis() / 1000,
            attributes.lastModifiedTime().toMillis() / 1000
        )
    }

    private fun longName(name: String, attrs: Attrs): String {
        val type = when (attrs.mode and S_IFMT) {
            S_IFDIR -> 'd'
            S_IFLNK -> 'l'
            else -> '-'
        }
        val bits = StringBuilder()
        for (shift in intArrayOf(6, 3, 0)) {
            val triple = (attrs.mode shr shift) and 7
            bits.append(if (triple and 4 != 0) 'r' else '-')
            bits.append(if (triple and 2 != 0) 'w' else '-')
            bits.append(if (triple and 1 != 0) 'x' else '-')
        }
        val date = SimpleDateFormat("MMM dd HH:mm", Locale.US).format(Date(attrs.modified * 1000))
        return String.format(Locale.US, "%c%s 1 user group %12d %s %s", type, bits, attrs.size, date, name)
    }

    private fun sendHandle(id: Int, handle: Handle) {
        val key = synchronized(handles) {
            if (handles.size >= MAX_HANDLES) {
                handle.close()
                throw IOException("Too many open files")
            }
            nextHandle++.also { handles[it] = handle }
        }
        send(Writer(HANDLE).int(id).bytes(ByteBuffer.allocate(4).putInt(key).array()))
    }

    private fun status(id: Int, code: Int, message: String = "") {
        send(Writer(STATUS).int(id).int(code).string(message).string("en"))
    }

    private fun send(writer: Writer) {
        synchronized(output) {
            writer.writeTo(output)
            output.flush()
        }
    }

    private sealed class Handle {
        abstract fun close()
    }

    private class FileHandle(
        val path: Path,
        val channel: SeekableByteChannel,
        // Writes of a file opened for append always go to its end.
        val append: Boolean
    ) : Handle() {

        override fun close() {
            channel.close()
        }
    }

    private class DirectoryHandle(
        val path: Path,
        val stream: DirectoryStream<Path>,
        val iterator: Iterator<Path>
    ) : Handle() {
        override fun close() {
            stream.close()
        }
    }

    private class Reader(private val data: ByteArray, private val limit: Int) {
        private var position = 0

        fun byte(): Int = data[position++].toInt() and 0xFF

        fun int(): Int {
            if (position + 4 > limit) throw IOException("Bad message")
            val value = ByteBuffer.wrap(data, position, 4).int
            position += 4
            return value
        }

        fun long(): Long {
            if (position + 8 > limit) throw IOException("Bad message")
            val value = ByteBuffer.wrap(data, position, 8).long
            position += 8
            return value
        }

        fun bytes(): ByteArray {
            val length = int()
            if (length < 0 || position + length > limit) throw IOException("Bad message")
            return data.copyOfRange(position, position + length).also { position += length }
        }

        /** Like [bytes], but without a copy: the buffer is only valid until the next request. */
        fun bytesView(): ByteBuffer {
            val length = int()
            if (length < 0 || position + length > limit) throw IOException("Bad message")
            return ByteBuffer.wrap(data, position, length).also { position += length }
        }

        fun string(): String = String(bytes(), StandardCharsets.UTF_8)
    }

    private class Writer(type: Int) {
        private class ExposedBuffer : ByteArrayOutputStream(256) {
            fun writePacketTo(output: OutputStream) {
                ByteBuffer.wrap(buf, 0, 4).putInt(count - 4)
                output.write(buf, 0, count)
            }
        }

        private val buffer = ExposedBuffer()
        private val out = DataOutputStream(buffer)

        init {
            out.writeInt(0) // The length of the packet, filled in when it is written.
            out.writeByte(type)
        }

        fun int(value: Int) = apply { out.writeInt(value) }

        fun long(value: Long) = apply { out.writeLong(value) }

        fun bytes(value: ByteArray, offset: Int = 0, length: Int = value.size) = apply {
            out.writeInt(length)
            out.write(value, offset, length)
        }

        fun string(value: String) = bytes(value.toByteArray(StandardCharsets.UTF_8))

        fun attrs(attrs: Attrs) = apply {
            int(ATTR_SIZE or ATTR_PERMISSIONS or ATTR_ACMODTIME)
            long(attrs.size)
            int(attrs.mode)
            int(attrs.accessed.toInt())
            int(attrs.modified.toInt())
        }

        fun writeTo(output: OutputStream) = buffer.writePacketTo(output)
    }

    companion object {
        private const val MAX_PACKET = 1 shl 20
        private const val MAX_READ = 1 shl 18
        // length (4), type (1), request id (4) and data length (4) of a DATA packet.
        private const val DATA_HEADER_SIZE = 13
        private const val INITIAL_REQUEST_BUFFER = 64 * 1024
        private const val MAX_ENTRIES = 64
        private const val MAX_HANDLES = 256

        private const val INIT = 1
        private const val VERSION = 2
        private const val OPEN = 3
        private const val CLOSE = 4
        private const val READ = 5
        private const val WRITE = 6
        private const val LSTAT = 7
        private const val FSTAT = 8
        private const val SETSTAT = 9
        private const val FSETSTAT = 10
        private const val OPENDIR = 11
        private const val READDIR = 12
        private const val REMOVE = 13
        private const val MKDIR = 14
        private const val RMDIR = 15
        private const val REALPATH = 16
        private const val STAT = 17
        private const val RENAME = 18
        private const val READLINK = 19
        private const val SYMLINK = 20
        private const val EXTENDED = 200

        private const val STATUS = 101
        private const val HANDLE = 102
        private const val DATA = 103
        private const val NAME = 104
        private const val ATTRS = 105
        private const val EXTENDED_REPLY = 201

        private const val OK = 0
        private const val EOF = 1
        private const val NO_SUCH_FILE = 2
        private const val PERMISSION_DENIED = 3
        private const val FAILURE = 4
        private const val OP_UNSUPPORTED = 8

        private const val FXF_READ = 0x01
        private const val FXF_WRITE = 0x02
        private const val FXF_APPEND = 0x04
        private const val FXF_CREAT = 0x08
        private const val FXF_TRUNC = 0x10
        private const val FXF_EXCL = 0x20

        private const val ATTR_SIZE = 0x01
        private const val ATTR_UIDGID = 0x02
        private const val ATTR_PERMISSIONS = 0x04
        private const val ATTR_ACMODTIME = 0x08

        private const val S_IFMT = 0xF000
        private const val S_IFDIR = 0x4000
        private const val S_IFREG = 0x8000
        private const val S_IFLNK = 0xA000
    }
}
