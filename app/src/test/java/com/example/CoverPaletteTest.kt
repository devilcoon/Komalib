package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.palette.CoverColors
import com.example.data.palette.CoverPaletteManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CoverPaletteTest {

    @Test
    fun `downscaleBitmapToMax limits longest edge to 128px`() {
        val wide = Bitmap.createBitmap(512, 256, Bitmap.Config.ARGB_8888)
        val scaledWide = CoverPaletteManager.downscaleBitmapToMax(wide, 128)
        assertEquals(128, scaledWide.width)
        assertEquals(64, scaledWide.height)

        val tall = Bitmap.createBitmap(300, 600, Bitmap.Config.ARGB_8888)
        val scaledTall = CoverPaletteManager.downscaleBitmapToMax(tall, 128)
        assertEquals(64, scaledTall.width)
        assertEquals(128, scaledTall.height)

        val small = Bitmap.createBitmap(100, 80, Bitmap.Config.ARGB_8888)
        val untouched = CoverPaletteManager.downscaleBitmapToMax(small, 128)
        assertEquals(100, untouched.width)
        assertEquals(80, untouched.height)
    }

    @Test
    fun `extractFromBitmap extracts palette swatches from colorful cover`() {
        val bitmap = Bitmap.createBitmap(256, 384, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint()
        paint.color = android.graphics.Color.rgb(220, 48, 92)
        canvas.drawRect(0f, 0f, 256f, 220f, paint)
        paint.color = android.graphics.Color.rgb(24, 34, 62)
        canvas.drawRect(0f, 220f, 256f, 384f, paint)

        val extracted = CoverPaletteManager.extractFromBitmap(
            titleKey = "local_42",
            coverUri = "content://cover/42",
            bitmap = bitmap
        )

        assertEquals("local_42", extracted.titleKey)
        assertEquals("content://cover/42", extracted.coverUri)
        assertNotNull(extracted.dominantArgb ?: extracted.vibrantArgb ?: extracted.mutedArgb)
    }

    @Test
    fun `ensureContrast enforces at least 4_5 WCAG ratio on dark and light backgrounds`() {
        val darkBg = 0xFF0F1117.toInt()
        val tooDarkFg = 0xFF1F2430.toInt()
        val adjustedOnDark = CoverPaletteManager.ensureContrast(tooDarkFg, darkBg)
        assertTrue(ColorUtils.calculateContrast(adjustedOnDark, darkBg) >= 4.5)

        val lightBg = 0xFFF7F8FC.toInt()
        val tooLightFg = 0xFFE6ECF8.toInt()
        val adjustedOnLight = CoverPaletteManager.ensureContrast(tooLightFg, lightBg)
        assertTrue(ColorUtils.calculateContrast(adjustedOnLight, lightBg) >= 4.5)
    }

    @Test
    fun `resolveForTheme falls back cleanly when cover colors missing and applies 85 percent HUD alpha`() {
        val fallbackPrimary = Color(0xFF7B8BFF)
        val fallbackOutline = Color(0xFF33394D)
        val fallbackHud = Color(0xFF0B0D12)
        val darkBg = Color(0xFF0F1117)

        val fallbackResolved = CoverPaletteManager.resolveForTheme(
            coverColors = null,
            screenBackground = darkBg,
            fallbackPrimary = fallbackPrimary,
            fallbackOutline = fallbackOutline,
            fallbackReaderHud = fallbackHud
        )
        assertEquals(fallbackPrimary, fallbackResolved.accent)
        assertEquals(fallbackOutline, fallbackResolved.cardBorder)
        assertEquals(fallbackHud, fallbackResolved.readerHudBackground)

        val withColors = CoverPaletteManager.resolveForTheme(
            coverColors = CoverColors(
                titleKey = "local_1",
                coverUri = "file:///cover.jpg",
                dominantArgb = 0xFF284880.toInt(),
                vibrantArgb = 0xFF1D3566.toInt(),
                mutedArgb = 0xFF4F5D78.toInt(),
                darkMutedArgb = 0xFF182030.toInt()
            ),
            screenBackground = darkBg,
            fallbackPrimary = fallbackPrimary,
            fallbackOutline = fallbackOutline,
            fallbackReaderHud = fallbackHud
        )
        assertEquals(0.85f, withColors.readerHudBackground.alpha, 0.01f)
        assertEquals(Color(0xFF4F5D78), withColors.cardBorder)
    }

    @Test
    fun `fastBoxBlurBitmap produces same size blurred bitmap`() {
        val src = Bitmap.createBitmap(48, 72, Bitmap.Config.ARGB_8888)
        val blurred = CoverPaletteManager.fastBoxBlurBitmap(src, radius = 6, passes = 2)
        assertEquals(48, blurred.width)
        assertEquals(72, blurred.height)
    }

    @Test
    fun `migration 4 to 5 drops retro xp tables and creates cover_palettes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_4_5_test.db"
        context.deleteDatabase(dbName)

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(object : SupportSQLiteOpenHelper.Callback(4) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        AppDatabase.MIGRATION_3_4.migrate(db)
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val db = helper.writableDatabase
        assertTrue(tableExists(db, "reader_stats"))
        assertTrue(tableExists(db, "achievements"))
        assertTrue(tableExists(db, "last_read_session"))
        assertTrue(tableExists(db, "chapter_xp_log"))

        AppDatabase.MIGRATION_4_5.migrate(db)

        assertFalse(tableExists(db, "reader_stats"))
        assertFalse(tableExists(db, "achievements"))
        assertFalse(tableExists(db, "last_read_session"))
        assertFalse(tableExists(db, "chapter_xp_log"))
        assertTrue(tableExists(db, "cover_palettes"))

        db.close()
        helper.close()
        context.deleteDatabase(dbName)
    }

    private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
        db.query("SELECT name FROM sqlite_master WHERE type='table' AND name=?", arrayOf(tableName)).use { cursor ->
            return cursor.moveToFirst()
        }
    }
}
