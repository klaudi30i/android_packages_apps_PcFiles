package org.lineageos.pcfiles.shares

import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Passwords of the saved connections, encrypted with an AES-256 key that never leaves the Android Keystore
 * (AES/GCM, the connection's id as associated data). Only the encrypted text is written to the preferences.
 */
class ShareVault(private val prefs: SharedPreferences) {
    fun seal(id: String, password: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        cipher.updateAAD(id.toByteArray())
        val sealed = cipher.iv + cipher.doFinal(password.toByteArray(Charsets.UTF_8))
        prefs.edit().putString(entry(id), Base64.encodeToString(sealed, Base64.NO_WRAP)).apply()
    }

    /** The password, or an empty text when none is saved or the key is gone (the person is asked again). */
    fun open(id: String): String {
        val sealed = prefs.getString(entry(id), null)?.let { Base64.decode(it, Base64.NO_WRAP) } ?: return ""
        if (sealed.size <= IV_BYTES) return ""
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, sealed, 0, IV_BYTES))
            cipher.updateAAD(id.toByteArray())
            String(cipher.doFinal(sealed, IV_BYTES, sealed.size - IV_BYTES), Charsets.UTF_8)
        }.getOrDefault("")
    }

    fun has(id: String): Boolean = prefs.contains(entry(id))

    fun remove(id: String) = prefs.edit().remove(entry(id)).apply()

    private fun entry(id: String) = "secret.$id"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val PROVIDER = "AndroidKeyStore"
        const val ALIAS = "pcfiles.shares"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
