package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SyncConflictEntity
import com.example.data.sync.SyncState
import com.example.data.sync.SyncStatusBadge
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.ui.theme.*
import com.example.util.DateUtil
import coil.compose.AsyncImage
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class AppSemanticColors(
    val active: Color,
    val activeContainer: Color,
    val paid: Color,
    val paidContainer: Color,
    val pending: Color,
    val pendingContainer: Color,
    val overdue: Color,
    val overdueContainer: Color,
    val expired: Color,
    val expiredContainer: Color,
    val left: Color,
    val leftContainer: Color,
    val heroStart: Color,
    val heroEnd: Color,
    val heroOnText: Color,
    val heroBadgeBg: Color
)

@Composable
fun semanticColors(): AppSemanticColors {
    val c = AppTheme.colors
    return when (c.mode) {
        AppThemeMode.OBSIDIAN_BLUE -> AppSemanticColors(
            active = Color(0xFF10B981),
            activeContainer = Color(0xFF064E3B),
            paid = Color(0xFF10B981),
            paidContainer = Color(0xFF064E3B),
            pending = Color(0xFFF59E0B),
            pendingContainer = Color(0xFF451A03),
            overdue = Color(0xFFF04438),
            overdueContainer = Color(0xFF450A0A),
            expired = Color(0xFFF04438),
            expiredContainer = Color(0xFF450A0A),
            left = Color(0xFF94A3B8),
            leftContainer = Color(0xFF1E293B),
            heroStart = Color(0xFF065F46),
            heroEnd = Color(0xFF047857),
            heroOnText = Color(0xFFFFFFFF),
            heroBadgeBg = Color(0x33FFFFFF)
        )
        AppThemeMode.ROYAL_LIGHT -> AppSemanticColors(
            active = Color(0xFF059669),
            activeContainer = Color(0xFFD1FAE5),
            paid = Color(0xFF059669),
            paidContainer = Color(0xFFD1FAE5),
            pending = Color(0xFFD97706),
            pendingContainer = Color(0xFFFEF3C7),
            overdue = Color(0xFFDC2626),
            overdueContainer = Color(0xFFFEE2E2),
            expired = Color(0xFFDC2626),
            expiredContainer = Color(0xFFFEE2E2),
            left = Color(0xFF475569),
            leftContainer = Color(0xFFE2E8F0),
            heroStart = Color(0xFF059669),
            heroEnd = Color(0xFF10B981),
            heroOnText = Color(0xFFFFFFFF),
            heroBadgeBg = Color(0x2EFFFFFF)
        )
        AppThemeMode.BLACK_AND_WHITE -> AppSemanticColors(
            active = c.textPrimary,
            activeContainer = c.primaryContainer,
            paid = c.textPrimary,
            paidContainer = c.primaryContainer,
            pending = c.textSecondary,
            pendingContainer = c.primaryContainer,
            overdue = c.textPrimary,
            overdueContainer = c.errorContainer,
            expired = c.textPrimary,
            expiredContainer = c.errorContainer,
            left = c.textMuted,
            leftContainer = c.infoContainer,
            heroStart = Color(0xFF111111),
            heroEnd = Color(0xFF27272A),
            heroOnText = Color(0xFFFFFFFF),
            heroBadgeBg = Color(0x28FFFFFF)
        )
    }
}

@Composable
fun MemberAvatar(
    fullName: String,
    photoUri: String?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val c = AppTheme.colors
    val initials = fullName.trim()
        .split(" ")
        .filter { it.isNotBlank() }
        .take(2)
        .mapNotNull { it.firstOrNull()?.uppercaseChar() }
        .joinToString("")
        .ifBlank { "M" }

    val file = photoUri?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }
    Surface(
        modifier = modifier.size(size),
        shape = CircleShape,
        color = c.primaryContainer,
        border = BorderStroke(1.dp, c.border)
    ) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = fullName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape)
            )
        } else {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = c.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
fun CopyableBankFieldRow(
    label: String,
    value: String,
    copyContentDescription: String,
    isMonospace: Boolean = false,
    testTagPrefix: String = "bank_field",
    onCopy: (String) -> Unit
) {
    val c = AppTheme.colors
    if (value.isBlank()) return
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = c.textMuted
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = value,
                    style = if (isMonospace) {
                        MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                    },
                    color = c.textPrimary
                )
            }
            IconButton(
                onClick = { onCopy(value) },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("${testTagPrefix}_copy")
            ) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = copyContentDescription,
                    tint = c.primaryGlow,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IsoDatePickerField(
    label: String,
    value: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    fieldTestTag: String? = null
) {
    val strings = LocalAppStrings.current
    var showPicker by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            trailingIcon = {
                Icon(Icons.Filled.CalendarToday, contentDescription = label, modifier = Modifier.size(18.dp))
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .let { if (fieldTestTag != null) it.testTag(fieldTestTag) else it }
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { showPicker = true }
        )
    }

    if (showPicker) {
        val initialUtcMs = androidx.compose.runtime.remember(value) {
            try {
                val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                fmt.parse(value.take(10))?.time ?: System.currentTimeMillis()
            } catch (_: Exception) {
                System.currentTimeMillis()
            }
        }
        val state = rememberDatePickerState(initialSelectedDateMillis = initialUtcMs)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    val millis = state.selectedDateMillis
                    if (millis != null) {
                        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                            timeZone = TimeZone.getTimeZone("UTC")
                        }
                        onDateSelected(fmt.format(Date(millis)))
                    }
                    showPicker = false
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(strings.cancel) }
            }
        ) {
            DatePicker(state = state)
        }
    }
}

@Composable
fun BrandLogoMark(
    size: Dp,
    cornerRadius: Dp = 14.dp,
    modifier: Modifier = Modifier
) {
    val c = AppTheme.colors
    val strings = LocalAppStrings.current
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(cornerRadius),
        color = BrandLogoCanvas,
        shadowElevation = if (c.isDark) 0.dp else c.cardElevation,
        border = BorderStroke(
            width = 1.dp,
            color = if (c.mode == AppThemeMode.BLACK_AND_WHITE) c.strongBorder else c.border
        )
    ) {
        Image(
            painter = painterResource(id = R.drawable.gst_brand_logo),
            contentDescription = strings.appName,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .fillMaxSize()
                .padding((size.value * 0.04f).dp)
        )
    }
}

@Composable
fun secondaryButtonColors(): ButtonColors {
    val c = AppTheme.colors
    return ButtonDefaults.outlinedButtonColors(
        containerColor = c.secondaryButtonBg,
        contentColor = c.secondaryButtonText
    )
}

@Composable
fun secondaryButtonBorder(): BorderStroke =
    BorderStroke(1.dp, AppTheme.colors.secondaryButtonBorder)

@Composable
fun SyncStatusBar(
    syncState: SyncState,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val (label, tint, containerColor, icon) = when (syncState.badge) {
        SyncStatusBadge.ONLINE -> Quad(strings.statusOnline, c.success, c.successContainer, Icons.Filled.CloudDone)
        SyncStatusBadge.OFFLINE -> Quad(strings.statusOffline, c.warning, c.warningContainer, Icons.Filled.CloudOff)
        SyncStatusBadge.SYNCING -> Quad(strings.statusSyncing, c.primaryGlow, c.primaryContainer, Icons.Filled.Sync)
        SyncStatusBadge.PENDING_SYNC -> Quad(
            "${strings.statusPendingSync} (${syncState.pendingCount})",
            c.info, c.infoContainer, Icons.Filled.CloudUpload
        )
        SyncStatusBadge.SYNC_FAILED -> Quad(
            "${strings.statusSyncFailed} (${syncState.failedCount})",
            c.error, c.errorContainer, Icons.Filled.SyncProblem
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = c.card,
        shadowElevation = c.cardElevation,
        border = BorderStroke(1.dp, c.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(containerColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = tint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = if (syncState.lastSyncAt > 0L) {
                        "${strings.lastSyncedPrefix} ${DateUtil.formatDisplayTimestamp(syncState.lastSyncAt)}"
                    } else {
                        strings.neverSynced
                    }
                    Text(
                        text = syncState.lastError ?: sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (syncState.lastError != null) c.error else c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            TextButton(
                onClick = onSyncNow,
                enabled = !syncState.isSyncing && syncState.isOnline,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("sync_now_button")
            ) {
                if (syncState.isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text(strings.syncNow)
                }
            }
        }
    }
}

@Composable
fun DemoModeBanner(modifier: Modifier = Modifier) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = c.warningContainer,
        border = BorderStroke(1.dp, c.warning)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Filled.Science, contentDescription = strings.demoBannerTitle, tint = c.warning)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(strings.demoBannerTitle, style = MaterialTheme.typography.labelLarge, color = c.warning)
                Text(strings.demoBannerBody, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
            }
        }
    }
}

@Composable
fun ShinyStatCard(
    title: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    isMonospaceValue: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val c = AppTheme.colors
    val isMonoTheme = c.mode == AppThemeMode.BLACK_AND_WHITE
    val effectiveAccent = if (isMonoTheme) c.textPrimary else accentColor
    val borderBrush = Brush.linearGradient(
        listOf(
            if (isMonoTheme) c.border else effectiveAccent.copy(alpha = 0.55f),
            c.border
        )
    )
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .border(1.dp, borderBrush, RoundedCornerShape(16.dp)),
        color = c.card,
        shadowElevation = c.cardElevation,
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isMonoTheme) {
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                    } else {
                        Brush.verticalGradient(listOf(effectiveAccent.copy(alpha = 0.10f), Color.Transparent))
                    }
                )
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = c.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isMonoTheme) c.primaryContainer else effectiveAccent.copy(alpha = 0.18f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = title, tint = effectiveAccent, modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = value,
                style = if (isMonospaceValue) {
                    MaterialTheme.typography.titleLarge.copy(
                        fontFamily = JetBrainsMonoFamily,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                },
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun StatusPill(
    text: String,
    color: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    val c = AppTheme.colors
    val isMono = c.mode == AppThemeMode.BLACK_AND_WHITE
    val effectiveColor = if (isMono) c.textPrimary else color
    val effectiveBg = if (isMono) c.primaryContainer else containerColor
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = effectiveBg,
        border = BorderStroke(1.dp, if (isMono) c.border else effectiveColor.copy(alpha = 0.4f))
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = effectiveColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun LanguageSelectorPill(
    currentLanguage: AppLanguage,
    onSelect: (AppLanguage) -> Unit,
    modifier: Modifier = Modifier
) {
    val c = AppTheme.colors
    Surface(
        modifier = modifier.testTag("language_selector_pill"),
        shape = RoundedCornerShape(999.dp),
        color = c.card,
        border = BorderStroke(1.dp, c.border)
    ) {
        Row(modifier = Modifier.padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
            AppLanguage.entries.forEach { lang ->
                val selected = lang == currentLanguage
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) c.primary else Color.Transparent)
                        .clickable { onSelect(lang) }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = lang.displayLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) c.onPrimary else c.textSecondary
                    )
                }
            }
        }
    }
}

@Composable
fun ThemeAppearanceSection(
    currentTheme: AppThemeMode,
    onSelectTheme: (AppThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors

    val options = listOf(
        Triple(AppThemeMode.OBSIDIAN_BLUE, strings.themeObsidianTitle, strings.themeObsidianDesc),
        Triple(AppThemeMode.ROYAL_LIGHT, strings.themeRoyalLightTitle, strings.themeRoyalLightDesc),
        Triple(AppThemeMode.BLACK_AND_WHITE, strings.themeBlackWhiteTitle, strings.themeBlackWhiteDesc)
    )

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = c.card,
        shadowElevation = c.cardElevation,
        border = BorderStroke(1.dp, c.border)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Palette, contentDescription = strings.appearanceTitle, tint = c.primaryGlow)
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(strings.appearanceTitle, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(strings.appearanceSubtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }

            options.forEach { (mode, title, desc) ->
                val selected = mode == currentTheme
                val preview = themeColorsFor(mode)
                Surface(
                    onClick = { onSelectTheme(mode) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) c.primaryContainer else c.surface,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) c.primary else c.border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_card_${mode.storageKey}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Mini visual preview swatch for this theme
                        ThemePreviewSwatch(previewColors = preview)

                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) c.onPrimaryContainer else c.textPrimary
                                )
                                if (selected) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = c.primary
                                    ) {
                                        Text(
                                            text = strings.themeSelectedBadge,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.onPrimary,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        RadioButton(
                            selected = selected,
                            onClick = { onSelectTheme(mode) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemePreviewSwatch(previewColors: AppThemeColors) {
    Box(
        modifier = Modifier
            .size(width = 64.dp, height = 50.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(previewColors.background)
            .border(1.dp, previewColors.strongBorder, RoundedCornerShape(10.dp))
            .padding(5.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Mini top surface bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(previewColors.surface)
                    .border(0.5.dp, previewColors.border, RoundedCornerShape(3.dp))
            )
            // Mini card + accent button row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(previewColors.card)
                        .border(0.5.dp, previewColors.border, RoundedCornerShape(4.dp))
                )
                Box(
                    modifier = Modifier
                        .width(16.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(previewColors.primary)
                )
            }
            // Mini secondary accent bar
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(previewColors.textPrimary.copy(alpha = 0.75f))
                )
                Box(
                    modifier = Modifier
                        .weight(0.6f)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(previewColors.secondaryButtonBorder)
                )
            }
        }
    }
}

@Composable
fun ConflictResolutionDialog(
    conflict: SyncConflictEntity,
    onKeepLocal: () -> Unit,
    onUseCloud: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.elevatedCard,
        title = { Text(strings.conflictTitle, color = c.textPrimary) },
        text = {
            Text(
                "${conflict.entityType}: ${conflict.fieldSummary}",
                color = c.textSecondary
            )
        },
        confirmButton = {
            Button(onClick = onKeepLocal) { Text(strings.keepLocal) }
        },
        dismissButton = {
            OutlinedButton(
                onClick = onUseCloud,
                colors = secondaryButtonColors(),
                border = secondaryButtonBorder()
            ) { Text(strings.useCloud) }
        }
    )
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
