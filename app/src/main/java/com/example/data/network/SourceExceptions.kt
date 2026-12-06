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

fun Throwable.toReadableSourceError(): String {
    return when (this) {
        is NoNetworkException -> "Нет подключения к интернету"
        is ChapterNotFoundException -> "Глава не найдена"
        is SiteUnavailableException -> message ?: "Сайт недоступен. Попробуйте позже"
        is CaptchaCancelledException -> "Проверка безопасности отменена"
        is CaptchaRequiredException -> "Требуется проверка Cloudflare / капча"
        is java.net.UnknownHostException -> "Нет подключения к интернету"
        is java.net.SocketTimeoutException -> "Превышено время ожидания ответа от сайта"
        is IOException -> message ?: "Ошибка сети при обращении к сайту"
        else -> message ?: "Неизвестная ошибка"
    }
}
