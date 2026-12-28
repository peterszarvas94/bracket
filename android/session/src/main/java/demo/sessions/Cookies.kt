package demo.sessions

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.net.CookieManager
import java.net.HttpCookie
import java.net.URI
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal const val ORIGIN = "http://${BuildConfig.HOST}:8792"

// This host has one origin and Bandcash sets one persistent, root-scoped
// session cookie at login. Let the server issue fresh CSRF cookies on GET.
internal class Cookies(context: Context) : CookieManager() {
    private val uri = URI("$ORIGIN/")
    private val file = File(context.noBackupFilesDir, "session")
    private val key by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey("session", null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("session", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").build())
            generateKey()
        }
    }

    fun writeHeaders(): Map<String, String> {
        val csrf = cookieStore.get(uri).first { it.name == "_csrf" }
        return mapOf("Origin" to ORIGIN, "X-CSRF-Token" to csrf.value)
    }

    fun remember() {
        val session = cookieStore.get(uri).first { it.name == "session" }
        if (session.maxAge <= 0) return
        val expires = System.currentTimeMillis() / 1000 + session.maxAge
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        file.writeBytes(cipher.iv + cipher.doFinal("$expires:${session.value}".toByteArray()))
    }

    fun restore() {
        if (!file.exists()) return
        runCatching {
            val bytes = file.readBytes()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
            val saved = cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
            val remaining = saved.substringBefore(':').toLong() - System.currentTimeMillis() / 1000
            require(remaining > 0)
            cookieStore.add(uri, HttpCookie("session", saved.substringAfter(':')).apply {
                path = "/"
                domain = uri.host
                version = 0
                maxAge = remaining
                isHttpOnly = true
            })
        }.onFailure { forget() }
    }

    fun forget() {
        cookieStore.removeAll()
        file.delete()
    }
}
