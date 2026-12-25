package com.gaebriu.cyclo.ui.main

import androidx.annotation.StringRes
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths

/** O nome de cada botão (os menus e Settings - Card buttons, 8165:118). */
@get:StringRes
internal val CardAction.label: Int
    get() = when (this) {
        CardAction.Remove -> R.string.action_remove
        CardAction.Edit -> R.string.action_edit
        CardAction.AddWidget -> R.string.action_add_widget
        CardAction.AddToClock -> R.string.routine_add_to_clock
        CardAction.Archive -> R.string.routine_archive
    }

/** O que o leitor de ecrã diz no cartão de uma rotina (com o nome dela). */
@get:StringRes
internal val CardAction.spoken: Int
    get() = when (this) {
        CardAction.Remove -> R.string.saved_delete
        CardAction.Edit -> R.string.saved_edit
        CardAction.AddWidget -> R.string.saved_add_widget
        CardAction.AddToClock -> R.string.saved_add_to_clock
        CardAction.Archive -> R.string.saved_archive
    }

/** O ícone de 15 dp. */
internal val CardAction.icon: String
    get() = when (this) {
        CardAction.Remove -> CycloAppIconPaths.Delete
        CardAction.Edit -> CycloAppIconPaths.Edit
        CardAction.AddWidget -> CycloAppIconPaths.AddWidget
        CardAction.AddToClock -> CycloAppIconPaths.AlarmAdd
        CardAction.Archive -> CycloAppIconPaths.Archive
    }
