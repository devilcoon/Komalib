package com.example.data.network

import java.io.IOException

sealed class SourceException(message: String, cause: Throwable? = null) : IOException(message, cause)

class NoNetworkException(
    message: String = "Нет подключения к интернету",
    cause: Throwable? = null
) : SourceException(message, cause)

class SiteUnavailableException(
    val statusCode: Int? = null,
    message: String = if (statusCode != null) {
        "Сайт недоступен (код $statusCode)"
    } else {
        "Сайт недоступен. Попробуйте позже"
    },
    cause: Throwable? = null
) : SourceException(message, cause)

class ChapterNotFoundException(
    message: String = "Глава не найдена",
    cause: Throwable? = null
) : SourceException(message, cause)

class CaptchaRequiredException(
    val url: String,
    val sourceId: String,
    message: String = "Требуется пройти проверку безопасности"
) : SourceException(message)

class CaptchaCancelledException(
    message: String = "Проверка безопасности отменена"
) : SourceException(message)

class GuardFailedException(
    val url: String,
    val sourceId: String,
    message: String = "Открой источник в WebView, чтобы пройти защиту сайта"
) : SourceException(message)

class AuthRequiredException(
    val url: String,
    val sourceId: String,
    message: String = "Нужна авторизация на сайте"
) : SourceException(message)

fun Throwable.toReadableSourceError(): String {
    return when (this) {
        is NoNetworkException -> "Нет подключения к интернету"
        is ChapterNotFoundException -> message ?: "Глава не найдена"
        is AuthRequiredException -> message ?: "Нужна авторизация на сайте"
        is GuardFailedException -> message ?: "Открой источник в WebView, чтобы пройти защиту сайта"
        is SiteUnavailableException -> message ?: "Сайт недоступен. Попробуйте позже"
        is CaptchaCancelledException -> "Проверка безопасности отменена"
        is CaptchaRequiredException -> "Требуется проверка Cloudflare / капча"
        is java.net.UnknownHostException -> "Нет подключения к интернету"
        is java.net.SocketTimeoutException -> "Превышено время ожидания ответа от сайта"
        is IOException -> message ?: "Ошибка сети при обращении к сайту"
        else -> message ?: "Неизвестная ошибка"
    }
}

fun Throwable.webViewRecoveryUrl(): Pair<String, String>? {
    return when (this) {
        is AuthRequiredException -> url to sourceId
        is GuardFailedException -> url to sourceId
        is CaptchaRequiredException -> url to sourceId
        else -> null
    }
}
