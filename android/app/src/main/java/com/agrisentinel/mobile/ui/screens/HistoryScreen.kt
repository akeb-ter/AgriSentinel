package com.agrisentinel.mobile.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.agrisentinel.mobile.network.*
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen() {
    val scope = rememberCoroutineScope()
    var records by remember { mutableStateOf<List<DetectionRecord>>(emptyList()) }
    var currentPage by remember { mutableIntStateOf(1) }
    var totalPages by remember { mutableIntStateOf(1) }
    var searchQuery by remember { mutableStateOf("") }
    var cropFilter by remember { mutableStateOf("all") }
    var severityFilter by remember { mutableStateOf("all") }

    var selectedIds by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var inspectedRecord by remember { mutableStateOf<DetectionRecord?>(null) }

    var showClearDialog by remember { mutableStateOf(false) }
    var clearPassword by remember { mutableStateOf("") }
    var clearError by remember { mutableStateOf<String?>(null) }

    fun loadHistory(targetPage: Int = currentPage) {
        scope.launch {
            try {
                val res = ProbeClient.api.getDetections(
                    page = targetPage,
                    pageSize = 20,
                    cropType = cropFilter.takeIf { it != "all" },
                    infestationLevel = severityFilter.takeIf { it != "all" },
                    search = searchQuery.trim().takeIf { it.isNotEmpty() }
                )
                records = res.detections
                currentPage = res.pagination.page
                totalPages = res.pagination.total_pages
                selectedIds = emptySet()
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(cropFilter, severityFilter) {
        loadHistory(1)
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Inspection History", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (selectedIds.isNotEmpty()) {
                    FilledTonalButton(onClick = {
                        scope.launch {
                            try {
                                ProbeClient.api.batchDeleteDetections(BatchDeleteRequest(selectedIds.toList()))
                                loadHistory(currentPage)
                            } catch (_: Exception) {}
                        }
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = null, tint = Color(0xFFFCA5A5), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Delete (${selectedIds.size})", fontSize = 11.sp)
                    }
                }
                OutlinedButton(onClick = { showClearDialog = true }) {
                    Icon(Icons.Default.DeleteForever, contentDescription = null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", color = Color(0xFFEF4444), fontSize = 11.sp)
                }
            }
        }

        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("Search pest or plot...") },
            trailingIcon = {
                IconButton(onClick = { loadHistory(1) }) {
                    Icon(Icons.Default.Search, contentDescription = "Search")
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("all" to "All Crops", "rice" to "Rice", "corn" to "Corn", "wheat" to "Wheat", "citrus" to "Citrus", "mango" to "Mango")) { (k, label) ->
                FilterChip(
                    selected = cropFilter == k,
                    onClick = { cropFilter = k },
                    label = { Text(label, fontSize = 10.sp) }
                )
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("all" to "All Severity", "Severe" to "Severe", "High" to "High", "Moderate" to "Moderate", "Low" to "Low", "None" to "None")) { (k, label) ->
                FilterChip(
                    selected = severityFilter == k,
                    onClick = { severityFilter = k },
                    label = { Text(label, fontSize = 10.sp) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(records, key = { it.id }) { rec ->
                val isSelected = selectedIds.contains(rec.id)
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { inspectedRecord = rec }
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { checked ->
                                selectedIds = if (checked) selectedIds + rec.id else selectedIds - rec.id
                            }
                        )
                        AsyncImage(
                            model = ProbeClient.resolveMediaUrl(rec.image_path),
                            contentDescription = "Full",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(6.dp))
                        )
                        if (!rec.crop_image_path.isNullOrEmpty()) {
                            AsyncImage(
                                model = ProbeClient.resolveMediaUrl(rec.crop_image_path),
                                contentDescription = "ROI Crop",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .border(1.5.dp, Color(0xFF22C55E), RoundedCornerShape(6.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.detected_pest, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                "${rec.crop_type.uppercase()} • ${rec.infestation_level} • ${(rec.confidence * 100).toInt()}%",
                                color = Color(0xFF4ADE80),
                                fontSize = 11.sp
                            )
                            Text(rec.plant_health_status, color = Color(0xFF94A3B8), fontSize = 11.sp)
                            Text(rec.timestamp.take(19).replace("T", " "), color = Color(0xFF64748B), fontSize = 10.sp)
                        }
                    }
                }
            }
        }

        // Pagination Bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = { if (currentPage > 1) loadHistory(currentPage - 1) },
                enabled = currentPage > 1
            ) { Text("Prev", fontSize = 12.sp) }

            Text("Page $currentPage / $totalPages", color = Color(0xFF94A3B8), fontSize = 12.sp)

            OutlinedButton(
                onClick = { if (currentPage < totalPages) loadHistory(currentPage + 1) },
                enabled = currentPage < totalPages
            ) { Text("Next", fontSize = 12.sp) }
        }
    }

    inspectedRecord?.let { rec ->
        AlertDialog(
            onDismissRequest = { inspectedRecord = null },
            title = { Text("${rec.detected_pest} (${rec.crop_type.uppercase()})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AsyncImage(
                        model = ProbeClient.resolveMediaUrl(rec.image_path),
                        contentDescription = "Full Frame",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(8.dp))
                    )
                    if (!rec.crop_image_path.isNullOrEmpty()) {
                        AsyncImage(
                            model = ProbeClient.resolveMediaUrl(rec.crop_image_path),
                            contentDescription = "Pest Macro ROI",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(8.dp))
                        )
                    }
                    Text("Health: ${rec.plant_health_status}", fontSize = 12.sp)
                    Text("Treatment: ${rec.recommended_pesticide}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Text("Organic: ${rec.organic_alternative}", fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { inspectedRecord = null }) { Text("Close") }
            }
        )
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false; clearError = null },
            title = { Text("Confirm History Wipe") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Enter your account password to permanently wipe all inspection records and snapshots:")
                    OutlinedTextField(
                        value = clearPassword,
                        onValueChange = { clearPassword = it },
                        label = { Text("Account Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    if (clearError != null) {
                        Text(clearError!!, color = Color(0xFFEF4444), fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        try {
                            val res = ProbeClient.api.clearDetections(ClearHistoryRequest(password = clearPassword))
                            if (res.isSuccessful) {
                                showClearDialog = false
                                clearPassword = ""
                                clearError = null
                                loadHistory(1)
                            } else {
                                clearError = "Incorrect password. Authorization required."
                            }
                        } catch (e: Exception) {
                            clearError = "Error: ${e.localizedMessage}"
                        }
                    }
                }) { Text("Verify & Wipe") }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            }
        )
    }
}
