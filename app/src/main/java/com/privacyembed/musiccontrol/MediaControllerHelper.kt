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

    private val excludedPackages = setOf(
        "com.termux",
        "com.termux.api",
        "com.termux.styling",
        "com.termux.widget",
        "com.lexis.audio.editor.free",
        "com.lexis.audio.editor.pro"
    )

    private val excludedKeywords = listOf(
        "termux",
        "terminal",
        "editor",
        "recorder",
        "voice memo",
        "perekam"
    )

    fun getInstalledMusicApps(context: Context): List<MusicPlayerApp> {
        val pm = context.packageManager
        val resultMap = LinkedHashMap<String, MusicPlayerApp>()

        val musicIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MUSIC)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(musicIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(musicIntent, 0)
        }

        for (info in resolveInfos) {
            val pkg = info.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || resultMap.containsKey(pkg)) continue
            val label = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            if (!isAllowedMusicPlayer(pkg, label)) continue
            val icon = info.loadIcon(pm)
            resultMap[pkg] = MusicPlayerApp(
                packageName = pkg,
                label = label,
                icon = icon
            )
        }

        // Pastikan pemutar musik populer yang terpasang juga terdeteksi jika tidak muncul di CATEGORY_APP_MUSIC
        val knownPlayers = listOf(
            "com.spotify.music",
            "com.google.android.apps.youtube.music",
            "com.musicolet.app",
            "in.krosbits.musicolet",
            "com.amazon.mp3",
            "deezer.android.app",
            "com.apple.android.music",
            "com.ss.android.ugc.trill",
            "com.soundcloud.android",
            "com.maxmpz.audioplayer",
            "org.videolan.vlc"
        )

        for (pkg in knownPlayers) {
            if (pkg == context.packageName || resultMap.containsKey(pkg)) continue
            val launchIntent = pm.getLaunchIntentForPackage(pkg) ?: continue
            val appInfo = launchIntent.resolveActivityInfo(pm, 0) ?: continue
            val label = appInfo.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
            if (!isAllowedMusicPlayer(pkg, label)) continue
            val icon = appInfo.loadIcon(pm)
            resultMap[pkg] = MusicPlayerApp(pkg, label, icon)
        }

        return resultMap.values.sortedBy { it.label.lowercase() }
    }

    private fun isAllowedMusicPlayer(packageName: String, label: String): Boolean {
        val lowerPkg = packageName.lowercase()
        val lowerLabel = label.lowercase()
        if (lowerPkg in excludedPackages) return false
        if (excludedKeywords.any { lowerPkg.contains(it) || lowerLabel.contains(it) }) return false
        return true
    }

    fun activateSelectedPlayer(context: Context, targetPackage: String?): Boolean {
        if (targetPackage.isNullOrBlank()) return false
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            // Kirim PAUSE ke player lama agar tidak rebutan kontrol
            sendKeyEvent(audioManager, KeyEvent.KEYCODE_MEDIA_PAUSE)

            val launchIntent = context.packageManager.getLaunchIntentForPackage(targetPackage)
                ?: return false
            launchIntent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            )
            context.startActivity(launchIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sendMediaKey(context: Context, keyCode: Int, targetPackage: String? = null): Boolean {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return false

            if (!targetPackage.isNullOrBlank()) {
                val eventTime = SystemClock.uptimeMillis()
                val mediaButtonIntent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                    setPackage(targetPackage)
                    putExtra(
                        Intent.EXTRA_KEY_EVENT,
                        KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
                    )
                }
                try {
                    context.sendBroadcast(mediaButtonIntent)
                    val upIntent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
                        setPackage(targetPackage)
                        putExtra(
                            Intent.EXTRA_KEY_EVENT,
                            KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0)
                        )
                    }
                    context.sendBroadcast(upIntent)
                } catch (_: Exception) {
                }
            }

            sendKeyEvent(audioManager, keyCode)
        } catch (_: Exception) {
            false
        }
    }

    private fun sendKeyEvent(audioManager: AudioManager?, keyCode: Int): Boolean {
        if (audioManager == null) return false
        return try {
            val eventTime = SystemClock.uptimeMillis()
            val downEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_DOWN, keyCode, 0)
            val upEvent = KeyEvent(eventTime, eventTime, KeyEvent.ACTION_UP, keyCode, 0)
            audioManager.dispatchMediaKeyEvent(downEvent)
            audioManager.dispatchMediaKeyEvent(upEvent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun nextTrack(context: Context, targetPackage: String?): Boolean =
        sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT, targetPackage)

    fun previousTrack(context: Context, targetPackage: String?): Boolean =
        sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS, targetPackage)

    fun playSelectedTrack(context: Context, targetPackage: String?): Boolean =
        sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY, targetPackage)

    fun togglePlayPause(context: Context, targetPackage: String?): Boolean {
        return try {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val isPlaying = audioManager?.isMusicActive == true
            val code = if (isPlaying) {
                KeyEvent.KEYCODE_MEDIA_PAUSE
            } else {
                KeyEvent.KEYCODE_MEDIA_PLAY
            }
            val sent = sendMediaKey(context, code, targetPackage)
            if (!sent) sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, targetPackage) else true
        } catch (_: Exception) {
            sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, targetPackage)
        }
    }
}
