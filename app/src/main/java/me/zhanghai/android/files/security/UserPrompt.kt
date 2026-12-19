/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.security

import android.content.Intent
import android.os.Looper
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import me.zhanghai.android.files.app.application

/** What a background thread needs to ask the user, answered by [PromptActivity]. */
sealed class PromptRequest {
    /** Unlock with the fingerprint (or the screen lock) before saved credentials are used. */
    object Unlock : PromptRequest()

    class Passphrase(val serverName: String) : PromptRequest()

    class NewHostKey(
        val host: String,
        val port: Int,
        val algorithm: String,
        val fingerprint: String
    ) : PromptRequest()

    class ChangedHostKey(
        val host: String,
        val port: Int,
        val algorithm: String,
        val oldFingerprint: String,
        val newFingerprint: String
    ) : PromptRequest()
}

/**
 * Lets code on a background thread, such as a connection being opened, ask the user something and
 * wait for the answer. The question is shown by a transparent activity, so the app has to be in
 * the foreground; one question is open at a time.
 */
object UserPrompt {
    /** Held while a question is open, so that a second thread asks only after the first. */
    val lock = Any()

    private class Pending(val request: PromptRequest) {
        val latch = CountDownLatch(1)

        @Volatile
        var result: Any? = null
    }

    private val pending = ConcurrentHashMap<Int, Pending>()
    private val nextId = AtomicInteger()

    /**
     * Returns the answer: a [String] for a passphrase (null if cancelled), a [Boolean] otherwise.
     * Call it holding [lock].
     */
    fun ask(request: PromptRequest): Any? {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "Cannot wait for the user on the main thread"
        }
        if (!ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            throw IOException("The app has to be in the foreground to ask for confirmation")
        }
        val id = nextId.incrementAndGet()
        val entry = Pending(request)
        pending[id] = entry
        try {
            application.startActivity(
                PromptActivity.createIntent(id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            if (!entry.latch.await(3, TimeUnit.MINUTES)) {
                return null
            }
            return entry.result
        } finally {
            pending.remove(id)
        }
    }

    internal fun request(id: Int): PromptRequest? = pending[id]?.request

    internal fun complete(id: Int, result: Any?) {
        pending[id]?.let {
            it.result = result
            it.latch.countDown()
        }
    }
}

class CredentialsLockedException : IOException("Saved credentials are locked")
