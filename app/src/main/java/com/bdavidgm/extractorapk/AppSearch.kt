package com.bdavidgm.extractorapk

import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.min

/**
 * Filtrado por nombre (y paquete como apoyo): contiene texto normalizado,
 * subcadena en orden (p. ej. "whtsp" → "WhatsApp") y tolerancia a errores
 * tipográficos con distancia de Levenshtein.
 */
object AppSearch {

    fun matches(app: InstalledAppRow, rawQuery: String): Boolean {
        val q = rawQuery.trim()
        if (q.isEmpty()) return true

        val nq = normalizeForSearch(q)
        if (nq.isEmpty()) return true

        val nLabel = normalizeForSearch(app.label)
        val nPkg = normalizeForSearch(app.packageName)

        if (nLabel.contains(nq) || nPkg.contains(nq)) return true
        if (nLabel == nq) return true

        if (nq.length >= 2 && isSubsequence(nq, nLabel)) return true

        val lastSeg = nPkg.substringAfterLast('.')
        if (lastSeg.contains(nq)) return true
        if (nq.length >= 2 && isSubsequence(nq, lastSeg)) return true

        val maxDist = fuzzyMaxEditDistance(nq.length)

        if (nq.length >= 3 && abs(nLabel.length - nq.length) <= maxDist + 4) {
            if (levenshtein(nq, nLabel) <= maxDist) return true
        }

        for (word in tokenizeSearchWords(app.label)) {
            if (word.contains(nq)) return true
            if (nq.length >= 2 && isSubsequence(nq, word)) return true
            if (nq.length >= 2 && abs(word.length - nq.length) <= maxDist + 3) {
                if (levenshtein(nq, word) <= maxDist) return true
            }
        }

        return false
    }

    private fun normalizeForSearch(s: String): String {
        val nfd = Normalizer.normalize(s, Normalizer.Form.NFD)
        return buildString(nfd.length) {
            for (ch in nfd) {
                if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) {
                    append(ch.lowercaseChar())
                }
            }
        }
    }

    private fun tokenizeSearchWords(label: String): List<String> {
        return label.split(Regex("[\\s\\p{Punct}]+"))
            .map { normalizeForSearch(it) }
            .filter { it.isNotEmpty() }
    }

    private fun isSubsequence(needle: String, haystack: String): Boolean {
        var i = 0
        for (c in haystack) {
            if (i < needle.length && c == needle[i]) i++
        }
        return i == needle.length
    }

    private fun fuzzyMaxEditDistance(queryLen: Int): Int {
        if (queryLen <= 2) return 1
        return min(4, maxOf(2, queryLen / 3))
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val curr = IntArray(b.length + 1)
            curr[0] = i
            val ca = a[i - 1]
            for (j in 1..b.length) {
                val cost = if (ca == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    prev[j] + 1,
                    curr[j - 1] + 1,
                    prev[j - 1] + cost,
                )
            }
            prev = curr
        }
        return prev[b.length]
    }
}
