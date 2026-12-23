package com.gaebriu.cyclo.ui.effects

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.setValue
import androidx.compose.ui.MotionDurationScale
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.BlendMode

/**
 * Estado dos efeitos visuais.
 *
 * - blurEnabled: se o aparelho desenha desfoques (segundo o Android; hoje sempre verdadeiro). Vale
 *   para os desfoques que fazem parte das animações (letras a aparecer, números a rolar, menus a
 *   abrir) e para o loading-data. O desfoque do ecrã que recua quando outro sobe por cima (Feed por
 *   baixo das definições ou do editor, Introduction 0 por baixo do 1) é uma textura avançada desde
 *   a Beta 2.4: usa [textures].
 * - animationsEnabled: as animações completas. Falso com o "Reduce motion" das definições ligado ou
 *   com as animações do sistema desligadas ([MotionScale]): valem as versões reduzidas (fades no
 *   sítio, sem deslizar, crescer nem ressaltar), que tocam na mesma com a escala do sistema a 0.
 * - textures: "Advanced textures" (definições, Performance). Ligadas, o desenho completo do Figma:
 *   desfoques de fundo das superfícies de vidro, desfoque progressivo das bordas e misturas
 *   Luminosity. Desligadas, o desenho simplificado: sem desfoque de fundo (exceto o loading-data),
 *   o desfoque progressivo dá lugar a um gradiente #010101, e as misturas Luminosity passam a
 *   normais. Os movimentos, as molas e os tempos são os mesmos nos dois casos. Use [textures].
 */
@Immutable
data class VisualEffects(
    val blurEnabled: Boolean = true,
    val animationsEnabled: Boolean = true,
    val advancedTextures: Boolean = true,
) {
    /** Se as texturas avançadas (desfoque de fundo, desfoque progressivo, Luminosity) se desenham. */
    val textures: Boolean get() = blurEnabled && advancedTextures

    /** A mistura de um elemento que no Figma está em Luminosity: normal sem as texturas avançadas. */
    val luminosity: BlendMode get() = if (textures) BlendMode.Luminosity else BlendMode.SrcOver
}

val LocalVisualEffects = staticCompositionLocalOf { VisualEffects() }

@Composable
fun ProvideVisualEffects(motion: MotionScale? = null, content: @Composable () -> Unit) {
    val blurEnabled by rememberBlurEnabled()
    CompositionLocalProvider(
        LocalVisualEffects provides VisualEffects(blurEnabled, animationsEnabled = motion?.systemEnabled ?: true),
        content = content,
    )
}

/**
 * Os desfoques da app (RenderEffect) funcionam em qualquer aparelho com Android 12 ou superior.
 *
 * NÃO usar WindowManager.isCrossWindowBlurEnabled para isto: essa API só diz se o sistema
 * desfoca JANELAS (diálogos, fundos de janela) e devolve falso em muitos aparelhos,
 * incluindo Samsung. Foi o que escondia os brilhos roxos e os desfoques no S24.
 *
 * A definição "Reduzir transparência e desfocagem" da Samsung (Definições > Acessibilidade >
 * Melhorias de visão) ainda NÃO é lida, porque falta descobrir a chave do sistema onde é guardada.
 * Quando a tivermos, é só ligá-la aqui.
 */
@Composable
private fun rememberBlurEnabled(): State<Boolean> = remember { mutableStateOf(true) }

/**
 * O relógio das animações da app (Cyclo 3.4.1). Segue a escala do sistema, ao vivo, exceto a 0
 * ("Remover animações"): aí o Compose saltava tudo para o fim, também os fades. A escala passa a 1 e
 * [systemEnabled] a falso: tocam as versões reduzidas, em vez de nenhuma.
 */
@Stable
class MotionScale(private val resolver: ContentResolver) : MotionDurationScale {
    private var system by mutableFloatStateOf(animatorScale(resolver))

    /** Falso com as animações do sistema desligadas. */
    val systemEnabled: Boolean get() = system > 0f

    override val scaleFactor: Float get() = if (system > 0f) system else 1f

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            system = animatorScale(resolver)
        }
    }

    fun start() = resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)

    fun stop() = resolver.unregisterContentObserver(observer)
}

/** A escala de animações do sistema (0 = desligadas). */
fun animatorScale(resolver: ContentResolver): Float =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
