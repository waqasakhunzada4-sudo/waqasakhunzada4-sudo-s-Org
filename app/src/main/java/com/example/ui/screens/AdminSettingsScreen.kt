package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.GymEntity
import com.example.data.local.SyncConflictEntity
import com.example.data.sync.SyncState
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.ui.components.*
import com.example.ui.theme.*

@Composable
fun AdminSettingsScreen(
    gym: GymEntity?,
    userEmail: String,
    currentLanguage: AppLanguage,
    currentTheme: AppThemeMode,
    syncState: SyncState,
    demoMode: Boolean,
    conflicts: List<SyncConflictEntity>,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (AppThemeMode) -> Unit,
    onSyncNow: () -> Unit,
    onSaveGymSettings: (name: String, phone: String, city: String, alertDays: Int) -> Unit,
    onLoadDemoData: () -> Unit,
    onDeleteDemoDataOnly: () -> Unit,
    onResolveConflict: (SyncConflictEntity, Boolean) -> Unit,
    onSignOut: (clearCache: Boolean) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    var name by remember(gym) { mutableStateOf(gym?.name ?: "") }
    var phone by remember(gym) { mutableStateOf(gym?.phone ?: "") }
    var city by remember(gym) { mutableStateOf(gym?.city ?: "") }
    var alertDays by remember(gym) { mutableStateOf((gym?.expiryAlertDays ?: 7).toString()) }

    var showDeleteDemoDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var activeConflict by remember { mutableStateOf<SyncConflictEntity?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SyncStatusBar(syncState = syncState, onSyncNow = onSyncNow)
        }

        // Appearance / Three-Theme Selector
        item {
            ThemeAppearanceSection(
                currentTheme = currentTheme,
                onSelectTheme = onThemeChange
            )
        }

        // Language & RTL/LTR Toggle
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = c.card,
                shadowElevation = c.cardElevation,
                border = BorderStroke(1.dp, c.border)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.switchLanguage, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Text(userEmail, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    LanguageSelectorPill(currentLanguage = currentLanguage, onSelect = onLanguageChange)
                }
            }
        }

        // Gym Profile & Expiry Alert Policy
        if (gym != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card,
                    shadowElevation = c.cardElevation,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.setupYourGym, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.gymName) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(strings.phoneNumber) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text(strings.city) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(
                            value = alertDays,
                            onValueChange = { alertDays = it },
                            label = { Text(strings.expiryAlertDays) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                onSaveGymSettings(name, phone, city, alertDays.toIntOrNull() ?: 7)
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) { Text(strings.save) }
                    }
                }
            }
        }

        // Conflicts Section
        if (conflicts.isNotEmpty()) {
            item {
                Surface(
                    onClick = { activeConflict = conflicts.first() },
                    shape = RoundedCornerShape(14.dp),
                    color = c.warningContainer,
                    border = BorderStroke(1.dp, c.warning)
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, contentDescription = null, tint = c.warning)
                        Spacer(Modifier.width(10.dp))
                        Text("${strings.conflictTitle} (${conflicts.size})", color = c.warning)
                    }
                }
            }
        }

        // Demo Data Controls (explicitly tagged rows only)
        if (gym != null) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.card,
                    shadowElevation = c.cardElevation,
                    border = BorderStroke(1.dp, c.border)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(strings.demoDataSetting, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = onLoadDemoData,
                                colors = secondaryButtonColors(),
                                border = secondaryButtonBorder(),
                                modifier = Modifier.weight(1f).testTag("load_demo_data_btn")
                            ) { Text(strings.loadDemoData) }
                            OutlinedButton(
                                onClick = { showDeleteDemoDialog = true },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = c.secondaryButtonBg,
                                    contentColor = c.error
                                ),
                                border = BorderStroke(1.dp, if (c.mode == AppThemeMode.BLACK_AND_WHITE) c.secondaryButtonBorder else c.error.copy(alpha = 0.6f)),
                                modifier = Modifier.weight(1f).testTag("delete_demo_data_btn")
                            ) { Text(strings.deleteDemoData) }
                        }
                        if (demoMode) {
                            Text(strings.demoBannerTitle, style = MaterialTheme.typography.labelSmall, color = c.warning)
                        }
                    }
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = { showSignOutDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = c.secondaryButtonBg,
                    contentColor = c.error
                ),
                border = BorderStroke(1.dp, if (c.mode == AppThemeMode.BLACK_AND_WHITE) c.secondaryButtonBorder else c.error.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("sign_out_button")
            ) {
                Icon(Icons.Filled.Logout, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(strings.signOut)
            }
        }
    }

    if (showDeleteDemoDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDemoDialog = false },
            containerColor = c.elevatedCard,
            title = { Text(strings.deleteDemoData, color = c.textPrimary) },
            text = { Text(strings.deleteDemoConfirm, color = c.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteDemoDataOnly()
                        showDeleteDemoDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onPrimary)
                ) { Text(strings.delete) }
            },
            dismissButton = { TextButton(onClick = { showDeleteDemoDialog = false }) { Text(strings.cancel) } }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = c.elevatedCard,
            title = { Text(strings.signOutConfirmTitle, color = c.textPrimary) },
            text = { Text(strings.signOutConfirmBody, color = c.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onSignOut(syncState.pendingCount == 0)
                        showSignOutDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onPrimary)
                ) { Text(strings.signOut) }
            },
            dismissButton = { TextButton(onClick = { showSignOutDialog = false }) { Text(strings.cancel) } }
        )
    }

    activeConflict?.let { conflict ->
        ConflictResolutionDialog(
            conflict = conflict,
            onKeepLocal = { onResolveConflict(conflict, true); activeConflict = null },
            onUseCloud = { onResolveConflict(conflict, false); activeConflict = null },
            onDismiss = { activeConflict = null }
        )
    }
}
