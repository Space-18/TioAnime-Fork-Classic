package com.axiel7.tioanime3.utils

import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts the stored credentials (email/password) with an AES-256-GCM key kept in the Android
 * Keystore. The key never leaves the device and is not included in backups, so a restored backup
 * (or a copied prefs file) can't be decrypted: the user just has to log in again.
 *
 * Stored format: "enc1:" + base64(iv + ciphertext). Values without the prefix are legacy plaintext
 * (migrated on the next save). On API < 23 (no Keystore AES) values stay in plaintext.
 */
object CredentialCipher {

    private const val PREFIX = "enc1:"
    private const val ALIAS = "tioanime_credentials"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"

    fun isEncrypted(value: String?) = value?.startsWith(PREFIX) == true

    fun encrypt(plain: String?): String? {
        if (plain.isNullOrEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return plain
        return runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key())
            PREFIX + Base64.encodeToString(cipher.iv + cipher.doFinal(plain.toByteArray()), Base64.NO_WRAP)
        }.onFailure { Log.e("CredentialCipher", "encrypt failed", it) }.getOrNull()
    }

    /** Returns null when the value can't be decrypted (e.g. restored from another device). */
    fun decrypt(stored: String?): String? {
        if (stored.isNullOrEmpty() || !isEncrypted(stored)) return stored // legacy plaintext / empty
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return null
        return runCatching {
            val bytes = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
            String(cipher.doFinal(bytes, 12, bytes.size - 12))
        }.onFailure { Log.e("CredentialCipher", "decrypt failed") }.getOrNull()
    }

    @androidx.annotation.RequiresApi(Build.VERSION_CODES.M)
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
