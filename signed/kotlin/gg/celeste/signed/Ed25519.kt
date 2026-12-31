package gg.celeste.signed

import java.math.BigInteger
import java.security.MessageDigest

/** RFC 8032, the check alone: Android has it itself only since version 13. Nothing here is secret, so its time may vary. */
object Ed25519 {
    private val P = BigInteger.ONE.shiftLeft(255) - BigInteger.valueOf(19)
    private val L = BigInteger.ONE.shiftLeft(252) + BigInteger("27742317777372353535851937790883648493")
    private val D = (BigInteger.valueOf(-121665) * BigInteger.valueOf(121666).modInverse(P)).mod(P)
    private val D2 = (D + D).mod(P)
    private val I = BigInteger.valueOf(2).modPow((P - BigInteger.ONE).shiftRight(2), P)
    private val BASE = point(number(ByteArray(32) { if (it == 0) 0x58 else 0x66 }), false)!!
    private val NONE = Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

    private class Point(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger) {
        fun plus(o: Point): Point {
            val a = ((y - x) * (o.y - o.x)).mod(P)
            val b = ((y + x) * (o.y + o.x)).mod(P)
            val c = (t * D2).mod(P) * o.t
            val d = (z * o.z).shiftLeft(1)
            val (e, f, g, h) = listOf(b - a, (d - c).mod(P), (d + c).mod(P), b + a)
            return Point((e * f).mod(P), (g * h).mod(P), (f * g).mod(P), (e * h).mod(P))
        }

        fun minus() = Point(x.negate().mod(P), y, z, t.negate().mod(P))

        fun bytes(): ByteArray {
            val inverse = z.modInverse(P)
            val (ax, ay) = (x * inverse).mod(P) to (y * inverse).mod(P)
            val big = (if (ax.testBit(0)) ay.setBit(255) else ay).toByteArray()
            return ByteArray(32) { if (it < big.size) big[big.size - 1 - it] else 0 }
        }
    }

    private fun number(bytes: ByteArray) = BigInteger(1, bytes.reversedArray())

    private fun point(y: BigInteger, odd: Boolean): Point? {
        if (y >= P) return null
        val y2 = (y * y).mod(P)
        val x2 = ((y2 - BigInteger.ONE) * (D * y2 + BigInteger.ONE).modInverse(P)).mod(P)
        var x = x2.modPow((P + BigInteger.valueOf(3)).shiftRight(3), P)
        if ((x * x).mod(P) != x2) x = (x * I).mod(P)
        if ((x * x).mod(P) != x2 || (x.signum() == 0 && odd)) return null
        if (x.testBit(0) != odd) x = P - x
        return Point(x, y, BigInteger.ONE, (x * y).mod(P))
    }

    fun signed(key: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        if (key.size != 32 || signature.size != 64) return false
        val r = signature.copyOfRange(0, 32)
        val s = number(signature.copyOfRange(32, 64))
        if (s >= L) return false
        val a = number(key).let { point(it.clearBit(255), it.testBit(255)) }?.minus() ?: return false
        val hash = MessageDigest.getInstance("SHA-512").apply { update(r); update(key) }.digest(message)
        val h = number(hash).mod(L)
        val both = BASE.plus(a)
        var sum = NONE
        for (bit in 252 downTo 0) {
            sum = sum.plus(sum)
            val (one, two) = s.testBit(bit) to h.testBit(bit)
            if (one && two) sum = sum.plus(both) else if (one) sum = sum.plus(BASE) else if (two) sum = sum.plus(a)
        }
        return sum.bytes().contentEquals(r)
    }
}
