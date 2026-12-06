# JohnTV – IPTV-Player für Google TV Streamer (4K)

Aktuelle Version: **1.2**

## Änderungen 1.2
- Ton/Bild-Fix: FFmpeg-Software-Tondecoder (MP2, AC3, E-AC3, DTS …), TS-Streams ohne IDR-Keyframes,
  Watchdog verbindet bei schwarzem Bild automatisch neu (TS ↔ HLS), Audiospur-Wechsel (grüne / Audio-Taste)
- Neues Startbild mit freigestellter Person und JohnTV-Logo, neues Banner & Icon
- Flüssigere Oberfläche: leichtere Liquid-Glass-Buttons (nur Linse), R8-optimierter Release-Build
- Kompaktere Oberfläche; in einer Kategorie werden die Kategorien ausgeblendet (◀ / Zurück blendet sie wieder ein)
- Kleinerer Kanal-Infobalken im Player

Fertige App: `release/JohnTV.apk` (mit Debug-Schlüssel signiert, zum Sideloaden).

## Installation auf dem Google TV Streamer
1. Einstellungen → System → Info → 7× auf „Android TV OS-Build“ tippen (Entwickleroptionen).
2. Entwickleroptionen → „USB-Debugging“ bzw. „Wireless Debugging“ einschalten.
3. Vom PC: `adb connect <IP-des-Streamers>` und dann `adb install -r release/JohnTV.apk`
   (alternativ die APK mit „Downloader“ oder „Send Files to TV“ übertragen).

## Bereiche
- **Startseite** – Tagesnachrichten von Kathimerini, To Vima, Naftemporiki mit Vorschaubild links.
  Griechisch wird als UTF-8 gelesen, HTML-Entities dekodiert, Unicode normalisiert (Tonos korrekt).
  Weitere Feeds: Einstellungen → Nachrichten-Feeds (`Name|RSS-URL`).
- **Live-TV** – Xtream-Kategorien; Button „Kategorien“ zum An-/Ausschalten und Sortieren.
  Standard: Griechenland → Deutschland → Türkei. Jedes Land wird ab 1 durchnummeriert.
  Logos kommen pro Land aus [tv-logo/tv-logos](https://github.com/tv-logo/tv-logos) (ANT1 → griech. ANT1, Mega → griech. MEGA),
  sonst Anbieter-Logo. EPG: Xtream-Kurz-EPG, Fallback auf das komplette XMLTV des Anbieters.
- **Filme / Serien** – gleiches Kategoriesystem, Standard: Deutsch → Türkisch → Griechisch.
- **Einstellungen** – Xtream-Zugang, Stream-Format (TS/HLS), Feeds, Kategorien, Cache.

## Player (Receiver-Bedienung)
| Taste | Funktion |
|---|---|
| ▲ / ▼, CH+ / CH− | Umschalten (Infobalken mit Jetzt/Danach) |
| 0–9 | Direktwahl der Kanalnummer |
| OK / ◀ | Senderliste (◀ ▶ = Kategorie wechseln) |
| ▶ / INFO | Infobalken mit EPG |
| LAST | vorheriger Sender |
| Zurück | Overlay schließen / Player verlassen |

Filme/Serien: OK = Pause, ◀ −10 s, ▶ +30 s, Fortsetzen an der letzten Position, nächste Folge automatisch.

## Bauen
```
./gradlew assembleRelease   # benötigt Android SDK 37.2 und JDK 17+
```
Liquid-Glass-Buttons: [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) (`io.github.kyant0:backdrop`).
