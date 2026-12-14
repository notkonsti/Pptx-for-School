# Zwischenstand (Übergabe)

## Erledigt (alles auf Branch `claude/practical-knuth-qoj32h`)
- App 4.x: Kotlin/Compose for TV, EPG-Grid, DVR, Deutsch/Griechisch, Einstellungen
- Paket `com.greecetv.tvradio` (installiert neben der alten Play-Store-App)
- Streams pro Sender zusammengeführt (tvg-name), VIP (`sec:`), Web-/YouTube-Quellen
- Hold-OK-Stream-Menü bleibt offen (4.2.2), ΠΑΝΕΛΛΑΔΙΚΑ-Reihe zuerst (4.2.3)
- NEU (4.3.0, Code fertig + getestet): Streams nach Qualität sortiert
  (Auflösung → fps → Bitrate), Player startet in der höchsten Variante,
  Stream-Menü zeigt die Qualität. Datei: `app/src/main/java/com/tvgrtvradio/data/StreamQuality.kt`

## Nächster Schritt
1. Release 4.3.0 bauen und schicken: `./gradlew assembleRelease` → `dist/GreeceTV-4.3.0.apk`
   (benötigt lokale Dateien `keystore.properties`, `keystore/`, `secrets.properties` – der Nutzer hat sie)
2. Vom Nutzer hochgeladene Greek-TV-APK `GreektvForMyApp.apk` (Uploads, nicht im Git) im Emulator
   starten, Sender (v. a. **Orestiada TV**) öffnen, Stream-Adressen aus dem Log lesen und fehlende
   Sender/Streams in die App aufnehmen (eigene Playlist-Ergänzung), dann Build schicken.
   Falls die Datei weg ist: Nutzer bitten, sie erneut hochzuladen.
3. Senderlogos aus `GreektvForMyApp.apk` übernehmen (Wunsch des Nutzers: "die Icons sind gut"):
   prüfen, ob sie in der APK liegen oder geladen werden; passende Logos den Sendern zuordnen
   (Vorrang vor den Playlist-Logos), in die App einbauen, testen.
4. **16:9 erzwingen** (Wunsch des Nutzers): Bild immer bildschirmfüllend 16:9 darstellen, auch 4:3-
   oder falsch signalisierte Sender. Umsetzung: in `PlayerScreen.kt` Standard-Bildformat auf 16:9
   (PlayerView `RESIZE_MODE_FILL` auf 16:9-Fläche); in den Einstellungen „Bildformat“ als neue
   Standardoption „16:9“ (Einpassen/Zoomen bleiben wählbar). Testen mit einem 4:3-Sender.
5. **Reihenfolge der Gruppen** (Live-TV, Senderliste, TV-Programm-Filter „Alle“):
   1. ΠΑΝΕΛΛΑΔΙΚΑ, 2. ΠΕΡΙΦΕΡΕΙΑΚΑ, 3. ΔΙΑΔΙΚΤΥΑΚΑ, 4. ΤΑΙΝΙΕΣ, danach alle übrigen Gruppen
   in Playlist-Reihenfolge. (Aktuell ist nur ΠΑΝΕΛΛΑΔΙΚΑ vorgezogen: `ui/home/BrowseScreen.kt`.)
   Sendernummern entsprechend neu vergeben (in `M3uParser.parse` nach Gruppen-Rang sortieren).
6. **Gruppe „ΤΗΛΕΟΠΤΙΚΑ ΠΡΟΓΡΑΜΜΑΤΑ“ komplett entfernen** (7 Einträge: Programm-Webseiten wie
   cosmotetv.gr, epg.nova.gr, program.ert.gr, athinorama.gr …). Im Parser beim Einlesen überspringen.
7. **„Keine Internetrechte“-Tafel** (z. B. STAR: „Το Live Streaming θα ξεκινήσει στην επόμενη εκπομπή
   με δικαιώματα διαδικτυακής μετάδοσης“). Wunsch des Nutzers war, dann den Stream zu wechseln.
   Abgesprochen: KEIN automatisches Umgehen der Senderechte über inoffizielle Relays.
   Stattdessen: Tafel erkennen (Standbild > ~20 s + On-Device-Texterkennung, ML Kit, Schlüsselwörter
   „δικαιώματα διαδικτυακής μετάδοσης“, „Live Streaming θα ξεκινήσει“), Hinweis anzeigen
   („Diese Sendung darf nicht im Internet gezeigt werden – nächste Sendung um HH:MM“ aus dem EPG),
   optional Angebot „Zu anderem Sender wechseln“. Echte Ausfälle (schwarz/eingefroren/Fehler)
   wechseln wie bisher automatisch den Stream.
8. **Live-TV-Startseite als vertikale Liste** (Foto vom Nutzer: aktuell horizontale Karten-Reihen).
   Neu: links schmale Gruppen-Spalte (ΠΑΝΕΛΛΑΔΙΚΑ, ΠΕΡΙΦΕΡΕΙΑΚΑ, …, Favoriten, Weiterschauen),
   rechts vertikale Senderliste: Nummer · Logo · Name · JETZT-Sendung mit Fortschrittsbalken ·
   DANACH-Zeile (wie die Senderliste der alten App / GreekTV-App). Oben bleibt der Hero mit dem
   fokussierten Sender. OK = abspielen, OK halten = Favorit. Gleiches Layout für Radio
   (ohne EPG, mit Genre). Datei: `ui/home/BrowseScreen.kt`.
   Hinweis: Auf dem TV des Nutzers läuft noch 4.2.2 (Weiterschauen steht oben) → 4.2.3+/neu installieren.

## Stand 13.12. 18:40 – Version 4.4.0 gebaut und geschickt
- ERLEDIGT: 1 (Qualitäts-Sortierung), 4 (16:9 Standard), 5 (Gruppen-Reihenfolge + Nummern),
  6 (ΤΗΛΕΟΠΤΙΚΑ ΠΡΟΓΡΑΜΜΑΤΑ entfernt), 7 (Tafel-Erkennung: 45 s Standbild, nicht schwarz → Hinweis
  mit nächster Sendung; griechische OCR gibt es in ML Kit nicht), 8 (vertikale Liste mit Gruppen-Spalte).
- OFFEN: 2 + 3 (Orestiada TV / Logos aus Greek TV). Die vollständige APK vom TV (armeabi-v7a) wurde
  mit den arm64-Bibliotheken der ersten APK nur für den Emulator zusammengesetzt (scratchpad/merged.apk)
  und startet; sie zeigt zuerst ihre Nutzungsbedingungen. Das Akzeptieren wurde von der
  Rechteprüfung blockiert → Nutzer muss das freigeben. Logos liegen NICHT in der APK (werden geladen).
- Greek TV im Emulator nach Freigabe der AGB gestartet: Orestiada TV ist dort vorhanden
  (Logo orange, EPG „Πολιτιστικές Εκδηλώσεις“), spielt ab. Die Stream-Adresse ist aber nicht
  auslesbar: kein Log, Mediensitzung enthält nur den Namen, Emulator ohne Root. Weitere Wege
  (App weiter umbauen, deren Firebase mit deren Schlüsseln abfragen) bewusst NICHT gemacht.
  Logos ebenfalls nur über das Netz geladen. → Adresse/Logos müssen aus offizieller Quelle kommen
  oder vom Nutzer (z. B. Link von der Facebook-Seite des Senders) geliefert werden.

## Stand 4.5.0
- Orestiada TV als Platzhalter (`assets/extra_tv.m3u`, Stream `blank:`), Nr. 71 in ΠΕΡΙΦΕΡΕΙΑΚΑ.
  Ein Eintrag mit tvg-name="ORESTIADA TV" in Gruppe ΠΕΡΙΦΕΡΕΙΑΚΑ in der Playlist wird automatisch genutzt.
- 43 aktuelle, transparente Senderlogos von den offiziellen Webseiten (`assets/logos`, index.json,
  dunkle Logos mit „#dark“ → helle Kachel). 7 falsche Treffer verworfen. Wikimedia war per Rate-Limit
  gesperrt; restliche Sender behalten ihr Playlist-Logo. Werkzeuge: `branding/fetch.py`, `render_find.js`, `process.py`.

## Stand 4.6.0 – Logos für alle TV-Sender
- 245 TV-Logos in `assets/logos` (WebP mit Transparenz, 4 MB) + `index.json` {f, bg, tint, dark}.
  Quelle: offizielles Webseiten-Logo (41) / ΒΟΥΛΗ-TV-Logo vom offiziellen YouTube-Kanal „Hellenic
  Parliament TV“ (hellenicparliament.gr blockiert) / sonst bisheriges Playlist-Logo, freigestellt.
- Einfarbige Hintergründe (schwarz, weiß, farbig) entfernt, inkl. Buchstaben-Löcher bei Schwarz/Weiß.
- Kachelfarbe = Hauptfarbe (alter Logo-Hintergrund → theme-color der Seite → Logofarbe), nur wenn lesbar;
  einfarbige Logos in Hauptfarbe werden weiß. Manuelle Korrekturen in `branding/build.py` (OVR).
- HIGH TV, AIGAIO, Αλήθεια, Επιλογές: alte Logos (Nutzerwunsch), nur freigestellt.
- Vouli.tv (ΔΙΑΔΙΚΤΥΑΚΑ-ΚΥΠΡΟΣ) ist der zyprische Politiksender, NICHT das Parlament – eigenes Logo behalten.
- Nicht auf Gerät getestet (Limrun-Guthaben aufgebraucht); kompiliert, Vorschau in `branding/logos-review/`.

## Stand 4.7.0 – AliveGR
- `data/AliveGrSource.kt`: lädt https://api.alivegr.app/v1/channels (Cache `alivegr_channels.json`),
  ordnet per Namens-Schlüssel (griech./lat. Varianten, ΣΠΟΡ=SPORTS, Alias-Liste) zu, hängt Streams mit
  `source="alivegr"` an. Simulation: 142/247 Sender, ~300 Zusatz-Streams. Ausgeschlossen: nackte IPs,
  ddns.net, x-roku-Header; DRM nur ClearKey.
- „Ταινίες και Σειρές“ aus dem Plugin NICHT gebaut: Quelle greek-movies.com + resolveurl (Datei-Hoster,
  i. d. R. ohne Rechte). Alternative angeboten: offizielle Gratis-Mediatheken (ERTflix, Sender-Webseiten/YouTube).
- Nicht auf Gerät getestet (Limrun-Guthaben leer); kompiliert.

## 4.8.0 – Ταινίες & Σειρές (legal on-demand)

New tab after Live TV. Code: `vod/` (Vod.kt, WebCatalog.kt, YouTubeCatalog.kt, VodRepository.kt, VodPlayerActivity.kt) and `ui/vod/VodScreen.kt`.

- Providers: ΕΡΤ, ANT1, MEGA, ALPHA, STAR, ΣΚΑΪ. Each has "Sendungen von der Webseite" (scraped from the broadcaster's free pages) and the official YouTube channel (playlists = shows, uploads = "Neueste Videos").
- Web streams are the plain HLS/MP4 files the sites' own players use (checked 13.12.2026): SKAI `media_item_file` → videostream.skai.gr …/playlist.m3u8; STAR `ConfigUrl` (deliver2.siliconweb.com/kwik/star.m3u8?key=); Alpha mp4 (alphavod.siliconweb.com); MEGA m3u8 (msvdn.net); ANT1 `templates/data/PlayerDataGraphQL_v2?cid=` (outside Greece returns noGR.mp4 → shown as "nur in Griechenland").
- ERTflix: not scraped (its OpenTV API refused the anonymous token from the build server's US IP, and it uses Shaka/DRM). ERT comes from its official YouTube channel @ert (linked from ert.gr).
- Player: own activity, no browser. ExoPlayer for web streams (◀ ▶ seek 10/30 s, resume position); YouTube via the official IFrame API (OK pause, ◀ ▶ seek, position overlay); ⏭/CH+ next episode, auto-next at the end.
- Not device-tested (no emulator credits). Scraper rules verified with scratch scripts against the live sites.

## 4.9.0 – YouTube series + AliveGR channels as own channels

- New first provider "Σειρές (YouTube)": complete-series playlists from @GreekSeriesHD-i5c, @GreekTV, @greektv2, @MegaTvClassicsYT (titles tidied, deduplicated, A–Z). Playback only through YouTube's embed player.
- YouTubeCatalog pages through `youtubei/v1/browse` continuations (first `continuationCommand` token): up to 4 extra pages of playlists, 12 of videos (verified: 153 playlists, 1300 videos).
- AliveGR: channels the playlist lacks are added as own channels at the end of their group (Panhellenic→ΠΑΝΕΛΛΑΔΙΚΑ, Regional→ΠΕΡΙΦΕΡΕΙΑΚΑ, Web TV→ΔΙΑΔΙΚΤΥΑΚΑ, Cinema→ΤΑΙΝΙΕΣ, Kids→ΠΑΙΔΙΚΑ, Music→ΜΟΥΣΙΚΗ, Sports→ΑΘΛΗΤΙΚΑ, International→ΔΙΕΘΝΗ ΔΙΚΤΥΑ, Pancypriot→ΠΑΓΚΥΠΡΙΑ); ids `TV:alivegr:<key>`. 138 channels (simulation).
- Filtered hosts: bare IPs, dynamic DNS, bozztv.com, smart-tv-data.com, aftermind.xyz, anacon.org (ad pages behind Cloudflare Turnstile, not streams – why AliveGR's Orestiada entry can't be used). NEXUS, ASTIR, CINERAMA, GOLDEN CHANNEL, NETMAX are kept at the user's request (vaughnsoft.net FLV streams).

## 4.10.0 – VOD search (Greeklish), focus fix, MEGA full episode lists

- Bug: opening a show/playlist removed the focused tile; Android moved focus to the first tab ("Live-TV"), whose onFocus switched tabs ("wirft mich zurück"). Fix in `ui/vod/VodScreen.kt`: `FocusKeeper` parks focus on the content Box (focusable only while `parked`) before swapping content, then focuses the first episode, or on Back the tile that was opened (catalog scroll state is kept per provider).
- Search: first item "Suchen" in the VOD side column; searches all providers' shows + newest episodes. `data/Greeklish.kt` builds a lossy key so Greek and Greeklish meet (camping/kampingk/Κάμπινγκ → "kavig", 8essalonikh/Θεσσαλονίκη, boulh/Βουλή …); also used by the channel search tab (all words must match).
- MEGA: shows without a usable link text get og:title/og:image from their page (Κάμπινγκ instead of "Kampingk"); episodes follow "Περισσότερα" → /episodes?id=…&type=… and /episodes/page/N/ (Κάμπινγκ: all 29 instead of 24).
- Not device-tested (no emulator credits).

## 4.11.0 – Kacheln des Users, MAKEDONIA → M.TV, MEGA PLAY (umgesetzt)

- **015 MAKEDONIA TV entfernen** – ist derselbe Sender wie **011 M.TV HD**. MAKEDONIA TV kommt aus der AliveGR-Liste (als eigener Kanal hinzugefügt, weil der Name nicht zu „M.TV HD“ passt). Umsetzung: in `AliveGrSource` ein Alias `MAKEDONIA` → Key von „M.TV HD“ (laut `keys()` nur `M` – vorher prüfen), dann landen seine Streams als „alivegr“-Quelle bei M.TV HD statt als eigener Kanal. Danach rutschen die Nummern ab 016 um eins nach oben.
- **MEGA PLAY als neuen Kanal hinzufügen** (ΔΙΑΔΙΚΤΥΑΚΑ, Logo MEGA): offizielle Seite https://www.megatv.com/megaplaylive/ – deren Player lädt `https://c422e6f66e3a41029fa6cf83cab8b1d5.msvdn.net/live/S46747281/DJSPnDk0TaKs/playlist.m3u8` (am 14.12.2026 vom US-Server 404 → sendet nur zeitweise oder geo). In `assets/extra_tv.m3u` als Stream 1 eintragen, dazu die Seite selbst als `|webdig`-Quelle (holt die aktuelle URL, falls sie sich ändert).
- **Mega Cosmos: nicht hinzufügen** – laut megatv.com/mega-cosmos ein Abo-Sender für Kanada (Rogers, Bell), kein freier Stream. Die AliveGR-Quelle dafür ist ein Relay (smart-tv-data.com, gefiltert).
- **Orestiada-Logo** einbauen (vom User geliefert; zugeschnitten in `dist/export/Orestiada_TV_Logo_1920x732.png`, helle Kachel verwenden).
- Umsetzung 4.11.0: `assets/tiles/` = 361 vom User gestaltete 16:9-Kacheln (WebP 640×360, `index.json` „gruppe|name“ → Datei, Logo-URL mit `#tile`); `ChannelLogo` zeigt `#tile` randlos (FillBounds), Kacheln haben Vorrang vor `assets/logos`. Logos werden jetzt NACH dem AliveGR-Merge zugeordnet. MEGA PLAY-Kachel = MEGA-Kachel + „PLAY“ (bis der User eine eigene macht). Neue Kacheln: Datei nach Nummer aus der Kanalliste benennen und `index.json` ergänzen.
