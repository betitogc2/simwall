package com.simguard.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simguard.app.domain.CallDecision
import com.simguard.app.domain.CallOutcome
import com.simguard.app.domain.SimInfoUi
import com.simguard.app.ui.theme.AppTheme

data class SimulatedCallResult(
    val simTitle: String,
    val displayNumber: String,
    val contactName: String?,
    val isInContacts: Boolean,
    val decision: CallDecision
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TestRulesDialog(
    sims: List<SimInfoUi>,
    hasCallScreeningRole: Boolean,
    hasRequiredPermissions: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    isMonitorRunning: Boolean,
    onSimulate: (sim: SimInfoUi, rawNumber: String, isPrivate: Boolean) -> SimulatedCallResult,
    onDismiss: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val semantic = AppTheme.semantic

    var selectedSimId by remember(sims) { mutableStateOf(sims.firstOrNull()?.subscriptionId) }
    var testNumber by remember { mutableStateOf("+52 55 9420 1333") }
    var isPrivate by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<SimulatedCallResult?>(null) }

    val selectedSim = sims.firstOrNull { it.subscriptionId == selectedSimId } ?: sims.firstOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colorScheme.surfaceContainer,
        titleContentColor = colorScheme.onSurface,
        textContentColor = colorScheme.onSurfaceVariant,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Science,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Simulador de reglas",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Prueba cómo responderá SimWall con tu agenda real y tus reglas actuales sin necesitar otro teléfono.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )

                // Live system readiness checklist
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Diagnóstico en vivo",
                            style = MaterialTheme.typography.labelLarge,
                            color = colorScheme.onSurface
                        )
                        DiagnosticRow("Rol de filtro de llamadas", hasCallScreeningRole)
                        DiagnosticRow("Permisos de teléfono y agenda", hasRequiredPermissions)
                        DiagnosticRow("Batería sin restricciones", isIgnoringBatteryOptimizations)
                        DiagnosticRow("Monitor Multi-SIM activo", isMonitorRunning)
                    }
                }

                if (sims.isNotEmpty()) {
                    Text(
                        text = "Línea que recibe la llamada",
                        style = MaterialTheme.typography.labelMedium,
                        color = colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        sims.forEach { sim ->
                            FilterChip(
                                selected = selectedSim?.subscriptionId == sim.subscriptionId,
                                onClick = {
                                    selectedSimId = sim.subscriptionId
                                    result = null
                                },
                                label = { Text(sim.formattedTitle) }
                            )
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = !isPrivate && testNumber == "+52 55 9420 1333",
                        onClick = {
                            isPrivate = false
                            testNumber = "+52 55 9420 1333"
                            result = null
                        },
                        label = { Text("Spam ejemplo") }
                    )
                    FilterChip(
                        selected = isPrivate,
                        onClick = {
                            isPrivate = !isPrivate
                            result = null
                        },
                        label = { Text("Número privado") }
                    )
                }

                if (!isPrivate) {
                    OutlinedTextField(
                        value = testNumber,
                        onValueChange = {
                            testNumber = it
                            result = null
                        },
                        label = { Text("Número a probar") },
                        placeholder = { Text("Escribe un contacto o número desconocido") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                result?.let { r ->
                    val isBlocked = r.decision.shouldBlock
                    val container = if (isBlocked) colorScheme.errorContainer else semantic.successContainer
                    val content = if (isBlocked) colorScheme.onErrorContainer else semantic.onSuccessContainer

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = container,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = if (isBlocked) Icons.Rounded.Block else Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = content,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = when (r.decision.outcome) {
                                        CallOutcome.ALLOWED -> "Llamada PERMITIDA"
                                        CallOutcome.BLOCKED_REJECT -> "Llamada BLOQUEADA (Rechazar)"
                                        CallOutcome.BLOCKED_ANTI_VOICEMAIL -> "Llamada BLOQUEADA (Anti-buzón)"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = content
                                )
                            }
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 4.dp),
                                color = content.copy(alpha = 0.2f)
                            )
                            Text(
                                text = "Línea: ${r.simTitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = content
                            )
                            Text(
                                text = if (r.isInContacts) {
                                    "Agenda: Encontrado (${r.contactName ?: "Contacto"})"
                                } else {
                                    "Agenda: No guardado en contactos"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = content
                            )
                            Text(
                                text = "Motivo: ${r.decision.reason}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = content
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedSim != null) {
                        result = onSimulate(selectedSim, testNumber, isPrivate)
                    }
                },
                enabled = selectedSim != null && (isPrivate || testNumber.isNotBlank()),
                colors = ButtonDefaults.buttonColors(
                    containerColor = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Simular")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun DiagnosticRow(label: String, ok: Boolean) {
    val colorScheme = MaterialTheme.colorScheme
    val semantic = AppTheme.semantic
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = if (ok) semantic.success else colorScheme.error,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (ok) "OK" else "Revisar",
                style = MaterialTheme.typography.labelSmall,
                color = if (ok) semantic.success else colorScheme.error
            )
        }
    }
}
