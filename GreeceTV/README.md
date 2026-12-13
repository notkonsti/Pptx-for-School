# Greece TV & Radio 4.0: Google TV edition

A from-scratch rebuild of the old `com.tvgrtvradio` app (v3.62) for the **Google TV Streamer (4K)**
and other Google TV / Android TV devices. 100 % Kotlin, Jetpack Compose for TV, Media3/ExoPlayer.
No ads, no Firebase, no tracking.

## Features

- **Live TV and radio** from the same M3U playlists as before (GitHub `possiblelife/gtrvlst`).
- **One channel, several streams.** Entries of a group with the same `tvg-name` (`MEGA HD`,
  `MEGA HD (2)`, `MEGA (vip)`, …) are one channel, including the VIP streams of the old app
  (`sec:chN`, resolved through its stream server with a pinned certificate). If a stream is geo-blocked, offline or stalls, the player moves to the next one
  and remembers the one that worked. **Hold OK** in the player to pick a stream by hand.
- **Web and YouTube sources.** The old app's `webdig`/`weballdig`/`webview`/`webepg` entries are
  opened in an invisible WebView; the page's own stream address is caught and played natively
  (no page, no ads). `webview`/`webepg` sources fall back to showing the page with ad hosts blocked
  and the video isolated full screen. YouTube channels play their current live video (or the
  channel's uploads) in the official embed player.
- **Extra streams from AliveGR.** The public channel list of the open-source Kodi add-on
  plugin.video.alivegr (GPL-3.0, api.alivegr.app) adds alternative sources to matching channels,
  labelled "alivegr" in the stream picker. Relays on bare IPs/DDNS and streams needing a spoofed
  device ID are left out. The add-on's movie/series section (greek-movies.com via file-host
  resolvers) is intentionally not included.
- **Cable-style guide (EPG).** XMLTV grid (`grgu.xml`) with a "now" line, focused-programme details,
  filters (with listings, favourites, all), now/next in the player banner and on channel cards.
- **DVR.** One-touch record (● key or red button), record from the guide, **series recording**
  (every airing of a title on a channel), lead/trail time, background recording service,
  exact-alarm scheduling, recordings library with seekable playback.
- **Pause live TV.** ⏯ pauses, ⏪/⏩ (or ◀/▶ while paused) rewind and skip, green returns to live.
- **Remote first.** ▲▼/CH± zap, 0–9 direct numbers, OK channel list, blue = last channel,
  yellow = favourite. Search over channels, stations and programmes.
- **Languages.** German (default) and Greek, switchable in Settings (and in Android's per-app language settings).
- **Settings.** Language, start with last channel, auto stream switch and timeout, info bar duration,
  reversed channel keys, picture format, recording lead/trail time, exact-alarm status, storage,
  playlist/guide URLs, refresh, clear history and favourites.
- 4K/HDR-capable playback (HLS, DASH incl. ClearKey, MPEG-TS, Icecast/ICY), frame-rate matching,
  Media session for Google TV system controls.

## Build

Requires JDK 17+ and the Android SDK (platform `android-37.2`).

```bash
./gradlew assembleRelease
```

Always install the **release** build on the TV: the debug build is unoptimised and much slower.
Two local files (not in git) are needed next to `settings.gradle.kts`:

- `keystore.properties` + `keystore/greecetv-release.jks`: the signing key. Keep them: an update
  must be signed with the same key, otherwise Android refuses to install it over the old one.
- `secrets.properties`: the VIP stream server (`vip.url`, `vip.headers`, optional `vip.pin`).
  Without it the app builds fine, the `sec:` (VIP) streams are just left out.

The release package is `com.greecetv.tvradio`, so it installs next to the old Play Store app
(`com.tvgrtvradio`) instead of trying to update it.

## Install on the Google TV Streamer

1. Settings › System › About › tap **Android TV OS build** 7× to enable developer options.
2. Settings › System › Developer options › turn on **USB debugging** / **Wireless debugging**.
3. From a computer on the same network:

```bash
adb connect <streamer-ip>:5555
adb install -r GreeceTV-4.2.3.apk
```

On first use, open **Settings › Recordings › On-time recordings** and allow "Alarms & reminders"
so scheduled recordings start while the app is closed.

## Notes

- Most Greek broadcasters only stream to Greek IP addresses. Outside Greece many channels fail;
  the app skips to any working alternative and otherwise says the channel is geo-blocked.
- Encrypted DASH streams (ClearKey) can be watched but not recorded; the DVR uses the channel's
  HLS/TS alternatives when it has them.
- Removed from the old app: ads (AdMob/consent), Firebase, WebView "website" channels,
  the third-party sports sources and the Chromecast proxy.
- `branding/` holds the logo sources (`make.py` → `icon.svg`, `banner.svg`) and the preview.
