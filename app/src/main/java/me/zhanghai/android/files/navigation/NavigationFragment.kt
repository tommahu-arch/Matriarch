/*
 * Copyright (c) 2018 Hai Zhang <dreaming.in.code.zh@gmail.com>
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import androidx.lifecycle.LifecycleOwner
import androidx.recyclerview.widget.LinearLayoutManager
import java8.nio.file.Path
import me.zhanghai.android.files.databinding.NavigationFragmentBinding
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.startActivitySafe
import me.zhanghai.android.files.util.valueCompat

class NavigationFragment : Fragment(), NavigationItem.Listener {
    private lateinit var binding: NavigationFragmentBinding

    private lateinit var adapter: NavigationListAdapter

    private lateinit var swipeHelper: DrawerSwipeHelper

    lateinit var listener: Listener

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View =
        NavigationFragmentBinding.inflate(inflater, container, false)
            .also { binding = it }
            .root

    override fun onActivityCreated(savedInstanceState: Bundle?) {
        super.onActivityCreated(savedInstanceState)

        binding.recyclerView.setHasFixedSize(true)
        // TODO: Needed?
        //binding.recyclerView.setItemAnimator(new NoChangeAnimationItemAnimator())
        val context = requireContext()
        binding.recyclerView.layoutManager = LinearLayoutManager(context)
        adapter = NavigationListAdapter(this, context)
        binding.recyclerView.adapter = adapter
        swipeHelper = DrawerSwipeHelper(binding.recyclerView)
        adapter.swipeHelper = swipeHelper
        androidx.recyclerview.widget.ItemTouchHelper(
            DrawerReorderCallback(adapter, swipeHelper) { saveDrawerOrder(it) }
        ).attachToRecyclerView(binding.recyclerView)

        val viewLifecycleOwner = viewLifecycleOwner
        NavigationItemListLiveData.observe(viewLifecycleOwner) { onNavigationItemsChanged(it) }
        listener.observeCurrentPath(viewLifecycleOwner) { onCurrentPathChanged(it) }
        for (setting in listOf(
            Settings.DRAWER_USAGE_RING, Settings.DRAWER_USAGE_WARNING_PERCENT,
            Settings.DRAWER_USAGE_CRITICAL_PERCENT, Settings.DRAWER_USAGE_WARNING_COLOR,
            Settings.DRAWER_USAGE_CRITICAL_COLOR
        )) {
            setting.observe(viewLifecycleOwner) { adapter.notifyUsageChanged() }
        }
        Settings.DRAWER_CAPTION_TEXT_SIZE.observe(viewLifecycleOwner) {
            adapter.notifyCheckedChanged()
        }
    }

    private fun onNavigationItemsChanged(navigationItems: List<NavigationItem?>) {
        adapter.replace(navigationItems)
    }

    private fun onCurrentPathChanged(path: Path) {
        adapter.notifyCheckedChanged()
    }

    override val currentPath: Path
        get() = listener.currentPath

    override fun navigateTo(path: Path) {
        listener.navigateTo(path)
    }

    override fun navigateToRoot(path: Path) {
        listener.navigateToRoot(path)
    }

    override fun launchIntent(intent: Intent) {
        startActivitySafe(intent)
    }

    override fun closeNavigationDrawer() {
        listener.closeNavigationDrawer()
    }

    override val isSplitView: Boolean
        get() = listener.isSplitView

    override fun toggleSplitView() {
        listener.toggleSplitView()
    }

    override fun requestExit() {
        ExitHelper.confirm(requireActivity())
    }

    override fun confirmRemove(title: String, message: String, onConfirm: () -> Unit) {
        com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(me.zhanghai.android.files.R.string.drawer_action_remove) { _, _ ->
                onConfirm()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    interface Listener {
        val currentPath: Path
        fun navigateTo(path: Path)
        fun navigateToRoot(path: Path)
        fun navigateToDefaultRoot()
        fun observeCurrentPath(owner: LifecycleOwner, observer: (Path) -> Unit)
        fun closeNavigationDrawer()
        val isSplitView: Boolean
            get() = false
        fun toggleSplitView() {}
    }
}
