package com.lockedin.morning.core

import java.math.BigInteger
import java.security.MessageDigest

/**
 * Ed25519 signature check (RFC 8032, section 6 reference code).
 * Android has Ed25519 only from API 33; the app supports API 26, so this small version is used.
 * It only verifies, it holds no secrets, so constant time is not needed.
 */
object Ed25519 {
    private val TWO: BigInteger = BigInteger.valueOf(2) // BigInteger.TWO needs API 33
    private val P: BigInteger = TWO.pow(255) - BigInteger.valueOf(19)
    private val Q: BigInteger = TWO.pow(252) + BigInteger("27742317777372353535851937790883648493")
    private val D: BigInteger = (BigInteger.valueOf(-121665) * inv(BigInteger.valueOf(121666))).mod(P)
    private val SQRT_M1: BigInteger = TWO.modPow((P - BigInteger.ONE) / BigInteger.valueOf(4), P)
    private val G: Array<BigInteger> by lazy {
        val y = (BigInteger.valueOf(4) * inv(BigInteger.valueOf(5))).mod(P)
        val x = recoverX(y, 0)!!
        arrayOf(x, y, BigInteger.ONE, (x * y).mod(P))
    }

    private fun inv(x: BigInteger) = x.modPow(P - TWO, P)

    private fun add(a: Array<BigInteger>, b: Array<BigInteger>): Array<BigInteger> {
        val pa = ((a[1] - a[0]) * (b[1] - b[0])).mod(P)
        val pb = ((a[1] + a[0]) * (b[1] + b[0])).mod(P)
        val pc = (TWO * a[3] * b[3] * D).mod(P)
        val pd = (TWO * a[2] * b[2]).mod(P)
        val e = pb - pa; val f = pd - pc; val g = pd + pc; val h = pb + pa
        return arrayOf((e * f).mod(P), (g * h).mod(P), (f * g).mod(P), (e * h).mod(P))
    }

    private fun mul(s0: BigInteger, p0: Array<BigInteger>): Array<BigInteger> {
        var s = s0; var p = p0
        var q = arrayOf(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)
        while (s.signum() > 0) {
            if (s.testBit(0)) q = add(q, p)
            p = add(p, p)
            s = s.shiftRight(1)
        }
        return q
    }

    private fun equal(a: Array<BigInteger>, b: Array<BigInteger>) =
        (a[0] * b[2] - b[0] * a[2]).mod(P).signum() == 0 && (a[1] * b[2] - b[1] * a[2]).mod(P).signum() == 0

    private fun recoverX(y: BigInteger, sign: Int): BigInteger? {
        if (y >= P) return null
        val x2 = ((y * y - BigInteger.ONE) * inv(D * y * y + BigInteger.ONE)).mod(P)
        if (x2.signum() == 0) return if (sign == 1) null else BigInteger.ZERO
        var x = x2.modPow((P + BigInteger.valueOf(3)) / BigInteger.valueOf(8), P)
        if ((x * x - x2).mod(P).signum() != 0) x = (x * SQRT_M1).mod(P)
        if ((x * x - x2).mod(P).signum() != 0) return null
        if ((if (x.testBit(0)) 1 else 0) != sign) x = P - x
        return x
    }

    private fun le(b: ByteArray) = BigInteger(1, b.reversedArray())

    private fun decompress(s: ByteArray): Array<BigInteger>? {
        if (s.size != 32) return null
        var y = le(s)
        val sign = if (y.testBit(255)) 1 else 0
        y = y.clearBit(255)
        val x = recoverX(y, sign) ?: return null
        return arrayOf(x, y, BigInteger.ONE, (x * y).mod(P))
    }

    /** True if [sig] is a valid signature of [msg] by the 32-byte public key [pub]. */
    fun verify(pub: ByteArray, msg: ByteArray, sig: ByteArray): Boolean {
        if (pub.size != 32 || sig.size != 64) return false
        val a = decompress(pub) ?: return false
        val rs = sig.copyOfRange(0, 32)
        val r = decompress(rs) ?: return false
        val s = le(sig.copyOfRange(32, 64))
        if (s >= Q) return false
        val h = le(MessageDigest.getInstance("SHA-512").digest(rs + pub + msg)).mod(Q)
        return equal(mul(s, G), add(r, mul(h, a)))
    }
}
