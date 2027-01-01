package com.luchangcs.swan.core.playback.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** In-place iterative radix-2 FFT for power-of-two sizes. */
internal class Fft(private val n: Int) {
    init {
        require(n > 0 && n and (n - 1) == 0) { "FFT size must be a power of two" }
    }

    private val cosTable = DoubleArray(n / 2) { cos(2 * PI * it / n) }
    private val sinTable = DoubleArray(n / 2) { sin(2 * PI * it / n) }
    private val window = FloatArray(n) { (0.5 - 0.5 * cos(2 * PI * it / (n - 1))).toFloat() } // Hann

    /** Magnitudes of the first n/2 bins for [samples] (length n, values in -1..1). */
    fun magnitudes(samples: FloatArray, out: FloatArray) {
        val re = DoubleArray(n) { (samples[it] * window[it]).toDouble() }
        val im = DoubleArray(n)
        // Bit reversal
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val t = re[i]; re[i] = re[j]; re[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val step = n / len
            for (i in 0 until n step len) {
                for (k in 0 until len / 2) {
                    val c = cosTable[k * step]
                    val s = -sinTable[k * step]
                    val a = i + k
                    val b = a + len / 2
                    val tr = re[b] * c - im[b] * s
                    val ti = re[b] * s + im[b] * c
                    re[b] = re[a] - tr; im[b] = im[a] - ti
                    re[a] += tr; im[a] += ti
                }
            }
            len = len shl 1
        }
        for (k in 0 until n / 2) out[k] = sqrt(re[k] * re[k] + im[k] * im[k]).toFloat() / (n / 2)
    }
}
