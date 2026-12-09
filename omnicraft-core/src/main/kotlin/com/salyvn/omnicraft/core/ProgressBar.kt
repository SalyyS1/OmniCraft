package com.salyvn.omnicraft.core

import kotlin.math.roundToInt

object ProgressBar {
    fun render(elapsedSeconds: Int, totalSeconds: Int, length: Int = 10): String {
        val barLength = length.coerceIn(4, 30)
        val total = totalSeconds.coerceAtLeast(1)
        val elapsed = elapsedSeconds.coerceIn(0, total)
        val filled = ((elapsed.toDouble() / total.toDouble()) * barLength).roundToInt().coerceIn(0, barLength)
        return "[" + "#".repeat(filled) + "-".repeat(barLength - filled) + "]"
    }

    fun percent(elapsedSeconds: Int, totalSeconds: Int): Int {
        val total = totalSeconds.coerceAtLeast(1)
        val elapsed = elapsedSeconds.coerceIn(0, total)
        return ((elapsed.toDouble() / total.toDouble()) * 100.0).roundToInt().coerceIn(0, 100)
    }
}
