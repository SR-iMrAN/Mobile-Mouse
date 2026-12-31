package com.mobilemouse

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class SpecialGlyph { WIN, MENU, ARROW_UP, ARROW_DOWN, ARROW_LEFT, ARROW_RIGHT }

private data class PcKeySpec(
    val primary: String,
    val secondary: String? = null,
    val vk: Int,
    val weight: Float = 1f,
    val isModifier: Boolean = false,
    val glyph: SpecialGlyph? = null
)

@Composable
internal fun KeyboardModeScreen(
    transport: AgentTransport,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("mobile_mouse", Context.MODE_PRIVATE) }
    var deviceName by remember { mutableStateOf(prefs.getString("device_name", "My PC") ?: "My PC") }
    var compactMode by remember { mutableStateOf(false) }
    var capsLockOn by remember { mutableStateOf(false) }
    var numLockOn by remember { mutableStateOf(true) }
    val latchedModifiers = remember { mutableStateMapOf<Int, Boolean>() }
    val heldModifiers = remember { mutableStateMapOf<Int, Boolean>() }

    fun pressKeyDown(spec: PcKeySpec) {
        if (spec.isModifier) {
            heldModifiers[spec.vk] = true
            transport.send("KEY_DOWN", keyCode = spec.vk)
        } else {
            // Apply any latched (one-shot) modifiers that aren't currently held
            val activeLatched = latchedModifiers.filterValues { it }.keys.filter { heldModifiers[it] != true }
            activeLatched.forEach { modVk -> transport.send("KEY_DOWN", keyCode = modVk) }
            transport.send("KEY_DOWN", keyCode = spec.vk)
            if (spec.vk == 20) capsLockOn = !capsLockOn
            if (spec.vk == 144) numLockOn = !numLockOn
        }
    }

    fun releaseKeyUp(spec: PcKeySpec, wasQuickTap: Boolean) {
        if (spec.isModifier) {
            heldModifiers[spec.vk] = false
            transport.send("KEY_UP", keyCode = spec.vk)
            if (wasQuickTap) {
                latchedModifiers[spec.vk] = !(latchedModifiers[spec.vk] ?: false)
            }
        } else {
            transport.send("KEY_UP", keyCode = spec.vk)
            val activeLatched = latchedModifiers.filterValues { it }.keys.toList()
            activeLatched.forEach { modVk ->
                if (heldModifiers[modVk] != true) {
                    transport.send("KEY_UP", keyCode = modVk)
                }
                latchedModifiers[modVk] = false
            }
        }
    }

    val keyGap = 3.dp
    val outerPad = if (compactMode) 12.dp else 4.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1424), Color(0xFF070E19))))
            .displayCutoutPadding()
            .padding(horizontal = outerPad, vertical = 4.dp)
    ) {
        // Top-right window controls (—  ↗↙  ×) matching reference image
        Row(
            modifier = Modifier.fillMaxWidth().height(24.dp).padding(end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextField(
                value = deviceName,
                onValueChange = {
                    deviceName = it.take(24)
                    prefs.edit().putString("device_name", deviceName).apply()
                },
                singleLine = true,
                placeholder = { Text("Device name", color = Color(0xFF57D5FF).copy(alpha = 0.55f), fontSize = 14.sp) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color(0xFF10253F),
                    unfocusedContainerColor = Color(0xFF10253F),
                    focusedTextColor = Color(0xFF57D5FF),
                    unfocusedTextColor = Color(0xFF57D5FF),
                    focusedIndicatorColor = Color(0xFF57D5FF),
                    unfocusedIndicatorColor = Color(0xFF2E4161)
                ),
                textStyle = androidx.compose.ui.text.TextStyle(
                    color = Color(0xFF57D5FF),
                    fontSize = 18.sp,
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                ),
                modifier = Modifier.width(220.dp).height(34.dp)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
            TopBarActionIcon(onClick = onClose) {
                Canvas(modifier = Modifier.size(13.dp)) {
                    drawLine(
                        color = Color(0xFFD6E2F5),
                        start = Offset(1.dp.toPx(), size.height * 0.55f),
                        end = Offset(size.width - 1.dp.toPx(), size.height * 0.55f),
                        strokeWidth = 1.6.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            TopBarActionIcon(onClick = { compactMode = !compactMode }) {
                Canvas(modifier = Modifier.size(13.dp)) {
                    val s = 1.5.dp.toPx()
                    val c = Color(0xFFD6E2F5)
                    // Diagonal expand/compress arrows
                    drawLine(c, Offset(1.dp.toPx(), size.height - 1.dp.toPx()), Offset(size.width - 1.dp.toPx(), 1.dp.toPx()), s, StrokeCap.Round)
                    drawLine(c, Offset(size.width * 0.55f, 1.dp.toPx()), Offset(size.width - 1.dp.toPx(), 1.dp.toPx()), s, StrokeCap.Round)
                    drawLine(c, Offset(size.width - 1.dp.toPx(), 1.dp.toPx()), Offset(size.width - 1.dp.toPx(), size.height * 0.45f), s, StrokeCap.Round)
                    drawLine(c, Offset(1.dp.toPx(), size.height * 0.55f), Offset(1.dp.toPx(), size.height - 1.dp.toPx()), s, StrokeCap.Round)
                    drawLine(c, Offset(1.dp.toPx(), size.height - 1.dp.toPx()), Offset(size.width * 0.45f, size.height - 1.dp.toPx()), s, StrokeCap.Round)
                }
            }
            Spacer(Modifier.width(14.dp))
            TopBarActionIcon(onClick = onClose) {
                Canvas(modifier = Modifier.size(12.dp)) {
                    val s = 1.6.dp.toPx()
                    val c = Color(0xFFD6E2F5)
                    drawLine(c, Offset(1.dp.toPx(), 1.dp.toPx()), Offset(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()), s, StrokeCap.Round)
                    drawLine(c, Offset(size.width - 1.dp.toPx(), 1.dp.toPx()), Offset(1.dp.toPx(), size.height - 1.dp.toPx()), s, StrokeCap.Round)
                }
            }
            }
        }

        Spacer(Modifier.height(3.dp))

        // Full 104-key Desktop Layout (Main + Nav + Numpad)
        Row(
            modifier = Modifier.fillMaxWidth().weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. MAIN TYPING BLOCK
            Column(
                modifier = Modifier.weight(14.8f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(keyGap)
            ) {
                // Row 0: Esc + F1..F12
                val fnRow = listOf(
                    PcKeySpec("Esc", vk = 27, weight = 1.25f),
                    null, // gap
                    PcKeySpec("F1", vk = 112), PcKeySpec("F2", vk = 113), PcKeySpec("F3", vk = 114), PcKeySpec("F4", vk = 115),
                    PcKeySpec("F5", vk = 116), PcKeySpec("F6", vk = 117), PcKeySpec("F7", vk = 118), PcKeySpec("F8", vk = 119),
                    PcKeySpec("F9", vk = 120), PcKeySpec("F10", vk = 121), PcKeySpec("F11", vk = 122), PcKeySpec("F12", vk = 123)
                )
                Row(modifier = Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(keyGap)) {
                    fnRow.forEach { spec ->
                        if (spec == null) {
                            Spacer(Modifier.weight(0.35f))
                        } else {
                            PcKeyCap(
                                spec = spec,
                                modifier = Modifier.weight(spec.weight).fillMaxHeight(),
                                latched = false,
                                onDown = { pressKeyDown(spec) },
                                onUp = { q -> releaseKeyUp(spec, q) }
                            )
                        }
                    }
                }

                // Row 1: Number row
                val numRow = listOf(
                    PcKeySpec("`", "~", 192),
                    PcKeySpec("1", "!", 49), PcKeySpec("2", "@", 50), PcKeySpec("3", "#", 51),
                    PcKeySpec("4", "$", 52), PcKeySpec("5", "%", 53), PcKeySpec("6", "^", 54),
                    PcKeySpec("7", "&", 55), PcKeySpec("8", "*", 56), PcKeySpec("9", "(", 57),
                    PcKeySpec("0", ")", 48), PcKeySpec("-", "_", 189), PcKeySpec("=", "+", 187),
                    PcKeySpec("Backspace", vk = 8, weight = 2.0f)
                )
                PcKeyRow(numRow, keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp)

                // Row 2: Tab + QWERTY
                val qRow = listOf(
                    PcKeySpec("Tab", vk = 9, weight = 1.5f),
                    PcKeySpec("Q", vk = 81), PcKeySpec("W", vk = 87), PcKeySpec("E", vk = 69),
                    PcKeySpec("R", vk = 82), PcKeySpec("T", vk = 84), PcKeySpec("Y", vk = 89),
                    PcKeySpec("U", vk = 85), PcKeySpec("I", vk = 73), PcKeySpec("O", vk = 79),
                    PcKeySpec("P", vk = 80),
                    PcKeySpec("[", "{", 219), PcKeySpec("]", "}", 221),
                    PcKeySpec("\\", "|", 220, weight = 1.5f)
                )
                PcKeyRow(qRow, keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp)

                // Row 3: Caps Lock + ASDF + Enter
                val aRow = listOf(
                    PcKeySpec("Caps\nLock", vk = 20, weight = 1.85f),
                    PcKeySpec("A", vk = 65), PcKeySpec("S", vk = 83), PcKeySpec("D", vk = 68),
                    PcKeySpec("F", vk = 70), PcKeySpec("G", vk = 71), PcKeySpec("H", vk = 72),
                    PcKeySpec("J", vk = 74), PcKeySpec("K", vk = 75), PcKeySpec("L", vk = 76),
                    PcKeySpec(";", ":", 186), PcKeySpec("'", "\"", 222),
                    PcKeySpec("Enter", vk = 13, weight = 2.25f)
                )
                PcKeyRow(aRow, keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp, capsLockOn = capsLockOn)

                // Row 4: Shift + ZXCV + Shift
                val zRow = listOf(
                    PcKeySpec("Shift", vk = 16, weight = 2.35f, isModifier = true),
                    PcKeySpec("Z", vk = 90), PcKeySpec("X", vk = 88), PcKeySpec("C", vk = 67),
                    PcKeySpec("V", vk = 86), PcKeySpec("B", vk = 66), PcKeySpec("N", vk = 78),
                    PcKeySpec("M", vk = 77),
                    PcKeySpec(",", "<", 188), PcKeySpec(".", ">", 190), PcKeySpec("/", "?", 191),
                    PcKeySpec("Shift", vk = 16, weight = 2.75f, isModifier = true)
                )
                PcKeyRow(zRow, keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp)

                // Row 5: Ctrl Win Alt Space Alt Win Menu Ctrl
                val modRow = listOf(
                    PcKeySpec("Ctrl", vk = 17, weight = 1.35f, isModifier = true),
                    PcKeySpec("", vk = 91, weight = 1.15f, isModifier = true, glyph = SpecialGlyph.WIN),
                    PcKeySpec("Alt", vk = 18, weight = 1.15f, isModifier = true),
                    PcKeySpec("Space", vk = 32, weight = 6.0f),
                    PcKeySpec("Alt", vk = 18, weight = 1.15f, isModifier = true),
                    PcKeySpec("", vk = 92, weight = 1.15f, isModifier = true, glyph = SpecialGlyph.WIN),
                    PcKeySpec("", vk = 93, weight = 1.15f, glyph = SpecialGlyph.MENU),
                    PcKeySpec("Ctrl", vk = 17, weight = 1.35f, isModifier = true)
                )
                PcKeyRow(modRow, keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp)
            }

            // 2. NAVIGATION + ARROW CLUSTER
            Column(
                modifier = Modifier.weight(3.15f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(keyGap)
            ) {
                PcKeyRow(
                    listOf(
                        PcKeySpec("PrtSc\nSysRq", vk = 44),
                        PcKeySpec("Scroll\nLock", vk = 145),
                        PcKeySpec("Pause\nBreak", vk = 19)
                    ),
                    keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp, smallLabel = true
                )
                PcKeyRow(
                    listOf(
                        PcKeySpec("Insert", vk = 45),
                        PcKeySpec("Home", vk = 36),
                        PcKeySpec("PgUp", vk = 33)
                    ),
                    keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp, smallLabel = true
                )
                PcKeyRow(
                    listOf(
                        PcKeySpec("Delete", vk = 46),
                        PcKeySpec("End", vk = 35),
                        PcKeySpec("PgDn", vk = 34)
                    ),
                    keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp, smallLabel = true
                )
                Spacer(Modifier.fillMaxWidth().weight(1f))
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(keyGap)
                ) {
                    Spacer(Modifier.weight(1f))
                    val upSpec = PcKeySpec("", vk = 38, glyph = SpecialGlyph.ARROW_UP)
                    PcKeyCap(
                        spec = upSpec,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        latched = false,
                        onDown = { pressKeyDown(upSpec) },
                        onUp = { q -> releaseKeyUp(upSpec, q) }
                    )
                    Spacer(Modifier.weight(1f))
                }
                PcKeyRow(
                    listOf(
                        PcKeySpec("", vk = 37, glyph = SpecialGlyph.ARROW_LEFT),
                        PcKeySpec("", vk = 40, glyph = SpecialGlyph.ARROW_DOWN),
                        PcKeySpec("", vk = 39, glyph = SpecialGlyph.ARROW_RIGHT)
                    ),
                    keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp
                )
            }

            // 3. NUMERIC KEYPAD CLUSTER
            Column(
                modifier = Modifier.weight(4.15f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(keyGap)
            ) {
                // Dark recessed status bezel matching keyboard_mode.png top-right rectangle
                Surface(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    shape = RoundedCornerShape(6.dp),
                    color = Color(0xFF0E1828),
                    border = BorderStroke(0.8.dp, Color(0xFF1F304A))
                ) {
                    Box(modifier = Modifier.fillMaxSize())
                }

                // NumLock / * -
                PcKeyRow(
                    listOf(
                        PcKeySpec("Num\nLock", vk = 144),
                        PcKeySpec("/", vk = 111),
                        PcKeySpec("*", vk = 106),
                        PcKeySpec("-", vk = 109)
                    ),
                    keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp, smallLabel = true, numLockOn = numLockOn
                )

                // Rows 2-5: 3-column digits + 1-column tall (+ and Enter)
                Row(
                    modifier = Modifier.fillMaxWidth().weight(4f),
                    horizontalArrangement = Arrangement.spacedBy(keyGap)
                ) {
                    Column(
                        modifier = Modifier.weight(3f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(keyGap)
                    ) {
                        PcKeyRow(
                            listOf(PcKeySpec("7", vk = 103), PcKeySpec("8", vk = 104), PcKeySpec("9", vk = 105)),
                            keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp
                        )
                        PcKeyRow(
                            listOf(PcKeySpec("4", vk = 100), PcKeySpec("5", vk = 101), PcKeySpec("6", vk = 102)),
                            keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp
                        )
                        PcKeyRow(
                            listOf(PcKeySpec("1", vk = 97), PcKeySpec("2", vk = 98), PcKeySpec("3", vk = 99)),
                            keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp
                        )
                        PcKeyRow(
                            listOf(PcKeySpec("0", vk = 96, weight = 2f), PcKeySpec(".", vk = 110, weight = 1f)),
                            keyGap, Modifier.weight(1f), latchedModifiers, ::pressKeyDown, ::releaseKeyUp
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(keyGap)
                    ) {
                        val plusSpec = PcKeySpec("+", vk = 107)
                        PcKeyCap(
                            spec = plusSpec,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            latched = false,
                            onDown = { pressKeyDown(plusSpec) },
                            onUp = { q -> releaseKeyUp(plusSpec, q) }
                        )
                        val npEnterSpec = PcKeySpec("Enter", vk = 13)
                        PcKeyCap(
                            spec = npEnterSpec,
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            latched = false,
                            smallLabel = true,
                            onDown = { pressKeyDown(npEnterSpec) },
                            onUp = { q -> releaseKeyUp(npEnterSpec, q) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TopBarActionIcon(onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .size(26.dp, 22.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
        content = content
    )
}

@Composable
private fun PcKeyRow(
    keys: List<PcKeySpec>,
    gap: androidx.compose.ui.unit.Dp,
    modifier: Modifier,
    latchedModifiers: Map<Int, Boolean>,
    onDown: (PcKeySpec) -> Unit,
    onUp: (PcKeySpec, Boolean) -> Unit,
    smallLabel: Boolean = false,
    capsLockOn: Boolean = false,
    numLockOn: Boolean = false
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap)
    ) {
        keys.forEach { spec ->
            val latched = (spec.isModifier && latchedModifiers[spec.vk] == true) ||
                (spec.vk == 20 && capsLockOn) ||
                (spec.vk == 144 && numLockOn && spec.primary.startsWith("Num"))
            PcKeyCap(
                spec = spec,
                modifier = Modifier.weight(spec.weight).fillMaxHeight(),
                latched = latched,
                smallLabel = smallLabel,
                onDown = { onDown(spec) },
                onUp = { q -> onUp(spec, q) }
            )
        }
    }
}

@Composable
private fun PcKeyCap(
    spec: PcKeySpec,
    modifier: Modifier,
    latched: Boolean,
    smallLabel: Boolean = false,
    onDown: () -> Unit,
    onUp: (Boolean) -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val currentDown by rememberUpdatedState(onDown)
    val currentUp by rememberUpdatedState(onUp)
    val shape = RoundedCornerShape(5.dp)

    val topColor = when {
        pressed -> Color(0xFF2F446B)
        latched -> Color(0xFF1F3C6B)
        else -> Color(0xFF202E47)
    }
    val bottomColor = when {
        pressed -> Color(0xFF223352)
        latched -> Color(0xFF162C50)
        else -> Color(0xFF142034)
    }
    val borderColor = when {
        pressed -> Color(0xFF5CAEFF)
        latched -> Color(0xFF2E8BFF)
        else -> Color(0xFF2E4161)
    }

    Surface(
        modifier = modifier
            .clip(shape)
            .pointerInput(spec.vk, spec.primary) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    val downTime = System.currentTimeMillis()
                    pressed = true
                    currentDown()
                    val up = waitForUpOrCancellation()
                    pressed = false
                    val duration = System.currentTimeMillis() - downTime
                    currentUp(up != null && duration < 280L)
                }
            },
        shape = shape,
        color = Color.Transparent,
        border = BorderStroke(if (latched || pressed) 1.dp else 0.7.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
                .padding(horizontal = 2.dp),
            contentAlignment = Alignment.Center
        ) {
            if (spec.glyph != null) {
                DrawSpecialKeyGlyph(spec.glyph)
            } else if (spec.secondary != null) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = spec.secondary,
                        color = Color(0xFFBCCAE0),
                        fontSize = 7.5.sp,
                        lineHeight = 8.sp
                    )
                    Text(
                        text = spec.primary,
                        color = Color.White,
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            } else {
                val isMultiLine = spec.primary.contains('\n')
                val fontSize = when {
                    isMultiLine -> 7.5.sp
                    smallLabel || spec.primary.length > 3 -> 8.5.sp
                    else -> 10.5.sp
                }
                Text(
                    text = spec.primary,
                    color = Color.White,
                    fontSize = fontSize,
                    lineHeight = 9.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
        }
    }
}

@Composable
private fun DrawSpecialKeyGlyph(glyph: SpecialGlyph) {
    val c = Color(0xFFEAF2FC)
    when (glyph) {
        SpecialGlyph.WIN -> {
            Canvas(modifier = Modifier.size(12.dp)) {
                val half = size.width * 0.44f
                val gap = size.width * 0.12f
                drawRect(c, Offset(0f, 0f), Size(half, half))
                drawRect(c, Offset(half + gap, 0f), Size(half, half))
                drawRect(c, Offset(0f, half + gap), Size(half, half))
                drawRect(c, Offset(half + gap, half + gap), Size(half, half))
            }
        }

        SpecialGlyph.MENU -> {
            Canvas(modifier = Modifier.size(11.dp, 12.dp)) {
                val s = 1.2.dp.toPx()
                drawRect(c, Offset.Zero, size, style = Stroke(width = s))
                drawLine(c, Offset(size.width * 0.22f, size.height * 0.30f), Offset(size.width * 0.78f, size.height * 0.30f), strokeWidth = s)
                drawLine(c, Offset(size.width * 0.22f, size.height * 0.52f), Offset(size.width * 0.78f, size.height * 0.52f), strokeWidth = s)
                drawLine(c, Offset(size.width * 0.22f, size.height * 0.74f), Offset(size.width * 0.78f, size.height * 0.74f), strokeWidth = s)
            }
        }

        SpecialGlyph.ARROW_UP, SpecialGlyph.ARROW_DOWN, SpecialGlyph.ARROW_LEFT, SpecialGlyph.ARROW_RIGHT -> {
            Canvas(modifier = Modifier.size(12.dp)) {
                val s = 1.6.dp.toPx()
                val w = size.width
                val h = size.height
                when (glyph) {
                    SpecialGlyph.ARROW_UP -> {
                        drawLine(c, Offset(w / 2f, h * 0.85f), Offset(w / 2f, h * 0.18f), s, StrokeCap.Round)
                        drawLine(c, Offset(w * 0.22f, h * 0.45f), Offset(w / 2f, h * 0.16f), s, StrokeCap.Round)
                        drawLine(c, Offset(w * 0.78f, h * 0.45f), Offset(w / 2f, h * 0.16f), s, StrokeCap.Round)
                    }
                    SpecialGlyph.ARROW_DOWN -> {
                        drawLine(c, Offset(w / 2f, h * 0.15f), Offset(w / 2f, h * 0.82f), s, StrokeCap.Round)
                        drawLine(c, Offset(w * 0.22f, h * 0.55f), Offset(w / 2f, h * 0.84f), s, StrokeCap.Round)
                        drawLine(c, Offset(w * 0.78f, h * 0.55f), Offset(w / 2f, h * 0.84f), s, StrokeCap.Round)
                    }
                    SpecialGlyph.ARROW_LEFT -> {
                        drawLine(c, Offset(w * 0.85f, h / 2f), Offset(w * 0.18f, h / 2f), s, StrokeCap.Round)
                        drawLine(c, Offset(w * 0.45f, h * 0.22f), Offset(w * 0.16f, h / 2f), s, StrokeCap.Round)
                        drawLine(c, Offset(w * 0.45f, h * 0.78f), Offset(w * 0.16f, h / 2f), s, StrokeCap.Round)
                    }
                    SpecialGlyph.ARROW_RIGHT -> {
                        drawLine(c, Offset(w * 0.15f, h / 2f), Offset(w * 0.82f, h / 2f), s, StrokeCap.Round)
                        drawLine(c, Offset(w * 0.55f, h * 0.22f), Offset(w * 0.84f, h / 2f), s, StrokeCap.Round)
                        drawLine(c, Offset(w * 0.55f, h * 0.78f), Offset(w * 0.84f, h / 2f), s, StrokeCap.Round)
                    }
                    else -> {}
                }
            }
        }
    }
}
