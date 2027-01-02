package com.moss.notes.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import uniffi.quince_mobile.SecretStore
import java.io.File
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Ported from Skykeep's KeystoreSecrets: seals each engine secret with AES-256-GCM under a key
 * kept inside Android Keystore and bound to its service/name via AAD.
 */
class KeystoreSecrets(context: Context) : SecretStore {
    private val dir = File(context.noBackupFilesDir, "secrets").apply { mkdirs() }
    private val lock = Any()

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    private fun file(service: String, name: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$service\u0000$name".toByteArray(Charsets.UTF_8))
        return File(dir, Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP))
    }

    override fun get(service: String, name: String): String? = synchronized(lock) {
        val f = file(service, name)
        if (!f.exists()) return null
        val bytes = f.readBytes()
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV))
        cipher.updateAAD("$service\u0000$name".toByteArray(Charsets.UTF_8))
        String(cipher.doFinal(bytes, IV, bytes.size - IV), Charsets.UTF_8)
    }

    override fun set(service: String, name: String, value: String) = synchronized(lock) {
        val cipher = Cipher.getInstance(TRANSFORM)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD("$service\u0000$name".toByteArray(Charsets.UTF_8))
        val sealed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val f = file(service, name)
        val tmp = File(dir, f.name + ".part")
        tmp.writeBytes(sealed)
        if (!tmp.renameTo(f)) throw IOException("Could not save secret")
    }

    override fun delete(service: String, name: String) = synchronized(lock) {
        file(service, name).delete()
        Unit
    }

    private companion object {
        const val ALIAS = "notes-skykeep-secrets"
        const val TRANSFORM = "AES/GCM/NoPadding"
        const val IV = 12
    }
}
