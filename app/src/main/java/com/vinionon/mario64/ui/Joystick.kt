package com.vinionon.mario64.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Joystick virtual: arraste dentro do círculo; solte = parado.
 * Retorna (forward, strafe) em -1..1, onde "para cima" = forward +1.
 * Compõe multitouch com outros controles (cada um tem seu próprio pointerInput).
 */
@Composable
fun VirtualJoystick(
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
    onChange: (forward: Float, strafe: Float) -> Unit
) {
    var knob by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(size)
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { _ -> knob = Offset.Zero },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val half = size.toPx() / 2f
                            val center = Offset(half, half)
                            var pos = center + knob + dragAmount
                            val vec = pos - center
                            val maxDist = half * 0.72f
                            val dist = kotlin.math.sqrt(vec.x * vec.x + vec.y * vec.y)
                            if (dist > maxDist) {
                                pos = center + vec / dist * maxDist
                            }
                            knob = pos - center
                            val nx = ((pos.x - center.x) / maxDist).coerceIn(-1f, 1f)
                            val ny = ((pos.y - center.y) / maxDist).coerceIn(-1f, 1f)
                            // Tela: y cresce para baixo → inverte para "cima = frente".
                            onChange(ny * -1f, nx)
                        },
                        onDragEnd = {
                            knob = Offset.Zero
                            onChange(0f, 0f)
                        },
                        onDragCancel = {
                            knob = Offset.Zero
                            onChange(0f, 0f)
                        }
                    )
                }
        ) {
            drawCircle(
                color = Color.White.copy(alpha = 0.20f),
                radius = this.size.minDimension / 2f
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.35f),
                radius = this.size.minDimension / 2f * 0.72f,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.80f),
                radius = this.size.minDimension / 2f * 0.22f,
                center = center + knob
            )
        }
    }
}
