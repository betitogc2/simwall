package com.simguard.app.ui

import androidx.annotation.StringRes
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.simguard.app.R

private data class ChangelogRelease(
    val version: String,
    @StringRes val dateRes: Int,
    @StringRes val highlightResIds: List<Int>
)

private val SimWallChangelog = listOf(
    ChangelogRelease(
        version = "v1.4.0",
        dateRes = R.string.release_date_current,
        highlightResIds = listOf(R.string.cl_140_1, R.string.cl_140_2, R.string.cl_140_3)
    ),
    ChangelogRelease(
        version = "v1.3.2",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(R.string.cl_132_1)
    ),
    ChangelogRelease(
        version = "v1.3.1",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(R.string.cl_131_1)
    ),
    ChangelogRelease(
        version = "v1.3.0",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(R.string.cl_130_1)
    ),
    ChangelogRelease(
        version = "v1.2.1",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(R.string.cl_121_1, R.string.cl_121_2)
    ),
    ChangelogRelease(
        version = "v1.2.0",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(
            R.string.cl_120_1,
            R.string.cl_120_2,
            R.string.cl_120_3,
            R.string.cl_120_4
        )
    ),
    ChangelogRelease(
        version = "v1.1.2",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(R.string.cl_112_1, R.string.cl_112_2, R.string.cl_112_3)
    ),
    ChangelogRelease(
        version = "v1.1.1",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(R.string.cl_111_1, R.string.cl_111_2, R.string.cl_111_3)
    ),
    ChangelogRelease(
        version = "v1.1.0",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(R.string.cl_110_1, R.string.cl_110_2, R.string.cl_110_3)
    ),
    ChangelogRelease(
        version = "v1.0.1",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(R.string.cl_101_1)
    ),
    ChangelogRelease(
        version = "v1.0.0",
        dateRes = R.string.release_date_2026_12_26,
        highlightResIds = listOf(R.string.cl_100_1)
    )
)

const val SIMWALL_VERSION_LABEL = "v1.4.0"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutChangelogSheet(
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val colorScheme = MaterialTheme.colorScheme
    val releaseDate = stringResource(R.string.release_date_current)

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
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "$SIMWALL_VERSION_LABEL • $releaseDate",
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
                            text = stringResource(R.string.about_credits_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(R.string.credits_line),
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
                            text = stringResource(R.string.about_privacy_line),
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
                    text = stringResource(R.string.about_changelog_title),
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
                                text = stringResource(release.dateRes),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            release.highlightResIds.forEach { bulletRes ->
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
                                        text = stringResource(bulletRes),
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
