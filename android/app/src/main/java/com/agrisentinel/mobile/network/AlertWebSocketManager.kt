package com.agrisentinel.mobile.network

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import okhttp3.Request
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.net.URL

class AlertWebSocketManager(
    private val context: Context,
    private val onAlertReceived: (String, String) -> Unit
) {
    private var webSocket: WebSocket? = null
    private val channelId = "agrisentinel_pest_alerts"

    init {
        createNotificationChannel()
    }

    fun connect() {
        webSocket?.cancel()
        val wsUrl = ProbeClient.getBaseUrl()
            .replaceFirst("http://", "ws://")
            .replaceFirst("https://", "wss://") + "/ws/alerts"

        val request = Request.Builder().url(wsUrl).build()
        webSocket = ProbeClient.okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    if (json.optString("type") == "PEST_DETECTION_ALERT") {
                        val summary = json.optString("summary", "Pest Detected on Crop")
                        val record = json.optJSONObject("record")
                        val pest = record?.optString("detected_pest", "Pest Alert") ?: "Pest Alert"
                        val severity = record?.optString("infestation_level", "Moderate") ?: "Moderate"
                        val cropImg = record?.optString("crop_image_path", "") ?: ""

                        onAlertReceived(pest, summary)
                        triggerNativeAlert(pest, summary, severity, cropImg)
                    }
                } catch (_: Exception) {
                }
            }
        })
    }

    private fun triggerNativeAlert(pest: String, summary: String, severity: String, cropImgPath: String) {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 350), -1))
        } catch (_: Exception) {
        }

        try {
            val toneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            RingtoneManager.getRingtone(context, toneUri)?.play()
        } catch (_: Exception) {
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        CoroutineScope(Dispatchers.IO).launch {
            val builder = NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle("AgriSentinel [$severity]: $pest")
                .setContentText(summary)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)

            if (cropImgPath.isNotEmpty()) {
                try {
                    val fullUrl = ProbeClient.resolveMediaUrl(cropImgPath)
                    val bmp = BitmapFactory.decodeStream(URL(fullUrl).openStream())
                    if (bmp != null) {
                        builder.setLargeIcon(bmp)
                        builder.setStyle(
                            NotificationCompat.BigPictureStyle()
                                .bigPicture(bmp)
                                .setSummaryText(summary)
                        )
                    }
                } catch (_: Exception) {
                }
            }

            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify(System.currentTimeMillis().toInt(), builder.build())
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "AgriSentinel Pest Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time crop pest detection alerts from AgriSentinel Probe"
            }
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    fun disconnect() {
        webSocket?.close(1000, "App closed")
        webSocket = null
    }
}
