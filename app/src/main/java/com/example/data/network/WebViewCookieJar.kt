package com.example.data.network

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import java.util.concurrent.ConcurrentHashMap

class WebViewCookieJar : CookieJar {

    private val memoryFallback = ConcurrentHashMap<String, MutableList<Cookie>>()

    private val cookieManager: CookieManager?
        get() = runCatching { CookieManager.getInstance() }.getOrNull()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val cm = cookieManager
        if (cm != null) {
            val urlStr = url.toString()
            cookies.forEach { cookie ->
                cm.setCookie(urlStr, cookie.toString())
            }
            cm.flush()
        } else {
            val hostCookies = memoryFallback.getOrPut(url.host) { mutableListOf() }
            synchronized(hostCookies) {
                cookies.forEach { newCookie ->
                    hostCookies.removeAll { it.name == newCookie.name && it.path == newCookie.path }
                    hostCookies.add(newCookie)
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val cm = cookieManager
        if (cm != null) {
            val raw = cm.getCookie(url.toString()) ?: return emptyList()
            return raw.split(';')
                .mapNotNull { part ->
                    val trimmed = part.trim()
                    if (trimmed.isEmpty()) null else Cookie.parse(url, trimmed)
                }
        }
        val hostCookies = memoryFallback[url.host] ?: return emptyList()
        return synchronized(hostCookies) {
            hostCookies.filter { it.expiresAt >= System.currentTimeMillis() }
        }
    }
}
