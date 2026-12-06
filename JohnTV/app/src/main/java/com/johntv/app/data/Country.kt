package com.johntv.app.data

import java.text.Normalizer

/** Länder-Erkennung für Xtream-Kategorien (z. B. "EU | GREECE", "DE: Sport", "TR ULUSAL"). */
enum class Country(val code: String, val label: String, private val tags: Set<String>, private val words: Regex) {
    GR("gr", "Griechenland", setOf("GR", "GRE", "GREEK"), Regex("GREECE|GREEK|HELLAS|ELLADA|ΕΛΛΑ|ΕΛΛΗΝ")),
    DE("de", "Deutschland", setOf("DE", "GER", "DEU", "GERMAN"), Regex("GERMANY|GERMAN|DEUTSCH|ALMAN")),
    TR("tr", "Türkei", setOf("TR", "TUR", "TURK"), Regex("TURKEY|TURKIYE|TURKISH|TUERK|(^|[^A-Z])TURK"));

    companion object {
        private val adult = Regex("XXX|ADULT|18\\+|PORN")
        private val leadingTag = Regex("^[^A-Z0-9]*([A-Z]{2,6})(?=[^A-Z0-9]|$)")

        fun normalize(s: String): String =
            Normalizer.normalize(s.replace('ı', 'i').replace('İ', 'I'), Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .uppercase()

        /**
         * Erkennung über das führende Länderkürzel ("DE|", "[TR]", "GR:") oder eindeutige
         * Länderwörter ("EU | GREECE"). Ein fremdes Kürzel wie "[ES] … NOVELAS DE …" zählt nicht als Deutsch.
         */
        fun of(categoryName: String): Country? {
            val n = normalize(categoryName)
            if (adult.containsMatchIn(n)) return null
            val tag = leadingTag.find(n)?.groupValues?.get(1)
            entries.firstOrNull { tag != null && tag in it.tags }?.let { return it }
            return entries.firstOrNull { it.words.containsMatchIn(n) }
        }

        fun isAdult(name: String) = adult.containsMatchIn(normalize(name))

        private val prefix = Regex("^\\s*[\\[(|]?\\s*[A-Za-z]{2,3}\\s*[\\])|:]+\\s*(?:-\\s*)?")

        /** "GR| NOVA SPORT" -> "NOVA SPORT", "DE: ZDF" -> "ZDF" */
        fun stripPrefix(name: String): String = name.replace(prefix, "").trim().ifEmpty { name.trim() }

        /** Trenner-Einträge der Anbieter ("✦●✦ |GR| NOVA ✦●✦", "##### SPORT #####"). */
        fun isSeparator(name: String): Boolean {
            val t = name.trim()
            if (t.isEmpty()) return true
            val c = t.first()
            return !c.isLetterOrDigit() && c !in "[(|" || t.startsWith("##") || t.startsWith("--") || t.startsWith("==")
        }
    }
}
