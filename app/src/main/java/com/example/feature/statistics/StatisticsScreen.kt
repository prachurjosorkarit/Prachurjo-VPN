package com.example.feature.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.database.VpnServerEntity
import com.example.core.database.VpnSessionEntity
import com.example.core.design.LiquidGlassCard
import com.example.core.design.TelemetryFormatters
import com.example.feature.StatisticsUiState
import com.example.ui.theme.AccentLavender
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.PrimaryPurple
import com.example.ui.theme.SecondaryPurple
import com.example.ui.theme.SuccessGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningAmber
import com.example.vpn.tunnel.TrafficTelemetrySample
import com.example.vpn.tunnel.VpnConnectionState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun StatisticsScreen(
    uiState: StatisticsUiState,
    connectionState: VpnConnectionState,
    selectedServer: VpnServerEntity?,
    publicIp: String?,
    onRunLeakTest: () -> Unit,
    bottomBarClearance: PaddingValues,
    modifier: Modifier = Modifier
) {
    val liveUp = uiState.telemetry.uploadBytesPerSec
    val liveDown = uiState.telemetry.downloadBytesPerSec
    val totalUp = uiState.totalHistoricalUploaded + uiState.telemetry.sessionUploadedBytes
    val totalDown = uiState.totalHistoricalDownloaded + uiState.telemetry.sessionDownloadedBytes
    val durationSec = (connectionState as? VpnConnectionState.Connected)?.durationSeconds ?: 0L

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 14.dp,
            bottom = bottomBarClearance.calculateBottomPadding() + 24.dp
        ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item(key = "stats_header") {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
            ) {
                Text(
                    text = "Network Statistics",
                    style = MaterialTheme.typography.headlineLarge,
                    color = Color.White
                )
                Text(
                    text = "Real WireGuard tunnel counters & DNS / IP leak diagnostics",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Live Speed & Lifetime Totals Grid
        item(key = "speed_totals_grid") {
            Row(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                LiquidGlassCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 22.dp,
                    accentColor = SecondaryPurple,
                    contentPadding = 16.dp
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = SecondaryPurple, modifier = Modifier.size(16.dp))
                            Text("UPLOAD", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Text(
                            text = TelemetryFormatters.formatSpeed(liveUp),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White
                        )
                        Text(
                            text = "Cumulative: ${TelemetryFormatters.formatBytes(totalUp)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = AccentLavender
                        )
                    }
                }

                LiquidGlassCard(
                    modifier = Modifier.weight(1f),
                    cornerRadius = 22.dp,
                    accentColor = SuccessGreen,
                    contentPadding = 16.dp
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(16.dp))
                            Text("DOWNLOAD", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                        }
                        Text(
                            text = TelemetryFormatters.formatSpeed(liveDown),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White
                        )
                        Text(
                            text = "Cumulative: ${TelemetryFormatters.formatBytes(totalDown)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = SuccessGreen
                        )
                    }
                }
            }
        }

        // Real-Time Throughput Chart (Canvas)
        item(key = "live_chart") {
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .testTag("statistics_throughput_chart"),
                cornerRadius = 22.dp,
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Live Tunnel Throughput",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ChartLegendDot(label = "Down", color = SuccessGreen)
                            ChartLegendDot(label = "Up", color = SecondaryPurple)
                        }
                    }

                    ThroughputWaveformCanvas(
                        samples = uiState.telemetry.recentSamples,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(145.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Duration: ${TelemetryFormatters.formatDuration(durationSec)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                        Text(
                            text = "IP: ${publicIp ?: "—"} • ${selectedServer?.city ?: "None"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AccentLavender
                        )
                    }
                }
            }
        }

        // Real DNS / IPv4 / IPv6 Leak Diagnostic Card
        item(key = "leak_test_card") {
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .testTag("leak_diagnostics_card"),
                cornerRadius = 22.dp,
                accentColor = PrimaryPurple,
                contentPadding = 16.dp
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Rounded.Security, contentDescription = null, tint = AccentLavender, modifier = Modifier.size(20.dp))
                            Text("DNS / IPv4 / IPv6 Leak Check", style = MaterialTheme.typography.titleMedium, color = Color.White)
                        }
                    }

                    val leak = uiState.leakCheckResult
                    if (leak != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.04f))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DiagnosticLine("Android VPN Transport", if (leak.isVpnTransportActive) "Active" else "Inactive", if (leak.isVpnTransportActive) SuccessGreen else WarningAmber)
                            DiagnosticLine("Public IPv4", leak.ipv4Address ?: "Not detected", Color.White)
                            DiagnosticLine("Public IPv6", leak.ipv6Address ?: "Not detected", Color.White)
                            DiagnosticLine(
                                "Active System DNS",
                                leak.activeDnsServers.ifEmpty { listOf("Unavailable") }.joinToString(", "),
                                AccentLavender
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = leak.diagnosticNote,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    } else {
                        Text(
                            text = "Run a live check to inspect your visible IPv4, IPv6, and active Android LinkProperties DNS resolvers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }

                    Button(
                        onClick = onRunLeakTest,
                        enabled = !uiState.isRunningLeakCheck,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryPurple),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("run_leak_test_button")
                    ) {
                        if (uiState.isRunningLeakCheck) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Inspecting Network…")
                        } else {
                            Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Run Live Leak Test")
                        }
                    }
                }
            }
        }

        // Session History Section
        item(key = "history_header") {
            Row(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = AccentLavender, modifier = Modifier.size(20.dp))
                Text(
                    text = "Session History (${uiState.sessions.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }
        }

        if (uiState.sessions.isEmpty()) {
            item(key = "history_empty") {
                LiquidGlassCard(
                    modifier = Modifier
                        .widthIn(max = 600.dp)
                        .fillMaxWidth()
                ) {
                    Text(
                        text = "No completed WireGuard sessions recorded yet. Real tunnel sessions are saved locally when you disconnect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            items(items = uiState.sessions, key = { it.id }) { session ->
                SessionHistoryItem(
                    session = session,
                    modifier = Modifier.widthIn(max = 600.dp)
                )
            }
        }
    }
}

@Composable
private fun ChartLegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun DiagnosticLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
            color = valueColor
        )
    }
}

@Composable
private fun ThroughputWaveformCanvas(
    samples: List<TrafficTelemetrySample>,
    modifier: Modifier = Modifier
) {
    if (samples.size < 2) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.03f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Connect a WireGuard tunnel to plot live traffic",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }
        return
    }

    val maxRate = remember(samples) {
        samples.maxOf { maxOf(it.uploadBytesPerSec, it.downloadBytesPerSec) }
            .coerceAtLeast(1024L)
            .toFloat()
    }

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.03f))
            .padding(vertical = 10.dp, horizontal = 6.dp)
    ) {
        val w = size.width
        val h = size.height

        // Subtle horizontal grid lines
        for (i in 1..3) {
            val y = h * (i / 4f)
            drawLine(
                color = Color.White.copy(alpha = 0.06f),
                start = Offset(0f, y),
                end = Offset(w, y),
                strokeWidth = 1f
            )
        }

        val stepX = w / (samples.size - 1).coerceAtLeast(1)

        val downPath = Path()
        val downFill = Path()
        val upPath = Path()

        samples.forEachIndexed { index, sample ->
            val x = index * stepX
            val yDown = h - (sample.downloadBytesPerSec / maxRate).coerceIn(0f, 1f) * (h * 0.88f)
            val yUp = h - (sample.uploadBytesPerSec / maxRate).coerceIn(0f, 1f) * (h * 0.88f)
            if (index == 0) {
                downPath.moveTo(x, yDown)
                downFill.moveTo(x, h)
                downFill.lineTo(x, yDown)
                upPath.moveTo(x, yUp)
            } else {
                downPath.lineTo(x, yDown)
                downFill.lineTo(x, yDown)
                upPath.lineTo(x, yUp)
            }
        }
        downFill.lineTo(w, h)
        downFill.close()

        drawPath(
            path = downFill,
            brush = Brush.verticalGradient(
                colors = listOf(SuccessGreen.copy(alpha = 0.28f), Color.Transparent)
            )
        )
        drawPath(
            path = downPath,
            color = SuccessGreen,
            style = Stroke(width = 2.4f * density, cap = StrokeCap.Round)
        )
        drawPath(
            path = upPath,
            color = SecondaryPurple,
            style = Stroke(width = 2.0f * density, cap = StrokeCap.Round)
        )
    }
}

@Composable
private fun SessionHistoryItem(
    session: VpnSessionEntity,
    modifier: Modifier = Modifier
) {
    val formattedDate = remember(session.startedAtMillis) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(session.startedAtMillis))
    }

    LiquidGlassCard(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 18.dp,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.weight(1f)) {
                Text(
                    text = "${session.flagEmoji} ${session.serverLabel}",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
                Text(
                    text = "$formattedDate • ${session.protocol} • ${TelemetryFormatters.formatDuration(session.durationSeconds)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "↑ ${TelemetryFormatters.formatBytes(session.bytesUploaded)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryPurple
                )
                Text(
                    text = "↓ ${TelemetryFormatters.formatBytes(session.bytesDownloaded)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SuccessGreen
                )
            }
        }
    }
}
