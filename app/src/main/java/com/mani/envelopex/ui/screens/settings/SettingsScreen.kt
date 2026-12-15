package com.mani.envelopex.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mani.envelopex.R
import com.mani.envelopex.data.preferences.ThemeMode
import com.mani.envelopex.domain.model.RolloverRule
import com.mani.envelopex.ui.AppViewModelFactory
import com.mani.envelopex.ui.LocalAppContainer
import com.mani.envelopex.ui.components.InfoCard
import com.mani.envelopex.ui.components.ScreenHeader
import com.mani.envelopex.ui.components.SectionHeader
import com.mani.envelopex.ui.design.Spacing
import com.mani.envelopex.util.DateUtils
import com.mani.envelopex.util.findActivity
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onManageEnvelopes: () -> Unit,
    onTransfers: () -> Unit,
    onNewCycle: () -> Unit,
) {
    val container = LocalAppContainer.current
    val viewModel: SettingsViewModel = viewModel(
        factory = AppViewModelFactory(container) { c, _ -> SettingsViewModel(c) }
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = context.findActivity()
    val scope = rememberCoroutineScope()

    var rolloverMenu by remember { mutableStateOf(false) }
    var showRestoreConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }

    val backupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) viewModel.backup(uri)
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestore = uri
            showRestoreConfirm = true
        }
    }
    val authorizationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.completeAuthorization(result.data)
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is SettingsEvent.Message -> snackbarHostState.showSnackbar(
                    context.getString(event.messageRes)
                )
                is SettingsEvent.RestoreDone -> snackbarHostState.showSnackbar(
                    context.getString(
                        R.string.settings_restore_success_detail,
                        event.envelopes,
                        event.expenses,
                        event.cycles,
                    )
                )
                is SettingsEvent.LaunchAuthorization -> runCatching {
                    authorizationLauncher.launch(
                        IntentSenderRequest.Builder(event.intentSender).build()
                    )
                }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            item {
                ScreenHeader(
                    title = stringResource(R.string.settings_title),
                    subtitle = stringResource(R.string.settings_subtitle),
                )
            }
            item {
                SettingsSection(title = stringResource(R.string.settings_account)) {
                    val preferences = state.preferences
                    if (preferences.isSignedIn) {
                        SettingsRow(
                            icon = Icons.Rounded.AccountCircle,
                            title = preferences.accountEmail.orEmpty(),
                            subtitle = lastSyncedLabel(preferences.lastSyncedAt),
                        )
                        SettingsRow(
                            icon = Icons.Rounded.Sync,
                            title = if (state.syncStatus.syncing) {
                                stringResource(R.string.settings_account_syncing)
                            } else {
                                stringResource(R.string.settings_account_sync_now)
                            },
                            subtitle = stringResource(R.string.settings_account_sync_now_body),
                            onClick = if (state.syncStatus.syncing) null else viewModel::syncNow,
                            trailing = if (state.syncStatus.syncing) {
                                {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                        SettingsRow(
                            icon = Icons.Rounded.Logout,
                            title = stringResource(R.string.settings_account_sign_out),
                            subtitle = stringResource(R.string.settings_account_sign_out_body),
                            destructive = true,
                            onClick = viewModel::signOut,
                        )
                    } else {
                        SettingsRow(
                            icon = Icons.Rounded.AccountCircle,
                            title = if (state.authBusy) {
                                stringResource(R.string.settings_account_syncing)
                            } else {
                                stringResource(R.string.settings_account_sign_in)
                            },
                            subtitle = if (container.authManager.isConfigured) {
                                stringResource(R.string.settings_account_sign_in_body)
                            } else {
                                stringResource(R.string.settings_account_sign_in_not_configured)
                            },
                            onClick = if (state.authBusy) {
                                null
                            } else {
                                { activity?.let(viewModel::signIn) }
                            },
                            trailing = if (state.authBusy) {
                                {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                    )
                                }
                            } else {
                                null
                            },
                        )
                    }
                    Text(
                        text = stringResource(R.string.settings_account_cloud_info),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
            item {
                SettingsSection(title = stringResource(R.string.settings_appearance)) {
                    Text(
                        text = stringResource(R.string.settings_theme),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = state.preferences.themeMode == ThemeMode.SYSTEM,
                            onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
                            label = { Text(stringResource(R.string.settings_theme_system)) },
                        )
                        FilterChip(
                            selected = state.preferences.themeMode == ThemeMode.LIGHT,
                            onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
                            label = { Text(stringResource(R.string.settings_theme_light)) },
                        )
                        FilterChip(
                            selected = state.preferences.themeMode == ThemeMode.DARK,
                            onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
                            label = { Text(stringResource(R.string.settings_theme_dark)) },
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    SettingsRow(
                        icon = Icons.Rounded.ColorLens,
                        title = stringResource(R.string.settings_dynamic_color),
                        subtitle = stringResource(R.string.settings_dynamic_color_body),
                        trailing = {
                            Switch(
                                checked = state.preferences.dynamicColor,
                                onCheckedChange = viewModel::setDynamicColor,
                            )
                        },
                    )
                }
            }
            item {
                SettingsSection(title = stringResource(R.string.settings_budgeting)) {
                    Box {
                        SettingsRow(
                            icon = Icons.Rounded.Savings,
                            title = stringResource(R.string.settings_rollover),
                            subtitle = rolloverLabel(state.preferences.rolloverRule),
                            onClick = { rolloverMenu = true },
                            trailing = {
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                            },
                        )
                        DropdownMenu(
                            expanded = rolloverMenu,
                            onDismissRequest = { rolloverMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_rollover_carry)) },
                                onClick = {
                                    viewModel.setRolloverRule(RolloverRule.CARRY)
                                    rolloverMenu = false
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_rollover_savings)) },
                                onClick = {
                                    viewModel.setRolloverRule(RolloverRule.MOVE_TO_SAVINGS)
                                    rolloverMenu = false
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.settings_rollover_reset)) },
                                onClick = {
                                    viewModel.setRolloverRule(RolloverRule.RESET)
                                    rolloverMenu = false
                                },
                            )
                        }
                    }
                    SettingsRow(
                        icon = Icons.Rounded.Category,
                        title = stringResource(R.string.settings_envelopes),
                        subtitle = stringResource(R.string.settings_envelopes_body),
                        onClick = onManageEnvelopes,
                    )
                    SettingsRow(
                        icon = Icons.Rounded.SwapHoriz,
                        title = stringResource(R.string.settings_transfers),
                        subtitle = stringResource(R.string.settings_transfers_body),
                        onClick = onTransfers,
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Savings,
                        title = stringResource(R.string.settings_new_cycle),
                        subtitle = stringResource(R.string.settings_new_cycle_body),
                        onClick = onNewCycle,
                    )
                }
            }
            item {
                SettingsSection(title = stringResource(R.string.settings_security)) {
                    SettingsRow(
                        icon = Icons.Rounded.Lock,
                        title = stringResource(R.string.settings_app_lock),
                        subtitle = stringResource(R.string.settings_app_lock_body),
                        trailing = {
                            Switch(
                                checked = state.preferences.appLockEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && !canUseBiometrics(context)) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(
                                                context.getString(R.string.settings_app_lock_unavailable)
                                            )
                                        }
                                    } else {
                                        viewModel.setAppLock(enabled)
                                    }
                                },
                            )
                        },
                    )
                }
            }
            item {
                SettingsSection(title = stringResource(R.string.settings_data)) {
                    SettingsRow(
                        icon = Icons.Rounded.Backup,
                        title = stringResource(R.string.settings_backup),
                        subtitle = stringResource(R.string.settings_backup_body),
                        onClick = { backupLauncher.launch(container.backupManager.defaultFileName()) },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.Restore,
                        title = stringResource(R.string.settings_restore),
                        subtitle = stringResource(R.string.settings_restore_body),
                        onClick = {
                            runCatching {
                                restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                            }
                        },
                    )
                    SettingsRow(
                        icon = Icons.Rounded.DeleteForever,
                        title = stringResource(R.string.settings_delete_all),
                        subtitle = stringResource(R.string.settings_delete_all_body),
                        destructive = true,
                        onClick = { showDeleteConfirm = true },
                    )
                }
            }
            item {
                SettingsSection(title = stringResource(R.string.settings_about)) {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        InfoCard(
                            title = stringResource(R.string.settings_privacy),
                            body = stringResource(R.string.settings_privacy_body),
                            icon = Icons.Rounded.Info,
                        )
                        Spacer(Modifier.height(10.dp))
                        InfoCard(
                            title = stringResource(R.string.pay_payee),
                            body = stringResource(R.string.settings_upi_info),
                            icon = Icons.Rounded.Payments,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.settings_version, state.versionName),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp),
        )
    }

    if (showRestoreConfirm) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text(stringResource(R.string.settings_restore_confirm_title)) },
            text = { Text(stringResource(R.string.settings_restore_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    showRestoreConfirm = false
                    pendingRestore?.let(viewModel::restore)
                    pendingRestore = null
                }) {
                    Text(stringResource(R.string.settings_restore_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.settings_delete_all_title)) },
            text = { Text(stringResource(R.string.settings_delete_all_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteAll()
                }) {
                    Text(
                        text = stringResource(R.string.settings_delete_all_action),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.common_cancel))
                }
            },
        )
    }
}

private fun canUseBiometrics(context: android.content.Context): Boolean {
    val manager = BiometricManager.from(context)
    return manager.canAuthenticate(
        BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    ) == BiometricManager.BIOMETRIC_SUCCESS
}

@Composable
private fun lastSyncedLabel(timestamp: Long?): String = if (timestamp == null) {
    stringResource(R.string.settings_account_never_synced)
} else {
    stringResource(
        R.string.settings_account_last_synced,
        "${DateUtils.dateLabel(timestamp)} · ${DateUtils.timeLabel(timestamp)}",
    )
}

@Composable
private fun rolloverLabel(rule: RolloverRule): String = when (rule) {
    RolloverRule.CARRY -> stringResource(R.string.settings_rollover_carry)
    RolloverRule.MOVE_TO_SAVINGS -> stringResource(R.string.settings_rollover_savings)
    RolloverRule.RESET -> stringResource(R.string.settings_rollover_reset)
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(Modifier.padding(horizontal = Spacing.screen)) {
        SectionHeader(
            title = title,
            modifier = Modifier.padding(top = 12.dp, bottom = 6.dp),
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        ) {
            Column(Modifier.padding(vertical = 6.dp)) {
                content()
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    destructive: Boolean = false,
) {
    val contentColor = if (destructive) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (destructive) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.primary
            },
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = contentColor)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(8.dp))
            trailing()
        } else if (onClick != null) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
