package com.simguard.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class ChangelogRelease(
    val version: String,
    val date: String,
    val highlights: List<String>
)

private val SimWallChangelog = listOf(
    ChangelogRelease(
        version = "v1.2.1",
        date = "26 dic 2026",
        highlights = listOf(
            "Lectura mejorada del número telefónico de cada SIM/eSIM con 3 fuentes de respaldo (SubscriptionManager, TelephonyManager y PhoneAccount) y solicitud automática de READ_PHONE_NUMBERS al actualizar.",
            "Etiquetas actualizadas a Multi-SIM en toda la app para soportar con claridad equipos con 2, 3 o más líneas activas (SIM físicas y eSIMs)."
        )
    ),
    ChangelogRelease(
        version = "v1.2.0",
        date = "26 dic 2026",
        highlights = listOf(
            "Exención automática de llamadas de emergencia (911/112 y devoluciones durante 60 min tras marcar a emergencias).",
            "Protección VoIP en Anti-buzón: detecta llamadas activas de WhatsApp, Teams o Meet vía AudioManager para no interrumpir tu audio.",
            "Permiso READ_PHONE_NUMBERS para mostrar el número telefónico de cada SIM/eSIM y mejorar la detección en Samsung.",
            "Nuevos switches opcionales: ocultar bloqueadas del registro de Teléfono, permitir números que tú marcaste (7 días) y permitir llamada repetida de urgencia (2 intentos en 5 min)."
        )
    ),
    ChangelogRelease(
        version = "v1.1.2",
        date = "26 dic 2026",
        highlights = listOf(
            "Receptor estático CallStateReceiver con persistencia en disco (patrón probado en SpamBlocker en Samsung One UI): el Anti-buzón funciona incluso si Android pausa servicios en Doze.",
            "Protección inteligente en llamada activa: si ya estás hablando, rechaza en lugar de contestar para no poner tu llamada en espera.",
            "Nuevo Simulador de reglas y diagnóstico en vivo para probar tus líneas y tu agenda real sin necesitar otro teléfono."
        )
    ),
    ChangelogRelease(
        version = "v1.1.1",
        date = "26 dic 2026",
        highlights = listOf(
            "Corrección crítica para teléfonos Samsung Dual-SIM/eSIM: se evitó que la SIM física (Slot 1) consumiera por error el bloqueo Anti-buzón de la eSIM (Slot 2).",
            "Detección mejorada de SIM mediante PhoneAccount, extras nativos de PHONE_STATE y ventana anti-colisión en callbacks Dual-SIM.",
            "Anti-buzón más confiable en VoLTE: espera confirmación de contestado (OFFHOOK) con reintento automático de colgado."
        )
    ),
    ChangelogRelease(
        version = "v1.1.0",
        date = "26 dic 2026",
        highlights = listOf(
            "Rediseño completo homologado con Shakely, con soporte automático para modo claro y oscuro según tu teléfono.",
            "Edge-to-Edge nativo sin doble padding en barra superior ni barra de navegación inferior.",
            "Nuevo apartado de historial de cambios, fecha y créditos.",
            "Optimización de rendimiento en listas e historial de llamadas y cifras tabulares alineadas."
        )
    ),
    ChangelogRelease(
        version = "v1.0.1",
        date = "26 dic 2026",
        highlights = listOf(
            "Alerta en vivo si Android mantiene restricciones de batería sobre SimWall, con acceso directo a ajustes de la app."
        )
    ),
    ChangelogRelease(
        version = "v1.0.0",
        date = "26 dic 2026",
        highlights = listOf(
            "Lanzamiento inicial de SimWall: reglas independientes para SIM física y eSIM, modo Anti-buzón, horarios por línea, listas blanca/negra e historial."
        )
    )
)

const val SIMWALL_VERSION_LABEL = "v1.2.1"
const val SIMWALL_RELEASE_DATE = "26 dic 2026"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutChangelogSheet(
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colorScheme.surfaceContainer,
        contentColor = colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // App identity header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "SimWall",
                            style = MaterialTheme.typography.headlineSmall,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "$SIMWALL_VERSION_LABEL • $SIMWALL_RELEASE_DATE",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Credits & Privacy card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Créditos",
                            style = MaterialTheme.typography.titleSmall,
                            color = colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Creada por betitogc2 • Desarrollada con IA",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface
                    )
                    HorizontalDivider(color = colorScheme.outlineVariant)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "100% local en tu dispositivo • Sin anuncios ni rastreo",
                            style = MaterialTheme.typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Changelog section
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Historial de cambios",
                    style = MaterialTheme.typography.titleMedium,
                    color = colorScheme.onSurface
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SimWallChangelog.forEachIndexed { index, release ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (index == 0) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh
                            ) {
                                Text(
                                    text = release.version,
                                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                                    color = if (index == 0) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                            Text(
                                text = release.date,
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            release.highlights.forEach { bullet ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "•",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.primary,
                                        modifier = Modifier.padding(end = 8.dp)
                                    )
                                    Text(
                                        text = bullet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }

                        if (index < SimWallChangelog.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 14.dp),
                                color = colorScheme.outlineVariant
                            )
                        }
                    }
                }
            }
        }
    }
}
