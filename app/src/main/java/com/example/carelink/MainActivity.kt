package com.example.carelink

import android.Manifest
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.example.carelink.nav.AppNavigation
import com.example.carelink.ui.theme.CareLinkTheme

// single activity - compose handles every screen
class MainActivity : ComponentActivity() {

    // ask for POST_NOTIFICATIONS once at launch on Android 13+
    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* ignored - we just want the user to see the system prompt */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val app = applicationContext as CareLinkApplication
            // theme state lives here so the Settings screen can update it on the fly
            var darkOverride by remember {
                mutableStateOf(app.sessionManager.getDarkModeOverride())
            }
            val useDarkTheme = darkOverride ?: isSystemInDarkTheme()

            // the bars are transparent, so their icon colours must follow the app's
            // theme (including a Settings override), not just the device's dark mode
            DisposableEffect(useDarkTheme) {
                val barStyle = SystemBarStyle.auto(
                    lightScrim = Color.TRANSPARENT,
                    darkScrim = Color.TRANSPARENT,
                    detectDarkMode = { useDarkTheme }
                )
                enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                onDispose {}
            }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            CareLinkTheme(forceDarkMode = useDarkTheme) {
                // targetSdk 35+ draws edge-to-edge, so keep content clear of the
                // status bar, navigation bar and keyboard
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                        AppNavigation(
                            onThemeChanged = { newOverride -> darkOverride = newOverride }
                        )
                    }
                }
            }
        }
    }
}