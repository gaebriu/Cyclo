package com.gaebriu.cyclo.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.gaebriu.cyclo.R

val GoogleSans = FontFamily(
    Font(R.font.google_sans_medium, FontWeight.Medium),
    Font(R.font.google_sans_bold, FontWeight.Bold),
)

object CycloType {
    /** "header-big": Google Sans Bold 39. */
    val HeaderBig = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Bold,
        fontSize = 39.sp,
        color = CycloColors.TextPrimary,
    )

    /** "header-medium": Google Sans Bold 24, centrado. */
    val HeaderMedium = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        color = CycloColors.TextPrimary,
        textAlign = TextAlign.Center,
    )

    /** Texto corrido: Google Sans Medium 15, cinzento, centrado. */
    val Body = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = CycloColors.TextSecondary,
        textAlign = TextAlign.Center,
    )

    /** Números das caixas de hora e minuto: Google Sans Medium 24. */
    val Picker = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        color = CycloColors.TextPrimary,
        textAlign = TextAlign.Center,
    )

    /** Os dois pontos entre a hora e os minutos: Google Sans Medium 24. */
    val PickerColon = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 24.sp,
        color = CycloColors.TextPrimary,
        textAlign = TextAlign.Center,
    )

    /** Texto escrito na caixa do nome: Google Sans Medium 15, branco. */
    val Input = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = CycloColors.TextPrimary,
    )

    /** "Tap to write" e "Listening...": Google Sans Medium 15, cinzento. */
    val InputHint = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = CycloColors.TextSecondary,
    )

    /** Opção de um menu: Google Sans Medium 15, branco, alinhado à esquerda. */
    val MenuItem = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = CycloColors.TextPrimary,
    )

    /** Texto pequeno por baixo de uma opção de menu: Google Sans Medium 9, cinzento. */
    val MenuHint = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 9.sp,
        color = CycloColors.TextSecondary,
    )

    /** Título de uma folha ("Choose days"): Google Sans Bold 15, branco, centrado. */
    val SheetTitle = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = CycloColors.TextPrimary,
        textAlign = TextAlign.Center,
    )

    /** Botão de texto à direita da barra de baixo ("Undo", undo-b): Google Sans Medium 15, cinzento. */
    val MenuAction = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = CycloColors.TextSecondary,
    )

    /** Saudação do Feed ("Good afternoon", header-greetings): Google Sans Bold 24, branco, à esquerda. */
    val Greeting = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        color = CycloColors.TextPrimary,
    )

    /** Data por baixo da saudação: Google Sans Medium 15, cinzento. */
    val GreetingDate = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = CycloColors.TextSecondary,
    )

    /** Título de cada grupo do Feed ("To rise refreshed tomorrow:"): Google Sans Medium 15, cinzento, à esquerda. */
    val SectionLabel = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = CycloColors.TextSecondary,
    )

    /** Valores dentro dos cartões ("06:00", "Show just this once"): Google Sans Medium 15, branco. */
    val CardValue = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        color = CycloColors.TextPrimary,
    )

    /** Nomes e números dos cartões ("Routine 1", "08:45", "Intense exercise"): Google Sans Bold 15, branco. */
    val CardTitle = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = CycloColors.TextPrimary,
    )

    /** Texto dos botões: Google Sans Bold 15. */
    val Button = TextStyle(
        fontFamily = GoogleSans,
        fontWeight = FontWeight.Bold,
        fontSize = 15.sp,
        color = CycloColors.TextPrimary,
        textAlign = TextAlign.Center,
    )
}
