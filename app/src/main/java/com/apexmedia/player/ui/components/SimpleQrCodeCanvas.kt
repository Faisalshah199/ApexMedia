package com.apexmedia.player.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Zero-dependency pure-Kotlin ISO/IEC 18004 QR Code encoder (Byte mode, ECC Level L, Versions 1–5)
 * for local Wi-Fi File Drop pairing without adding external barcode libraries to the APK.
 */
object SimpleQrEncoder {

    private data class VersionSpec(
        val version: Int,
        val size: Int,
        val dataCodewords: Int,
        val ecCodewords: Int,
        val alignCenters: IntArray
    )

    // Versions 1..5 at ECC Level L (single block each for V1..V5!)
    private val SPECS = arrayOf(
        VersionSpec(1, 21, 19, 7, intArrayOf()),
        VersionSpec(2, 25, 34, 10, intArrayOf(6, 18)),
        VersionSpec(3, 29, 55, 15, intArrayOf(6, 22)),
        VersionSpec(4, 33, 80, 20, intArrayOf(6, 26)),
        VersionSpec(5, 37, 108, 26, intArrayOf(6, 30))
    )

    // Precomputed 15-bit BCH format strings for ECC Level L (01) and masks 0..7 XORed with 0x5412
    private val FORMAT_INFO_L = intArrayOf(
        0x77C4, 0x72F3, 0x7DAA, 0x789D, 0x662F, 0x6318, 0x6C41, 0x6976
    )

    fun encode(text: String): Array<BooleanArray> {
        val payload = text.toByteArray(Charsets.UTF_8)
        val spec = SPECS.firstOrNull { payload.size + 2 <= it.dataCodewords } ?: SPECS.last()
        val maxBytes = (spec.dataCodewords - 2).coerceAtLeast(1)
        val clipped = if (payload.size > maxBytes) payload.copyOf(maxBytes) else payload

        // Build bitstream: mode=0100 (4b), length (8b), payload bytes, terminator, byte pad, 0xEC/0x11 pad
        val bits = ArrayList<Boolean>(spec.dataCodewords * 8)
        fun appendBits(value: Int, count: Int) {
            for (i in count - 1 downTo 0) {
                bits.add(((value ushr i) and 1) == 1)
            }
        }
        appendBits(0b0100, 4)
        appendBits(clipped.size, 8)
        for (b in clipped) appendBits(b.toInt() and 0xFF, 8)
        val totalDataBits = spec.dataCodewords * 8
        val termBits = minOf(4, totalDataBits - bits.size)
        appendBits(0, termBits)
        while (bits.size % 8 != 0) bits.add(false)

        val dataBytes = IntArray(spec.dataCodewords)
        var byteIdx = 0
        var bitIdx = 0
        while (bitIdx < bits.size && byteIdx < dataBytes.size) {
            var v = 0
            for (k in 0 until 8) {
                v = (v shl 1) or (if (bits[bitIdx++]) 1 else 0)
            }
            dataBytes[byteIdx++] = v
        }
        var padToggle = true
        while (byteIdx < dataBytes.size) {
            dataBytes[byteIdx++] = if (padToggle) 0xEC else 0x11
            padToggle = !padToggle
        }

        val ecBytes = computeReedSolomon(dataBytes, spec.ecCodewords)
        val allCodewords = IntArray(dataBytes.size + ecBytes.size)
        dataBytes.copyInto(allCodewords, 0)
        ecBytes.copyInto(allCodewords, dataBytes.size)

        val n = spec.size
        val modules = Array(n) { BooleanArray(n) }
        val isFunction = Array(n) { BooleanArray(n) }

        fun setFunction(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until n && c in 0 until n) {
                modules[r][c] = dark
                isFunction[r][c] = true
            }
        }

        // Finder patterns + separators
        fun drawFinder(top: Int, left: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = top + dr
                    val c = left + dc
                    if (r !in 0 until n || c !in 0 until n) continue
                    val dark = dr in 0..6 && dc in 0..6 &&
                        (dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4))
                    setFunction(r, c, dark)
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, n - 7)
        drawFinder(n - 7, 0)

        // Timing patterns
        for (i in 8 until n - 8) {
            setFunction(6, i, i % 2 == 0)
            setFunction(i, 6, i % 2 == 0)
        }

        // Alignment patterns (V2+)
        for (cy in spec.alignCenters) {
            for (cx in spec.alignCenters) {
                if ((cy == 6 && cx == 6) || (cy == 6 && cx == n - 7) || (cy == n - 7 && cx == 6)) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                        setFunction(cy + dr, cx + dc, dist != 1)
                    }
                }
            }
        }

        // Dark module & reserve format info strips
        setFunction(n - 8, 8, true)
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in 0 until 8) {
            isFunction[8][n - 1 - i] = true
            isFunction[n - 1 - i][8] = true
        }

        // Place data + EC bits in zigzag columns
        val totalBits = allCodewords.size * 8
        var cursor = 0
        var col = n - 1
        var upward = true
        while (col > 0) {
            if (col == 6) col-- // Skip vertical timing column
            for (step in 0 until n) {
                val r = if (upward) n - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!isFunction[r][c]) {
                        val bit = if (cursor < totalBits) {
                            ((allCodewords[cursor ushr 3] ushr (7 - (cursor and 7))) and 1) == 1
                        } else {
                            false
                        }
                        modules[r][c] = bit
                        cursor++
                    }
                }
            }
            upward = !upward
            col -= 2
        }

        // Apply Mask 0 ((r + c) % 2 == 0) and write format info for ECC L + Mask 0
        val maskId = 0
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (!isFunction[r][c] && ((r + c) % 2 == 0)) {
                    modules[r][c] = !modules[r][c]
                }
            }
        }

        val fmt = FORMAT_INFO_L[maskId]
        // Around top-left finder
        for (i in 0..5) modules[8][i] = ((fmt ushr (14 - i)) and 1) == 1
        modules[8][7] = ((fmt ushr 8) and 1) == 1
        modules[8][8] = ((fmt ushr 7) and 1) == 1
        modules[7][8] = ((fmt ushr 6) and 1) == 1
        for (i in 0..5) modules[5 - i][8] = ((fmt ushr (5 - i)) and 1) == 1
        // Split across top-right and bottom-left finders
        for (i in 0..6) modules[n - 1 - i][8] = ((fmt ushr (14 - i)) and 1) == 1
        for (i in 0..7) modules[8][n - 8 + i] = ((fmt ushr (7 - i)) and 1) == 1

        return modules
    }

    private fun computeReedSolomon(data: IntArray, ecCount: Int): IntArray {
        val gen = IntArray(ecCount + 1)
        gen[0] = 1
        var root = 1
        for (i in 0 until ecCount) {
            for (j in i + 1 downTo 1) {
                gen[j] = gen[j - 1] xor gfMul(gen[j], root)
            }
            gen[0] = gfMul(gen[0], root)
            root = gfMul(root, 2)
        }
        // Standard descending generator polynomial
        val poly = IntArray(ecCount)
        for (i in 0 until ecCount) poly[i] = gen[ecCount - 1 - i]

        val rem = IntArray(ecCount)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecCount - 1)
            rem[ecCount - 1] = 0
            if (factor != 0) {
                for (i in 0 until ecCount) {
                    rem[i] = rem[i] xor gfMul(poly[i], factor)
                }
            }
        }
        return rem
    }

    private fun gfMul(a: Int, b: Int): Int {
        var x = a
        var y = b
        var res = 0
        while (y > 0) {
            if ((y and 1) != 0) res = res xor x
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
            y = y ushr 1
        }
        return res
    }
}

@Composable
fun SimpleQrCodeCanvas(
    content: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    size: Dp = 176.dp
) {
    val matrix = remember(content) { SimpleQrEncoder.encode(content) }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White)
            .padding(10.dp)
            .semantics { this.contentDescription = contentDescription }
    ) {
        Canvas(modifier = Modifier.size(size - 20.dp)) {
            val n = matrix.size
            if (n <= 0) return@Canvas
            val cell = this.size.minDimension / n.toFloat()
            for (r in 0 until n) {
                val row = matrix[r]
                for (c in 0 until n) {
                    if (row[c]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(c * cell, r * cell),
                            size = Size(cell + 0.5f, cell + 0.5f)
                        )
                    }
                }
            }
        }
    }
}
