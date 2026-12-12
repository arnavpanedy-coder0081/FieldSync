package com.example.fieldsync.data.sync

import kotlin.math.min
import kotlin.random.Random

object BackoffCalculator {
    const val MAX_RETRY_ATTEMPTS = 5
    const val DEFAULT_BASE_DELAY_MS = 5_000L
    const val DEFAULT_MAX_DELAY_MS = 300_000L

    fun computeDelayMs(
        retryCount: Int,
        baseDelayMs: Long = DEFAULT_BASE_DELAY_MS,
        maxDelayMs: Long = DEFAULT_MAX_DELAY_MS,
        jitterFactor: Double = 0.2
    ): Long {
        val safeRetry = retryCount.coerceIn(0, 15)
        val exponential = baseDelayMs.toDouble() * (1L shl safeRetry)
        val capped = min(exponential, maxDelayMs.toDouble())
        if (jitterFactor <= 0.0) return capped.toLong()
        val jitterRange = capped * jitterFactor
        val offset = Random.nextDouble(-jitterRange, jitterRange)
        return (capped + offset).toLong().coerceIn(baseDelayMs, maxDelayMs)
    }
}
