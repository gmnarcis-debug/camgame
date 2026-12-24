package com.example.game.lan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Zero-dependency ISO/IEC 18004 QR Code encoder (Byte mode, Error Correction Level L,
 * Versions 1–4 supporting up to 78 UTF-8 bytes — ideal for offline room payloads like
 * `RL1|AB34|192.168.43.1|47820|m123456`).
 */
object SimpleQrEncoder {

    data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewords: Int,
        val ecCodewords: Int,
        val alignmentCenter: Int?
    )

    private val specs = listOf(
        VersionSpec(1, 21, 19, 7, null),
        VersionSpec(2, 25, 34, 10, 18),
        VersionSpec(3, 29, 55, 15, 22),
        VersionSpec(4, 33, 80, 20, 26)
    )

    // Precomputed GF(256) log/exp tables with primitive polynomial 0x11D
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if (x and 0x100 != 0) x = x xor 0x11D
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    /**
     * Generates a square boolean matrix (true = dark module, false = light module).
     * Returns null only if payload exceeds Version 4 Byte-L capacity (78 bytes).
     */
    fun encode(payload: String): Array<BooleanArray>? {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        // Byte mode header (4 bits) + length (8 bits) + data + 4-bit terminator fits if bytes.size <= dataCodewords - 2
        val spec = specs.firstOrNull { bytes.size <= it.dataCodewords - 2 } ?: return null

        val dataBits = buildDataBits(bytes, spec.dataCodewords)
        val dataBytes = IntArray(spec.dataCodewords) { i ->
            var v = 0
            for (b in 0 until 8) {
                v = (v shl 1) or dataBits[i * 8 + b]
            }
            v
        }
        val ecBytes = computeReedSolomon(dataBytes, spec.ecCodewords)
        val fullCodewords = dataBytes + ecBytes
        val allBits = IntArray(fullCodewords.size * 8)
        for (i in fullCodewords.indices) {
            for (b in 0 until 8) {
                allBits[i * 8 + b] = (fullCodewords[i] ushr (7 - b)) and 1
            }
        }

        val n = spec.size
        val base = Array(n) { BooleanArray(n) }
        val isFunction = Array(n) { BooleanArray(n) }

        placeFinderPattern(base, isFunction, 0, 0)
        placeFinderPattern(base, isFunction, n - 7, 0)
        placeFinderPattern(base, isFunction, 0, n - 7)

        // Timing patterns
        for (i in 8 until n - 8) {
            val dark = (i % 2 == 0)
            base[6][i] = dark
            isFunction[6][i] = true
            base[i][6] = dark
            isFunction[i][6] = true
        }

        // Alignment pattern (Versions 2–4 have one at (c, c))
        spec.alignmentCenter?.let { c ->
            placeAlignmentPattern(base, isFunction, c, c)
        }

        // Dark module
        base[4 * spec.version + 9][8] = true
        isFunction[4 * spec.version + 9][8] = true

        // Reserve format info strips
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in 0..7) {
            isFunction[8][n - 1 - i] = true
            if (i < 7) isFunction[n - 1 - i][8] = true
        }

        // Place data bits in standard zigzag order
        var bitIdx = 0
        var col = n - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col-- // Skip vertical timing column
            for (step in 0 until n) {
                val r = if (upward) n - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!isFunction[r][c]) {
                        base[r][c] = if (bitIdx < allBits.size) allBits[bitIdx] == 1 else false
                        bitIdx++
                    }
                }
            }
            col -= 2
            upward = !upward
        }

        // Pick best mask pattern (0..7) minimizing penalty
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestGrid = base
        for (mask in 0..7) {
            val candidate = Array(n) { r -> base[r].clone() }
            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (!isFunction[r][c] && shouldInvert(mask, r, c)) {
                        candidate[r][c] = !candidate[r][c]
                    }
                }
            }
            applyFormatBits(candidate, mask)
            val penalty = computePenalty(candidate)
            if (penalty < bestPenalty) {
                bestPenalty = penalty
                bestMask = mask
                bestGrid = candidate
            }
        }
        // Keep compiler happy about bestMask reference
        return if (bestMask >= 0) bestGrid else bestGrid
    }

    private fun buildDataBits(data: ByteArray, dataCodewords: Int): IntArray {
        val bits = ArrayList<Int>(dataCodewords * 8)
        fun append(value: Int, count: Int) {
            for (i in count - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        // Mode indicator: Byte (0100)
        append(0b0100, 4)
        // Character count indicator (8 bits for Versions 1–9)
        append(data.size, 8)
        for (b in data) append(b.toInt() and 0xFF, 8)
        // Terminator (up to 4 zero bits)
        val totalBits = dataCodewords * 8
        repeat(minOf(4, totalBits - bits.size)) { bits.add(0) }
        // Pad to byte boundary
        while (bits.size % 8 != 0) bits.add(0)
        // Pad codewords alternating 0xEC, 0x11
        val pad = intArrayOf(0xEC, 0x11)
        var p = 0
        while (bits.size < totalBits) {
            append(pad[p % 2], 8)
            p++
        }
        return bits.toIntArray()
    }

    private fun computeReedSolomon(data: IntArray, ecLen: Int): IntArray {
        var gen = intArrayOf(1)
        for (i in 0 until ecLen) {
            val next = IntArray(gen.size + 1)
            val factor = gfExp[i]
            for (j in gen.indices) {
                next[j] = next[j] xor gen[j]
                next[j + 1] = next[j + 1] xor gfMul(gen[j], factor)
            }
            gen = next
        }
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            for (i in 0 until ecLen) {
                rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return rem
    }

    private fun placeFinderPattern(
        grid: Array<BooleanArray>,
        isFn: Array<BooleanArray>,
        top: Int,
        left: Int
    ) {
        val n = grid.size
        for (dr in -1..7) {
            for (dc in -1..7) {
                val r = top + dr
                val c = left + dc
                if (r !in 0 until n || c !in 0 until n) continue
                val inBorder = dr in 0..6 && dc in 0..6
                val dark = inBorder && (
                    dr == 0 || dr == 6 || dc == 0 || dc == 6 ||
                        (dr in 2..4 && dc in 2..4)
                    )
                grid[r][c] = dark
                isFn[r][c] = true
            }
        }
    }

    private fun placeAlignmentPattern(
        grid: Array<BooleanArray>,
        isFn: Array<BooleanArray>,
        centerR: Int,
        centerC: Int
    ) {
        for (dr in -2..2) {
            for (dc in -2..2) {
                val r = centerR + dr
                val c = centerC + dc
                val dist = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                grid[r][c] = (dist != 1)
                isFn[r][c] = true
            }
        }
    }

    private fun shouldInvert(mask: Int, r: Int, c: Int): Boolean = when (mask) {
        0 -> (r + c) % 2 == 0
        1 -> r % 2 == 0
        2 -> c % 3 == 0
        3 -> (r + c) % 3 == 0
        4 -> (r / 2 + c / 3) % 2 == 0
        5 -> (r * c) % 2 + (r * c) % 3 == 0
        6 -> ((r * c) % 2 + (r * c) % 3) % 2 == 0
        else -> ((r + c) % 2 + (r * c) % 3) % 2 == 0
    }

    private fun applyFormatBits(grid: Array<BooleanArray>, mask: Int) {
        // Error correction level L = 01
        val data = (0b01 shl 3) or mask
        var rem = data shl 10
        val poly = 0b10100110111
        for (i in 14 downTo 10) {
            if ((rem ushr i) and 1 != 0) rem = rem xor (poly shl (i - 10))
        }
        val bits = ((data shl 10) or rem) xor 0b101010000010010
        val n = grid.size

        for (i in 0..5) grid[8][i] = ((bits ushr i) and 1) == 1
        grid[8][7] = ((bits ushr 6) and 1) == 1
        grid[8][8] = ((bits ushr 7) and 1) == 1
        grid[7][8] = ((bits ushr 8) and 1) == 1
        for (i in 9..14) grid[14 - i][8] = ((bits ushr i) and 1) == 1

        for (i in 0..7) grid[8][n - 1 - i] = ((bits ushr i) and 1) == 1
        for (i in 8..14) grid[n - 15 + i][8] = ((bits ushr i) and 1) == 1
    }

    private fun computePenalty(grid: Array<BooleanArray>): Int {
        val n = grid.size
        var penalty = 0
        for (r in 0 until n) {
            var run = 1
            for (c in 1 until n) {
                if (grid[r][c] == grid[r][c - 1]) {
                    run++
                } else {
                    if (run >= 5) penalty += run - 2
                    run = 1
                }
            }
            if (run >= 5) penalty += run - 2
        }
        for (c in 0 until n) {
            var run = 1
            for (r in 1 until n) {
                if (grid[r][c] == grid[r - 1][c]) {
                    run++
                } else {
                    if (run >= 5) penalty += run - 2
                    run = 1
                }
            }
            if (run >= 5) penalty += run - 2
        }
        return penalty
    }
}

@Composable
fun QrCodeCanvas(
    payload: String,
    modifier: Modifier = Modifier,
    darkColor: Color = Color(0xFF06101F),
    lightColor: Color = Color.White
) {
    val matrix = remember(payload) { SimpleQrEncoder.encode(payload) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(lightColor)
            .padding(8.dp)
    ) {
        if (matrix != null) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val n = matrix.size
                val moduleW = size.width / n
                val moduleH = size.height / n
                for (r in 0 until n) {
                    for (c in 0 until n) {
                        if (matrix[r][c]) {
                            drawRect(
                                color = darkColor,
                                topLeft = Offset(c * moduleW, r * moduleH),
                                size = Size(moduleW + 0.5f, moduleH + 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}
