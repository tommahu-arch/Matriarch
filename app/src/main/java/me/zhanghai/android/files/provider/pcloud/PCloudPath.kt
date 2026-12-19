/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.provider.pcloud

import android.os.Parcel
import android.os.Parcelable
import java8.nio.file.FileSystem
import java8.nio.file.LinkOption
import java8.nio.file.Path
import java8.nio.file.ProviderMismatchException
import java8.nio.file.WatchEvent
import java8.nio.file.WatchKey
import java8.nio.file.WatchService
import me.zhanghai.android.files.provider.common.ByteString
import me.zhanghai.android.files.provider.common.ByteStringListPath
import me.zhanghai.android.files.provider.common.LocalWatchService
import me.zhanghai.android.files.provider.common.UriAuthority
import me.zhanghai.android.files.util.readParcelable
import java.io.File
import java.io.IOException

internal class PCloudPath : ByteStringListPath<PCloudPath> {
    private val fileSystem: PCloudFileSystem

    constructor(
        fileSystem: PCloudFileSystem,
        path: ByteString
    ) : super(PCloudFileSystem.SEPARATOR, path) {
        this.fileSystem = fileSystem
    }

    private constructor(
        fileSystem: PCloudFileSystem,
        absolute: Boolean,
        segments: List<ByteString>
    ) : super(PCloudFileSystem.SEPARATOR, absolute, segments) {
        this.fileSystem = fileSystem
    }

    override fun isPathAbsolute(path: ByteString): Boolean =
        path.isNotEmpty() && path[0] == PCloudFileSystem.SEPARATOR

    override fun createPath(path: ByteString): PCloudPath = PCloudPath(fileSystem, path)

    override fun createPath(absolute: Boolean, segments: List<ByteString>): PCloudPath =
        PCloudPath(fileSystem, absolute, segments)

    override val uriScheme: String
        get() = PCloudFileSystemProvider.SCHEME

    override val uriAuthority: UriAuthority
        get() = fileSystem.authority.toUriAuthority()

    override val defaultDirectory: PCloudPath
        get() = fileSystem.defaultDirectory

    override fun getFileSystem(): FileSystem = fileSystem

    override fun getRoot(): PCloudPath? = if (isAbsolute) fileSystem.rootDirectory else null

    @Throws(IOException::class)
    override fun toRealPath(vararg options: LinkOption): PCloudPath {
        throw UnsupportedOperationException()
    }

    override fun toFile(): File {
        throw UnsupportedOperationException()
    }

    @Throws(IOException::class)
    override fun register(
        watcher: WatchService,
        events: Array<WatchEvent.Kind<*>>,
        vararg modifiers: WatchEvent.Modifier
    ): WatchKey {
        if (watcher !is LocalWatchService) {
            throw ProviderMismatchException(watcher.toString())
        }
        return watcher.register(this, events, *modifiers)
    }

    val authority: PCloudAuthority
        get() = fileSystem.authority

    private constructor(source: Parcel) : super(source) {
        fileSystem = source.readParcelable()!!
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        super.writeToParcel(dest, flags)

        dest.writeParcelable(fileSystem, flags)
    }

    companion object {
        @JvmField
        val CREATOR = object : Parcelable.Creator<PCloudPath> {
            override fun createFromParcel(source: Parcel): PCloudPath = PCloudPath(source)

            override fun newArray(size: Int): Array<PCloudPath?> = arrayOfNulls(size)
        }
    }
}

val Path.isPCloudPath: Boolean
    get() = this is PCloudPath
