package com.agrisentinel.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.WifiFind
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agrisentinel.mobile.network.AuthResult
import com.agrisentinel.mobile.network.ProbeClient
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    onLoginSuccess: () -> Unit,
    onEnterOfflineAdvisor: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hostInput by remember { mutableStateOf(ProbeClient.getBaseUrl()) }
    var isRegisterMode by remember { mutableStateOf(false) }

    var account by remember { mutableStateOf(ProbeClient.cookieJar.getLastAccount()) }
    var password by remember { mutableStateOf("") }

    // Registration fields matching POST /register in edge/web_app.py
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var middleName by remember { mutableStateOf("") }
    var userType by remember { mutableStateOf("Farmer") }
    var affiliation by remember { mutableStateOf("Field Operations") }

    var statusMsg by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }

    val canBrowseOffline = remember {
        ProbeClient.cookieJar.hasCachedAccount() && ProbeClient.offlineCache.hasCachedAdvisorData()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090D16))
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Default.Eco,
            contentDescription = null,
            tint = Color(0xFF22C55E),
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(8.dp))
        Text("AgriSentinel Mobile", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Smart Crop Probe & AI Pest Scout", color = Color(0xFF94A3B8), fontSize = 13.sp)
        Spacer(Modifier.height(20.dp))

        // Probe Host Configuration + Auto-Discovery
        OutlinedTextField(
            value = hostInput,
            onValueChange = { hostInput = it },
            label = { Text("Probe Address (mDNS, AP 10.42.0.1, or IP)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = {
                scope.launch {
                    statusIsError = false
                    statusMsg = "Scanning network (mDNS + AP 10.42.0.1)..."
                    val found = ProbeClient.autoDiscoverProbe(context)
                    if (found != null) {
                        hostInput = found
                        statusIsError = false
                        statusMsg = "Probe online at $found"
                    } else {
                        statusIsError = true
                        statusMsg = "Probe not found. Check Wi-Fi or AgriSentinel AP (10.42.0.1)."
                    }
                }
            }) {
                Icon(Icons.Default.WifiFind, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto-Discover", fontSize = 12.sp)
            }

            TextButton(onClick = {
                hostInput = ProbeClient.HOTSPOT_AP_URL
                ProbeClient.setBaseUrl(context, ProbeClient.HOTSPOT_AP_URL)
                statusIsError = false
                statusMsg = "Target set to Hotspot AP (${ProbeClient.HOTSPOT_AP_URL})"
            }) {
                Text("Use AP 10.42.0.1", fontSize = 12.sp, color = Color(0xFF4ADE80))
            }
        }

        Spacer(Modifier.height(8.dp))

        if (isRegisterMode) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = firstName,
                    onValueChange = { firstName = it },
                    label = { Text("First Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = lastName,
                    onValueChange = { lastName = it },
                    label = { Text("Last Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = middleName,
                    onValueChange = { middleName = it },
                    label = { Text("Middle (Opt)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = userType,
                    onValueChange = { userType = it },
                    label = { Text("Role") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = affiliation,
                onValueChange = { affiliation = it },
                label = { Text("Farm / Affiliation") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }

        OutlinedTextField(
            value = account,
            onValueChange = { account = it },
            label = { Text("Account / Email") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        if (statusMsg != null) {
            Spacer(Modifier.height(10.dp))
            Surface(
                color = if (statusIsError) Color(0x33EF4444) else Color(0x3322C55E),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    statusMsg!!,
                    color = if (statusIsError) Color(0xFFFCA5A5) else Color(0xFF86EFAC),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                scope.launch {
                    isLoading = true
                    statusMsg = null
                    ProbeClient.setBaseUrl(context, hostInput)
                    if (isRegisterMode) {
                        when (val res = ProbeClient.register(
                            lastName, firstName, middleName, userType, affiliation, account, password
                        )) {
                            AuthResult.Success -> {
                                isRegisterMode = false
                                statusIsError = false
                                statusMsg = "Account created! Tap Sign In to continue."
                            }
                            is AuthResult.Error -> {
                                statusIsError = true
                                statusMsg = res.message
                            }
                        }
                    } else {
                        when (val res = ProbeClient.login(account, password)) {
                            AuthResult.Success -> onLoginSuccess()
                            is AuthResult.Error -> {
                                statusIsError = true
                                statusMsg = res.message
                            }
                        }
                    }
                    isLoading = false
                }
            },
            enabled = !isLoading && account.isNotBlank() && password.isNotBlank() &&
                (!isRegisterMode || (firstName.isNotBlank() && lastName.isNotBlank())),
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text(
                text = when {
                    isLoading -> "Connecting..."
                    isRegisterMode -> "Register Account"
                    else -> "Connect & Sign In"
                },
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(8.dp))
        TextButton(onClick = {
            isRegisterMode = !isRegisterMode
            statusMsg = null
        }) {
            Text(
                if (isRegisterMode) "Already have an account? Sign In" else "Need an account? Register",
                color = Color(0xFF94A3B8),
                fontSize = 12.sp
            )
        }

        if (canBrowseOffline) {
            Spacer(Modifier.height(6.dp))
            OutlinedButton(
                onClick = onEnterOfflineAdvisor,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Browse Cached Pesticide Advisor Offline", fontSize = 12.sp, color = Color(0xFF4ADE80))
            }
        }
    }
}
