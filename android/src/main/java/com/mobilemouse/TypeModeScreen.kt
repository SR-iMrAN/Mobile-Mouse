package com.mobilemouse

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

@Composable
internal fun TypeModeScreen(
    transport: AgentTransport,
    sensitivity: Float,
    tapToClick: Boolean,
    onSwitchMode: (Mode) -> Unit
) {
    val context = LocalContext.current
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    var nativeInput by remember { mutableStateOf<EditText?>(null) }
    var visibleText by remember { mutableStateOf("") }

    DisposableEffect(Unit) {
        val listener = ClipboardManager.OnPrimaryClipChangedListener {
            val text = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
            if (!text.isNullOrEmpty()) {
                transport.sendText(text)
            }
        }
        clipboard.addPrimaryClipChangedListener(listener)
        onDispose { clipboard.removePrimaryClipChangedListener(listener) }
    }

    LaunchedEffect(nativeInput) {
        nativeInput?.let {
            it.requestFocus()
            it.post {
                it.context.getSystemService(InputMethodManager::class.java)
                    ?.showSoftInput(it, InputMethodManager.SHOW_IMPLICIT)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(AppColors.BgTop, AppColors.BgBottom)))
    ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(Mode.MOUSE, Mode.TYPE, Mode.KEYBOARD, Mode.SETTINGS).forEach { item ->
                    androidx.compose.material3.Surface(
                        modifier = Modifier.weight(1f).height(34.dp).clickable { onSwitchMode(item) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(17.dp),
                        color = if (item == Mode.TYPE) AppColors.AccentBlue else AppColors.CardMid
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                            Text(item.label, color = Color.White, fontSize = 11.sp)
                        }
                    }
                }
            }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.48f)
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            TouchpadSurface(
                modifier = Modifier.fillMaxSize(),
                cornerRadius = 20.dp,
                filledCursor = true,
                cursorScale = 0.85f,
                sensitivity = sensitivity,
                tapToClick = tapToClick,
                onMove = { dx, dy -> transport.sendMove(dx, dy) },
                onTap = { transport.leftClick() }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.52f)
                .padding(horizontal = 12.dp)
                .padding(bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = visibleText.ifBlank { "Type here — text will appear on PC" },
                color = if (visibleText.isBlank()) AppColors.TextDim else AppColors.TextPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 42.dp)
                    .background(AppColors.CardMid, RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            )

            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                factory = { ctx ->
                    EditText(ctx).apply {
                        setText("")
                        visibility = View.VISIBLE
                        gravity = Gravity.CENTER_VERTICAL
                        isFocusable = true
                        isFocusableInTouchMode = true
                        setHint("Tap to type")
                        setTextColor(android.graphics.Color.WHITE)
                        setHintTextColor(android.graphics.Color.GRAY)
                        setBackgroundColor(android.graphics.Color.parseColor("#10253F"))
                        addTextChangedListener(object : TextWatcher {
                            private var previous = ""

                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {
                                previous = s?.toString().orEmpty()
                            }

                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}

                            override fun afterTextChanged(s: Editable?) {
                                val current = s?.toString().orEmpty()
                                if (current.length > previous.length) {
                                    val inserted = current.drop(previous.length)
                                    transport.sendText(inserted)
                                } else if (current.length < previous.length) {
                                    repeat(previous.length - current.length) { transport.keyTap(8) }
                                }
                                visibleText = current
                                previous = current
                            }
                        })
                        nativeInput = this
                    }
                }
            )
        }
    }
}
