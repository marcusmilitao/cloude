package br.com.acordazumbi.core

import kotlin.math.abs
import kotlin.math.min

/**
 * Transforma uma foto quadrada em desenho: áreas lisas, poucas cores e contorno escuro.
 * Trabalha em pixels ARGB, sem Android, e não guarda nada.
 */
object Cartoon {
    fun draw(src: IntArray, size: Int): IntArray {
        require(src.size == size * size)
        val flat = smooth(smooth(src, size, 4), size, 3)
        val lum = FloatArray(flat.size) { luma(flat[it]) }
        val levels = stretch(lum)
        return IntArray(flat.size) { i ->
            val x = i % size
            val y = i / size
            fun l(dx: Int, dy: Int) = levels[(y + dy).coerceIn(0, size - 1) * size + (x + dx).coerceIn(0, size - 1)]
            val gx = l(1, -1) + 2 * l(1, 0) + l(1, 1) - l(-1, -1) - 2 * l(-1, 0) - l(-1, 1)
            val gy = l(-1, 1) + 2 * l(0, 1) + l(1, 1) - l(-1, -1) - 2 * l(0, -1) - l(1, -1)
            val edge = ((abs(gx) + abs(gy) - 0.42f) / 0.5f).coerceIn(0f, 1f) * 0.85f
            // Degraus de luz: a cor é mantida e só o brilho é arredondado.
            val target = ((levels[i] * STEPS).let { Math.round(it) } / STEPS.toFloat()).coerceIn(0.08f, 1f)
            val gain = (0.35f * levels[i] + 0.65f * target) / lum[i].coerceAtLeast(0.03f)
            val c = flat[i]
            val grey = lum[i] * 255
            fun ch(shift: Int): Int {
                val v = (c shr shift) and 255
                val vivid = grey + (v - grey) * 1.35f
                return ((vivid * gain) * (1 - edge) + 30 * edge).toInt().coerceIn(0, 255)
            }
            (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
    }

    private const val STEPS = 6

    private fun luma(c: Int) = (0.299f * ((c shr 16) and 255) + 0.587f * ((c shr 8) and 255) + 0.114f * (c and 255)) / 255f

    /** Foto escura ou clara demais passa a usar toda a faixa de brilho. */
    private fun stretch(l: FloatArray): FloatArray {
        val sorted = l.copyOf().also { it.sort() }
        val lo = sorted[sorted.size / 50]
        val hi = sorted[sorted.size - 1 - sorted.size / 50]
        val span = (hi - lo).coerceAtLeast(0.15f)
        return FloatArray(l.size) { (0.1f + 0.9f * (l[it] - lo) / span).coerceIn(0f, 1f) }
    }

    /** Filtro de Kuwahara: cada pixel copia a média do quadrante vizinho mais uniforme, o que alisa sem borrar bordas. */
    private fun smooth(src: IntArray, size: Int, r: Int): IntArray {
        val out = IntArray(src.size)
        for (y in 0 until size) for (x in 0 until size) {
            var best = Double.MAX_VALUE
            for (q in 0 until 4) {
                val x0 = if (q and 1 == 0) x - r else x
                val y0 = if (q and 2 == 0) y - r else y
                var n = 0; var sr = 0; var sg = 0; var sb = 0; var sq = 0L
                for (v in maxOf(0, y0)..min(size - 1, y0 + r)) for (u in maxOf(0, x0)..min(size - 1, x0 + r)) {
                    val c = src[v * size + u]
                    val cr = (c shr 16) and 255; val cg = (c shr 8) and 255; val cb = c and 255
                    n++; sr += cr; sg += cg; sb += cb
                    sq += cr * cr + cg * cg + cb * cb
                }
                val variance = sq / n.toDouble() - (sr.toDouble() * sr + sg.toDouble() * sg + sb.toDouble() * sb) / (n.toDouble() * n)
                if (variance < best) {
                    best = variance
                    out[y * size + x] = (0xFF shl 24) or ((sr / n) shl 16) or ((sg / n) shl 8) or (sb / n)
                }
            }
        }
        return out
    }
}
