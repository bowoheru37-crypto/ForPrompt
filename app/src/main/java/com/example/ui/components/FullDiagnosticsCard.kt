package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Troubleshoot
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.diagnostics.DiagCheckResult
import com.example.core.diagnostics.DiagReport
import com.example.core.diagnostics.DiagStatus

/**
 * Single-button comprehensive on-device APK diagnostics card.
 * Executes 22 real checks across device, memory, storage, Room v3/migrations, Keystore vault,
 * SSRF/DNS/HTTP guards, ZIP/JSON IO, compiler/interpreters, audio codec, Firestore parity & WebView.
 */
@Composable
fun FullDiagnosticsCard(
    isRunning: Boolean,
    progressCompleted: Int,
    progressTotal: Int,
    progressLabel: String,
    report: DiagReport?,
    onRunDiagnostics: () -> Unit,
    onCopyReport: (String) -> Unit,
    onExportReport: () -> Unit,
    modifier: Modifier = Modifier
) {
    var filterMode by remember { mutableIntStateOf(0) } // 0=All, 1=Issues, 2=Passed
    var expandedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showAllDetails by remember { mutableStateOf(false) }

    val borderTint = when {
        report == null -> MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
        report.overallStatus == DiagStatus.FAIL -> MaterialTheme.colorScheme.error.copy(alpha = 0.75f)
        report.overallStatus == DiagStatus.WARN -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)
        else -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.7f)
    }

    ForgeCard(modifier = modifier, borderColor = borderTint) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Troubleshoot,
                    contentDescription = "On-Device Diagnostics",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Column {
                    Text("Self-Check & Device Diagnostics", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "22 real checks: hardware, Room v1→v3, Vault, SSRF/DNS, ZIP, WASM, Python/Lua & audio",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (report != null && !isRunning) {
                val (badgeIcon, badgeColor) = when (report.overallStatus) {
                    DiagStatus.PASS -> Icons.Rounded.VerifiedUser to MaterialTheme.colorScheme.tertiary
                    DiagStatus.WARN -> Icons.Rounded.WarningAmber to MaterialTheme.colorScheme.secondary
                    else -> Icons.Rounded.ErrorOutline to MaterialTheme.colorScheme.error
                }
                StatusPill(
                    icon = badgeIcon,
                    label = "${report.passCount}/${report.checks.size}",
                    tint = badgeColor
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // ONE-TAP comprehensive button
        Button(
            onClick = onRunDiagnostics,
            enabled = !isRunning,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("run_full_diagnostics_button")
        ) {
            Icon(Icons.Rounded.Troubleshoot, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isRunning) "Running Checks ($progressCompleted/$progressTotal)…"
                else if (report == null) "Run Full Device Diagnostics"
                else "Re-Run Full Diagnostics",
                maxLines = 1
            )
        }

        AnimatedVisibility(visible = isRunning) {
            Column(modifier = Modifier.padding(top = 8.dp)) {
                val progress = if (progressTotal > 0) progressCompleted.toFloat() / progressTotal else 0f
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = progressLabel.ifBlank { "Initializing diagnostics…" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        AnimatedVisibility(visible = report != null && !isRunning) {
            report?.let { r ->
                Column(modifier = Modifier.padding(top = 10.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StatusPill(Icons.Rounded.CheckCircle, "${r.passCount} PASS", MaterialTheme.colorScheme.tertiary)
                        if (r.warnCount > 0) {
                            StatusPill(Icons.Rounded.WarningAmber, "${r.warnCount} WARN", MaterialTheme.colorScheme.secondary)
                        }
                        if (r.failCount > 0) {
                            StatusPill(Icons.Rounded.ErrorOutline, "${r.failCount} FAIL", MaterialTheme.colorScheme.error)
                        }
                        if (r.skipCount > 0) {
                            StatusPill(Icons.Rounded.SkipNext, "${r.skipCount} SKIP", MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${r.deviceSummary} · ${r.totalDurationMs} ms · Zero secrets in report",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onCopyReport(r.toMarkdownReport()) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("copy_diagnostics_report_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Report")
                        }
                        OutlinedButton(
                            onClick = onExportReport,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("export_diagnostics_report_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export .md")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val issuesCount = r.warnCount + r.failCount
                        FilterChip(
                            selected = filterMode == 0,
                            onClick = { filterMode = 0 },
                            label = { Text("All (${r.checks.size})") }
                        )
                        FilterChip(
                            selected = filterMode == 1,
                            onClick = { filterMode = 1 },
                            label = { Text("Issues ($issuesCount)") }
                        )
                        FilterChip(
                            selected = filterMode == 2,
                            onClick = { filterMode = 2 },
                            label = { Text("Passed (${r.passCount})") }
                        )
                        FilterChip(
                            selected = showAllDetails,
                            onClick = { showAllDetails = !showAllDetails },
                            label = { Text(if (showAllDetails) "Collapse All" else "Expand All") }
                        )
                    }

                    val filtered = remember(r, filterMode) {
                        when (filterMode) {
                            1 -> r.checks.filter { it.status == DiagStatus.WARN || it.status == DiagStatus.FAIL }
                            2 -> r.checks.filter { it.status == DiagStatus.PASS }
                            else -> r.checks.sortedBy {
                                when (it.status) {
                                    DiagStatus.FAIL -> 0
                                    DiagStatus.WARN -> 1
                                    DiagStatus.SKIP -> 2
                                    DiagStatus.PASS -> 3
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    if (filtered.isEmpty()) {
                        Text(
                            text = if (filterMode == 1) "All checks passed with zero issues." else "No checks in this filter.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    } else {
                        filtered.forEachIndexed { idx, check ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            }
                            val expanded = showAllDetails || check.id in expandedIds ||
                                check.status == DiagStatus.FAIL || check.status == DiagStatus.WARN
                            DiagCheckRow(
                                check = check,
                                expanded = expanded,
                                onToggle = {
                                    expandedIds = if (check.id in expandedIds) expandedIds - check.id else expandedIds + check.id
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagCheckRow(
    check: DiagCheckResult,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val (icon, tint) = when (check.status) {
        DiagStatus.PASS -> Icons.Rounded.CheckCircle to MaterialTheme.colorScheme.tertiary
        DiagStatus.WARN -> Icons.Rounded.WarningAmber to MaterialTheme.colorScheme.secondary
        DiagStatus.FAIL -> Icons.Rounded.ErrorOutline to MaterialTheme.colorScheme.error
        DiagStatus.SKIP -> Icons.Rounded.SkipNext to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(icon, contentDescription = check.status.name, tint = tint, modifier = Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = check.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${check.category.label} · ${check.durationMs} ms",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(modifier = Modifier.padding(start = 26.dp, top = 4.dp)) {
                Text(
                    text = check.detail,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!check.remediation.isNullOrBlank() && (check.status == DiagStatus.WARN || check.status == DiagStatus.FAIL)) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Tip: ${check.remediation}",
                        style = MaterialTheme.typography.labelSmall,
                        color = tint
                    )
                }
            }
        }
    }
}
