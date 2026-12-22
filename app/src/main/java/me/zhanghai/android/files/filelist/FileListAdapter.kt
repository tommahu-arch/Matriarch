/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.text.TextUtils
import android.graphics.drawable.Drawable
import androidx.annotation.DrawableRes
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.PopupMenu
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import coil.dispose
import coil.load
import java8.nio.file.Path
import me.zhanghai.android.fastscroll.PopupTextProvider
import me.zhanghai.android.files.R
import me.zhanghai.android.files.coil.AppIconPackageName
import me.zhanghai.android.files.compat.foregroundCompat
import me.zhanghai.android.files.compat.getDrawableCompat
import me.zhanghai.android.files.compat.isSingleLineCompat
import me.zhanghai.android.files.databinding.FileItemGridBinding
import me.zhanghai.android.files.databinding.FileItemListBinding
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.fileSize
import me.zhanghai.android.files.file.formatShort
import me.zhanghai.android.files.associations.FileAssociations
import me.zhanghai.android.files.associations.TextEditor
import me.zhanghai.android.files.file.icon
import me.zhanghai.android.files.file.iconRes
import me.zhanghai.android.files.file.isApk
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.provider.common.isEncrypted
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.ui.AnimatedListAdapter
import me.zhanghai.android.files.ui.CheckableForegroundLinearLayout
import me.zhanghai.android.files.ui.CheckableItemBackground
import me.zhanghai.android.files.ui.ExtensionFileIconDrawable
import me.zhanghai.android.files.ui.FontHelper
import me.zhanghai.android.files.ui.setTextSizePercent
import me.zhanghai.android.files.util.isMaterial3Theme
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.valueCompat
import java.util.Locale

class FileListAdapter(
    private val listener: Listener
) : AnimatedListAdapter<FileItem, FileListAdapter.ViewHolder>(CALLBACK), PopupTextProvider {
    private var isSearching = false

    private lateinit var _viewType: FileViewType
    var viewType: FileViewType
        get() = _viewType
        set(value) {
            _viewType = value
            if (!isSearching) {
                super.replace(list, true)
            }
        }

    private lateinit var _sortOptions: FileSortOptions
    var sortOptions: FileSortOptions
        get() = _sortOptions
        set(value) {
            _sortOptions = value
            if (!isSearching) {
                val sortedList = list.sortedWith(value.createComparator())
                super.replace(sortedList, true)
                rebuildFilePositionMap()
            }
        }

    var pickOptions: PickOptions? = null
        set(value) {
            field = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
        }

    private val selectedFiles = fileItemSetOf()

    private var cutPaths: Set<Path> = emptySet()

    /** The files that have been cut and wait to be pasted; they show a pair of scissors. */
    fun replaceCutPaths(paths: Set<Path>) {
        val changed = cutPaths + paths - (cutPaths intersect paths)
        cutPaths = paths
        for (path in changed) {
            filePositionMap[path]?.let { notifyItemChanged(it, PAYLOAD_STATE_CHANGED) }
        }
    }

    private val filePositionMap = mutableMapOf<Path, Int>()

    private lateinit var _nameEllipsize: TextUtils.TruncateAt
    var nameEllipsize: TextUtils.TruncateAt
        get() = _nameEllipsize
        set(value) {
            _nameEllipsize = value
            notifyItemRangeChanged(0, itemCount, PAYLOAD_STATE_CHANGED)
        }

    /** Rebind every item, e.g. after the date format changed. */
    fun refreshDescriptions() {
        // A full rebind, because the date text is only bound without payloads.
        notifyItemRangeChanged(0, itemCount)
    }

    fun replaceSelectedFiles(files: FileItemSet) {
        val changedFiles = fileItemSetOf()
        val iterator = selectedFiles.iterator()
        while (iterator.hasNext()) {
            val file = iterator.next()
            if (file !in files) {
                iterator.remove()
                changedFiles.add(file)
            }
        }
        for (file in files) {
            if (file !in selectedFiles) {
                selectedFiles.add(file)
                changedFiles.add(file)
            }
        }
        for (file in changedFiles) {
            val position = filePositionMap[file.path]
            position?.let { notifyItemChanged(it, PAYLOAD_STATE_CHANGED) }
        }
    }

    // Modifier keys held when the row was touched (mouse or keyboard), for Ctrl+click and Shift+click.
    private var touchCtrl = false
    private var touchShift = false
    private var touchMouse = false
    private var lastMouseClickPath: Path? = null
    private var lastMouseClickTime = 0L
    private var rangeAnchor: Path? = null

    // Shift+click selects from the last clicked file to this one.
    private fun selectRange(file: FileItem) {
        val anchor = rangeAnchor?.let { filePositionMap[it] }
        val end = filePositionMap[file.path]
        if (anchor == null || end == null) {
            selectFile(file)
            return
        }
        val files = fileItemSetOf()
        for (index in minOf(anchor, end)..maxOf(anchor, end)) {
            val item = getItem(index)
            if (isFileSelectable(item)) {
                files.add(item)
            }
        }
        listener.selectFiles(files, true)
    }

    private fun selectFile(file: FileItem) {
        rangeAnchor = file.path
        if (!isFileSelectable(file)) {
            return
        }
        val selected = file in selectedFiles
        val pickOptions = pickOptions
        if (!selected && pickOptions != null && !pickOptions.allowMultiple) {
            listener.clearSelectedFiles()
        }
        listener.selectFile(file, !selected)
    }

    fun selectAllFiles() {
        listener.selectFiles(selectableFiles(), true)
    }

    /** Every file of the list that can be selected now (a picker accepts only some). */
    fun selectableFiles(): FileItemSet {
        val files = fileItemSetOf()
        for (index in 0..<itemCount) {
            val file = getItem(index)
            if (isFileSelectable(file)) {
                files.add(file)
            }
        }
        return files
    }

    private fun isFileSelectable(file: FileItem): Boolean {
        val pickOptions = pickOptions ?: return true
        return when (pickOptions.mode) {
            PickOptions.Mode.OPEN_FILE, PickOptions.Mode.CREATE_FILE ->
                !file.attributes.isDirectory &&
                    pickOptions.mimeTypes.any { it.match(file.mimeType) }
            PickOptions.Mode.OPEN_DIRECTORY -> file.attributes.isDirectory
        }
    }

    override fun clear() {
        super.clear()

        rebuildFilePositionMap()
    }

    @Deprecated("", ReplaceWith("replaceListAndSearching(list, searching)"))
    override fun replace(list: List<FileItem>, clear: Boolean) {
        throw UnsupportedOperationException()
    }

    fun replaceListAndIsSearching(list: List<FileItem>, isSearching: Boolean) {
        val clear = this.isSearching != isSearching
        this.isSearching = isSearching
        val sortedList = if (!isSearching) list.sortedWith(sortOptions.createComparator()) else list
        super.replace(sortedList, clear)
        rebuildFilePositionMap()
    }

    private fun rebuildFilePositionMap() {
        filePositionMap.clear()
        for (index in 0..<itemCount) {
            val file = getItem(index)
            filePositionMap[file.path] = index
        }
    }

    override fun getItemViewType(position: Int): Int = viewType.ordinal

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val viewType = FileViewType.entries[viewType]
        val inflater = parent.context.layoutInflater
        val holder = when (viewType) {
            FileViewType.LIST -> ViewHolder(FileItemListBinding.inflate(inflater, parent, false))
            FileViewType.GRID -> ViewHolder(FileItemGridBinding.inflate(inflater, parent, false))
        }
        return holder.apply {
            itemLayout.apply {
                val context = context
                val isMaterial3Theme = context.isMaterial3Theme
                if (viewType == FileViewType.GRID && isMaterial3Theme) {
                    foregroundCompat =
                        context.getDrawableCompat(R.drawable.file_item_grid_foreground_material3)
                }
                background = if (viewType == FileViewType.GRID && isMaterial3Theme) {
                    CheckableItemBackground.create(4f, 12f, context)
                } else {
                    CheckableItemBackground.create(0f, 0f, context)
                }
            }
            thumbnailOutlineView?.apply {
                val context = context
                if (context.isMaterial3Theme) {
                    background = context.getDrawableCompat(
                        R.drawable.file_item_grid_thumbnail_outline_material3
                    )
                }
            }
            popupMenu = PopupMenu(menuButton.context, menuButton)
                .apply {
                    inflate(R.menu.file_item)
                    setForceShowIcon(true)
                }
            menuButton.setOnClickListener { popupMenu.show() }
        }
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        throw UnsupportedOperationException()
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int, payloads: List<Any>) {
        val file = getItem(position)
        val isDirectory = file.attributes.isDirectory
        val isEnabled = isFileSelectable(file) || isDirectory
        holder.itemLayout.isEnabled = isEnabled
        holder.menuButton.isEnabled = isEnabled
        val menu = holder.popupMenu.menu
        val path = file.path
        val hasPickOptions = pickOptions != null
        val isReadOnly = path.fileSystem.isReadOnly
        menu.findItem(R.id.action_cut).isVisible = !hasPickOptions && !isReadOnly
        menu.findItem(R.id.action_copy).isVisible = !hasPickOptions
        val checked = file in selectedFiles
        holder.itemLayout.isChecked = checked
        holder.nameText.apply {
            if (isSingleLineCompat) {
                val nameEllipsize = nameEllipsize
                ellipsize = nameEllipsize
                isSelected = nameEllipsize == TextUtils.TruncateAt.MARQUEE
            }
        }
        FontHelper.apply(holder.nameText)
        holder.descriptionText?.let { FontHelper.apply(it) }
        holder.pathText?.let {
            FontHelper.apply(it)
            it.setTextSizePercent(Settings.FILE_DETAILS_TEXT_SIZE.valueCompat)
        }
        holder.nameText.setTextSizePercent(Settings.FILE_NAME_TEXT_SIZE.valueCompat)
        holder.descriptionText?.setTextSizePercent(Settings.FILE_DETAILS_TEXT_SIZE.valueCompat)
        holder.cutBadgeImage.isVisible = path in cutPaths
        if (payloads.isNotEmpty()) {
            return
        }
        bindViewHolderAnimation(holder)
        holder.itemLayout.apply {
            setOnTouchListener { _, event ->
                if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                    touchCtrl = event.metaState and KeyEvent.META_CTRL_ON != 0
                    touchShift = event.metaState and KeyEvent.META_SHIFT_ON != 0
                    touchMouse = event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE
                    // Right click: the item menu at the cursor.
                    if (touchMouse && event.isButtonPressed(MotionEvent.BUTTON_SECONDARY) &&
                        pickOptions == null
                    ) {
                        showContextMenu(holder, event.x, event.y)
                        return@setOnTouchListener true
                    }
                }
                false
            }
            setOnClickListener {
                if (touchMouse && !touchCtrl && !touchShift) {
                    // Mouse: a click selects only this file, a double click opens it.
                    val now = SystemClock.uptimeMillis()
                    val isDoubleClick =
                        lastMouseClickPath == path && now - lastMouseClickTime < DOUBLE_CLICK_MS
                    lastMouseClickPath = path
                    lastMouseClickTime = now
                    if (isDoubleClick) {
                        lastMouseClickPath = null
                        listener.openFile(file)
                    } else if (pickOptions != null && selectedFiles.isEmpty()) {
                        listener.openFile(file)
                    } else if (isFileSelectable(file)) {
                        rangeAnchor = path
                        listener.clearSelectedFiles()
                        listener.selectFile(file, true)
                    }
                } else if (touchShift && pickOptions?.allowMultiple != false) {
                    selectRange(file)
                } else if (touchCtrl) {
                    selectFile(file)
                } else if (selectedFiles.isEmpty()) {
                    listener.openFile(file)
                } else {
                    selectFile(file)
                }
            }
            // Selects, also while already selecting (upstream opens the file then).
            setOnLongClickListener {
                selectFile(file)
                true
            }
        }
        holder.iconLayout.setOnClickListener { selectFile(file) }
        val iconRes = file.mimeType.iconRes
        // A rule of Settings > File associations can give the files its own icon.
        val customIcon = if (isDirectory) {
            null
        } else {
            // Without a rule, every file gets the owner's page icon with its extension (owner request 2026-12-20).
            FileAssociations.iconFor(holder.itemView.context, file.name)
                ?: ExtensionFileIconDrawable(
                    holder.itemView.context, ExtensionFileIconDrawable.extensionOf(file.name),
                    file.mimeType.icon
                )
        }
        holder.iconImage.apply {
            isVisible = true
            setIcon(customIcon, iconRes)
        }
        holder.directoryThumbnailImage?.isVisible = isDirectory
        holder.thumbnailOutlineView?.isVisible = !isDirectory
        val supportsThumbnail = file.supportsThumbnail
        val shouldLoadThumbnailIcon = supportsThumbnail && holder.thumbnailIconImage != null &&
            file.mimeType.isApk
        val attributes = file.attributes
        holder.thumbnailIconImage?.apply {
            dispose()
            isVisible = !isDirectory
            setIcon(customIcon, iconRes)
            if (shouldLoadThumbnailIcon) {
                load(path to attributes)
            }
        }
        holder.thumbnailImage.apply {
            dispose()
            setImageDrawable(null)
            val shouldLoadThumbnail = supportsThumbnail && !shouldLoadThumbnailIcon
            isVisible = shouldLoadThumbnail
            if (shouldLoadThumbnail) {
                load(path to attributes) {
                    listener { _, _ ->
                        val iconImage = holder.thumbnailIconImage ?: holder.iconImage
                        iconImage.isVisible = false
                    }
                }
            }
        }
        holder.appIconBadgeImage.apply {
            dispose()
            setImageDrawable(null)
            val appDirectoryPackageName = file.appDirectoryPackageName
            val hasAppIconBadge = appDirectoryPackageName != null
            isVisible = hasAppIconBadge
            if (hasAppIconBadge) {
                load(AppIconPackageName(appDirectoryPackageName!!))
            }
        }
        holder.badgeImage.apply {
            val badgeIconRes = if (file.attributesNoFollowLinks.isSymbolicLink) {
                if (file.isSymbolicLinkBroken) {
                    R.drawable.error_badge_icon_18dp
                } else {
                    R.drawable.symbolic_link_badge_icon_18dp
                }
            } else if (file.attributesNoFollowLinks.isEncrypted()) {
                R.drawable.encrypted_badge_icon_18dp
            } else {
                null
            }
            val hasBadge = badgeIconRes != null
            isVisible = hasBadge
            if (hasBadge) {
                setImageResource(badgeIconRes!!)
            } else {
                setImageDrawable(null)
            }
        }
        holder.nameText.text = file.name
        holder.descriptionText?.text = if (isDirectory) {
            val context = holder.descriptionText!!.context
            attributes.lastModifiedTime().toInstant().formatShort(context)
        } else {
            val context = holder.descriptionText!!.context
            val lastModificationTime = attributes.lastModifiedTime().toInstant()
                .formatShort(context)
            val size = attributes.fileSize.formatHumanReadable(context)
            val descriptionSeparator = context.getString(R.string.file_item_description_separator)
            listOf(lastModificationTime, size).joinToString(descriptionSeparator)
        }
        // A search result says where it is, and can take you there.
        val parentPath = path.parent
        holder.pathText?.text = if (isSearching) parentPath?.toUserFriendlyString() else null
        menu.findItem(R.id.action_open_parent_folder).isVisible = isSearching && parentPath != null
        val isArchivePath = path.isArchivePath
        menu.findItem(R.id.action_copy)
            .setTitle(if (isArchivePath) R.string.file_item_action_extract else R.string.copy)
            .setIcon(
                if (isArchivePath) {
                    R.drawable.extract_icon_control_normal_24dp
                } else {
                    R.drawable.copy_icon_control_normal_24dp
                }
            )
        menu.findItem(R.id.action_edit).isVisible = !hasPickOptions && !isArchivePath && TextEditor.isEditable(file)
        menu.findItem(R.id.action_delete).isVisible = !isReadOnly
        menu.findItem(R.id.action_rename).isVisible = !isReadOnly
        menu.findItem(R.id.action_extract).isVisible = file.isArchiveFile
        menu.findItem(R.id.action_archive).isVisible = !isArchivePath
        menu.findItem(R.id.action_generate_checksum).isVisible = !isReadOnly
        menu.findItem(R.id.action_add_bookmark).isVisible = isDirectory
        val menuClickListener = PopupMenu.OnMenuItemClickListener {
            when (it.itemId) {
                R.id.action_open_parent_folder -> {
                    listener.openParentFolder(file)
                    true
                }
                R.id.action_edit -> {
                    listener.editFile(file)
                    true
                }
                R.id.action_open_with -> {
                    listener.openFileWith(file)
                    true
                }
                R.id.action_cut -> {
                    listener.cutFile(file)
                    true
                }
                R.id.action_copy -> {
                    listener.copyFile(file)
                    true
                }
                R.id.action_delete -> {
                    listener.confirmDeleteFile(file)
                    true
                }
                R.id.action_rename -> {
                    listener.showRenameFileDialog(file)
                    true
                }
                R.id.action_extract -> {
                    listener.extractFile(file)
                    true
                }
                R.id.action_archive -> {
                    listener.showCreateArchiveDialog(file)
                    true
                }
                R.id.action_generate_checksum -> {
                    listener.showGenerateChecksumDialog(file)
                    true
                }
                R.id.action_share -> {
                    listener.shareFile(file)
                    true
                }
                R.id.action_copy_path -> {
                    listener.copyPath(file)
                    true
                }
                R.id.action_add_bookmark -> {
                    listener.addBookmark(file)
                    true
                }
                R.id.action_create_shortcut -> {
                    listener.createShortcut(file)
                    true
                }
                R.id.action_properties -> {
                    listener.showPropertiesDialog(file)
                    true
                }
                else -> false
            }
        }
        holder.popupMenu.setOnMenuItemClickListener(menuClickListener)
        holder.menuClickListener = menuClickListener
    }

    /** The item menu of a right click, as a popup at the cursor (the row's own one hangs off its dots). */
    private fun showContextMenu(holder: ViewHolder, x: Float, y: Float) {
        val row = holder.itemLayout
        val anchor = View(row.context)
        row.addView(anchor, ViewGroup.LayoutParams(1, 1))
        anchor.post {
            anchor.translationX = x - anchor.left
            anchor.translationY = y - anchor.top
            val popup = PopupMenu(row.context, anchor)
            popup.inflate(R.menu.file_item)
            popup.setForceShowIcon(true)
            val source = holder.popupMenu.menu
            for (index in 0 until popup.menu.size()) {
                val item = popup.menu.getItem(index)
                source.findItem(item.itemId)?.let {
                    item.isVisible = it.isVisible
                    item.isEnabled = it.isEnabled
                    item.title = it.title
                }
            }
            popup.setOnMenuItemClickListener(holder.menuClickListener)
            popup.setOnDismissListener { row.removeView(anchor) }
            popup.show()
        }
    }

    override fun getPopupText(view: View, position: Int): CharSequence {
        val file = getItem(position)
        return when (sortOptions.by) {
            FileSortOptions.By.NAME -> file.name.take(1).uppercase(Locale.getDefault())
            FileSortOptions.By.TYPE -> file.extension.uppercase(Locale.getDefault())
            FileSortOptions.By.SIZE -> file.attributes.fileSize.formatHumanReadable(view.context)
            FileSortOptions.By.LAST_MODIFIED ->
                file.attributes.lastModifiedTime().toInstant().formatShort(view.context)
        }
    }

    override val isAnimationEnabled: Boolean
        get() = Settings.FILE_LIST_ANIMATION.valueCompat

    companion object {
        private const val DOUBLE_CLICK_MS = 400L

        private val PAYLOAD_STATE_CHANGED = Any()

        private val CALLBACK = object : DiffUtil.ItemCallback<FileItem>() {
            override fun areItemsTheSame(oldItem: FileItem, newItem: FileItem): Boolean =
                oldItem.path == newItem.path

            override fun areContentsTheSame(oldItem: FileItem, newItem: FileItem): Boolean =
                oldItem == newItem
        }
    }

    class ViewHolder private constructor(
        root: View,
        val itemLayout: CheckableForegroundLinearLayout,
        val iconLayout: View,
        val iconImage: ImageView,
        val directoryThumbnailImage: ImageView?,
        val thumbnailOutlineView: View?,
        val thumbnailIconImage: ImageView?,
        val thumbnailImage: ImageView,
        val appIconBadgeImage: ImageView,
        val badgeImage: ImageView,
        val cutBadgeImage: ImageView,
        val nameText: TextView,
        val descriptionText: TextView?,
        val menuButton: ImageButton,
        val pathText: TextView? = null
    ) : RecyclerView.ViewHolder(root) {
        constructor(binding: FileItemListBinding) : this(
            binding.root,
            binding.itemLayout,
            binding.iconLayout,
            binding.iconImage,
            null,
            null,
            null,
            binding.thumbnailImage,
            binding.appIconBadgeImage,
            binding.badgeImage,
            binding.cutBadgeImage,
            binding.nameText,
            binding.descriptionText,
            binding.menuButton,
            binding.pathText
        )

        constructor(binding: FileItemGridBinding) : this(
            binding.root,
            binding.itemLayout,
            binding.iconLayout,
            binding.iconImage,
            binding.directoryThumbnailImage,
            binding.thumbnailOutlineView,
            binding.thumbnailIconImage,
            binding.thumbnailImage,
            binding.appIconBadgeImage,
            binding.badgeImage,
            binding.cutBadgeImage,
            binding.nameText,
            null,
            binding.menuButton
        )

        lateinit var popupMenu: PopupMenu
        var menuClickListener: PopupMenu.OnMenuItemClickListener? = null
    }

    interface Listener {
        fun clearSelectedFiles()
        fun selectFile(file: FileItem, selected: Boolean)
        fun selectFiles(files: FileItemSet, selected: Boolean)
        fun openFile(file: FileItem)
        fun openFileWith(file: FileItem)
        fun editFile(file: FileItem)
        fun openParentFolder(file: FileItem)
        fun cutFile(file: FileItem)
        fun copyFile(file: FileItem)
        fun confirmDeleteFile(file: FileItem)
        fun showRenameFileDialog(file: FileItem)
        fun extractFile(file: FileItem)
        fun showCreateArchiveDialog(file: FileItem)
        fun showGenerateChecksumDialog(file: FileItem)
        fun shareFile(file: FileItem)
        fun copyPath(file: FileItem)
        fun addBookmark(file: FileItem)
        fun createShortcut(file: FileItem)
        fun showPropertiesDialog(file: FileItem)
    }
}

private fun ImageView.setIcon(customIcon: Drawable?, @DrawableRes iconRes: Int) {
    if (customIcon != null) {
        scaleType = ImageView.ScaleType.FIT_CENTER
        setImageDrawable(customIcon)
    } else {
        scaleType = ImageView.ScaleType.CENTER_CROP
        setImageResource(iconRes)
    }
}
