package com.example

import com.example.data.network.ChapterNotFoundException
import com.example.data.network.NoNetworkException
import com.example.data.network.RateLimiter
import com.example.data.network.SiteUnavailableException
import com.example.data.network.toReadableSourceError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineSourcesTest {

    @Test
    fun readableErrorsMapCorrectly() {
        assertEquals("Нет подключения к интернету", NoNetworkException().toReadableSourceError())
        assertEquals("Глава не найдена", ChapterNotFoundException().toReadableSourceError())
        assertTrue(SiteUnavailableException(503).toReadableSourceError().contains("503"))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun rateLimiterEnforcesMinIntervalPerSource() = runTest {
        val limiter = RateLimiter(minIntervalMs = 500L, clock = { currentTime })
        val timestamps = mutableListOf<Long>()
        repeat(3) {
            limiter.withRateLimit("source_a") {
                timestamps.add(currentTime)
            }
        }
        assertEquals(listOf(0L, 500L, 1000L), timestamps)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun defaultRateLimiterAllowsAtMostThreeRequestsPerSecond() = runTest {
        val limiter = RateLimiter(clock = { currentTime })
        val timestamps = mutableListOf<Long>()
        repeat(4) {
            limiter.withRateLimit("comx") {
                timestamps.add(currentTime)
            }
        }
        assertEquals(listOf(0L, 334L, 668L, 1002L), timestamps)
    }
}
