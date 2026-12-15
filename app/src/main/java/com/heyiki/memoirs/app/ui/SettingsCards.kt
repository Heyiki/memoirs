package com.heyiki.memoirs.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.heyiki.memoirs.app.BuildConfig
import com.heyiki.memoirs.app.R

@Composable
internal fun SettingsHeader(appName: String, englishName: String) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = Color(0xFFF8E8D6)),
        border = BorderStroke(1.dp, PaperEdge),
    ) {
        Row(
            Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painterResource(R.drawable.launcher_cat_foreground), null,
                Modifier.size(72.dp).clip(RoundedCornerShape(20.dp)).background(PaperWhite),
            )
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(appName, style = MaterialTheme.typography.titleLarge, color = Ink)
                if (appName != englishName) Text(englishName, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "版本 ${BuildConfig.VERSION_NAME}",
                    Modifier.clip(CircleShape).background(PaperWhite).padding(horizontal = 10.dp, vertical = 4.dp),
                    color = Teal, style = MaterialTheme.typography.labelMedium,
                )
            }
        }
    }
}

@Composable
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            title, Modifier.padding(start = 4.dp).semantics { heading() },
            color = Teal, style = MaterialTheme.typography.titleMedium,
        )
        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.outlinedCardColors(containerColor = PaperWhite),
            border = BorderStroke(1.dp, PaperEdge),
            content = content,
        )
    }
}

@Composable
internal fun SettingsRow(
    title: String,
    description: String,
    icon: ImageVector,
    iconBackground: Color,
    enabled: Boolean = true,
    loading: Boolean = false,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        headlineContent = { Text(title, color = Ink, style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text(description) },
        leadingContent = {
            Box(
                Modifier.size(40.dp).background(iconBackground, RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, Modifier.size(21.dp), tint = Ink) }
        },
        trailingContent = {
            if (loading) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            } else {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = Teal.copy(alpha = if (enabled) 1f else .35f))
            }
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
    )
}

@Composable
internal fun SettingsRowDivider() {
    HorizontalDivider(Modifier.padding(start = 72.dp, end = 16.dp), color = PaperEdge)
}
