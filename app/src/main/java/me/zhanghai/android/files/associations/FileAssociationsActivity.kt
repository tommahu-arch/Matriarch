/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.associations

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.widget.SearchView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.FileAssociationsActivityBinding
import me.zhanghai.android.files.file.MimeType
import me.zhanghai.android.files.file.MimeTypeIcon
import me.zhanghai.android.files.file.builtInExtensionsByIcon
import me.zhanghai.android.files.file.guessFromExtensionBuiltIn
import me.zhanghai.android.files.file.iconRes
import me.zhanghai.android.files.file.wholeType
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.putArgs

/**
 * Settings > File associations: the rules that give files with some extensions an icon, a type and a
 * default app, and, read-only, what Matriarch already knows.
 */
class FileAssociationsActivity : AppActivity() {
    private lateinit var binding: FileAssociationsActivityBinding
    private lateinit var adapter: Adapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = FileAssociationsActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.settings_file_associations_title)

        adapter = Adapter(this, ::onRuleClicked, ::onBuiltInClicked)
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
        val builtIn = builtInExtensionsByIcon()
        Settings.FILE_ASSOCIATIONS.observe(this) { adapter.submit(FileAssociations.all(), builtIn) }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.file_associations, menu)
        val searchView = menu.findItem(R.id.action_search).actionView as SearchView
        searchView.queryHint = getString(R.string.file_associations_search_hint)
        searchView.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String): Boolean = true

            override fun onQueryTextChange(newText: String): Boolean {
                adapter.setQuery(newText)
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
            R.id.action_add -> {
                showEditor(EditFileAssociationDialogFragment.Args(-1, "", null, null, null))
                true
            }
            else -> super.onOptionsItemSelected(item)
        }

    private fun onRuleClicked(index: Int) {
        val rule = FileAssociations.all()[index]
        showEditor(
            EditFileAssociationDialogFragment.Args(
                index, rule.extensions.joinToString(", "), rule.icon, rule.mimeType, rule.app
            )
        )
    }

    // A built-in group starts a new rule that already has that group's icon.
    private fun onBuiltInClicked(icon: MimeTypeIcon) {
        showEditor(
            EditFileAssociationDialogFragment.Args(
                -1, "", me.zhanghai.android.files.navigation.BookmarkIcons.fileTypeSpec(icon), null, null
            )
        )
    }

    private fun showEditor(args: EditFileAssociationDialogFragment.Args) {
        EditFileAssociationDialogFragment().putArgs(args)
            .show(supportFragmentManager, EditFileAssociationDialogFragment::class.java.name)
    }

    private class Row(
        val type: Int,
        val title: String,
        val subtitle: String? = null,
        val index: Int = -1,
        val rule: FileAssociation? = null,
        val builtIn: MimeTypeIcon? = null
    )

    private class Adapter(
        private val context: android.content.Context,
        private val onRule: (Int) -> Unit,
        private val onBuiltIn: (MimeTypeIcon) -> Unit
    ) : RecyclerView.Adapter<Adapter.ViewHolder>() {
        private var rows: List<Row> = emptyList()
        private var rules: List<FileAssociation> = emptyList()
        private var builtIn: Map<MimeTypeIcon, List<String>> = emptyMap()
        private var query = ""

        fun submit(rules: List<FileAssociation>, builtIn: Map<MimeTypeIcon, List<String>>) {
            this.rules = rules
            this.builtIn = builtIn
            rebuild()
        }

        fun setQuery(query: String) {
            this.query = query.trim().removePrefix("*").removePrefix(".").lowercase()
            rebuild()
        }

        // The search looks at extensions, types, app names and the names of the built-in groups.
        private fun matches(vararg texts: String?): Boolean =
            query.isEmpty() || texts.any { it?.lowercase()?.contains(query) == true }

        private fun rebuild() {
            val list = mutableListOf<Row>()
            val searching = query.isNotEmpty()
            val shownRules = rules.withIndex().filter { (_, rule) ->
                matches(
                    *rule.extensions.toTypedArray(), rule.mimeType,
                    rule.app?.let { appLabel(context, it) }, rule.app
                )
            }
            val shownBuiltIn = builtIn.filter { (icon, extensions) ->
                matches(builtInName(icon), icon.wholeType, *extensions.toTypedArray())
            }
            if (!searching || shownRules.isNotEmpty()) {
                list += Row(TYPE_HEADER, "")
            }
            if (rules.isEmpty()) {
                list += Row(TYPE_NOTE, "")
            }
            for ((index, rule) in shownRules) {
                list += Row(TYPE_ITEM, rule.extensions.joinToString(", ") { ".$it" }, index = index, rule = rule)
            }
            if (!searching || shownBuiltIn.isNotEmpty()) {
                list += Row(TYPE_HEADER, "", index = 1)
            }
            for ((icon, extensions) in shownBuiltIn) {
                list += Row(TYPE_ITEM, builtInName(icon), builtIn = icon, subtitle = extensions.joinToString(", ") { ".$it" }
                    + (icon.wholeType?.let { "\n" + "$it/*" } ?: ""))
            }
            if (searching && shownRules.isEmpty() && shownBuiltIn.isEmpty()) {
                list += Row(TYPE_NOTE, context.getString(R.string.file_associations_no_match))
            }
            rows = list
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = rows.size

        override fun getItemViewType(position: Int): Int = rows[position].type

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
            val layout = when (viewType) {
                TYPE_HEADER -> R.layout.file_association_header_item
                TYPE_NOTE -> R.layout.file_association_note_item
                else -> R.layout.file_association_item
            }
            return ViewHolder(LayoutInflater.from(parent.context).inflate(layout, parent, false))
        }

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val row = rows[position]
            val view = holder.itemView
            val context = view.context
            when (row.type) {
                TYPE_HEADER -> view.findViewById<TextView>(R.id.headerText).setText(
                    if (row.index == 1) R.string.file_associations_built_in else R.string.file_associations_rules
                )
                TYPE_NOTE -> view.findViewById<TextView>(R.id.noteText).apply {
                    if (row.title.isEmpty()) setText(R.string.file_associations_empty) else text = row.title
                }
                else -> {
                    view.findViewById<TextView>(R.id.titleText).text = row.title
                    val subtitle = view.findViewById<TextView>(R.id.subtitleText)
                    val iconImage = view.findViewById<ImageView>(R.id.iconImage)
                    val rule = row.rule
                    if (rule != null) {
                        subtitle.text = ruleSummary(context, rule)
                        val custom = rule.icon?.let { FileAssociations.loadIcon(context, it) }
                        if (custom != null) {
                            iconImage.setImageDrawable(custom)
                        } else {
                            iconImage.setImageResource(
                                MimeType.guessFromExtensionBuiltIn(rule.extensions.first()).iconRes
                            )
                        }
                        view.setOnClickListener { onRule(row.index) }
                    } else {
                        subtitle.text = row.subtitle
                        iconImage.setImageResource(row.builtIn!!.resourceId)
                        view.setOnClickListener { onBuiltIn(row.builtIn) }
                    }
                }
            }
        }

        class ViewHolder(view: android.view.View) : RecyclerView.ViewHolder(view)

        companion object {
            private const val TYPE_HEADER = 0
            private const val TYPE_NOTE = 1
            private const val TYPE_ITEM = 2
        }
    }

    companion object {
        fun ruleSummary(context: android.content.Context, rule: FileAssociation): String {
            val parts = mutableListOf<String>()
            rule.mimeType?.let { parts += context.getString(R.string.file_associations_treated_as, it) }
            rule.app?.let { parts += context.getString(R.string.file_associations_opens_with, appLabel(context, it)) }
            return if (parts.isEmpty()) context.getString(R.string.file_associations_icon_only) else parts.joinToString("\n")
        }

        fun appLabel(context: android.content.Context, packageName: String): String =
            try {
                val packageManager = context.packageManager
                packageManager.getApplicationInfo(packageName, 0).loadLabel(packageManager).toString()
            } catch (e: Exception) {
                packageName
            }

        private fun builtInName(icon: MimeTypeIcon): String =
            when (icon) {
                MimeTypeIcon.APK -> "APK"
                MimeTypeIcon.PDF -> "PDF"
                else -> icon.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
            }
    }
}
