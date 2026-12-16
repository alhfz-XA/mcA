package com.privacyembed.musiccontrol

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.HapticFeedbackConstants
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private var pinnedState by mutableStateOf(false)
    private var pendingStartAfterResume by mutableStateOf(false)
    private var activePlayerPackage by mutableStateOf<String?>(null)
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        pinnedState = checkIsScreenPinned(this)

        setContent {
            val scheme = darkColorScheme(
                primary = Color.White,
                background = Color.Black,
                surface = Color.Black,
                onPrimary = Color.Black,
                onBackground = Color.White,
                onSurface = Color.White
            )

            MaterialTheme(colorScheme = scheme) {
                val context = LocalContext.current
                val view = LocalView.current

                val musicApps = remember { MediaControllerHelper.getInstalledMusicApps(context) }
                var selectedPackage by remember {
                    mutableStateOf(musicApps.firstOrNull()?.packageName)
                }
                var isPaused by remember { mutableStateOf(false) }

                DisposableEffect(view) {
                    val controller = WindowCompat.getInsetsController(window, view)
                    controller.systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    controller.hide(WindowInsetsCompat.Type.systemBars())

                    onDispose {
                        controller.show(WindowInsetsCompat.Type.systemBars())
                    }
                }

                LaunchedEffect(pinnedState) {
                    while (true) {
                        delay(400L)
                        val currentPinned = checkIsScreenPinned(context)
                        if (currentPinned != pinnedState) {
                            pinnedState = currentPinned
                        }
                    }
                }

                if (!pinnedState) {
                    StartAndSelectMusicScreen(
                        view = view,
                        musicApps = musicApps,
                        selectedPackage = selectedPackage,
                        onSelectApp = { pkg ->
                            hapticTap(view)
                            selectedPackage = pkg
                            activePlayerPackage = pkg
                        },
                        onStartApps = {
                            hapticTap(view)
                            val targetPkg = selectedPackage
                            activePlayerPackage = targetPkg
                            isPaused = false

                            // Buka aplikasi musik pilihan agar mengambil fokus audio, lalu kembali ke kontrol
                            if (targetPkg != null) {
                                MediaControllerHelper.activateSelectedPlayer(context, targetPkg)
                                mainHandler.postDelayed({
                                    MediaControllerHelper.playSelectedTrack(context, targetPkg)
                                    val relaunch = Intent(context, MainActivity::class.java).apply {
                                        addFlags(
                                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                                Intent.FLAG_ACTIVITY_SINGLE_TOP
                                        )
                                    }
                                    try {
                                        context.startActivity(relaunch)
                                    } catch (_: Exception) {
                                    }
                                    mainHandler.postDelayed({
                                        triggerScreenPinning(context)
                                    }, 350L)
                                }, 700L)
                            } else {
                                triggerScreenPinning(context)
                            }
                        }
                    )
                } else {
                    EmbeddedMusicControlScreen(
                        isPaused = isPaused,
                        onNext = {
                            hapticTap(view)
                            MediaControllerHelper.nextTrack(context, activePlayerPackage ?: selectedPackage)
                        },
                        onTogglePause = {
                            hapticTap(view)
                            MediaControllerHelper.togglePlayPause(context, activePlayerPackage ?: selectedPackage)
                            isPaused = !isPaused
                        },
                        onPrevious = {
                            hapticTap(view)
                            MediaControllerHelper.previousTrack(context, activePlayerPackage ?: selectedPackage)
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val view = window.decorView
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())

        pinnedState = checkIsScreenPinned(this)
        if (!pinnedState && pendingStartAfterResume) {
            pendingStartAfterResume = false
            window.decorView.post {
                tryStartScreenPinning()
                pinnedState = checkIsScreenPinned(this)
            }
        } else {
            pendingStartAfterResume = false
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            pinnedState = checkIsScreenPinned(this)
        }
    }

    private fun triggerScreenPinning(context: Context) {
        if (checkIsScreenPinned(context)) {
            pinnedState = true
            return
        }

        val started = tryStartScreenPinning()
        pinnedState = checkIsScreenPinned(context)

        if (!pinnedState && !started) {
            pendingStartAfterResume = true
            Toast.makeText(
                context,
                "Aktifkan 'Pin layar / Screen pinning' di Setelan, lalu kembali ke aplikasi",
                Toast.LENGTH_LONG
            ).show()
            try {
                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            } catch (_: Exception) {
                try {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun tryStartScreenPinning(): Boolean {
        return try {
            startLockTask()
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun checkIsScreenPinned(context: Context): Boolean {
        return try {
            val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
            } else {
                @Suppress("DEPRECATION")
                am.isInLockTaskMode
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun hapticTap(view: View) {
        try {
            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        } catch (_: Exception) {
        }
    }
}

@Composable
private fun StartAndSelectMusicScreen(
    view: View,
    musicApps: List<MusicPlayerApp>,
    selectedPackage: String?,
    onSelectApp: (String) -> Unit,
    onStartApps: () -> Unit
) {
    val listState = rememberLazyListState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.height(12.dp))

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = Color.Black,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(3.dp, Color.White),
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        try {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        } catch (_: Exception) {
                        }
                        onStartApps()
                    }
            ) {
                Text(
                    text = "MULAI APPS",
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                )
            }

            Text(
                text = "Screen pinned permission acces",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.46f)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.Black)
                .border(3.dp, Color.White, RoundedCornerShape(14.dp))
                .padding(horizontal = 14.dp, vertical = 14.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Select Music Player App",
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Black,
                    modifier = Modifier.padding(start = 2.dp)
                )

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(end = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(musicApps, key = { it.packageName }) { app ->
                            val isSelected = app.packageName == selectedPackage
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectApp(app.packageName) },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) Color.White else Color(0xFF3A3A3A)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(Color.Black)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(Color.Black)
                                        .border(2.dp, Color.White, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val bitmap = remember(app.packageName) {
                                        try {
                                            app.icon.toBitmap(width = 64, height = 64).asImageBitmap()
                                        } catch (_: Exception) {
                                            null
                                        }
                                    }
                                    if (bitmap != null) {
                                        Image(
                                            bitmap = bitmap,
                                            contentDescription = app.label,
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(10.dp))

                                    Text(
                                        text = app.label,
                                        color = Color.White,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    val totalItems = musicApps.size
                    if (totalItems > 1) {
                        val firstVisible = listState.firstVisibleItemIndex
                        val progress = (firstVisible.toFloat() / (totalItems - 1).coerceAtLeast(1))
                            .coerceIn(0f, 1f)
                        Canvas(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight()
                                .width(5.dp)
                        ) {
                            val trackHeight = size.height
                            val thumbHeight = (trackHeight * 0.35f).coerceAtLeast(24f)
                            val thumbTop = (trackHeight - thumbHeight) * progress
                            drawRoundRect(
                                color = Color(0xFFB8BEC6),
                                topLeft = Offset(0f, thumbTop),
                                size = Size(size.width, thumbHeight),
                                cornerRadius = CornerRadius(size.width / 2f, size.width / 2f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmbeddedMusicControlScreen(
    isPaused: Boolean,
    onNext: () -> Unit,
    onTogglePause: () -> Unit,
    onPrevious: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black)
                    .border(3.dp, Color.White, RoundedCornerShape(22.dp))
                    .clickable(onClick = onNext),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "NEXT",
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Color.Black)
                    .border(3.dp, Color.White, RoundedCornerShape(22.dp))
                    .clickable(onClick = onPrevious),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "PREVIOUS",
                    color = Color.White,
                    fontSize = 36.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 2.sp
                )
            }
        }

        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .height(110.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
                .border(3.dp, Color.White, RoundedCornerShape(16.dp))
                .clickable(onClick = onTogglePause),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isPaused) "RESUME" else "PAUSE",
                color = Color.White,
                fontSize = 36.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp
            )
        }
    }
}
