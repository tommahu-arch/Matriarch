/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.fileproperties.checksum

import android.app.Dialog
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDialogFragment
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java8.nio.file.Path
import kotlinx.parcelize.Parcelize
import kotlinx.parcelize.WriteWith
import me.zhanghai.android.files.R
import me.zhanghai.android.files.databinding.ChecksumVerifyDialogBinding
import me.zhanghai.android.files.util.ParcelableArgs
import me.zhanghai.android.files.util.ParcelableParceler
import me.zhanghai.android.files.util.args
import me.zhanghai.android.files.util.layoutInflater
import me.zhanghai.android.files.util.putArgs
import me.zhanghai.android.files.util.show
import me.zhanghai.android.files.util.viewModels

class ChecksumVerifyDialogFragment : AppCompatDialogFragment() {
    private val args by args<Args>()

    private val viewModel by viewModels { { ChecksumVerifyViewModel(args.path) } }

    private lateinit var binding: ChecksumVerifyDialogBinding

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
            .setPositiveButton(android.R.string.cancel, null)
            .create()
        viewModel.state.observe(this) { onStateChanged(it, dialog) }
        return dialog
    }

    private fun onStateChanged(state: ChecksumVerifyViewModel.State, dialog: AlertDialog) {
        when (state) {
            is ChecksumVerifyViewModel.State.Preparing -> {
                binding.statusText.setText(R.string.checksum_verify_preparing)
                binding.progress.isIndeterminate = true
            }
            is ChecksumVerifyViewModel.State.Running -> {
                binding.statusText.text = getString(
                    R.string.checksum_verify_progress_format, state.currentName,
                    state.fileIndex, state.fileCount
                )
                val max = 1000
                binding.progress.isIndeterminate = false
                binding.progress.max = max
                binding.progress.progress = if (state.totalSize > 0) {
                    (state.doneSize * max / state.totalSize).toInt()
                } else {
                    0
                }
            }
            is ChecksumVerifyViewModel.State.Done -> {
                binding.progress.isVisible = false
                binding.statusText.text = when {
                    state.totalCount == 0 && state.malformedLineCount == 0 ->
                        getString(R.string.checksum_verify_empty)
                    state.okCount == state.totalCount && state.malformedLineCount == 0 ->
                        getString(R.string.checksum_verify_all_match_format, state.okCount)
                    else -> getString(
                        R.string.checksum_verify_summary_format, state.okCount,
                        state.failed.size, state.missing.size, state.errors.size
                    )
                }
                binding.detailText.text = buildString {
                    state.failed.forEach {
                        appendLine("${getString(R.string.checksum_verify_failed_prefix)}  $it")
                    }
                    state.missing.forEach {
                        appendLine("${getString(R.string.checksum_verify_missing_prefix)}  $it")
                    }
                    state.errors.forEach {
                        appendLine("${getString(R.string.checksum_verify_error_prefix)}  $it")
                    }
                    state.ok.forEach { (name, hash) ->
                        appendLine("\u2713  $name")
                        appendLine("    $hash")
                    }
                    if (state.malformedLineCount > 0) {
                        appendLine(
                            getString(
                                R.string.checksum_verify_malformed_format, state.malformedLineCount
                            )
                        )
                    }
                }.trimEnd()
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(android.R.string.ok)
            }
            is ChecksumVerifyViewModel.State.Failed -> {
                binding.progress.isVisible = false
                binding.statusText.text = state.throwable.toString()
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setText(android.R.string.ok)
            }
        }
    }

    companion object {
        fun show(path: Path, fragment: Fragment) {
            ChecksumVerifyDialogFragment().putArgs(Args(path)).show(fragment)
        }
    }

    @Parcelize
    class Args(val path: @WriteWith<ParcelableParceler> Path) : ParcelableArgs
}
