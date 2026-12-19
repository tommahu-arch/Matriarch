/*
 * Copyright (c) 2026 tommahu and Claude
 * All Rights Reserved.
 */

package me.zhanghai.android.files.storage

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.security.SecureRandom
import kotlin.concurrent.thread
import me.zhanghai.android.files.R
import me.zhanghai.android.files.app.application
import me.zhanghai.android.files.provider.pcloud.PCloudAuthority
import me.zhanghai.android.files.provider.pcloud.PCloudClient
import me.zhanghai.android.files.settings.Settings
import me.zhanghai.android.files.util.valueCompat

/**
 * pCloud's OAuth 2.0 "token" flow: the browser shows pCloud's own sign-in page and returns to a
 * redirect address with the access token in the URL fragment. Matriarch never sees the password,
 * and the app's client secret is not needed.
 *
 * Two redirect addresses are registered in the pCloud app. Many browsers do not hand a custom
 * scheme to an app when pCloud answers with a link instead of a real redirect, so the first choice
 * is [LOOPBACK_REDIRECT_URI]: for a few minutes Matriarch listens on the phone itself, and the page
 * it serves passes the fragment (which a server does not get to see) on to it. The custom scheme
 * ([SCHEME_REDIRECT_URI], PCloudRedirectActivity) is the fallback when the port is taken.
 */
object PCloudSignIn {
    private const val CLIENT_ID = "IAcczVD5D0Y"
    private const val PORT = 38257
    const val LOOPBACK_REDIRECT_URI = "http://localhost:$PORT/pcloud"
    const val SCHEME_REDIRECT_URI = "io.matriarch.files://pcloud"

    /** The two API servers; the token is only ever sent to one of them. */
    val API_HOSTS = listOf("api.pcloud.com", "eapi.pcloud.com")

    private const val PREFERENCES = "pcloud_sign_in"
    private const val KEY_STATE = "state"
    private const val SERVER_LIFETIME_MILLIS = 5 * 60 * 1000L

    private val preferences
        get() = application.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    private val mainHandler = Handler(Looper.getMainLooper())

    private var server: ServerSocket? = null

    /** The page to open in the browser; remembers a random state to check on return. */
    fun createAuthorizeUri(): Uri {
        val state = ByteArray(16).also { SecureRandom().nextBytes(it) }
            .joinToString("") { "%02x".format(it) }
        preferences.edit { putString(KEY_STATE, state) }
        val redirectUri = if (startServer()) {
            // Keep the app from being frozen while the browser is in front.
            ContextCompat.startForegroundService(
                application, Intent(application, PCloudSignInService::class.java)
            )
            LOOPBACK_REDIRECT_URI
        } else {
            SCHEME_REDIRECT_URI
        }
        return Uri.Builder()
            .scheme("https")
            .authority("my.pcloud.com")
            .path("/oauth2/authorize")
            .appendQueryParameter("client_id", CLIENT_ID)
            .appendQueryParameter("response_type", "token")
            .appendQueryParameter("redirect_uri", redirectUri)
            .appendQueryParameter("state", state)
            .build()
    }

    /** Listens for the browser's return; false if the port is not available. */
    @Synchronized
    private fun startServer(): Boolean {
        server?.close()
        val serverSocket = try {
            ServerSocket(PORT, 4, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
        } catch (e: IOException) {
            return false
        }
        server = serverSocket
        thread {
            val deadline = System.currentTimeMillis() + SERVER_LIFETIME_MILLIS
            try {
                serverSocket.soTimeout = 1000
                while (!serverSocket.isClosed && System.currentTimeMillis() < deadline) {
                    val socket = try {
                        serverSocket.accept()
                    } catch (e: java.net.SocketTimeoutException) {
                        continue
                    }
                    socket.use { if (handle(it)) return@thread }
                }
            } catch (e: IOException) {
                // Closed by the next sign-in.
            } finally {
                synchronized(this) { if (server === serverSocket) server = null }
                serverSocket.close()
                // A newer sign-in keeps the service for itself.
                if (synchronized(this) { server == null }) {
                    application.stopService(Intent(application, PCloudSignInService::class.java))
                }
            }
        }
        return true
    }

    /** Answers one request; true when the token has been received and the server can stop. */
    private fun handle(socket: java.net.Socket): Boolean {
        socket.soTimeout = 5000
        val input = socket.getInputStream().buffered()
        val requestLine = readLine(input) ?: return false
        var contentLength = 0
        while (true) {
            val line = readLine(input) ?: return false
            if (line.isEmpty()) {
                break
            }
            if (line.startsWith("Content-Length:", ignoreCase = true)) {
                contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
            }
        }
        val output = socket.getOutputStream()
        if (requestLine.startsWith("POST /token") && contentLength in 1..4096) {
            val body = String(ByteArray(contentLength).also { input.readNBytesCompat(it) })
            respond(output, "text/plain", "ok")
            thread { complete(body) }
            return true
        }
        if (requestLine.startsWith("GET /pcloud")) {
            respond(output, "text/html; charset=utf-8", PAGE)
            return false
        }
        respond(output, "text/plain", "", "404 Not Found")
        return false
    }

    private fun readLine(input: java.io.InputStream): String? {
        val line = StringBuilder()
        while (true) {
            val byte = input.read()
            if (byte == -1) {
                return if (line.isEmpty()) null else line.toString()
            }
            if (byte == '\n'.code) {
                return line.toString().trimEnd('\r')
            }
            line.append(byte.toChar())
        }
    }

    private fun java.io.InputStream.readNBytesCompat(buffer: ByteArray) {
        var total = 0
        while (total < buffer.size) {
            val read = read(buffer, total, buffer.size - total)
            if (read == -1) {
                break
            }
            total += read
        }
    }

    private fun respond(
        output: java.io.OutputStream,
        contentType: String,
        body: String,
        status: String = "200 OK"
    ) {
        val bytes = body.toByteArray()
        output.write(
            ("HTTP/1.1 $status\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n\r\n").toByteArray()
        )
        output.write(bytes)
        output.flush()
    }

    private val PAGE = """
        <!DOCTYPE html><html><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1">
        <title>Matriarch</title></head>
        <body style="font-family: sans-serif; margin: 2em">
        <h2>Matriarch</h2><p id="m">Signing in…</p>
        <script>
        var h = location.hash.substring(1);
        var m = document.getElementById('m');
        if (!h) { m.textContent = 'pCloud did not send an access token.'; }
        else {
          var x = new XMLHttpRequest();
          x.open('POST', '/token');
          x.onload = function() { m.textContent = 'Signed in. You can go back to Matriarch.'; };
          x.onerror = function() { m.textContent = 'Could not reach Matriarch, please try again.'; };
          x.send(h);
        }
        </script></body></html>
    """.trimIndent()

    /** Whether [state] is the one of the sign-in we started; it can be used only once. */
    private fun consumeState(state: String?): Boolean {
        val expected = preferences.getString(KEY_STATE, null)
        preferences.edit { remove(KEY_STATE) }
        return expected != null && expected == state
    }

    /**
     * Takes what pCloud sent back (the fragment or query of the redirect) and adds the account.
     * Blocks, so not for the main thread. Returns the account, or throws with the reason.
     */
    @Throws(IOException::class)
    fun addAccount(response: String): PCloudAccount {
        val parameters = Uri.parse("http://localhost/?$response")
        val token = parameters.getQueryParameter("access_token")
        val host = parameters.getQueryParameter("hostname")
        if (token == null || host == null) {
            throw IOException(parameters.getQueryParameter("error_description").orEmpty())
        }
        if (!consumeState(parameters.getQueryParameter("state"))) {
            throw IOException(application.getString(R.string.storage_pcloud_sign_in_state))
        }
        // Never send the token anywhere else than to pCloud.
        if (host !in API_HOSTS) {
            throw IOException(host)
        }
        val (userId, email) = PCloudClient.userInfo(host, token)
        val authority = PCloudAuthority(host, userId)
        val existing = Settings.STORAGES.valueCompat
            .firstOrNull { it is PCloudAccount && it.authority == authority }
        val account = PCloudAccount(existing?.id, existing?.customName, authority, token, email)
        mainHandler.post { Storages.addOrReplace(account) }
        return account
    }

    /** [addAccount] with the answer as toasts, for the loopback server. */
    private fun complete(response: String) {
        try {
            val account = addAccount(response)
            toast(application.getString(R.string.storage_pcloud_added_format, account.email))
        } catch (e: IOException) {
            toast(application.getString(R.string.storage_pcloud_sign_in_failed_format, e.message.orEmpty()))
        }
    }

    private fun toast(text: String) {
        mainHandler.post { Toast.makeText(application, text, Toast.LENGTH_LONG).show() }
    }
}
