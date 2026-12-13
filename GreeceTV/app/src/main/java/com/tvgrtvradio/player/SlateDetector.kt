package com.tvgrtvradio.player

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

/**
 * Detects broadcaster slates such as "Live streaming starts with the next programme that has
 * internet rights": a picture that does not change at all for a long time and is not black.
 * Works on a 32×18 thumbnail of the video surface, so it costs almost nothing.
 */
class SlateDetector {
    private var previous: FloatArray? = null
    private var staticSince = 0L

    /** Returns true once the picture has been static (and not black) for [STATIC_MS]. */
    suspend fun check(surface: SurfaceView, now: Long): Boolean {
        if (!surface.holder.surface.isValid || surface.width == 0) { reset(); return false }
        val bmp = Bitmap.createBitmap(32, 18, Bitmap.Config.ARGB_8888)
        val ok = suspendCancellableCoroutine { cont ->
            runCatching {
                PixelCopy.request(surface, bmp, { result -> if (cont.isActive) cont.resume(result == PixelCopy.SUCCESS) }, Handler(Looper.getMainLooper()))
            }.onFailure { if (cont.isActive) cont.resume(false) }
        }
        if (!ok) { bmp.recycle(); reset(); return false }
        val luma = FloatArray(32 * 18)
        for (y in 0 until 18) for (x in 0 until 32) {
            val c = bmp.getPixel(x, y)
            luma[y * 32 + x] = 0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c)
        }
        bmp.recycle()
        val mean = luma.average().toFloat()
        val prev = previous
        previous = luma
        // Black (or a protected surface that copies as black) is not a slate.
        if (prev == null || mean < 20f) { staticSince = 0; return false }
        var diff = 0f
        for (i in luma.indices) diff += abs(luma[i] - prev[i])
        diff /= luma.size
        if (diff > 1.5f) { staticSince = 0; return false }
        if (staticSince == 0L) staticSince = now
        return now - staticSince >= STATIC_MS
    }

    fun reset() { previous = null; staticSince = 0 }

    private companion object { const val STATIC_MS = 45_000L }
}
