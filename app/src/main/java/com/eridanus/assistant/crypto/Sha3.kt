package com.eridanus.assistant.crypto

/**
 * Pure-Kotlin NIST FIPS-202 SHA3-256 (Keccak-f[1600], domain suffix 0x06).
 * Matches Eridanus WebUI Next (`js-sha3` sha3_256) and Python `hashlib.sha3_256`
 * across all Android API levels (API 24+).
 */
object Sha3 {

    private const val RATE_BYTES = 136 // 1088 bits for SHA3-256
    private const val OUTPUT_BYTES = 32

    private val ROUND_CONSTANTS = longArrayOf(
        0x0000000000000001L, 0x0000000000008082L, -0x7fffffffffff7f76L, -0x7fffffff7fff8000L,
        0x000000000000808BL, 0x0000000080000001L, -0x7fffffff7fff7f7FL, -0x7fffffffffff7FF7L,
        0x000000000000008AL, 0x0000000000000088L, 0x0000000080008009L, 0x000000008000000AL,
        0x000000008000808BL, -0x7fffffffffffff75L, -0x7fffffffffff7f77L, -0x7fffffffffff7FFD,
        -0x7fffffffffff7FFEL, -0x7fffffffffffff80L, 0x000000000000800AL, -0x7fffffff7ffffff6L,
        -0x7fffffff7fff7f7FL, -0x7fffffffffff7f80L, 0x0000000080000001L, -0x7fffffff7fff7ff8L
    )

    private val ROTATION_OFFSETS = intArrayOf(
        0, 1, 62, 28, 27,
        36, 44, 6, 55, 20,
        3, 10, 43, 25, 39,
        41, 45, 15, 21, 8,
        18, 2, 61, 56, 14
    )

    fun sha3_256Bytes(input: ByteArray): ByteArray {
        val state = LongArray(25)
        var offset = 0

        // Absorb full blocks
        while (input.size - offset >= RATE_BYTES) {
            absorbBlock(state, input, offset)
            keccakF1600(state)
            offset += RATE_BYTES
        }

        // Pad remaining bytes with FIPS-202 SHA-3 domain delimiter 0x06 ... 0x80
        val block = ByteArray(RATE_BYTES)
        val remaining = input.size - offset
        if (remaining > 0) {
            System.arraycopy(input, offset, block, 0, remaining)
        }
        block[remaining] = (block[remaining].toInt() xor 0x06).toByte()
        block[RATE_BYTES - 1] = (block[RATE_BYTES - 1].toInt() xor 0x80).toByte()

        absorbBlock(state, block, 0)
        keccakF1600(state)

        // Squeeze 32 bytes (little-endian lanes)
        val output = ByteArray(OUTPUT_BYTES)
        for (i in 0 until OUTPUT_BYTES / 8) {
            val lane = state[i]
            val base = i * 8
            for (b in 0 until 8) {
                output[base + b] = ((lane ushr (8 * b)) and 0xFFL).toByte()
            }
        }
        return output
    }

    fun sha3_256(text: String): String {
        val digest = sha3_256Bytes(text.toByteArray(Charsets.UTF_8))
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append(HEX_CHARS[v ushr 4])
            sb.append(HEX_CHARS[v and 0x0F])
        }
        return sb.toString()
    }

    private const val HEX_CHARS = "0123456789abcdef"

    private fun absorbBlock(state: LongArray, block: ByteArray, offset: Int) {
        for (i in 0 until RATE_BYTES / 8) {
            val base = offset + i * 8
            var lane = 0L
            for (b in 0 until 8) {
                lane = lane or ((block[base + b].toLong() and 0xFFL) shl (8 * b))
            }
            state[i] = state[i] xor lane
        }
    }

    private fun keccakF1600(state: LongArray) {
        val c = LongArray(5)
        val d = LongArray(5)
        val b = LongArray(25)

        for (round in 0 until 24) {
            // Theta
            for (x in 0 until 5) {
                c[x] = state[x] xor state[x + 5] xor state[x + 10] xor state[x + 15] xor state[x + 20]
            }
            for (x in 0 until 5) {
                d[x] = c[(x + 4) % 5] xor java.lang.Long.rotateLeft(c[(x + 1) % 5], 1)
            }
            for (y in 0 until 5) {
                val row = y * 5
                for (x in 0 until 5) {
                    state[row + x] = state[row + x] xor d[x]
                }
            }

            // Rho and Pi
            for (y in 0 until 5) {
                for (x in 0 until 5) {
                    val idx = x + 5 * y
                    val newX = y
                    val newY = (2 * x + 3 * y) % 5
                    b[newX + 5 * newY] = java.lang.Long.rotateLeft(state[idx], ROTATION_OFFSETS[idx])
                }
            }

            // Chi
            for (y in 0 until 5) {
                val row = y * 5
                for (x in 0 until 5) {
                    state[row + x] = b[row + x] xor (b[row + ((x + 1) % 5)].inv() and b[row + ((x + 2) % 5)])
                }
            }

            // Iota
            state[0] = state[0] xor ROUND_CONSTANTS[round]
        }
    }
}
