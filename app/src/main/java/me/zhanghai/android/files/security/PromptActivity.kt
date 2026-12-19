/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.security

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import androidx.appcompat.app.AlertDialog
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.AppActivity
import me.zhanghai.android.files.databinding.PassphraseDialogBinding
import me.zhanghai.android.files.util.createIntent

/**
 * Transparent activity that shows what [UserPrompt] asks (fingerprint, passphrase, host key), or,
 * given a forward intent, asks for the fingerprint and then starts that intent.
 */
class PromptActivity : AppActivity() {
    private var promptId = 0
    private var done = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        promptId = intent.getIntExtra(EXTRA_ID, 0)
        @Suppress("DEPRECATION")
        val forward = intent.getParcelableExtra<Intent>(EXTRA_FORWARD)
        if (forward != null) {
            if (savedInstanceState == null) {
                CredentialGate.authenticate(
                    this, getString(R.string.security_unlock_title),
                    onFailure = { finish() }
                ) {
                    startActivity(forward)
                    finish()
                }
            }
            return
        }
        val request = UserPrompt.request(promptId)
        if (request == null) {
            finish()
            return
        }
        if (savedInstanceState != null) {
            // Recreated after the process was gone or the screen rotated: ask again from the start.
            finish()
            return
        }
        when (request) {
            is PromptRequest.Unlock -> CredentialGate.authenticate(
                this, getString(R.string.security_unlock_title), onFailure = { complete(false) }
            ) { complete(true) }
            is PromptRequest.Passphrase -> showPassphraseDialog(request)
            is PromptRequest.NewHostKey -> confirm(
                getString(R.string.security_host_key_new_title),
                getString(
                    R.string.security_host_key_new_message_format, hostOf(request.host, request.port),
                    request.algorithm, request.fingerprint
                ),
                R.string.security_host_key_trust
            )
            is PromptRequest.ChangedHostKey -> confirm(
                getString(R.string.security_host_key_changed_title),
                getString(
                    R.string.security_host_key_changed_message_format,
                    hostOf(request.host, request.port), request.algorithm,
                    request.oldFingerprint, request.newFingerprint
                ),
                R.string.security_host_key_trust_new
            )
        }
    }

    private fun hostOf(host: String, port: Int): String = if (port == 22) host else "$host:$port"

    private fun confirm(title: String, message: String, positiveRes: Int) {
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positiveRes) { _, _ -> complete(true) }
            .setNegativeButton(android.R.string.cancel) { _, _ -> complete(false) }
            .setOnCancelListener { complete(false) }
            .show()
    }

    private fun showPassphraseDialog(request: PromptRequest.Passphrase) {
        val binding = PassphraseDialogBinding.inflate(LayoutInflater.from(this))
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.security_passphrase_title_format, request.serverName))
            .setView(binding.root)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                complete(binding.passphraseEdit.text.toString())
            }
            .setNegativeButton(android.R.string.cancel) { _, _ -> complete(null) }
            .setOnCancelListener { complete(null) }
            .create()
        dialog.window?.setSoftInputMode(
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        )
        dialog.show()
        binding.passphraseEdit.requestFocus()
    }

    private fun complete(result: Any?) {
        if (done) {
            return
        }
        done = true
        if (result == true) {
            CredentialGate.markUnlockedIfUnlock(UserPrompt.request(promptId))
        }
        UserPrompt.complete(promptId, result)
        finish()
    }

    override fun onDestroy() {
        // Left without an answer (back button, killed): it counts as a refusal.
        if (!done && promptId != 0) {
            done = true
            UserPrompt.complete(promptId, null)
        }
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_ID = "me.zhanghai.android.files.security.extra.ID"
        private const val EXTRA_FORWARD = "me.zhanghai.android.files.security.extra.FORWARD"

        fun createIntent(id: Int): Intent =
            PromptActivity::class.createIntent().putExtra(EXTRA_ID, id)

        fun createForwardIntent(next: Intent): Intent =
            PromptActivity::class.createIntent().putExtra(EXTRA_FORWARD, next)
    }
}
