package com.agrisentinel.mobile.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.agrisentinel.mobile.network.ProbeClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream

@Composable
fun MjpegStreamView(
    streamUrl: String,
    modifier: Modifier = Modifier
) {
    var currentFrame by remember { mutableStateOf<Bitmap?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(streamUrl) {
        errorText = null
        withContext(Dispatchers.IO) {
            while (isActive) {
                try {
                    val request = Request.Builder().url(streamUrl).build()
                    ProbeClient.okHttpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            errorText = "Stream offline (HTTP ${response.code})"
                            delay(2000)
                            return@use
                        }
                        val input = BufferedInputStream(response.body?.byteStream() ?: return@use)
                        val buffer = ByteArrayOutputStream()
                        var prevByte = -1

                        while (isActive) {
                            val currByte = input.read()
                            if (currByte == -1) break

                            // Detect JPEG SOI (0xFF 0xD8)
                            if (prevByte == 0xFF && currByte == 0xD8) {
                                buffer.reset()
                                buffer.write(0xFF)
                                buffer.write(0xD8)
                            } else if (buffer.size() > 0) {
                                buffer.write(currByte)
                                // Detect JPEG EOI (0xFF 0xD9)
                                if (prevByte == 0xFF && currByte == 0xD9) {
                                    val jpegBytes = buffer.toByteArray()
                                    val bmp = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
                                    if (bmp != null) {
                                        currentFrame = bmp
                                        errorText = null
                                    }
                                    buffer.reset()
                                }
                            }
                            prevByte = currByte
                        }
                    }
                } catch (_: Exception) {
                    errorText = "Reconnecting to Probe camera..."
                    delay(2000)
                }
            }
        }
    }

    Box(
        modifier = modifier.background(Color(0xFF090D16)),
        contentAlignment = Alignment.Center
    ) {
        val frame = currentFrame
        if (frame != null) {
            Image(
                bitmap = frame.asImageBitmap(),
                contentDescription = "Live Probe Stream",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = Color(0xFF22C55E))
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = errorText ?: "Connecting to FEELWORLD 4K10X Stream...",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp
                )
            }
        }
    }
}
