package com.example.morphy

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.window.SplashScreenView
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import com.example.morphy.data.WidgetPreferencesRepository
import com.example.morphy.ui.HomeScreen
import com.example.morphy.ui.theme.MorphyTheme
import java.time.Duration
import java.time.Instant

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(R.style.Theme_Morphy)
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener(::finishSplash)
        }
        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val repo = WidgetPreferencesRepository.getInstance(applicationContext)
        setContent {
            MorphyTheme { HomeScreen(repo) }
        }
    }

    /**
     * Lets the photo strips finish dropping into place, then fades them away. The app is already
     * drawn and loading underneath, so the wait is never longer than the animation itself.
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun finishSplash(splash: SplashScreenView) {
        val start = splash.iconAnimationStart
        val length = splash.iconAnimationDuration
        val remaining = if (start == null || length == null) {
            0L
        } else {
            (length.toMillis() - Duration.between(start, Instant.now()).toMillis()).coerceIn(0L, length.toMillis())
        }
        splash.iconView?.animate()?.scaleX(1.25f)?.scaleY(1.25f)?.setStartDelay(remaining)?.setDuration(220)?.start()
        splash.animate().alpha(0f).setStartDelay(remaining).setDuration(220)
            .withEndAction { splash.remove() }.start()
    }
}
