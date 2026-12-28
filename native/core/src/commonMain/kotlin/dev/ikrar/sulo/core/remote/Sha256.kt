package dev.ikrar.sulo.core.remote

// Written out because common Kotlin has no digest. It notices that a public file changed, and that a
// picture of the sky is the one the config names. No secret is protected with it. 1.2.0 stored the same digest, so an updated app does not take an old file for a new one.

private val START = longArrayOf(
    0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19,
)

private val ROUND = longArrayOf(
    0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
    0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
    0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
    0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
    0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
    0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
    0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
    0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
)

private const val BLOCK = 64

internal fun sha256Hex(text: String): String = sha256Hex(text.encodeToByteArray())

internal fun sha256Hex(bytes: ByteArray): String {
    val state = IntArray(8) { START[it].toInt() }
    val padded = pad(bytes)
    for (start in padded.indices step BLOCK) addBlock(state, padded, start)
    return state.joinToString("") { it.toUInt().toString(16).padStart(8, '0') }
}

/** The bytes, one set bit, zeros, and the length in bits in the last eight bytes. */
private fun pad(bytes: ByteArray): ByteArray {
    val out = bytes.copyOf((bytes.size + 8) / BLOCK * BLOCK + BLOCK)
    out[bytes.size] = 0x80.toByte()
    val bits = bytes.size * 8L
    for (i in 0 until 8) out[out.size - 1 - i] = (bits ushr (8 * i)).toByte()
    return out
}

private fun addBlock(state: IntArray, bytes: ByteArray, start: Int) {
    val words = IntArray(BLOCK)
    for (i in 0 until 16) words[i] = (0 until 4).fold(0) { word, k -> (word shl 8) or (bytes[start + 4 * i + k].toInt() and 0xff) }
    for (i in 16 until BLOCK) {
        val near = words[i - 15].let { it.rotateRight(7) xor it.rotateRight(18) xor (it ushr 3) }
        val far = words[i - 2].let { it.rotateRight(17) xor it.rotateRight(19) xor (it ushr 10) }
        words[i] = words[i - 16] + near + words[i - 7] + far
    }
    val v = state.copyOf()
    for (i in 0 until BLOCK) {
        val mixE = v[4].rotateRight(6) xor v[4].rotateRight(11) xor v[4].rotateRight(25)
        val choice = (v[4] and v[5]) xor (v[4].inv() and v[6])
        val first = v[7] + mixE + choice + ROUND[i].toInt() + words[i]
        val mixA = v[0].rotateRight(2) xor v[0].rotateRight(13) xor v[0].rotateRight(22)
        val majority = (v[0] and v[1]) xor (v[0] and v[2]) xor (v[1] and v[2])
        for (k in 7 downTo 1) v[k] = v[k - 1]
        v[4] += first
        v[0] = first + mixA + majority
    }
    for (k in state.indices) state[k] += v[k]
}
