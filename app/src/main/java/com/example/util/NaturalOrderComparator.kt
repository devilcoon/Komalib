package com.example.util

/**
 * Compares strings in natural human order so that numbers embedded in filenames
 * sort numerically rather than lexicographically (e.g., "1", "2", "10" instead of "1", "10", "2").
 */
object NaturalOrderComparator : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        var i = 0
        var j = 0
        val lenA = a.length
        val lenB = b.length

        while (i < lenA && j < lenB) {
            val charA = a[i]
            val charB = b[j]

            if (charA.isDigit() && charB.isDigit()) {
                // Skip leading zeros while tracking count for tie-breaking
                var nzA = i
                while (nzA < lenA && a[nzA] == '0') nzA++
                var nzB = j
                while (nzB < lenB && b[nzB] == '0') nzB++

                // Find end of digit runs
                var endA = nzA
                while (endA < lenA && a[endA].isDigit()) endA++
                var endB = nzB
                while (endB < lenB && b[endB].isDigit()) endB++

                val sigLenA = endA - nzA
                val sigLenB = endB - nzB

                // Longer non-zero digit sequence is strictly larger
                if (sigLenA != sigLenB) {
                    return sigLenA.compareTo(sigLenB)
                }

                // Equal significant length: compare digit by digit
                for (k in 0 until sigLenA) {
                    val dA = a[nzA + k]
                    val dB = b[nzB + k]
                    if (dA != dB) {
                        return dA.compareTo(dB)
                    }
                }

                // Numerically equal: tie-break by fewer leading zeros first (e.g., "2" before "02")
                val zerosA = nzA - i
                val zerosB = nzB - j
                if (zerosA != zerosB) {
                    return zerosA.compareTo(zerosB)
                }

                i = endA
                j = endB
            } else {
                val lowerA = charA.lowercaseChar()
                val lowerB = charB.lowercaseChar()
                if (lowerA != lowerB) {
                    return lowerA.compareTo(lowerB)
                }
                i++
                j++
            }
        }

        return (lenA - i).compareTo(lenB - j)
    }

    private val imageExtensions = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif")

    fun isSupportedImageName(name: String): Boolean {
        val clean = name.substringAfterLast('/')
        if (clean.startsWith(".") || name.contains("__MACOSX/", ignoreCase = true)) return false
        val ext = clean.substringAfterLast('.', "").lowercase()
        return ext in imageExtensions
    }

    fun extractLeadingChapterNumber(name: String, fallbackIndex: Float): Float {
        val regex = Regex("""(\d+(?:[.,]\d+)?)""")
        val matches = regex.findAll(name).toList()
        val lastMatch = matches.lastOrNull() ?: return fallbackIndex
        return lastMatch.value.replace(',', '.').toFloatOrNull() ?: fallbackIndex
    }
}
