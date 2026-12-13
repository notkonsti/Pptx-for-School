# Greece TV & Radio 4.0: Google TV edition

A from-scratch rebuild of the old `com.tvgrtvradio` app (v3.62) for the **Google TV Streamer (4K)**
and other Google TV / Android TV devices. 100 % Kotlin, Jetpack Compose for TV, Media3/ExoPlayer.
No ads, no Firebase, no tracking.

## Features

- **Live TV and radio** from the same M3U playlists as before (GitHub `possiblelife/gtrvlst`).
- **One channel, several streams.** Duplicates such as `ΕΡΤ1 HD (2)` or `… (ΕΝΑΛΛΑΚΤΙΚΟ)` are folded
  into one channel. If a stream is geo-blocked, offline or stalls, the player moves to the next one
  and remembers the one that worked. **Hold OK** in the player to pick a stream by hand.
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
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk` (package `com.tvgrtvradio.debug`).
For a Play Store release, sign `assembleRelease` with your own upload key; the release package is
`com.tvgrtvradio`, the same as the old app.

## Install on the Google TV Streamer

1. Settings › System › About › tap **Android TV OS build** 7× to enable developer options.
2. Settings › System › Developer options › turn on **USB debugging** / **Wireless debugging**.
3. From a computer on the same network:

```bash
adb connect <streamer-ip>:5555
adb install -r app-debug.apk
```

On first use, open **Settings › Recordings › On-time recordings** and allow "Alarms & reminders"
so scheduled recordings start while the app is closed.

## Notes

- Most Greek broadcasters only stream to Greek IP addresses. Outside Greece many channels fail;
  the app skips to any working alternative and otherwise says the channel is geo-blocked.
- Encrypted DASH streams (ClearKey) can be watched but not recorded; the DVR uses the channel's
  HLS/TS alternatives when it has them.
- Removed from the old app: ads (AdMob/consent), Firebase, WebView "website" channels,
  `sec:` resolver entries, the third-party sports sources and the Chromecast proxy.
