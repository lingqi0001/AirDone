package com.todo.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec

/**
 * Offline, per-device license gate (Ed25519 signatures).
 *
 * Device ID: on first launch the app creates an EC key pair inside Android Keystore (the private
 * half never leaves secure hardware). Device ID = SHA-256(device public key). It is shown to the
 * user, who sends it to the owner.
 *
 * The owner signs a license with the private key that stays offline (keygen/license.mjs). The app
 * holds only the PUBLIC key: it can verify licenses but never mint one, and a license for one
 * device is rejected on every other.
 *
 * License bytes (84):
 *   ver(1)=2 | deviceId(10) | issuedAt unix secs BE(4) | redeemHours(1) | expiry unix secs BE(4) | sig(64)
 *   redeemHours: the code may only be redeemed within this many hours of issuedAt (24).
 *   expiry: end of the license itself; 0 = permanent.
 * Signed message: "CXQD-LIC-v2" + the first 20 bytes.
 */
internal object AccessGate {
    private val PUBLIC_KEY = byteArrayOf(
        2, 9, -44, 124, 13, -34, 34, -95, -80, -97, 37, 104, 14, 47, 104, 28,
        93, -119, -100, -103, 114, 86, 112, -68, 79, 53, 79, 52, 34, 49, -96, -61,
    )
    private val DOMAIN = "CXQD-LIC-v2".toByteArray()
    private const val KS_ALIAS = "cx_device_key"
    private const val PREFS = "cx_gate"
    private const val KEY_LICENSE = "lic"
    private const val KEY_LAST_SEEN = "seen"
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
    private const val CLOCK_SKEW_SECONDS = 3600L

    enum class Result { Valid, Malformed, BadSignature, WrongDevice, RedeemWindowClosed, NotYetIssued, Expired }

    private fun b32encode(data: ByteArray): String {
        val sb = StringBuilder()
        var bits = 0
        var value = 0
        for (byte in data) {
            value = (value shl 8) or (byte.toInt() and 0xFF)
            bits += 8
            while (bits >= 5) { sb.append(ALPHABET[(value shr (bits - 5)) and 31]); bits -= 5 }
        }
        if (bits > 0) sb.append(ALPHABET[(value shl (5 - bits)) and 31])
        return sb.toString()
    }

    private fun b32decode(input: String): ByteArray {
        val out = ArrayList<Byte>()
        var bits = 0
        var value = 0
        for (ch in input.uppercase()) {
            val v = ALPHABET.indexOf(ch)
            if (v < 0) continue // dashes, spaces, newlines from copy/paste
            value = (value shl 5) or v
            bits += 5
            if (bits >= 8) { out.add(((value shr (bits - 8)) and 0xFF).toByte()); bits -= 8 }
        }
        return out.toByteArray()
    }

    /** Creates the Keystore key pair on first use, then returns SHA-256(public key). */
    private fun deviceBytes(): ByteArray {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(KS_ALIAS)) {
            val gen = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore")
            gen.initialize(
                KeyGenParameterSpec.Builder(KS_ALIAS, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build(),
            )
            gen.generateKeyPair()
        }
        val pub = ks.getCertificate(KS_ALIAS).publicKey.encoded
        return MessageDigest.getInstance("SHA-256").digest(pub).copyOf(10)
    }

    /** Device ID shown to the user, e.g. `ABCD-EFGH-IJKL-MNOP`. First 80 bits of SHA-256(public key). */
    @Suppress("UNUSED_PARAMETER")
    fun deviceId(context: Context): String = b32encode(deviceBytes()).chunked(4).joinToString("-")

    private fun be32(b: ByteArray, from: Int): Long =
        (0 until 4).fold(0L) { acc, i -> (acc shl 8) or (b[from + i].toLong() and 0xFF) }

    /**
     * [atRedeem] true: also enforce the 24 h redeem window (only when the user pastes the code).
     * Launch-time checks pass false: once redeemed, only the license expiry matters.
     */
    internal fun check(device: ByteArray, license: String, nowMillis: Long, atRedeem: Boolean): Result {
        val raw = b32decode(license)
        if (raw.size != 84 || raw[0].toInt() != 2) return Result.Malformed
        if (!Ed25519.verify(PUBLIC_KEY, DOMAIN + raw.copyOfRange(0, 20), raw.copyOfRange(20, 84))) return Result.BadSignature
        if (!MessageDigest.isEqual(device, raw.copyOfRange(1, 11))) return Result.WrongDevice
        val now = nowMillis / 1000
        val issuedAt = be32(raw, 11)
        val redeemSeconds = (raw[15].toLong() and 0xFF) * 3600
        val expiry = be32(raw, 16)
        if (atRedeem) {
            if (now + CLOCK_SKEW_SECONDS < issuedAt) return Result.NotYetIssued
            if (now > issuedAt + redeemSeconds) return Result.RedeemWindowClosed
        }
        if (expiry != 0L && now > expiry) return Result.Expired
        return Result.Valid
    }

    /**
     * Release builds only: the APK must be signed with our single release certificate. A repackaged
     * copy signed with any other key fails here. Debug/demo builds leave the expected hash empty.
     */
    private fun signatureOk(context: Context): Boolean {
        val expected = BuildConfig.RELEASE_CERT_SHA256
        if (expected.isEmpty()) return true
        return runCatching {
            val info = context.packageManager.getPackageInfo(
                context.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES,
            )
            val signers = info.signingInfo?.apkContentsSigners ?: return false
            signers.size == 1 && MessageDigest.getInstance("SHA-256").digest(signers[0].toByteArray())
                .joinToString("") { "%02X".format(it) } in expected.split(',')
        }.getOrDefault(false)
    }

    /** Re-verifies the stored license on every launch; also rejects a clock set back more than a day. */
    fun isUnlocked(context: Context): Boolean {
        if (!signatureOk(context)) return false
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val license = p.getString(KEY_LICENSE, null) ?: return false
        val now = System.currentTimeMillis()
        val seen = p.getLong(KEY_LAST_SEEN, 0L)
        if (now + 24 * 3600_000L < seen) return false
        if (check(deviceBytes(), license, now, atRedeem = false) != Result.Valid) return false
        if (now > seen) p.edit().putLong(KEY_LAST_SEEN, now).apply()
        return true
    }

    fun redeem(context: Context, license: String): Result {
        if (!signatureOk(context)) return Result.BadSignature
        val r =check(deviceBytes(), license, System.currentTimeMillis(), atRedeem = true)
        if (r == Result.Valid) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_LICENSE, license)
                .putLong(KEY_LAST_SEEN, System.currentTimeMillis())
                .apply()
        }
        return r
    }
}
