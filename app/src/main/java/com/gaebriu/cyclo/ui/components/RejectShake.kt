package com.gaebriu.cyclo.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import com.gaebriu.cyclo.ui.theme.CycloSprings

/**
 * A recusa da caixa da idade (tap-to-write-box-age: um valor fora de 5–100) e de uma mensagem repetida
 * ([CycloMessageBar]): um abanão horizontal curto que vai morrendo (dp). O háptico
 * ([com.gaebriu.cyclo.ui.haptics.CycloHaptics.reject]) toca quem chama.
 *
 * Cyclo 3.2.3: um empurrão numa mola ([CycloSprings.Shake]) em vez de cinco pontos marcados: os mesmos
 * ~8 dp para a esquerda primeiro e ~0,35 s, mas cada oscilação nasce da anterior (morre como uma
 * coisa física, sem a esquina de cada ponto). Um segundo toque a meio continua do sítio onde está.
 */
internal suspend fun Animatable<Float, AnimationVector1D>.playRejectShake() {
    animateTo(0f, CycloSprings.Shake.float, initialVelocity = -ShakeKickDpPerSecond)
}

/** O empurrão do abanão (dp/s): dá ~8 dp no primeiro balanço, como antes. */
private const val ShakeKickDpPerSecond = 600f
