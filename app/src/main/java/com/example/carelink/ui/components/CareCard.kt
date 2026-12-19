package com.example.carelink.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.carelink.ui.theme.CareLinkTheme

/**
 * The app's card: white (or dark surface) with a hairline border and 16dp
 * corners. Clickable when [onClick] is set.
 */
@Composable
fun CareCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = MaterialTheme.shapes.medium
    val border = BorderStroke(1.dp, CareLinkTheme.colors.cardBorder)
    val inner: @Composable () -> Unit = {
        Column(modifier = Modifier.padding(contentPadding), content = content)
    }
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, border = border,
            color = MaterialTheme.colorScheme.surface, content = inner)
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, border = border,
            color = MaterialTheme.colorScheme.surface, content = inner)
    }
}
