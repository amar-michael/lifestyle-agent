package dev.lifestyleagent

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The user's API key, encrypted with a key that never leaves the phone's secure hardware. */
class ModelKey(context: Context) {
    private val prefs = context.getSharedPreferences("model", Context.MODE_PRIVATE)

    val exists: Boolean get() = prefs.contains("key")

    fun read(): String? {
        val (iv, data) = prefs.getString("key", null)?.split(":")?.map { Base64.decode(it, Base64.NO_WRAP) } ?: return null
        return try {
            val cipher = Cipher.getInstance(ALGORITHM).apply { init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, iv)) }
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (e: GeneralSecurityException) {
            null
        }
    }

    fun save(value: String) {
        val cipher = Cipher.getInstance(ALGORITHM).apply { init(Cipher.ENCRYPT_MODE, secret()) }
        val data = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit { putString("key", listOf(cipher.iv, data).joinToString(":") { Base64.encodeToString(it, Base64.NO_WRAP) }) }
    }

    fun delete() = prefs.edit { remove("key") }

    private fun secret(): SecretKey {
        val store = KeyStore.getInstance(STORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, STORE).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val STORE = "AndroidKeyStore"
        const val ALIAS = "model-key"
        const val ALGORITHM = "AES/GCM/NoPadding"
    }
}
