package com.todo.app

import com.todo.app.AccessGate.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessGateTest {
    private fun hex(s: String) = ByteArray(s.length / 2) { s.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    private fun b32(s: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val out = ArrayList<Byte>()
        var bits = 0
        var v = 0
        for (c in s) {
            val i = alphabet.indexOf(c)
            if (i < 0) continue
            v = (v shl 5) or i
            bits += 5
            if (bits >= 8) { out.add(((v shr (bits - 8)) and 0xFF).toByte()); bits -= 8 }
        }
        return out.toByteArray()
    }

    // --- RFC 8032 section 7.1 test vectors (validates the hand-written verifier) ---

    @Test fun rfc8032Vector1() {
        val pk = hex("d75a980182b10ab7d54bfed3c964073a0ee172f3daa62325af021a68f707511a")
        val sig = hex(
            "e5564300c360ac729086e2cc806e828a84877f1eb8e5d974d873e065224901555fb8821590a33bacc61e39701cf9b46bd25bf5f0595bbe24655141438e7a100b",
        )
        assertTrue(Ed25519.verify(pk, ByteArray(0), sig))
        assertFalse(Ed25519.verify(pk, byteArrayOf(0), sig))
    }

    @Test fun rfc8032Vector2() {
        val pk = hex("3d4017c3e843895a92b70aa74d1b7ebc9c982ccf2ec4968cc0cd55f12af4660c")
        val sig = hex(
            "92a009a9f0d4cab8720e820b5f642540a2b27b5416503f8fb3762223ebdb69da085ac1e43e15996e458f3613d0f11d8c387b2eaeb4302aeeb00d291612bb0c00",
        )
        assertTrue(Ed25519.verify(pk, byteArrayOf(0x72), sig))
        val bad = sig.copyOf().also { it[10] = (it[10].toInt() xor 1).toByte() }
        assertFalse(Ed25519.verify(pk, byteArrayOf(0x72), bad))
    }

    // --- Licenses really signed by keygen/license.mjs (issued 2026-11-29, device ABCD-EFGH-IJKL-MNOP) ---

    private val device = b32("ABCDEFGHIJKLMNOP")
    private val issued = 1795999845L * 1000
    private val hour = 3600_000L
    private val timed =
        "AIAEIMQU-Y5BFJNRV-Z5VQZSDF-DBVTIVLF-7SG7UN3L-CVX7D4XK-5XONTLV5-DBUEO7NZ-Y2LRNINK-SSM6ZO5B-B3CE5P6G-NASJ5TMN-GIKBTHQA-VEYBDNAZ-OYTCDXVT-JHAJJZQJ-AX3MECY"
    private val permanent =
        "AIAEIMQU-Y5BFJNRV-Z5VQZSDF-DAAAAAAA-UAUFLL2D-RZOV7RFO-V2VWACNB-VQ7XHWP3-LUROQR42-LCQJELK5-DE6KDFKZ-JJEFMYYL-U5IEH2CE-7PZAZVA5-5VBCIMEA-75IOTG2K-C24I6AI"

    @Test fun validWithinRedeemWindow() {
        assertEquals(Result.Valid, AccessGate.check(device, timed, issued + hour, atRedeem = true))
        assertEquals(Result.Valid, AccessGate.check(device, permanent, issued + hour, atRedeem = true))
    }

    @Test fun pasteFormattingIsTolerated() {
        val messy = "  " + timed.lowercase().replace("-", " \n")
        assertEquals(Result.Valid, AccessGate.check(device, messy, issued + hour, atRedeem = true))
    }

    @Test fun redeemWindowCloses24hAfterIssue() {
        assertEquals(Result.Valid, AccessGate.check(device, timed, issued + 23 * hour, atRedeem = true))
        assertEquals(Result.RedeemWindowClosed, AccessGate.check(device, timed, issued + 25 * hour, atRedeem = true))
    }

    @Test fun afterRedeemOnlyLicenseExpiryMatters() {
        assertEquals(Result.Valid, AccessGate.check(device, timed, issued + 10 * 24 * hour, atRedeem = false))
        assertEquals(Result.Expired, AccessGate.check(device, timed, issued + 31 * 24 * hour, atRedeem = false))
        assertEquals(Result.Valid, AccessGate.check(device, permanent, issued + 5000 * 24 * hour, atRedeem = false))
    }

    @Test fun otherDeviceIsRejected() {
        val other = device.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        assertEquals(Result.WrongDevice, AccessGate.check(other, timed, issued + hour, atRedeem = true))
    }

    @Test fun tamperingIsRejected() {
        // Flip one character inside the signed expiry field: turn the 30-day license into something else.
        val tampered = timed.replaceFirst("DBVTIVLF", "DAAAAAAA")
        assertEquals(Result.BadSignature, AccessGate.check(device, tampered, issued + hour, atRedeem = true))
        assertEquals(Result.Malformed, AccessGate.check(device, timed.dropLast(8), issued + hour, atRedeem = true))
        assertEquals(Result.Malformed, AccessGate.check(device, "", issued + hour, atRedeem = true))
    }

    @Test fun licenseDatedInTheFutureIsRejected() {
        assertEquals(Result.NotYetIssued, AccessGate.check(device, timed, issued - 5 * hour, atRedeem = true))
    }
}
