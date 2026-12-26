package com.simguard.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.PhoneDisabled
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.simguard.app.domain.BlockAction
import com.simguard.app.domain.CallLogEntry
import com.simguard.app.domain.CallOutcome
import com.simguard.app.domain.FilterMode
import com.simguard.app.domain.NumberRule
import com.simguard.app.domain.NumberRuleType
import com.simguard.app.domain.SimInfoUi
import com.simguard.app.domain.SimRule
import com.simguard.app.domain.SimSchedule
import com.simguard.app.ui.theme.AmberWarn
import com.simguard.app.ui.theme.BgDark
import com.simguard.app.ui.theme.CardDark
import com.simguard.app.ui.theme.CardVariant
import com.simguard.app.ui.theme.CoralBlock
import com.simguard.app.ui.theme.EmeraldOk
import com.simguard.app.ui.theme.SkyAccent
import com.simguard.app.ui.theme.TextHigh
import com.simguard.app.ui.theme.TextMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MainTab(val title: String) {
    LINES("Líneas"),
    LISTS("Listas"),
    HISTORY("Historial")
}

@Composable
fun SimGuardScreen(
    sims: List<SimInfoUi>,
    simRules: Map<Int, SimRule>,
    numberRules: List<NumberRule>,
    callHistory: List<CallLogEntry>,
    masterEnabled: Boolean,
    notifyOnBlocked: Boolean,
    dualSimFallbackEnabled: Boolean,
    isMonitorRunning: Boolean,
    hasCallScreeningRole: Boolean,
    hasRequiredPermissions: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestCallScreeningRole: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRefreshSims: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleNotifyOnBlocked: (Boolean) -> Unit,
    onToggleDualSimFallback: (Boolean) -> Unit,
    onUpdateSimRule: (SimRule) -> Unit,
    onAddNumberRule: (rawNumber: String, label: String, type: NumberRuleType, subId: Int?) -> Unit,
    onRemoveNumberRule: (String) -> Unit,
    onClearHistory: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var prefillNumber by remember { mutableStateOf("") }
    var prefillType by remember { mutableStateOf(NumberRuleType.WHITELIST) }
    var prefillSubId by remember { mutableStateOf<Int?>(null) }

    val tabs = MainTab.entries

    Scaffold(
        containerColor = BgDark,
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = {
                        prefillNumber = ""
                        prefillType = NumberRuleType.WHITELIST
                        prefillSubId = null
                        showAddRuleDialog = true
                    },
                    containerColor = SkyAccent,
                    contentColor = Color(0xFF031926)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Agregar número")
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = CardDark,
                tonalElevation = 0.dp,
                modifier = Modifier.navigationBarsPadding()
            ) {
                tabs.forEachIndexed { index, tab ->
                    val icon = when (tab) {
                        MainTab.LINES -> Icons.Rounded.SimCard
                        MainTab.LISTS -> Icons.AutoMirrored.Rounded.List
                        MainTab.HISTORY -> Icons.Rounded.History
                    }
                    NavigationBarItem(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        icon = { Icon(icon, contentDescription = tab.title) },
                        label = { Text(tab.title) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = SkyAccent,
                            selectedTextColor = SkyAccent,
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted,
                            indicatorColor = SkyAccent.copy(alpha = 0.16f)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(innerPadding)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "SimWall",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextHigh
                    )
                    Text(
                        text = "Filtro independiente por SIM física y eSIM",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                StatusPill(
                    active = masterEnabled && hasCallScreeningRole && hasRequiredPermissions && isIgnoringBatteryOptimizations,
                    label = if (masterEnabled && hasCallScreeningRole && hasRequiredPermissions && isIgnoringBatteryOptimizations) {
                        "Protegido"
                    } else {
                        "Configurar"
                    }
                )
            }

            when (selectedTab) {
                0 -> LinesTabContent(
                    sims = sims,
                    simRules = simRules,
                    masterEnabled = masterEnabled,
                    notifyOnBlocked = notifyOnBlocked,
                    dualSimFallbackEnabled = dualSimFallbackEnabled,
                    isMonitorRunning = isMonitorRunning,
                    hasCallScreeningRole = hasCallScreeningRole,
                    hasRequiredPermissions = hasRequiredPermissions,
                    isIgnoringBatteryOptimizations = isIgnoringBatteryOptimizations,
                    onRequestCallScreeningRole = onRequestCallScreeningRole,
                    onRequestPermissions = onRequestPermissions,
                    onOpenBatterySettings = onOpenBatterySettings,
                    onRefreshSims = onRefreshSims,
                    onToggleMaster = onToggleMaster,
                    onToggleNotifyOnBlocked = onToggleNotifyOnBlocked,
                    onToggleDualSimFallback = onToggleDualSimFallback,
                    onUpdateSimRule = onUpdateSimRule
                )

                1 -> ListsTabContent(
                    sims = sims,
                    rules = numberRules,
                    onDeleteRule = onRemoveNumberRule
                )

                2 -> HistoryTabContent(
                    history = callHistory,
                    onQuickAddRule = { number, type, subId ->
                        prefillNumber = number
                        prefillType = type
                        prefillSubId = subId
                        showAddRuleDialog = true
                    },
                    onClearHistory = onClearHistory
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
}

@Composable
private fun LinesTabContent(
    sims: List<SimInfoUi>,
    simRules: Map<Int, SimRule>,
    masterEnabled: Boolean,
    notifyOnBlocked: Boolean,
    dualSimFallbackEnabled: Boolean,
    isMonitorRunning: Boolean,
    hasCallScreeningRole: Boolean,
    hasRequiredPermissions: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    onRequestCallScreeningRole: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onRefreshSims: () -> Unit,
    onToggleMaster: (Boolean) -> Unit,
    onToggleNotifyOnBlocked: (Boolean) -> Unit,
    onToggleDualSimFallback: (Boolean) -> Unit,
    onUpdateSimRule: (SimRule) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Guided setup card if permissions or Call Screening Role are missing
        if (!hasCallScreeningRole || !hasRequiredPermissions) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = AmberWarn.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, AmberWarn.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = AmberWarn,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Completa la activación inicial",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextHigh
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Para filtrar llamadas por SIM/eSIM sin cambiar tu app de Teléfono, activa el rol de filtro de llamadas y concede los permisos de teléfono y contactos.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (!hasCallScreeningRole) {
                                Button(
                                    onClick = onRequestCallScreeningRole,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = AmberWarn,
                                        contentColor = Color(0xFF1A1200)
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Activar filtro", fontWeight = FontWeight.SemiBold)
                                }
                            }
                            if (!hasRequiredPermissions) {
                                OutlinedButton(
                                    onClick = onRequestPermissions,
                                    border = BorderStroke(1.dp, AmberWarn),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Dar permisos", color = AmberWarn)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Live alert banner if Android battery optimization is still restricting SimWall
        if (!isIgnoringBatteryOptimizations) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CoralBlock.copy(alpha = 0.12f)),
                    border = BorderStroke(1.dp, CoralBlock.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.BatteryAlert,
                                contentDescription = null,
                                tint = CoralBlock,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Protección de batería pendiente",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = TextHigh
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Android puede cerrar el Monitor Dual-SIM en segundo plano. Toca el botón y elige Batería → Sin restricciones para que SimWall proteja tus líneas siempre.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onOpenBatterySettings,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = CoralBlock,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Quitar restricción de batería", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        // Global controls card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.dp, CardVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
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
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = null,
                                tint = if (masterEnabled) EmeraldOk else TextMuted,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "Protección general",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextHigh
                                )
                                Text(
                                    text = if (masterEnabled) "Filtrando según las reglas de cada SIM" else "Pausado temporalmente",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                        }
                        Switch(
                            checked = masterEnabled,
                            onCheckedChange = onToggleMaster,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = EmeraldOk
                            )
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = CardVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Monitor Dual-SIM en segundo plano",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = TextHigh
                            )
                            Text(
                                text = if (isMonitorRunning) {
                                    "Activo • Detecta SIM física y eSIM incluso si el sistema oculta el slot"
                                } else {
                                    "Recomendado en Dual-SIM y necesario para modo Anti-buzón"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Switch(
                            checked = dualSimFallbackEnabled,
                            onCheckedChange = onToggleDualSimFallback,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = SkyAccent
                            )
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp),
                        color = CardVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Notificar llamadas bloqueadas",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Medium,
                                color = TextHigh
                            )
                            Text(
                                text = "Muestra un aviso discreto indicando qué línea bloqueó",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        }
                        Switch(
                            checked = notifyOnBlocked,
                            onCheckedChange = onToggleNotifyOnBlocked,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = SkyAccent
                            )
                        )
                    }
                }
            }
        }

        // Section header for detected SIMs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Tus líneas detectadas (${sims.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = TextHigh
                )
                TextButton(onClick = onRefreshSims) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Actualizar SIMs",
                        modifier = Modifier.size(16.dp),
                        tint = SkyAccent
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Actualizar", color = SkyAccent)
                }
            }
        }

        if (sims.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    border = BorderStroke(1.dp, CardVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SimCard,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No se detectaron tarjetas SIM activas",
                            style = MaterialTheme.typography.titleSmall,
                            color = TextHigh
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Concede el permiso de Teléfono y toca Actualizar para configurar tu SIM física y tu eSIM por separado.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(sims, key = { it.subscriptionId }) { sim ->
                val rule = simRules[sim.subscriptionId] ?: SimRule.smartDefault(sim)
                SimLineCard(
                    sim = sim,
                    rule = rule,
                    onRuleChange = onUpdateSimRule
                )
            }
        }

        // Carrier voicemail tip
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.dp, CardVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Tip sobre el buzón de voz",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = SkyAccent
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Con \"Rechazar / colgar\" la llamada se corta sin sonar; si tu operador desvía al buzón al colgar, activa \"Anti-buzón\" (contesta y cuelga al instante) o desactiva el desvío por ocupado marcando ##67# desde tu línea personal.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
            }
        }

        // Credits footer
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "SimWall v1.0.1",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Creada por betitogc2 • Desarrollada con IA",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SimLineCard(
    sim: SimInfoUi,
    rule: SimRule,
    onRuleChange: (SimRule) -> Unit
) {
    val badgeColor = if (sim.isEmbedded) SkyAccent else EmeraldOk

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sim.displayName.ifBlank { sim.carrierName.ifBlank { "Línea ${sim.slotIndex + 1}" } },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TextHigh
                    )
                    val subtitleParts = buildList {
                        if (sim.carrierName.isNotBlank()) add(sim.carrierName)
                        add("Slot ${sim.slotIndex + 1}")
                        if (!sim.phoneNumber.isNullOrBlank()) add(sim.phoneNumber)
                    }
                    Text(
                        text = subtitleParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeColor.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.6f))
                ) {
                    Text(
                        text = sim.typeBadge,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Filter Mode chips
            Text(
                text = "Modo de filtrado",
                style = MaterialTheme.typography.labelLarge,
                color = TextHigh,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterMode.entries.forEach { mode ->
                    val selected = rule.mode == mode
                    val chipColor = when (mode) {
                        FilterMode.ALLOW_ALL -> SkyAccent
                        FilterMode.CONTACTS_ONLY -> EmeraldOk
                        FilterMode.BLOCK_ALL -> CoralBlock
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onRuleChange(rule.copy(mode = mode)) },
                        label = { Text(mode.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = chipColor.copy(alpha = 0.2f),
                            selectedLabelColor = chipColor,
                            containerColor = CardVariant,
                            labelColor = TextMuted
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = Color.Transparent,
                            selectedBorderColor = chipColor
                        )
                    )
                }
            }
            Text(
                text = rule.mode.shortDescription,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = CardVariant
            )

            // Private/hidden numbers toggle per SIM
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bloquear números privados/ocultos",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = TextHigh
                    )
                    Text(
                        text = if (rule.blockPrivateNumbers) "Ocultos bloqueados en esta línea" else "Ocultos permitidos en esta línea",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                }
                Switch(
                    checked = rule.blockPrivateNumbers,
                    onCheckedChange = { onRuleChange(rule.copy(blockPrivateNumbers = it)) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = CoralBlock
                    )
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = CardVariant
            )

            // Block Action selector
            Text(
                text = "Acción al bloquear",
                style = MaterialTheme.typography.labelLarge,
                color = TextHigh,
                fontWeight = FontWeight.SemiBold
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
                        label = { Text(action.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = CoralBlock.copy(alpha = 0.2f),
                            selectedLabelColor = CoralBlock,
                            containerColor = CardVariant,
                            labelColor = TextMuted
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = Color.Transparent,
                            selectedBorderColor = CoralBlock
                        )
                    )
                }
            }
            Text(
                text = rule.blockAction.description,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 12.dp),
                color = CardVariant
            )

            // Schedule section per SIM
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
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = if (rule.schedule.enabled) AmberWarn else TextMuted,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "Horario activo",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = TextHigh
                        )
                        Text(
                            text = if (rule.schedule.enabled) {
                                "Fuera de horario cambia a: ${rule.schedule.outsideScheduleMode.label}"
                            } else {
                                "Ej. bloquear tu eSIM de trabajo fuera de horario laboral"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
                Switch(
                    checked = rule.schedule.enabled,
                    onCheckedChange = { enabled ->
                        onRuleChange(rule.copy(schedule = rule.schedule.copy(enabled = enabled)))
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = AmberWarn
                    )
                )
            }

            AnimatedVisibility(visible = rule.schedule.enabled) {
                ScheduleEditor(
                    schedule = rule.schedule,
                    onChange = { updated -> onRuleChange(rule.copy(schedule = updated)) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleEditor(
    schedule: SimSchedule,
    onChange: (SimSchedule) -> Unit
) {
    val dayLabels = listOf(1 to "L", 2 to "M", 3 to "X", 4 to "J", 5 to "V", 6 to "S", 7 to "D")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(BgDark)
            .padding(12.dp)
    ) {
        Text(
            text = "Días en horario normal:",
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted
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
                        selectedContainerColor = AmberWarn.copy(alpha = 0.25f),
                        selectedLabelColor = AmberWarn,
                        containerColor = CardVariant,
                        labelColor = TextMuted
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = active,
                        borderColor = Color.Transparent,
                        selectedBorderColor = AmberWarn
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
                label = "Inicio",
                hour = schedule.startHour,
                onHourChange = { onChange(schedule.copy(startHour = it)) }
            )
            HourStepper(
                label = "Fin",
                hour = schedule.endHour,
                onHourChange = { onChange(schedule.copy(endHour = it)) }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Modo fuera de horario:",
            style = MaterialTheme.typography.labelMedium,
            color = TextMuted
        )
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(FilterMode.CONTACTS_ONLY, FilterMode.BLOCK_ALL).forEach { mode ->
                val selected = schedule.outsideScheduleMode == mode
                FilterChip(
                    selected = selected,
                    onClick = { onChange(schedule.copy(outsideScheduleMode = mode)) },
                    label = { Text(mode.label) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = CoralBlock.copy(alpha = 0.2f),
                        selectedLabelColor = CoralBlock,
                        containerColor = CardVariant,
                        labelColor = TextMuted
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
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onHourChange((hour + 23) % 24) }) {
                Text("-", color = AmberWarn, fontWeight = FontWeight.Bold)
            }
            Text(
                text = "%02d:00".format(hour),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = TextHigh
            )
            TextButton(onClick = { onHourChange((hour + 1) % 24) }) {
                Text("+", color = AmberWarn, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun ListsTabContent(
    sims: List<SimInfoUi>,
    rules: List<NumberRule>,
    onDeleteRule: (String) -> Unit
) {
    var filterType by remember { mutableStateOf<NumberRuleType?>(null) }
    val filtered = remember(rules, filterType) {
        if (filterType == null) rules else rules.filter { it.type == filterType }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = filterType == null,
                onClick = { filterType = null },
                label = { Text("Todas (${rules.size})") }
            )
            FilterChip(
                selected = filterType == NumberRuleType.WHITELIST,
                onClick = { filterType = NumberRuleType.WHITELIST },
                label = { Text("Blanca") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = EmeraldOk.copy(alpha = 0.2f),
                    selectedLabelColor = EmeraldOk
                )
            )
            FilterChip(
                selected = filterType == NumberRuleType.BLACKLIST,
                onClick = { filterType = NumberRuleType.BLACKLIST },
                label = { Text("Negra") },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = CoralBlock.copy(alpha = 0.2f),
                    selectedLabelColor = CoralBlock
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.Security,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Sin números en la lista",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextHigh
                    )
                    Text(
                        text = "Toca + para permitir o bloquear un número específico en una o ambas SIMs.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 84.dp)
            ) {
                items(filtered, key = { it.id }) { rule ->
                    val color = if (rule.type == NumberRuleType.WHITELIST) EmeraldOk else CoralBlock
                    val scopeLabel = if (rule.subscriptionId == null) {
                        "Todas las líneas"
                    } else {
                        sims.firstOrNull { it.subscriptionId == rule.subscriptionId }?.formattedTitle
                            ?: "SIM #${rule.subscriptionId}"
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CardDark),
                        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (rule.type == NumberRuleType.WHITELIST) {
                                    Icons.Rounded.CheckCircle
                                } else {
                                    Icons.Rounded.Block
                                },
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rule.rawNumber,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = TextHigh
                                )
                                val subtitle = buildList {
                                    if (rule.label.isNotBlank()) add(rule.label)
                                    add(rule.type.label)
                                    add(scopeLabel)
                                }.joinToString(" • ")
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextMuted
                                )
                            }
                            IconButton(onClick = { onDeleteRule(rule.id) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Delete,
                                    contentDescription = "Eliminar",
                                    tint = TextMuted
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTabContent(
    history: List<CallLogEntry>,
    onQuickAddRule: (number: String, type: NumberRuleType, subId: Int?) -> Unit,
    onClearHistory: () -> Unit
) {
    val blockedCount = remember(history) { history.count { it.outcome != CallOutcome.ALLOWED } }
    val allowedCount = remember(history) { history.count { it.outcome == CallOutcome.ALLOWED } }
    val dateFormatter = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.forLanguageTag("es-MX")) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SummaryStatCard(
                label = "Bloqueadas",
                count = blockedCount,
                accent = CoralBlock,
                modifier = Modifier.weight(1f)
            )
            SummaryStatCard(
                label = "Permitidas",
                count = allowedCount,
                accent = EmeraldOk,
                modifier = Modifier.weight(1f)
            )
        }

        if (history.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onClearHistory) {
                    Text("Limpiar historial", color = TextMuted)
                }
            }
        } else {
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (history.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Aún no hay llamadas registradas",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextHigh
                    )
                    Text(
                        text = "Aquí verás cada llamada filtrada, si entró por tu SIM física o tu eSIM, y el motivo exacto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(history, key = { it.id }) { entry ->
                    val isBlocked = entry.outcome != CallOutcome.ALLOWED
                    val accent = if (isBlocked) CoralBlock else EmeraldOk

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CardDark),
                        border = BorderStroke(1.dp, CardVariant),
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
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = TextHigh
                                        )
                                        if (entry.contactName != null) {
                                            Text(
                                                text = entry.phoneNumber,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = TextMuted
                                            )
                                        }
                                    }
                                }

                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = accent.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = entry.outcome.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                text = "${entry.simLabel} • ${entry.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextHigh.copy(alpha = 0.88f)
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${dateFormatter.format(Date(entry.timestampMs))} • ${entry.detectionMethod}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextMuted
                                )

                                if (entry.phoneNumber != "Número privado" && entry.phoneNumber != "Desconocido") {
                                    Row {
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
                                                text = if (isBlocked) "+ Permitir" else "+ Bloquear",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isBlocked) EmeraldOk else CoralBlock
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
    }
}

@Composable
private fun SummaryStatCard(
    label: String,
    count: Int,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun StatusPill(active: Boolean, label: String) {
    val dot = if (active) EmeraldOk else AmberWarn
    Surface(
        shape = RoundedCornerShape(50),
        color = CardDark,
        border = BorderStroke(1.dp, dot.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = TextHigh
            )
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
    var number by remember { mutableStateOf(initialNumber) }
    var label by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(initialType) }
    var selectedSubId by remember { mutableStateOf(initialSubId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardDark,
        title = {
            Text(
                text = "Agregar excepción",
                color = TextHigh,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = number,
                    onValueChange = { number = it },
                    label = { Text("Número telefónico") },
                    placeholder = { Text("Ej. 55 1234 5678 o +52...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Etiqueta (opcional)") },
                    placeholder = { Text("Ej. Paquetería, Cliente, Spam") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Tipo de regla",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberRuleType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }

                Text(
                    text = "Aplica a:",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextMuted
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = selectedSubId == null,
                        onClick = { selectedSubId = null },
                        label = { Text("Todas las líneas") }
                    )
                    sims.forEach { sim ->
                        FilterChip(
                            selected = selectedSubId == sim.subscriptionId,
                            onClick = { selectedSubId = sim.subscriptionId },
                            label = { Text(sim.formattedTitle) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(number, label, type, selectedSubId) },
                enabled = number.count { it.isDigit() } >= 3,
                colors = ButtonDefaults.buttonColors(containerColor = SkyAccent, contentColor = Color(0xFF031926))
            ) {
                Text("Guardar", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar", color = TextMuted)
            }
        }
    )
}
