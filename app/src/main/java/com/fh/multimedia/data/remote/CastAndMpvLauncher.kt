package com.fh.multimedia.data.remote

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast

/**
 * Lightweight Smart TV / Cast & MPV external player launcher.
 * Avoids heavy native libmpv APK bloat while supporting full hardware-accelerated
 * MPV playback (`is.xyz.mpv`) and Android system Wireless Display / Cast.
 */
object CastAndMpvLauncher {

    fun openSystemCastSettings(context: Context) {
        val intent = Intent(Settings.ACTION_CAST_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Fitur Cast tidak tersedia di perangkat ini", Toast.LENGTH_SHORT).show()
        }
    }

    fun openInMpvPlayer(context: Context, videoUrl: String, title: String = "FH Multimedia") {
        val uri = Uri.parse(videoUrl)
        val mpvIntent = Intent(Intent.ACTION_VIEW).apply {
            setPackage("is.xyz.mpv")
            setDataAndType(uri, "video/*")
            putExtra("title", title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching {
            context.startActivity(mpvIntent)
            true
        }.getOrDefault(false)

        if (!started) {
            // Fallback to generic external video player chooser
            val chooser = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "video/*")
                putExtra("title", title)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                context.startActivity(Intent.createChooser(chooser, "Putar dengan aplikasi lain"))
            }.onFailure {
                Toast.makeText(context, "MPV Player belum terpasang di perangkat", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
