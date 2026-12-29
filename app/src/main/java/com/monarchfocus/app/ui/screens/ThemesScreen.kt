package com.monarchfocus.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.monarchfocus.app.core.theme.ThemeSpec
import com.monarchfocus.app.ui.MonarchUiState
import com.monarchfocus.app.ui.components.UpdateBanner
import com.monarchfocus.app.ui.components.monarchTextFieldColors
import com.monarchfocus.app.ui.theme.LocalMonarchPalette
import com.monarchfocus.app.ui.theme.parseHexColor

/**
 * Theme catalog screen displaying built-in and validated remote packs (such as Blade Mist),
 * palette swatches, 7-step rank ladders, sample quotes, and remote feed update controls.
 */
@Composable
fun ThemesScreen(
    uiState: MonarchUiState,
    onSelectTheme: (String) -> Unit,
    onRefreshConfig: (String?) -> Unit,
    onOpenUpdateUrl: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalMonarchPalette.current
    var showFeedEditor by rememberSaveable { mutableStateOf(false) }
    var feedUrlInput by rememberSaveable { mutableStateOf(uiState.settings.remoteFeedUrl) }

    LaunchedEffect(uiState.settings.remoteFeedUrl) {
        if (!showFeedEditor) {
            feedUrlInput = uiState.settings.remoteFeedUrl
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Themes",
                        style = MaterialTheme.typography.headlineMedium,
                        color = palette.textPrimary
                    )
                    val builtInCount = remember(uiState.allThemes) { uiState.allThemes.count { !it.isRemote } }
                    val remoteCount = remember(uiState.allThemes) { uiState.allThemes.count { it.isRemote } }
                    val countLabel = if (remoteCount > 0) {
                        "$builtInCount built-in • $remoteCount remote"
                    } else {
                        "$builtInCount built-in OLED packs"
                    }
                    Text(
                        text = countLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }

                Button(
                    onClick = { onRefreshConfig(null) },
                    enabled = !uiState.isRefreshingConfig,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.surfaceElevated,
                        contentColor = palette.textPrimary
                    ),
                    border = BorderStroke(1.dp, palette.borderSubtle),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (uiState.isRefreshingConfig) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = palette.accent
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            tint = palette.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (uiState.isRefreshingConfig) "Checking…" else "Check Updates",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.textPrimary
                    )
                }
            }
        }

        if (uiState.updateNotice != null) {
            item {
                UpdateBanner(
                    notice = uiState.updateNotice,
                    onOpenUrl = onOpenUpdateUrl
                )
            }
        }

        // Collapsible optional HTTPS remote feed URL editor
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = palette.surface,
                border = BorderStroke(1.dp, palette.borderSubtle)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = palette.accent,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (uiState.settings.remoteFeedUrl.isBlank()) {
                                    "Remote Feed: Bundled default"
                                } else {
                                    "Remote Feed configured"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = palette.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        TextButton(onClick = { showFeedEditor = !showFeedEditor }) {
                            Text(
                                text = if (showFeedEditor) "Hide" else "Edit URL",
                                color = palette.accent,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    AnimatedVisibility(visible = showFeedEditor) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = feedUrlInput,
                                onValueChange = { feedUrlInput = it },
                                label = { Text("HTTPS remote_config.json URL") },
                                placeholder = { Text("https://example.com/remote_config.json") },
                                singleLine = true,
                                colors = monarchTextFieldColors(palette),
                                modifier = Modifier.fillMaxWidth()
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        feedUrlInput = ""
                                        onRefreshConfig("")
                                    },
                                    enabled = !uiState.isRefreshingConfig,
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(1.dp, palette.borderSubtle),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("Use Bundled", color = palette.textMuted)
                                }
                                Button(
                                    onClick = { onRefreshConfig(feedUrlInput.trim()) },
                                    enabled = !uiState.isRefreshingConfig,
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = palette.primary,
                                        contentColor = palette.onPrimary
                                    ),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CloudDownload,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Fetch Feed")
                                }
                            }
                        }
                    }
                }
            }
        }

        items(uiState.allThemes, key = { it.id }) { theme ->
            ThemePackCard(
                theme = theme,
                isActive = theme.id == uiState.currentTheme.id,
                onApply = { onSelectTheme(theme.id) }
            )
        }

        item {
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemePackCard(
    theme: ThemeSpec,
    isActive: Boolean,
    onApply: () -> Unit
) {
    val palette = LocalMonarchPalette.current
    val previewBg = remember(theme.bgHex) { parseHexColor(theme.bgHex, Color.Black) }
    val previewSurface = remember(theme.surfaceHex) { parseHexColor(theme.surfaceHex, Color(0xFF101420)) }
    val previewPrimary = remember(theme.primaryHex) { parseHexColor(theme.primaryHex, palette.primary) }
    val previewSecondary = remember(theme.secondaryHex) { parseHexColor(theme.secondaryHex, palette.secondary) }
    val previewAccent = remember(theme.accentHex) { parseHexColor(theme.accentHex, palette.accent) }
    val onPreviewPrimary = if (previewPrimary.luminance() > 0.42f) Color(0xFF06080E) else Color.White

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = palette.surface,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) previewPrimary.copy(alpha = 0.85f) else palette.borderSubtle
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = theme.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        if (theme.isRemote) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = previewAccent.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, previewAccent.copy(alpha = 0.50f))
                            ) {
                                Text(
                                    text = "REMOTE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = previewAccent,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (theme.subtitle.isNotBlank()) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = theme.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = palette.surfaceElevated,
                    border = BorderStroke(1.dp, palette.borderSubtle)
                ) {
                    Text(
                        text = theme.vibeTag.ifBlank { "OLED" },
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textMuted,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Palette swatches
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SwatchCircle(color = previewBg, label = "BG")
                SwatchCircle(color = previewSurface, label = "SRF")
                SwatchCircle(color = previewPrimary, label = "PRI")
                SwatchCircle(color = previewSecondary, label = "SEC")
                SwatchCircle(color = previewAccent, label = "ACC")
            }

            Spacer(modifier = Modifier.height(14.dp))

            // 7-step rank ladder preview
            Text(
                text = "RANK LADDER",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textMuted,
                letterSpacing = 0.9.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                theme.rankTitles.take(7).forEachIndexed { index, title ->
                    val isApex = index == theme.rankTitles.take(7).lastIndex
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (isApex) previewPrimary.copy(alpha = 0.16f) else palette.surfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (isApex) previewPrimary.copy(alpha = 0.45f) else palette.borderSubtle
                        )
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isApex) previewAccent else palette.textMuted,
                            fontWeight = if (isApex) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            val sampleQuote = theme.quotes.firstOrNull()
            if (!sampleQuote.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "“$sampleQuote”",
                    style = MaterialTheme.typography.bodySmall.copy(fontStyle = FontStyle.Italic),
                    color = palette.textMuted
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = onApply,
                enabled = !isActive,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = previewPrimary,
                    contentColor = onPreviewPrimary,
                    disabledContainerColor = previewPrimary.copy(alpha = 0.16f),
                    disabledContentColor = previewAccent
                )
            ) {
                if (isActive) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Active Theme", fontWeight = FontWeight.Bold)
                } else {
                    Text("Apply Theme", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SwatchCircle(color: Color, label: String) {
    val palette = LocalMonarchPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Box(
            modifier = Modifier
                .size(26.dp)
                .clip(CircleShape)
                .background(color)
                .border(1.dp, palette.textPrimary.copy(alpha = 0.22f), CircleShape)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = palette.textMuted
        )
    }
}
