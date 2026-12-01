package com.example.carelink.ui.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.carelink.data.SessionManager
import com.example.carelink.data.models.Roles
import com.example.carelink.ui.components.CareCard
import com.example.carelink.ui.components.ScreenHeader
import com.example.carelink.util.NotificationsHelper

private enum class ThemeChoice(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

/** The Account tab: who is signed in, appearance, notifications and sign out. */
@Composable
fun SettingsScreen(
    sessionManager: SessionManager,
    onThemeChanged: (Boolean?) -> Unit,
    onSignOut: () -> Unit,
) {
    val context = LocalContext.current
    var theme by remember {
        mutableStateOf(
            when (sessionManager.getDarkModeOverride()) {
                true -> ThemeChoice.DARK
                false -> ThemeChoice.LIGHT
                null -> ThemeChoice.SYSTEM
            }
        )
    }
    val name = sessionManager.getUserName()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ScreenHeader(title = "Account")

        CareCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(52.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(initials(name), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(name.ifBlank { "Signed in" }, style = MaterialTheme.typography.titleMedium)
                    Text(
                        sessionManager.getUserEmail(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        Roles.displayName(sessionManager.getUserRole()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        CareCard {
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                ThemeChoice.entries.forEachIndexed { index, choice ->
                    SegmentedButton(
                        selected = theme == choice,
                        onClick = {
                            theme = choice
                            when (choice) {
                                ThemeChoice.SYSTEM -> sessionManager.clearThemeOverride()
                                ThemeChoice.LIGHT -> sessionManager.setDarkMode(false)
                                ThemeChoice.DARK -> sessionManager.setDarkMode(true)
                            }
                            onThemeChanged(
                                when (choice) {
                                    ThemeChoice.SYSTEM -> null
                                    ThemeChoice.LIGHT -> false
                                    ThemeChoice.DARK -> true
                                }
                            )
                        },
                        shape = SegmentedButtonDefaults.itemShape(index, ThemeChoice.entries.size)
                    ) { Text(choice.label) }
                }
            }
        }

        CareCard {
            Text("Notifications", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "CareLink can confirm on this phone when a welfare request is submitted.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = { NotificationsHelper.sendSubmissionConfirmation(context, "Test request") }) {
                Text("Send a test notification")
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            contentPadding = PaddingValues(horizontal = 16.dp)
        ) {
            Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.error)
            Spacer(Modifier.width(8.dp))
            Text("Sign out", color = MaterialTheme.colorScheme.error)
        }
    }
}

private fun initials(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifBlank { "?" }
