package com.gaebriu.cyclo.ui.theme

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * O Figma mede o desfoque com o dobro da escala do Android (e do CSS):
 * um desfoque de 63 no Figma equivale a um raio de 31,5 no Android.
 * Os valores do design entram sempre por aqui, tal como estão no Figma.
 */
fun Density.figmaBlurPx(figmaRadius: Float): Float = figmaRadius / 2f * density

/**
 * O raio a dar ao BlurEffect / RenderEffect para o desfoque do Figma ficar com a MESMA força.
 *
 * O Figma (como o CSS) mede o desfoque pelo desvio-padrão: 39 no Figma = backdrop-filter
 * blur(19,5 px) = sigma de 19,5 dp. O Android recebe um raio e converte-o em sigma
 * (HWUI, Blur::convertRadiusToSigma: sigma = 0,57735 × raio + 0,5 px). Por isso [figmaBlurPx]
 * dado diretamente ao BlurEffect sai com cerca de 58 % do sigma do Figma; aqui inverte-se a
 * conversão. Usado pelos menus que têm de ter o desfoque exato do Figma
 * (action-menu-when-to-show e action-menu-big-choose-days, beta-1.4).
 */
fun Density.figmaBlurRadiusExact(figmaRadius: Float): Float {
    val sigma = figmaRadius / 2f * density
    return if (sigma <= 0.5f) 0f else (sigma - 0.5f) / BlurSigmaScale
}

/**
 * O raio do Modifier.blur com BlurRadiusSpec para dar a mesma força do BlurEffect com [figmaBlurPx]: o
 * shader do Compose usa sigma = raio / 2, e o do sistema 0,57735 × raio + 0,5 px.
 */
fun Density.composeBlurRadius(figmaRadius: Float): Dp =
    if (figmaRadius <= 0f) 0.dp else (2f * (BlurSigmaScale * figmaBlurPx(figmaRadius) + 0.5f)).toDp()

/** A constante do Android para passar de raio a sigma (1 / √3, HWUI Blur.cpp). */
private const val BlurSigmaScale = 0.57735f

/** Valores de desfoque tal como estão no Figma. */
object FigmaBlur {
    /** Brilho do topo do Introduction 0 (elipse "gradient with blur"). */
    const val Glow = 267f

    /** Letras do "Hello!" a aparecer: desfoque 9 a 0. */
    const val HelloReveal = 9f

    /** Títulos a aparecer (Introduction 1): desfoque 6 a 0. */
    const val TextReveal = 6f

    /** Ecrã que recua por baixo de outro (Introduction 0 enquanto o 1 sobe). */
    const val BackgroundRecede = 9f

    /** Brilho do topo do Feed e das rotinas guardadas ("fx background blur"): desfoque 267. */
    const val FeedGlow = 267f

    /** Barra de navegação e botões redondos de 72 dp: "background blur" 39 sobre o que passa por trás. */
    const val NavigationBar = 39f

    /** A caixa que ouve (describe-routine, 8186:574, e a caixa de texto, 8119:355): "background blur" 63. */
    const val Voice = 63f

    /** Menus, folhas, barra de baixo e caixa de pesquisa (undo-action, action-menu, search-box): 39. */
    const val Overlay = 39f

    /**
     * "fx progressive-blur-top" e "-bottom" do Feed, das rotinas guardadas e das definições:
     * desfoque progressivo de 39 na borda do ecrã até 0 na borda de dentro (redesign 3.4), igual em
     * todas as faixas.
     */
    const val EdgeProgressive = 39f


    /** Menus (action-menu) a abrir e a fechar: desfoque 6 a 0, como os títulos a aparecer. */
    const val MenuReveal = 6f

    /** Números do contador da cafeína a rolar: desfoque 6 no início e no fim do movimento. */
    const val CounterRoll = 6f
}
