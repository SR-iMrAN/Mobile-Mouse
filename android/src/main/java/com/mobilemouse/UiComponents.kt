package com.mobilemouse

import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.abs

internal object AppColors {
    val BgTop = Color(0xFF0A1322)
    val BgBottom = Color(0xFF070E1A)
    val HeaderBg = Color(0xFF0A1322)
    val Divider = Color(0xFF192942)
    val CardTop = Color(0xFF1B3050)
    val CardMid = Color(0xFF13243E)
    val CardBottom = Color(0xFF0E1B30)
    val CardBorder = Color(0xFF2B456D)
    val ButtonTop = Color(0xFF1C2B44)
    val ButtonBottom = Color(0xFF111C2F)
    val ButtonPressed = Color(0xFF263B5E)
    val ButtonBorder = Color(0xFF2D4366)
    val NavBgTop = Color(0xFF0B1424)
    val NavBgBottom = Color(0xFF070E19)
    val AccentBlue = Color(0xFF2488FF)
    val AccentCyan = Color(0xFF56BEFF)
    val ConnectedGreen = Color(0xFF2CE656)
    val DisconnectedRed = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextMuted = Color(0xFFC2CFE2)
    val TextDim = Color(0xFF8395B0)
    val KeyTop = Color(0xFF26344D)
    val KeyBottom = Color(0xFF1A2538)
    val KeyPressed = Color(0xFF33476A)
    val KeyBorder = Color(0xFF384C6E)
    val KeyBlueTop = Color(0xFF1E70EB)
    val KeyBlueBottom = Color(0xFF1252B8)
}

@Composable
internal fun BrandMouseLogo(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        // Wireless signal arcs top-right
        drawArc(
            color = AppColors.AccentCyan,
            startAngle = -85f,
            sweepAngle = 78f,
            useCenter = false,
            topLeft = Offset(w * 0.44f, h * 0.04f),
            size = Size(w * 0.50f, h * 0.50f),
            style = Stroke(width = w * 0.075f, cap = StrokeCap.Round)
        )
        drawArc(
            color = AppColors.AccentBlue,
            startAngle = -80f,
            sweepAngle = 70f,
            useCenter = false,
            topLeft = Offset(w * 0.50f, h * 0.16f),
            size = Size(w * 0.30f, h * 0.30f),
            style = Stroke(width = w * 0.07f, cap = StrokeCap.Round)
        )

        // Tilted 3D blue mouse body
        rotate(degrees = 38f, pivot = Offset(w * 0.44f, h * 0.56f)) {
            val mw = w * 0.42f
            val mh = h * 0.68f
            val left = w * 0.44f - mw / 2f
            val top = h * 0.56f - mh / 2f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF56B0FF), Color(0xFF1D6CE6)),
                    startY = top,
                    endY = top + mh
                ),
                topLeft = Offset(left, top),
                size = Size(mw, mh),
                cornerRadius = CornerRadius(mw / 2f, mw / 2f)
            )
            // Button divider & scroll dot
            drawLine(
                color = Color(0xFF0B1C38),
                start = Offset(left + mw * 0.1f, top + mh * 0.42f),
                end = Offset(left + mw * 0.9f, top + mh * 0.42f),
                strokeWidth = w * 0.055f
            )
            drawLine(
                color = Color(0xFF0B1C38),
                start = Offset(left + mw / 2f, top + mh * 0.06f),
                end = Offset(left + mw / 2f, top + mh * 0.42f),
                strokeWidth = w * 0.055f
            )
            drawRoundRect(
                color = Color(0xFFC8E9FF),
                topLeft = Offset(left + mw * 0.42f, top + mh * 0.17f),
                size = Size(mw * 0.16f, mh * 0.16f),
                cornerRadius = CornerRadius(mw * 0.08f, mw * 0.08f)
            )
        }
    }
}

@Composable
internal fun TopAppHeader(
    connected: Boolean,
    statusLabel: String,
    onStatusClick: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(AppColors.HeaderBg)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMouseLogo(modifier = Modifier.size(28.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Mobile Mouse",
                    color = AppColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onStatusClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val dotColor = if (connected) AppColors.ConnectedGreen else AppColors.DisconnectedRed
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .background(dotColor.copy(alpha = 0.28f), CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(dotColor, CircleShape)
                    )
                }
                Spacer(Modifier.width(7.dp))
                Text(
                    text = if (connected) "Connected" else statusLabel,
                    color = if (connected) Color(0xFF42EB6D) else Color(0xFFFCA5A5),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(AppColors.Divider)
        )
    }
}

@Composable
internal fun BottomNavBar(
    currentMode: Mode,
    onSelectMode: (Mode) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(listOf(AppColors.NavBgTop, AppColors.NavBgBottom))
            )
            .navigationBarsPadding()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(AppColors.Divider)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Mode.entries.forEach { item ->
                val selected = currentMode == item
                val interactionSource = remember { MutableInteractionSource() }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelectMode(item) }
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier.size(30.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selected) {
                            Canvas(modifier = Modifier.size(32.dp)) {
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            AppColors.AccentBlue.copy(alpha = 0.35f),
                                            Color.Transparent
                                        )
                                    )
                                )
                            }
                        }
                        NavTabIcon(mode = item, selected = selected, modifier = Modifier.size(24.dp))
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = item.label,
                        color = if (selected) Color(0xFF44A2FF) else AppColors.TextMuted,
                        fontSize = 11.5.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(28.dp)
                            .height(2.5.dp)
                            .background(
                                color = if (selected) AppColors.AccentBlue else Color.Transparent,
                                shape = RoundedCornerShape(2.dp)
                            )
                    )
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(mode: Mode, selected: Boolean, modifier: Modifier = Modifier) {
    val activeFill = Color(0xFF2896FF)
    val idleStroke = AppColors.TextMuted
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.085f
        when (mode) {
            Mode.MOUSE -> {
                val mw = w * 0.56f
                val mh = h * 0.86f
                val left = (w - mw) / 2f
                val top = (h - mh) / 2f
                if (selected) {
                    drawRoundRect(
                        color = activeFill,
                        topLeft = Offset(left, top),
                        size = Size(mw, mh),
                        cornerRadius = CornerRadius(mw / 2f, mw / 2f)
                    )
                    drawLine(
                        color = AppColors.NavBgTop,
                        start = Offset(w / 2f, top + mh * 0.14f),
                        end = Offset(w / 2f, top + mh * 0.38f),
                        strokeWidth = stroke * 1.15f,
                        cap = StrokeCap.Round
                    )
                } else {
                    drawRoundRect(
                        color = idleStroke,
                        topLeft = Offset(left, top),
                        size = Size(mw, mh),
                        cornerRadius = CornerRadius(mw / 2f, mw / 2f),
                        style = Stroke(width = stroke)
                    )
                    drawLine(
                        color = idleStroke,
                        start = Offset(left, top + mh * 0.42f),
                        end = Offset(left + mw, top + mh * 0.42f),
                        strokeWidth = stroke * 0.85f
                    )
                    drawLine(
                        color = idleStroke,
                        start = Offset(w / 2f, top),
                        end = Offset(w / 2f, top + mh * 0.42f),
                        strokeWidth = stroke * 0.85f
                    )
                }
            }

            Mode.TYPE -> {
                val kw = w * 0.88f
                val kh = h * 0.68f
                val left = (w - kw) / 2f
                val top = (h - kh) / 2f
                if (selected) {
                    drawRoundRect(
                        color = activeFill,
                        topLeft = Offset(left, top),
                        size = Size(kw, kh),
                        cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
                    )
                    // Dark key dots inside active pill
                    val dotColor = AppColors.NavBgTop
                    for (col in 0..3) {
                        val dx = left + kw * (0.20f + col * 0.20f)
                        drawCircle(dotColor, radius = w * 0.045f, center = Offset(dx, top + kh * 0.34f))
                    }
                    drawLine(
                        color = dotColor,
                        start = Offset(left + kw * 0.26f, top + kh * 0.68f),
                        end = Offset(left + kw * 0.74f, top + kh * 0.68f),
                        strokeWidth = stroke * 1.1f,
                        cap = StrokeCap.Round
                    )
                } else {
                    drawRoundRect(
                        color = idleStroke,
                        topLeft = Offset(left, top),
                        size = Size(kw, kh),
                        cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                        style = Stroke(width = stroke)
                    )
                    for (col in 0..2) {
                        val dx = left + kw * (0.26f + col * 0.24f)
                        drawCircle(idleStroke, radius = w * 0.04f, center = Offset(dx, top + kh * 0.36f))
                    }
                    drawLine(
                        color = idleStroke,
                        start = Offset(left + kw * 0.28f, top + kh * 0.68f),
                        end = Offset(left + kw * 0.72f, top + kh * 0.68f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round
                    )
                }
            }

            Mode.KEYBOARD -> {
                val color = if (selected) activeFill else idleStroke
                val cell = w * 0.20f
                val gap = w * 0.09f
                val startX = (w - (cell * 3 + gap * 2)) / 2f
                val startY = (h - (cell * 3 + gap * 2)) / 2f
                for (r in 0..2) {
                    for (c in 0..2) {
                        val rx = startX + c * (cell + gap)
                        val ry = startY + r * (cell + gap)
                        if (r == 2 && c == 1) continue
                        val cw = if (r == 2 && c == 0) cell * 2 + gap else cell
                        if (r == 2 && c == 0) {
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(rx, ry),
                                size = Size(cw, cell),
                                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                            )
                        } else if (!(r == 2 && c == 2)) {
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(rx, ry),
                                size = Size(cell, cell),
                                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                            )
                        } else {
                            drawRoundRect(
                                color = color,
                                topLeft = Offset(rx, ry),
                                size = Size(cell, cell),
                                cornerRadius = CornerRadius(w * 0.05f, w * 0.05f)
                            )
                        }
                    }
                }
            }

            Mode.SETTINGS -> {
                val color = if (selected) activeFill else idleStroke
                val cx = w / 2f
                val cy = h / 2f
                val outerR = w * 0.34f
                for (i in 0 until 8) {
                    rotate(degrees = i * 45f, pivot = Offset(cx, cy)) {
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(cx - w * 0.085f, cy - w * 0.44f),
                            size = Size(w * 0.17f, w * 0.22f),
                            cornerRadius = CornerRadius(w * 0.04f, w * 0.04f)
                        )
                    }
                }
                drawCircle(color = color, radius = outerR)
                drawCircle(color = AppColors.NavBgTop, radius = w * 0.16f)
            }
        }
    }
}

@Composable
internal fun TouchpadSurface(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 22.dp,
    filledCursor: Boolean = false,
    cursorScale: Float = 1f,
    sensitivity: Float = 1f,
    tapToClick: Boolean = true,
    onMove: (Float, Float) -> Unit,
    onTap: () -> Unit
) {
    val currentSensitivity by rememberUpdatedState(sensitivity)
    val currentTapToClick by rememberUpdatedState(tapToClick)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnTap by rememberUpdatedState(onTap)

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(cornerRadius),
        color = Color.Transparent,
        border = BorderStroke(1.dp, AppColors.CardBorder)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Dark blue gradient card surface
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(AppColors.CardTop, AppColors.CardMid, AppColors.CardBottom)
                    )
                )
                // Soft center radial ambient glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x55246EE8), Color(0x201B4D9E), Color.Transparent),
                        center = center,
                        radius = size.minDimension * 0.46f
                    )
                )

                // 4 subtle corner reticle brackets
                val inset = 18.dp.toPx()
                val arm = 18.dp.toPx()
                val bracketColor = Color(0xFF3E6BA3)
                val sw = 1.6.dp.toPx()
                drawCornerBrackets(inset, arm, bracketColor, sw)

                // Subtle ring halo around center cursor (stronger in Mouse mode)
                if (!filledCursor) {
                    drawCircle(
                        color = Color(0x1C7CC4FF),
                        radius = 48.dp.toPx() * cursorScale,
                        center = center,
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                }

                // Glowing tilted arrow cursor in center
                drawGlowingCursor(center, scale = cursorScale, filled = filledCursor)
            }

            // Preserve exact Android View MotionEvent handling for identical tracking physics
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    View(context).apply {
                        setBackgroundColor(0x00000000)
                        var lastX = 0f
                        var lastY = 0f
                        var moved = false
                        setOnTouchListener { _, event ->
                            when (event.actionMasked) {
                                MotionEvent.ACTION_DOWN -> {
                                    lastX = event.x
                                    lastY = event.y
                                    moved = false
                                }
                                MotionEvent.ACTION_MOVE -> {
                                    val dx = event.x - lastX
                                    val dy = event.y - lastY
                                    if (abs(dx) + abs(dy) > 2f) {
                                        moved = true
                                        currentOnMove(dx * currentSensitivity, dy * currentSensitivity)
                                    }
                                    lastX = event.x
                                    lastY = event.y
                                }
                                MotionEvent.ACTION_UP -> {
                                    if (!moved && currentTapToClick) {
                                        currentOnTap()
                                    }
                                }
                            }
                            true
                        }
                    }
                }
            )
        }
    }
}

private fun DrawScope.drawCornerBrackets(inset: Float, arm: Float, color: Color, strokeWidth: Float) {
    val w = size.width
    val h = size.height
    // Top-left
    drawLine(color, Offset(inset, inset), Offset(inset + arm, inset), strokeWidth)
    drawLine(color, Offset(inset, inset), Offset(inset, inset + arm), strokeWidth)
    // Top-right
    drawLine(color, Offset(w - inset - arm, inset), Offset(w - inset, inset), strokeWidth)
    drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + arm), strokeWidth)
    // Bottom-left
    drawLine(color, Offset(inset, h - inset - arm), Offset(inset, h - inset), strokeWidth)
    drawLine(color, Offset(inset, h - inset), Offset(inset + arm, h - inset), strokeWidth)
    // Bottom-right
    drawLine(color, Offset(w - inset - arm, h - inset), Offset(w - inset, h - inset), strokeWidth)
    drawLine(color, Offset(w - inset, h - inset - arm), Offset(w - inset, h - inset), strokeWidth)
}

private fun DrawScope.drawGlowingCursor(center: Offset, scale: Float, filled: Boolean) {
    val s = 18.dp.toPx() * scale
    val tip = Offset(center.x - s * 0.45f, center.y - s * 0.65f)
    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(tip.x + s * 1.15f, tip.y + s * 0.78f)
        lineTo(tip.x + s * 0.62f, tip.y + s * 0.84f)
        lineTo(tip.x + s * 0.86f, tip.y + s * 1.32f)
        lineTo(tip.x + s * 0.60f, tip.y + s * 1.44f)
        lineTo(tip.x + s * 0.35f, tip.y + s * 0.96f)
        lineTo(tip.x + s * 0.04f, tip.y + s * 1.24f)
        close()
    }

    // Outer glow aura
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x663B9CFF), Color(0x1E2563EB), Color.Transparent),
            center = center,
            radius = s * 2.4f
        )
    )

    if (filled) {
        drawPath(
            path = path,
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFF7DD3FC), Color(0xFF2B84FF)),
                start = tip,
                end = Offset(tip.x + s, tip.y + s * 1.4f)
            )
        )
        drawPath(
            path = path,
            color = Color(0xFFBBEBFF),
            style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round)
        )
    } else {
        drawPath(
            path = path,
            color = Color(0xFF0E2954)
        )
        drawPath(
            path = path,
            color = Color(0xFF8BE2FF),
            style = Stroke(width = 2.4.dp.toPx(), join = StrokeJoin.Round)
        )
    }
}

@Composable
internal fun MouseModeScreen(
    transport: AgentTransport,
    sensitivity: Float,
    scrollSpeed: Float,
    tapToClick: Boolean,
    naturalScroll: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        TouchpadSurface(
            modifier = Modifier.fillMaxWidth().weight(1f),
            cornerRadius = 22.dp,
            filledCursor = false,
            cursorScale = 1.05f,
            sensitivity = sensitivity,
            tapToClick = tapToClick,
            onMove = { dx, dy -> transport.sendMove(dx, dy) },
            onTap = { transport.leftClick() }
        )

        Row(
            modifier = Modifier.fillMaxWidth().height(152.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MouseButtonCard(
                label = "Left",
                isLeft = true,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onPressDown = { transport.send("LEFT_DOWN") },
                onPressUp = { transport.send("LEFT_UP") }
            )

            ScrollWheelCard(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                scrollSpeed = scrollSpeed,
                naturalScroll = naturalScroll,
                onScroll = { dy -> transport.scroll(dy) }
            )

            MouseButtonCard(
                label = "Right",
                isLeft = false,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                onPressDown = { transport.send("RIGHT_DOWN") },
                onPressUp = { transport.send("RIGHT_UP") }
            )
        }
    }
}

@Composable
private fun MouseButtonCard(
    label: String,
    isLeft: Boolean,
    modifier: Modifier = Modifier,
    onPressDown: () -> Unit,
    onPressUp: () -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val currentDown by rememberUpdatedState(onPressDown)
    val currentUp by rememberUpdatedState(onPressUp)

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    pressed = true
                    currentDown()
                    waitForUpOrCancellation()
                    pressed = false
                    currentUp()
                }
            },
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, if (pressed) AppColors.AccentBlue else AppColors.ButtonBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        if (pressed) listOf(AppColors.ButtonPressed, AppColors.ButtonTop)
                        else listOf(AppColors.ButtonTop, AppColors.ButtonBottom)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Canvas(modifier = Modifier.width(30.dp).height(44.dp)) {
                    val w = size.width
                    val h = size.height
                    val stroke = 2.dp.toPx()
                    val splitY = h * 0.44f
                    val r = w / 2f

                    // Filled left or right click quadrant
                    val fillPath = Path().apply {
                        if (isLeft) {
                            moveTo(w / 2f, 0f)
                            arcTo(
                                rect = androidx.compose.ui.geometry.Rect(0f, 0f, w, w),
                                startAngleDegrees = -90f,
                                sweepAngleDegrees = -90f,
                                forceMoveTo = false
                            )
                            lineTo(0f, splitY)
                            lineTo(w / 2f, splitY)
                            close()
                        } else {
                            moveTo(w / 2f, 0f)
                            arcTo(
                                rect = androidx.compose.ui.geometry.Rect(0f, 0f, w, w),
                                startAngleDegrees = -90f,
                                sweepAngleDegrees = 90f,
                                forceMoveTo = false
                            )
                            lineTo(w, splitY)
                            lineTo(w / 2f, splitY)
                            close()
                        }
                    }
                    drawPath(fillPath, color = Color(0xFFEAF2FC))

                    // Mouse capsule outline & divider lines
                    drawRoundRect(
                        color = Color(0xFFEAF2FC),
                        topLeft = Offset.Zero,
                        size = Size(w, h),
                        cornerRadius = CornerRadius(r, r),
                        style = Stroke(width = stroke)
                    )
                    drawLine(
                        color = Color(0xFFEAF2FC),
                        start = Offset(0f, splitY),
                        end = Offset(w, splitY),
                        strokeWidth = stroke
                    )
                    drawLine(
                        color = Color(0xFFEAF2FC),
                        start = Offset(w / 2f, 0f),
                        end = Offset(w / 2f, splitY),
                        strokeWidth = stroke
                    )
                }
                Spacer(Modifier.height(14.dp))
                Text(
                    text = label,
                    color = AppColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun ScrollWheelCard(
    modifier: Modifier = Modifier,
    scrollSpeed: Float,
    naturalScroll: Boolean,
    onScroll: (Float) -> Unit
) {
    var wheelPhase by remember { mutableFloatStateOf(0f) }
    var scrollAccum by remember { mutableFloatStateOf(0f) }
    val currentSpeed by rememberUpdatedState(scrollSpeed)
    val currentNatural by rememberUpdatedState(naturalScroll)
    val currentOnScroll by rememberUpdatedState(onScroll)

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                detectVerticalDragGestures { _, dragAmount ->
                    wheelPhase = (wheelPhase + dragAmount) % 24f
                    val signed = if (currentNatural) -dragAmount else dragAmount
                    scrollAccum += signed * currentSpeed
                    val intDelta = scrollAccum.toInt()
                    if (intDelta != 0) {
                        scrollAccum -= intDelta
                        currentOnScroll(intDelta.toFloat())
                    }
                }
            },
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, AppColors.ButtonBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF142238), Color(0xFF0C1524)))),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Up chevron above scroll drum
                Canvas(modifier = Modifier.size(16.dp, 8.dp)) {
                    val p = Path().apply {
                        moveTo(2.dp.toPx(), size.height - 1.dp.toPx())
                        lineTo(size.width / 2f, 1.dp.toPx())
                        lineTo(size.width - 2.dp.toPx(), size.height - 1.dp.toPx())
                    }
                    drawPath(p, color = Color(0xFFD6E6FA), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }

                // 3D Metallic Knurled Cylindrical Wheel with Blue Side Glow
                Canvas(modifier = Modifier.width(66.dp).height(94.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f

                    // Electric blue side glow behind wheel
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color(0x881E78FF), Color(0x331554C4), Color.Transparent),
                            center = Offset(cx, cy),
                            radius = size.width * 0.56f
                        )
                    )

                    // Recessed dark slot bezel
                    val slotW = 44.dp.toPx()
                    val slotH = 88.dp.toPx()
                    val slotLeft = cx - slotW / 2f
                    val slotTop = cy - slotH / 2f
                    drawRoundRect(
                        color = Color(0xFF070E19),
                        topLeft = Offset(slotLeft, slotTop),
                        size = Size(slotW, slotH),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                    )
                    drawRoundRect(
                        color = Color(0xFF3E8CFF),
                        topLeft = Offset(slotLeft, slotTop),
                        size = Size(slotW, slotH),
                        cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                        style = Stroke(width = 1.3.dp.toPx())
                    )

                    // 3D Cylindrical silver wheel drum
                    val wheelW = 32.dp.toPx()
                    val wheelH = 74.dp.toPx()
                    val wheelLeft = cx - wheelW / 2f
                    val wheelTop = cy - wheelH / 2f
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.00f to Color(0xFF1F2836),
                                0.14f to Color(0xFF5D6B7E),
                                0.36f to Color(0xFFB5C3D4),
                                0.50f to Color(0xFFE4ECF7),
                                0.68f to Color(0xFF8C9BB0),
                                0.88f to Color(0xFF364354),
                                1.00f to Color(0xFF171E29)
                            ),
                            startY = wheelTop,
                            endY = wheelTop + wheelH
                        ),
                        topLeft = Offset(wheelLeft, wheelTop),
                        size = Size(wheelW, wheelH),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )

                    // Subtle side rim shading for 3D cylinder curvature
                    drawRoundRect(
                        brush = Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to Color(0x55060B12),
                                0.22f to Color.Transparent,
                                0.78f to Color.Transparent,
                                1.0f to Color(0x55060B12)
                            ),
                            startX = wheelLeft,
                            endX = wheelLeft + wheelW
                        ),
                        topLeft = Offset(wheelLeft, wheelTop),
                        size = Size(wheelW, wheelH),
                        cornerRadius = CornerRadius(8.dp.toPx(), 8.dp.toPx())
                    )

                    // Knurled grip ridges scrolling with wheelPhase
                    val pitch = 6.dp.toPx()
                    val phase = ((wheelPhase % pitch) + pitch) % pitch
                    var ry = wheelTop + 6.dp.toPx() + phase * 0.4f
                    var rowIdx = 0
                    while (ry < wheelTop + wheelH - 18.dp.toPx()) {
                        val normY = (ry - wheelTop) / wheelH
                        val ridgeAlpha = (1f - abs(normY - 0.5f) * 1.4f).coerceIn(0.18f, 0.55f)
                        val offsetCol = if (rowIdx % 2 == 0) 0f else 2.5.dp.toPx()
                        var rx = wheelLeft + 4.dp.toPx() + offsetCol
                        while (rx < wheelLeft + wheelW - 4.dp.toPx()) {
                            drawCircle(
                                color = Color(0xFF161F2C).copy(alpha = ridgeAlpha),
                                radius = 1.15.dp.toPx(),
                                center = Offset(rx, ry)
                            )
                            rx += 5.dp.toPx()
                        }
                        ry += pitch
                        rowIdx++
                    }

                    // Bottom glowing blue triangle inside lower wheel face
                    val triCy = wheelTop + wheelH - 8.dp.toPx()
                    val tri = Path().apply {
                        moveTo(cx - 5.5.dp.toPx(), triCy - 3.dp.toPx())
                        lineTo(cx + 5.5.dp.toPx(), triCy - 3.dp.toPx())
                        lineTo(cx, triCy + 4.dp.toPx())
                        close()
                    }
                    drawPath(tri, color = Color(0xFF1E78FF))
                    drawPath(tri, color = Color(0xFF8BE2FF), style = Stroke(width = 1.2.dp.toPx(), join = StrokeJoin.Round))
                }

                Text(
                    text = "Scroll",
                    color = AppColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}
