package com.agrisentinel.mobile

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.decode.SvgDecoder
import com.agrisentinel.mobile.network.AlertWebSocketManager
import com.agrisentinel.mobile.network.ProbeClient
import com.agrisentinel.mobile.ui.screens.AdvisorScreen
import com.agrisentinel.mobile.ui.screens.AnalyticsAndSettingsScreen
import com.agrisentinel.mobile.ui.screens.HistoryScreen
import com.agrisentinel.mobile.ui.screens.LoginScreen
import com.agrisentinel.mobile.ui.screens.ScoutScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ProbeClient.init(this)

        val imageLoader = ImageLoader.Builder(this)
            .okHttpClient(ProbeClient.okHttpClient)
            .components { add(SvgDecoder.Factory()) }
            .build()
        coil.Coil.setImageLoader(imageLoader)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF22C55E),
                    secondary = Color(0xFF10B981),
                    background = Color(0xFF090D16),
                    surface = Color(0xFF131B2E)
                )
            ) {
                AgriSentinelApp()
            }
        }
    }
}

@Composable
fun AgriSentinelApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var isAuthenticated by remember { mutableStateOf(ProbeClient.cookieJar.getRawSessionCookie() != null) }
    var isOfflineAdvisorOnly by remember { mutableStateOf(false) }
    var currentTab by remember { mutableIntStateOf(0) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {}

    LaunchedEffect(Unit) {
        val perms = buildList {
            add(Manifest.permission.CAMERA)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionLauncher.launch(perms)
        ProbeClient.autoDiscoverProbe(context)
    }

    if (!isAuthenticated && !isOfflineAdvisorOnly) {
        LoginScreen(
            onLoginSuccess = {
                isAuthenticated = true
                isOfflineAdvisorOnly = false
                currentTab = 0
            },
            onEnterOfflineAdvisor = {
                isOfflineAdvisorOnly = true
                currentTab = 1
            }
        )
        return
    }

    // Connect WebSocket alerts only when signed in online
    DisposableEffect(isAuthenticated, ProbeClient.getBaseUrl()) {
        val ws = if (isAuthenticated) {
            AlertWebSocketManager(context) { pest, summary ->
                scope.launch {
                    snackbarHostState.showSnackbar("$pest: $summary")
                }
            }.also { it.connect() }
        } else null
        onDispose { ws?.disconnect() }
    }

    val performLogout: () -> Unit = {
        scope.launch {
            try { ProbeClient.api.logout() } catch (_: Exception) {}
        }
        ProbeClient.cookieJar.clear()
        isAuthenticated = false
        isOfflineAdvisorOnly = false
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF0F172A)) {
                val tabs = listOf(
                    Triple(0, "Scout & PTZ", Icons.Default.Videocam),
                    Triple(1, "Advisor", Icons.Default.MedicalServices),
                    Triple(2, "History", Icons.Default.History),
                    Triple(3, "Analytics", Icons.Default.PieChart)
                )
                tabs.forEach { (idx, title, icon) ->
                    NavigationBarItem(
                        selected = currentTab == idx,
                        onClick = { currentTab = idx },
                        icon = { Icon(icon, contentDescription = title) },
                        label = { Text(title, fontSize = 11.sp) }
                    )
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(Color(0xFF090D16))
        ) {
            when (currentTab) {
                0 -> ScoutScreen(onLogout = performLogout)
                1 -> AdvisorScreen()
                2 -> HistoryScreen()
                3 -> AnalyticsAndSettingsScreen(onLogout = performLogout)
            }
        }
    }
}
