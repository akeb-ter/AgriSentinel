package com.agrisentinel.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.agrisentinel.mobile.network.AdvisorResponse
import com.agrisentinel.mobile.network.CropCatalogEntry
import com.agrisentinel.mobile.network.CropSpeciesItem
import com.agrisentinel.mobile.network.ProbeClient

@Composable
fun AdvisorScreen() {
    var crops by remember { mutableStateOf<List<CropCatalogEntry>>(emptyList()) }
    var selectedCrop by remember { mutableStateOf<CropCatalogEntry?>(null) }
    var selectedPest by remember { mutableStateOf<CropSpeciesItem?>(null) }
    var advisorData by remember { mutableStateOf<AdvisorResponse?>(null) }
    var isServingCached by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        try {
            val res = ProbeClient.api.getCropsCatalog()
            crops = res.crops
            ProbeClient.offlineCache.saveCropsCatalog(res)
            isServingCached = false
        } catch (_: Exception) {
            val cached = ProbeClient.offlineCache.loadCropsCatalog()
            if (cached != null) {
                crops = cached.crops
                isServingCached = true
            }
        }
        selectedCrop = crops.firstOrNull()
        selectedPest = selectedCrop?.pests?.firstOrNull()
    }

    LaunchedEffect(selectedCrop, selectedPest) {
        val c = selectedCrop?.key ?: return@LaunchedEffect
        val p = selectedPest?.key ?: return@LaunchedEffect
        try {
            val res = ProbeClient.api.getRecommendation(c, p)
            advisorData = res
            ProbeClient.offlineCache.saveRecommendation(c, p, res)
            isServingCached = false
        } catch (_: Exception) {
            val cached = ProbeClient.offlineCache.loadRecommendation(c, p)
            if (cached != null) {
                advisorData = cached
                isServingCached = true
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Multi-Crop Pesticide Advisor", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (isServingCached) {
                Surface(color = Color(0x33F59E0B), shape = RoundedCornerShape(8.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Default.CloudOff, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(14.dp))
                        Text("Offline Cache", color = Color(0xFFFBBF24), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (crops.isEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)), modifier = Modifier.fillMaxWidth()) {
                Text(
                    "Connect to the AgriSentinel Probe once to download and cache the 5-crop / 100-pest agronomic catalog.",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(14.dp)
                )
            }
            return
        }

        // Crop Selector
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(crops) { crop ->
                FilterChip(
                    selected = selectedCrop?.key == crop.key,
                    onClick = {
                        selectedCrop = crop
                        selectedPest = crop.pests.firstOrNull()
                    },
                    label = { Text(crop.name, fontSize = 12.sp) }
                )
            }
        }

        // Pest Species Selector (20 IP102 species per crop)
        selectedCrop?.let { crop ->
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(crop.pests) { pest ->
                    FilterChip(
                        selected = selectedPest?.key == pest.key,
                        onClick = { selectedPest = pest },
                        label = { Text(pest.common_name, fontSize = 11.sp) }
                    )
                }
            }
        }

        advisorData?.let { data ->
            val rec = data.recommendation
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    data.images?.let { imgs ->
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Reference Specimen", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                val refUrl = imgs.reference_url.ifBlank { imgs.svg_fallback_url }
                                AsyncImage(
                                    model = ProbeClient.resolveMediaUrl(refUrl),
                                    contentDescription = rec.detected_pest,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(150.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF0F172A))
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Latest Farm Capture", color = Color(0xFFF59E0B), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                if (imgs.latest_field_capture != null) {
                                    AsyncImage(
                                        model = ProbeClient.resolveMediaUrl(imgs.latest_field_capture.url),
                                        contentDescription = "Field Capture",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(8.dp))
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(150.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF0F172A)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("No farm capture yet", color = Color(0xFF64748B), fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        "${rec.detected_pest} (${rec.scientific_name ?: ""})",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )

                    rec.plant_health_details?.let { d ->
                        Surface(color = Color(0xFF0F172A), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Symptoms & Diagnostic Cues", color = Color(0xFF4ADE80), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text("Affected Part: ${d.affected_part ?: "-"}", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                                Text("Symptom: ${d.primary_symptom ?: "-"}", color = Color(0xFFCBD5E1), fontSize = 11.sp)
                                Text("Visual Cues: ${d.visual_cues ?: "-"}", color = Color(0xFF94A3B8), fontSize = 11.sp)
                            }
                        }
                    }

                    Text("Chemical Pesticide: ${rec.recommended_pesticide}", color = Color(0xFF4ADE80), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text("Application Rate & PHI: ${rec.dosage_instruction}", color = Color.White, fontSize = 12.sp)
                    Text("Organic / Biocontrol: ${rec.organic_alternative}", color = Color(0xFF34D399), fontSize = 12.sp)
                    Text("Safety & PPE: ${rec.safety_precautions}", color = Color(0xFFFCA5A5), fontSize = 11.sp)
                    rec.citation?.let {
                        Text("Source: $it", color = Color(0xFF64748B), fontSize = 10.sp, fontStyle = FontStyle.Italic)
                    }
                }
            }
        }
    }
}
