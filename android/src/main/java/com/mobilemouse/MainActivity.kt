package com.mobilemouse

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Build
import android.os.Bundle
import android.content.Intent
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private val transport = AgentTransport()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        transport.setContext(applicationContext)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = AppColors.HeaderBg.toArgb()
        window.navigationBarColor = AppColors.NavBgBottom.toArgb()
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = AppColors.BgTop,
                    surface = AppColors.CardMid,
                    primary = AppColors.AccentBlue,
                    onBackground = Color.White,
                    onSurface = Color.White
                )
            ) {
                MobileMouseApp(transport)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        transport.stop()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val result = com.journeyapps.barcodescanner.ScanContract()
            .parseResult(resultCode, data)
        val scanned = result.contents?.trim().orEmpty()
        val prefix = "mobilemouse://"
        if (scanned.startsWith(prefix, ignoreCase = true)) {
            val endpoint = scanned.removePrefix(prefix).substringBefore("/")
            transport.connectToIp(endpoint.substringBefore(":"))
        }
    }
}

internal enum class Mode(val label: String) {
    MOUSE("Mouse"),
    TYPE("Type"),
    KEYBOARD("Keyboard"),
    SETTINGS("Settings")
}

private const val AGENT_PORT = 5354

@Composable
private fun MobileMouseApp(transport: AgentTransport) {
    val context = LocalContext.current
    val activity = context as? Activity
    val updateManager = remember(context) { UpdateManager(context) }
    var availableRelease by remember { mutableStateOf<ReleaseInfo?>(null) }

    var mode by remember { mutableStateOf(Mode.MOUSE) }
    var previousPortraitMode by remember { mutableStateOf(Mode.MOUSE) }
    var connected by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf("Searching...") }
    var endpointText by remember { mutableStateOf("Searching for desktop agent") }
    var latencyMs by remember { mutableIntStateOf(-1) }

    var sensitivity by remember { mutableFloatStateOf(1.0f) }
    var scrollSpeed by remember { mutableFloatStateOf(1.0f) }
    var tapToClick by remember { mutableStateOf(true) }
    var naturalScroll by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        transport.onStatus = { isConnected, label, endpoint ->
            connected = isConnected
            statusText = label
            endpointText = endpoint
            if (!isConnected) latencyMs = -1
        }
        transport.onLatency = { rtt ->
            latencyMs = rtt
        }
        transport.start()
        runCatching { availableRelease = updateManager.check() }
            .onFailure { error ->
                Log.w("MobileMouse", "Update check failed", error)
            }
    }

    availableRelease?.let { release ->
        AlertDialog(
            onDismissRequest = { availableRelease = null },
            title = { Text("Update Available") },
            text = { Text("Mobile Mouse ${release.versionName} is available.\n\n${release.notes}") },
            confirmButton = {
                TextButton(onClick = {
                    updateManager.download(release)
                    availableRelease = null
                }) { Text("Download") }
            },
            dismissButton = {
                TextButton(onClick = { availableRelease = null }) { Text("Later") }
            }
        )
    }

    LaunchedEffect(mode) {
        val act = activity ?: return@LaunchedEffect
        val controller = WindowInsetsControllerCompat(act.window, act.window.decorView)
        if (mode == Mode.KEYBOARD) {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    BackHandler(enabled = mode == Mode.KEYBOARD) {
        mode = previousPortraitMode
    }

    if (mode == Mode.KEYBOARD) {
        KeyboardModeScreen(
            transport = transport,
            onClose = { mode = previousPortraitMode }
        )
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(AppColors.BgTop, AppColors.BgBottom)))
                .statusBarsPadding()
        ) {
            TopAppHeader(
                connected = connected,
                statusLabel = statusText,
                onStatusClick = {
                    if (!connected) transport.discover()
                }
            )

            Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
                when (mode) {
                    Mode.MOUSE -> MouseModeScreen(
                        transport = transport,
                        sensitivity = sensitivity,
                        scrollSpeed = scrollSpeed,
                        tapToClick = tapToClick,
                        naturalScroll = naturalScroll
                    )
                    Mode.TYPE -> TypeModeScreen(
                        transport = transport,
                        sensitivity = sensitivity,
                        tapToClick = tapToClick,
                        onSwitchMode = { mode = it }
                    )
                    Mode.SETTINGS -> SettingsScreen(
                        connected = connected,
                        endpointText = endpointText,
                        latencyMs = latencyMs,
                        sensitivity = sensitivity,
                        scrollSpeed = scrollSpeed,
                        tapToClick = tapToClick,
                        naturalScroll = naturalScroll,
                        onSensitivityChange = { sensitivity = it },
                        onScrollSpeedChange = { scrollSpeed = it },
                        onTapToClickChange = { tapToClick = it },
                        onNaturalScrollChange = { naturalScroll = it },
                        onReconnect = { transport.discover() },
                        onManualConnect = { ip -> transport.connectToIp(ip) },
                        savedEndpoints = transport.savedEndpoints,
                        onSwitchDevice = { ip -> transport.connectToIp(ip) }
                    )
                    Mode.KEYBOARD -> {}
                }
            }

            BottomNavBar(
                currentMode = mode,
                onSelectMode = { selected ->
                    if (selected == Mode.KEYBOARD) {
                        previousPortraitMode = mode
                        mode = Mode.KEYBOARD
                    } else {
                        previousPortraitMode = selected
                        mode = selected
                    }
                }
            )
        }
    }
}

internal class AgentTransport {
    private var prefs: android.content.SharedPreferences? = null
    var onStatus: ((Boolean, String, String) -> Unit)? = null
    var onLatency: ((Int) -> Unit)? = null

    private var socket: DatagramSocket? = null
    @Volatile private var serverAddress: InetAddress? = null
    @Volatile private var running = false
    @Volatile private var heartbeatEnabled = false
    @Volatile private var allowAutoDiscover = true
    @Volatile private var lastRttMs = -1
    private val sender = Executors.newSingleThreadExecutor()
    val savedEndpoints: List<String>
        get() = prefs?.getStringSet("endpoints", emptySet())?.toList()?.sorted() ?: emptyList()

    fun setContext(context: Context) {
        prefs = context.getSharedPreferences("mobile_mouse", Context.MODE_PRIVATE)
    }

    private fun rememberEndpoint(ip: String) {
        val values = prefs?.getStringSet("endpoints", emptySet())?.toMutableSet() ?: mutableSetOf()
        values.add(ip)
        prefs?.edit()?.putStringSet("endpoints", values)?.apply()
    }

    private val deviceDisplayName: String by lazy {
        val model = Build.MODEL?.trim().orEmpty()
        val mfg = Build.MANUFACTURER?.trim().orEmpty()
        when {
            model.isEmpty() -> "Android Phone"
            mfg.isNotEmpty() && !model.startsWith(mfg, ignoreCase = true) -> "$mfg $model"
            else -> model
        }
    }

    fun start() {
        if (running) return
        running = true
        try {
            socket = DatagramSocket().apply {
                broadcast = true
                soTimeout = 0
            }
        } catch (error: Exception) {
            Log.e("MobileMouse", "Failed to open UDP socket", error)
            onStatus?.invoke(false, "Socket Error", error.message ?: "Failed to open socket")
            return
        }

        startReceiver()
        startHeartbeat()
        discover()
    }

    fun stop() {
        running = false
        heartbeatEnabled = false
        try { socket?.close() } catch (_: Exception) {}
        socket = null
    }

    fun discover() {
        allowAutoDiscover = true
        heartbeatEnabled = false
        onStatus?.invoke(false, "Searching...", "Broadcasting on UDP $AGENT_PORT")
        sendDiscoverBroadcast()
    }

    private fun sendDiscoverBroadcast() {
        sender.execute {
            try {
                val probe = "DISCOVER".toByteArray(StandardCharsets.UTF_8)
                socket?.send(DatagramPacket(probe, probe.size, InetAddress.getByName("255.255.255.255"), AGENT_PORT))
            } catch (error: Exception) {
                Log.e("MobileMouse", "Discover send failed", error)
                onStatus?.invoke(false, "Disconnected", "No desktop agent found")
            }
        }
    }

    fun connectToIp(ip: String) {
        allowAutoDiscover = false
        heartbeatEnabled = false
        onStatus?.invoke(false, "Connecting...", "$ip:$AGENT_PORT")
        sender.execute {
            try {
                val addr = InetAddress.getByName(ip)
                serverAddress = addr
                rememberEndpoint(ip)
                val probe = "DISCOVER".toByteArray(StandardCharsets.UTF_8)
                socket?.send(DatagramPacket(probe, probe.size, addr, AGENT_PORT))
            } catch (error: Exception) {
                Log.e("MobileMouse", "Direct connect failed", error)
                onStatus?.invoke(false, "Disconnected", "Invalid or unreachable IP")
            }
        }
    }

    private fun startReceiver() {
        thread(name = "mobile-mouse-receiver") {
            val buffer = ByteArray(4096)
            while (running) {
                try {
                    val packet = DatagramPacket(buffer, buffer.size)
                    socket?.receive(packet) ?: break
                    val raw = String(packet.data, 0, packet.length, StandardCharsets.UTF_8)
                    val envelope = JSONObject(raw)
                    val type = envelope.optString("type")
                    val payload = envelope.optJSONObject("payload")

                    when (type) {
                        "DISCOVER_RESPONSE" -> {
                            serverAddress = packet.address
                            rememberEndpoint(packet.address.hostAddress ?: "")
                            heartbeatEnabled = true
                            val hostName = payload?.optString("name").orEmpty()
                            val label = if (hostName.isNotEmpty()) "$hostName (${packet.address.hostAddress}:$AGENT_PORT)"
                            else "${packet.address.hostAddress}:$AGENT_PORT"
                            onStatus?.invoke(true, "Connected", label)
                        }
                        "PONG" -> {
                            val sentAt = payload?.optLong("sentAt", 0L) ?: 0L
                            if (sentAt > 0L) {
                                val rtt = (System.currentTimeMillis() - sentAt).coerceIn(0L, 9999L).toInt()
                                lastRttMs = rtt
                                onLatency?.invoke(rtt)
                            }
                        }
                        "DISCONNECT" -> {
                            allowAutoDiscover = false
                            heartbeatEnabled = false
                            serverAddress = null
                            onStatus?.invoke(false, "Disconnected", "Disconnected by desktop agent")
                        }
                    }
                } catch (_: Exception) {
                    if (!running) break
                }
            }
        }
    }

    private fun startHeartbeat() {
        thread(name = "mobile-mouse-heartbeat") {
            var idleTicks = 0
            while (running) {
                try {
                    if (heartbeatEnabled && serverAddress != null) {
                        idleTicks = 0
                        sendPing()
                    } else if (allowAutoDiscover) {
                        idleTicks++
                        if (idleTicks >= 4) {
                            idleTicks = 0
                            sendDiscoverBroadcast()
                        }
                    }
                    Thread.sleep(1000)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun sendPing() {
        val address = serverAddress ?: return
        val payload = JSONObject()
            .put("type", "PING")
            .put("dx", 0)
            .put("dy", 0)
            .put("keyCode", 0)
            .put("sentAt", System.currentTimeMillis())
            .put("deviceName", deviceDisplayName)
            .put("rttMs", lastRttMs)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)
        sender.execute {
            try {
                socket?.send(DatagramPacket(payload, payload.size, address, AGENT_PORT))
            } catch (_: Exception) {
            }
        }
    }

    fun sendMove(dx: Float, dy: Float) = send("MOVE", dx = dx.toInt(), dy = dy.toInt())
    fun scroll(dy: Float) = send("SCROLL", dy = dy.toInt())
    fun leftClick() {
        send("LEFT_DOWN")
        send("LEFT_UP")
    }

    fun rightClick() {
        send("RIGHT_DOWN")
        send("RIGHT_UP")
    }

    fun keyTap(code: Int) {
        send("KEY_DOWN", keyCode = code)
        send("KEY_UP", keyCode = code)
    }

    fun sendText(text: String) {
        val address = serverAddress ?: return
        val payload = JSONObject()
            .put("type", "TEXT")
            .put("text", text)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)
        sender.execute {
            try {
                socket?.send(DatagramPacket(payload, payload.size, address, AGENT_PORT))
            } catch (_: Exception) {
            }
        }
    }

    fun send(type: String, dx: Int = 0, dy: Int = 0, keyCode: Int = 0, sentAt: Long = 0) {
        val address = serverAddress ?: return
        val payload = JSONObject()
            .put("type", type)
            .put("dx", dx)
            .put("dy", dy)
            .put("keyCode", keyCode)
            .put("sentAt", sentAt)
            .toString()
            .toByteArray(StandardCharsets.UTF_8)
        sender.execute {
            try {
                socket?.send(DatagramPacket(payload, payload.size, address, AGENT_PORT))
            } catch (error: Exception) {
                Log.e("MobileMouse", "send failed $type", error)
            }
        }
    }
}
