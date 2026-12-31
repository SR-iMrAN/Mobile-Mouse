package com.mobilemouse

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.google.zxing.integration.android.IntentIntegrator

@Composable
internal fun SettingsScreen(
    connected: Boolean,
    endpointText: String,
    latencyMs: Int,
    sensitivity: Float,
    scrollSpeed: Float,
    tapToClick: Boolean,
    naturalScroll: Boolean,
    onSensitivityChange: (Float) -> Unit,
    onScrollSpeedChange: (Float) -> Unit,
    onTapToClickChange: (Boolean) -> Unit,
    onNaturalScrollChange: (Boolean) -> Unit,
    onReconnect: () -> Unit,
    onManualConnect: (String) -> Unit,
    savedEndpoints: List<String>,
    onSwitchDevice: (String) -> Unit
) {
    var manualIp by remember { mutableStateOf("") }
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mobile_mouse", Context.MODE_PRIVATE) }
    var deviceName by remember { mutableStateOf(prefs.getString("device_name", "My PC") ?: "My PC") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AppColors.BgTop, AppColors.BgBottom)))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Connection Card
        SettingsCard(title = "Connection") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (connected) "Desktop Connected" else "Not Connected",
                        color = if (connected) AppColors.ConnectedGreen else Color(0xFFFCA5A5),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = endpointText,
                        color = AppColors.TextDim,
                        fontSize = 12.5.sp
                    )
                    if (connected && latencyMs >= 0) {
                        Text(
                            text = "Latency ~ $latencyMs ms • Wi-Fi UDP",
                            color = AppColors.TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AppColors.AccentBlue,
                    modifier = Modifier.clickable(onClick = onReconnect)
                ) {
                    Text(
                        text = if (connected) "Refresh" else "Reconnect",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = AppColors.ButtonTop,
                    border = BorderStroke(1.dp, AppColors.ButtonBorder),
                    modifier = Modifier.weight(1f).clickable {
                        val activity = context as? Activity
                        if (activity != null) {
                            IntentIntegrator(activity)
                                .setPrompt("Scan the Mobile Mouse QR code")
                                .setBeepEnabled(true)
                                .setOrientationLocked(false)
                                .initiateScan()
                        }
                    }
                ) {
                    Text(
                        text = "Scan QR Code",
                        color = AppColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 9.dp)
                    )
                }
                Text(
                    text = "Or enter IP below",
                    color = AppColors.TextDim,
                    fontSize = 11.sp,
                    modifier = Modifier.weight(1f)
                )
            }

            if (savedEndpoints.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Saved PCs", color = AppColors.TextDim, fontSize = 11.sp)
                savedEndpoints.forEach { endpoint ->
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(top = 5.dp).clickable { onSwitchDevice(endpoint) },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF10253F)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = prefs.getString("pc_name_$endpoint", "Saved PC") ?: "Saved PC",
                                    color = AppColors.TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = endpoint,
                                    color = AppColors.TextDim,
                                    fontSize = 10.sp
                                )
                            }
                            Text("Switch", color = AppColors.AccentBlue, fontSize = 10.sp)
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = manualIp,
                    onValueChange = { manualIp = it },
                    placeholder = { Text("Direct PC IP (e.g. 192.168.0.110)", color = AppColors.TextDim, fontSize = 12.5.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.AccentBlue,
                        unfocusedBorderColor = AppColors.ButtonBorder,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color(0xFF0A1424),
                        unfocusedContainerColor = Color(0xFF0A1424)
                    )
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AppColors.ButtonTop,
                    border = BorderStroke(1.dp, AppColors.ButtonBorder),
                    modifier = Modifier.clickable {
                        val trimmed = manualIp.trim()
                        if (trimmed.isNotEmpty()) onManualConnect(trimmed)
                    }
                ) {
                    Text(
                        text = "Connect",
                        color = AppColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp)
                    )
                }
            }
        }

        // Touchpad & Wheel Card
        SettingsCard(title = "Touchpad & Scroll") {
            SliderSetting(
                label = "Cursor Sensitivity",
                valueText = "${((sensitivity * 10f).roundToInt() / 10f)}x",
                value = sensitivity,
                range = 0.5f..3.0f,
                onValueChange = onSensitivityChange
            )
            Spacer(Modifier.height(10.dp))
            SliderSetting(
                label = "Scroll Speed",
                valueText = "${((scrollSpeed * 10f).roundToInt() / 10f)}x",
                value = scrollSpeed,
                range = 0.5f..3.0f,
                onValueChange = onScrollSpeedChange
            )
            Spacer(Modifier.height(10.dp))
            ToggleSetting(
                title = "Tap to Left Click",
                subtitle = "Single tap on touchpad triggers left click",
                checked = tapToClick,
                onCheckedChange = onTapToClickChange
            )
            Spacer(Modifier.height(8.dp))
            ToggleSetting(
                title = "Natural Scroll Direction",
                subtitle = "Reverse 3D scroll wheel direction",
                checked = naturalScroll,
                onCheckedChange = onNaturalScrollChange
            )
        }

        SettingsCard(title = "Device Name") {
            OutlinedTextField(
                value = deviceName,
                onValueChange = {
                    deviceName = it.take(24)
                    prefs.edit().putString("device_name", deviceName).apply()
                },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF57D5FF),
                    unfocusedBorderColor = AppColors.ButtonBorder,
                    focusedTextColor = Color(0xFF57D5FF),
                    unfocusedTextColor = Color(0xFF57D5FF)
                )
            )
        }

        // Info Card
        SettingsCard(title = "About Mobile Mouse") {
            Text(
                text = "Your Phone. Your Mouse.",
                color = AppColors.AccentCyan,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Wi-Fi (Primary) • Low Latency • Secure & Private • No Internet Required",
                color = AppColors.TextMuted,
                fontSize = 12.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Protocol: Local LAN UDP Port 5354",
                color = AppColors.TextDim,
                fontSize = 11.5.sp
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Made by Imran",
                color = AppColors.AccentCyan,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://sr-imran.github.io/sri/")))
                }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Download site",
                color = AppColors.AccentBlue,
                modifier = Modifier.clickable {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://sr-imran.github.io/Mobile-Mouse/")))
                },
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color(0xFF0E1A2E),
        border = BorderStroke(1.dp, AppColors.CardBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                color = AppColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun SliderSetting(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = AppColors.TextMuted, fontSize = 13.sp)
            Text(valueText, color = AppColors.AccentCyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = AppColors.AccentBlue,
                inactiveTrackColor = Color(0xFF1F304D)
            )
        )
    }
}

@Composable
private fun ToggleSetting(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = AppColors.TextPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = AppColors.TextDim, fontSize = 11.5.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AppColors.AccentBlue,
                uncheckedThumbColor = AppColors.TextMuted,
                uncheckedTrackColor = Color(0xFF1B2B45)
            )
        )
    }
}
