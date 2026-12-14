# Greece TV für den PC (nur Live-Kanäle)

Eine einzelne HTML-Datei, die im Browser läuft: `dist/GreeceTV-PC.html` (nicht im Repo, wird erzeugt).

Neu erzeugen (aus dem Ordner `pc/`, braucht Python 3; `alive.json` = https://api.alivegr.app/v1/channels):

1. `python3 build_channels.py` – Playlist + AliveGR wie in der App zusammenführen → `channels_raw.json`
2. `python3 cors.py` – prüft, welche Streams ein Browser abspielen darf → `channels_tested.json`
3. `python3 finalize.py` – YouTube-Embeds auflösen, App-Logos einbetten → `channels_final.json`
4. `channels_final.json` an Stelle von `/*CHANNELS*/[]` in `template.html` einsetzen.

Weggelassen: VIP-Streams (Zugangsdaten), Streams mit Spezial-Headern oder ohne CORS-Freigabe (im Browser unmöglich), Web-Seiten-Quellen und FLV.
