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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.carelink.data.remote.SupabaseProvider
import com.example.carelink.nav.AppNavigation
import com.example.carelink.ui.theme.CareLinkTheme
import kotlinx.coroutines.launch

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
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
                        if (!SupabaseProvider.isConfigured) {
                            SetupRequired()
                        } else {
                            // server errors (offline, a rule the server enforced)
                            // show here instead of failing silently
                            val snackbar = remember { SnackbarHostState() }
                            LaunchedEffect(Unit) {
                                app.repository.errors.collect { snackbar.showSnackbar(it) }
                            }
                            val scope = rememberCoroutineScope()
                            AppNavigation(
                                onThemeChanged = { newOverride -> darkOverride = newOverride },
                                onNotice = { scope.launch { snackbar.showSnackbar(it) } }
                            )
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
                        }
                    }
                }
            }
        }
    }
}

// shown by builds whose local.properties doesn't name a Supabase project
@Composable
private fun SetupRequired() {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("CareLink isn't connected to a server", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Add supabase.url and supabase.publishableKey to local.properties and rebuild. " +
                "See the Supabase section of the README.",
            style = MaterialTheme.typography.bodyMedium
        )
    }
}