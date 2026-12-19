/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.dependencies

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.text.format.DateUtils
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.DateFormat
import java.util.Date
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.DependenciesActivityBinding
import me.zhanghai.android.files.databinding.DependencyItemBinding

/**
 * The libraries the app is built from, with the version built in, the newest one online and a
 * status: up to date, update, held back on purpose, vulnerable or obsolete.
 */
class DependenciesActivity : AppActivity() {
    private lateinit var binding: DependenciesActivityBinding
    private val adapter = Adapter { showDetails(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = DependenciesActivityBinding.inflate(layoutInflater)
        setContentView(binding.root)
        setSupportActionBar(binding.toolbar)
        supportActionBar!!.setDisplayHomeAsUpEnabled(true)
        setTitle(R.string.dependencies_title)

        binding.recyclerView.layoutManager = LinearLayoutManager(this)
        binding.recyclerView.adapter = adapter
        binding.hideUpToDateChip.setOnCheckedChangeListener { _, _ -> update() }
        binding.directOnlyChip.setOnCheckedChangeListener { _, _ -> update() }

        DependencyCheck.snapshotLiveData.observe(this) { update() }
        DependencyCheck.isCheckingLiveData.observe(this) { checking ->
            binding.progress.visibility = if (checking) android.view.View.VISIBLE else android.view.View.INVISIBLE
            update()
        }
        DependencyCheck.progressLiveData.observe(this) { update() }
        DependencyCheck.errorLiveData.observe(this) { update() }
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.dependencies, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean =
        when (item.itemId) {
            android.R.id.home -> {
                finish()
                true
            }
            R.id.action_refresh -> {
                DependencyCheck.refresh()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }

    private fun update() {
        val snapshot = DependencyCheck.snapshotLiveData.value
        val results = snapshot?.results ?: DependencyCheck.dependencies.map {
            DependencyResult(it, null, null, null, emptyList(), null)
        }
        val shown = results
            .filter { !binding.hideUpToDateChip.isChecked || it.status != DependencyStatus.UP_TO_DATE && it.status != DependencyStatus.FINAL }
            .filter { !binding.directOnlyChip.isChecked || it.dependency.direct }
            .sortedWith(
                compareBy<DependencyResult> { it.status.ordinal }.thenBy { it.dependency.key }
            )
        adapter.submit(shown)
        binding.emptyText.visibility =
            if (shown.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
        binding.summaryText.text = summary(snapshot, results)
    }

    private fun summary(
        snapshot: DependencyCheck.Snapshot?,
        results: List<DependencyResult>
    ): String {
        val checking = DependencyCheck.isCheckingLiveData.value == true
        val progress = DependencyCheck.progressLiveData.value
        val error = DependencyCheck.errorLiveData.value
        return when {
            checking && progress != null ->
                getString(R.string.dependencies_checking_format, progress.first, progress.second)
            error != null -> getString(R.string.dependencies_check_failed_format, error)
            snapshot == null -> getString(R.string.dependencies_never_checked)
            else -> {
                fun count(status: DependencyStatus) = results.count { it.status == status }
                val checked = getString(
                    R.string.dependencies_checked_format,
                    DateUtils.getRelativeTimeSpanString(
                        snapshot.checkedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
                    )
                )
                checked + "\n" + getString(
                    R.string.dependencies_summary_format, results.size,
                    count(DependencyStatus.VULNERABLE), count(DependencyStatus.UPDATE),
                    count(DependencyStatus.OBSOLETE), count(DependencyStatus.FINAL)
                )
            }
        }
    }

    private fun showDetails(result: DependencyResult) {
        val dependency = result.dependency
        val lines = mutableListOf<String>()
        lines += getString(R.string.dependencies_detail_built_with_format, dependency.version)
        result.latest?.let {
            lines += getString(R.string.dependencies_detail_latest_format, it)
        }
        lines += getString(
            if (dependency.direct) {
                R.string.dependencies_detail_direct
            } else {
                R.string.dependencies_detail_transitive
            }
        )
        dependency.pin?.let { lines += getString(R.string.dependencies_detail_held_back_format, it) }
        dependency.finalReason?.let { lines += getString(R.string.dependencies_detail_final_format, it) }
        dependency.note?.let { lines += getString(R.string.dependencies_detail_note_format, it) }
        result.movedTo?.let { lines += getString(R.string.dependencies_detail_moved_format, it) }
        if (result.isStale) {
            lines += getString(
                R.string.dependencies_detail_stale_format,
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(result.lastPublished!!))
            )
        }
        if (VersionComparator.isCommit(dependency.version)) {
            lines += getString(R.string.dependencies_detail_commit)
        }
        if (result.latest == null && result.error != null) {
            lines += getString(R.string.dependencies_detail_lookup_failed_format, result.error)
        }
        var text = lines.joinToString("\n")
        if (result.vulnerabilities.isNotEmpty()) {
            text += "\n\n" + getString(R.string.dependencies_detail_vulnerabilities) + "\n" +
                result.vulnerabilities.joinToString("\n\n") {
                    buildString {
                        append(it.id)
                        it.severity?.let { severity -> append(" (").append(severity).append(")") }
                        it.fixedIn?.let { fixed ->
                            append(", ").append(getString(R.string.dependencies_detail_fixed_in_format, fixed))
                        }
                        if (it.summary.isNotEmpty()) {
                            append("\n").append(it.summary)
                        }
                    }
                }
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(dependency.key)
            .setMessage(text)
            .setPositiveButton(android.R.string.ok, null)
            .setNeutralButton(R.string.dependencies_detail_open) { _, _ ->
                val uri = Uri.parse(
                    "https://central.sonatype.com/artifact/${dependency.group}/${dependency.name}"
                )
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, uri))
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            .show()
    }

    private class Adapter(
        private val onClick: (DependencyResult) -> Unit
    ) : RecyclerView.Adapter<Adapter.ViewHolder>() {
        private var items = emptyList<DependencyResult>()

        fun submit(list: List<DependencyResult>) {
            items = list
            notifyDataSetChanged()
        }

        override fun getItemCount(): Int = items.size

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder =
            ViewHolder(DependencyItemBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun onBindViewHolder(holder: ViewHolder, position: Int) {
            val result = items[position]
            val binding = holder.binding
            val context = binding.root.context
            binding.nameText.text = result.dependency.name
            binding.groupText.text = result.dependency.group
            binding.currentText.text = result.dependency.version.let {
                if (VersionComparator.isCommit(it)) it.take(7) else it
            }
            binding.latestText.text = result.latest ?: "—"
            val (labelRes, color) = when (result.status) {
                DependencyStatus.VULNERABLE -> R.string.dependencies_status_vulnerable to 0xFFE5484D
                DependencyStatus.OBSOLETE -> R.string.dependencies_status_obsolete to 0xFFF2994A
                DependencyStatus.UPDATE -> R.string.dependencies_status_update to 0xFFE0A800
                DependencyStatus.HELD_BACK -> R.string.dependencies_status_held_back to 0xFF7C93C9
                DependencyStatus.UNKNOWN -> R.string.dependencies_status_unknown to 0xFF8A8A8A
                DependencyStatus.FINAL -> R.string.dependencies_status_final to 0xFF8A8A8A
                DependencyStatus.UP_TO_DATE -> R.string.dependencies_status_up_to_date to 0xFF3FB27F
            }
            val symbol = when (result.status) {
                DependencyStatus.VULNERABLE -> "\u26A0 "
                DependencyStatus.UP_TO_DATE -> "\u2713 "
                else -> ""
            }
            binding.statusText.text = symbol + context.getString(labelRes)
            binding.statusText.setTextColor(color.toInt())
            binding.root.setOnClickListener { onClick(result) }
        }

        class ViewHolder(val binding: DependencyItemBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
