package com.rootdesktop.controller.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mouse
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rootdesktop.controller.desktop.DesktopDpiPreset

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    state: DashboardUiState,
    onRetryRoot: () -> Unit,
    onToggleDesktop: (Boolean) -> Unit,
    onSelectPreset: (DesktopDpiPreset) -> Unit,
    onOpenCastSettings: () -> Unit,
    onEnableExternalFlags: () -> Unit,
    onSelectDisplay: (Int) -> Unit,
    onMoveTopTask: () -> Unit,
    onShowPresentation: () -> Unit,
    onToggleTrackpad: (Boolean) -> Unit,
    onEmergencyRestore: () -> Unit,
    onClearLogs: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.bannerMessage) {
        state.bannerMessage?.let {
            snackbarHostState.showSnackbar(it)
            onDismissBanner()
        }
    }

    Scaffold(
        containerColor = Color(0xFF0B1120),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Root Desktop Controller",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                },
                actions = {
                    IconButton(onClick = onRetryRoot) {
                        Icon(
                            Icons.Default.Refresh,
                            contentDescription = "Re-check root",
                            tint = Color(0xFF94A3B8)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFF0F172A))
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { Spacer(Modifier.height(4.dp)) }

            item {
                SectionCard(title = "Root Access Status", icon = Icons.Default.Security) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    if (state.rootStatus.isRooted) Color(0xFF22C55E)
                                    else Color(0xFFEF4444)
                                )
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (state.rootStatus.isRooted) {
                                    "Root Granted (${state.rootStatus.providerName})"
                                } else {
                                    "Root Not Available"
                                },
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = state.rootStatus.errorMessage
                                    ?: "Binary: ${state.rootStatus.suBinaryPath ?: "su"} • UID 0",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                        if (!state.rootStatus.isRooted) {
                            OutlinedButton(onClick = onRetryRoot) {
                                Text("Retry")
                            }
                        }
                    }
                }
            }

            item {
                SectionCard(
                    title = "On-Device Desktop Mode",
                    icon = Icons.Default.DesktopWindows
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (state.desktopState.isEnabled) "Desktop Mode Active"
                                else "Standard Phone Mode",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Size: ${state.desktopState.currentSize} • Density: ${state.desktopState.currentDensity}",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp
                            )
                        }
                        Switch(
                            checked = state.desktopState.isEnabled,
                            enabled = state.rootStatus.isRooted && !state.isBusy,
                            onCheckedChange = onToggleDesktop
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    Text("DPI Scaling Preset", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DesktopDpiPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = state.desktopState.selectedPreset == preset,
                                onClick = { onSelectPreset(preset) },
                                label = { Text(preset.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            item {
                SectionCard(title = "TV Cast & External Displays", icon = Icons.Default.Cast) {
                    val externalDisplays = state.displays.filter { !it.isBuiltIn }
                    if (externalDisplays.isEmpty()) {
                        Text(
                            "No external HDMI/USB-C or wireless display detected.",
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp
                        )
                    } else {
                        externalDisplays.forEach { d ->
                            val selected = d.displayId == state.selectedDisplayId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (selected) Color(0xFF1E3A8A) else Color(0xFF0F172A)
                                    )
                                    .clickable { onSelectDisplay(d.displayId) }
                                    .padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${d.name} (ID ${d.displayId})",
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        "${d.width}x${d.height} @ ${d.refreshRate.toInt()}Hz",
                                        color = Color(0xFF94A3B8),
                                        fontSize = 12.sp
                                    )
                                }
                                if (selected) {
                                    Text("Selected", color = Color(0xFF38BDF8), fontSize = 12.sp)
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = onOpenCastSettings) {
                            Text("Wireless Cast")
                        }
                        OutlinedButton(
                            onClick = onEnableExternalFlags,
                            enabled = state.rootStatus.isRooted
                        ) {
                            Text("Enable Ext. Desktop")
                        }
                        Button(
                            onClick = onMoveTopTask,
                            enabled = state.rootStatus.isRooted && state.selectedDisplayId != null
                        ) {
                            Text("Move Top App")
                        }
                        OutlinedButton(
                            onClick = onShowPresentation,
                            enabled = state.selectedDisplayId != null
                        ) {
                            Text("Desktop Canvas")
                        }
                    }
                }
            }

            item {
                SectionCard(title = "Keyboard & Mouse Support", icon = Icons.Default.Mouse) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Keyboard,
                            contentDescription = null,
                            tint = if (state.inputState.hasPhysicalKeyboard) Color(0xFF22C55E)
                            else Color(0xFF64748B),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.inputState.hasPhysicalKeyboard) {
                                "Keyboards: ${state.inputState.connectedKeyboards.joinToString()}"
                            } else {
                                "No physical keyboard connected"
                            },
                            color = Color(0xFFE2E8F0),
                            fontSize = 13.sp
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.Mouse,
                            contentDescription = null,
                            tint = if (state.inputState.hasPhysicalMouse) Color(0xFF22C55E)
                            else Color(0xFF64748B),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (state.inputState.hasPhysicalMouse) {
                                "Mice: ${state.inputState.connectedMice.joinToString()}"
                            } else {
                                "No physical mouse connected"
                            },
                            color = Color(0xFFE2E8F0),
                            fontSize = 13.sp
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Last Input: ${state.inputState.lastEventSummary}",
                        color = Color(0xFF38BDF8),
                        fontSize = 12.sp,
                        fontFamily = FontFamily.Monospace
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "On-Screen Virtual Trackpad Overlay",
                            color = Color.White,
                            modifier = Modifier.weight(1f),
                            fontSize = 13.sp
                        )
                        Switch(
                            checked = state.inputState.trackpadOverlayRunning,
                            onCheckedChange = onToggleTrackpad
                        )
                    }
                }
            }

            item {
                SectionCard(title = "Safety & State Recovery", icon = Icons.Default.Restore) {
                    Text(
                        text = if (state.hasSafetySnapshot) {
                            "Stock display snapshot saved safely on disk."
                        } else {
                            "Snapshot will be captured automatically before any system change."
                        },
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onEmergencyRestore,
                        enabled = state.rootStatus.isRooted && !state.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Restore Default Phone Mode", fontWeight = FontWeight.Bold)
                    }
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Terminal,
                                contentDescription = null,
                                tint = Color(0xFF38BDF8),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Live Root Command Log",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onClearLogs) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            items(state.logs) { entry ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF0F172A))
                        .padding(10.dp)
                ) {
                    Text(
                        text = "[${entry.timestamp}] $ ${entry.command}",
                        color = Color(0xFF38BDF8),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "exit=${entry.exitCode} (${entry.durationMs}ms)${if (entry.timedOut) " [TIMEOUT]" else ""}",
                        color = if (entry.exitCode == 0) Color(0xFF22C55E) else Color(0xFFF87171),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                    if (entry.stdout.isNotBlank()) {
                        Text(
                            text = entry.stdout.take(240),
                            color = Color(0xFFCBD5E1),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                    if (entry.stderr.isNotBlank()) {
                        Text(
                            text = entry.stderr.take(240),
                            color = Color(0xFFFCA5A5),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = Color(0xFF38BDF8),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = title,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}
