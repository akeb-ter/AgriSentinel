package com.agrisentinel.mobile.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agrisentinel.mobile.network.*
import kotlinx.coroutines.launch

@Composable
fun AnalyticsAndSettingsScreen(onLogout: () -> Unit) {
    val scope = rememberCoroutineScope()
    var stats by remember { mutableStateOf(FarmStatsData()) }
    var devStatus by remember { mutableStateOf<DevStatusResponse?>(null) }

    var wifiSsid by remember { mutableStateOf("") }
    var wifiPass by remember { mutableStateOf("") }
    var netFeedback by remember { mutableStateOf<String?>(null) }

    fun refreshAll() {
        scope.launch {
            try {
                val res = ProbeClient.api.getStats()
                stats = res.stats
                ProbeClient.offlineCache.saveStats(res.stats)
            } catch (_: Exception) {
                ProbeClient.offlineCache.loadStats()?.let { stats = it }
            }
            try {
                devStatus = ProbeClient.api.getDevStatus()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(Unit) { refreshAll() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Farm Analytics (Live SQLite DB)", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            KpiCard("Total Inspections", stats.total_inspections.toString(), Color(0xFF38BDF8), Modifier.weight(1f))
            KpiCard("Severe Alerts", stats.severe_alerts.toString(), Color(0xFFEF4444), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            KpiCard("Harmful Pests", stats.harmful_pest_count.toString(), Color(0xFFF59E0B), Modifier.weight(1f))
            KpiCard("Beneficial / Clean", (stats.beneficial_count + stats.pest_free_count).toString(), Color(0xFF22C55E), Modifier.weight(1f))
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Top Detected Pests", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (stats.top_pests.isEmpty()) {
                    Text("No pest detections logged yet.", color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
                stats.top_pests.forEach { p ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(p.detected_pest, color = Color(0xFFE2E8F0), fontSize = 12.sp)
                            Text("${p.count} (${p.percentage}%)", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        LinearProgressIndicator(
                            progress = { (p.percentage / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp),
                            color = Color(0xFF22C55E),
                            trackColor = Color(0xFF1E293B)
                        )
                    }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)), modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Inspections by Crop & Severity", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                stats.crop_distribution.forEach { c ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(c.crop_type.uppercase(), color = Color(0xFFE2E8F0), fontSize = 12.sp)
                        Text("${c.count} (${c.percentage}%)", color = Color(0xFF38BDF8), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (stats.severity_breakdown.isNotEmpty()) {
                    HorizontalDivider(color = Color(0xFF1E293B))
                    stats.severity_breakdown.forEach { s ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(s.level, color = Color(0xFFCBD5E1), fontSize = 12.sp)
                            Text("${s.count} (${s.percentage}%)", color = Color(0xFFFBBF24), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // ── PROBE WI-FI & AP HOTSPOT CONTROLS ──
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Probe Network & Hotspot AP", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(
                    "Mode: ${devStatus?.network?.mode ?: "Unknown"} • Conn: ${devStatus?.network?.connection ?: "--"} • IP: ${devStatus?.network?.ip_address ?: "--"}",
                    color = Color(0xFF4ADE80),
                    fontSize = 12.sp
                )

                OutlinedTextField(
                    value = wifiSsid,
                    onValueChange = { wifiSsid = it },
                    label = { Text("Target Wi-Fi SSID") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = wifiPass,
                    onValueChange = { wifiPass = it },
                    label = { Text("Wi-Fi Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        scope.launch {
                            try {
                                val res = ProbeClient.api.connectWifi(WifiConnectRequest(wifiSsid.trim(), wifiPass.ifBlank { null }))
                                netFeedback = res.message ?: res.status
                                refreshAll()
                            } catch (e: Exception) {
                                netFeedback = "Wi-Fi error: ${e.localizedMessage}"
                            }
                        }
                    },
                    enabled = wifiSsid.isNotBlank(),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Connect Pi to Wi-Fi") }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                try {
                                    val res = ProbeClient.api.manageHotspot(HotspotActionRequest("enable", channel = 6))
                                    netFeedback = res.message ?: "Hotspot enabled"
                                } catch (e: Exception) {
                                    netFeedback = "Hotspot error: ${e.localizedMessage}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Enable AP", fontSize = 11.sp) }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                try {
                                    val res = ProbeClient.api.manageHotspot(HotspotActionRequest("disable"))
                                    netFeedback = res.message ?: "Hotspot disabled"
                                    refreshAll()
                                } catch (e: Exception) {
                                    netFeedback = "Error: ${e.localizedMessage}"
                                }
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Wi-Fi Client", fontSize = 11.sp) }
                }

                if (netFeedback != null) {
                    Text(netFeedback!!, color = Color(0xFF93C5FD), fontSize = 11.sp)
                }

                HorizontalDivider(color = Color(0xFF1E293B))
                OutlinedButton(
                    onClick = onLogout,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Sign Out", color = Color(0xFFFCA5A5))
                }
            }
        }
    }
}

@Composable
fun KpiCard(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)), modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, color = Color(0xFF94A3B8), fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Text(value, color = color, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
}
