package com.tvgrtvradio.data

import java.text.Normalizer
import java.util.Locale

/**
 * Search key that makes Greek and Greeklish spellings meet: "camping", "kampingk" and "Κάμπινγκ"
 * all become "kavig"; "8essalonikh" and "Θεσσαλονίκη" become "8esaloniki". Lossy on purpose.
 */
object Greeklish {
    private val greek = mapOf(
        'α' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'ζ' to "z", 'η' to "i", 'θ' to "8",
        'ι' to "i", 'κ' to "k", 'λ' to "l", 'μ' to "m", 'ν' to "n", 'ξ' to "x", 'ο' to "o", 'π' to "p",
        'ρ' to "r", 'σ' to "s", 'ς' to "s", 'τ' to "t", 'υ' to "i", 'φ' to "f", 'χ' to "x", 'ψ' to "ps", 'ω' to "o",
    )
    private val greekPairs = listOf("ου" to "@", "αυ" to "av", "ευ" to "ev", "μπ" to "b", "ντ" to "d", "γκ" to "g", "γγ" to "g", "γχ" to "gx")
    private val latinPairs = listOf(
        "th" to "8", "ch" to "x", "ph" to "f", "ks" to "x", "w" to "o", "y" to "i", "h" to "i", "c" to "k", "q" to "k",
        "ou" to "@", "eu" to "ev", "au" to "av", "ef" to "ev", "af" to "av", "u" to "i", "@" to "u",
        "ei" to "i", "oi" to "i", "ui" to "i", "ai" to "e", "mp" to "b", "nt" to "d", "gk" to "g", "gg" to "g", "ng" to "g", "b" to "v",
    )
    private val doubles = Regex("(.)\\1+")
    private val other = Regex("[^a-z0-9]+")

    fun key(s: String): String {
        var t = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
        for ((a, b) in greekPairs) t = t.replace(a, b)
        t = buildString(t.length) { for (c in t) append(greek[c] ?: c) }
        for ((a, b) in latinPairs) t = t.replace(a, b)
        return t.replace(doubles, "$1").replace(other, " ").trim()
    }

    /** Every word of the query appears in the text (both already passed through [key]). */
    fun matches(textKey: String, queryKey: String): Boolean =
        queryKey.isNotEmpty() && queryKey.split(' ').all { it in textKey }
}
