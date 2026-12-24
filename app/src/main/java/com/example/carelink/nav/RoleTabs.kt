package com.example.carelink.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.carelink.data.models.Roles
import com.example.carelink.ui.theme.CareLinkTheme

/** One destination in a role's bottom bar. */
data class Tab(val route: String, val label: String, val icon: ImageVector)

private val account = Tab(Routes.SETTINGS, "Account", Icons.Outlined.AccountCircle)
private val audit = Tab(Routes.AUDIT_LOG, "Audit log", Icons.Outlined.History)

/** The bottom-bar tabs each role sees; the first is their home. */
fun tabsForRole(role: String): List<Tab> = when (role) {
    Roles.RESIDENT -> listOf(
        Tab(Routes.RESIDENT_HOME, "Requests", Icons.AutoMirrored.Outlined.List),
        Tab(Routes.UPDATES, "Updates", Icons.Outlined.Notifications),
        account,
    )
    Roles.COORDINATOR -> listOf(
        Tab(Routes.COORDINATOR_INBOX, "Inbox", Icons.Outlined.Inbox),
        Tab(Routes.TEAM, "Team", Icons.Outlined.Groups),
        audit,
        account,
    )
    Roles.WORKER -> listOf(Tab(Routes.MY_VISITS, "Visits", Icons.Outlined.EventNote), account)
    Roles.REVIEWER -> listOf(Tab(Routes.REVIEW_QUEUE, "Reviews", Icons.AutoMirrored.Outlined.FactCheck), audit, account)
    else -> emptyList()
}

/**
 * The floating dark bar at the bottom of each tab screen. The selected tab is
 * a light pill inside it; each tab is a full-height touch target. [badges]
 * holds a count per route, shown on the tab's icon when above zero.
 */
@Composable
fun RoleBottomBar(
    tabs: List<Tab>,
    currentRoute: String?,
    badges: Map<String, Int> = emptyMap(),
    onSelect: (Tab) -> Unit,
) {
    val ink = CareLinkTheme.colors.ink
    val pill = CareLinkTheme.colors.inkSelected
    // four labels don't fit side by side: then only the selected tab shows its label
    val compact = tabs.size > 3
    Row(
        modifier = Modifier
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)
            .fillMaxWidth()
            .height(64.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(ink.container)
            .padding(8.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        tabs.forEach { tab ->
            val selected = tab.route == currentRoute
            val showLabel = selected || !compact
            val badge = badges[tab.route] ?: 0
            Row(
                modifier = Modifier
                    .weight(if (compact && selected) 1.8f else 1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) pill.container else ink.container)
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(tab) })
                    .semantics { contentDescription = if (badge > 0) "${tab.label}, $badge new" else tab.label },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val color = if (selected) pill.content else ink.content
                BadgedBox(badge = {
                    if (badge > 0) Badge { Text(if (badge > 9) "9+" else "$badge", Modifier.clearAndSetSemantics { }) }
                }) {
                    Icon(tab.icon, contentDescription = null, tint = color, modifier = Modifier.size(if (showLabel) 20.dp else 24.dp))
                }
                if (showLabel) {
                    // the badge hangs over the icon's corner: keep it off the label
                    Spacer(Modifier.width(if (badge > 0) 16.dp else 6.dp))
                    Text(
                        tab.label,
                        color = color,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics { }
                    )
                }
            }
        }
    }
}
