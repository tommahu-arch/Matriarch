/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.navigation

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.PopupMenu
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.SearchView
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.BookmarkIconPickerActivityBinding
import me.zhanghai.android.files.file.MimeTypeIcon
import me.zhanghai.android.files.util.showToast

/**
 * Picks the icon of a bookmark from the built-in icons, an installed icon pack or an image file.
 * The result is an icon spec (see [BookmarkIcons]), or an empty string for the default icon.
 */
class BookmarkIconPickerActivity : AppActivity() {
    class Contract : ActivityResultContract<Unit, String?>() {
        override fun createIntent(context: Context, input: Unit): Intent =
            Intent(context, BookmarkIconPickerActivity::class.java)

        override fun parseResult(resultCode: Int, intent: Intent?): String? =
            if (resultCode == RESULT_OK) intent?.getStringExtra(EXTRA_SPEC) else null
    }

    /** The same picker, offering the file type icons as its built-in icons (for file associations). */
    class FileTypesContract : ActivityResultContract<Unit, String?>() {
        override fun createIntent(context: Context, input: Unit): Intent =
            Intent(context, BookmarkIconPickerActivity::class.java).putExtra(EXTRA_FILE_TYPES, true)

        override fun parseResult(resultCode: Int, intent: Intent?): String? =
            if (resultCode == RESULT_OK) intent?.getStringExtra(EXTRA_SPEC) else null
    }

    private class Item(val spec: String)

    private class Source(val title: String, val packageName: String?)

    private lateinit var binding: BookmarkIconPickerActivityBinding
    private lateinit var adapter: IconAdapter

    private val sources = mutableListOf<Source>()
    private var currentSource: Source? = null
    private var allItems: List<Item> = emptyList()
    private var query = ""

    private val fileTypes by lazy { intent.getBooleanExtra(EXTRA_FILE_TYPES, false) }

    private val openFileLauncher =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri ?: return@registerForActivityResult
            lifecycleScope.launch {
                val spec = withContext(Dispatchers.IO) { BookmarkIcons.importFile(applicationContext, uri) }
                if (spec != null) finishWith(spec) else showToast(R.string.bookmark_icon_picker_file_failed)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = BookmarkIconPickerActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.bookmark_icon_picker_title)

        val spanCount = maxOf(4, (resources.displayMetrics.widthPixels / resources.displayMetrics.density / 76).toInt())
        binding.recyclerView.layoutManager = GridLayoutManager(this, spanCount)
        adapter = IconAdapter { finishWith(it.spec) }
        binding.recyclerView.adapter = adapter

        sources += Source(getString(R.string.bookmark_icon_picker_source_built_in), null)
        sources += BookmarkIcons.findPacks(this).map { Source(it.label, it.packageName) }
        binding.sourceButton.setOnClickListener { showSourceMenu() }
        selectSource(sources[0])
    }

    private fun showSourceMenu() {
        val popup = PopupMenu(this, binding.sourceButton)
        sources.forEachIndexed { index, source -> popup.menu.add(0, index, index, source.title) }
        popup.menu.add(1, FILE_ITEM_ID, sources.size, R.string.bookmark_icon_picker_source_file)
        popup.setOnMenuItemClickListener {
            if (it.itemId == FILE_ITEM_ID) {
                openFileLauncher.launch(arrayOf("image/*"))
            } else {
                selectSource(sources[it.itemId])
            }
            true
        }
        popup.show()
    }

    private fun selectSource(source: Source) {
        currentSource = source
        binding.sourceButton.text = getString(R.string.bookmark_icon_picker_source_format, source.title)
        lifecycleScope.launch {
            val items = withContext(Dispatchers.IO) {
                if (source.packageName == null) {
                    if (fileTypes) {
                        MimeTypeIcon.entries
                            .map { Item(BookmarkIcons.fileTypeSpec(it)) }
                    } else {
                        BookmarkIcons.builtIn.map { Item("res:${it.key}") }
                    }
                } else {
                    BookmarkIcons.listPackDrawables(applicationContext, source.packageName)
                        .map { Item("pack:${source.packageName}/$it") }
                }
            }
            if (currentSource === source) {
                allItems = items
                applyFilter()
            }
        }
    }

    private fun applyFilter() {
        val shown = if (query.isEmpty()) allItems else allItems.filter { it.spec.substringAfterLast('/').substringAfter(':').contains(query, true) }
        adapter.items = shown
        binding.emptyView.isVisible = shown.isEmpty()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.bookmark_icon_picker, menu)
        val searchView = menu.findItem(R.id.action_search).actionView as SearchView
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(text: String): Boolean = true

            override fun onQueryTextChange(text: String): Boolean {
                query = text.trim()
                applyFilter()
                return true
            }
        })
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.action_default_icon -> {
                finishWith("")
                true
            }
            else -> super.onOptionsItemSelected(item)
        }

    private fun finishWith(spec: String) {
        setResult(RESULT_OK, Intent().putExtra(EXTRA_SPEC, spec))
        finish()
    }

    private class IconAdapter(
        private val onClick: (Item) -> Unit
    ) : RecyclerView.Adapter<IconAdapter.ViewHolder>() {
        var items: List<Item> = emptyList()
            set(value) {
                field = value
                @Suppress("NotifyDataSetChanged")
                notifyDataSetChanged()
            }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
            ViewHolder(
                LayoutInflater.from(parent.context)
                    .inflate(R.layout.bookmark_icon_item, parent, false) as ImageView
            )

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val item = items[position]
            val view = holder.view
            val drawable = BookmarkIcons.load(view.context, item.spec)
            view.setImageDrawable(drawable)
            view.imageTintList = if (BookmarkIcons.isTinted(item.spec)) {
                android.content.res.ColorStateList.valueOf(
                    MaterialColors.getColor(view, androidx.appcompat.R.attr.colorControlNormal)
                )
            } else {
                null
            }
            view.setOnClickListener { onClick(item) }
        }

        class ViewHolder(val view: ImageView) : RecyclerView.ViewHolder(view)
    }

    companion object {
        private const val EXTRA_SPEC = "spec"
        private const val EXTRA_FILE_TYPES = "file_types"
        private const val FILE_ITEM_ID = 10000
    }
}
