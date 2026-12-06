package com.johntv.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.johntv.app.R
import com.johntv.app.data.Epg
import com.johntv.app.data.Prefs
import com.johntv.app.data.Section
import com.johntv.app.data.Xtream
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen() {
    val scope = rememberCoroutineScope()
    val bg = LocalBackground.current
    LaunchedEffect(Unit) { bg.image = null }
    var server by remember { mutableStateOf(Prefs.server) }
    var user by remember { mutableStateOf(Prefs.user) }
    var pass by remember { mutableStateOf(Prefs.pass) }
    var status by remember { mutableStateOf<String?>(null) }
    var format by remember { mutableStateOf(Prefs.liveFormat) }
    var feeds by remember { mutableStateOf(Prefs.feeds.joinToString("\n")) }
    var manage by remember { mutableStateOf<Section?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(start = 44.dp, end = 44.dp, top = 28.dp, bottom = 60.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Title("Einstellungen")

        Card("Xtream-Zugang") {
            Field("Server-URL", server, { server = it }, KeyboardType.Uri)
            Field("Benutzername", user, { user = it })
            Field("Passwort", pass, { pass = it }, password = true)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassButton("Speichern & testen", {
                    Prefs.server = Xtream.normalizeServer(server); Prefs.user = user.trim(); Prefs.pass = pass.trim()
                    Xtream.clearCaches(); Epg.clear()
                    status = "Verbinde …"
                    scope.launch {
                        status = runCatching {
                            val info = Xtream.login().optJSONObject("user_info")
                            if (info == null || info.optInt("auth", 0) != 1) "Anmeldung fehlgeschlagen"
                            else {
                                val exp = info.optString("exp_date").toLongOrNull()?.let {
                                    SimpleDateFormat("dd.MM.yyyy", Locale.GERMANY).format(Date(it * 1000))
                                } ?: "unbegrenzt"
                                "✓ Verbunden · Status: ${info.optString("status")} · gültig bis $exp · max. ${info.optString("max_connections")} Verbindungen"
                            }
                        }.getOrElse { "Fehler: ${it.message}" }
                    }
                }, primary = true)
                status?.let { Text(it, color = if (it.startsWith("✓")) JC.Accent else JC.TextDim, fontSize = 15.sp) }
            }
        }

        Card("Kategorien (an/aus & Reihenfolge)") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Section.entries.forEach { s -> GlassButton(s.title, { manage = s }) }
                GlassButton("Alle auf Standard", { Prefs.resetCategories(); status = "Kategorien zurückgesetzt" })
            }
            Text("Standard: Live-TV = Griechenland, Deutschland, Türkei · Filme & Serien = Deutsch, Türkisch, Griechisch",
                color = JC.TextFaint, fontSize = 14.sp)
        }

        Card("Wiedergabe") {
            Text("Live-Stream-Format (bei Problemen wechselt der Player automatisch)", color = JC.TextDim, fontSize = 15.sp)
            Text(ffmpegStatus(), color = JC.TextFaint, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassButton("MPEG-TS (.ts)", { format = "ts"; Prefs.liveFormat = "ts" }, selected = format == "ts")
                GlassButton("HLS (.m3u8)", { format = "m3u8"; Prefs.liveFormat = "m3u8" }, selected = format == "m3u8")
            }
        }

        Card("Nachrichten-Feeds (Startseite)") {
            Text("Eine Zeile pro Feed: Name|RSS-URL", color = JC.TextDim, fontSize = 15.sp)
            OutlinedTextField(
                feeds, { feeds = it }, modifier = Modifier.fillMaxWidth().height(180.dp),
                textStyle = androidx.compose.ui.text.TextStyle(color = JC.Text, fontSize = 15.sp), colors = fieldColors(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassButton("Feeds speichern", { Prefs.feeds = feeds.lines().filter { it.isNotBlank() }; status = "Feeds gespeichert" }, primary = true)
                GlassButton("Standard-Feeds", { feeds = Prefs.DEFAULT_FEEDS.joinToString("\n"); Prefs.feeds = Prefs.DEFAULT_FEEDS })
            }
        }

        Card("Cache") {
            GlassButton("Senderlisten & EPG neu laden", { Xtream.clearCaches(); Epg.clear(); status = "Cache geleert" })
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(64)
            Spacer(Modifier.width(16.dp))
            Column {
                Logo(26)
                Text("Version ${com.johntv.app.BuildConfig.VERSION_NAME} · für Google TV Streamer (4K)", color = JC.TextFaint, fontSize = 13.sp)
                Text("Logos: tv-logo/tv-logos · Glas-Effekt: Kyant0/AndroidLiquidGlass", color = JC.TextFaint, fontSize = 13.sp)
            }
        }
    }
    manage?.let { s -> CategoryManagerDialog(s) { manage = null } }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    GlassPanel(Modifier.fillMaxWidth(0.92f)) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, color = JC.Text, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = JC.Accent, unfocusedBorderColor = JC.TextFaint, focusedLabelColor = JC.Accent,
    unfocusedLabelColor = JC.TextDim, cursorColor = JC.Accent,
    focusedContainerColor = JC.Bg.copy(alpha = 0.5f), unfocusedContainerColor = JC.Bg.copy(alpha = 0.3f),
)

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, type: KeyboardType = KeyboardType.Text, password: Boolean = false) {
    OutlinedTextField(
        value, onChange, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = type),
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        textStyle = androidx.compose.ui.text.TextStyle(color = JC.Text, fontSize = 17.sp),
        colors = fieldColors(),
        modifier = Modifier.fillMaxWidth(0.7f).background(androidx.compose.ui.graphics.Color.Transparent),
    )
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private fun ffmpegStatus(): String =
    if (androidx.media3.decoder.ffmpeg.FfmpegLibrary.isAvailable())
        "Software-Tondecoder (FFmpeg ${androidx.media3.decoder.ffmpeg.FfmpegLibrary.getVersion()}): aktiv – MP2, AC3, E-AC3, DTS, AAC-LATM …"
    else "Software-Tondecoder (FFmpeg): nicht verfügbar"
