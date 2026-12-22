/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.settings

import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.RadioButton
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.FontActivityBinding
import me.zhanghai.android.files.ui.FontCatalog
import me.zhanghai.android.files.ui.FontHelper
import me.zhanghai.android.files.util.valueCompat

/**
 * Settings > Font: a preview of the chosen font, and the list of fonts, each name drawn in its own
 * font. Picking one changes the setting, which makes the activities start again in the new font.
 */
class FontActivity : AppActivity() {
    private lateinit var binding: FontActivityBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = FontActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.settings_font_title)

        val entries = FontCatalog.entries
        val adapter = FontAdapter(entries, Settings.FONT.valueCompat) { Settings.FONT.putValue(it) }
        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
        val selected = entries.indexOfFirst { it.id == adapter.selectedId }
        if (selected > 0) {
            (binding.recyclerView.layoutManager as LinearLayoutManager)
                .scrollToPositionWithOffset(selected, 0)
        }
        showPreview(adapter.selectedId)
    }

    private fun showPreview(id: String) {
        binding.previewRegular.typeface = FontHelper.typefaceFor(id, false, false)
        binding.previewBold.typeface = FontHelper.typefaceFor(id, true, false)
        binding.previewItalic.typeface = FontHelper.typefaceFor(id, false, true)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        if (item.itemId == android.R.id.home) {
            finish()
            true
        } else {
            super.onOptionsItemSelected(item)
        }

    private class FontAdapter(
        private val entries: List<FontCatalog.Entry>,
        var selectedId: String,
        private val onPicked: (String) -> Unit
    ) : RecyclerView.Adapter<FontAdapter.Holder>() {
        class Holder(val radio: RadioButton) : RecyclerView.ViewHolder(radio)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
            val radio = LayoutInflater.from(parent.context)
                .inflate(R.layout.font_item, parent, false) as RadioButton
            return Holder(radio)
        }

        override fun getItemCount(): Int = entries.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val entry = entries[position]
            holder.radio.text = entry.label
            // Set after inflating, so that the app-wide font does not replace it.
            holder.radio.typeface = FontHelper.typefaceFor(entry.id, false, false)
            holder.radio.setOnCheckedChangeListener(null)
            holder.radio.isChecked = entry.id == selectedId
            holder.radio.setOnClickListener {
                if (entry.id != selectedId) {
                    selectedId = entry.id
                    notifyDataSetChanged()
                    onPicked(entry.id)
                }
            }
        }
    }
}
