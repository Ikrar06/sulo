package dev.ikrar.sulo.core.secret

import kotlin.math.abs
import kotlin.math.sin

// Moodle signs its token answer with md5 and common Kotlin has no digest. It protects nothing else in Sulo.

private const val BLOCK = 64
private val SHIFTS = arrayOf(intArrayOf(7, 12, 17, 22), intArrayOf(5, 9, 14, 20), intArrayOf(4, 11, 16, 23), intArrayOf(6, 10, 15, 21))
private val ROUND = IntArray(BLOCK) { (abs(sin(it + 1.0)) * 4_294_967_296.0).toLong().toInt() }
private val START = longArrayOf(0x67452301, 0xefcdab89, 0x98badcfe, 0x10325476)

internal fun md5Hex(text: String): String {
    val bytes = text.encodeToByteArray()
    val padded = bytes.copyOf((bytes.size + 8) / BLOCK * BLOCK + BLOCK)
    padded[bytes.size] = 0x80.toByte()
    for (i in 0 until 8) padded[padded.size - 8 + i] = (bytes.size * 8L ushr (8 * i)).toByte()
    val state = IntArray(4) { START[it].toInt() }
    for (start in padded.indices step BLOCK) addBlock(state, padded, start)
    return state.flatMap { word -> List(4) { (word ushr (8 * it)) and 0xff } }.joinToString("") { it.toString(16).padStart(2, '0') }
}

private fun addBlock(state: IntArray, bytes: ByteArray, start: Int) {
    val words = IntArray(16) { i -> (3 downTo 0).fold(0) { word, k -> (word shl 8) or (bytes[start + 4 * i + k].toInt() and 0xff) } }
    var (a, b, c, d) = state
    for (i in 0 until BLOCK) {
        val (mixed, word) = when (i / 16) {
            0 -> ((b and c) or (b.inv() and d)) to i
            1 -> ((d and b) or (d.inv() and c)) to (5 * i + 1) % 16
            2 -> (b xor c xor d) to (3 * i + 5) % 16
            else -> (c xor (b or d.inv())) to (7 * i) % 16
        }
        val turned = (a + mixed + ROUND[i] + words[word]).rotateLeft(SHIFTS[i / 16][i % 4])
        a = d
        d = c
        c = b
        b += turned
    }
    state[0] += a
    state[1] += b
    state[2] += c
    state[3] += d
}
