/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.filelist

import android.app.Dialog
import android.content.Context
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Filter
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.MaterialAutoCompleteTextView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.SearchDialogBinding
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.show
import me.zhanghai.android.files.util.valueCompat

/**
 * The search dialog: what to include and exclude (the latest of each can be picked again from a list
 * on the right of the field), whether to look in the folders below, and files, folders or both.
 */
class SearchDialogFragment : AppCompatDialogFragment() {
    private lateinit var binding: SearchDialogBinding

    private val listener: Listener
        get() = requireParentFragment() as Listener

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val context = requireContext()
        binding = SearchDialogBinding.inflate(LayoutInflater.from(context))
        setUpField(
            context, binding.includeEdit, historyOf(Settings.SEARCH_INCLUDE_HISTORY.valueCompat)
        )
        setUpField(
            context, binding.excludeEdit, historyOf(Settings.SEARCH_EXCLUDE_HISTORY.valueCompat)
        )
        if (savedInstanceState == null) {
            // The last search is ready to run again.
            binding.includeEdit.setText(
                historyOf(Settings.SEARCH_INCLUDE_HISTORY.valueCompat).firstOrNull().orEmpty()
            )
            binding.excludeEdit.setText(
                historyOf(Settings.SEARCH_EXCLUDE_HISTORY.valueCompat).firstOrNull().orEmpty()
            )
            binding.recursiveCheck.isChecked = Settings.SEARCH_RECURSIVE.valueCompat
            binding.objectsGroup.check(
                when (Settings.SEARCH_OBJECTS.valueCompat) {
                    "files" -> R.id.filesRadio
                    "folders" -> R.id.foldersRadio
                    else -> R.id.anyRadio
                }
            )
        }
        val dialog = MaterialAlertDialogBuilder(context, theme)
            .setTitle(R.string.search_dialog_title)
            .setView(binding.root)
            .setNeutralButton(R.string.search_dialog_clear, null)
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.search_dialog_search) { _, _ -> search() }
            .create()
        dialog.setOnShowListener {
            // Clear empties the fields and leaves the dialog open.
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                binding.includeEdit.setText("")
                binding.excludeEdit.setText("")
                binding.includeEdit.requestFocus()
            }
        }
        return dialog
    }

    private fun setUpField(context: Context, edit: MaterialAutoCompleteTextView, history: List<String>) {
        edit.setAdapter(HistoryAdapter(context, history))
    }

    private fun search() {
        val include = binding.includeEdit.text.toString().trim()
        val exclude = binding.excludeEdit.text.toString().trim()
        val recursive = binding.recursiveCheck.isChecked
        val objects = when (binding.objectsGroup.checkedRadioButtonId) {
            R.id.filesRadio -> SearchObjects.FILES
            R.id.foldersRadio -> SearchObjects.FOLDERS
            else -> SearchObjects.ANY
        }
        remember(Settings.SEARCH_INCLUDE_HISTORY, include)
        remember(Settings.SEARCH_EXCLUDE_HISTORY, exclude)
        Settings.SEARCH_RECURSIVE.putValue(recursive)
        Settings.SEARCH_OBJECTS.putValue(
            when (objects) {
                SearchObjects.FILES -> "files"
                SearchObjects.FOLDERS -> "folders"
                SearchObjects.ANY -> "any"
            }
        )
        listener.search(SearchCriteria(include, exclude, recursive, objects))
    }

    /** Puts [entry] first in the history, once, keeping the latest [MAX_HISTORY]. */
    private fun remember(
        setting: me.zhanghai.android.files.settings.SettingLiveData<String>,
        entry: String
    ) {
        if (entry.isEmpty()) {
            return
        }
        val history = listOf(entry) + historyOf(setting.valueCompat).filter { it != entry }
        setting.putValue(history.take(MAX_HISTORY).joinToString("\n"))
    }

    private fun historyOf(text: String): List<String> = text.split('\n').filter { it.isNotEmpty() }

    /** Shows every entry, whatever is typed in the field. */
    private class HistoryAdapter(context: Context, private val items: List<String>) :
        ArrayAdapter<String>(context, android.R.layout.simple_dropdown_item_1line, items) {
        private val everything = object : Filter() {
            override fun performFiltering(constraint: CharSequence?): FilterResults =
                FilterResults().also {
                    it.values = items
                    it.count = items.size
                }

            override fun publishResults(constraint: CharSequence?, results: FilterResults) {
                notifyDataSetChanged()
            }

            override fun convertResultToString(resultValue: Any?): CharSequence =
                resultValue as? String ?: ""
        }

        override fun getFilter(): Filter = everything
    }

    companion object {
        private const val MAX_HISTORY = 15

        fun show(fragment: Fragment) {
            SearchDialogFragment().show(fragment)
        }
    }

    interface Listener {
        fun search(criteria: SearchCriteria)
    }
}
