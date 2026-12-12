package com.localpdf.png2pdf.data

object NaturalNameComparator : Comparator<String> {
    override fun compare(a: String?, b: String?): Int {
        if (a === b) return 0
        if (a == null) return -1
        if (b == null) return 1

        var i = 0
        var j = 0
        val lenA = a.length
        val lenB = b.length

        while (i < lenA && j < lenB) {
            val chA = a[i]
            val chB = b[j]

            if (chA.isDigit() && chB.isDigit()) {
                val startA = i
                while (i < lenA && a[i].isDigit()) i++
                val startB = j
                while (j < lenB && b[j].isDigit()) j++

                val numA = a.substring(startA, i).trimStart('0')
                val numB = b.substring(startB, j).trimStart('0')

                if (numA.length != numB.length) {
                    return numA.length.compareTo(numB.length)
                }
                val cmp = numA.compareTo(numB)
                if (cmp != 0) return cmp
                // Tie-break by original digit length (e.g. "01" vs "1")
                val rawLenCmp = (i - startA).compareTo(j - startB)
                if (rawLenCmp != 0) return rawLenCmp
            } else {
                val cmp = chA.lowercaseChar().compareTo(chB.lowercaseChar())
                if (cmp != 0) return cmp
                i++
                j++
            }
        }
        return lenA.compareTo(lenB)
    }

    fun sanitizePdfBaseName(raw: String, fallback: String = "document"): String {
        val withoutExt = raw.trim().removeSuffix(".pdf").removeSuffix(".PDF")
        val cleaned = withoutExt
            .replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_")
            .trim(' ', '.')
        return cleaned.ifBlank { fallback }
    }

    fun ensurePdfExtension(raw: String, fallback: String = "document"): String {
        return sanitizePdfBaseName(raw, fallback) + ".pdf"
    }

    fun deduplicateFileName(desiredFileName: String, existingLowerCase: MutableSet<String>): String {
        val normalizedDesired = ensurePdfExtension(desiredFileName)
        if (existingLowerCase.add(normalizedDesired.lowercase())) {
            return normalizedDesired
        }
        val base = normalizedDesired.removeSuffix(".pdf")
        var counter = 1
        while (true) {
            val candidate = "$base ($counter).pdf"
            if (existingLowerCase.add(candidate.lowercase())) {
                return candidate
            }
            counter++
        }
    }
}
