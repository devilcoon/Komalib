package com.example.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.io.IOException
import java.util.concurrent.TimeUnit

class NetworkClient(
    private val context: Context,
    private val captchaController: CaptchaController,
    private val rateLimiter: RateLimiter = RateLimiter(minIntervalMs = 500L)
) {
    val cookieJar = WebViewCookieJar()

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
            val updated = original.newBuilder()
                .header("User-Agent", MOBILE_CHROME_USER_AGENT)
                .header(
                    "Accept",
                    "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
                )
                .header("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8,en;q=0.7")
                .build()
            chain.proceed(updated)
        }
        .build()

    suspend fun fetchDocument(
        sourceId: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        isChapterRequest: Boolean = false
    ): Document {
        val html = fetchString(sourceId, url, headers, isChapterRequest)
        return Jsoup.parse(html, url)
    }

    suspend fun fetchString(
        sourceId: String,
        url: String,
        headers: Map<String, String> = emptyMap(),
        isChapterRequest: Boolean = false
    ): String {
        return executeWithCaptchaAndRetry(
            sourceId = sourceId,
            url = url,
            headers = headers,
            isChapterRequest = isChapterRequest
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
        return executeWithCaptchaAndRetry(sourceId, imageUrl, headers) { response ->
            val contentType = response.header("Content-Type")
            val bytes = response.body?.bytes()
                ?: throw SiteUnavailableException(response.code, "Пустой ответ при загрузке изображения")
            bytes to contentType
        }
    }

    private suspend fun <T> executeWithCaptchaAndRetry(
        sourceId: String,
        url: String,
        headers: Map<String, String>,
        isChapterRequest: Boolean = false,
        maxRetries: Int = 2,
        parser: (Response) -> T
    ): T {
        ensureNetworkConnected()

        var captchaAttempts = 0
        var lastError: Throwable? = null

        while (true) {
            var attempt = 0
            while (attempt <= maxRetries) {
                try {
                    return rateLimiter.withRateLimit(sourceId) {
                        withContext(Dispatchers.IO) {
                            val reqBuilder = Request.Builder().url(url)
                            headers.forEach { (k, v) -> reqBuilder.header(k, v) }
                            okHttpClient.newCall(reqBuilder.build()).execute().use { response ->
                                val code = response.code
                                if (isChallengeResponse(response)) {
                                    // Read small snippet to confirm challenge or consume body cleanly
                                    response.body?.close()
                                    throw CaptchaRequiredException(url, sourceId)
                                }

                                if (code == 404 || code == 410) {
                                    throw ChapterNotFoundException(
                                        if (isChapterRequest) "Глава не найдена" else "Страница не найдена (404)"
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
                } catch (captcha: CaptchaRequiredException) {
                    if (captchaAttempts >= 1) {
                        throw captcha
                    }
                    captchaAttempts++
                    val solved = captchaController.requestChallenge(captcha.url, captcha.sourceId)
                    if (!solved) {
                        throw CaptchaCancelledException()
                    }
                    // Break inner retry loop and re-request with fresh WebView cookies
                    break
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

            if (captchaAttempts == 0) {
                throw (lastError as? SourceException) ?: SiteUnavailableException(cause = lastError)
            }
        }
    }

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
    }
}
