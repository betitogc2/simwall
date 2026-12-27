package com.simguard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.annotation.StringRes
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.simguard.app.R
import com.simguard.app.domain.BlockAction
import com.simguard.app.domain.CallLogEntry
import com.simguard.app.domain.CallOutcome
import com.simguard.app.domain.FilterMode
import com.simguard.app.domain.NumberRule
import com.simguard.app.domain.NumberRuleType
import com.simguard.app.domain.SimInfoUi
import com.simguard.app.domain.SimRule
import com.simguard.app.domain.SimSchedule
import com.simguard.app.ui.theme.AppTheme
import com.simguard.app.ui.theme.FastEaseOut
import com.simguard.app.ui.theme.rememberReducedMotion
import com.simguard.app.ui.theme.tactilePressScale
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MainTab(@StringRes val titleRes: Int) {
    LINES(R.string.tab_lines),
    LISTS(R.string.tab_lists),
    HISTORY(R.string.tab_history)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SimGuardScreen(
    sims: List<SimInfoUi>,
    simRules: Map<Int, SimRule>,
    numberRules: List<NumberRule>,
    callHistory: List<CallLogEntry>,
    masterEnabled: Boolean,
    pausedUntilMs: Long,
    notifyOnBlocked: Boolean,
    dualSimFallbackEnabled: Boolean,
    skipSystemCallLog: Boolean,
    allowRecentDialed: Boolean,
    allowRepeatedCalls: Boolean,
    isMonitorRunning: Boolean,
    isMonitorNotificationHidden: Boolean,
    hasCallScreeningRole: Boolean,
    hasRequiredPermissions: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestCallScreeningRole: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenMonitorNotificationSettings: () -> Unit,
    onRefreshSims: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onPauseForMinutes: (Int) -> Unit,
    onResumeNow: () -> Unit,
    onToggleNotifyOnBlocked: (Boolean) -> Unit,
    onToggleDualSimFallback: (Boolean) -> Unit,
    onToggleSkipSystemCallLog: (Boolean) -> Unit,
    onToggleAllowRecentDialed: (Boolean) -> Unit,
    onToggleAllowRepeatedCalls: (Boolean) -> Unit,
    onUpdateSimRule: (SimRule) -> Unit,
    onAddNumberRule: (rawNumber: String, label: String, type: NumberRuleType, subId: Int?) -> Unit,
    onRemoveNumberRule: (String) -> Unit,
    onRemoveHistoryEntry: (String) -> Unit,
    onClearHistory: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onExportHistoryCsv: (List<CallLogEntry>) -> Unit,
    onSimulateCall: (sim: SimInfoUi, rawNumber: String, isPrivate: Boolean) -> SimulatedCallResult
) {
    val colorScheme = MaterialTheme.colorScheme
    val reducedMotion = rememberReducedMotion()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showAboutSheet by remember { mutableStateOf(false) }
    var showTestDialog by remember { mutableStateOf(false) }
    var prefillNumber by remember { mutableStateOf("") }
    var prefillType by remember { mutableStateOf(NumberRuleType.WHITELIST) }
    var prefillSubId by remember { mutableStateOf<Int?>(null) }

    // Auto-resume UI as soon as the temporary pause timer elapses while the app is open
    LaunchedEffect(pausedUntilMs) {
        if (pausedUntilMs > 0L) {
            val remainingMs = pausedUntilMs - System.currentTimeMillis()
            if (remainingMs > 0L) {
                delay(remainingMs + 250L)
            }
            onResumeNow()
        }
    }

    val isTemporarilyPaused = pausedUntilMs > System.currentTimeMillis()
    val isEffectivelyActive = masterEnabled && !isTemporarilyPaused

    val tabs = MainTab.entries
    val isSetupComplete = hasCallScreeningRole &&
        hasRequiredPermissions &&
        isIgnoringBatteryOptimizations
    val isFullyProtected = isEffectivelyActive && isSetupComplete
    val statusLabel = when {
        isFullyProtected -> stringResource(R.string.status_protected)
        !isEffectivelyActive -> stringResource(R.string.status_paused)
        else -> stringResource(R.string.status_setup)
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = colorScheme.background,
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colorScheme.background,
                    scrolledContainerColor = colorScheme.surfaceContainer,
                    titleContentColor = colorScheme.onSurface,
                    actionIconContentColor = colorScheme.onSurfaceVariant
                ),
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.app_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    StatusPill(
                        active = isFullyProtected,
                        label = statusLabel
                    )
                    IconButton(onClick = { showAboutSheet = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = stringResource(R.string.cd_about_sheet)
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                val fabInteraction = remember { MutableInteractionSource() }
                FloatingActionButton(
                    onClick = {
                        prefillNumber = ""
                        prefillType = NumberRuleType.WHITELIST
                        prefillSubId = null
                        showAddRuleDialog = true
                    },
                    interactionSource = fabInteraction,
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary,
                    modifier = Modifier.tactilePressScale(fabInteraction, reducedMotion = reducedMotion)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.cd_add_number))
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = colorScheme.surfaceContainer,
                tonalElevation = 0.dp
            ) {
                tabs.forEachIndexed { index, tab ->
                    val icon = when (tab) {
                        MainTab.LINES -> Icons.Rounded.SimCard
                        MainTab.LISTS -> Icons.AutoMirrored.Rounded.List
                        MainTab.HISTORY -> Icons.Rounded.History
                    }
                    val tabTitle = stringResource(tab.titleRes)
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(icon, contentDescription = tabTitle) },
                        label = { Text(tabTitle) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = colorScheme.onPrimaryContainer,
                            selectedTextColor = colorScheme.primary,
                            unselectedIconColor = colorScheme.onSurfaceVariant,
                            unselectedTextColor = colorScheme.onSurfaceVariant,
                            indicatorColor = colorScheme.primaryContainer
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding)
        ) {
            when (selectedTab) {
                0 -> LinesTabContent(
                    contentPadding = innerPadding,
                    sims = sims,
                    simRules = simRules,
                    masterEnabled = masterEnabled,
                    pausedUntilMs = pausedUntilMs,
                    notifyOnBlocked = notifyOnBlocked,
                    dualSimFallbackEnabled = dualSimFallbackEnabled,
                    skipSystemCallLog = skipSystemCallLog,
                    allowRecentDialed = allowRecentDialed,
                    allowRepeatedCalls = allowRepeatedCalls,
                    isMonitorRunning = isMonitorRunning,
                    isMonitorNotificationHidden = isMonitorNotificationHidden,
                    hasCallScreeningRole = hasCallScreeningRole,
                    hasRequiredPermissions = hasRequiredPermissions,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    reducedMotion = reducedMotion,
                    onRequestCallScreeningRole = onRequestCallScreeningRole,
                    onRequestPermissions = onRequestPermissions,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onOpenMonitorNotificationSettings = onOpenMonitorNotificationSettings,
                    onRefreshSims = onRefreshSims,
                    onToggleMaster = onToggleMaster,
                    onPauseForMinutes = onPauseForMinutes,
                    onResumeNow = onResumeNow,
                    onToggleNotifyOnBlocked = onToggleNotifyOnBlocked,
                    onToggleDualSimFallback = onToggleDualSimFallback,
                    onToggleSkipSystemCallLog = onToggleSkipSystemCallLog,
                    onToggleAllowRecentDialed = onToggleAllowRecentDialed,
                    onToggleAllowRepeatedCalls = onToggleAllowRepeatedCalls,
                    onUpdateSimRule = onUpdateSimRule,
                    onExportBackup = onExportBackup,
                    onRestoreBackup = onRestoreBackup,
                    onOpenSimulator = { showTestDialog = true },
                    onOpenAbout = { showAboutSheet = true }
                )

                1 -> ListsTabContent(
                    contentPadding = innerPadding,
                    sims = sims,
                    rules = numberRules,
                    onDeleteRule = onRemoveNumberRule
                )

                2 -> HistoryTabContent(
                    contentPadding = innerPadding,
                    history = callHistory,
                    onQuickAddRule = { number, type, subId ->
                        prefillNumber = number
                        prefillType = type
                        prefillSubId = subId
                        showAddRuleDialog = true
                    },
                    onRemoveEntry = onRemoveHistoryEntry,
                    onClearHistory = onClearHistory,
                    onExportHistoryCsv = onExportHistoryCsv
                )
            }
        }
    }

    if (showAddRuleDialog) {
        AddNumberRuleDialog(
            sims = sims,
            initialNumber = prefillNumber,
            initialType = prefillType,
            initialSubId = prefillSubId,
            onDismiss = { showAddRuleDialog = false },
            onConfirm = { number, label, type, subId ->
                onAddNumberRule(number, label, type, subId)
                showAddRuleDialog = false
            }
        )
    }

    if (showTestDialog) {
        TestRulesDialog(
            sims = sims,
            hasCallScreeningRole = hasCallScreeningRole,
            hasRequiredPermissions = hasRequiredPermissions,
            isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
            isMonitorRunning = isMonitorRunning,
            onSimulate = onSimulateCall,
            onDismiss = { showTestDialog = false }
        )
    }

    if (showAboutSheet) {
        AboutChangelogSheet(onDismiss = { showAboutSheet = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinesTabContent(
    contentPadding: PaddingValues,
    sims: List<SimInfoUi>,
    simRules: Map<Int, SimRule>,
    masterEnabled: Boolean,
    pausedUntilMs: Long,
    notifyOnBlocked: Boolean,
    dualSimFallbackEnabled: Boolean,
    skipSystemCallLog: Boolean,
    allowRecentDialed: Boolean,
    allowRepeatedCalls: Boolean,
    isMonitorRunning: Boolean,
    isMonitorNotificationHidden: Boolean,
    hasCallScreeningRole: Boolean,
    hasRequiredPermissions: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    reducedMotion: Boolean,
    onRequestCallScreeningRole: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenMonitorNotificationSettings: () -> Unit,
    onRefreshSims: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onPauseForMinutes: (Int) -> Unit,
    onResumeNow: () -> Unit,
    onToggleNotifyOnBlocked: (Boolean) -> Unit,
    onToggleDualSimFallback: (Boolean) -> Unit,
    onToggleSkipSystemCallLog: (Boolean) -> Unit,
    onToggleAllowRecentDialed: (Boolean) -> Unit,
    onToggleAllowRepeatedCalls: (Boolean) -> Unit,
    onUpdateSimRule: (SimRule) -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onOpenSimulator: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val semantic = AppTheme.semantic
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val isTemporarilyPaused = pausedUntilMs > System.currentTimeMillis()
    val pausedUntilLabel = remember(pausedUntilMs) {
        if (pausedUntilMs > 0L) timeFormatter.format(Date(pausedUntilMs)) else ""
    }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Guided setup card if permissions or Call Screening Role are missing
        if (!hasCallScreeningRole || !hasRequiredPermissions) {
            item(key = "setup_banner", contentType = "banner") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = semantic.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = semantic.onWarningContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.setup_banner_title),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = semantic.onWarningContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.setup_banner_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.onWarningContainer.copy(alpha = 0.88f)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!hasCallScreeningRole) {
                                Button(
                                    onClick = onRequestCallScreeningRole,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = semantic.warning,
                                        contentColor = semantic.onWarning
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 44.dp)
                                ) {
                                    Text(stringResource(R.string.setup_enable_filter), style = MaterialTheme.typography.labelLarge)
                                }
                            }
                            if (!hasRequiredPermissions) {
                                OutlinedButton(
                                    onClick = onRequestPermissions,
                                    border = BorderStroke(1.dp, semantic.onWarningContainer.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.heightIn(min = 44.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.setup_grant_permissions),
                                        color = semantic.onWarningContainer,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live alert banner if Android battery optimization is still restricting SimWall
        if (!isIgnoringBatteryOptimizations) {
            item(key = "battery_banner", contentType = "banner") {
                AlertBanner(
                    icon = Icons.Rounded.BatteryAlert,
                    containerColor = colorScheme.errorContainer,
                    contentColor = colorScheme.onErrorContainer,
                    actionContainerColor = colorScheme.error,
                    actionContentColor = colorScheme.onError,
                    title = stringResource(R.string.battery_banner_title),
                    message = stringResource(R.string.battery_banner_body),
                    actionLabel = stringResource(R.string.battery_banner_action),
                    onAction = onOpenBatterySettings
                )
            }
        }

        // Global controls card
        item(key = "global_controls", contentType = "settings_card") {
            SectionCard {
                SettingSwitchRow(
                    icon = Icons.Rounded.Shield,
                    iconTint = when {
                        masterEnabled && !isTemporarilyPaused -> semantic.success
                        masterEnabled && isTemporarilyPaused -> semantic.warning
                        else -> colorScheme.onSurfaceVariant
                    },
                    title = stringResource(R.string.global_protection_title),
                    subtitle = when {
                        !masterEnabled -> stringResource(R.string.global_protection_off)
                        isTemporarilyPaused -> stringResource(R.string.global_protection_paused_until, pausedUntilLabel)
                        else -> stringResource(R.string.global_protection_on)
                    },
                    checked = masterEnabled,
                    checkedTrackColor = if (isTemporarilyPaused) semantic.warning else semantic.success,
                    checkedThumbColor = if (isTemporarilyPaused) semantic.onWarning else semantic.onSuccess,
                    onCheckedChange = onToggleMaster
                )

                if (masterEnabled) {
                    Spacer(modifier = Modifier.height(12.dp))
                    if (isTemporarilyPaused) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = semantic.warningContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Rounded.PauseCircleOutline,
                                        contentDescription = null,
                                        tint = semantic.onWarningContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = stringResource(R.string.pause_banner_title, pausedUntilLabel),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                        fontWeight = FontWeight.SemiBold,
                                        color = semantic.onWarningContainer
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.pause_banner_body),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semantic.onWarningContainer.copy(alpha = 0.88f)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(
                                    onClick = onResumeNow,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = semantic.warning,
                                        contentColor = semantic.onWarning
                                    ),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.heightIn(min = 40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = stringResource(R.string.btn_resume_now),
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(colorScheme.surfaceContainer)
                                .padding(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.pause_quick_title),
                                style = MaterialTheme.typography.labelLarge,
                                color = colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    30 to R.string.pause_30m,
                                    60 to R.string.pause_1h,
                                    120 to R.string.pause_2h
                                ).forEach { (minutes, labelRes) ->
                                    OutlinedButton(
                                        onClick = { onPauseForMinutes(minutes) },
                                        border = BorderStroke(1.dp, colorScheme.outlineVariant),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 40.dp)
                                    ) {
                                        Text(
                                            text = stringResource(labelRes),
                                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                            color = colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.pause_tile_tip),
                                style = MaterialTheme.typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = colorScheme.outlineVariant
                )

                SettingSwitchRow(
                    icon = Icons.Rounded.SimCard,
                    iconTint = if (dualSimFallbackEnabled) colorScheme.primary else colorScheme.onSurfaceVariant,
                    title = stringResource(R.string.monitor_title),
                    subtitle = stringResource(if (isMonitorRunning) R.string.monitor_running else R.string.monitor_stopped),
                    checked = dualSimFallbackEnabled,
                    checkedTrackColor = colorScheme.primary,
                    checkedThumbColor = colorScheme.onPrimary,
                    onCheckedChange = onToggleDualSimFallback
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = colorScheme.outlineVariant
                )

                SettingSwitchRow(
                    icon = Icons.Rounded.NotificationsActive,
                    iconTint = if (notifyOnBlocked) colorScheme.primary else colorScheme.onSurfaceVariant,
                    title = stringResource(R.string.notify_blocked_title),
                    subtitle = stringResource(R.string.notify_blocked_subtitle),
                    checked = notifyOnBlocked,
                    checkedTrackColor = colorScheme.primary,
                    checkedThumbColor = colorScheme.onPrimary,
                    onCheckedChange = onToggleNotifyOnBlocked
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = colorScheme.outlineVariant
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = if (isMonitorNotificationHidden) semantic.success else colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.monitor_notif_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    if (isMonitorNotificationHidden) R.string.monitor_notif_hidden
                                    else R.string.monitor_notif_visible
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onOpenMonitorNotificationSettings,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = stringResource(if (isMonitorNotificationHidden) R.string.btn_manage else R.string.btn_hide),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = colorScheme.outlineVariant
                )

                SettingSwitchRow(
                    icon = Icons.Rounded.VisibilityOff,
                    iconTint = if (skipSystemCallLog) colorScheme.primary else colorScheme.onSurfaceVariant,
                    title = stringResource(R.string.skip_call_log_title),
                    subtitle = stringResource(R.string.skip_call_log_subtitle),
                    checked = skipSystemCallLog,
                    checkedTrackColor = colorScheme.primary,
                    checkedThumbColor = colorScheme.onPrimary,
                    onCheckedChange = onToggleSkipSystemCallLog
                )

                Spacer(modifier = Modifier.height(14.dp))

                val testInteraction = remember { MutableInteractionSource() }
                OutlinedButton(
                    onClick = onOpenSimulator,
                    interactionSource = testInteraction,
                    border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .tactilePressScale(testInteraction, reducedMotion = reducedMotion)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Science,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.btn_test_rules),
                        color = colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        // Section header for detected SIMs
        item(key = "sims_header", contentType = "section_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.detected_lines_header, sims.size),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = colorScheme.onSurface
                )
                TextButton(onClick = onRefreshSims) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cd_refresh_sims),
                        modifier = Modifier.size(16.dp),
                        tint = colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.btn_refresh), color = colorScheme.primary)
                }
            }
        }

        if (sims.isEmpty()) {
            item(key = "empty_sims", contentType = "empty_state") {
                SectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SimCard,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.empty_sims_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.empty_sims_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = sims,
                key = { it.subscriptionId },
                contentType = { "sim_card" }
            ) { sim ->
                val rule = simRules[sim.subscriptionId] ?: SimRule.smartDefault(sim)
                SimLineCard(
                    sim = sim,
                    rule = rule,
                    reducedMotion = reducedMotion,
                    onRuleChange = onUpdateSimRule
                )
            }
        }

        // Smart exceptions card (applies to CONTACTS_ONLY lines + always-on Emergency note)
        item(key = "smart_exceptions", contentType = "settings_card") {
            SectionCard {
                Text(
                    text = stringResource(R.string.smart_exceptions_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))

                SettingSwitchRow(
                    icon = Icons.AutoMirrored.Rounded.CallMade,
                    iconTint = if (allowRecentDialed) semantic.success else colorScheme.onSurfaceVariant,
                    title = stringResource(R.string.allow_recent_dialed_title),
                    subtitle = stringResource(R.string.allow_recent_dialed_subtitle),
                    checked = allowRecentDialed,
                    checkedTrackColor = semantic.success,
                    checkedThumbColor = semantic.onSuccess,
                    onCheckedChange = onToggleAllowRecentDialed
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = colorScheme.outlineVariant
                )

                SettingSwitchRow(
                    icon = Icons.Rounded.Repeat,
                    iconTint = if (allowRepeatedCalls) semantic.warning else colorScheme.onSurfaceVariant,
                    title = stringResource(R.string.allow_repeated_title),
                    subtitle = stringResource(R.string.allow_repeated_subtitle),
                    checked = allowRepeatedCalls,
                    checkedTrackColor = semantic.warning,
                    checkedThumbColor = semantic.onWarning,
                    onCheckedChange = onToggleAllowRepeatedCalls
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp),
                    color = colorScheme.outlineVariant
                )

                Text(
                    text = stringResource(R.string.emergency_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }

        // Local JSON Backup & Restore card
        item(key = "backup_data", contentType = "settings_card") {
            SectionCard {
                Text(
                    text = stringResource(R.string.backup_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.backup_card_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportBackup,
                        border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.55f)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Upload,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_export_backup),
                            color = colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onRestoreBackup,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = null,
                            tint = colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.btn_restore_backup),
                            color = colorScheme.onSurface,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Carrier voicemail tip
        item(key = "voicemail_tip", contentType = "tip_card") {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.voicemail_tip_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.voicemail_tip_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Homologated Credits, Version & Changelog Footer
        item(key = "credits_footer", contentType = "footer") {
            Surface(
                onClick = onOpenAbout,
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${stringResource(R.string.app_name)} $SIMWALL_VERSION_LABEL • ${stringResource(R.string.release_date_current)}",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.credits_line),
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(R.string.whats_new),
                            style = MaterialTheme.typography.labelMedium,
                            color = colorScheme.primary
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = stringResource(R.string.cd_open_about),
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SimLineCard(
    sim: SimInfoUi,
    rule: SimRule,
    reducedMotion: Boolean,
    onRuleChange: (SimRule) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val semantic = AppTheme.semantic

    val badgeContainer = if (sim.isEmbedded) colorScheme.primaryContainer else semantic.successContainer
    val badgeContent = if (sim.isEmbedded) colorScheme.onPrimaryContainer else semantic.onSuccessContainer

    SectionCard {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = sim.displayName.ifBlank {
                        sim.carrierName.ifBlank { stringResource(R.string.sim_fallback_name, sim.slotIndex + 1) }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface
                )
                val slotLabel = stringResource(R.string.sim_slot_label, sim.slotIndex + 1)
                val subtitleParts = buildList {
                    if (sim.carrierName.isNotBlank()) add(sim.carrierName)
                    add(slotLabel)
                    if (!sim.phoneNumber.isNullOrBlank()) add(sim.phoneNumber)
                }
                Text(
                    text = subtitleParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(50),
                color = badgeContainer
            ) {
                Text(
                    text = sim.localizedTypeBadge(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = badgeContent,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Filter Mode chips
        Text(
            text = stringResource(R.string.sim_filter_mode),
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterMode.entries.forEach { mode ->
                val selected = rule.mode == mode
                val (selectedBg, selectedFg, selectedBorder) = when (mode) {
                    FilterMode.ALLOW_ALL -> Triple(colorScheme.primaryContainer, colorScheme.onPrimaryContainer, colorScheme.primary)
                    FilterMode.CONTACTS_ONLY -> Triple(semantic.successContainer, semantic.onSuccessContainer, semantic.success)
                    FilterMode.BLOCK_ALL -> Triple(colorScheme.errorContainer, colorScheme.onErrorContainer, colorScheme.error)
                }
                FilterChip(
                    selected = selected,
                    onClick = { onRuleChange(rule.copy(mode = mode)) },
                    label = { Text(mode.localizedLabel()) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = selectedBg,
                        selectedLabelColor = selectedFg,
                        containerColor = colorScheme.surfaceContainer,
                        labelColor = colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = colorScheme.outlineVariant,
                        selectedBorderColor = selectedBorder
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = rule.mode.localizedShortDescription(),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant
        )

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = colorScheme.outlineVariant
        )

        // Private/hidden numbers toggle per SIM
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.sim_block_private_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface
                )
                Text(
                    text = stringResource(
                        if (rule.blockPrivateNumbers) R.string.sim_block_private_on else R.string.sim_block_private_off
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = rule.blockPrivateNumbers,
                onCheckedChange = { onRuleChange(rule.copy(blockPrivateNumbers = it)) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = colorScheme.onError,
                    checkedTrackColor = colorScheme.error
                )
            )
        }

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = colorScheme.outlineVariant
        )

        // Block Action selector
        Text(
            text = stringResource(R.string.sim_block_action),
            style = MaterialTheme.typography.labelLarge,
            color = colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            BlockAction.entries.forEach { action ->
                val selected = rule.blockAction == action
                FilterChip(
                    selected = selected,
                    onClick = { onRuleChange(rule.copy(blockAction = action)) },
                    label = { Text(action.localizedLabel()) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colorScheme.errorContainer,
                        selectedLabelColor = colorScheme.onErrorContainer,
                        containerColor = colorScheme.surfaceContainer,
                        labelColor = colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = colorScheme.outlineVariant,
                        selectedBorderColor = colorScheme.error
                    )
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = rule.blockAction.localizedDescription(),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant
        )

        HorizontalDivider(
            modifier = Modifier.padding(vertical = 12.dp),
            color = colorScheme.outlineVariant
        )

        // Schedule section per SIM
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Schedule,
                    contentDescription = null,
                    tint = if (rule.schedule.enabled) semantic.warning else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = stringResource(R.string.sim_schedule_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = if (rule.schedule.enabled) {
                            stringResource(
                                R.string.sim_schedule_active_desc,
                                rule.schedule.outsideScheduleMode.localizedLabel()
                            )
                        } else {
                            stringResource(R.string.sim_schedule_inactive_desc)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Switch(
                checked = rule.schedule.enabled,
                onCheckedChange = { enabled ->
                    onRuleChange(rule.copy(schedule = rule.schedule.copy(enabled = enabled)))
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = semantic.onWarning,
                    checkedTrackColor = semantic.warning
                )
            )
        }

        val duration = if (reducedMotion) 0 else 180
        AnimatedVisibility(
            visible = rule.schedule.enabled,
            enter = fadeIn(tween(duration, easing = FastEaseOut)) + expandVertically(tween(duration, easing = FastEaseOut)),
            exit = fadeOut(tween(duration)) + shrinkVertically(tween(duration))
        ) {
            ScheduleEditor(
                schedule = rule.schedule,
                onChange = { updated -> onRuleChange(rule.copy(schedule = updated)) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditor(
    schedule: SimSchedule,
    onChange: (SimSchedule) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val semantic = AppTheme.semantic
    val dayLabels = listOf(
        1 to stringResource(R.string.day_mon),
        2 to stringResource(R.string.day_tue),
        3 to stringResource(R.string.day_wed),
        4 to stringResource(R.string.day_thu),
        5 to stringResource(R.string.day_fri),
        6 to stringResource(R.string.day_sat),
        7 to stringResource(R.string.day_sun)
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colorScheme.surfaceContainer)
            .padding(12.dp)
    ) {
        Text(
            text = stringResource(R.string.schedule_days_label),
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            dayLabels.forEach { (isoDay, label) ->
                val active = isoDay in schedule.activeDays
                FilterChip(
                    selected = active,
                    onClick = {
                        val next = schedule.activeDays.toMutableSet()
                        if (active) next.remove(isoDay) else next.add(isoDay)
                        onChange(schedule.copy(activeDays = next))
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = semantic.warningContainer,
                        selectedLabelColor = semantic.onWarningContainer,
                        containerColor = colorScheme.surfaceContainerLow,
                        labelColor = colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = active,
                        borderColor = colorScheme.outlineVariant,
                        selectedBorderColor = semantic.warning
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HourStepper(
                label = stringResource(R.string.schedule_start),
                hour = schedule.startHour,
                onHourChange = { onChange(schedule.copy(startHour = it)) }
            )
            HourStepper(
                label = stringResource(R.string.schedule_end),
                hour = schedule.endHour,
                onHourChange = { onChange(schedule.copy(endHour = it)) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = stringResource(R.string.schedule_outside_mode),
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(FilterMode.CONTACTS_ONLY, FilterMode.BLOCK_ALL).forEach { mode ->
                val selected = schedule.outsideScheduleMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onChange(schedule.copy(outsideScheduleMode = mode)) },
                    label = { Text(mode.localizedLabel()) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colorScheme.errorContainer,
                        selectedLabelColor = colorScheme.onErrorContainer,
                        containerColor = colorScheme.surfaceContainerLow,
                        labelColor = colorScheme.onSurfaceVariant
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = selected,
                        borderColor = colorScheme.outlineVariant,
                        selectedBorderColor = colorScheme.error
                    )
                )
            }
        }
    }
}

@Composable
private fun HourStepper(
    label: String,
    hour: Int,
    onHourChange: (Int) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onHourChange((hour + 23) % 24) }) {
                Text("-", color = colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "%02d:00".format(hour),
                style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                color = colorScheme.onSurface
            )
            TextButton(onClick = { onHourChange((hour + 1) % 24) }) {
                Text("+", color = colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ListsTabContent(
    contentPadding: PaddingValues,
    sims: List<SimInfoUi>,
    rules: List<NumberRule>,
    onDeleteRule: (String) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val semantic = AppTheme.semantic

    var filterType by remember { mutableStateOf<NumberRuleType?>(null) }
    val filtered = remember(rules, filterType) {
        if (filterType == null) rules else rules.filter { it.type == filterType }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = contentPadding.calculateTopPadding() + 8.dp,
                start = 20.dp,
                end = 20.dp
            )
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = filterType == null,
                onClick = { filterType = null },
                label = {
                    Text(
                        text = stringResource(R.string.filter_all_count, rules.size),
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colorScheme.primaryContainer,
                    selectedLabelColor = colorScheme.onPrimaryContainer
                )
            )
            FilterChip(
                selected = filterType == NumberRuleType.WHITELIST,
                onClick = { filterType = NumberRuleType.WHITELIST },
                label = { Text(stringResource(R.string.filter_whitelist_short)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = semantic.successContainer,
                    selectedLabelColor = semantic.onSuccessContainer
                )
            )
            FilterChip(
                selected = filterType == NumberRuleType.BLACKLIST,
                onClick = { filterType = NumberRuleType.BLACKLIST },
                label = { Text(stringResource(R.string.filter_blacklist_short)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = colorScheme.errorContainer,
                    selectedLabelColor = colorScheme.onErrorContainer
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = contentPadding.calculateBottomPadding()),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.empty_lists_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.empty_lists_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 88.dp)
            ) {
                items(
                    items = filtered,
                    key = { it.id },
                    contentType = { "number_rule" }
                ) { rule ->
                    val isWhitelist = rule.type == NumberRuleType.WHITELIST
                    val tint = if (isWhitelist) semantic.success else colorScheme.error
                    val scopeLabel = if (rule.subscriptionId == null) {
                        stringResource(R.string.all_lines)
                    } else {
                        sims.firstOrNull { it.subscriptionId == rule.subscriptionId }?.localizedTitle()
                            ?: stringResource(R.string.sim_id_fallback, rule.subscriptionId)
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isWhitelist) Icons.Rounded.CheckCircle else Icons.Rounded.Block,
                                contentDescription = null,
                                tint = tint,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.rawNumber,
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = colorScheme.onSurface
                                )
                                val typeLabel = rule.type.localizedLabel()
                                val subtitle = buildList {
                                    if (rule.label.isNotBlank()) add(rule.label)
                                    add(typeLabel)
                                    add(scopeLabel)
                                }.joinToString(" • ")
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = stringResource(R.string.cd_delete),
                                    tint = colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private enum class HistoryOutcomeFilter {
    ALL, BLOCKED, ALLOWED
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryTabContent(
    contentPadding: PaddingValues,
    history: List<CallLogEntry>,
    onQuickAddRule: (number: String, type: NumberRuleType, subId: Int?) -> Unit,
    onRemoveEntry: (String) -> Unit,
    onClearHistory: () -> Unit,
    onExportHistoryCsv: (List<CallLogEntry>) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val semantic = AppTheme.semantic

    var searchQuery by remember { mutableStateOf("") }
    var outcomeFilter by remember { mutableStateOf(HistoryOutcomeFilter.ALL) }
    var selectedSimLabel by remember { mutableStateOf<String?>(null) }
    var showClearConfirm by remember { mutableStateOf(false) }

    val distinctSimLabels = remember(history) {
        history.map { it.simLabel }.filter { it.isNotBlank() }.distinct()
    }
    // Reset selectedSimLabel if that SIM is no longer present in history
    val activeSimFilter = selectedSimLabel?.takeIf { it in distinctSimLabels }

    val filteredHistory = remember(history, searchQuery, outcomeFilter, activeSimFilter) {
        val q = searchQuery.trim().lowercase(Locale.getDefault())
        val qDigits = q.filter { it.isDigit() }
        history.filter { entry ->
            val matchesOutcome = when (outcomeFilter) {
                HistoryOutcomeFilter.ALL -> true
                HistoryOutcomeFilter.BLOCKED -> entry.outcome != CallOutcome.ALLOWED
                HistoryOutcomeFilter.ALLOWED -> entry.outcome == CallOutcome.ALLOWED
            }
            val matchesSim = activeSimFilter == null || entry.simLabel == activeSimFilter
            val matchesQuery = if (q.isEmpty()) {
                true
            } else {
                entry.phoneNumber.lowercase(Locale.getDefault()).contains(q) ||
                    (qDigits.length >= 3 && entry.phoneNumber.filter { it.isDigit() }.contains(qDigits)) ||
                    (entry.contactName?.lowercase(Locale.getDefault())?.contains(q) == true) ||
                    entry.simLabel.lowercase(Locale.getDefault()).contains(q) ||
                    entry.reason.lowercase(Locale.getDefault()).contains(q)
            }
            matchesOutcome && matchesSim && matchesQuery
        }
    }

    val hasActiveFilters = searchQuery.isNotBlank() ||
        outcomeFilter != HistoryOutcomeFilter.ALL ||
        activeSimFilter != null

    val blockedCount = remember(filteredHistory) { filteredHistory.count { it.outcome != CallOutcome.ALLOWED } }
    val allowedCount = remember(filteredHistory) { filteredHistory.count { it.outcome == CallOutcome.ALLOWED } }
    val dateFormatter = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = contentPadding.calculateTopPadding() + 8.dp,
                start = 20.dp,
                end = 20.dp
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryStatCard(
                label = stringResource(R.string.stat_blocked),
                count = blockedCount,
                accent = colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            SummaryStatCard(
                label = stringResource(R.string.stat_allowed),
                count = allowedCount,
                accent = semantic.success,
                modifier = Modifier.weight(1f)
            )
        }

        if (history.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.history_search_placeholder),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_clear_search),
                                tint = colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = outcomeFilter == HistoryOutcomeFilter.ALL,
                    onClick = { outcomeFilter = HistoryOutcomeFilter.ALL },
                    label = { Text(stringResource(R.string.filter_all)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colorScheme.primaryContainer,
                        selectedLabelColor = colorScheme.onPrimaryContainer
                    )
                )
                FilterChip(
                    selected = outcomeFilter == HistoryOutcomeFilter.BLOCKED,
                    onClick = { outcomeFilter = HistoryOutcomeFilter.BLOCKED },
                    label = { Text(stringResource(R.string.stat_blocked)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colorScheme.errorContainer,
                        selectedLabelColor = colorScheme.onErrorContainer
                    )
                )
                FilterChip(
                    selected = outcomeFilter == HistoryOutcomeFilter.ALLOWED,
                    onClick = { outcomeFilter = HistoryOutcomeFilter.ALLOWED },
                    label = { Text(stringResource(R.string.stat_allowed)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = semantic.successContainer,
                        selectedLabelColor = semantic.onSuccessContainer
                    )
                )
            }

            if (distinctSimLabels.size > 1) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    FilterChip(
                        selected = activeSimFilter == null,
                        onClick = { selectedSimLabel = null },
                        label = { Text(stringResource(R.string.all_lines)) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colorScheme.secondaryContainer,
                            selectedLabelColor = colorScheme.onSecondaryContainer
                        )
                    )
                    distinctSimLabels.forEach { simLabel ->
                        FilterChip(
                            selected = activeSimFilter == simLabel,
                            onClick = {
                                selectedSimLabel = if (activeSimFilter == simLabel) null else simLabel
                            },
                            label = {
                                Text(
                                    text = simLabel,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colorScheme.secondaryContainer,
                                selectedLabelColor = colorScheme.onSecondaryContainer
                            )
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = { onExportHistoryCsv(filteredHistory) },
                    enabled = filteredHistory.isNotEmpty()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = null,
                        tint = if (filteredHistory.isNotEmpty()) colorScheme.primary else colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.btn_export_csv),
                        color = if (filteredHistory.isNotEmpty()) colorScheme.primary else colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                TextButton(onClick = { showClearConfirm = true }) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.btn_clear_history),
                        color = colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        } else {
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (history.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = contentPadding.calculateBottomPadding()),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.empty_history_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.empty_history_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                    )
                }
            }
        } else if (filteredHistory.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = contentPadding.calculateBottomPadding()),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.empty_history_filtered_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.empty_history_filtered_body),
                        style = MaterialTheme.typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                    )
                    if (hasActiveFilters) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = {
                                searchQuery = ""
                                outcomeFilter = HistoryOutcomeFilter.ALL
                                selectedSimLabel = null
                            }
                        ) {
                            Text(
                                text = stringResource(R.string.btn_reset_filters),
                                color = colorScheme.primary,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 20.dp)
            ) {
                items(
                    items = filteredHistory,
                    key = { it.id },
                    contentType = { "call_log" }
                ) { entry ->
                    val isBlocked = entry.outcome != CallOutcome.ALLOWED
                    val accent = if (isBlocked) colorScheme.error else semantic.success
                    val badgeContainer = if (isBlocked) colorScheme.errorContainer else semantic.successContainer
                    val badgeContent = if (isBlocked) colorScheme.onErrorContainer else semantic.onSuccessContainer

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (isBlocked) Icons.Rounded.PhoneDisabled else Icons.Rounded.Call,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = entry.contactName ?: entry.phoneNumber,
                                            style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                            color = colorScheme.onSurface
                                        )
                                        if (entry.contactName != null) {
                                            Text(
                                                text = entry.phoneNumber,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = badgeContainer
                                ) {
                                    Text(
                                        text = entry.outcome.localizedLabel(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeContent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "${entry.simLabel} • ${entry.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colorScheme.onSurface
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${dateFormatter.format(Date(entry.timestampMs))} • ${entry.detectionMethod}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (entry.phoneNumber.any { it.isDigit() }) {
                                        TextButton(
                                            onClick = {
                                                onQuickAddRule(
                                                    entry.phoneNumber,
                                                    if (isBlocked) NumberRuleType.WHITELIST else NumberRuleType.BLACKLIST,
                                                    entry.subscriptionId
                                                )
                                            }
                                        ) {
                                            Text(
                                                text = stringResource(if (isBlocked) R.string.quick_allow else R.string.quick_block),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isBlocked) semantic.success else colorScheme.error
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { onRemoveEntry(entry.id) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Delete,
                                            contentDescription = stringResource(R.string.cd_delete_history_entry),
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = colorScheme.surfaceContainer,
            titleContentColor = colorScheme.onSurface,
            textContentColor = colorScheme.onSurfaceVariant,
            title = {
                Text(
                    text = stringResource(R.string.clear_history_dialog_title),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.clear_history_dialog_body, history.size),
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearHistory()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.error,
                        contentColor = colorScheme.onError
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.btn_delete_all))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                color = accent
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StatusPill(active: Boolean, label: String) {
    val semantic = AppTheme.semantic
    val containerColor = if (active) semantic.successContainer else semantic.warningContainer
    val contentColor = if (active) semantic.onSuccessContainer else semantic.onWarningContainer
    val dotColor by animateColorAsState(
        targetValue = if (active) semantic.success else semantic.warning,
        animationSpec = tween(180, easing = FastEaseOut),
        label = "statusDotColor"
    )

    Surface(
        shape = RoundedCornerShape(50),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = contentColor
            )
        }
    }
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    val colorScheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            content()
        }
    }
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    checkedTrackColor: Color,
    checkedThumbColor: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = checkedThumbColor,
                checkedTrackColor = checkedTrackColor
            )
        )
    }
}

@Composable
private fun AlertBanner(
    icon: ImageVector,
    containerColor: Color,
    contentColor: Color,
    actionContainerColor: Color,
    actionContentColor: Color,
    title: String,
    message: String,
    actionLabel: String?,
    onAction: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = contentColor.copy(alpha = 0.88f)
            )
            if (actionLabel != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = actionContainerColor,
                        contentColor = actionContentColor
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 44.dp)
                ) {
                    Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddNumberRuleDialog(
    sims: List<SimInfoUi>,
    initialNumber: String,
    initialType: NumberRuleType,
    initialSubId: Int?,
    onDismiss: () -> Unit,
    onConfirm: (rawNumber: String, label: String, type: NumberRuleType, subId: Int?) -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    var number by remember { mutableStateOf(initialNumber) }
    var label by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(initialType) }
    var selectedSubId by remember { mutableStateOf(initialSubId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
        titleContentColor = colorScheme.onSurface,
        textContentColor = colorScheme.onSurfaceVariant,
        title = {
            Text(
                text = stringResource(R.string.add_rule_title),
                style = MaterialTheme.typography.titleMedium,
                color = colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text(stringResource(R.string.add_rule_number_label)) },
                    placeholder = { Text(stringResource(R.string.add_rule_number_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text(stringResource(R.string.add_rule_tag_label)) },
                    placeholder = { Text(stringResource(R.string.add_rule_tag_placeholder)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = stringResource(R.string.add_rule_type_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberRuleType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.localizedLabel()) }
                        )
                    }
                }

                Text(
                    text = stringResource(R.string.add_rule_scope_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = colorScheme.onSurfaceVariant
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedSubId == null,
                        onClick = { selectedSubId = null },
                        label = { Text(stringResource(R.string.all_lines)) }
                    )
                    sims.forEach { sim ->
                        FilterChip(
                            selected = selectedSubId == sim.subscriptionId,
                            onClick = { selectedSubId = sim.subscriptionId },
                            label = { Text(sim.localizedTitle()) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(number, label, type, selectedSubId) },
                enabled = number.count { it.isDigit() } >= 3,
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(stringResource(R.string.btn_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.btn_cancel))
            }
        }
    )
}
