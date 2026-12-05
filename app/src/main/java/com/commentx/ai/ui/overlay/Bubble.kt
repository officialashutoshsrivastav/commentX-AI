package com.commentx.ai.ui.overlay

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.commentx.ai.ui.components.SparkleMark
import com.commentx.ai.ui.theme.Cx

/**
 * The floating bubble. 8dp of padding around [sizeDp] leaves room for the shadow and the pulse halo
 * (the service sizes its window as sizeDp + 16dp). Animations only exist while they are visible,
 * so an idle bubble with pulse disabled costs no frames.
 */
@Composable
fun BubbleContent(sizeDp: Int, pulse: Boolean, processing: Boolean) {
    Box(Modifier.padding(8.dp).size(sizeDp.dp), contentAlignment = Alignment.Center) {
        if (pulse && !processing) PulseHalo()
        Box(
            Modifier
                .matchParentSize()
                .shadow(8.dp, CircleShape)
                .background(Cx.accent, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            SparkleMark(size = (sizeDp * 0.46f).dp)
        }
        if (processing) SpinnerRing()
    }
}

@Composable
private fun BoxScope.PulseHalo() {
    val transition = rememberInfiniteTransition(label = "halo")
    val progress by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = FastOutSlowInEasing), RepeatMode.Restart),
        label = "haloProgress",
    )
    Box(
        Modifier
            .matchParentSize()
            .scale(1f + 0.35f * progress)
            .alpha(0.35f * (1f - progress))
            .background(Cx.Violet, CircleShape)
    )
}

@Composable
private fun SpinnerRing() {
    val transition = rememberInfiniteTransition(label = "spinner")
    val angle by transition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "angle",
    )
    Canvas(Modifier.fillMaxSize().rotate(angle)) {
        val stroke = 3.dp.toPx()
        drawArc(
            color = Color.White,
            startAngle = 0f,
            sweepAngle = 100f,
            useCenter = false,
            topLeft = Offset(stroke / 2, stroke / 2),
            size = Size(size.width - stroke, size.height - stroke),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}
