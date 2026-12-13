package com.tvgrtvradio

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.crossfade
import okio.Path.Companion.toOkioPath
import com.tvgrtvradio.data.PlaylistRepository
import com.tvgrtvradio.data.SettingsStore
import com.tvgrtvradio.dvr.DvrManager
import com.tvgrtvradio.dvr.DvrStore
import com.tvgrtvradio.epg.EpgRepository
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class GreeceTvApp : Application(), SingletonImageLoader.Factory {

    val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .retryOnConnectionFailure(true)
            .build()
    }

    val settings: SettingsStore by lazy { SettingsStore(this) }
    val playlists: PlaylistRepository by lazy { PlaylistRepository(this, httpClient, settings) }
    val vip: com.tvgrtvradio.data.VipResolver by lazy { com.tvgrtvradio.data.VipResolver(this, httpClient) }
    val quality: com.tvgrtvradio.data.StreamQuality by lazy { com.tvgrtvradio.data.StreamQuality(this, httpClient, vip) }
    val epg: EpgRepository by lazy { EpgRepository(this, httpClient, settings) }
    val vod: com.tvgrtvradio.vod.VodRepository by lazy { com.tvgrtvradio.vod.VodRepository(httpClient) }
    val dvr: DvrManager by lazy { DvrManager(this, DvrStore(this), settings) }

    override fun onCreate() {
        super.onCreate()
        com.tvgrtvradio.data.M3uParser.vipEnabled = BuildConfig.VIP_URL.isNotEmpty()
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { httpClient })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.20).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("logos").toOkioPath())
                    .maxSizeBytes(64L * 1024 * 1024)
                    .build()
            }
            .crossfade(120)
            .build()
}

val android.content.Context.app: GreeceTvApp get() = applicationContext as GreeceTvApp
