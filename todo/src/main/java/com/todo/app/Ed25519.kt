package com.todo.app

import java.math.BigInteger
import java.security.MessageDigest

/**
 * Minimal Ed25519 *verification* (RFC 8032). The app only ever verifies; it holds no private key.
 * Pure BigInteger affine arithmetic: one verify is a few hundred modular inverses, a few ms.
 */
internal object Ed25519 {
    private val P = BigInteger.ONE.shiftLeft(255) - BigInteger.valueOf(19)
    private val L = BigInteger.ONE.shiftLeft(252) + BigInteger("27742317777372353535851937790883648493")
    private val D = (BigInteger.valueOf(-121665) * BigInteger.valueOf(121666).modInverse(P)).mod(P)
    private val SQRT_M1 = BigInteger.valueOf(2).modPow((P - BigInteger.ONE).shiftRight(2), P)

    private class Pt(val x: BigInteger, val y: BigInteger)

    private val IDENTITY = Pt(BigInteger.ZERO, BigInteger.ONE)
    private val BASE: Pt = run {
        val y = (BigInteger.valueOf(4) * BigInteger.valueOf(5).modInverse(P)).mod(P)
        Pt(recoverX(y, 0)!!, y)
    }

    private fun mulP(a: BigInteger, b: BigInteger) = (a * b).mod(P)

    private fun recoverX(y: BigInteger, sign: Int): BigInteger? {
        if (y >= P) return null
        val y2 = mulP(y, y)
        val x2 = mulP(y2 - BigInteger.ONE, (mulP(D, y2) + BigInteger.ONE).modInverse(P))
        if (x2.signum() == 0) return if (sign == 1) null else BigInteger.ZERO
        var x = x2.modPow((P + BigInteger.valueOf(3)).shiftRight(3), P)
        if ((mulP(x, x) - x2).mod(P).signum() != 0) x = mulP(x, SQRT_M1)
        if ((mulP(x, x) - x2).mod(P).signum() != 0) return null
        if (x.testBit(0) != (sign == 1)) x = P - x
        return x
    }

    /** Complete twisted-Edwards addition (a = -1) in affine coordinates. */
    private fun add(a: Pt, b: Pt): Pt {
        val xx = mulP(a.x, b.x)
        val yy = mulP(a.y, b.y)
        val dxy = mulP(D, mulP(xx, yy))
        val x3 = mulP((mulP(a.x, b.y) + mulP(b.x, a.y)), (BigInteger.ONE + dxy).mod(P).modInverse(P))
        val y3 = mulP((yy + xx).mod(P), (BigInteger.ONE - dxy).mod(P).modInverse(P))
        return Pt(x3, y3)
    }

    private fun mul(p: Pt, k: BigInteger): Pt {
        var r = IDENTITY
        var q = p
        for (i in 0 until k.bitLength()) {
            if (k.testBit(i)) r = add(r, q)
            q = add(q, q)
        }
        return r
    }

    private fun leInt(b: ByteArray, from: Int, len: Int): BigInteger =
        BigInteger(1, ByteArray(len) { b[from + len - 1 - it] })

    private fun decode(b: ByteArray, from: Int): Pt? {
        val raw = leInt(b, from, 32)
        val sign = if (raw.testBit(255)) 1 else 0
        val y = raw.clearBit(255)
        val x = recoverX(y, sign) ?: return null
        return Pt(x, y)
    }

    fun verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        if (publicKey.size != 32 || signature.size != 64) return false
        val a = decode(publicKey, 0) ?: return false
        val r = decode(signature, 0) ?: return false
        val s = leInt(signature, 32, 32)
        if (s >= L) return false
        val sha = MessageDigest.getInstance("SHA-512")
        sha.update(signature, 0, 32)
        sha.update(publicKey)
        sha.update(message)
        val h = leInt(sha.digest(), 0, 64).mod(L)
        val left = mul(BASE, s)
        val right = add(r, mul(a, h))
        return left.x == right.x && left.y == right.y
    }
}
