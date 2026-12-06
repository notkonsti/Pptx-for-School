package com.johntv.app.player

import com.johntv.app.data.Category
import com.johntv.app.data.LiveChannel

/** Übergabe großer Listen an den Player (statt Intent-Extras). */
object PlayerQueue {
    var groups: Map<Category, List<LiveChannel>> = emptyMap()
    var startChannelId: Int = -1

    // VOD
    var vodTitle: String = ""
    var vodUrl: String = ""
    var vodSubtitle: String = ""
    var vodNext: List<Pair<String, String>> = emptyList() // (Titel, URL) für nächste Folgen
}
