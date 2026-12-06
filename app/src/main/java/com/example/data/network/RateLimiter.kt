package com.example.data.network

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap

/**
 * Limits outgoing requests per source to at most 2 requests/second (min 500 ms interval).
 */
class RateLimiter(
    private val minIntervalMs: Long = 500L,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {
    private class SourceSlot {
        val mutex = Mutex()
        var lastRequestTimeMs: Long = -1L
    }

    private val slots = ConcurrentHashMap<String, SourceSlot>()

    suspend fun <T> withRateLimit(sourceId: String, block: suspend () -> T): T {
        val slot = slots.getOrPut(sourceId) { SourceSlot() }
        slot.mutex.withLock {
            val now = clock()
            val elapsed = now - slot.lastRequestTimeMs
            if (slot.lastRequestTimeMs >= 0L && elapsed < minIntervalMs) {
                delay(minIntervalMs - elapsed)
            }
            slot.lastRequestTimeMs = clock()
        }
        return block()
    }
}
