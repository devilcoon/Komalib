package com.example.data.palette

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.example.data.local.CoverPaletteEntity
import com.example.data.local.MangaDao
import com.example.data.network.NetworkClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.roundToInt

data class CoverColors(
    val titleKey: String,
    val coverUri: String,
    val dominantArgb: Int? = null,
    val vibrantArgb: Int? = null,
    val mutedArgb: Int? = null,
    val darkMutedArgb: Int? = null
)

data class ResolvedDynamicColors(
    val accent: Color,
    val onAccent: Color,
    val cardBorder: Color,
    val readerHudBackground: Color,
    val readerProgressAccent: Color
)

class CoverPaletteManager(
    private val context: Context,
    private val mangaDao: MangaDao,
    private val networkClient: NetworkClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val memoryCache = ConcurrentHashMap<String, CoverColors>()
    private val inFlight = ConcurrentHashMap<String, Deferred<CoverColors?>>()
    private val blurredBitmapCache = LruCache<String, Bitmap>(24)

    private val _palettesFlow = MutableStateFlow<Map<String, CoverColors>>(emptyMap())
    val palettesFlow: StateFlow<Map<String, CoverColors>> = _palettesFlow.asStateFlow()

    fun getCached(titleKey: String, expectedCoverUri: String? = null): CoverColors? {
        val cached = memoryCache[titleKey] ?: return null
        if (expectedCoverUri != null && cached.coverUri != expectedCoverUri) return null
        return cached
    }

    fun requestExtraction(
        titleKey: String,
        coverUri: String?,
        sourceBaseUrl: String? = null
    ) {
        if (coverUri.isNullOrBlank()) return
        val existing = memoryCache[titleKey]
        if (existing != null && existing.coverUri == coverUri) return

        scope.launch {
            getOrExtract(titleKey, coverUri, sourceBaseUrl)
        }
    }

    suspend fun getOrExtract(
        titleKey: String,
        coverUri: String?,
        sourceBaseUrl: String? = null
    ): CoverColors? {
        if (coverUri.isNullOrBlank()) return null

        memoryCache[titleKey]?.let { cached ->
            if (cached.coverUri == coverUri) return cached
        }

        val deferred = inFlight.compute(titleKey) { _, current ->
            if (current != null && current.isActive) {
                current
            } else {
                scope.async {
                    loadFromDbOrExtract(titleKey, coverUri, sourceBaseUrl)
                }
            }
        }

        return try {
            deferred?.await()
        } finally {
            if (deferred?.isCompleted == true) {
                inFlight.remove(titleKey, deferred)
            }
        }
    }

    private suspend fun loadFromDbOrExtract(
        titleKey: String,
        coverUri: String,
        sourceBaseUrl: String?
    ): CoverColors? {
        val dbCached = runCatching { mangaDao.getCoverPalette(titleKey) }.getOrNull()
        if (dbCached != null && dbCached.coverUri == coverUri) {
            val colors = CoverColors(
                titleKey = titleKey,
                coverUri = coverUri,
                dominantArgb = dbCached.dominantArgb,
                vibrantArgb = dbCached.vibrantArgb,
                mutedArgb = dbCached.mutedArgb,
                darkMutedArgb = dbCached.darkMutedArgb
            )
            publish(colors)
            return colors
        }

        val bitmap = loadSmallBitmap(coverUri, maxSidePx = MAX_PALETTE_SIDE_PX, sourceBaseUrl = sourceBaseUrl)
            ?: return null

        val extracted = withContext(Dispatchers.Default) {
            extractFromBitmap(titleKey, coverUri, bitmap)
        }

        runCatching {
            mangaDao.upsertCoverPalette(
                CoverPaletteEntity(
                    titleKey = titleKey,
                    coverUri = coverUri,
                    dominantArgb = extracted.dominantArgb,
                    vibrantArgb = extracted.vibrantArgb,
                    mutedArgb = extracted.mutedArgb,
                    darkMutedArgb = extracted.darkMutedArgb,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
        publish(extracted)
        return extracted
    }

    private fun publish(colors: CoverColors) {
        memoryCache[colors.titleKey] = colors
        _palettesFlow.update { current -> current + (colors.titleKey to colors) }
    }

    suspend fun getOrCreateBlurredBackdrop(
        coverUri: String?,
        sourceBaseUrl: String? = null
    ): Bitmap? {
        if (coverUri.isNullOrBlank()) return null
        blurredBitmapCache.get(coverUri)?.let { return it }

        val small = loadSmallBitmap(coverUri, maxSidePx = 72, sourceBaseUrl = sourceBaseUrl) ?: return null
        val blurred = withContext(Dispatchers.Default) {
            fastBoxBlurBitmap(small, radius = 8, passes = 3)
        }
        blurredBitmapCache.put(coverUri, blurred)
        return blurred
    }

    private suspend fun loadSmallBitmap(
        coverUri: String,
        maxSidePx: Int,
        sourceBaseUrl: String?
    ): Bitmap? {
        return runCatching {
            val isRemote = coverUri.startsWith("http://") || coverUri.startsWith("https://")
            val data: Any = if (isRemote) coverUri else Uri.parse(coverUri)
            val request = ImageRequest.Builder(context)
                .data(data)
                .size(maxSidePx)
                .scale(Scale.FIT)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .apply {
                    if (isRemote) {
                        setHeader("User-Agent", networkClient.userAgent)
                        val referer = sourceBaseUrl?.trimEnd('/')?.plus("/")
                            ?: Uri.parse(coverUri).let { u ->
                                if (!u.scheme.isNullOrBlank() && !u.host.isNullOrBlank()) {
                                    "${u.scheme}://${u.host}/"
                                } else null
                            }
                        if (!referer.isNullOrBlank()) {
                            setHeader("Referer", referer)
                        }
                    }
                }
                .build()

            val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
            val rawBitmap = drawableToSoftwareBitmap(result.drawable) ?: return null
            downscaleBitmapToMax(rawBitmap, maxSidePx)
        }.getOrNull()
    }

    companion object {
        const val MAX_PALETTE_SIDE_PX = 128

        fun localKey(titleId: Long): String = "local_$titleId"
        fun onlineKey(sourceId: String, titleUrl: String): String = "online_${sourceId}_$titleUrl"

        fun downscaleBitmapToMax(source: Bitmap, maxSidePx: Int = MAX_PALETTE_SIDE_PX): Bitmap {
            val w = source.width.coerceAtLeast(1)
            val h = source.height.coerceAtLeast(1)
            val maxDim = max(w, h)
            val soft = if (source.config == Bitmap.Config.HARDWARE) {
                source.copy(Bitmap.Config.ARGB_8888, false) ?: source
            } else {
                source
            }
            if (maxDim <= maxSidePx) return soft

            val scale = maxSidePx.toFloat() / maxDim.toFloat()
            val targetW = (w * scale).roundToInt().coerceAtLeast(1)
            val targetH = (h * scale).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(soft, targetW, targetH, true)
        }

        fun extractFromBitmap(
            titleKey: String,
            coverUri: String,
            bitmap: Bitmap
        ): CoverColors {
            val scaled = downscaleBitmapToMax(bitmap, MAX_PALETTE_SIDE_PX)
            val palette = Palette.from(scaled).generate()
            return CoverColors(
                titleKey = titleKey,
                coverUri = coverUri,
                dominantArgb = palette.dominantSwatch?.rgb,
                vibrantArgb = palette.vibrantSwatch?.rgb,
                mutedArgb = palette.mutedSwatch?.rgb,
                darkMutedArgb = palette.darkMutedSwatch?.rgb
            )
        }

        /**
         * Adjusts foreground color lightness in HSL until WCAG contrast ratio against [backgroundArgb]
         * is at least [minRatio] (default 4.5:1).
         */
        fun ensureContrast(
            foregroundArgb: Int,
            backgroundArgb: Int,
            minRatio: Double = 4.5
        ): Int {
            val opaqueFg = ColorUtils.setAlphaComponent(foregroundArgb, 255)
            val opaqueBg = ColorUtils.setAlphaComponent(backgroundArgb, 255)
            if (ColorUtils.calculateContrast(opaqueFg, opaqueBg) >= minRatio) {
                return opaqueFg
            }

            val bgLuminance = ColorUtils.calculateLuminance(opaqueBg)
            val shouldLighten = bgLuminance < 0.5
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(opaqueFg, hsl)
            val baseLightness = hsl[2]

            var low = if (shouldLighten) baseLightness else 0f
            var high = if (shouldLighten) 1f else baseLightness
            var bestColor = if (shouldLighten) android.graphics.Color.WHITE else android.graphics.Color.BLACK

            // Binary search for minimal lightness change meeting contrast threshold
            repeat(18) {
                val mid = (low + high) * 0.5f
                hsl[2] = mid
                val candidate = ColorUtils.HSLToColor(hsl)
                val ratio = ColorUtils.calculateContrast(candidate, opaqueBg)
                if (ratio >= minRatio) {
                    bestColor = candidate
                    if (shouldLighten) {
                        high = mid
                    } else {
                        low = mid
                    }
                } else {
                    if (shouldLighten) {
                        low = mid
                    } else {
                        high = mid
                    }
                }
            }
            return bestColor
        }

        fun pickReadableOnColor(backgroundArgb: Int): Int {
            val opaqueBg = ColorUtils.setAlphaComponent(backgroundArgb, 255)
            val whiteContrast = ColorUtils.calculateContrast(android.graphics.Color.WHITE, opaqueBg)
            val darkInk = 0xFF111318.toInt()
            val darkContrast = ColorUtils.calculateContrast(darkInk, opaqueBg)
            return if (whiteContrast >= darkContrast) android.graphics.Color.WHITE else darkInk
        }

        fun resolveForTheme(
            coverColors: CoverColors?,
            screenBackground: Color,
            fallbackPrimary: Color,
            fallbackOutline: Color,
            fallbackReaderHud: Color
        ): ResolvedDynamicColors {
            if (coverColors == null) {
                val fallbackBg = fallbackPrimary.toArgb()
                return ResolvedDynamicColors(
                    accent = fallbackPrimary,
                    onAccent = Color(pickReadableOnColor(fallbackBg)),
                    cardBorder = fallbackOutline,
                    readerHudBackground = fallbackReaderHud,
                    readerProgressAccent = fallbackPrimary
                )
            }

            val bgArgb = screenBackground.toArgb()
            val rawAccent = coverColors.vibrantArgb
                ?: coverColors.dominantArgb
                ?: fallbackPrimary.toArgb()
            val contrastedAccentArgb = ensureContrast(rawAccent, bgArgb, minRatio = 4.5)

            val rawBorder = coverColors.mutedArgb
                ?: coverColors.dominantArgb
                ?: fallbackOutline.toArgb()

            val rawDarkMuted = coverColors.darkMutedArgb ?: fallbackReaderHud.toArgb()
            val readerHudBg = Color(rawDarkMuted).copy(alpha = 0.85f)
            val readerHudOpaque = ColorUtils.compositeColors(
                ColorUtils.setAlphaComponent(rawDarkMuted, (0.85f * 255).roundToInt()),
                0xFF08090C.toInt()
            )
            val readerProgressArgb = ensureContrast(
                foregroundArgb = coverColors.vibrantArgb ?: coverColors.dominantArgb ?: fallbackPrimary.toArgb(),
                backgroundArgb = readerHudOpaque,
                minRatio = 4.5
            )

            return ResolvedDynamicColors(
                accent = Color(contrastedAccentArgb),
                onAccent = Color(pickReadableOnColor(contrastedAccentArgb)),
                cardBorder = Color(rawBorder),
                readerHudBackground = readerHudBg,
                readerProgressAccent = Color(readerProgressArgb)
            )
        }

        private fun drawableToSoftwareBitmap(drawable: Drawable): Bitmap? {
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                val bmp = drawable.bitmap
                return if (bmp.config == Bitmap.Config.HARDWARE) {
                    bmp.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    bmp
                }
            }
            val w = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(MAX_PALETTE_SIDE_PX)
            val h = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(MAX_PALETTE_SIDE_PX)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            return bmp
        }

        fun fastBoxBlurBitmap(source: Bitmap, radius: Int = 8, passes: Int = 3): Bitmap {
            val w = source.width.coerceAtLeast(1)
            val h = source.height.coerceAtLeast(1)
            val soft = if (source.config != Bitmap.Config.ARGB_8888) {
                source.copy(Bitmap.Config.ARGB_8888, true)
            } else {
                source.copy(Bitmap.Config.ARGB_8888, true)
            }
            val pixels = IntArray(w * h)
            val temp = IntArray(w * h)
            soft.getPixels(pixels, 0, w, 0, 0, w, h)
            val r = radius.coerceIn(1, 20)
            val window = r * 2 + 1

            repeat(passes) {
                // Horizontal pass
                for (y in 0 until h) {
                    val rowOffset = y * w
                    for (x in 0 until w) {
                        var sumA = 0
                        var sumR = 0
                        var sumG = 0
                        var sumB = 0
                        for (dx in -r..r) {
                            val sx = (x + dx).coerceIn(0, w - 1)
                            val c = pixels[rowOffset + sx]
                            sumA += (c ushr 24) and 0xFF
                            sumR += (c ushr 16) and 0xFF
                            sumG += (c ushr 8) and 0xFF
                            sumB += c and 0xFF
                        }
                        temp[rowOffset + x] = ((sumA / window) shl 24) or
                            ((sumR / window) shl 16) or
                            ((sumG / window) shl 8) or
                            (sumB / window)
                    }
                }
                // Vertical pass
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        var sumA = 0
                        var sumR = 0
                        var sumG = 0
                        var sumB = 0
                        for (dy in -r..r) {
                            val sy = (y + dy).coerceIn(0, h - 1)
                            val c = temp[sy * w + x]
                            sumA += (c ushr 24) and 0xFF
                            sumR += (c ushr 16) and 0xFF
                            sumG += (c ushr 8) and 0xFF
                            sumB += c and 0xFF
                        }
                        pixels[y * w + x] = ((sumA / window) shl 24) or
                            ((sumR / window) shl 16) or
                            ((sumG / window) shl 8) or
                            (sumB / window)
                    }
                }
            }
            soft.setPixels(pixels, 0, w, 0, 0, w, h)
            return soft
        }
    }
}
