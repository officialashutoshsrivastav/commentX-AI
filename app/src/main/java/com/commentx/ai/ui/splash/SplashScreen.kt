package com.commentx.ai.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.dp
import com.commentx.ai.ui.components.SparkleMark
import com.commentx.ai.ui.theme.Cx
import kotlinx.coroutines.delay

/** Minimal: the spark blooms, the name fades in, then we move on as soon as settings are loaded. */
@Composable
fun SplashScreen(ready: Boolean, onFinished: () -> Unit) {
    val appear = remember { Animatable(0f) }
    val readyState by rememberUpdatedState(ready)
    val finished by rememberUpdatedState(onFinished)

    LaunchedEffect(Unit) {
        appear.animateTo(1f, tween(900, easing = FastOutSlowInEasing))
        delay(500)
        while (!readyState) delay(50)
        finished()
    }

    val halo = rememberInfiniteTransition(label = "splashHalo")
    val haloScale by halo.animateFloat(0.9f, 1.25f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse), label = "haloScale")

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(120.dp).scale(haloScale).alpha(0.18f * appear.value)
                        .background(Cx.accent, CircleShape)
                )
                SparkleMark(
                    Modifier.scale(0.4f + 0.6f * appear.value).rotate(-90f * (1f - appear.value)).alpha(appear.value),
                    size = 64.dp, brush = Cx.accent,
                )
            }
            Text(
                "CommentX AI",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.alpha(appear.value),
            )
            Text(
                "Say something worth reading.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.alpha(appear.value),
            )
        }
    }
}
