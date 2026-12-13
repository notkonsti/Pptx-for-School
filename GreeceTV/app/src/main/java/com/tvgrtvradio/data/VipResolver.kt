package com.tvgrtvradio.data

import android.content.Context
import android.util.Base64
import com.tvgrtvradio.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Resolves the playlist's `sec:chN` (VIP) entries through the private stream server of the old app.
 *
 * The server uses a self-signed certificate. Instead of switching TLS checks off (as the old app did),
 * only this one host may present a non-CA certificate, and its public key is pinned: either the pin
 * from secrets.properties, or the key seen on first contact (trust on first use).
 */
class VipResolver(context: Context, private val base: OkHttpClient) {

    private val prefs = context.getSharedPreferences("vip", Context.MODE_PRIVATE)
    private val endpoint = BuildConfig.VIP_URL
    private val host = endpoint.toHttpUrlOrNull()?.host
    private val headers: List<Pair<String, String>> = BuildConfig.VIP_HEADERS.split('|').mapNotNull {
        val i = it.indexOf(':')
        if (i <= 0) null else it.substring(0, i).trim() to it.substring(i + 1).trim()
    }

    val enabled: Boolean get() = endpoint.isNotEmpty() && host != null

    private val vipClient: OkHttpClient by lazy {
        val system = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
            .apply { init(null as KeyStore?) }
            .trustManagers.filterIsInstance<X509TrustManager>().first()
        val pinned = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
                system.checkClientTrusted(chain, authType)

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                try {
                    system.checkServerTrusted(chain, authType)
                } catch (e: CertificateException) {
                    val pin = spki(chain.first())
                    val known = BuildConfig.VIP_PIN.ifEmpty { null } ?: prefs.getString(KEY_PIN, null)
                    when {
                        known == null -> prefs.edit().putString(KEY_PIN, pin).apply()
                        known != pin -> throw CertificateException("VIP server certificate changed", e)
                    }
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = system.acceptedIssuers
        }
        val ssl = SSLContext.getInstance("TLS").apply { init(null, arrayOf(pinned), null) }
        base.newBuilder()
            .sslSocketFactory(ssl.socketFactory, pinned)
            .hostnameVerifier { h, _ -> h.equals(host, ignoreCase = true) }
            // Never follow a redirect with the relaxed client.
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    /** The OkHttp client to use for a URL: the pinned one for the VIP host, the normal one otherwise. */
    fun clientFor(url: String): OkHttpClient =
        if (enabled && url.toHttpUrlOrNull()?.host.equals(host, ignoreCase = true)) vipClient else base

    suspend fun resolve(key: String): StreamSpec = withContext(Dispatchers.IO) {
        check(enabled) { "VIP resolver not configured" }
        val request = Request.Builder().url(endpoint + key).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.build()
        val body = vipClient.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("VIP HTTP ${r.code}")
            r.body.string()
        }
        // The old app stripped quotes and braces; the answer is a (JSON-wrapped) stream URL,
        // optionally with the playlist's "|header=…" options.
        val cleaned = body.replace("\"", "").replace("}", "").replace("{", "").replace("\\/", "/").trim()
        val line = Regex("""https?://\S+""").find(cleaned)?.value ?: throw IOException("VIP: no stream URL")
        if (BuildConfig.DEBUG) android.util.Log.d("VipResolver", "resolved $key -> ${line.substringBefore('?').take(80)} opts=${line.contains('|')}")
        val spec = M3uParser.parseStream(line) ?: throw IOException("VIP: unsupported stream")
        // Segments on the VIP host need the same secret headers as the API call.
        if (spec.url.toHttpUrlOrNull()?.host.equals(host, ignoreCase = true)) {
            spec.copy(headers = headers.toMap() + spec.headers)
        } else spec
    }

    private fun spki(cert: X509Certificate): String =
        Base64.encodeToString(MessageDigest.getInstance("SHA-256").digest(cert.publicKey.encoded), Base64.NO_WRAP)

    private companion object {
        const val KEY_PIN = "pin"
    }
}
