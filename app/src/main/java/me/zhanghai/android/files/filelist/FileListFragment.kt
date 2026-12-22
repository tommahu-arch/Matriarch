/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.MotionEvent
import android.view.View
import android.widget.PopupMenu
import com.google.android.material.color.MaterialColors
import com.google.android.material.tabs.TabLayout
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.core.view.GravityCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePaddingRelative
import androidx.drawerlayout.widget.DrawerLayout
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import androidx.fragment.app.commitNow
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import java8.nio.file.Path
import java8.nio.file.Paths
import kotlin.math.roundToInt
import kotlinx.parcelize.Parcelize
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.app.clipboardManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.associations.FileAssociations
import me.zhanghai.android.files.associations.TextEditor
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.android.files.compat.checkSelfPermissionCompat
import me.zhanghai.android.files.compat.setGroupDividerEnabledCompat
import me.zhanghai.android.files.compat.setOptionalIconsVisibleCompat
import me.zhanghai.android.files.databinding.FileListFragmentAppBarIncludeBinding
import me.zhanghai.android.files.databinding.FileListFragmentBinding
import me.zhanghai.android.files.databinding.FileListPaneFragmentBinding
import me.zhanghai.android.files.databinding.SelectByExtensionDialogBinding
import me.zhanghai.android.files.databinding.FileListFragmentBottomBarIncludeBinding
import me.zhanghai.android.files.databinding.FileListFragmentContentIncludeBinding
import me.zhanghai.android.files.databinding.FileListFragmentIncludeBinding
import me.zhanghai.android.files.databinding.FileListFragmentSpeedDialIncludeBinding
import com.google.android.material.floatingactionbutton.FloatingActionButton
import me.zhanghai.android.files.ui.AddButtonStyle
import me.zhanghai.android.files.file.FileItem
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.asMimeTypeOrNull
import me.zhanghai.android.files.file.extension
import me.zhanghai.android.files.file.fileProviderUri
import me.zhanghai.android.files.file.isApk
import me.zhanghai.android.files.file.isImage
import me.zhanghai.android.files.filejob.FileJobService
import me.zhanghai.android.files.fileproperties.checksum.ChecksumFiles
import me.zhanghai.android.files.fileproperties.checksum.ChecksumInfo
import me.zhanghai.android.files.fileproperties.checksum.ChecksumVerifyDialogFragment
import me.zhanghai.android.files.filelist.FileSortOptions.By
import me.zhanghai.android.files.filelist.FileSortOptions.Order
import me.zhanghai.android.files.fileproperties.FilePropertiesDialogFragment
import me.zhanghai.android.files.navigation.BookmarkDirectories
import me.zhanghai.android.files.navigation.BookmarkDirectory
import me.zhanghai.android.files.navigation.NavigationFragment
import me.zhanghai.android.files.navigation.NavigationRootMapLiveData
import me.zhanghai.android.files.provider.archive.archiver.ArchiveCreateOptions
import me.zhanghai.android.files.provider.common.UserActionRequiredException
import me.zhanghai.android.files.provider.archive.createArchiveRootPath
import me.zhanghai.android.files.provider.archive.isArchivePath
import me.zhanghai.android.files.provider.linux.isLinuxPath
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.hotkeys.Hotkey
import me.zhanghai.android.files.terminal.Terminal
import me.zhanghai.android.files.undo.UndoJournal
import me.zhanghai.android.files.theme.custom.CustomColors
import me.zhanghai.android.files.ui.AppBarLayoutExpandHackListener
import me.zhanghai.android.files.ui.CoordinatorAppBarLayout
import me.zhanghai.android.files.navigation.ExitHelper
import me.zhanghai.android.files.ui.DrawerLayoutOnBackPressedCallback
import me.zhanghai.android.files.ui.FixQueryChangeSearchView
import me.zhanghai.android.files.ui.OverlayToolbarActionMode
import me.zhanghai.android.files.ui.PersistentBarLayout
import me.zhanghai.android.files.ui.PersistentBarLayoutToolbarActionMode
import me.zhanghai.android.files.ui.PersistentDrawerLayout
import me.zhanghai.android.files.ui.SplitLayout
import me.zhanghai.android.files.ui.ScrollingViewOnApplyWindowInsetsListener
import me.zhanghai.android.files.ui.ThemedFastScroller
import me.zhanghai.android.files.ui.ToolbarActionMode
import me.zhanghai.android.files.util.DebouncedRunnable
import me.zhanghai.android.files.util.Failure
import me.zhanghai.android.files.util.Loading
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.Stateful
import me.zhanghai.android.files.util.Success
import me.zhanghai.android.files.util.addOnBackPressedCallback
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.asFileName
import me.zhanghai.android.files.util.asFileNameOrNull
import me.zhanghai.android.files.util.checkSelfPermission
import me.zhanghai.android.files.util.copyText
import me.zhanghai.android.files.util.create
import me.zhanghai.android.files.util.createInstallPackageIntent
import me.zhanghai.android.files.util.createIntent
import me.zhanghai.android.files.util.createManageAppAllFilesAccessPermissionIntent
import me.zhanghai.android.files.util.createSendStreamIntent
import me.zhanghai.android.files.util.createViewIntent
import me.zhanghai.android.files.util.extraPath
import me.zhanghai.android.files.util.extraPathList
import me.zhanghai.android.files.util.fadeToVisibilityUnsafe
import me.zhanghai.android.files.util.getDimensionDp
import me.zhanghai.android.files.util.getQuantityString
import me.zhanghai.android.files.util.hasSw600Dp
import me.zhanghai.android.files.util.isOrientationLandscape
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.setOnEditorConfirmActionListener
import me.zhanghai.android.files.util.showToast
import me.zhanghai.android.files.util.startActivitySafe
import me.zhanghai.android.files.util.supportsExternalStorageManager
import me.zhanghai.android.files.util.takeIfNotEmpty
import me.zhanghai.android.files.util.valueCompat
import me.zhanghai.android.files.util.viewModels
import me.zhanghai.android.files.util.withChooser
import me.zhanghai.android.files.viewer.image.ImageViewerActivity

class FileListFragment : Fragment(), BreadcrumbLayout.Listener, FileListAdapter.Listener,
    ConfirmReplaceFileDialogFragment.Listener, OpenApkDialogFragment.Listener,
    ConfirmDeleteFilesDialogFragment.Listener, CreateArchiveDialogFragment.Listener,
    GenerateChecksumDialogFragment.Listener,
    RenameFileDialogFragment.Listener, CreateFileDialogFragment.Listener,
    CreateDirectoryDialogFragment.Listener, CreateFileOrFolderDialogFragment.Listener,
    NavigateToPathDialogFragment.Listener,
    NavigationFragment.Listener, ShowRequestAllFilesAccessRationaleDialogFragment.Listener,
    ShowRequestNotificationPermissionRationaleDialogFragment.Listener,
    ShowRequestNotificationPermissionInSettingsRationaleDialogFragment.Listener,
    ShowRequestStoragePermissionRationaleDialogFragment.Listener,
    ShowRequestStoragePermissionInSettingsRationaleDialogFragment.Listener {
    private val requestAllFilesAccessLauncher = registerForActivityResult(
        RequestAllFilesAccessContract(), this::onRequestAllFilesAccessResult
    )
    private val requestStoragePermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(), this::onRequestStoragePermissionResult
    )
    private val requestStoragePermissionInSettingsLauncher = registerForActivityResult(
        RequestPermissionInSettingsContract(android.Manifest.permission.WRITE_EXTERNAL_STORAGE),
        this::onRequestStoragePermissionInSettingsResult
    )
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(), this::onRequestNotificationPermissionResult
    )
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private val requestNotificationPermissionInSettingsLauncher = registerForActivityResult(
        RequestPermissionInSettingsContract(android.Manifest.permission.POST_NOTIFICATIONS),
        this::onRequestNotificationPermissionInSettingsResult
    )

    private var pendingTerminalPath: String? = null
    private val requestTermuxPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        val path = pendingTerminalPath
        pendingTerminalPath = null
        if (granted && path != null) {
            Terminal.open(path, requireContext())
        } else {
            showToast(R.string.file_list_open_in_terminal_permission_denied)
        }
    }

    private val args by args<Args>()
    private val argsPath by lazy { args.intent.extraPath }

    /** Whether this is the second pane of the split view, hosted by the first one. */
    private val isSecondary: Boolean
        get() = args.isSecondary

    private val rootFragment: FileListFragment
        get() = if (isSecondary) requireParentFragment() as FileListFragment else this

    private val viewModel by viewModels { { FileListViewModel() } }

    private lateinit var binding: Binding

    private lateinit var navigationFragment: NavigationFragment

    private lateinit var menuBinding: MenuBinding

    private lateinit var overlayActionMode: ToolbarActionMode

    private lateinit var bottomActionMode: ToolbarActionMode

    private lateinit var layoutManager: GridLayoutManager

    private lateinit var adapter: FileListAdapter

    private val debouncedSearchRunnable = DebouncedRunnable(Handler(Looper.getMainLooper()), 1000) {
        if (!isResumed || !viewModel.isSearchViewExpanded) {
            return@DebouncedRunnable
        }
        val query = viewModel.searchViewQuery
        if (query.isEmpty()) {
            return@DebouncedRunnable
        }
        viewModel.search(query)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // The second pane has no action bar of its own to put the menu in, so it uses its toolbar.
        setHasOptionsMenu(!isSecondary)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View =
        Binding.inflate(inflater, container, false, isSecondary)
            .also { binding = it }
            .root

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        super.onActivityCreated(savedInstanceState)

        val activity = requireActivity() as AppCompatActivity
        if (isSecondary) {
            setUpSecondaryToolbar()
        } else {
            if (savedInstanceState == null) {
                navigationFragment = NavigationFragment()
                childFragmentManager.commit { add(R.id.navigationFragment, navigationFragment) }
            } else {
                navigationFragment = childFragmentManager.findFragmentById(R.id.navigationFragment)
                    as NavigationFragment
            }
            navigationFragment.listener = PaneRouter()
            activity.setTitle(R.string.file_list_title)
            activity.setSupportActionBar(binding.toolbar)
        }
        binding.persistentBarLayout.onTouchStartedListener = {
            // The drawer acts on the pane used last, so touching it must not change that.
            if (!isInNavigationDrawer(it)) {
                markActive()
            }
        }
        overlayActionMode = OverlayToolbarActionMode(binding.overlayToolbar, binding.toolbar)
        bottomActionMode = PersistentBarLayoutToolbarActionMode(
            binding.persistentBarLayout, binding.bottomBarLayout, binding.bottomToolbar
        )
        val contentLayoutInitialPaddingBottom = binding.contentLayout.paddingBottom
        binding.appBarLayout.addOnOffsetChangedListener { _, verticalOffset ->
            binding.contentLayout.updatePaddingRelative(
                bottom = contentLayoutInitialPaddingBottom +
                    binding.appBarLayout.totalScrollRange + verticalOffset
            )
        }
        binding.appBarLayout.syncBackgroundColorTo(binding.overlayToolbar)
        CustomColors.get(CustomColors.Role.APP_BAR, CustomColors.isNight(requireContext()))
            ?.let { binding.appBarLayout.setCustomColor(it) }
        binding.breadcrumbLayout.setListener(this)
        setUpTabs()
        if (!(activity.hasSw600Dp && activity.isOrientationLandscape)) {
            binding.swipeRefreshLayout.setProgressViewEndTarget(
                true, binding.swipeRefreshLayout.progressViewEndOffset
            )
        }
        binding.swipeRefreshLayout.setOnRefreshListener { this.refresh() }
        layoutManager = GridLayoutManager(activity, 1)
        binding.recyclerView.layoutManager = layoutManager
        adapter = FileListAdapter(this)
        binding.recyclerView.adapter = adapter
        val gridLines = GridLinesDecoration()
        binding.recyclerView.addItemDecoration(gridLines)
        val updateGridLines = {
            if (gridLines.update(GridLines.current())) {
                binding.recyclerView.invalidateItemDecorations()
            }
        }
        Settings.GRID_ENABLED.observe(viewLifecycleOwner) { updateGridLines() }
        Settings.GRID_WIDTH.observe(viewLifecycleOwner) { updateGridLines() }
        Settings.GRID_STYLE.observe(viewLifecycleOwner) { updateGridLines() }
        Settings.GRID_COLOR_MODE.observe(viewLifecycleOwner) { updateGridLines() }
        Settings.GRID_COLOR.observe(viewLifecycleOwner) { updateGridLines() }
        val fastScroller = ThemedFastScroller.create(binding.recyclerView)
        binding.recyclerView.setOnApplyWindowInsetsListener(
            ScrollingViewOnApplyWindowInsetsListener(binding.recyclerView, fastScroller)
        )
        // The [+] button opens one dialog (folder or file).
        binding.addButton.setOnClickListener {
            // The dialog opens the keyboard, which makes the list shorter; the button stays put.
            AddButtonStyle.hold(binding.addButton)
            childFragmentManager.registerFragmentLifecycleCallbacks(
                object : androidx.fragment.app.FragmentManager.FragmentLifecycleCallbacks() {
                    override fun onFragmentDestroyed(
                        fm: androidx.fragment.app.FragmentManager,
                        f: Fragment
                    ) {
                        if (f is CreateFileOrFolderDialogFragment) {
                            fm.unregisterFragmentLifecycleCallbacks(this)
                            AddButtonStyle.release(binding.addButton)
                        }
                    }
                },
                false
            )
            CreateFileOrFolderDialogFragment.show(this@FileListFragment)
        }
        Settings.ADD_BUTTON_SHAPE.observe(viewLifecycleOwner) { AddButtonStyle.apply(binding.addButton) }
        Settings.ADD_BUTTON_SIZE.observe(viewLifecycleOwner) { AddButtonStyle.apply(binding.addButton) }
        Settings.ADD_BUTTON_POSITION.observe(viewLifecycleOwner) { AddButtonStyle.apply(binding.addButton) }

        val viewLifecycleOwner = viewLifecycleOwner
        UndoJournal.stateLiveData.observe(viewLifecycleOwner) { updateUndoItems() }
        // Registered first, so it only gets the back press when nothing else wants it: at the
        // top of the first pane, outside a picker, a back press asks before closing the app.
        addOnBackPressedCallback(
            object : OnBackPressedCallback(!isSecondary) {
                override fun handleOnBackPressed() {
                    ExitHelper.confirm(requireActivity())
                }
            }
                .also { callback ->
                    viewModel.pickOptionsLiveData.observe(viewLifecycleOwner) {
                        callback.isEnabled = it == null && !isSecondary
                    }
                }
        )
        addOnBackPressedCallback(
            object : OnBackPressedCallback(false) {
                override fun handleOnBackPressed() {
                    viewModel.navigateUp()
                }
            }
                .also { callback ->
                    // Only the pane that was used last goes up, when there are two.
                    val update = {
                        callback.isEnabled = viewModel.canNavigateUpBreadcrumb && isActivePane
                    }
                    viewModel.breadcrumbLiveData.observe(viewLifecycleOwner) { update() }
                    rootFragment.viewModel.secondaryPaneActiveLiveData.observe(
                        viewLifecycleOwner
                    ) { update() }
                }
        )
        addOnBackPressedCallback(overlayActionMode.onBackPressedCallback)
        binding.drawerLayout?.let {
            addOnBackPressedCallback(DrawerLayoutOnBackPressedCallback(it))
        }

        if (!viewModel.hasTrail) {
            var path = argsPath
            val intent = args.intent
            var pickOptions: PickOptions? = null
            when (val action = intent.action) {
                Intent.ACTION_GET_CONTENT, Intent.ACTION_OPEN_DOCUMENT,
                Intent.ACTION_CREATE_DOCUMENT -> {
                    val mode = if (action == Intent.ACTION_CREATE_DOCUMENT) {
                        PickOptions.Mode.CREATE_FILE
                    } else {
                        PickOptions.Mode.OPEN_FILE
                    }
                    val mimeType = intent.type?.asMimeTypeOrNull() ?: MimeType.ANY
                    val fileName = if (mode == PickOptions.Mode.CREATE_FILE) {
                        intent.getStringExtra(Intent.EXTRA_TITLE)?.asFileNameOrNull()?.value
                            ?: mimeType.extension?.let { "file.$it" } ?: "file"
                    } else {
                        null
                    }
                    val readOnly = action == Intent.ACTION_GET_CONTENT
                    val extraMimeTypes = if (mode == PickOptions.Mode.OPEN_FILE) {
                        intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)
                            ?.mapNotNull { it.asMimeTypeOrNull() }?.takeIfNotEmpty()
                    } else {
                        null
                    }
                    val mimeTypes = extraMimeTypes ?: listOf(mimeType)
                    val localOnly = intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false)
                    val allowMultiple = mode != PickOptions.Mode.CREATE_FILE &&
                        intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
                    pickOptions =
                        PickOptions(mode, fileName, readOnly, mimeTypes, localOnly, allowMultiple)
                }
                Intent.ACTION_OPEN_DOCUMENT_TREE -> {
                    val localOnly = intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false)
                    pickOptions = PickOptions(
                        PickOptions.Mode.OPEN_DIRECTORY, null, false, emptyList(), localOnly, false
                    )
                }
                ACTION_VIEW_DOWNLOADS ->
                    path = Paths.get(
                        Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS
                        ).path
                    )
                else ->
                    if (path != null) {
                        val mimeType = intent.type?.asMimeTypeOrNull()
                        if (mimeType != null && path.isArchiveFile(mimeType)) {
                            path = path.createArchiveRootPath()
                        }
                    }
            }
            if (path == null) {
                path = Settings.FILE_LIST_DEFAULT_DIRECTORY.valueCompat
            }
            viewModel.resetTo(path)
            if (pickOptions != null) {
                viewModel.pickOptions = pickOptions
            }
        }
        viewModel.currentPathLiveData.observe(viewLifecycleOwner) { onCurrentPathChanged(it) }
        viewModel.searchViewExpandedLiveData.observe(viewLifecycleOwner) {
            onSearchViewExpandedChanged(it)
        }
        viewModel.breadcrumbLiveData.observe(viewLifecycleOwner) {
            binding.breadcrumbLayout.setData(it)
        }
        viewModel.tabsLiveData.observe(viewLifecycleOwner) { onTabsChanged(it) }
        rootFragment.viewModel.secondaryPaneActiveLiveData.observe(viewLifecycleOwner) {
            updateActivePaneStyle()
        }
        // List only for the time being, whatever view type was saved.
        viewModel.viewTypeLiveData.observe(viewLifecycleOwner) { onViewTypeChanged(FileViewType.LIST) }
        // Live data only calls observeForever() on its sources when it is active, so we have to
        // make view type live data active first (so that it can load its initial value) before we
        // register another observer that needs to get the view type.
        if (binding.persistentDrawerLayout != null) {
            Settings.FILE_LIST_PERSISTENT_DRAWER_OPEN.observe(viewLifecycleOwner) {
                onPersistentDrawerOpenChanged(it)
            }
        }
        viewModel.sortOptionsLiveData.observe(viewLifecycleOwner) { onSortOptionsChanged(it) }
        viewModel.viewSortPathSpecificLiveData.observe(viewLifecycleOwner) {
            onViewSortPathSpecificChanged(it)
        }
        viewModel.pickOptionsLiveData.observe(viewLifecycleOwner) { onPickOptionsChanged(it) }
        viewModel.selectedFilesLiveData.observe(viewLifecycleOwner) { onSelectedFilesChanged(it) }
        viewModel.pasteStateLiveData.observe(viewLifecycleOwner) { onPasteStateChanged(it) }
        Settings.FILE_NAME_ELLIPSIZE.observe(viewLifecycleOwner) { onFileNameEllipsizeChanged(it) }
        Settings.DATE_FORMAT.observe(viewLifecycleOwner) { adapter.refreshDescriptions() }
        Settings.DATE_UPPERCASE.observe(viewLifecycleOwner) { adapter.refreshDescriptions() }
        Settings.FILE_NAME_TEXT_SIZE.observe(viewLifecycleOwner) { adapter.refreshDescriptions() }
        Settings.FILE_DETAILS_TEXT_SIZE.observe(viewLifecycleOwner) {
            adapter.refreshDescriptions()
        }
        viewModel.fileListLiveData.observe(viewLifecycleOwner) { onFileListChanged(it) }
        Settings.FILE_LIST_SHOW_HIDDEN_FILES.observe(viewLifecycleOwner) {
            onShowHiddenFilesChanged(it)
        }
        if (!isSecondary) {
            updateSplitLayout()
        }
    }

    private fun setUpSecondaryToolbar() {
        val toolbar = binding.toolbar
        toolbar.setTitle(R.string.file_list_title)
        // Opens the same drawer as the first pane's burger, for this pane. The split view is closed
        // from the divider's long-press menu or the breadcrumb menu.
        toolbar.setNavigationIcon(R.drawable.menu_icon_control_normal_24dp)
        toolbar.setNavigationContentDescription(R.string.file_list_open_drawer_split_pane)
        toolbar.setNavigationOnClickListener {
            markActive()
            rootFragment.toggleNavigationDrawer()
        }
        toolbar.setOnMenuItemClickListener {
            markActive()
            onOptionsItemSelected(it)
        }
        onCreateOptionsMenu(toolbar.menu, requireActivity().menuInflater)
    }

    private val hasSecondaryPane: Boolean
        get() = childFragmentManager.findFragmentById(R.id.splitPaneContainer) != null

    /** Whether the drawer and the back button act on this pane. */
    private val isActivePane: Boolean
        get() {
            val root = rootFragment
            return !root.hasSecondaryPane || root.viewModel.isSecondaryPaneActive == isSecondary
        }

    private fun isInNavigationDrawer(event: MotionEvent): Boolean {
        // Only the permanent drawer of wide landscape screens is inside the pane.
        val drawer = binding.root.findViewById<View>(R.id.navigationFragment) ?: return false
        val bounds = Rect()
        return drawer.getGlobalVisibleRect(bounds) &&
            bounds.contains(event.rawX.toInt(), event.rawY.toInt())
    }

    private fun markActive() {
        val root = rootFragment
        if (root.hasSecondaryPane && root.viewModel.isSecondaryPaneActive != isSecondary) {
            root.viewModel.isSecondaryPaneActive = isSecondary
        }
    }

    private fun switchSplitView(initialPath: Path? = null) {
        if (isSecondary) {
            rootFragment.switchSplitView()
            return
        }
        val pane = childFragmentManager.findFragmentById(R.id.splitPaneContainer)
        if (pane != null) {
            childFragmentManager.commitNow { remove(pane) }
            viewModel.isSecondaryPaneActive = false
        } else {
            // A picker returns its result from this one pane.
            if (viewModel.pickOptions != null) {
                return
            }
            val newPane = FileListFragment().putArgs(
                Args(FileListActivity.createViewIntent(initialPath ?: viewModel.currentPath), true)
            )
            childFragmentManager.commitNow { add(R.id.splitPaneContainer, newPane) }
            viewModel.isSecondaryPaneActive = true
        }
        updateSplitLayout()
    }

    private fun updateSplitLayout() {
        // Side by side in landscape, one above the other in portrait.
        binding.splitLayout?.apply {
            update(hasSecondaryPane, requireContext().isOrientationLandscape)
            onDividerLongPress = { showSplitMenu(it) }
        }
    }

    private fun showSplitMenu(anchor: View) {
        val sideBySide = requireContext().isOrientationLandscape
        val popupMenu = androidx.appcompat.widget.PopupMenu(requireContext(), anchor)
        popupMenu.menu.add(0, CLOSE_SPLIT_ID, 0, R.string.file_list_close_split_view)
            .setIcon(R.drawable.close_icon_control_normal_24dp)
        popupMenu.menu.add(0, SWAP_PANES_ID, 1, R.string.file_list_swap_panes)
            .setIcon(
                if (sideBySide) {
                    R.drawable.split_swap_horizontal_icon_control_normal_24dp
                } else {
                    R.drawable.split_swap_vertical_icon_control_normal_24dp
                }
            )
        popupMenu.menu.add(0, EQUAL_SIZE_ID, 2, R.string.file_list_equal_size)
            .setIcon(
                if (sideBySide) {
                    R.drawable.split_equal_horizontal_icon_control_normal_24dp
                } else {
                    R.drawable.split_equal_vertical_icon_control_normal_24dp
                }
            )
        popupMenu.setForceShowIcon(true)
        popupMenu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                CLOSE_SPLIT_ID -> switchSplitView()
                SWAP_PANES_ID -> swapPanes()
                EQUAL_SIZE_ID -> binding.splitLayout?.resetShare()
            }
            true
        }
        popupMenu.show()
    }

    private fun swapPanes() {
        val other = childFragmentManager.findFragmentById(R.id.splitPaneContainer)
            as? FileListFragment ?: return
        for (pane in listOf(this, other)) {
            pane.collapseSearchView()
            pane.viewModel.clearSelectedFiles()
            pane.viewModel.saveScrollState(pane.layoutManager.onSaveInstanceState())
        }
        viewModel.swapTabsWith(other.viewModel)
    }

    private fun updateActivePaneStyle() {
        val highlight = isActivePane && rootFragment.hasSecondaryPane
        val attr = if (highlight) {
            androidx.appcompat.R.attr.colorPrimary
        } else {
            com.google.android.material.R.attr.colorOutline
        }
        binding.tabLayout.setSelectedTabIndicatorColor(
            MaterialColors.getColor(binding.tabLayout, attr)
        )
    }

    private var isUpdatingTabs = false

    private fun setUpTabs() {
        binding.tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                if (isUpdatingTabs) {
                    return
                }
                markActive()
                collapseSearchView()
                viewModel.clearSelectedFiles()
                viewModel.selectTab(tab.position, layoutManager.onSaveInstanceState())
            }

            override fun onTabUnselected(tab: TabLayout.Tab) {}

            // Tapping the current tab offers to close it.
            override fun onTabReselected(tab: TabLayout.Tab) {
                markActive()
                showTabMenu(tab.view, tab.position)
            }
        })
        binding.addTabButton.setOnClickListener {
            markActive()
            collapseSearchView()
            viewModel.clearSelectedFiles()
            viewModel.addTab(viewModel.currentPath, layoutManager.onSaveInstanceState())
        }
    }

    private fun onTabsChanged(data: FileListViewModel.TabsData) {
        isUpdatingTabs = true
        val tabLayout = binding.tabLayout
        while (tabLayout.tabCount > data.paths.size) {
            tabLayout.removeTabAt(tabLayout.tabCount - 1)
        }
        for ((index, path) in data.paths.withIndex()) {
            val tab = if (index < tabLayout.tabCount) {
                tabLayout.getTabAt(index)!!
            } else {
                tabLayout.newTab().also { tabLayout.addTab(it, false) }
            }
            val name = getTabName(path)
            if (tab.text != name) {
                tab.text = name
            }
            tab.view.setOnLongClickListener {
                showTabMenu(tab.view, index)
                true
            }
        }
        val selectedTab = tabLayout.getTabAt(data.selectedIndex)
        if (selectedTab != null && !selectedTab.isSelected) {
            selectedTab.select()
        }
        isUpdatingTabs = false
    }

    private fun getTabName(path: Path): String =
        NavigationRootMapLiveData.value?.get(path)?.getName(requireContext()) ?: path.name

    private fun showTabMenu(anchor: View, index: Int) {
        val popupMenu = PopupMenu(requireContext(), anchor)
        popupMenu.menu.add(0, CLOSE_TAB_ID, 0, R.string.file_list_close_tab)
        popupMenu.menu.add(0, CLOSE_OTHER_TABS_ID, 1, R.string.file_list_close_other_tabs)
        popupMenu.setOnMenuItemClickListener { item ->
            collapseSearchView()
            viewModel.clearSelectedFiles()
            when (item.itemId) {
                CLOSE_TAB_ID -> viewModel.closeTab(index)
                CLOSE_OTHER_TABS_ID -> viewModel.closeOtherTabs(index)
            }
            true
        }
        popupMenu.show()
    }

    /**
     * Sends what the navigation drawer does to the pane that was used last, and keeps the drawer
     * itself with the first pane.
     */
    private inner class PaneRouter : NavigationFragment.Listener {
        private val target: FileListFragment
            get() {
                val secondary = if (viewModel.isSecondaryPaneActive) {
                    childFragmentManager.findFragmentById(R.id.splitPaneContainer)
                        as? FileListFragment
                } else {
                    null
                }
                return secondary ?: this@FileListFragment
            }

        override val currentPath: Path
            get() = target.currentPath

        override fun navigateTo(path: Path) {
            target.navigateTo(path)
        }

        override fun navigateToRoot(path: Path) {
            target.navigateToRoot(path)
        }

        override fun navigateToDefaultRoot() {
            target.navigateToDefaultRoot()
        }

        override fun observeCurrentPath(owner: LifecycleOwner, observer: (Path) -> Unit) {
            // The second pane pokes the active flag when its path changes.
            viewModel.currentPathLiveData.observe(owner) { observer(currentPath) }
            viewModel.secondaryPaneActiveLiveData.observe(owner) { observer(currentPath) }
        }

        override fun closeNavigationDrawer() {
            this@FileListFragment.closeNavigationDrawer()
        }

        override val isSplitView: Boolean
            get() = hasSecondaryPane

        override fun toggleSplitView() {
            switchSplitView()
        }
    }

    override fun onResume() {
        super.onResume()

        if (isSecondary) {
            return
        }
        if (!viewModel.isNotificationPermissionRequested) {
            ensureStorageAccess()
        }
        if (!viewModel.isStorageAccessRequested) {
            ensureNotificationPermission()
        }
    }

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)

        menu.setOptionalIconsVisibleCompat()
        menuBinding = MenuBinding.inflate(menu, inflater)
        menuBinding.viewSortItem.subMenu!!.setGroupDividerEnabledCompat(true)
        updateUndoItems()
        setUpSearchView()
    }

    private fun updateUndoItems() {
        if (!this::menuBinding.isInitialized) {
            return
        }
        val state = UndoJournal.stateLiveData.value ?: return
        menuBinding.menu.findItem(R.id.action_undo)?.isEnabled = state.canUndo
        menuBinding.menu.findItem(R.id.action_redo)?.isEnabled = state.canRedo
    }

    private fun setUpSearchView() {
        val searchView = menuBinding.searchItem.actionView as FixQueryChangeSearchView
        // MenuItem.OnActionExpandListener.onMenuItemActionExpand() is called before SearchView
        // resets the query.
        searchView.setOnSearchClickListener {
            viewModel.isSearchViewExpanded = true
            searchView.setQuery(viewModel.searchViewQuery, false)
            debouncedSearchRunnable()
        }
        // SearchView.OnCloseListener.onClose() is not always called.
        menuBinding.searchItem.setOnActionExpandListener(object : MenuItem.OnActionExpandListener {
            override fun onMenuItemActionExpand(item: MenuItem): Boolean = true

            override fun onMenuItemActionCollapse(item: MenuItem): Boolean {
                viewModel.isSearchViewExpanded = false
                viewModel.stopSearching()
                return true
            }
        })
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String): Boolean {
                debouncedSearchRunnable.cancel()
                viewModel.search(query)
                return true
            }

            override fun onQueryTextChange(query: String): Boolean {
                if (searchView.shouldIgnoreQueryChange) {
                    return false
                }
                viewModel.searchViewQuery = query
                debouncedSearchRunnable()
                return false
            }
        })
        if (viewModel.isSearchViewExpanded) {
            menuBinding.searchItem.expandActionView()
        }
    }

    private fun collapseSearchView() {
        if (this::menuBinding.isInitialized && menuBinding.searchItem.isActionViewExpanded) {
            menuBinding.searchItem.collapseActionView()
        }
    }

    override fun onPrepareOptionsMenu(menu: Menu) {
        super.onPrepareOptionsMenu(menu)

        updateViewSortMenuItems()
        updateSelectAllMenuItem()
        updateShowHiddenFilesMenuItem()
    }

    private fun toggleNavigationDrawer() {
        binding.drawerLayout?.openDrawer(GravityCompat.START)
        if (binding.persistentDrawerLayout != null) {
            Settings.FILE_LIST_PERSISTENT_DRAWER_OPEN.putValue(
                !Settings.FILE_LIST_PERSISTENT_DRAWER_OPEN.valueCompat
            )
        }
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                toggleNavigationDrawer()
                true
            }
            R.id.action_sort_name_asc -> {
                viewModel.setSortByAndOrder(By.NAME, Order.ASCENDING)
                true
            }
            R.id.action_sort_name_desc -> {
                viewModel.setSortByAndOrder(By.NAME, Order.DESCENDING)
                true
            }
            R.id.action_sort_size_asc -> {
                viewModel.setSortByAndOrder(By.SIZE, Order.ASCENDING)
                true
            }
            R.id.action_sort_size_desc -> {
                viewModel.setSortByAndOrder(By.SIZE, Order.DESCENDING)
                true
            }
            R.id.action_sort_last_modified_asc -> {
                viewModel.setSortByAndOrder(By.LAST_MODIFIED, Order.ASCENDING)
                true
            }
            R.id.action_sort_last_modified_desc -> {
                viewModel.setSortByAndOrder(By.LAST_MODIFIED, Order.DESCENDING)
                true
            }
            R.id.action_sort_type_asc -> {
                viewModel.setSortByAndOrder(By.TYPE, Order.ASCENDING)
                true
            }
            R.id.action_sort_type_desc -> {
                viewModel.setSortByAndOrder(By.TYPE, Order.DESCENDING)
                true
            }
            R.id.action_sort_directories_first -> {
                viewModel.setSortDirectoriesFirst(!menuBinding.sortDirectoriesFirstItem.isChecked)
                true
            }
            R.id.action_view_sort_path_specific -> {
                viewModel.isViewSortPathSpecific = !menuBinding.viewSortPathSpecificItem.isChecked
                true
            }
            R.id.action_new_task -> {
                newTask()
                true
            }
            R.id.action_navigate_to -> {
                showNavigateToPathDialog()
                true
            }
            R.id.action_refresh -> {
                refresh()
                true
            }
            R.id.action_undo -> {
                UndoJournal.undo(requireContext())
                true
            }
            R.id.action_redo -> {
                UndoJournal.redo(requireContext())
                true
            }
            R.id.action_select_all -> {
                selectAllFiles()
                true
            }
            R.id.action_show_hidden_files -> {
                setShowHiddenFiles(!menuBinding.showHiddenFilesItem.isChecked)
                true
            }
            R.id.action_sort_show_hidden_files -> {
                setShowHiddenFiles(!menuBinding.sortShowHiddenFilesItem.isChecked)
                true
            }
            R.id.action_share -> {
                share()
                true
            }
            R.id.action_copy_path -> {
                copyPath()
                true
            }
            R.id.action_open_in_terminal -> {
                openInTerminal()
                true
            }
            R.id.action_add_bookmark -> {
                addBookmark()
                true
            }
            R.id.action_create_shortcut -> {
                createShortcut()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    /** Runs a keyboard shortcut on the pane that was used last. */
    fun onHotkey(hotkey: Hotkey): Boolean {
        val root = rootFragment
        val pane = if (root.hasSecondaryPane && root.viewModel.isSecondaryPaneActive) {
            root.childFragmentManager.findFragmentById(R.id.splitPaneContainer) as? FileListFragment
                ?: root
        } else {
            root
        }
        return pane.performHotkey(hotkey)
    }

    private fun performHotkey(hotkey: Hotkey): Boolean {
        if (!isResumed || !this::menuBinding.isInitialized) {
            return false
        }
        val picking = viewModel.pickOptions != null
        val selected = viewModel.selectedFiles
        val currentReadOnly = viewModel.currentPath.fileSystem.isReadOnly
        val selectedReadOnly = selected.any { it.path.fileSystem.isReadOnly }
        when (hotkey) {
            Hotkey.BACK, Hotkey.FORWARD -> {
                markActive()
                collapseSearchView()
                viewModel.clearSelectedFiles()
                val state = layoutManager.onSaveInstanceState()!!
                if (hotkey == Hotkey.BACK) {
                    viewModel.navigateBack(state)
                } else {
                    viewModel.navigateForward(state)
                }
            }
            Hotkey.NAVIGATE_UP -> {
                markActive()
                collapseSearchView()
                viewModel.navigateUp()
            }
            Hotkey.GO_TO_PATH -> showNavigateToPathDialog()
            Hotkey.NEW_TAB -> {
                if (picking) return false
                binding.addTabButton.performClick()
            }
            Hotkey.CLOSE_TAB -> {
                if (picking) return false
                markActive()
                collapseSearchView()
                viewModel.clearSelectedFiles()
                viewModel.closeCurrentTab()
            }
            Hotkey.EXIT -> ExitHelper.confirm(requireActivity())
            Hotkey.CANCEL -> {
                val searching = menuBinding.searchItem.isActionViewExpanded
                if (searching) {
                    collapseSearchView()
                } else if (selected.isNotEmpty() && !picking) {
                    viewModel.clearSelectedFiles()
                } else {
                    return false
                }
            }
            Hotkey.INVERT_SELECTION -> {
                if (picking && viewModel.pickOptions?.allowMultiple != true) return false
                invertSelection()
            }
            Hotkey.SEARCH -> menuBinding.searchItem.expandActionView()
            Hotkey.REFRESH -> refresh()
            Hotkey.SHOW_HIDDEN ->
                setShowHiddenFiles(!Settings.FILE_LIST_SHOW_HIDDEN_FILES.valueCompat)
            Hotkey.NEW_FOLDER -> {
                if (picking || currentReadOnly) return false
                showCreateDirectoryDialog()
            }
            Hotkey.UNDO -> {
                if (picking) return false
                if (!UndoJournal.undo(requireContext())) showToast(R.string.undo_nothing)
            }
            Hotkey.REDO -> {
                if (picking) return false
                if (!UndoJournal.redo(requireContext())) showToast(R.string.redo_nothing)
            }
            Hotkey.SELECT_ALL -> selectAllFiles()
            Hotkey.CUT -> {
                if (picking || selected.isEmpty() || selectedReadOnly) return false
                cutFiles(selected)
            }
            Hotkey.COPY -> {
                if (picking || selected.isEmpty()) return false
                copyFiles(selected)
            }
            Hotkey.PASTE -> {
                if (picking || viewModel.pasteState.files.isEmpty() || currentReadOnly) {
                    return false
                }
                pasteFiles(currentPath)
            }
            Hotkey.RENAME -> {
                if (picking || selected.size != 1 || selectedReadOnly) return false
                showRenameFileDialog(selected.single())
            }
            Hotkey.PROPERTIES -> {
                if (selected.size != 1) return false
                showPropertiesDialog(selected.single())
            }
            Hotkey.DELETE, Hotkey.DELETE_PERMANENT -> {
                if (picking || selected.isEmpty() || selectedReadOnly) return false
                ConfirmDeleteFilesDialogFragment.show(
                    selected, this, hotkey == Hotkey.DELETE_PERMANENT
                )
            }
        }
        return true
    }

    fun onKeyShortcut(keyCode: Int, event: KeyEvent): Boolean {
        if (bottomActionMode.isActive) {
            val menu = bottomActionMode.menu
            menu.setQwertyMode(
                KeyCharacterMap.load(event.deviceId).keyboardType != KeyCharacterMap.NUMERIC
            )
            if (menu.performShortcut(keyCode, event, 0)) {
                return true
            }
        }
        if (overlayActionMode.isActive) {
            val menu = overlayActionMode.menu
            menu.setQwertyMode(
                KeyCharacterMap.load(event.deviceId).keyboardType != KeyCharacterMap.NUMERIC
            )
            if (menu.performShortcut(keyCode, event, 0)) {
                return true
            }
        }
        return false
    }

    private fun onPersistentDrawerOpenChanged(open: Boolean) {
        binding.persistentDrawerLayout?.let {
            if (open) {
                it.openDrawer(GravityCompat.START)
            } else {
                it.closeDrawer(GravityCompat.START)
            }
        }
        updateSpanCount()
    }

    private fun onCurrentPathChanged(path: Path) {
        if (isSecondary) {
            // Lets the drawer refresh which item it shows as checked.
            val root = rootFragment
            root.viewModel.isSecondaryPaneActive = root.viewModel.isSecondaryPaneActive
        }
        updateOverlayToolbar()
        updateBottomToolbar()
    }

    private fun onSearchViewExpandedChanged(expanded: Boolean) {
        updateViewSortMenuItems()
    }

    private fun onFileListChanged(stateful: Stateful<List<FileItem>>) {
        val files = stateful.value
        val isSearching = viewModel.searchState.isSearching
        when {
            stateful is Failure -> binding.toolbar.setSubtitle(R.string.error)
            stateful is Loading && !isSearching -> binding.toolbar.setSubtitle(R.string.loading)
            else -> binding.toolbar.subtitle = getSubtitle(files!!)
        }
        val hasFiles = !files.isNullOrEmpty()
        binding.swipeRefreshLayout.isRefreshing = stateful is Loading && (hasFiles || isSearching)
        binding.progress.fadeToVisibilityUnsafe(stateful is Loading && !(hasFiles || isSearching))
        binding.errorText.fadeToVisibilityUnsafe(stateful is Failure && !hasFiles)
        val throwable = (stateful as? Failure)?.throwable
        if (throwable != null) {
            throwable.printStackTrace()
            // Matriarch: an archive that needs a password asks for it here, then loads again.
            if (!hasFiles && promptForArchivePassword(throwable)) {
                return
            }
            val error = throwable.toString()
            if (hasFiles) {
                showToast(error)
            } else {
                binding.errorText.text = error
            }
        }
        binding.emptyView.fadeToVisibilityUnsafe(stateful is Success && !hasFiles)
        if (files != null) {
            updateAdapterFileList()
        } else {
            // This resets animation as well.
            adapter.clear()
        }
        if (stateful is Success) {
            viewModel.pendingState?.let { layoutManager.onRestoreInstanceState(it) }
        }
    }

    private var passwordPromptedFor: Throwable? = null

    private fun promptForArchivePassword(throwable: Throwable): Boolean {
        var exception: Throwable? = throwable
        while (exception != null && exception !is UserActionRequiredException) {
            exception = exception.cause
        }
        if (exception == null || passwordPromptedFor === throwable) {
            return false
        }
        passwordPromptedFor = throwable
        val action = exception.getUserAction(
            object : kotlin.coroutines.Continuation<Boolean> {
                override val context = kotlin.coroutines.EmptyCoroutineContext

                override fun resumeWith(result: Result<Boolean>) {
                    if (result.getOrNull() == true) {
                        viewLifecycleOwner.lifecycleScope.launch { viewModel.reload() }
                    }
                }
            },
            requireContext()
        )
        startActivity(action.intent)
        return true
    }

    private fun getSubtitle(files: List<FileItem>): String {
        val directoryCount = files.count { it.attributes.isDirectory }
        val fileCount = files.size - directoryCount
        val directoryCountText = if (directoryCount > 0) {
            getQuantityString(
                R.plurals.file_list_subtitle_directory_count_format, directoryCount, directoryCount
            )
        } else {
            null
        }
        val fileCountText = if (fileCount > 0) {
            getQuantityString(
                R.plurals.file_list_subtitle_file_count_format, fileCount, fileCount
            )
        } else {
            null
        }
        return when {
            !directoryCountText.isNullOrEmpty() && !fileCountText.isNullOrEmpty() ->
                (directoryCountText + getString(R.string.file_list_subtitle_separator)
                    + fileCountText)
            !directoryCountText.isNullOrEmpty() -> directoryCountText
            !fileCountText.isNullOrEmpty() -> fileCountText
            else -> getString(R.string.empty)
        }
    }

    private fun onViewTypeChanged(viewType: FileViewType) {
        updateSpanCount()
        adapter.viewType = viewType
        updateViewSortMenuItems()
    }

    private fun updateSpanCount() {
        layoutManager.spanCount = when (FileViewType.LIST) {
            FileViewType.LIST -> 1
            FileViewType.GRID -> {
                var widthDp = resources.configuration.screenWidthDp
                val persistentDrawerLayout = binding.persistentDrawerLayout
                if (persistentDrawerLayout != null &&
                    persistentDrawerLayout.isDrawerOpen(GravityCompat.START)) {
                    widthDp -= getDimensionDp(R.dimen.navigation_max_width).roundToInt()
                }
                (widthDp / 180).coerceAtLeast(2)
            }
        }
    }

    private fun onSortOptionsChanged(sortOptions: FileSortOptions) {
        adapter.sortOptions = sortOptions
        updateViewSortMenuItems()
    }

    private fun onViewSortPathSpecificChanged(pathSpecific: Boolean) {
        updateViewSortMenuItems()
    }

    private fun updateViewSortMenuItems() {
        if (!this::menuBinding.isInitialized) {
            return
        }
        val searchViewExpanded = viewModel.isSearchViewExpanded
        menuBinding.viewSortItem.isVisible = !searchViewExpanded
        if (searchViewExpanded) {
            return
        }
        // The second pane has its menu before the values load; each one updates the items again.
        if (viewModel.viewTypeLiveData.value == null ||
            viewModel.sortOptionsLiveData.value == null ||
            viewModel.viewSortPathSpecificLiveData.value == null) {
            return
        }
        val sortOptions = viewModel.sortOptions
        val ascending = sortOptions.order == Order.ASCENDING
        val checkedSortItem = when (sortOptions.by) {
            By.NAME -> if (ascending) menuBinding.sortNameAscItem else menuBinding.sortNameDescItem
            By.TYPE -> if (ascending) menuBinding.sortTypeAscItem else menuBinding.sortTypeDescItem
            By.SIZE -> if (ascending) menuBinding.sortSizeAscItem else menuBinding.sortSizeDescItem
            By.LAST_MODIFIED ->
                if (ascending) menuBinding.sortLastModifiedAscItem else menuBinding.sortLastModifiedDescItem
        }
        checkedSortItem.isChecked = true
        menuBinding.sortDirectoriesFirstItem.isChecked = sortOptions.isDirectoriesFirst
        menuBinding.viewSortPathSpecificItem.isChecked = viewModel.isViewSortPathSpecific
    }

    private fun showNavigateToPathDialog() {
        NavigateToPathDialogFragment.show(currentPath, this)
    }

    private fun newTask() {
        openInNewTask(currentPath)
    }

    private fun refresh() {
        viewModel.reload()
    }

    private fun setShowHiddenFiles(showHiddenFiles: Boolean) {
        Settings.FILE_LIST_SHOW_HIDDEN_FILES.putValue(showHiddenFiles)
    }

    private fun onShowHiddenFilesChanged(showHiddenFiles: Boolean) {
        updateAdapterFileList()
        updateShowHiddenFilesMenuItem()
    }

    private fun updateAdapterFileList() {
        var files = viewModel.fileListStateful.value ?: return
        if (!Settings.FILE_LIST_SHOW_HIDDEN_FILES.valueCompat) {
            files = files.filterNot { it.isHidden }
        }
        adapter.replaceListAndIsSearching(files, viewModel.searchState.isSearching)
    }

    private fun updateShowHiddenFilesMenuItem() {
        if (!this::menuBinding.isInitialized) {
            return
        }
        val showHiddenFiles = Settings.FILE_LIST_SHOW_HIDDEN_FILES.valueCompat
        menuBinding.showHiddenFilesItem.isChecked = showHiddenFiles
        menuBinding.sortShowHiddenFilesItem.isChecked = showHiddenFiles
    }

    private fun share() {
        shareFile(currentPath, MimeType.DIRECTORY)
    }

    private fun copyPath() {
        copyPath(currentPath)
    }

    private fun openInTerminal() {
        val path = currentPath
        if (path.isLinuxPath) {
            val filePath = path.toFile().path
            if (Terminal.isTermuxInstalled() && !Terminal.hasTermuxPermission(requireContext())) {
                pendingTerminalPath = filePath
                requestTermuxPermissionLauncher.launch(Terminal.TERMUX_RUN_COMMAND_PERMISSION)
            } else {
                Terminal.open(filePath, requireContext())
            }
        } else {
            showToast(R.string.file_list_open_in_terminal_local_only)
        }
    }

    override fun navigateTo(path: Path) {
        markActive()
        collapseSearchView()
        val state = layoutManager.onSaveInstanceState()!!
        viewModel.navigateTo(state!!, path)
    }

    override fun copyPath(path: Path) {
        clipboardManager.copyText(path.toUserFriendlyString(), requireContext())
    }

    override fun openInNewTab(path: Path) {
        markActive()
        collapseSearchView()
        viewModel.clearSelectedFiles()
        viewModel.addTab(path, layoutManager.onSaveInstanceState())
    }

    // Opens the split view if needed, with the folder as the only tab of the new pane; otherwise adds
    // a tab to the pane that is not this one.
    override fun openInNewSplitTab(path: Path) {
        val root = rootFragment
        if (root.viewModel.pickOptions != null) {
            return
        }
        if (!root.hasSecondaryPane) {
            root.switchSplitView(path)
            return
        }
        val target = if (isSecondary) {
            root
        } else {
            root.childFragmentManager.findFragmentById(R.id.splitPaneContainer) as? FileListFragment
                ?: return
        }
        target.collapseSearchView()
        target.viewModel.clearSelectedFiles()
        target.viewModel.addTab(path, target.layoutManager.onSaveInstanceState())
        root.viewModel.isSecondaryPaneActive = target.isSecondary
    }

    private fun openInNewTask(path: Path) {
        val intent = FileListActivity.createViewIntent(path)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_DOCUMENT or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        startActivitySafe(intent)
    }

    private fun onPickOptionsChanged(pickOptions: PickOptions?) {
        val title = if (pickOptions == null) {
            getString(R.string.file_list_title)
        } else {
            val count = if (pickOptions.allowMultiple) Int.MAX_VALUE else 1
            when (pickOptions.mode) {
                PickOptions.Mode.OPEN_FILE ->
                    getQuantityString(R.plurals.file_list_title_open_file, count)
                PickOptions.Mode.CREATE_FILE -> getString(R.string.file_list_title_create_file)
                PickOptions.Mode.OPEN_DIRECTORY ->
                    getQuantityString(R.plurals.file_list_title_open_directory, count)
            }
        }
        if (isSecondary) {
            binding.toolbar.title = title
        } else {
            requireActivity().title = title
        }
        updateSelectAllMenuItem()
        updateOverlayToolbar()
        updateBottomToolbar()
        adapter.pickOptions = pickOptions
    }

    private fun updateSelectAllMenuItem() {
        if (!this::menuBinding.isInitialized) {
            return
        }
        val pickOptions = viewModel.pickOptions
        menuBinding.selectAllItem.isVisible = pickOptions == null || pickOptions.allowMultiple
    }

    private fun pickFiles(files: FileItemSet) {
        pickPaths(files.mapTo(linkedSetOf()) { it.path })
    }

    private fun pickPaths(paths: LinkedHashSet<Path>) {
        val intent = Intent().apply {
            val pickOptions = viewModel.pickOptions!!
            if (paths.size == 1) {
                val path = paths.single()
                data = path.fileProviderUri
                extraPath = path
            } else {
                val mimeTypes = pickOptions.mimeTypes.map { it.value }
                val items = paths.map { ClipData.Item(it.fileProviderUri) }
                clipData = ClipData::class.create(null, mimeTypes, items)
                extraPathList = paths.toList()
            }
            var flags =
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            if (!pickOptions.readOnly) {
                flags = flags or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            }
            if (pickOptions.mode == PickOptions.Mode.OPEN_DIRECTORY) {
                flags = flags or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
            }
            addFlags(flags)
        }
        requireActivity().run {
            setResult(Activity.RESULT_OK, intent)
            finish()
        }
    }

    private fun onSelectedFilesChanged(files: FileItemSet) {
        updateOverlayToolbar()
        adapter.replaceSelectedFiles(files)
    }

    private fun updateOverlayToolbar() {
        val files = viewModel.selectedFiles
        if (files.isEmpty()) {
            if (overlayActionMode.isActive) {
                overlayActionMode.finish()
            }
            return
        }
        val pickOptions = viewModel.pickOptions
        if (pickOptions != null) {
            updateSelectionCounter(files.size, pickOptions.allowMultiple)
            overlayActionMode.setMenuResource(R.menu.file_list_pick)
            val menu = overlayActionMode.menu
            val isOpen = when (pickOptions.mode) {
                PickOptions.Mode.OPEN_FILE, PickOptions.Mode.OPEN_DIRECTORY -> true
                PickOptions.Mode.CREATE_FILE -> false
            }
            menu.findItem(R.id.action_open).isVisible = isOpen
            menu.findItem(R.id.action_create).isVisible = !isOpen
            menu.findItem(R.id.action_select_all).isVisible = pickOptions.allowMultiple
        } else {
            updateSelectionCounter(files.size, true)
            overlayActionMode.setMenuResource(R.menu.file_list_select)
            val menu = overlayActionMode.menu
            val isAnyFileReadOnly = files.any { it.path.fileSystem.isReadOnly }
            menu.findItem(R.id.action_cut).isVisible = !isAnyFileReadOnly
            val areAllFilesArchivePaths = files.all { it.path.isArchivePath }
            menu.findItem(R.id.action_copy)
                .setIcon(
                    if (areAllFilesArchivePaths) {
                        R.drawable.extract_icon_control_normal_24dp
                    } else {
                        R.drawable.copy_icon_control_normal_24dp
                    }
                )
                .setTitle(
                    if (areAllFilesArchivePaths) {
                        R.string.file_list_select_action_extract
                    } else {
                        R.string.copy
                    }
                )
            menu.findItem(R.id.action_delete).isVisible = !isAnyFileReadOnly
            val areAllFilesArchiveFiles = files.all { it.isArchiveFile }
            menu.findItem(R.id.action_extract).isVisible = areAllFilesArchiveFiles
            val isCurrentPathReadOnly = viewModel.currentPath.fileSystem.isReadOnly
            menu.findItem(R.id.action_archive).isVisible = !isCurrentPathReadOnly
            menu.findItem(R.id.action_generate_checksum).isVisible = !isCurrentPathReadOnly
            // With exactly one file selected, the menu also has what the file's own row menu has.
            val single = files.singleOrNull()
            val singlePath = single?.path
            val singleIsArchivePath = singlePath?.isArchivePath == true
            menu.findItem(R.id.action_open_parent_folder).isVisible =
                single != null && viewModel.searchState.isSearching && singlePath?.parent != null
            menu.findItem(R.id.action_edit).isVisible =
                single != null && !singleIsArchivePath && TextEditor.isEditable(single)
            menu.findItem(R.id.action_open_with).isVisible = single != null
            menu.findItem(R.id.action_rename).isVisible =
                single != null && !isAnyFileReadOnly
            menu.findItem(R.id.action_copy_path).isVisible = single != null
            menu.findItem(R.id.action_add_bookmark).isVisible =
                single != null && single.attributes.isDirectory
            menu.findItem(R.id.action_create_shortcut).isVisible = single != null
            menu.findItem(R.id.action_properties).isVisible = single != null
        }
        if (!overlayActionMode.isActive) {
            binding.appBarLayout.setExpanded(true)
            binding.appBarLayout.addOnOffsetChangedListener(
                AppBarLayoutExpandHackListener(binding.recyclerView)
            )
            overlayActionMode.start(object : ToolbarActionMode.Callback {
                override fun onToolbarActionModeMenuItemClicked(
                    toolbarActionMode: ToolbarActionMode,
                    item: MenuItem
                ): Boolean = onOverlayActionModeMenuItemClicked(item)

                override fun onToolbarActionModeFinished(toolbarActionMode: ToolbarActionMode) {
                    onOverlayActionModeFinished()
                }
            })
        }
    }

    // The number of selected files, circled, instead of a plain title; tapping it opens the menu.
    private fun updateSelectionCounter(count: Int, hasMenu: Boolean) {
        overlayActionMode.title = null
        val counter = binding.overlayToolbar.findViewById<TextView>(R.id.selectionCounter)
        counter.text = getString(R.string.file_list_select_title_format, count)
        counter.contentDescription =
            getString(R.string.file_list_selection_description_format, count)
        counter.isClickable = hasMenu
        counter.setOnClickListener(if (hasMenu) View.OnClickListener { showSelectionMenu(it) } else null)
    }

    private fun showSelectionMenu(anchor: View) {
        val popupMenu = androidx.appcompat.widget.PopupMenu(requireContext(), anchor)
        popupMenu.menu.add(0, SELECT_ALL_ID, 0, R.string.file_list_selection_all)
            .setIcon(R.drawable.select_all_icon_control_normal_24dp)
        popupMenu.menu.add(0, SELECT_NONE_ID, 1, R.string.file_list_selection_none)
            .setIcon(R.drawable.select_none_icon_control_normal_24dp)
        popupMenu.menu.add(0, INVERT_SELECTION_ID, 2, R.string.file_list_selection_invert)
            .setIcon(R.drawable.select_invert_icon_control_normal_24dp)
        popupMenu.menu.add(0, SELECT_BY_EXTENSION_ID, 3, R.string.file_list_selection_by_extension)
            .setIcon(R.drawable.select_extension_icon_control_normal_24dp)
        popupMenu.setForceShowIcon(true)
        popupMenu.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                SELECT_ALL_ID -> selectAllFiles()
                SELECT_NONE_ID -> viewModel.clearSelectedFiles()
                INVERT_SELECTION_ID -> invertSelection()
                SELECT_BY_EXTENSION_ID -> showSelectByExtensionDialog()
            }
            true
        }
        popupMenu.show()
    }

    private fun invertSelection() {
        val selected = viewModel.selectedFiles
        val inverted = fileItemSetOf()
        for (file in adapter.selectableFiles()) {
            if (file !in selected) {
                inverted.add(file)
            }
        }
        viewModel.replaceSelectedFiles(inverted)
    }

    private fun showSelectByExtensionDialog() {
        val dialogBinding = SelectByExtensionDialogBinding.inflate(layoutInflater)
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.file_list_selection_by_extension_title)
            .setView(dialogBinding.root)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                val extensions = FileAssociations
                    .parseExtensions(dialogBinding.extensionsEdit.text.toString()).toSet()
                val matching = fileItemSetOf()
                for (file in adapter.selectableFiles()) {
                    if (!file.attributes.isDirectory &&
                        file.name.substringAfterLast('.', "").lowercase() in extensions) {
                        matching.add(file)
                    }
                }
                if (extensions.isEmpty() || matching.isEmpty()) {
                    showToast(R.string.file_list_selection_by_extension_none)
                } else {
                    viewModel.selectFiles(matching, true)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun onOverlayActionModeMenuItemClicked(item: MenuItem): Boolean =
        when (item.itemId) {
            R.id.action_open -> {
                pickFiles(viewModel.selectedFiles)
                true
            }
            R.id.action_create -> {
                confirmReplaceFile(viewModel.selectedFiles.single())
                true
            }
            R.id.action_cut -> {
                cutFiles(viewModel.selectedFiles)
                true
            }
            R.id.action_copy -> {
                copyFiles(viewModel.selectedFiles)
                true
            }
            R.id.action_delete -> {
                confirmDeleteFiles(viewModel.selectedFiles)
                true
            }
            R.id.action_extract -> {
                extractFiles(viewModel.selectedFiles)
                true
            }
            R.id.action_archive -> {
                showCreateArchiveDialog(viewModel.selectedFiles)
                true
            }
            R.id.action_generate_checksum -> {
                GenerateChecksumDialogFragment.show(viewModel.selectedFiles, this)
                true
            }
            R.id.action_share -> {
                shareFiles(viewModel.selectedFiles)
                true
            }
            R.id.action_select_all -> {
                selectAllFiles()
                true
            }
            R.id.action_open_parent_folder -> {
                openParentFolder(viewModel.selectedFiles.single())
                true
            }
            R.id.action_edit -> {
                editFile(viewModel.selectedFiles.single())
                true
            }
            R.id.action_open_with -> {
                openFileWith(viewModel.selectedFiles.single())
                true
            }
            R.id.action_rename -> {
                showRenameFileDialog(viewModel.selectedFiles.single())
                true
            }
            R.id.action_copy_path -> {
                copyPath(viewModel.selectedFiles.single())
                true
            }
            R.id.action_add_bookmark -> {
                addBookmark(viewModel.selectedFiles.single())
                true
            }
            R.id.action_create_shortcut -> {
                createShortcut(viewModel.selectedFiles.single())
                true
            }
            R.id.action_properties -> {
                showPropertiesDialog(viewModel.selectedFiles.single())
                true
            }
            else -> false
        }

    private fun onOverlayActionModeFinished() {
        viewModel.clearSelectedFiles()
    }

    private fun confirmReplaceFile(file: FileItem, setFileName: Boolean = true) {
        if (setFileName) {
            val fileName = file.name
            binding.bottomCreateFileNameEdit.setText(fileName)
            binding.bottomCreateFileNameEdit.setSelection(
                0, fileName.asFileName().baseName.length
            )
        }
        ConfirmReplaceFileDialogFragment.show(file, this)
    }

    override fun replaceFile(file: FileItem) {
        pickFiles(fileItemSetOf(file))
    }

    private fun cutFiles(files: FileItemSet) {
        viewModel.addToPasteState(false, files)
        viewModel.selectFiles(files, false)
    }

    private fun copyFiles(files: FileItemSet) {
        viewModel.addToPasteState(true, files)
        viewModel.selectFiles(files, false)
    }

    private fun confirmDeleteFiles(files: FileItemSet) {
        ConfirmDeleteFilesDialogFragment.show(files, this)
    }

    override fun deleteFiles(files: FileItemSet, permanent: Boolean) {
        if (permanent) {
            FileJobService.delete(makePathListForJob(files), requireContext())
        } else {
            FileJobService.trash(makePathListForJob(files), requireContext())
        }
        viewModel.selectFiles(files, false)
    }

    private fun extractFiles(files: FileItemSet) {
        copyFiles(files.mapTo(fileItemSetOf()) { it.createDummyArchiveRoot() })
        viewModel.selectFiles(files, false)
    }

    private fun showCreateArchiveDialog(files: FileItemSet) {
        CreateArchiveDialogFragment.show(files, this)
    }

    override fun archive(files: FileItemSet, name: String, options: ArchiveCreateOptions) {
        val archiveFile = viewModel.currentPath.resolve(name)
        FileJobService.archive(makePathListForJob(files), archiveFile, options, requireContext())
        viewModel.selectFiles(files, false)
    }

    override fun generateChecksum(
        files: FileItemSet,
        name: String,
        algorithm: ChecksumInfo.Algorithm
    ) {
        val checksumFile = viewModel.currentPath.resolve(name)
        FileJobService.generateChecksum(
            makePathListForJob(files), checksumFile, algorithm, requireContext()
        )
        viewModel.selectFiles(files, false)
    }

    private fun shareFiles(files: FileItemSet) {
        shareFiles(files.map { it.path }, files.map { it.mimeType })
        viewModel.selectFiles(files, false)
    }

    private fun selectAllFiles() {
        adapter.selectAllFiles()
    }

    private fun onPasteStateChanged(pasteState: PasteState) {
        adapter.replaceCutPaths(
            if (pasteState.copy) emptySet() else pasteState.files.mapTo(mutableSetOf()) { it.path }
        )
        updateBottomToolbar()
    }

    private fun updateBottomToolbar() {
        val pickOptions = viewModel.pickOptions
        if (pickOptions != null) {
            bottomActionMode.setMenuResource(R.menu.file_list_pick_bottom)
            val menu = bottomActionMode.menu
            when (pickOptions.mode) {
                PickOptions.Mode.CREATE_FILE -> {
                    bottomActionMode.title = null
                    binding.bottomCreateFileNameEdit.isVisible = true
                    val createMenuItem = menu.findItem(R.id.action_create)
                    binding.bottomCreateFileNameEdit.setOnEditorConfirmActionListener {
                        onBottomActionModeMenuItemClicked(createMenuItem)
                    }
                    if (!viewModel.isCreateFileNameEditInitialized) {
                        val fileName = pickOptions.fileName!!
                        binding.bottomCreateFileNameEdit.setText(fileName)
                        binding.bottomCreateFileNameEdit.setSelection(
                            0, fileName.asFileName().baseName.length
                        )
                        binding.bottomCreateFileNameEdit.requestFocus()
                        viewModel.isCreateFileNameEditInitialized = true
                    }
                    menu.findItem(R.id.action_open).isVisible = false
                    createMenuItem.isVisible = true
                }
                PickOptions.Mode.OPEN_DIRECTORY -> {
                    val path = viewModel.currentPath
                    val navigationRoot = NavigationRootMapLiveData.valueCompat[path]
                    val name = navigationRoot?.getName(requireContext()) ?: path.name
                    bottomActionMode.title =
                        getString(R.string.file_list_open_current_directory_format, name)
                    binding.bottomCreateFileNameEdit.isVisible = false
                    menu.findItem(R.id.action_open).isVisible = true
                    menu.findItem(R.id.action_create).isVisible = false
                }
                else -> {
                    if (bottomActionMode.isActive) {
                        bottomActionMode.finish()
                    }
                    return
                }
            }
        } else {
            val pasteState = viewModel.pasteState
            val files = pasteState.files
            if (files.isEmpty()) {
                if (bottomActionMode.isActive) {
                    bottomActionMode.finish()
                }
                return
            }
            val areAllFilesArchivePaths = files.all { it.path.isArchivePath }
            bottomActionMode.title = getString(
                if (pasteState.copy) {
                    if (areAllFilesArchivePaths) {
                        R.string.file_list_paste_extract_title_format
                    } else {
                        R.string.file_list_paste_copy_title_format
                    }
                } else {
                    R.string.file_list_paste_move_title_format
                }, files.size
            )
            binding.bottomCreateFileNameEdit.isVisible = false
            bottomActionMode.setMenuResource(R.menu.file_list_paste)
            val isCurrentPathReadOnly = viewModel.currentPath.fileSystem.isReadOnly
            bottomActionMode.menu.findItem(R.id.action_paste)
                .setTitle(
                    if (areAllFilesArchivePaths) R.string.file_list_paste_action_extract_here else R.string.paste
                )
                .isEnabled = !isCurrentPathReadOnly
        }
        if (!bottomActionMode.isActive) {
            bottomActionMode.start(object : ToolbarActionMode.Callback {
                override fun onToolbarNavigationIconClicked(toolbarActionMode: ToolbarActionMode) {
                    onBottomToolbarNavigationIconClicked()
                }

                override fun onToolbarActionModeMenuItemClicked(
                    toolbarActionMode: ToolbarActionMode,
                    item: MenuItem
                ): Boolean = onBottomActionModeMenuItemClicked(item)

                override fun onToolbarActionModeFinished(toolbarActionMode: ToolbarActionMode) {
                    onBottomActionModeFinished()
                }
            })
        }
    }

    private fun onBottomToolbarNavigationIconClicked() {
        val pickOptions = viewModel.pickOptions
        if (pickOptions != null) {
            requireActivity().finish()
        } else {
            bottomActionMode.finish()
        }
    }

    private fun onBottomActionModeMenuItemClicked(item: MenuItem): Boolean =
        when (item.itemId) {
            R.id.action_open -> {
                pickPaths(linkedSetOf(viewModel.currentPath))
                true
            }
            R.id.action_create -> {
                val fileName = binding.bottomCreateFileNameEdit.text.toString()
                if (fileName.isEmpty()) {
                    showToast(R.string.file_list_create_file_name_error_empty)
                } else if (fileName.asFileNameOrNull() == null) {
                    showToast(R.string.file_list_create_file_name_error_invalid)
                } else {
                    val file = getFileWithName(fileName)
                    if (file != null) {
                        confirmReplaceFile(file, false)
                    } else {
                        val path = viewModel.currentPath.resolve(fileName)
                        pickPaths(linkedSetOf(path))
                    }
                }
                true
            }
            R.id.action_paste -> {
                pasteFiles(currentPath)
                true
            }
            else -> false
        }

    private fun onBottomActionModeFinished() {
        val pickOptions = viewModel.pickOptions
        if (pickOptions == null) {
            viewModel.clearPasteState()
        }
    }

    private fun pasteFiles(targetDirectory: Path) {
        val pasteState = viewModel.pasteState
        if (viewModel.pasteState.copy) {
            FileJobService.copy(
                makePathListForJob(pasteState.files), targetDirectory, requireContext()
            )
        } else {
            FileJobService.move(
                makePathListForJob(pasteState.files), targetDirectory, requireContext()
            )
        }
        viewModel.clearPasteState()
    }

    private fun makePathListForJob(files: FileItemSet): List<Path> =
        files.map { it.path }.sortedBy { it.toUri() }

    private fun onFileNameEllipsizeChanged(fileNameEllipsize: TextUtils.TruncateAt) {
        adapter.nameEllipsize = fileNameEllipsize
    }

    override fun clearSelectedFiles() {
        viewModel.clearSelectedFiles()
    }

    override fun selectFile(file: FileItem, selected: Boolean) {
        viewModel.selectFile(file, selected)
    }

    override fun selectFiles(files: FileItemSet, selected: Boolean) {
        viewModel.selectFiles(files, selected)
    }

    override fun openFile(file: FileItem) {
        val pickOptions = viewModel.pickOptions
        if (pickOptions != null) {
            if (file.attributes.isDirectory) {
                navigateTo(file.path)
            } else {
                when (pickOptions.mode) {
                    PickOptions.Mode.OPEN_FILE -> pickFiles(fileItemSetOf(file))
                    PickOptions.Mode.CREATE_FILE -> confirmReplaceFile(file)
                    PickOptions.Mode.OPEN_DIRECTORY -> {}
                }
            }
            return
        }
        if (file.mimeType.isApk) {
            openApk(file)
            return
        }
        if (file.isListable) {
            navigateTo(file.listablePath)
            return
        }
        if (file.attributes.isRegularFile && ChecksumFiles.algorithmOf(file.name) != null) {
            ChecksumVerifyDialogFragment.show(file.path, this)
            return
        }
        if (shouldOpenInTextEditor(file)) {
            openInTextEditorIfText(file)
            return
        }
        openFileWithIntent(file, false)
    }

    // Plain text and files of no known type go to the text editor of the settings (the latter after a look at their
    // content), unless a file association rule names an app for the extension.
    private fun shouldOpenInTextEditor(file: FileItem): Boolean {
        val mimeType = file.mimeType
        return file.attributes.isRegularFile && !file.path.isArchivePath &&
            (mimeType == MimeType.GENERIC || mimeType == MimeType.TEXT_PLAIN) &&
            FileAssociations.forFileName(file.name)?.app == null
    }

    private fun openInTextEditorIfText(file: FileItem) {
        if (file.mimeType == MimeType.TEXT_PLAIN) {
            startActivitySafe(TextEditor.intentFor(requireContext(), file.path, false))
            return
        }
        val context = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val isText = withContext(Dispatchers.IO) {
                try {
                    TextEditor.looksLikeText(file.path)
                } catch (e: Exception) {
                    false
                }
            }
            if (!isAdded) {
                return@launch
            }
            if (isText) {
                startActivitySafe(TextEditor.intentFor(context, file.path, false))
            } else {
                openFileWithIntent(file, false)
            }
        }
    }

    override fun editFile(file: FileItem) {
        startActivitySafe(TextEditor.intentFor(requireContext(), file.path, true))
    }

    private fun openApk(file: FileItem) {
        if (!file.isListable) {
            installApk(file)
            return
        }
        when (Settings.OPEN_APK_DEFAULT_ACTION.valueCompat) {
            OpenApkDefaultAction.INSTALL -> installApk(file)
            OpenApkDefaultAction.VIEW -> viewApk(file)
            OpenApkDefaultAction.ASK -> OpenApkDialogFragment.show(file, this)
        }
    }

    override fun installApk(file: FileItem) {
        val path = file.path
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            if (!path.isArchivePath) path.fileProviderUri else null
        } else {
            // PackageInstaller only supports file URI before N.
            if (path.isLinuxPath) Uri.fromFile(path.toFile()) else null
        }
        if (uri != null) {
            startActivitySafe(uri.createInstallPackageIntent())
        } else {
            FileJobService.installApk(path, requireContext())
        }
    }

    override fun viewApk(file: FileItem) {
        navigateTo(file.listablePath)
    }

    override fun openParentFolder(file: FileItem) {
        // Leaves the search, then goes to the folder the result is in.
        navigateTo(file.path.parent ?: return)
    }

    override fun openFileWith(file: FileItem) {
        openFileWithIntent(file, true)
    }

    private fun openFileWithIntent(file: FileItem, withChooser: Boolean) {
        val path = file.path
        val mimeType = file.mimeType
        if (path.isArchivePath) {
            FileJobService.open(path, mimeType, withChooser, requireContext())
        } else {
            val intent = path.fileProviderUri.createViewIntent(mimeType)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                .apply {
                    extraPath = path
                    maybeAddImageViewerActivityExtras(this, path, mimeType)
                }
                .also {
                    // The app a file association rule names; "Ask" leaves it to Android.
                    if (!withChooser) {
                        FileAssociations.applyApp(
                            requireContext(), it, file.name.asFileName().singleExtension
                        )
                    }
                }
                .let {
                    if (withChooser) {
                        it.withChooser(
                            EditFileActivity::class.createIntent()
                                .putArgs(EditFileActivity.Args(path, mimeType)),
                            OpenFileAsDialogActivity::class.createIntent()
                                .putArgs(OpenFileAsDialogFragment.Args(path))
                        )
                    } else {
                        it
                    }
                }
            startActivitySafe(intent)
        }
    }

    private fun maybeAddImageViewerActivityExtras(intent: Intent, path: Path, mimeType: MimeType) {
        if (!mimeType.isImage) {
            return
        }
        var paths = mutableListOf<Path>()
        // We need the ordered list from our adapter instead of the list from FileListLiveData.
        for (index in 0..<adapter.itemCount) {
            val file = adapter.getItem(index)
            val filePath = file.path
            if (file.mimeType.isImage || filePath == path) {
                paths.add(filePath)
            }
        }
        var position = paths.indexOf(path)
        if (position == -1) {
            return
        }
        // HACK: Don't send too many paths to avoid TransactionTooLargeException.
        if (paths.size > IMAGE_VIEWER_ACTIVITY_PATH_LIST_SIZE_MAX) {
            val start = (position - IMAGE_VIEWER_ACTIVITY_PATH_LIST_SIZE_MAX / 2)
                .coerceIn(0, paths.size - IMAGE_VIEWER_ACTIVITY_PATH_LIST_SIZE_MAX)
            paths = paths.subList(start, start + IMAGE_VIEWER_ACTIVITY_PATH_LIST_SIZE_MAX)
            position -= start
        }
        ImageViewerActivity.putExtras(intent, paths, position)
    }

    override fun cutFile(file: FileItem) {
        cutFiles(fileItemSetOf(file))
    }

    override fun copyFile(file: FileItem) {
        copyFiles(fileItemSetOf(file))
    }

    override fun confirmDeleteFile(file: FileItem) {
        confirmDeleteFiles(fileItemSetOf(file))
    }

    override fun showRenameFileDialog(file: FileItem) {
        RenameFileDialogFragment.show(file, this)
    }

    override fun hasFileWithName(name: String): Boolean = getFileWithName(name) != null

    private fun getFileWithName(name: String): FileItem? {
        val fileListData = viewModel.fileListStateful
        if (fileListData !is Success) {
            return null
        }
        return fileListData.value.find { it.name == name }
    }

    override fun renameFile(file: FileItem, newName: String) {
        FileJobService.rename(file.path, newName, requireContext())
        viewModel.selectFile(file, false)
    }

    override fun extractFile(file: FileItem) {
        copyFile(file.createDummyArchiveRoot())
    }

    override fun showGenerateChecksumDialog(file: FileItem) {
        GenerateChecksumDialogFragment.show(fileItemSetOf(file), this)
    }

    override fun showCreateArchiveDialog(file: FileItem) {
        showCreateArchiveDialog(fileItemSetOf(file))
    }

    override fun shareFile(file: FileItem) {
        shareFile(file.path, file.mimeType)
    }

    private fun shareFile(path: Path, mimeType: MimeType) {
        shareFiles(listOf(path), listOf(mimeType))
    }

    private fun shareFiles(paths: List<Path>, mimeTypes: List<MimeType>) {
        val uris = paths.map { it.fileProviderUri }
        val intent = uris.createSendStreamIntent(mimeTypes)
            .withChooser()
        startActivitySafe(intent)
    }

    override fun copyPath(file: FileItem) {
        copyPath(file.path)
    }

    override fun addBookmark(file: FileItem) {
        addBookmark(file.path)
    }

    private fun addBookmark() {
        addBookmark(currentPath)
    }

    // The "default directory" of Settings > Behavior, where the app opens when started.
    override fun setStartupFolder(path: Path) {
        Settings.FILE_LIST_DEFAULT_DIRECTORY.putValue(path)
        showToast(
            getString(
                R.string.file_list_breadcrumb_startup_folder_set_format, path.toUserFriendlyString()
            )
        )
    }

    override fun addBookmark(path: Path) {
        BookmarkDirectories.add(BookmarkDirectory(null, path))
        showToast(R.string.file_add_bookmark_success)
    }

    override fun createShortcut(file: FileItem) {
        createShortcut(file.path, file.mimeType)
    }

    private fun createShortcut() {
        createShortcut(currentPath, MimeType.DIRECTORY)
    }

    private fun createShortcut(path: Path, mimeType: MimeType) {
        val context = requireContext()
        val isDirectory = mimeType == MimeType.DIRECTORY
        val shortcutInfo = ShortcutInfoCompat.Builder(context, path.toString())
            .setShortLabel(path.name)
            .setIntent(
                if (isDirectory) {
                    FileListActivity.createViewIntent(path)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                } else {
                    OpenFileActivity.createIntent(path, mimeType)
                }
            )
            .setIcon(
                IconCompat.createWithResource(
                    context, if (isDirectory) {
                        R.mipmap.directory_shortcut_icon
                    } else {
                        R.mipmap.file_shortcut_icon
                    }
                )
            )
            .build()
        ShortcutManagerCompat.requestPinShortcut(context, shortcutInfo, null)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            showToast(R.string.shortcut_created)
        }
    }

    override fun showPropertiesDialog(file: FileItem) {
        FilePropertiesDialogFragment.show(file, this)
    }

    private fun showCreateFileDialog() {
        CreateFileDialogFragment.show(this)
    }

    override fun createFile(name: String) {
        val path = currentPath.resolve(name)
        FileJobService.create(path, false, requireContext())
    }

    private fun showCreateDirectoryDialog() {
        CreateDirectoryDialogFragment.show(this)
    }

    override fun createDirectory(name: String) {
        val path = currentPath.resolve(name)
        FileJobService.create(path, true, requireContext())
    }

    override val currentPath: Path
        get() = viewModel.currentPath

    override fun navigateToRoot(path: Path) {
        collapseSearchView()
        viewModel.resetTo(path)
    }

    override fun navigateToDefaultRoot() {
        navigateToRoot(Settings.FILE_LIST_DEFAULT_DIRECTORY.valueCompat)
    }

    override fun observeCurrentPath(owner: LifecycleOwner, observer: (Path) -> Unit) {
        viewModel.currentPathLiveData.observe(owner, observer)
    }

    override fun closeNavigationDrawer() {
        binding.drawerLayout?.closeDrawer(GravityCompat.START)
    }

    private fun ensureStorageAccess() {
        if (viewModel.isStorageAccessRequested) {
            return
        }
        if (Environment::class.supportsExternalStorageManager()) {
            if (!Environment.isExternalStorageManager()) {
                ShowRequestAllFilesAccessRationaleDialogFragment.show(this)
                viewModel.isStorageAccessRequested = true
            }
        } else if (checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            if (shouldShowRequestPermissionRationale(
                    android.Manifest.permission.WRITE_EXTERNAL_STORAGE
                )) {
                ShowRequestStoragePermissionRationaleDialogFragment.show(this)
            } else {
                requestStoragePermission()
            }
            viewModel.isStorageAccessRequested = true
        }
    }

    override fun onShowRequestAllFilesAccessRationaleResult(shouldRequest: Boolean) {
        if (shouldRequest) {
            requestAllFilesAccess()
        } else {
            viewModel.isStorageAccessRequested = false
            // This isn't an onActivityResult() callback so it's not delivered before calling
            // onResume(), and we need to do this manually.
            ensureNotificationPermission()
        }
    }

    private fun requestAllFilesAccess() {
        requestAllFilesAccessLauncher.launch(Unit)
    }

    private fun onRequestAllFilesAccessResult(isGranted: Boolean) {
        viewModel.isStorageAccessRequested = false
        if (isGranted) {
            refresh()
        }
    }

    override fun onShowRequestStoragePermissionRationaleResult(shouldRequest: Boolean) {
        if (shouldRequest) {
            requestStoragePermission()
        } else {
            viewModel.isStorageAccessRequested = false
        }
    }

    private fun requestStoragePermission() {
        requestStoragePermissionLauncher.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    private fun onRequestStoragePermissionResult(isGranted: Boolean) {
        if (isGranted) {
            viewModel.isStorageAccessRequested = false
            refresh()
        } else if (shouldShowRequestPermissionRationale(
            android.Manifest.permission.WRITE_EXTERNAL_STORAGE
        )) {
            ShowRequestStoragePermissionRationaleDialogFragment.show(this)
        } else {
            ShowRequestStoragePermissionInSettingsRationaleDialogFragment.show(this)
        }
    }

    override fun onShowRequestStoragePermissionInSettingsRationaleResult(shouldRequest: Boolean) {
        if (shouldRequest) {
            requestStoragePermissionInSettings()
        } else {
            viewModel.isStorageAccessRequested = false
        }
    }

    private fun requestStoragePermissionInSettings() {
        requestStoragePermissionInSettingsLauncher.launch(Unit)
    }

    private fun onRequestStoragePermissionInSettingsResult(isGranted: Boolean) {
        viewModel.isStorageAccessRequested = false
        if (isGranted) {
            refresh()
        }
    }

    private fun ensureNotificationPermission() {
        if (viewModel.isNotificationPermissionRequested) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED) {
                if (shouldShowRequestPermissionRationale(
                        android.Manifest.permission.POST_NOTIFICATIONS
                    )) {
                    ShowRequestNotificationPermissionRationaleDialogFragment.show(this)
                } else {
                    requestNotificationPermission()
                }
                viewModel.isNotificationPermissionRequested = true
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onShowRequestNotificationPermissionRationaleResult(shouldRequest: Boolean) {
        if (shouldRequest) {
            requestNotificationPermission()
        } else {
            viewModel.isNotificationPermissionRequested = false
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestNotificationPermission() {
        requestNotificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun onRequestNotificationPermissionResult(isGranted: Boolean) {
        if (isGranted) {
            viewModel.isNotificationPermissionRequested = false
        } else if (shouldShowRequestPermissionRationale(
            android.Manifest.permission.POST_NOTIFICATIONS
        )) {
            ShowRequestNotificationPermissionRationaleDialogFragment.show(this)
        } else {
            ShowRequestNotificationPermissionInSettingsRationaleDialogFragment.show(this)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    override fun onShowRequestNotificationPermissionInSettingsRationaleResult(
        shouldRequest: Boolean
    ) {
        if (shouldRequest) {
            requestNotificationPermissionInSettings()
        } else {
            viewModel.isNotificationPermissionRequested = false
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestNotificationPermissionInSettings() {
        requestNotificationPermissionInSettingsLauncher.launch(Unit)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun onRequestNotificationPermissionInSettingsResult(isGranted: Boolean) {
        if (isGranted) {
            viewModel.isNotificationPermissionRequested = false
        }
    }

    companion object {
        private const val CLOSE_TAB_ID = 1
        private const val CLOSE_OTHER_TABS_ID = 2
        private const val CLOSE_SPLIT_ID = 3
        private const val SWAP_PANES_ID = 4
        private const val EQUAL_SIZE_ID = 5
        private const val SELECT_ALL_ID = 6
        private const val SELECT_NONE_ID = 7
        private const val INVERT_SELECTION_ID = 8
        private const val SELECT_BY_EXTENSION_ID = 9

        private const val ACTION_VIEW_DOWNLOADS =
            "me.zhanghai.android.files.intent.action.VIEW_DOWNLOADS"

        private const val IMAGE_VIEWER_ACTIVITY_PATH_LIST_SIZE_MAX = 1000
    }

    private class RequestAllFilesAccessContract : ActivityResultContract<Unit, Boolean>() {
        @RequiresApi(Build.VERSION_CODES.R)
        override fun createIntent(context: Context, input: Unit): Intent =
            Environment::class.createManageAppAllFilesAccessPermissionIntent(context.packageName)

        @RequiresApi(Build.VERSION_CODES.R)
        override fun parseResult(resultCode: Int, intent: Intent?): Boolean =
            Environment.isExternalStorageManager()
    }

    private class RequestPermissionInSettingsContract(private val permissionName: String)
        : ActivityResultContract<Unit, Boolean>() {
        override fun createIntent(context: Context, input: Unit): Intent =
            Intent(
                android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )

        override fun parseResult(resultCode: Int, intent: Intent?): Boolean =
            application.checkSelfPermissionCompat(permissionName) ==
                PackageManager.PERMISSION_GRANTED
    }

    @Parcelize
    class Args(val intent: Intent, val isSecondary: Boolean = false) : ParcelableArgs

    private class Binding private constructor(
        val root: View,
        val drawerLayout: DrawerLayout? = null,
        val persistentDrawerLayout: PersistentDrawerLayout? = null,
        val persistentBarLayout: PersistentBarLayout,
        val appBarLayout: CoordinatorAppBarLayout,
        val toolbar: Toolbar,
        val overlayToolbar: Toolbar,
        val breadcrumbLayout: BreadcrumbLayout,
        val contentLayout: ViewGroup,
        val progress: ProgressBar,
        val errorText: TextView,
        val emptyView: View,
        val swipeRefreshLayout: SwipeRefreshLayout,
        val recyclerView: RecyclerView,
        val bottomBarLayout: ViewGroup,
        val bottomToolbar: Toolbar,
        val bottomCreateFileNameEdit: EditText,
        val addButton: FloatingActionButton,
        val tabLayout: TabLayout,
        val addTabButton: View,
        val splitLayout: SplitLayout? = null
    ) {
        companion object {
            fun inflate(
                inflater: LayoutInflater,
                root: ViewGroup?,
                attachToRoot: Boolean,
                isSecondary: Boolean
            ): Binding {
                val bindingRoot: View
                var drawerLayout: DrawerLayout? = null
                var persistentDrawerLayout: PersistentDrawerLayout? = null
                var splitLayout: SplitLayout? = null
                val persistentBarLayout: PersistentBarLayout
                if (isSecondary) {
                    val paneBinding = FileListPaneFragmentBinding.inflate(
                        inflater, root, attachToRoot
                    )
                    bindingRoot = paneBinding.root
                    persistentBarLayout = paneBinding.persistentBarLayout
                } else {
                    val binding = FileListFragmentBinding.inflate(inflater, root, attachToRoot)
                    bindingRoot = binding.root
                    val includeBinding = FileListFragmentIncludeBinding.bind(bindingRoot)
                    drawerLayout = includeBinding.drawerLayout
                    persistentDrawerLayout = includeBinding.persistentDrawerLayout
                    persistentBarLayout = includeBinding.persistentBarLayout
                    splitLayout = includeBinding.splitLayout
                }
                val appBarBinding = FileListFragmentAppBarIncludeBinding.bind(bindingRoot)
                val contentBinding = FileListFragmentContentIncludeBinding.bind(bindingRoot)
                val bottomBarBinding = FileListFragmentBottomBarIncludeBinding.bind(bindingRoot)
                val speedDialBinding = FileListFragmentSpeedDialIncludeBinding.bind(bindingRoot)
                return Binding(
                    bindingRoot, drawerLayout, persistentDrawerLayout,
                    persistentBarLayout, appBarBinding.appBarLayout,
                    appBarBinding.toolbar, appBarBinding.overlayToolbar,
                    appBarBinding.breadcrumbLayout, contentBinding.contentLayout,
                    contentBinding.progress, contentBinding.errorText, contentBinding.emptyView,
                    contentBinding.swipeRefreshLayout, contentBinding.recyclerView,
                    bottomBarBinding.bottomBarLayout, bottomBarBinding.bottomToolbar,
                    bottomBarBinding.bottomCreateFileNameEdit, speedDialBinding.addButton,
                    appBarBinding.tabLayout, appBarBinding.addTabButton, splitLayout
                )
            }
        }
    }

    private class MenuBinding private constructor(
        val menu: Menu,
        val searchItem: MenuItem,
        val viewSortItem: MenuItem,
        val sortNameAscItem: MenuItem,
        val sortNameDescItem: MenuItem,
        val sortSizeAscItem: MenuItem,
        val sortSizeDescItem: MenuItem,
        val sortLastModifiedAscItem: MenuItem,
        val sortLastModifiedDescItem: MenuItem,
        val sortTypeAscItem: MenuItem,
        val sortTypeDescItem: MenuItem,
        val sortDirectoriesFirstItem: MenuItem,
        val sortShowHiddenFilesItem: MenuItem,
        val viewSortPathSpecificItem: MenuItem,
        val selectAllItem: MenuItem,
        val showHiddenFilesItem: MenuItem
    ) {
        companion object {
            fun inflate(menu: Menu, inflater: MenuInflater): MenuBinding {
                inflater.inflate(R.menu.file_list, menu)
                return MenuBinding(
                    menu, menu.findItem(R.id.action_search), menu.findItem(R.id.action_view_sort),
                    menu.findItem(R.id.action_sort_name_asc),
                    menu.findItem(R.id.action_sort_name_desc),
                    menu.findItem(R.id.action_sort_size_asc),
                    menu.findItem(R.id.action_sort_size_desc),
                    menu.findItem(R.id.action_sort_last_modified_asc),
                    menu.findItem(R.id.action_sort_last_modified_desc),
                    menu.findItem(R.id.action_sort_type_asc),
                    menu.findItem(R.id.action_sort_type_desc),
                    menu.findItem(R.id.action_sort_directories_first),
                    menu.findItem(R.id.action_sort_show_hidden_files),
                    menu.findItem(R.id.action_view_sort_path_specific),
                    menu.findItem(R.id.action_select_all),
                    menu.findItem(R.id.action_show_hidden_files)
                )
            }
        }
    }
}
