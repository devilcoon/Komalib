package com.example

import com.example.util.NaturalOrderComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalOrderComparatorTest {

    @Test
    fun sortsNumbersNaturally() {
        val input = listOf("10.jpg", "2.jpg", "1.jpg", "20.jpg", "3.jpg")
        val sorted = input.sortedWith(NaturalOrderComparator)
        assertEquals(listOf("1.jpg", "2.jpg", "3.jpg", "10.jpg", "20.jpg"), sorted)
    }

    @Test
    fun sortsPrefixedPagesNaturally() {
        val input = listOf("page_10.png", "page_2.png", "page_01.png", "page_100.png", "page_1.png")
        val sorted = input.sortedWith(NaturalOrderComparator)
        assertEquals(
            listOf("page_1.png", "page_01.png", "page_2.png", "page_10.png", "page_100.png"),
            sorted
        )
    }

    @Test
    fun filtersSupportedImagesAndSkipsMacOsMetadata() {
        assertTrue(NaturalOrderComparator.isSupportedImageName("ch1/001.webp"))
        assertTrue(NaturalOrderComparator.isSupportedImageName("page.JPG"))
        assertFalse(NaturalOrderComparator.isSupportedImageName("__MACOSX/ch1/._001.jpg"))
        assertFalse(NaturalOrderComparator.isSupportedImageName(".DS_Store"))
        assertFalse(NaturalOrderComparator.isSupportedImageName("ComicInfo.xml"))
    }
}
