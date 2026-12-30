package com.bozinsky.atomwatch

import java.text.Normalizer
import java.util.Locale

/** Prepares a place name for the small window in the middle of the face. */
object CityLabel {
    private const val MAX_LINE = 20
    private const val ONE_LINE = 11

    /** Upper case without accents, on one line or, when long, on two lines of similar length. */
    fun lines(city: String): List<String> {
        val text = plain(city)
        if (text.length <= ONE_LINE) return listOf(text)
        val breaks = text.indices.filter { text[it] == ' ' || text[it] == '-' }
        val best = breaks.minByOrNull { maxOf(it, text.length - it - 1) } ?: return listOf(text.take(MAX_LINE))
        val first = text.substring(0, if (text[best] == '-') best + 1 else best)
        return listOf(first.take(MAX_LINE), text.substring(best + 1).take(MAX_LINE))
    }

    private fun plain(s: String): String = Normalizer.normalize(s.trim(), Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .replace('’', '\'')
        .replace("ø", "o").replace("Ø", "O").replace("ł", "l").replace("Ł", "L").replace("đ", "d").replace("Đ", "D")
        .replace("æ", "ae").replace("Æ", "AE").replace("œ", "oe").replace("Œ", "OE").replace("ı", "i")
        .replace(Regex("\\s+"), " ")
        .uppercase(Locale.ROOT)
}
