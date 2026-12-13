package com.tvgrtvradio

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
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
    val epg: EpgRepository by lazy { EpgRepository(this, httpClient, settings) }
    val dvr: DvrManager by lazy { DvrManager(this, DvrStore(this), settings) }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { httpClient })) }
            .crossfade(true)
            .build()
}

val android.content.Context.app: GreeceTvApp get() = applicationContext as GreeceTvApp
