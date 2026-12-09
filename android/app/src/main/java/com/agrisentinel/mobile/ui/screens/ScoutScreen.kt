package com.agrisentinel.mobile.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.agrisentinel.mobile.network.*
import com.agrisentinel.mobile.ui.components.CameraXViewfinder
import com.agrisentinel.mobile.ui.components.MjpegStreamView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import kotlin.math.roundToInt

private val VISION_MODEL_PROFILES = listOf(
    "comprehensive_102" to "Comprehensive 102 Pests",
    "tropical_27_pests" to "Tropical Field Scout (27)",
    "fast_scout_3pests" to "Fast Scout (Aphids/Flies)",
    "cereal_diagnostic" to "Close-up Cereal (Predator)",
    "species_encyclopedia" to "Wild Encyclopedia (2,037)"
)

private val SENSITIVITY_OPTIONS = listOf(
    0.15f to "High (15%)",
    0.25f to "Standard (25%)",
    0.40f to "Strict (40%)"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoutScreen(onLogout: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var telemetry by remember { mutableStateOf(TelemetryData()) }
    var isProbeOnline by remember { mutableStateOf(true) }
    var isPhoneMode by remember { mutableStateOf(false) }
    var useLiveCameraX by remember { mutableStateOf(false) }

    var selectedCrop by remember { mutableStateOf("auto") }
    var selectedProfile by remember { mutableStateOf("comprehensive_102") }
    var confThreshold by remember { mutableFloatStateOf(0.25f) }
    var profileMenuExpanded by remember { mutableStateOf(false) }

    // Staged photo preview before manual analysis (mirrors mobile.html workflow)
    var stagedPhotoFile by remember { mutableStateOf<File?>(null) }
    var fullSnapUrl by remember { mutableStateOf<String?>(null) }
    var cropSnapUrl by remember { mutableStateOf<String?>(null) }
    var recommendations by remember { mutableStateOf<List<RecommendationItem>>(emptyList()) }
    var selectedRecIndex by remember { mutableIntStateOf(0) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var zoomSliderValue by remember { mutableFloatStateOf(1.0f) }

    // 3-second heartbeat (/api/ping) + telemetry sync (/api/status), matching mobile.html
    LaunchedEffect(Unit) {
        while (true) {
            try {
                val pingRes = ProbeClient.api.ping()
                isProbeOnline = pingRes.isSuccessful
                if (pingRes.isSuccessful) {
                    pingRes.body()?.active_crop?.let { remoteCrop ->
                        if (remoteCrop.isNotBlank()) selectedCrop = remoteCrop
                    }
                    val statusRes = ProbeClient.api.getStatus()
                    telemetry = statusRes.telemetry
                    statusRes.telemetry.ptz?.zoom?.let { zoomSliderValue = it }
                    if (recommendations.isEmpty() && !statusRes.telemetry.recommendations.isNullOrEmpty()) {
                        recommendations = statusRes.telemetry.recommendations
                    }
                }
            } catch (_: Exception) {
                isProbeOnline = false
            }
            delay(3000)
        }
    }

    fun analyzeStagedFile(file: File) {
        scope.launch {
            isAnalyzing = true
            errorMessage = null
            try {
                val reqFile = file.asRequestBody("image/jpeg".toMediaTypeOrNull())
                val body = MultipartBody.Part.createFormData("file", file.name, reqFile)
                val res = ProbeClient.api.uploadImageForDetection(
                    file = body,
                    cropType = selectedCrop.toRequestBody(),
                    confThreshold = confThreshold.toString().toRequestBody(),
                    modelProfile = selectedProfile.toRequestBody(),
                    source = "phone_camera".toRequestBody()
                )
                fullSnapUrl = ProbeClient.resolveMediaUrl(res.image_url ?: res.record?.image_path)
                cropSnapUrl = ProbeClient.resolveMediaUrl(res.crop_image_url ?: res.record?.crop_image_path)
                val parsedRecs = res.recommendations?.takeIf { it.isNotEmpty() }
                    ?: res.record?.recommendations?.takeIf { it.isNotEmpty() }
                    ?: listOfNotNull(res.recommendation)
                recommendations = parsedRecs
                selectedRecIndex = 0
            } catch (e: Exception) {
                errorMessage = "Analysis failed: ${e.localizedMessage ?: "Check connection"}"
            } finally {
                isAnalyzing = false
            }
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val tempFile = File(context.cacheDir, "upload_${System.currentTimeMillis()}.jpg")
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            }
            stagedPhotoFile = tempFile
            useLiveCameraX = false
            errorMessage = null
        }
    }

    var tempPhotoFile by remember { mutableStateOf<File?>(null) }
    val nativeCameraLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success: Boolean ->
        if (success && tempPhotoFile != null) {
            stagedPhotoFile = tempPhotoFile
            useLiveCameraX = false
            errorMessage = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("AgriSentinel Scout", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(
                    "${telemetry.camera_model} • ${telemetry.crop_name}",
                    color = if (isProbeOnline) Color(0xFF4ADE80) else Color(0xFFF59E0B),
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = onLogout) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Logout", tint = Color(0xFF94A3B8))
            }
        }

        // Disconnected Banner (from mobile.html)
        if (!isProbeOnline) {
            Surface(
                color = Color(0xCCDC2626),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.WifiOff, contentDescription = null, tint = Color.White)
                    Column {
                        Text(
                            "DISCONNECTED FROM RASPBERRY PI",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Text(
                            "Cannot reach ${ProbeClient.getBaseUrl()}. Verify Wi-Fi or AgriSentinel AP (10.42.0.1).",
                            color = Color(0xFFFEE2E2),
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }

        // Mode Switcher: Probe Stream vs Phone Camera
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF131B2E), RoundedCornerShape(12.dp))
                .padding(4.dp)
        ) {
            Button(
                onClick = { isPhoneMode = false },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (!isPhoneMode) Color(0xFF16A34A) else Color.Transparent
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("Probe Camera + PTZ", fontSize = 12.sp, color = Color.White)
            }
            Button(
                onClick = { isPhoneMode = true },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isPhoneMode) Color(0xFF16A34A) else Color.Transparent
                ),
                modifier = Modifier.weight(1f)
            ) {
                Text("Phone Camera / Upload", fontSize = 12.sp, color = Color.White)
            }
        }

        // Crop Quick Chips
        val crops = listOf(
            "auto" to "Auto-Detect",
            "rice" to "Rice",
            "corn" to "Corn",
            "wheat" to "Wheat",
            "citrus" to "Citrus",
            "mango" to "Mango"
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(crops) { (key, label) ->
                FilterChip(
                    selected = selectedCrop == key,
                    onClick = {
                        selectedCrop = key
                        scope.launch {
                            try { ProbeClient.api.selectCrop(CropSelectRequest(key)) } catch (_: Exception) {}
                        }
                    },
                    label = { Text(label, fontSize = 11.sp) }
                )
            }
        }

        // Vision Model Profile + Detection Sensitivity Selectors (matching mobile.html)
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(
                    expanded = profileMenuExpanded,
                    onExpandedChange = { profileMenuExpanded = !profileMenuExpanded }
                ) {
                    val activeLabel = VISION_MODEL_PROFILES.find { it.first == selectedProfile }?.second
                        ?: selectedProfile
                    OutlinedTextField(
                        value = activeLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("AI Vision Model") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = profileMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth(),
                        textStyle = LocalTextStyle.current.copy(fontSize = 13.sp)
                    )
                    ExposedDropdownMenu(
                        expanded = profileMenuExpanded,
                        onDismissRequest = { profileMenuExpanded = false }
                    ) {
                        VISION_MODEL_PROFILES.forEach { (id, label) ->
                            DropdownMenuItem(
                                text = { Text(label, fontSize = 13.sp) },
                                onClick = {
                                    selectedProfile = id
                                    profileMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Sensitivity:", color = Color(0xFF94A3B8), fontSize = 11.sp)
                    SENSITIVITY_OPTIONS.forEach { (value, label) ->
                        FilterChip(
                            selected = confThreshold == value,
                            onClick = { confThreshold = value },
                            label = { Text(label, fontSize = 10.sp) }
                        )
                    }
                }
            }
        }

        if (!isPhoneMode) {
            // ── PROBE STREAM & FEELWORLD 4K10X PTZ MODE ──
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0xFF334155), RoundedCornerShape(14.dp))
            ) {
                MjpegStreamView(
                    streamUrl = "${ProbeClient.getBaseUrl()}/video_feed",
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    color = Color(0xAA0F172A),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                ) {
                    Text(
                        text = "Pan: ${telemetry.ptz?.pan ?: 0f}° · Tilt: ${telemetry.ptz?.tilt ?: 0f}° · ${telemetry.ptz?.zoom_display ?: "1.0x"}",
                        color = Color.White,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // Probe Action Buttons
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        scope.launch {
                            isAnalyzing = true
                            errorMessage = null
                            try {
                                val res = ProbeClient.api.triggerProbeAnalyze()
                                res.record?.let { rec ->
                                    fullSnapUrl = ProbeClient.resolveMediaUrl(rec.image_path)
                                    cropSnapUrl = ProbeClient.resolveMediaUrl(rec.crop_image_path)
                                    recommendations = rec.recommendations ?: emptyList()
                                    selectedRecIndex = 0
                                }
                            } catch (e: Exception) {
                                errorMessage = "Inspect failed: ${e.localizedMessage}"
                            } finally {
                                isAnalyzing = false
                            }
                        }
                    },
                    enabled = !isAnalyzing && isProbeOnline,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Camera, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isAnalyzing) "Analyzing..." else "Capture & Inspect", fontSize = 12.sp)
                }

                OutlinedButton(
                    onClick = {
                        scope.launch {
                            try {
                                ProbeClient.api.toggleLiveAi(LiveAiToggleRequest(!telemetry.live_ai_enabled))
                            } catch (_: Exception) {}
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        if (telemetry.live_ai_enabled) "Live AI: ON" else "Live AI: OFF (30 FPS)",
                        fontSize = 12.sp,
                        color = if (telemetry.live_ai_enabled) Color(0xFF4ADE80) else Color(0xFF94A3B8)
                    )
                }
            }

            // FEELWORLD 4K10X PTZ Control Card
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("FEELWORLD 4K10X PTZ", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        val patrolActive = (telemetry.ptz?.patrol_mode ?: "off") != "off"
                        AssistChip(
                            onClick = {
                                scope.launch {
                                    val nextPatrol = if (patrolActive) "off" else "preset_sweep"
                                    try { ProbeClient.api.patrolPtz(PtzPatrolRequest(patrol_mode = nextPatrol)) } catch (_: Exception) {}
                                }
                            },
                            label = {
                                Text(if (patrolActive) "Patrol: ON" else "Patrol: OFF", fontSize = 10.sp)
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val move: (String) -> Unit = { action ->
                            scope.launch {
                                try { ProbeClient.api.movePtz(PtzMoveRequest(action)) } catch (_: Exception) {}
                            }
                        }
                        OutlinedButton(onClick = { move("pan_left") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("◀", fontSize = 12.sp) }
                        OutlinedButton(onClick = { move("tilt_up") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("▲", fontSize = 12.sp) }
                        Button(onClick = { move("home") }, modifier = Modifier.weight(1.2f), contentPadding = PaddingValues(4.dp)) { Text("HOME", fontSize = 10.sp) }
                        OutlinedButton(onClick = { move("tilt_down") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("▼", fontSize = 12.sp) }
                        OutlinedButton(onClick = { move("pan_right") }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("▶", fontSize = 12.sp) }
                    }

                    // Optical Zoom 1.0x - 10.0x Slider + Step Buttons
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Zoom ${(zoomSliderValue * 10).roundToInt() / 10.0}x", color = Color(0xFF4ADE80), fontSize = 11.sp)
                        Slider(
                            value = zoomSliderValue,
                            onValueChange = { zoomSliderValue = it },
                            onValueChangeFinished = {
                                scope.launch {
                                    try { ProbeClient.api.movePtz(PtzMoveRequest("set", zoom = zoomSliderValue)) } catch (_: Exception) {}
                                }
                            },
                            valueRange = 1.0f..10.0f,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf(1 to "P1 Center", 2 to "P2 Left", 3 to "P3 Right", 4 to "P4 Upper")) { (id, name) ->
                            AssistChip(
                                onClick = {
                                    scope.launch {
                                        try { ProbeClient.api.presetPtz(PtzPresetRequest("recall", id)) } catch (_: Exception) {}
                                    }
                                },
                                label = { Text(name, fontSize = 10.sp) }
                            )
                        }
                    }
                }
            }
        } else {
            // ── PHONE CAMERA & GALLERY UPLOAD MODE ──
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Phone Field Scouting (Instant AI Diagnosis)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)

                    if (useLiveCameraX) {
                        CameraXViewfinder(
                            onPhotoCaptured = { file ->
                                stagedPhotoFile = file
                                useLiveCameraX = false
                                errorMessage = null
                            },
                            onError = { msg ->
                                errorMessage = msg
                                useLiveCameraX = false
                            }
                        )
                    } else if (stagedPhotoFile != null) {
                        AsyncImage(
                            model = stagedPhotoFile,
                            contentDescription = "Staged Photo Preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF090D16))
                        )
                    } else {
                        Text(
                            "Use the live CameraX viewfinder, native camera shutter, or pick an image from storage.",
                            color = Color(0xFF94A3B8),
                            fontSize = 12.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = { useLiveCameraX = !useLiveCameraX },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (useLiveCameraX) "Close Live" else "CameraX", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                val file = File(context.cacheDir, "snap_${System.currentTimeMillis()}.jpg")
                                tempPhotoFile = file
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
                                nativeCameraLauncher.launch(uri)
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Native Cam", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = { galleryLauncher.launch("image/*") },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Gallery", fontSize = 11.sp)
                        }
                    }

                    if (stagedPhotoFile != null) {
                        Button(
                            onClick = { stagedPhotoFile?.let { analyzeStagedFile(it) } },
                            enabled = !isAnalyzing && isProbeOnline,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (isAnalyzing) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(8.dp))
                                Text("Analyzing Photo with AI...", fontSize = 12.sp)
                            } else {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Analyze Photo with AI", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        if (errorMessage != null) {
            Text(errorMessage!!, color = Color(0xFFFCA5A5), fontSize = 12.sp)
        }

        // ── DUAL SNAPSHOT PREVIEW (Uncropped Full + Cropped Pest ROI) ──
        if (!fullSnapUrl.isNullOrEmpty() || !cropSnapUrl.isNullOrEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Captured Dual Inspection Snapshots", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("1. Uncropped Full Scene", color = Color(0xFF94A3B8), fontSize = 10.sp)
                            AsyncImage(
                                model = fullSnapUrl,
                                contentDescription = "Full Snapshot",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("2. Cropped Pest ROI Macro", color = Color(0xFF4ADE80), fontSize = 10.sp)
                            AsyncImage(
                                model = cropSnapUrl,
                                contentDescription = "Cropped Pest ROI",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(130.dp).clip(RoundedCornerShape(8.dp))
                            )
                        }
                    }
                }
            }
        }

        // ── MULTI-PEST RECOMMENDATIONS CARD ──
        if (recommendations.isNotEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B2E)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Agronomic & Pesticide Recommendations", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)

                    if (recommendations.size > 1) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(recommendations.indices.toList()) { idx ->
                                val r = recommendations[idx]
                                FilterChip(
                                    selected = selectedRecIndex == idx,
                                    onClick = { selectedRecIndex = idx },
                                    label = { Text("${r.detected_pest} ×${r.pest_count_for_species ?: 1}", fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    val activeRec = recommendations.getOrElse(selectedRecIndex) { recommendations.first() }
                    val isBeneficial = activeRec.is_beneficial || activeRec.status == "BENEFICIAL_PRESENT"

                    Text(
                        "${activeRec.detected_pest} (${activeRec.scientific_name ?: ""})",
                        color = if (isBeneficial) Color(0xFF34D399) else Color(0xFF4ADE80),
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        "Plant Health: ${activeRec.plant_health_status} • Severity: ${activeRec.infestation_level} • ${(activeRec.confidence * 100).toInt()}%",
                        color = Color(0xFFE2E8F0),
                        fontSize = 12.sp
                    )

                    HorizontalDivider(color = Color(0xFF1E293B))
                    Text(
                        if (isBeneficial) "Beneficial Guard: ${activeRec.recommended_pesticide}" else "Chemical Control: ${activeRec.recommended_pesticide}",
                        color = if (isBeneficial) Color(0xFF34D399) else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (activeRec.dosage_instruction.isNotBlank()) {
                        Text("Dosage & PHI: ${activeRec.dosage_instruction}", color = Color(0xFFCBD5E1), fontSize = 12.sp)
                    }
                    Text("Organic / Biocontrol: ${activeRec.organic_alternative}", color = Color(0xFF34D399), fontSize = 12.sp)
                    Text("Safety & PPE: ${activeRec.safety_precautions}", color = Color(0xFFFCA5A5), fontSize = 11.sp)

                    activeRec.plant_health_details?.let { d ->
                        if (!d.primary_symptom.isNullOrBlank() || !d.visual_cues.isNullOrBlank()) {
                            Surface(color = Color(0xFF0F172A), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text("Symptoms & Diagnostic Cues", color = Color(0xFF4ADE80), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    Text("${d.affected_part ?: ""} — ${d.primary_symptom ?: ""}", color = Color(0xFFE2E8F0), fontSize = 11.sp)
                                    if (!d.visual_cues.isNullOrBlank()) {
                                        Text(d.visual_cues, color = Color(0xFF94A3B8), fontSize = 10.sp)
                                    }
                                }
                            }
                        }
                    }

                    activeRec.citation?.let {
                        Text("Source: $it", color = Color(0xFF64748B), fontSize = 10.sp)
                    }
                }
            }
        }
    }
}
