package com.gaebriu.cyclo.widget

import kotlin.math.min

/**
 * Onde fica cada coisa no Routine Widget (Cyclo 3.4.5, Componentes 5: 8186:238, 396, 305, 358, 8204:39 e 8204:23), em
 * unidades do Figma. É um só cartão com seis desenhos: 4 x 2, 4 x 1, 3 x 2, 3 x 1, 2 x 2 e 2 x 1. O fundo ocupa sempre o espaço todo que
 * o lançador dá e o conteúdo fica preso às margens (texto à esquerda, botões à direita e em baixo), com uma só
 * escala: nada se deforma, e não sobra moldura à volta como até à 3.4.2. A escala vem da largura das colunas e é
 * a mesma nos seis: ao encolher o widget, as letras, os botões e o raio dos cantos ficam do mesmo tamanho.
 *
 * @property width a largura do cartão, já em unidades do Figma (pelo menos a do desenho).
 * @property tall duas linhas, com a repetição; senão, só o nome e a hora.
 * @property columns 4, 3 ou 2. Só o 4 x 2 tem separador; nos outros, a hora e a repetição sobem 15.
 * @property scale dp por unidade do Figma.
 */
internal data class RoutineWidgetLayout(val width: Float, val height: Float, val tall: Boolean, val columns: Int, val scale: Float) {
    val separator = tall && columns == 4

    /** Quantos botões do cartão cabem ao lado da pausa. Se houver mais, ficam os últimos da ordem dele. */
    val maxActions = when {
        columns == 4 || columns == 3 && tall -> 2
        columns == 3 || tall -> 1
        else -> 0
    }

    val nameTop = if (tall) Inset else (height - LineBlock) / 2f
    val wakeTop = if (separator) 64f else nameTop + 34f
    val repeatTop = if (columns == 4) 98f else 83f
    val buttonsTop = if (tall) height - Inset - WidgetCanvas.ButtonSize else (height - WidgetCanvas.ButtonSize) / 2f
    val buttonsBottom = height - buttonsTop - WidgetCanvas.ButtonSize
    val toggleLeft = width - Inset - WidgetCanvas.ButtonSize

    /** A distância à direita do cartão de um botão que começa em [left]. */
    fun fromRight(left: Float) = width - left - WidgetCanvas.ButtonSize

    /**
     * A folga da zona de toque à volta de um botão de 39: 48 dp no total, ou o que couber sem tocar na do
     * botão ao lado (com o widget muito pequeno).
     */
    val touchOutset = (MinTouchDp / scale - WidgetCanvas.ButtonSize).div(2f).coerceIn(4.5f, ButtonGap / 2f)

    /** Onde começa o botão [index] de [count], encostados à pausa sem buracos. */
    fun actionLeft(index: Int, count: Int) = toggleLeft - (WidgetCanvas.ButtonSize + ButtonGap) * (count - index)

    /** Até onde vai o texto com [actions] botões ao lado da pausa: numa linha só, acaba 15 antes do primeiro. */
    fun textRight(actions: Int) = if (tall) width - Inset else actionLeft(0, actions) - Inset

    /** O mesmo para a hora, que nunca se corta: numa linha só, pode ir até ao botão ("06:00 AM" no 2 x 1). */
    fun wakeRight(actions: Int) = if (tall) width - Inset else actionLeft(0, actions)

    companion object {
        const val Inset = 15f
        private const val ButtonGap = 15f

        /** O nome e a hora, numa linha só: de 15 a 68. */
        private const val LineBlock = 53f
        private const val MinTouchDp = 48f

        /** A largura do desenho com 2, 3 e 4 colunas. */
        private val Widths = mapOf(2 to 165f, 3 to 255f, 4 to 345f)
        private const val TallHeight = 176f

        /**
         * A altura (em unidades do Figma) de que o conteúdo precisa. Só abaixo dela é que a altura manda na
         * escala; senão, uma linha um pouco mais baixa do que os 83 do Figma encolhia as letras.
         */
        private const val TallContent = 171f
        private const val ShortContent = 68f

        /** A partir de que largura (dp) há quatro colunas: entre as 3 (até 263) e as 4 de uma grelha de 5 (284) do Pixel. */
        private const val WideFrom = 276f

        /** A partir de que largura há três: entre as 2 de uma grelha de 4 (até 175) e as 3 de uma de 5 (210) do Pixel. */
        private const val ThreeFrom = 192f

        /**
         * O mesmo na One UI, que dá aos widgets mais dp do que os que ocupam: com 3 colunas passava dos 276 e
         * levava o desenho de 4, encolhido a 74 % (28/12/2026). As 4 colunas dela passam sempre dos 330.
         * shortcut: numa grelha de 5 da One UI, o 4 x 2 pode ficar só com a pausa; ver quando alguém a usar.
         */
        private const val WideFromOneUi = 330f

        /** POR MEDIR no Galaxy: calculado das capturas da 3.4.4 (cada coluna são 215 píxeis dos 803 do 4 x 2). */
        private const val ThreeFromOneUi = 240f
        private const val MinTallScale = 0.7f

        /** O desenho para um espaço de [widthDp] x [heightDp], num Samsung ([oneUi]) ou noutro telemóvel. */
        fun of(widthDp: Float, heightDp: Float, oneUi: Boolean = false): RoutineWidgetLayout {
            val columns = when {
                widthDp >= (if (oneUi) WideFromOneUi else WideFrom) -> 4
                widthDp >= (if (oneUi) ThreeFromOneUi else ThreeFrom) -> 3
                else -> 2
            }
            val tall = heightDp / TallHeight >= MinTallScale
            val scale = min(widthDp / Widths.getValue(columns), heightDp / if (tall) TallContent else ShortContent).coerceAtLeast(0.1f)
            return RoutineWidgetLayout(widthDp / scale, heightDp / scale, tall, columns, scale)
        }

        /** O 4 x 2 do Figma, à escala 1. */
        val Figma = of(345f, TallHeight)
    }
}
