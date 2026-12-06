package com.example.data.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class WebViewChallengeMode {
    CAPTCHA_MANUAL,
    GUARD_COOKIE,
    LOGIN_OR_BROWSE
}

data class CaptchaChallenge(
    val url: String,
    val sourceId: String,
    val userAgent: String,
    val mode: WebViewChallengeMode = WebViewChallengeMode.CAPTCHA_MANUAL,
    val watchCookieName: String? = null,
    val deferred: CompletableDeferred<Boolean>
)

class CaptchaController {
    private val mutex = Mutex()
    private val _currentChallenge = MutableStateFlow<CaptchaChallenge?>(null)
    val currentChallenge: StateFlow<CaptchaChallenge?> = _currentChallenge.asStateFlow()

    suspend fun requestChallenge(
        url: String,
        sourceId: String,
        userAgent: String,
        mode: WebViewChallengeMode = WebViewChallengeMode.CAPTCHA_MANUAL,
        watchCookieName: String? = null
    ): Boolean {
        return mutex.withLock {
            val deferred = CompletableDeferred<Boolean>()
            _currentChallenge.value = CaptchaChallenge(
                url = url,
                sourceId = sourceId,
                userAgent = userAgent,
                mode = mode,
                watchCookieName = watchCookieName,
                deferred = deferred
            )
            try {
                deferred.await()
            } finally {
                _currentChallenge.value = null
            }
        }
    }

    fun resolveCurrentChallenge(success: Boolean) {
        val challenge = _currentChallenge.value ?: return
        if (!challenge.deferred.isCompleted) {
            challenge.deferred.complete(success)
        }
    }
}
