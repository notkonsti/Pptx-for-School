package com.johntv.app.data

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

/** Persistente Einstellungen der App. */
object Prefs {
    private lateinit var sp: SharedPreferences

    // Test-Zugang (vom Nutzer vorgegeben) – in den Einstellungen änderbar
    private const val DEFAULT_SERVER = "http://yepdhfsi.zvpnm.com"
    private const val DEFAULT_USER = "S6C5MS6B"
    private const val DEFAULT_PASS = "SSZVA6KJ"

    val DEFAULT_FEEDS = listOf(
        "Kathimerini|https://feeds.feedburner.com/kathimerini/DJpy",
        "To Vima|https://www.tovima.gr/feed/",
        "Naftemporiki|https://www.naftemporiki.gr/rssFeed",
    )

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("johntv", Context.MODE_PRIVATE)
    }

    var server: String
        get() = sp.getString("server", DEFAULT_SERVER)!!
        set(v) = sp.edit().putString("server", v).apply()
    var user: String
        get() = sp.getString("user", DEFAULT_USER)!!
        set(v) = sp.edit().putString("user", v).apply()
    var pass: String
        get() = sp.getString("pass", DEFAULT_PASS)!!
        set(v) = sp.edit().putString("pass", v).apply()

    /** "ts" oder "m3u8" */
    var liveFormat: String
        get() = sp.getString("liveFormat", "ts")!!
        set(v) = sp.edit().putString("liveFormat", v).apply()

    var lastChannelId: Int
        get() = sp.getInt("lastChannel", -1)
        set(v) = sp.edit().putInt("lastChannel", v).apply()

    /** Feeds als "Name|URL" Zeilen */
    var feeds: List<String>
        get() = sp.getString("feeds", null)?.lines()?.filter { it.isNotBlank() } ?: DEFAULT_FEEDS
        set(v) = sp.edit().putString("feeds", v.joinToString("\n")).apply()

    /** Gespeicherte (aktivierte, sortierte) Kategorie-IDs pro Bereich. null = noch nie konfiguriert. */
    fun categoryOrder(section: Section): List<String>? {
        val raw = sp.getString("cats_${section.name}", null) ?: return null
        val arr = JSONArray(raw)
        return List(arr.length()) { arr.getString(it) }
    }

    fun setCategoryOrder(section: Section, ids: List<String>) {
        sp.edit().putString("cats_${section.name}", JSONArray(ids).toString()).apply()
    }

    fun resetCategories() {
        sp.edit().apply { Section.entries.forEach { remove("cats_${it.name}") } }.apply()
    }
}

enum class Section(val title: String, val countryOrder: List<Country>) {
    LIVE("Live-TV", listOf(Country.GR, Country.DE, Country.TR)),
    MOVIES("Filme", listOf(Country.DE, Country.TR, Country.GR)),
    SERIES("Serien", listOf(Country.DE, Country.TR, Country.GR)),
}
