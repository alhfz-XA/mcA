package com.privacyembed.musiccontrol

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.view.KeyEvent

data class MusicPlayerApp(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

object MediaControllerHelper {

    fun getInstalledMusicApps(context: Context): List<MusicPlayerApp> {
        val pm = context.packageManager
        val resultMap = LinkedHashMap<String, MusicPlayerApp>()

        val intents = listOf(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC),
            Intent(Intent.ACTION_VIEW).setType("audio/*")
        )

        for (intent in intents) {
            val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }

            for (info in resolveInfos) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || resultMap.containsKey(pkg)) continue
                val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                val icon = info.loadIcon(pm)
                resultMap[pkg] = MusicPlayerApp(
                    packageName = pkg,
                    label = label,
                    icon = icon
                )
            }
        }

        // Fallback jika perangkat tidak mengembalikan hasil dari intent khusus musik
        if (resultMap.isEmpty()) {
            val knownPackages = listOf(
                "com.spotify.music",
                "com.google.android.apps.youtube.music",
                "com.amazon.mp3",
                "deezer.android.app",
                "com.apple.android.music"
            )
            for (pkg in knownPackages) {
                val launchIntent = pm.getLaunchIntentForPackage(pkg) ?: continue
                val appInfo = launchIntent.resolveActivityInfo(pm, 0) ?: continue
                val label = appInfo.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                val icon = appInfo.loadIcon(pm)
                resultMap[pkg] = MusicPlayerApp(pkg, label, icon)
            }
        }

        return resultMap.values.sortedBy { it.label.lowercase() }
    }

    fun launchMusicApp(context: Context, packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        return try {
            val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sendMediaKey(context: Context, keyCode: Int): Boolean {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return false

            val eventTime = SystemClock.uptimeMillis()
            val downEvent = KeyEvent(
                eventTime,
                eventTime,
                KeyEvent.ACTION_DOWN,
                keyCode,
                0
            )
            val upEvent = KeyEvent(
                eventTime,
                eventTime,
                KeyEvent.ACTION_UP,
                keyCode,
                0
            )

            audioManager.dispatchMediaKeyEvent(downEvent)
            audioManager.dispatchMediaKeyEvent(upEvent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun nextTrack(context: Context): Boolean =
        sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)

    fun previousTrack(context: Context): Boolean =
        sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)

    fun togglePlayPause(context: Context): Boolean {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val isPlaying = audioManager?.isMusicActive == true
            val code = if (isPlaying) {
                KeyEvent.KEYCODE_MEDIA_PAUSE
            } else {
                KeyEvent.KEYCODE_MEDIA_PLAY
            }
            val sent = sendMediaKey(context, code)
            if (!sent) sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) else true
        } catch (_: Exception) {
            sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
        }
    }
}
