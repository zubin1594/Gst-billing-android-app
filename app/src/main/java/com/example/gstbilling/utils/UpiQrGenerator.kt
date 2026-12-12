package com.example.gstbilling.utils

import android.graphics.Bitmap
import android.graphics.Color
import java.net.URLEncoder
import java.util.Locale

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code encoder (Byte mode, ECC Level M, Versions 1..10)
 * for generating scannable dynamic UPI Payment QR codes on invoice PDFs with zero
 * external Maven dependencies.
 */
object UpiQrGenerator {

    fun buildUpiUri(
        upiId: String,
        payeeName: String,
        amount: Double,
        note: String = ""
    ): String {
        val pa = upiId.trim()
        if (pa.isBlank()) return ""
        val pn = URLEncoder.encode(payeeName.trim().ifBlank { "Merchant" }.take(35), "UTF-8")
            .replace("+", "%20")
        val sb = StringBuilder("upi://pay?pa=").append(pa).append("&pn=").append(pn)
        if (amount > 0.0) {
            sb.append("&am=").append(String.format(Locale.US, "%.2f", amount))
        }
        sb.append("&cu=INR")
        if (note.isNotBlank()) {
            val tn = URLEncoder.encode(note.trim().take(28), "UTF-8").replace("+", "%20")
            sb.append("&tn=").append(tn)
        }
        return sb.toString()
    }

    fun generateUpiQrBitmap(
        upiId: String,
        payeeName: String,
        amount: Double,
        note: String = "",
        sizePx: Int = 240,
        darkColor: Int = Color.parseColor("#0F172A"),
        lightColor: Int = Color.WHITE
    ): Bitmap? {
        val uri = buildUpiUri(upiId, payeeName, amount, note)
        if (uri.isBlank()) return null
        return encodeToBitmap(uri, sizePx, darkColor, lightColor)
    }

    fun encodeToBitmap(
        content: String,
        sizePx: Int = 240,
        darkColor: Int = Color.BLACK,
        lightColor: Int = Color.WHITE
    ): Bitmap? {
        return runCatching {
            val matrix = encodeMatrix(content.toByteArray(Charsets.UTF_8))
            val n = matrix.size
            val quiet = 2
            val totalModules = n + quiet * 2
            val scale = maxOf(2, sizePx / totalModules)
            val bmpSize = totalModules * scale
            val bmp = Bitmap.createBitmap(bmpSize, bmpSize, Bitmap.Config.ARGB_8888)
            val pixels = IntArray(bmpSize * bmpSize) { lightColor }
            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (matrix[r][c]) {
                        val y0 = (r + quiet) * scale
                        val x0 = (c + quiet) * scale
                        for (dy in 0 until scale) {
                            val rowOffset = (y0 + dy) * bmpSize + x0
                            for (dx in 0 until scale) {
                                pixels[rowOffset + dx] = darkColor
                            }
                        }
                    }
                }
            }
            bmp.setPixels(pixels, 0, bmpSize, 0, 0, bmpSize, bmpSize)
            bmp
        }.getOrNull()
    }

    // ---- ISO/IEC 18004 Level M Tables (Versions 1..10) ----
    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val dataCodewords: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1Data: Int,
        val g2Blocks: Int,
        val g2Data: Int,
        val alignCenters: IntArray
    )

    private val VERSIONS = listOf(
        VersionSpec(1, 26, 16, 10, 1, 16, 0, 0, intArrayOf()),
        VersionSpec(2, 44, 28, 16, 1, 28, 0, 0, intArrayOf(6, 18)),
        VersionSpec(3, 70, 44, 26, 1, 44, 0, 0, intArrayOf(6, 22)),
        VersionSpec(4, 100, 64, 18, 2, 32, 0, 0, intArrayOf(6, 26)),
        VersionSpec(5, 134, 86, 24, 2, 43, 0, 0, intArrayOf(6, 30)),
        VersionSpec(6, 172, 108, 16, 4, 27, 0, 0, intArrayOf(6, 34)),
        VersionSpec(7, 196, 124, 18, 4, 31, 0, 0, intArrayOf(6, 22, 38)),
        VersionSpec(8, 242, 154, 22, 2, 38, 2, 39, intArrayOf(6, 24, 42)),
        VersionSpec(9, 292, 182, 22, 3, 36, 2, 37, intArrayOf(6, 26, 46)),
        VersionSpec(10, 346, 216, 26, 4, 43, 1, 44, intArrayOf(6, 28, 50))
    )

    private val VERSION_INFO_BITS = mapOf(
        7 to 0x07C94,
        8 to 0x085BC,
        9 to 0x09A99,
        10 to 0x0A4D3
    )

    private fun encodeMatrix(dataBytes: ByteArray): Array<BooleanArray> {
        val spec = VERSIONS.firstOrNull { v ->
            val countBits = if (v.version <= 9) 8 else 16
            val neededBits = 4 + countBits + dataBytes.size * 8
            neededBits <= v.dataCodewords * 8
        } ?: throw IllegalArgumentException("Payload too long for QR v1..10 (${dataBytes.size} bytes)")

        val dataCw = buildDataCodewords(dataBytes, spec)
        val finalStream = interleaveBlocks(dataCw, spec)

        val size = spec.version * 4 + 17
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        placeFunctionPatterns(modules, isFunction, spec)
        placeDataBits(modules, isFunction, finalStream)

        // Pick best mask among 0..7 using standard penalty scoring
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestGrid = modules

        for (mask in 0..7) {
            val candidate = Array(size) { r -> modules[r].clone() }
            applyMask(candidate, isFunction, mask)
            drawFormatBits(candidate, mask)
            if (spec.version >= 7) drawVersionBits(candidate, spec.version)
            val p = penaltyScore(candidate)
            if (p < bestPenalty) {
                bestPenalty = p
                bestMask = mask
                bestGrid = candidate
            }
        }
        drawFormatBits(bestGrid, bestMask)
        if (spec.version >= 7) drawVersionBits(bestGrid, spec.version)
        return bestGrid
    }

    private fun buildDataCodewords(bytes: ByteArray, spec: VersionSpec): IntArray {
        val bits = ArrayList<Int>(spec.dataCodewords * 8)
        fun appendBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) bits.add((value ushr i) and 1)
        }
        // Byte mode indicator 0100
        appendBits(0b0100, 4)
        // Character count indicator
        appendBits(bytes.size, if (spec.version <= 9) 8 else 16)
        // Payload bytes
        for (b in bytes) appendBits(b.toInt() and 0xFF, 8)
        // Terminator (up to 4 zeros)
        val capBits = spec.dataCodewords * 8
        val term = minOf(4, capBits - bits.size)
        repeat(term) { bits.add(0) }
        // Pad to byte boundary
        while (bits.size % 8 != 0) bits.add(0)
        // Pad codewords 0xEC, 0x11
        var padToggle = true
        while (bits.size < capBits) {
            appendBits(if (padToggle) 0xEC else 0x11, 8)
            padToggle = !padToggle
        }
        val out = IntArray(spec.dataCodewords)
        for (i in out.indices) {
            var v = 0
            for (b in 0 until 8) v = (v shl 1) or bits[i * 8 + b]
            out[i] = v
        }
        return out
    }

    private fun interleaveBlocks(dataCw: IntArray, spec: VersionSpec): IntArray {
        val dataBlocks = ArrayList<IntArray>()
        val ecBlocks = ArrayList<IntArray>()
        val gen = rsGeneratorPoly(spec.ecPerBlock)
        var offset = 0
        repeat(spec.g1Blocks) {
            val blk = dataCw.copyOfRange(offset, offset + spec.g1Data)
            offset += spec.g1Data
            dataBlocks.add(blk)
            ecBlocks.add(rsComputeRemainder(blk, gen))
        }
        repeat(spec.g2Blocks) {
            val blk = dataCw.copyOfRange(offset, offset + spec.g2Data)
            offset += spec.g2Data
            dataBlocks.add(blk)
            ecBlocks.add(rsComputeRemainder(blk, gen))
        }

        val result = IntArray(spec.totalCodewords)
        var pos = 0
        val maxDataLen = maxOf(spec.g1Data, spec.g2Data)
        for (i in 0 until maxDataLen) {
            for (blk in dataBlocks) {
                if (i < blk.size) result[pos++] = blk[i]
            }
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ec in ecBlocks) {
                result[pos++] = ec[i]
            }
        }
        return result
    }

    // ---- GF(256) Reed-Solomon ----
    private fun gfMul(a: Int, b: Int): Int {
        var x = a
        var y = b
        var res = 0
        while (y > 0) {
            if ((y and 1) != 0) res = res xor x
            val hi = x and 0x80
            x = (x shl 1) and 0xFF
            if (hi != 0) x = x xor 0x1D
            y = y ushr 1
        }
        return res
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = IntArray(degree) { 0 }
        poly[degree - 1] = 1
        var root = 1
        for (i in 0 until degree) {
            for (j in poly.indices) {
                poly[j] = gfMul(poly[j], root)
                if (j + 1 < poly.size) poly[j] = poly[j] xor poly[j + 1]
            }
            root = gfMul(root, 2)
        }
        return poly
    }

    private fun rsComputeRemainder(data: IntArray, gen: IntArray): IntArray {
        val rem = IntArray(gen.size)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, rem.size - 1)
            rem[rem.size - 1] = 0
            for (j in gen.indices) {
                rem[j] = rem[j] xor gfMul(gen[j], factor)
            }
        }
        return rem
    }

    // ---- Matrix Placement ----
    private fun placeFunctionPatterns(
        m: Array<BooleanArray>,
        fn: Array<BooleanArray>,
        spec: VersionSpec
    ) {
        val size = m.size
        fun setFn(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                m[r][c] = dark
                fn[r][c] = true
            }
        }

        // Finder patterns + separators
        fun drawFinder(top: Int, left: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = top + dr
                    val c = left + dc
                    if (r !in 0 until size || c !in 0 until size) continue
                    val dist = maxOf(kotlin.math.abs(dr - 3), kotlin.math.abs(dc - 3))
                    val dark = dist != 2 && dist != 4
                    setFn(r, c, dark)
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Timing patterns
        for (i in 0 until size) {
            if (!fn[6][i]) setFn(6, i, i % 2 == 0)
            if (!fn[i][6]) setFn(i, 6, i % 2 == 0)
        }

        // Alignment patterns
        val centers = spec.alignCenters
        for (i in centers.indices) {
            for (j in centers.indices) {
                val cr = centers[i]
                val cc = centers[j]
                val onTopLeft = i == 0 && j == 0
                val onTopRight = i == 0 && j == centers.lastIndex
                val onBottomLeft = i == centers.lastIndex && j == 0
                if (onTopLeft || onTopRight || onBottomLeft) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val d = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                        setFn(cr + dr, cc + dc, d != 1)
                    }
                }
            }
        }

        // Dark module
        setFn(size - 8, 8, true)

        // Reserve format info areas
        for (i in 0..8) {
            if (i != 6) {
                fn[8][i] = true
                fn[i][8] = true
            }
        }
        for (i in 0 until 8) fn[8][size - 1 - i] = true
        for (i in 0 until 7) fn[size - 1 - i][8] = true

        // Reserve version info areas (v >= 7)
        if (spec.version >= 7) {
            for (i in 0 until 6) {
                for (j in 0 until 3) {
                    fn[i][size - 11 + j] = true
                    fn[size - 11 + j][i] = true
                }
            }
        }
    }

    private fun placeDataBits(
        m: Array<BooleanArray>,
        fn: Array<BooleanArray>,
        codewords: IntArray
    ) {
        val size = m.size
        var bitIdx = 0
        val totalBits = codewords.size * 8
        var upward = true
        var col = size - 1
        while (col >= 1) {
            if (col == 6) col-- // Skip vertical timing column
            for (step in 0 until size) {
                val row = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!fn[row][c]) {
                        val dark = if (bitIdx < totalBits) {
                            ((codewords[bitIdx ushr 3] ushr (7 - (bitIdx and 7))) and 1) != 0
                        } else false
                        m[row][c] = dark
                        bitIdx++
                    }
                }
            }
            upward = !upward
            col -= 2
        }
    }

    private fun applyMask(m: Array<BooleanArray>, fn: Array<BooleanArray>, mask: Int) {
        val n = m.size
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (fn[r][c]) continue
                val invert = when (mask) {
                    0 -> (r + c) % 2 == 0
                    1 -> r % 2 == 0
                    2 -> c % 3 == 0
                    3 -> (r + c) % 3 == 0
                    4 -> ((r / 2) + (c / 3)) % 2 == 0
                    5 -> ((r * c) % 2) + ((r * c) % 3) == 0
                    6 -> (((r * c) % 2) + ((r * c) % 3)) % 2 == 0
                    7 -> (((r + c) % 2) + ((r * c) % 3)) % 2 == 0
                    else -> false
                }
                if (invert) m[r][c] = !m[r][c]
            }
        }
    }

    private fun drawFormatBits(m: Array<BooleanArray>, mask: Int) {
        val n = m.size
        // ECC Level M = 0b00
        val data = (0b00 shl 3) or mask
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor ((rem ushr 9) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412

        fun bit(i: Int): Boolean = ((bits ushr i) and 1) != 0

        // First copy around top-left
        for (i in 0..5) m[8][i] = bit(14 - i)
        m[8][7] = bit(8)
        m[8][8] = bit(7)
        m[7][8] = bit(6)
        for (i in 9..14) m[14 - i][8] = bit(14 - i)

        // Second copy around bottom-left & top-right
        for (i in 0..7) m[8][n - 1 - i] = bit(i)
        for (i in 0..6) m[n - 7 + i][8] = bit(14 - i)
        m[n - 8][8] = true
    }

    private fun drawVersionBits(m: Array<BooleanArray>, version: Int) {
        val bits = VERSION_INFO_BITS[version] ?: return
        val n = m.size
        for (i in 0 until 18) {
            val dark = ((bits ushr i) and 1) != 0
            val a = n - 11 + (i % 3)
            val b = i / 3
            m[a][b] = dark
            m[b][a] = dark
        }
    }

    private fun penaltyScore(m: Array<BooleanArray>): Int {
        val n = m.size
        var score = 0
        // Adjacent modules in row/col
        for (r in 0 until n) {
            var run = 1
            for (c in 1 until n) {
                if (m[r][c] == m[r][c - 1]) {
                    run++
                    if (run == 5) score += 3 else if (run > 5) score += 1
                } else run = 1
            }
        }
        for (c in 0 until n) {
            var run = 1
            for (r in 1 until n) {
                if (m[r][c] == m[r - 1][c]) {
                    run++
                    if (run == 5) score += 3 else if (run > 5) score += 1
                } else run = 1
            }
        }
        // 2x2 blocks
        for (r in 0 until n - 1) {
            for (c in 0 until n - 1) {
                val v = m[r][c]
                if (v == m[r][c + 1] && v == m[r + 1][c] && v == m[r + 1][c + 1]) score += 3
            }
        }
        // Dark balance
        var darkCount = 0
        for (r in 0 until n) for (c in 0 until n) if (m[r][c]) darkCount++
        val pct = darkCount * 100 / (n * n)
        score += (kotlin.math.abs(pct - 50) / 5) * 10
        return score
    }
}
