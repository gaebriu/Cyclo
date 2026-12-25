package com.gaebriu.cyclo.data

/**
 * Os botões que se podem pôr no cartão das rotinas guardadas (Cyclo 3.4.2, Settings - Card buttons
 * 8165:118), pela ordem em que aparecem no menu do more-b (de cima para baixo, 8151:272; fixa: só no
 * cartão se muda a ordem). Guardam-se pelo nome.
 */
enum class CardAction { Edit, AddWidget, AddToClock, Archive, Remove }

/** Quantos lugares tem o cartão, sem contar o botão de ligar e desligar. */
const val CardButtonSlots = 2

/** Os de sempre. É também o que "Restore defaults" repõe. */
val DefaultCardButtons: List<CardAction> = listOf(CardAction.Remove, CardAction.Edit)

/** [names] só valem inteiros: dois botões conhecidos e diferentes. Senão, os de omissão. */
fun parseCardButtons(names: List<String>): List<CardAction> {
    val actions = names.mapNotNull { name -> CardAction.entries.firstOrNull { it.name == name } }
    return if (names.size == CardButtonSlots && actions.distinct().size == CardButtonSlots) actions else DefaultCardButtons
}

/** O menu do more-b: o que não está no cartão ([card]; null = lugar vazio), sempre pela mesma ordem. */
fun menuActions(card: List<CardAction?>): List<CardAction> = CardAction.entries.filter { it !in card }

/** Os botões do cartão que também vão no Routine Widget, pela ordem do cartão. */
fun widgetActions(card: List<CardAction>): List<CardAction> =
    card.filter { it == CardAction.Edit || it == CardAction.AddToClock }
