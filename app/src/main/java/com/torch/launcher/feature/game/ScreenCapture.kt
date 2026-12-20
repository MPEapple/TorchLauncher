package com.torch.launcher.feature.game

import android.app.Activity
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.SurfaceView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ScreenCapture {

    fun targetDir(instanceDir: File): File =
        File(instanceDir, "screenshots").apply { mkdirs() }

    fun fileName(): String =
        "shot-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date()) + ".png"

    fun capture(
        activity: Activity,
        view: SurfaceView,
        output: File,
        onResult: (Boolean) -> Unit = {},
    ) {
        val w = view.width
        val h = view.height
        if (w <= 0 || h <= 0 || !view.holder.surface.isValid) {
            onResult(false)
            return
        }

        val bitmap = runCatching {
            Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        }.getOrNull() ?: run {
            onResult(false)
            return
        }

        val handler = Handler(Looper.getMainLooper())
        runCatching {
            PixelCopy.request(view, bitmap, { result ->
                val ok = result == PixelCopy.SUCCESS && runCatching {
                    output.parentFile?.mkdirs()
                    output.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    true
                }.getOrDefault(false)
                bitmap.recycle()
                onResult(ok)
            }, handler)
        }.onFailure {
            bitmap.recycle()
            onResult(false)
        }
    }
}
