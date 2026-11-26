package io.github.mustafashahriar.pomodorofocus

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.content.Intent
import android.content.pm.PackageManager
import android.app.PendingIntent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.ui.graphics.toArgb

class MainActivity : ComponentActivity() {
    private lateinit var model: FocusModel
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) {
                model.updateSettings { it.copy(notificationsEnabled = false) }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        model = FocusModel(applicationContext)
        createNotificationChannel()
        model.onSoundPreview = ::playCompletionSound
        model.onNotificationPermissionRequested = ::requestNotificationPermission
        model.onFullscreenChanged = ::setFullscreen
        model.onCompletion = { kind, detail ->
            val settings = model.settings
            val playSound = settings.soundEnabled && when (kind) {
                CompletionKind.FOCUS -> settings.focusSoundEnabled
                CompletionKind.BREAK -> settings.breakSoundEnabled
                CompletionKind.TASK -> settings.taskSoundEnabled
            }
            if (playSound) playCompletionSound(settings.soundStyle, settings.soundVolume)

            val showNotification = settings.notificationsEnabled && when (kind) {
                CompletionKind.FOCUS -> settings.focusNotificationsEnabled
                CompletionKind.BREAK -> settings.breakNotificationsEnabled
                CompletionKind.TASK -> settings.taskNotificationsEnabled
            }
            if (showNotification) showCompletionNotification(kind, detail)
        }

        setContent {
            FocusTheme(themeMode = model.settings.themeMode) { dark, colors ->
                SideEffect {
                    window.statusBarColor = colors.background.toArgb()
                    window.navigationBarColor = colors.background.toArgb()
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = !dark
                        isAppearanceLightNavigationBars = !dark
                    }
                }
                FocusApp(model)
            }
        }
        if (model.settings.notificationsEnabled) requestNotificationPermission()
    }

    override fun onDestroy() {
        if (::model.isInitialized) model.setFullscreen(false)
        super.onDestroy()
    }

    private fun requestNotificationPermission() {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Focus reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Alerts when a focus session, break, or task is complete."
            setSound(null, null)
            enableVibration(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun showCompletionNotification(kind: CompletionKind, detail: String) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return

        val title = when (kind) {
            CompletionKind.FOCUS -> "Focus session complete"
            CompletionKind.BREAK -> "Break complete"
            CompletionKind.TASK -> "Task complete"
        }
        val openApp = PendingIntent.getActivity(
            this,
            kind.ordinal,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_focus)
            .setContentTitle(title)
            .setContentText(detail)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        getSystemService(NotificationManager::class.java).notify(kind.ordinal + 1, notification)
    }

    private fun playCompletionSound(style: String, volume: Int) {
        if (volume <= 0) return
        val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume)
        val handler = Handler(Looper.getMainLooper())
        when (style) {
            "bright" -> {
                tone.startTone(ToneGenerator.TONE_PROP_ACK, 420)
                handler.postDelayed({ tone.release() }, 520L)
            }
            "double" -> {
                tone.startTone(ToneGenerator.TONE_PROP_BEEP, 160)
                handler.postDelayed({ tone.startTone(ToneGenerator.TONE_PROP_ACK, 180) }, 230L)
                handler.postDelayed({ tone.release() }, 520L)
            }
            else -> {
                tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 300)
                handler.postDelayed({ tone.release() }, 400L)
            }
        }
    }

    private fun setFullscreen(enabled: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, !enabled)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    companion object {
        private const val NOTIFICATION_CHANNEL_ID = "focus-completion"
    }
}
