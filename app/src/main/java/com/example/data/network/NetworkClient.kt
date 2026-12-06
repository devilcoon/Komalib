package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.webkit.CookieManager
import android.webkit.WebSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class FetchedDocument(
    val finalUrl: String,
    val statusCode: Int,
    val document: Document
)

class NetworkClient(
    private val context: Context,
    private val captchaController: CaptchaController,
    private val rateLimiter: RateLimiter = RateLimiter(minIntervalMs = 334L)
) {
    val cookieJar = WebViewCookieJar()

    val userAgent: String by lazy {
        runCatching { WebSettings.getDefaultUserAgent(context) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: MOBILE_CHROME_USER_AGENT
    }

    private val lastGuardSuccessMs = ConcurrentHashMap<String, Long>()

    init {
        runCatching { CookieManager.getInstance().setAcceptCookie(true) }
    }

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .addInterceptor { chain ->
            val original = chain.request()
            val builder = original.newBuilder()
                .header("User-Agent", userAgent)
                .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")

            if (original.header("Accept") == null) {
                builder.header(
                    "Accept",
                    "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
                )
            }

            // Ensure Com-X image hosts always receive the required Referer even from Coil AsyncImage
            val host = original.url.host.lowercase()
            if (original.header("Referer") == null &&
                (host == "img.com-x.life" || host == "rus.com-x.life" || host.endsWith(".com-x.life"))
            ) {
                builder.header("Referer", "https://com-x.life/")
            }

            chain.proceed(builder.build())
        }
        .build()

    suspend fun openInWebView(url: String, sourceId: String): Boolean {
        return captchaController.requestChallenge(
            url = url,
            sourceId = sourceId,
            userAgent = userAgent,
            mode = WebViewChallengeMode.LOGIN_OR_BROWSE
        )
    }

    suspend fun fetchDocument(
        sourceId: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        isChapterRequest: Boolean = false
    ): Document = fetchDocumentResult(
        sourceId = sourceId,
        url = url,
        headers = headers,
        isChapterRequest = isChapterRequest
    ).document

    suspend fun fetchDocumentResult(
        sourceId: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        isChapterRequest: Boolean = false,
        handleAuth403: Boolean = false
    ): FetchedDocument {
        return executeWithProtectionAndRetry(
            sourceId = sourceId,
            url = url,
            formFields = null,
            headers = headers,
            isChapterRequest = isChapterRequest,
            handleAuth403 = handleAuth403,
            skipRateLimit = false
        ) { response ->
            val finalUrl = response.request.url.toString()
            val html = response.body?.string().orEmpty()
            FetchedDocument(
                finalUrl = finalUrl,
                statusCode = response.code,
                document = Jsoup.parse(html, finalUrl)
            )
        }
    }

    suspend fun postFormDocumentResult(
        sourceId: String,
        url: String,
        formFields: Map<String, String>,
        headers: Map<String, String> = emptyMap()
    ): FetchedDocument {
        return executeWithProtectionAndRetry(
            sourceId = sourceId,
            url = url,
            formFields = formFields,
            headers = headers,
            isChapterRequest = false,
            handleAuth403 = false,
            skipRateLimit = false
        ) { response ->
            val finalUrl = response.request.url.toString()
            val html = response.body?.string().orEmpty()
            FetchedDocument(
                finalUrl = finalUrl,
                statusCode = response.code,
                document = Jsoup.parse(html, finalUrl)
            )
        }
    }

    suspend fun fetchString(
        sourceId: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        isChapterRequest: Boolean = false
    ): String {
        return executeWithProtectionAndRetry(
            sourceId = sourceId,
            url = url,
            formFields = null,
            headers = headers,
            isChapterRequest = isChapterRequest,
            handleAuth403 = false,
            skipRateLimit = false
        ) { response ->
            response.body?.string().orEmpty()
        }
    }

    suspend fun downloadImageBytes(
        sourceId: String,
        imageUrl: String,
        refererUrl: String? = null
    ): Pair<ByteArray, String?> {
        val headers = buildMap {
            put("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            if (!refererUrl.isNullOrBlank()) {
                put("Referer", refererUrl)
            }
        }
        return executeWithProtectionAndRetry(
            sourceId = sourceId,
            url = imageUrl,
            formFields = null,
            headers = headers,
            isChapterRequest = false,
            handleAuth403 = false,
            skipRateLimit = true
        ) { response ->
            val contentType = response.header("Content-Type")
            val bytes = response.body?.bytes()
                ?: throw SiteUnavailableException(response.code, "Пустой ответ при загрузке изображения")
            bytes to contentType
        }
    }

    /**
     * Fast image reachability probe (no rate limit). Returns true only if server responds 2xx with image bytes.
     */
    suspend fun probeImageReachable(
        imageUrl: String,
        refererUrl: String? = null
    ): Boolean = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) return@withContext false
        runCatching {
            val reqBuilder = Request.Builder()
                .url(imageUrl)
                .header("Accept", "image/avif,image/webp,image/apng,image/*,*/*;q=0.8")
            if (!refererUrl.isNullOrBlank()) {
                reqBuilder.header("Referer", refererUrl)
            }
            okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                response.isSuccessful
            }
        }.getOrDefault(false)
    }

    private suspend fun <T> executeWithProtectionAndRetry(
        sourceId: String,
        url: String,
        formFields: Map<String, String>?,
        headers: Map<String, String>,
        isChapterRequest: Boolean,
        handleAuth403: Boolean,
        skipRateLimit: Boolean,
        maxRetries: Int = 2,
        parser: (Response) -> T
    ): T {
        ensureNetworkConnected()

        var challengeAttempts = 0
        var lastError: Throwable? = null

        while (true) {
            var attempt = 0
            while (attempt <= maxRetries) {
                try {
                    val callBlock: suspend () -> T = {
                        withContext(Dispatchers.IO) {
                            val reqBuilder = Request.Builder().url(url)
                            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                            if (formFields != null) {
                                val formBody = FormBody.Builder().apply {
                                    formFields.forEach { (k, v) -> add(k, v) }
                                }.build()
                                reqBuilder.post(formBody)
                            }
                            okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                                val code = response.code
                                val finalUrl = response.request.url
                                val firstSegment = finalUrl.pathSegments.firstOrNull().orEmpty()

                                // 1. Site browser protection redirect to /_c/...
                                if (firstSegment == "_c") {
                                    response.body?.close()
                                    throw GuardChallengeException(url, sourceId)
                                }

                                // 2. Chapter availability checks
                                if (isChapterRequest && (
                                        finalUrl.encodedPath.endsWith("/404.html", ignoreCase = true) ||
                                            code == 403 || code == 302 || code == 304 || code == 404 || code == 410
                                        )
                                ) {
                                    response.body?.close()
                                    throw ChapterNotFoundException("Глава недоступна")
                                }

                                // 3. Cloudflare / CAPTCHA check
                                if (isChallengeResponse(response)) {
                                    response.body?.close()
                                    throw CaptchaRequiredException(url, sourceId)
                                }

                                // 4. Auth 403 check
                                if (handleAuth403 && code == 403) {
                                    response.body?.close()
                                    throw AuthRequiredException(url, sourceId)
                                }

                                if (code == 404 || code == 410) {
                                    throw ChapterNotFoundException(
                                        if (isChapterRequest) "Глава недоступна" else "Страница не найдена (404)"
                                    )
                                }

                                if (code in 500..599) {
                                    throw SiteUnavailableException(code)
                                }

                                if (!response.isSuccessful) {
                                    throw SiteUnavailableException(code)
                                }

                                val bodyPeak = response.peekBody(32 * 1024).string()
                                if (looksLikeChallengeHtml(bodyPeak)) {
                                    throw CaptchaRequiredException(url, sourceId)
                                }

                                parser(response)
                            }
                        }
                    }

                    return if (skipRateLimit) {
                        callBlock()
                    } else {
                        rateLimiter.withRateLimit(sourceId, callBlock)
                    }
                } catch (guard: GuardChallengeException) {
                    val lastSuccess = lastGuardSuccessMs[sourceId] ?: 0L
                    val withinCooldown = System.currentTimeMillis() - lastSuccess < GUARD_COOLDOWN_MS
                    if (withinCooldown) {
                        // Within 5s cooldown after a successful __guard_trust: do not reopen WebView
                        if (attempt >= maxRetries) {
                            throw GuardFailedException(guard.url, guard.sourceId)
                        }
                        attempt++
                        delay(400L)
                        continue
                    }

                    if (challengeAttempts >= 1) {
                        throw GuardFailedException(guard.url, guard.sourceId)
                    }
                    challengeAttempts++
                    val solved = captchaController.requestChallenge(
                        url = guard.url,
                        sourceId = guard.sourceId,
                        userAgent = userAgent,
                        mode = WebViewChallengeMode.GUARD_COOKIE,
                        watchCookieName = GUARD_COOKIE_NAME
                    )
                    if (!solved) {
                        throw GuardFailedException(guard.url, guard.sourceId)
                    }
                    lastGuardSuccessMs[sourceId] = System.currentTimeMillis()
                    break
                } catch (captcha: CaptchaRequiredException) {
                    if (challengeAttempts >= 1) {
                        throw captcha
                    }
                    challengeAttempts++
                    val solved = captchaController.requestChallenge(
                        url = captcha.url,
                        sourceId = captcha.sourceId,
                        userAgent = userAgent,
                        mode = WebViewChallengeMode.CAPTCHA_MANUAL
                    )
                    if (!solved) {
                        throw CaptchaCancelledException()
                    }
                    break
                } catch (auth: AuthRequiredException) {
                    throw auth
                } catch (guardFail: GuardFailedException) {
                    throw guardFail
                } catch (notFound: ChapterNotFoundException) {
                    throw notFound
                } catch (noNet: NoNetworkException) {
                    throw noNet
                } catch (io: IOException) {
                    lastError = io
                    if (!isNetworkAvailable()) {
                        throw NoNetworkException(cause = io)
                    }
                    if (attempt >= maxRetries) {
                        throw (io as? SourceException)
                            ?: SiteUnavailableException(message = io.message ?: "Сайт недоступен", cause = io)
                    }
                    attempt++
                    delay(500L * attempt)
                }
            }

            if (challengeAttempts == 0) {
                throw (lastError as? SourceException) ?: SiteUnavailableException(cause = lastError)
            }
        }
    }

    private class GuardChallengeException(val url: String, val sourceId: String) : IOException()

    private fun isChallengeResponse(response: Response): Boolean {
        val code = response.code
        val cfMitigated = response.header("cf-mitigated")
        if (cfMitigated.equals("challenge", ignoreCase = true)) {
            return true
        }
        if (code == 403 || code == 503 || code == 429) {
            val server = response.header("Server").orEmpty()
            val snippet = runCatching { response.peekBody(16 * 1024).string() }.getOrDefault("")
            if (server.contains("cloudflare", ignoreCase = true) || looksLikeChallengeHtml(snippet)) {
                return true
            }
        }
        return false
    }

    private fun looksLikeChallengeHtml(html: String): Boolean {
        if (html.isEmpty()) return false
        val lower = html.lowercase()
        return lower.contains("cf-browser-verification") ||
            lower.contains("cf-turnstile") ||
            lower.contains("cdn-cgi/challenge-platform") ||
            (lower.contains("just a moment") && lower.contains("cloudflare")) ||
            lower.contains("g-recaptcha") ||
            lower.contains("hcaptcha")
    }

    private fun ensureNetworkConnected() {
        if (!isNetworkAvailable()) {
            throw NoNetworkException()
        }
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val activeNetwork = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    companion object {
        const val MOBILE_CHROME_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        const val GUARD_COOKIE_NAME = "__guard_trust"
        const val GUARD_COOLDOWN_MS = 5_000L
    }
}
