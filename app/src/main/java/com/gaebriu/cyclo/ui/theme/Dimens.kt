package com.gaebriu.cyclo.ui.theme

import androidx.compose.ui.unit.dp

object CycloDimens {
    val ScreenMargin = 24.dp
    val CornerRadius = 24.dp
    val Spacing = 15.dp

    /** Botões redondos grandes (close-b, back-b, next-b, done-b e o "+" da barra): 72 dp, ícone de 24. */
    val RoundButtonSize = 72.dp

    /** Altura dos botões e das linhas (done-b, when-to-show-b, reminders): 49 dp. */
    val RowHeight = 49.dp

    /** Por cima e por baixo do texto das linhas e das caixas: só conta quando ele passa a duas linhas. */
    val RowTextVertical = 12.dp

    /** Altura da barra de navegação do frame do Figma; é o mínimo que reservamos em baixo. */
    val MinBottomInset = 48.dp

    /** Botão redondo dos cartões: o círculo tem 39 dp, mas a zona de toque tem 48 dp. */
    val CircleButtonSize = 39.dp
    val TouchTarget = 48.dp

    /** Caixas de texto (tap-to-write-box, search-box) e a barra undo-action. */
    val InputHeight = 54.dp
    val InputRadius = 15.dp

    /** O topo do que abre cada ecrã (progress-bar, cabeçalhos, search-box), num ecrã com 24 dp de barra de estado. */
    val HeaderTop = 63.dp
}
