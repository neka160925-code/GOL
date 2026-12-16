package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf

/**
 * Un único estado de pulso compartido a nivel de pantalla/app para todos los
 * indicadores EN VIVO. Leer [State.value] dentro de `Modifier.graphicsLayer { alpha = ... }`
 * evita recomposiciones por frame y elimina docenas de animaciones individuales en scroll.
 */
val LocalSharedLivePulse = compositionLocalOf<State<Float>> {
    mutableFloatStateOf(1f)
}

@Composable
fun ProvideSharedLivePulse(content: @Composable () -> Unit) {
    val transition = rememberInfiniteTransition(label = "tactiq_shared_live_pulse")
    val pulseState = transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tactiq_shared_live_alpha"
    )
    CompositionLocalProvider(LocalSharedLivePulse provides pulseState) {
        content()
    }
}
