/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import android.app.Dialog
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.ImageButton
import android.widget.TextView
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java8.nio.file.Path
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.WriteWith
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.clipboardManager
import me.zhanghai.android.files.databinding.ChecksumVerifyDialogBinding
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.ParcelableParceler
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.copyText
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.show
import me.zhanghai.android.files.util.viewModels

/**
 * Lists what a checksum file holds. Nothing is hashed until the user asks: the Verify button checks
 * every ticked entry, and each entry has buttons to copy its hash and to check just that file.
 */
class ChecksumVerifyDialogFragment : AppCompatDialogFragment() {
    private val args by args<Args>()

    private val viewModel by viewModels { { ChecksumVerifyViewModel(args.path) } }

    private lateinit var binding: ChecksumVerifyDialogBinding

    private val adapter = RowAdapter()

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val fileName = args.path.fileName.toString()
        val algorithm = viewModel.algorithm
        val title = getString(R.string.checksum_verify_title_format, fileName) +
            if (algorithm != null) " (${getString(algorithm.nameRes)})" else ""
        val dialog = MaterialAlertDialogBuilder(requireContext(), theme)
            .apply {
                binding = ChecksumVerifyDialogBinding.inflate(context.layoutInflater)
                setView(binding.root)
            }
            .setTitle(title)
            .setPositiveButton(android.R.string.ok, null)
            .create()
        binding.list.adapter = adapter
        binding.verifyButton.setOnClickListener {
            if (viewModel.running.value == true) {
                viewModel.stop()
            } else {
                viewModel.verify(selectedIndices())
            }
        }
        viewModel.loadState.observe(this) { updateStatus() }
        viewModel.rows.observe(this) {
            adapter.notifyDataSetChanged()
            updateStatus()
        }
        viewModel.running.observe(this) {
            adapter.notifyDataSetChanged()
            updateStatus()
        }
        viewModel.progress.observe(this) { updateStatus() }
        return dialog
    }

    private fun selectedIndices(): List<Int> =
        viewModel.rows.value.orEmpty().withIndex().filter { it.value.checked }.map { it.index }

    /** The line next to the button, the button itself and the progress bar. */
    private fun updateStatus() {
        val running = viewModel.running.value == true
        val rows = viewModel.rows.value.orEmpty()
        binding.verifyButton.setText(
            if (running) R.string.checksum_verify_stop else R.string.checksum_verify_button
        )
        binding.verifyButton.isEnabled = running || selectedIndices().isNotEmpty()
        binding.progress.isVisible = running
        val progress = viewModel.progress.value
        if (running && progress != null) {
            val max = 1000
            binding.progress.isIndeterminate = false
            binding.progress.max = max
            binding.progress.progress = if (progress.totalSize > 0) {
                (progress.doneSize * max / progress.totalSize).toInt()
            } else {
                0
            }
        } else if (running) {
            binding.progress.isIndeterminate = true
        }
        binding.statusText.text = when (val loadState = viewModel.loadState.value) {
            is ChecksumVerifyViewModel.LoadState.Failed -> loadState.throwable.toString()
            is ChecksumVerifyViewModel.LoadState.Ready -> when {
                running && progress != null -> getString(
                    R.string.checksum_verify_progress_format, progress.currentName,
                    progress.fileIndex, progress.fileCount
                )
                running -> getString(R.string.checksum_verify_preparing)
                else -> summary(rows, loadState.malformedLineCount)
            }
            else -> getString(R.string.checksum_verify_preparing)
        }
    }

    private fun summary(rows: List<ChecksumVerifyViewModel.Row>, malformed: Int): String {
        if (rows.isEmpty() && malformed == 0) {
            return getString(R.string.checksum_verify_empty)
        }
        var ok = 0
        var differs = 0
        var missing = 0
        var errors = 0
        for (row in rows) {
            when (row.status) {
                is ChecksumVerifyViewModel.Status.Ok -> ok++
                is ChecksumVerifyViewModel.Status.Differs -> differs++
                is ChecksumVerifyViewModel.Status.Missing -> missing++
                is ChecksumVerifyViewModel.Status.Error -> errors++
                else -> {}
            }
        }
        val result = when {
            ok + differs + missing + errors == 0 -> resources.getQuantityString(
                R.plurals.checksum_verify_listed_format, rows.size, rows.size
            )
            ok == rows.size -> getString(R.string.checksum_verify_all_match_format, ok)
            else -> getString(R.string.checksum_verify_summary_format, ok, differs, missing, errors)
        }
        return if (malformed > 0) {
            result + "\n" + getString(R.string.checksum_verify_malformed_format, malformed)
        } else {
            result
        }
    }

    private inner class RowAdapter : BaseAdapter() {
        override fun getCount(): Int = viewModel.rows.value.orEmpty().size

        override fun getItem(position: Int): ChecksumVerifyViewModel.Row =
            viewModel.rows.value!![position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView
                ?: parent.context.layoutInflater.inflate(R.layout.checksum_verify_item, parent, false)
            val row = getItem(position)
            val running = viewModel.running.value == true
            val checkBox = view.findViewById<CheckBox>(R.id.checkBox)
            checkBox.setOnCheckedChangeListener(null)
            checkBox.isChecked = row.checked
            checkBox.isEnabled = !running
            checkBox.setOnCheckedChangeListener { _, checked ->
                row.checked = checked
                updateStatus()
            }
            view.findViewById<TextView>(R.id.nameText).text = row.entry.path
            view.findViewById<TextView>(R.id.hashText).text = row.entry.hash
            view.findViewById<ImageButton>(R.id.copyButton).setOnClickListener {
                clipboardManager.copyText(row.entry.hash, requireContext())
            }
            view.findViewById<ImageButton>(R.id.checkButton).apply {
                isEnabled = !running
                alpha = if (running) 0.38f else 1f
                setOnClickListener {
                    viewModel.verify(listOf(viewModel.rows.value!!.indexOf(row)))
                }
            }
            val resultText = view.findViewById<TextView>(R.id.resultText)
            val status = row.status
            val (text, color) = when (status) {
                is ChecksumVerifyViewModel.Status.Pending -> null to 0
                is ChecksumVerifyViewModel.Status.Running ->
                    getString(R.string.checksum_verify_row_running) to 0
                is ChecksumVerifyViewModel.Status.Ok ->
                    "\u2713  " + getString(R.string.checksum_verify_row_match) to OK_COLOR
                is ChecksumVerifyViewModel.Status.Differs ->
                    "\u2717  " + getString(
                        R.string.checksum_verify_row_differs_format, status.actual
                    ) to BAD_COLOR
                is ChecksumVerifyViewModel.Status.Missing ->
                    "\u2717  " + getString(R.string.checksum_verify_row_missing) to BAD_COLOR
                is ChecksumVerifyViewModel.Status.Error ->
                    "\u2717  " + getString(
                        R.string.checksum_verify_row_error_format, status.message
                    ) to BAD_COLOR
            }
            resultText.isVisible = text != null
            resultText.text = text
            if (color != 0) {
                resultText.setTextColor(color)
            } else {
                resultText.setTextColor(nameTextColor(view))
            }
            return view
        }

        private fun nameTextColor(view: View): Int =
            view.findViewById<TextView>(R.id.nameText).textColors.defaultColor
    }

    companion object {
        private val OK_COLOR = Color.parseColor("#66BB6A")
        private val BAD_COLOR = Color.parseColor("#EF5350")

        fun show(path: Path, fragment: Fragment) {
            ChecksumVerifyDialogFragment().putArgs(Args(path)).show(fragment)
        }
    }

    @Parcelize
    class Args(val path: @WriteWith<ParcelableParceler> Path) : ParcelableArgs
}
