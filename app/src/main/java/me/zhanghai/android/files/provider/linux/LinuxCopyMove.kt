/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.linux

import android.system.OsConstants
import java8.nio.file.FileAlreadyExistsException
import java8.nio.file.FileSystemException
import java8.nio.file.StandardCopyOption
import me.zhanghai.android.files.provider.common.ByteString
import me.zhanghai.android.files.provider.common.CopyOptions
import me.zhanghai.android.files.provider.common.toByteString
import me.zhanghai.android.files.provider.linux.syscall.Constants
import me.zhanghai.android.files.provider.linux.syscall.StructStat
import me.zhanghai.android.files.provider.linux.syscall.StructTimespec
import me.zhanghai.android.files.provider.linux.syscall.Syscall
import me.zhanghai.android.files.provider.linux.syscall.SyscallException
import java.io.FileDescriptor
import java.io.IOException
import java.io.InterruptedIOException
import kotlin.random.Random

internal object LinuxCopyMove {
    private const val SEND_FILE_COUNT = 8 * 1024
    private const val VERIFY_BUFFER_SIZE = 64 * 1024

    private val XATTR_NAME_PREFIX_USER = "user.".toByteString()

    @Throws(IOException::class)
    fun copy(source: ByteString, target: ByteString, copyOptions: CopyOptions) {
        if (copyOptions.atomicMove) {
            throw UnsupportedOperationException(StandardCopyOption.ATOMIC_MOVE.toString())
        }
        val sourceStat = try {
            if (copyOptions.noFollowLinks) Syscall.lstat(source) else Syscall.stat(source)
        } catch (e: SyscallException) {
            throw e.toFileSystemException(source.toString())
        }
        val targetStat = try {
            Syscall.lstat(target)
        } catch (e: SyscallException) {
            if (e.errno != OsConstants.ENOENT) {
                throw e.toFileSystemException(target.toString())
            }
            // Ignored.
            null
        }
        if (targetStat != null) {
            if (sourceStat.st_dev == targetStat.st_dev && sourceStat.st_ino == targetStat.st_ino) {
                copyOptions.progressListener?.invoke(sourceStat.st_size)
                return
            }
            if (!copyOptions.replaceExisting) {
                throw FileAlreadyExistsException(source.toString(), target.toString(), null)
            }
            // Symbolic links may not be supported so we cannot simply remove the target here.
        }
        if (OsConstants.S_ISREG(sourceStat.st_mode)) {
            copyRegularFile(source, target, sourceStat, copyOptions)
            return
        } else if (OsConstants.S_ISDIR(sourceStat.st_mode)) {
            if (targetStat != null) {
                try {
                    Syscall.remove(target)
                } catch (e: SyscallException) {
                    if (e.errno != OsConstants.ENOENT) {
                        throw e.toFileSystemException(target.toString())
                    }
                }
            }
            try {
                Syscall.mkdir(target, sourceStat.st_mode)
            } catch (e: SyscallException) {
                e.maybeThrowInvalidFileNameException(target.toString())
                throw e.toFileSystemException(target.toString())
            }
            copyOptions.progressListener?.invoke(sourceStat.st_size)
        } else if (OsConstants.S_ISLNK(sourceStat.st_mode)) {
            val sourceTarget = try {
                Syscall.readlink(source)
            } catch (e: SyscallException) {
                throw e.toFileSystemException(source.toString())
            }
            try {
                Syscall.symlink(sourceTarget, target)
            } catch (e: SyscallException) {
                if (e.errno == OsConstants.EEXIST && copyOptions.replaceExisting) {
                    try {
                        Syscall.remove(target)
                    } catch (e2: SyscallException) {
                        if (e2.errno != OsConstants.ENOENT) {
                            e2.addSuppressed(e.toFileSystemException(target.toString()))
                            throw e2.toFileSystemException(target.toString())
                        }
                    }
                    try {
                        Syscall.symlink(sourceTarget, target)
                    } catch (e2: SyscallException) {
                        e2.addSuppressed(e.toFileSystemException(target.toString()))
                        throw e2.toFileSystemException(target.toString())
                    }
                }
                e.maybeThrowInvalidFileNameException(target.toString())
                throw e.toFileSystemException(target.toString())
            }
            copyOptions.progressListener?.invoke(sourceStat.st_size)
        } else {
            throw FileSystemException(source.toString(), null, "st_mode ${sourceStat.st_mode}")
        }
        copyFileAttributes(source, target, sourceStat, copyOptions)
    }

    /**
     * Copies into a temporary file next to the target, flushes it, compares it with the source and
     * only then renames it over the target, so that an existing target is kept until its
     * replacement is complete.
     */
    @Throws(IOException::class)
    private fun copyRegularFile(
        source: ByteString,
        target: ByteString,
        sourceStat: StructStat,
        copyOptions: CopyOptions
    ) {
        val temporary = getTemporaryPath(target)
        // Written down before the file exists, so that a kill cannot leave one nobody knows about.
        PartFileJournal.register(temporary)
        val sourceFd = try {
            Syscall.open(source, OsConstants.O_RDONLY, 0)
        } catch (e: SyscallException) {
            throw e.toFileSystemException(source.toString())
        }
        var isRenamed = false
        try {
            // Read access is needed for verification.
            val targetFd = try {
                Syscall.open(
                    temporary, OsConstants.O_RDWR or OsConstants.O_CREAT or OsConstants.O_EXCL,
                    sourceStat.st_mode
                )
            } catch (e: SyscallException) {
                throw e.toFileSystemException(target.toString())
            }
            try {
                val progress = Progress(copyOptions)
                try {
                    while (true) {
                        val sentSize = Syscall.sendfile(
                            targetFd, sourceFd, null, SEND_FILE_COUNT.toLong()
                        )
                        if (sentSize == 0L) {
                            break
                        }
                        throwIfInterrupted()
                        progress.add(sentSize)
                    }
                    Syscall.fsync(targetFd)
                } catch (e: SyscallException) {
                    throw e.toFileSystemException(source.toString(), target.toString())
                }
                verify(source, target, sourceFd, targetFd, progress)
                progress.finish()
            } finally {
                try {
                    Syscall.close(targetFd)
                } catch (e: SyscallException) {
                    throw e.toFileSystemException(target.toString())
                }
            }
            copyFileAttributes(source, temporary, sourceStat, copyOptions)
            replace(source, temporary, target, copyOptions.replaceExisting)
            isRenamed = true
        } finally {
            var removed = true
            if (!isRenamed) {
                try {
                    Syscall.remove(temporary)
                } catch (e: SyscallException) {
                    if (e.errno != OsConstants.ENOENT) {
                        e.printStackTrace()
                        // Still there: leave the journal line so that the next start tries again.
                        removed = false
                    }
                }
            }
            if (removed) {
                PartFileJournal.unregister(temporary)
            }
            try {
                Syscall.close(sourceFd)
            } catch (e: SyscallException) {
                throw e.toFileSystemException(source.toString())
            }
        }
        syncParentDirectory(target)
    }

    private fun getTemporaryPath(target: ByteString): ByteString {
        val parent = target.substring(0, target.lastIndexOf('/'.code.toByte()) + 1)
        // Not derived from the target name, which may already be as long as a name can be.
        val name = ".matriarch-${java.lang.Long.toHexString(Random.nextLong())}.part"
        return parent + name.toByteString()
    }

    /** Compares the two files byte for byte, reading the copy back from storage if possible. */
    @Throws(IOException::class)
    private fun verify(
        source: ByteString,
        target: ByteString,
        sourceFd: FileDescriptor,
        targetFd: FileDescriptor,
        progress: Progress
    ) {
        try {
            try {
                // Ask for the cached data of the copy to be dropped. This is only a hint.
                Syscall.posix_fadvise(targetFd, 0, 0, Constants.POSIX_FADV_DONTNEED)
            } catch (e: SyscallException) {
                e.printStackTrace()
            }
            Syscall.lseek(sourceFd, 0, OsConstants.SEEK_SET)
            Syscall.lseek(targetFd, 0, OsConstants.SEEK_SET)
            val sourceBuffer = ByteArray(VERIFY_BUFFER_SIZE)
            val targetBuffer = ByteArray(VERIFY_BUFFER_SIZE)
            while (true) {
                val sourceSize = readFully(sourceFd, sourceBuffer)
                val targetSize = readFully(targetFd, targetBuffer)
                var isSame = sourceSize == targetSize
                var index = 0
                while (isSame && index < sourceSize) {
                    isSame = sourceBuffer[index] == targetBuffer[index]
                    ++index
                }
                if (!isSame) {
                    throw FileSystemException(
                        source.toString(), target.toString(), "The copy differs from the source"
                    )
                }
                if (sourceSize == 0) {
                    break
                }
                throwIfInterrupted()
                progress.add(sourceSize.toLong())
            }
        } catch (e: SyscallException) {
            throw e.toFileSystemException(source.toString(), target.toString())
        }
    }

    @Throws(SyscallException::class)
    private fun readFully(fd: FileDescriptor, buffer: ByteArray): Int {
        var size = 0
        while (size < buffer.size) {
            val readSize = Syscall.read(fd, buffer, size, buffer.size - size)
            if (readSize <= 0) {
                break
            }
            size += readSize
        }
        return size
    }

    @Throws(IOException::class)
    private fun replace(
        source: ByteString,
        temporary: ByteString,
        target: ByteString,
        replaceExisting: Boolean
    ) {
        // The target may have appeared while we were copying.
        if (!replaceExisting && exists(target)) {
            throw FileAlreadyExistsException(source.toString(), target.toString(), null)
        }
        try {
            try {
                Syscall.rename(temporary, target)
            } catch (e: SyscallException) {
                if (!(replaceExisting && e.errno == OsConstants.EISDIR)) {
                    throw e
                }
                // Only succeeds for an empty directory.
                Syscall.remove(target)
                Syscall.rename(temporary, target)
            }
        } catch (e: SyscallException) {
            e.maybeThrowInvalidFileNameException(target.toString())
            throw e.toFileSystemException(target.toString())
        }
    }

    @Throws(IOException::class)
    private fun exists(path: ByteString): Boolean =
        try {
            Syscall.lstat(path)
            true
        } catch (e: SyscallException) {
            if (e.errno != OsConstants.ENOENT) {
                throw e.toFileSystemException(path.toString())
            }
            false
        }

    // Makes the rename durable. Not all file systems support this, so errors are only logged.
    private fun syncParentDirectory(path: ByteString) {
        val parent = path.substring(0, path.lastIndexOf('/'.code.toByte()) + 1)
        try {
            val fd = Syscall.open(parent, OsConstants.O_RDONLY, 0)
            try {
                Syscall.fsync(fd)
            } finally {
                Syscall.close(fd)
            }
        } catch (e: SyscallException) {
            e.printStackTrace()
        }
    }

    private fun copyFileAttributes(
        source: ByteString,
        target: ByteString,
        sourceStat: StructStat,
        copyOptions: CopyOptions
    ) {
        // We don't take error when copying attribute fatal, so errors will only be logged from now
        // on.
        // Ownership should be copied before permissions so that special permission bits like
        // setuid work properly.
        try {
            if (copyOptions.copyAttributes) {
                Syscall.lchown(target, sourceStat.st_uid, sourceStat.st_gid)
            }
        } catch (e: SyscallException) {
            e.printStackTrace()
        }
        try {
            if (!OsConstants.S_ISLNK(sourceStat.st_mode)) {
                Syscall.chmod(target, sourceStat.st_mode)
            }
        } catch (e: SyscallException) {
            e.printStackTrace()
        }
        // TODO: Change modified time last?
        try {
            val times = arrayOf(
                if (copyOptions.copyAttributes) {
                    sourceStat.st_atim
                } else {
                    StructTimespec(0, Constants.UTIME_OMIT)
                }, sourceStat.st_mtim
            )
            Syscall.lutimens(target, times)
        } catch (e: SyscallException) {
            e.printStackTrace()
        }
        try {
            // TODO: Allow u+rw temporarily if we are to copy xattrs.
            val xattrNames = Syscall.llistxattr(source)
            for (xattrName in xattrNames) {
                if (!(copyOptions.copyAttributes || xattrName.startsWith(XATTR_NAME_PREFIX_USER))) {
                    continue
                }
                val xattrValue = Syscall.lgetxattr(source, xattrName)
                Syscall.lsetxattr(target, xattrName, xattrValue, 0)
            }
        } catch (e: SyscallException) {
            e.printStackTrace()
        }
    }

    /** Reports copying and verifying as each half of the work on a file. */
    private class Progress(private val copyOptions: CopyOptions) {
        private var doneSize = 0L
        private var reportedSize = 0L
        private var lastProgressMillis = System.currentTimeMillis()

        fun add(size: Long) {
            doneSize += size
            val currentTimeMillis = System.currentTimeMillis()
            if (currentTimeMillis >= lastProgressMillis + copyOptions.progressIntervalMillis) {
                finish()
                lastProgressMillis = currentTimeMillis
            }
        }

        fun finish() {
            val listener = copyOptions.progressListener ?: return
            listener(doneSize / 2 - reportedSize)
            reportedSize = doneSize / 2
        }
    }

    @Throws(InterruptedIOException::class)
    private fun throwIfInterrupted() {
        if (Thread.interrupted()) {
            throw InterruptedIOException()
        }
    }

    @Throws(IOException::class)
    fun move(source: ByteString, target: ByteString, copyOptions: CopyOptions) {
        val sourceStat = try {
            Syscall.lstat(source)
        } catch (e: SyscallException) {
            throw e.toFileSystemException(source.toString())
        }
        val targetStat = try {
            Syscall.lstat(target)
        } catch (e: SyscallException) {
            if (e.errno != OsConstants.ENOENT) {
                throw e.toFileSystemException(target.toString())
            }
            // Ignored.
            null
        }
        if (targetStat != null) {
            if (sourceStat.st_dev == targetStat.st_dev && sourceStat.st_ino == targetStat.st_ino) {
                copyOptions.progressListener?.invoke(sourceStat.st_size)
                return
            }
            if (!copyOptions.replaceExisting) {
                throw FileAlreadyExistsException(source.toString(), target.toString(), null)
            }
        }
        var renameSuccessful = false
        try {
            try {
                Syscall.rename(source, target)
            } catch (e: SyscallException) {
                // A file can't be renamed over a directory or the other way round.
                if (!(targetStat != null
                        && (e.errno == OsConstants.EISDIR || e.errno == OsConstants.ENOTDIR))) {
                    throw e
                }
                Syscall.remove(target)
                Syscall.rename(source, target)
            }
            renameSuccessful = true
        } catch (e: SyscallException) {
            if (copyOptions.atomicMove) {
                e.maybeThrowAtomicMoveNotSupportedException(source.toString(), target.toString())
                e.maybeThrowInvalidFileNameException(target.toString())
                throw e.toFileSystemException(source.toString(), target.toString())
            }
            // Ignored.
        }
        if (renameSuccessful) {
            copyOptions.progressListener?.invoke(sourceStat.st_size)
            return
        }
        if (copyOptions.atomicMove) {
            throw AssertionError()
        }
        var copyOptions = copyOptions
        if (!copyOptions.copyAttributes || !copyOptions.noFollowLinks) {
            copyOptions = CopyOptions(
                copyOptions.replaceExisting, true, false, true, copyOptions.progressIntervalMillis,
                copyOptions.progressListener
            )
        }
        // The source is only removed once the copy has been verified and flushed to storage.
        copy(source, target, copyOptions)
        try {
            Syscall.remove(source)
        } catch (e: SyscallException) {
            // Keep the copy: two files are better than none.
            throw e.toFileSystemException(source.toString())
        }
    }
}
