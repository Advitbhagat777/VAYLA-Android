package com.vayla.assistant.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vayla.assistant.data.AssistantStatus

@Composable
fun VaylaMascot(
    status: AssistantStatus,
    size: Dp = 112.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "vayla_mascot")
    val floatOffset by transition.animateFloat(
        initialValue = -3f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(
            animation = tween(2200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "float"
    )
    val glowPulse by transition.animateFloat(
        initialValue = 0.6f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = when (status) {
                    AssistantStatus.LISTENING -> 500
                    AssistantStatus.THINKING -> 700
                    AssistantStatus.STREAMING -> 400
                    AssistantStatus.SPEAKING -> 450
                    else -> 1800
                }
            ),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow"
    )

    val accentCyan = when (status) {
        AssistantStatus.LISTENING -> Color(0xFF38BDF8)
        AssistantStatus.THINKING -> Color(0xFF22D3EE)
        AssistantStatus.STREAMING -> Color(0xFF00E5FF)
        AssistantStatus.SPEAKING -> Color(0xFF00E5FF)
        AssistantStatus.OFFLINE_ONLY -> Color(0xFF60A5FA)
        AssistantStatus.READY -> Color(0xFF00E5FF)
    }

    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cy = h * 0.52f + floatOffset
        val cx = w * 0.5f

        // Ambient glow behind head
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(accentCyan.copy(alpha = 0.25f * glowPulse), Color.Transparent),
                center = Offset(cx, cy),
                radius = w * 0.48f
            ),
            radius = w * 0.48f,
            center = Offset(cx, cy)
        )

        // Antenna
        val headTop = cy - h * 0.24f
        drawLine(
            color = accentCyan,
            start = Offset(cx, headTop),
            end = Offset(cx, headTop - h * 0.12f),
            strokeWidth = w * 0.032f,
            cap = StrokeCap.Round
        )
        drawCircle(
            color = accentCyan.copy(alpha = 0.35f * glowPulse),
            radius = w * 0.07f,
            center = Offset(cx, headTop - h * 0.14f)
        )
        drawCircle(
            color = accentCyan,
            radius = w * 0.042f,
            center = Offset(cx, headTop - h * 0.14f)
        )

        // Ear pods
        val podW = w * 0.07f
        val podH = h * 0.18f
        drawRoundRect(
            color = Color(0xFF00B8D9),
            topLeft = Offset(cx - w * 0.36f, cy - podH / 2f),
            size = Size(podW, podH),
            cornerRadius = CornerRadius(podW / 2f, podW / 2f)
        )
        drawRoundRect(
            color = Color(0xFF00B8D9),
            topLeft = Offset(cx + w * 0.29f, cy - podH / 2f),
            size = Size(podW, podH),
            cornerRadius = CornerRadius(podW / 2f, podW / 2f)
        )

        // Rounded white robot head
        val headW = w * 0.60f
        val headH = h * 0.48f
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color(0xFFFFFFFF), Color(0xFFDCEBFF))
            ),
            topLeft = Offset(cx - headW / 2f, cy - headH / 2f),
            size = Size(headW, headH),
            cornerRadius = CornerRadius(w * 0.16f, w * 0.16f)
        )

        // Dark visor
        val visorW = headW * 0.80f
        val visorH = headH * 0.54f
        drawRoundRect(
            color = Color(0xFF061124),
            topLeft = Offset(cx - visorW / 2f, cy - visorH * 0.58f),
            size = Size(visorW, visorH),
            cornerRadius = CornerRadius(w * 0.09f, w * 0.09f)
        )

        // Glowing blue LED eyes
        val eyeY = cy - visorH * 0.08f
        val eyeDx = visorW * 0.22f
        val eyeRadius = w * 0.062f
        listOf(cx - eyeDx, cx + eyeDx).forEach { eyeX ->
            drawCircle(
                color = accentCyan.copy(alpha = 0.35f * glowPulse),
                radius = eyeRadius * 1.45f,
                center = Offset(eyeX, eyeY)
            )
            drawCircle(
                color = accentCyan,
                radius = eyeRadius,
                center = Offset(eyeX, eyeY)
            )
            drawCircle(
                color = Color(0xFFE6FAFF),
                radius = eyeRadius * 0.36f,
                center = Offset(eyeX - eyeRadius * 0.26f, eyeY - eyeRadius * 0.26f)
            )
        }

        // Friendly smile arc
        drawArc(
            color = Color(0xFF0284C7),
            startAngle = 20f,
            sweepAngle = 140f,
            useCenter = false,
            topLeft = Offset(cx - w * 0.07f, cy + headH * 0.18f),
            size = Size(w * 0.14f, h * 0.08f),
            style = Stroke(width = w * 0.024f, cap = StrokeCap.Round)
        )
    }
}
