package com.gaebriu.cyclo.widget

import com.gaebriu.cyclo.ui.effects.animatorScale
import android.graphics.Canvas
import android.graphics.Bitmap
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.gaebriu.cyclo.MainActivity
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.Bedtime
import com.gaebriu.cyclo.data.BedtimeEngine
import com.gaebriu.cyclo.data.bedtimesFor
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.CycloData
import com.gaebriu.cyclo.data.widgetActions
import com.gaebriu.cyclo.reminder.ClockApp
import com.gaebriu.cyclo.ui.main.icon
import com.gaebriu.cyclo.ui.main.spoken
import com.gaebriu.cyclo.data.CycloRepository
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.data.TimeToRest
import com.gaebriu.cyclo.data.cycloDay
import com.gaebriu.cyclo.data.logNow
import com.gaebriu.cyclo.reminder.BedtimeReminder
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.routine.RepeatOption
import com.gaebriu.cyclo.ui.routine.Weekday
import com.gaebriu.cyclo.ui.routine.hasDay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.min

/**
 * Os widgets do ecrã principal (Figma, Componentes 5); o terceiro é o [TimeToRestWidget]:
 *
 * - **Routine Widget** (8186:238 e os cinco mais pequenos, ver [RoutineWidgetLayout]): uma rotina, como o cartão das rotinas guardadas, com o
 *   nome, o sol e a hora de acordar, a repetição, o edit-routine-b (abre o editor
 *   dela na app) e o activate/deactivate-routine-b (liga e desliga). Sem o delete. Desligada, leva
 *   o véu de 63 % do cartão. Fixa-se pelo "Add as a widget" das rotinas guardadas e do Introduction 5
 *   ([requestPin]); a rotina fica ligada ao id do widget quando o lançador confirma. Um widget sem
 *   rotina (posto pela lista do lançador, ou com a rotina apagada) mostra a próxima a acordar.
 * - **Wake Time Widget** (8186:263, 345 x 176): o wake-time-container do Feed, com os mesmos dados
 *   ([BedtimeEngine.feedWake] e [BedtimeEngine.feedBedtimes]) e os mesmos ícones; só a cor dos
 *   ícones muda (#FCFCFE). Fixa-se pelo "Add as a widget" do menu do Wake Time do Feed
 *   ([requestPinWakeTime]). Quando o tempo para adormecer muda, cada hora nova rola (ViewFlipper).
 *
 * O cartão é desenhado à escala que cabe no espaço do lançador ([WidgetCanvas]); o Wake Time tem sempre
 * a proporção do Figma e o Routine Widget, que se redimensiona, enche o espaço todo. Um RemoteViews por tamanho real do widget (retrato e paisagem), o lançador
 * escolhe. O CycloSync só chama isto depois de as mudanças assentarem; o alarme de refrescar do
 * [BedtimeReminder] trata das mudanças que só dependem da hora.
 */
object BedtimeWidgets {
    private const val Prefs = "bedtime_widgets"
    private const val WakePrefs = "wake_widgets"
    private fun routineKey(id: Int) = "routine_$id"

    const val ExtraRoutineId = "routine_id"
    private const val ActionPinned = "com.gaebriu.cyclo.action.WIDGET_PINNED"

    /** O lápis do widget: abre a app no editor da rotina [ExtraRoutineId]. */
    const val ActionEdit = "com.gaebriu.cyclo.action.EDIT_ROUTINE"
    internal const val ActionToggle = "com.gaebriu.cyclo.action.TOGGLE_ROUTINE"

    // Medidas do Figma (Componentes 4), em unidades do Figma, a partir do canto do cartão.
    private const val Width = 345f
    private const val WakeHeight = 176f
    private const val Inset = 15f
    private const val IconToText = 21f

    /** As linhas das horas do wake-time-container: o topo dos ícones e o das horas. */
    private val RowIconTop = floatArrayOf(64f, 119f)
    private val RowTextTop = floatArrayOf(85f, 140f)
    private const val ItemGap = 24f

    /**
     * Margem à volta de cada hora no seu bitmap, para a sombra do texto (desfoque 15, raio 7,5)
     * caber inteira: com o vidro translúcido (beta-3.0) uma sombra cortada via-se como uma caixa.
     */
    private const val SlotPad = 8f

    private val SlotIds = intArrayOf(R.id.slot0, R.id.slot1, R.id.slot2, R.id.slot3, R.id.slot4, R.id.slot5)
    private val SlotChildren = arrayOf(
        intArrayOf(R.id.slot0_a, R.id.slot0_b),
        intArrayOf(R.id.slot1_a, R.id.slot1_b),
        intArrayOf(R.id.slot2_a, R.id.slot2_b),
        intArrayOf(R.id.slot3_a, R.id.slot3_b),
        intArrayOf(R.id.slot4_a, R.id.slot4_b),
        intArrayOf(R.id.slot5_a, R.id.slot5_b),
    )

    /** #A3A2A7 a 39 % (0x63): os dias que a rotina não tem. */
    private const val DayOff = 0x63A3A2A7

    /** Paleta de cores do Android: os dias que a rotina não tem, a onSurfaceVariant a 38 %. */
    private const val YouDayOff = 0x61FFFFFF

    /** As vistas dos botões do cartão, da direita (junto da pausa) para a esquerda: a zona de toque, o botão, o círculo e o ícone. */
    private val ActionViews = arrayOf(
        intArrayOf(R.id.widget_edit, R.id.widget_edit_button, R.id.widget_edit_fill, R.id.widget_edit_icon),
        intArrayOf(R.id.widget_action, R.id.widget_action_button, R.id.widget_action_fill, R.id.widget_action_icon),
    )

    /** O ícone de 15 dos botões de 39, ao centro. */
    private const val ButtonIconInset = 12f

    /** Margem à volta de cada botão no seu bitmap, para a sombra (desfoque 15). */
    private const val ButtonPad = 14f

    private fun toggleIcon(active: Boolean) = if (active) CycloAppIconPaths.Pause else CycloAppIconPaths.Play

    /**
     * Os widgets seguem a Paleta de cores do Android? (Cyclo 3.2.8, decisão do utilizador: sem opção
     * na app.) Na One UI da Samsung, a "Paleta de cores" pode desligar-se; no Android do Pixel e
     * noutros, as cores dinâmicas estão sempre ligadas (Android 12+).
     * shortcut: a chave da Samsung (Settings.System "wallpapertheme_state", 1 = ligada) não é
     * documentada; sem ela, ou sem a poder ler, conta como ligada. Confirmar num Galaxy.
     */
    internal fun systemPalette(context: Context): Boolean = runCatching {
        Settings.System.getInt(context.contentResolver, "wallpapertheme_state") == 1
    }.getOrDefault(true)

    /**
     * A linha da repetição, como no cartão: "Show just this once", ou "S M T W T F S" com os dias
     * da rotina a [on] (#FCFCFE) e os outros a [off] (#A3A2A7 a 39 %).
     */
    internal fun repeatSummary(context: Context, routine: Routine, on: Int = WidgetCanvas.White, off: Int = DayOff): CharSequence {
        if (routine.repeat == RepeatOption.JustOnce) return context.getString(R.string.repeat_just_once)
        val mask = routine.repeatMask
        val text = SpannableStringBuilder()
        Weekday.entries.forEachIndexed { index, day ->
            if (index > 0) text.append(" ")
            val start = text.length
            text.append(context.getString(day.shortLabel))
            val color = if (mask.hasDay(day)) on else off
            text.setSpan(ForegroundColorSpan(color), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text
    }

    /** Pede ao lançador para fixar o Routine Widget da rotina [routineId]. false se não for possível. */
    fun requestPin(context: Context, routineId: Long): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val callback = PendingIntent.getBroadcast(
            context,
            routineId.toInt(),
            Intent(context, WidgetPinnedReceiver::class.java)
                .setAction(ActionPinned)
                .putExtra(ExtraRoutineId, routineId),
            // MUTABLE: o lançador junta o id do widget novo ao Intent.
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return manager.requestPinAppWidget(ComponentName(context, BedtimeWidgetProvider::class.java), Bundle(), callback)
    }

    /** Pede ao lançador para fixar o Wake Time Widget. false se não for possível. */
    fun requestPinWakeTime(context: Context): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        return manager.requestPinAppWidget(ComponentName(context, WakeTimeWidgetProvider::class.java), Bundle(), null)
    }

    internal fun bind(context: Context, appWidgetId: Int, routineId: Long) {
        prefs(context).edit().putLong(routineKey(appWidgetId), routineId).apply()
    }

    internal fun forget(context: Context, appWidgetIds: IntArray) {
        val edit = prefs(context).edit()
        appWidgetIds.forEach { edit.remove(routineKey(it)) }
        edit.apply()
    }

    internal fun forgetWake(context: Context, appWidgetIds: IntArray) {
        val edit = context.getSharedPreferences(WakePrefs, Context.MODE_PRIVATE).edit()
        appWidgetIds.forEach { id -> SlotIds.indices.forEach { edit.remove(shownKey(id, it)).remove(childKey(id, it)) } }
        edit.apply()
    }

    /** Passa a rotina de cada widget do id antigo para o novo (widgets repostos pelo lançador). */
    internal fun remap(context: Context, oldIds: IntArray, newIds: IntArray) {
        val prefs = prefs(context)
        val bound = oldIds.map { prefs.getLong(routineKey(it), -1L) }
        forget(context, oldIds)
        val edit = prefs.edit()
        newIds.forEachIndexed { i, id ->
            val routineId = bound.getOrNull(i) ?: -1L
            if (routineId >= 0) edit.putLong(routineKey(id), routineId)
        }
        edit.apply()
    }

    /** Redesenha os widgets com [data] (as horas novas do Wake Time rolam se [animate]). */
    fun updateAll(context: Context, data: CycloData, animate: Boolean) {
        val manager = AppWidgetManager.getInstance(context)
        manager.getAppWidgetIds(ComponentName(context, BedtimeWidgetProvider::class.java))
            .forEach { runCatching { updateRoutine(context, manager, it, data) } }
        manager.getAppWidgetIds(ComponentName(context, WakeTimeWidgetProvider::class.java))
            .forEach { runCatching { updateWakeTime(context, manager, it, data, animate) } }
        runCatching { TimeToRestWidget.update(context, data) }
    }

    // --- Routine Widget ---------------------------------------------------------------------

    /** O que o Routine Widget [appWidgetId] mostra: a rotina ligada a ele, ou a próxima a acordar. */
    internal class RoutineContent(val routine: Routine?, val name: String, val wake: String?, val repeat: CharSequence?, val active: Boolean)

    private fun routineContent(context: Context, appWidgetId: Int, data: CycloData): RoutineContent {
        val now = LocalDateTime.now()
        val formatter = BedtimeReminder.timeFormatter(context, data.use24Hour)
        val boundId = prefs(context).getLong(routineKey(appWidgetId), -1L)
        val routine = data.routines.firstOrNull { it.id == boundId }
            ?: BedtimeEngine.nextWake(data.routines, now)?.first
            ?: data.routines.firstOrNull()
        return RoutineContent(
            routine = routine,
            name = routine?.name.orEmpty(),
            wake = routine?.let { LocalTime.of(it.wakeHour, it.wakeMinute).format(formatter) },
            repeat = routine?.let { repeatSummary(context, it) },
            active = routine?.active == true,
        )
    }

    private fun updateRoutine(context: Context, manager: AppWidgetManager, appWidgetId: Int, data: CycloData) {
        val content = routineContent(context, appWidgetId, data)
        // Os botões do cartão que fazem sentido aqui (Cyclo 3.4.2), pela ordem dele.
        val cardActions = if (content.routine == null) emptyList() else widgetActions(data.cardButtons)
        val you = systemPalette(context)
        val oneUi = Build.MANUFACTURER.equals("samsung", ignoreCase = true)
        val views = sizes(manager, appWidgetId, RoutineWidgetLayout.Figma.height).associateWith {
            routineViews(context, appWidgetId, content, cardActions, it, you, oneUi, calm = data.reduceMotion)
        }
        manager.updateAppWidget(appWidgetId, RemoteViews(views))
    }

    /** O Routine Widget com [content] num espaço de [size] dp. */
    internal fun routineViews(
        context: Context,
        appWidgetId: Int,
        content: RoutineContent,
        cardActions: List<CardAction>,
        size: SizeF,
        you: Boolean,
        oneUi: Boolean = false,
        calm: Boolean = false,
    ): RemoteViews {
        val routine = content.routine
        val name = content.name
        val active = content.active
        val at = RoutineWidgetLayout.of(size.width, size.height, oneUi)
        val description = if (routine == null) {
            val (title, text) = noRoutineLines(context, at.columns)
            TimeToRestWidget.spoken(TimeToRest.NoRoutines, title, text)
        } else {
            listOf(
                name,
                content.wake,
                content.repeat.toString(),
                context.getString(if (active) R.string.saved_state_on else R.string.saved_state_off),
            ).joinToString(", ")
        }

        val scale = at.scale
        val density = context.resources.displayMetrics.density
        val canvas = WidgetCanvas(context, scale * density)
        val views = RemoteViews(context.packageName, if (you) R.layout.widget_routine_you else R.layout.widget_routine)
        val morph = WidgetMorph(views, canvas, density)
        morph.surface(at.width, at.height, if (you) R.color.widget_you_surface else R.color.widget_solid_surface)
        routinePieces(context, canvas, morph, views, at, content, cardActions, you, calm)
        views.setContentDescription(R.id.widget_root, description)
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context))

        fun placeButton(zone: Int, left: Float) {
            val side = WidgetCanvas.ButtonSize + at.touchOutset * 2
            morph.place(zone, side, side, right = at.fromRight(left) - at.touchOutset, bottom = at.buttonsBottom - at.touchOutset)
        }
        views.setViewVisibility(R.id.widget_toggle, if (routine == null) View.GONE else View.VISIBLE)
        ActionViews.forEachIndexed { fromRight, (zone) ->
            // Os que não cabem saem pelo princípio da ordem do cartão.
            val action = cardActions.getOrNull(cardActions.lastIndex - fromRight).takeIf { fromRight < at.maxActions }
            views.setViewVisibility(zone, if (action == null) View.GONE else View.VISIBLE)
            if (action == null || routine == null) return@forEachIndexed
            placeButton(zone, at.actionLeft(cardActions.lastIndex - fromRight, cardActions.size))
            views.setContentDescription(zone, context.getString(action.spoken, routine.name))
            views.setOnClickPendingIntent(zone, actionIntent(context, appWidgetId, action, routine))
        }
        if (routine != null) {
            placeButton(R.id.widget_toggle, at.toggleLeft)
            views.setContentDescription(
                R.id.widget_toggle,
                context.getString(R.string.saved_toggle, routine.name) + ", " +
                    context.getString(if (active) R.string.saved_state_on else R.string.saved_state_off),
            )
            views.setOnClickPendingIntent(
                R.id.widget_toggle,
                PendingIntent.getBroadcast(
                    context,
                    appWidgetId,
                    Intent(context, WidgetActionReceiver::class.java)
                        .setAction(ActionToggle)
                        .putExtra(ExtraRoutineId, routine.id),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        }
        return views
    }

    /**
     * O lápis abre a app no editor; "Add to clock app" fala direto com a app de relógio, também com o
     * Cyclo fechado (o lançador abre-a, um recetor não podia). Sem nenhuma app de relógio, abre o Cyclo.
     */
    private fun actionIntent(context: Context, appWidgetId: Int, action: CardAction, routine: Routine): PendingIntent {
        val intent = if (action == CardAction.AddToClock) {
            ClockApp.intent(routine).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .takeIf { it.resolveActivity(context.packageManager) != null } ?: return openApp(context)
        } else {
            Intent(context, MainActivity::class.java)
                .setAction(ActionEdit)
                .putExtra(ExtraRoutineId, routine.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        return PendingIntent.getActivity(context, appWidgetId, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** Os textos sem nenhuma rotina, os do widget do tempo até acordar; com 2 e 3 colunas não cabem, e são mais curtos. */
    private fun noRoutineLines(context: Context, columns: Int): Pair<String, String> {
        if (columns == 4) return TimeToRestWidget.lines(context, TimeToRest.NoRoutines)
        val text = if (columns == 3) R.string.widget_rest_create else R.string.widget_no_routine_create
        return context.getString(R.string.widget_no_routine_short) to context.getString(text)
    }

    /**
     * As peças do Routine Widget, nos sítios de [at]. Desenham-se todas em todos os tamanhos, também as que não
     * se veem: ao redimensionar, o que sai ainda tem de lá estar para se apagar.
     *
     * No aspeto normal cada peça é um bitmap com as cores do Figma. Com a Paleta de cores do Android ([you], Cyclo
     * 3.2.8) é uma máscara por papel de cor: nome, hora e dias da rotina onSurface; sol e repetição primary; os outros
     * dias onSurfaceVariant a 38 %; separador outlineVariant; botões do cartão secondaryContainer com
     * onSecondaryContainer; pausa primary com onPrimary (desligado: surfaceContainerHighest com o play
     * onSurfaceVariant a 38 %). Sem sombras (decisão do utilizador).
     */
    private fun routinePieces(
        context: Context,
        canvas: WidgetCanvas,
        morph: WidgetMorph,
        views: RemoteViews,
        at: RoutineWidgetLayout,
        content: RoutineContent,
        cardActions: List<CardAction>,
        you: Boolean,
        calm: Boolean,
    ) = with(canvas) {
        val routine = content.routine
        views.setViewVisibility(R.id.widget_content, if (routine == null) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.widget_empty, if (routine == null) View.VISIBLE else View.GONE)
        val shownActions = min(cardActions.size, at.maxActions)
        morph.show(R.id.widget_toggle_button, routine != null)
        ActionViews.forEachIndexed { fromRight, (_, button) -> morph.show(button, fromRight < shownActions) }
        if (routine == null || content.wake == null || content.repeat == null) {
            val (title, text) = noRoutineLines(context, at.columns)
            // Até 10 da margem direita: "Sem rotinas" passa 1 dos 135 do 2 x 2.
            val w = at.width - Inset - 10f + SlotPad * 2
            val h = WidgetCanvas.MessageHeight + SlotPad * 2
            val draw: Canvas.() -> Unit = {
                translate(SlotPad, SlotPad)
                message(title, text, w - SlotPad * 2, shadow = !you)
            }
            views.setImageViewBitmap(R.id.widget_empty, if (you) mask(w, h, draw) else bitmap(w, h, draw))
            val bottom = if (at.tall) Inset else (at.height - WidgetCanvas.MessageHeight) / 2f
            morph.place(R.id.widget_empty, w, h, left = Inset - SlotPad, bottom = bottom - SlotPad)
            return@with
        }
        // Desligada: o conteúdo escurece como com o véu de 63 % do cartão, mas o fundo e os botões ficam como
        // estão (beta-3.0, decisão do utilizador). Os estados animam-se sozinhos, com a mola do cartão (Cyclo 3.4.5).
        views.setBoolean(R.id.widget_content, "setEnabled", content.active)
        views.setBoolean(R.id.widget_toggle_state, "setEnabled", content.active)
        // Numa linha só, o texto acaba antes dos botões que se veem.
        val textWidth = at.textRight(shownActions) - Inset
        val regular = paint(bold = false, shadow = !you)
        val rowHeight = WidgetCanvas.LineHeight + SlotPad * 2

        /** Uma camada de texto (com a folga da sombra à volta): um bitmap ou, com [you], uma máscara. */
        fun line(id: Int, width: Float, draw: Canvas.() -> Unit) {
            val padded: Canvas.() -> Unit = {
                translate(SlotPad, SlotPad)
                draw()
            }
            val w = width + SlotPad * 2
            views.setImageViewBitmap(id, if (you) mask(w, rowHeight, padded) else bitmap(w, rowHeight, padded))
        }

        fun placeLine(id: Int, width: Float, top: Float) =
            morph.place(id, width + SlotPad * 2, rowHeight, left = Inset - SlotPad, top = top - SlotPad)

        /** Um ícone e um texto ao lado: juntos no aspeto normal, em duas máscaras com [you]. */
        fun row(iconId: Int, textId: Int, icon: String, text: CharSequence, width: Float) {
            if (you) line(iconId, width) { icon(icon, 0f, 2f, WidgetCanvas.White, shadow = false) }
            line(textId, width) {
                if (!you) icon(icon, 0f, 2f, WidgetCanvas.Grey)
                text(text, IconToText, 0f, regular, width - IconToText)
            }
        }

        // routine-name (Bold 15).
        line(R.id.widget_name, textWidth) { text(content.name, 0f, 0f, paint(bold = true, shadow = !you), textWidth) }
        placeLine(R.id.widget_name, textWidth, at.nameTop)

        // separator (244:148, 8010:133): 2 a 49 do topo, de margem a margem, pontas redondas por fora.
        morph.place(R.id.widget_separator, null, 2f, left = Inset - 1f, top = 48f, right = Inset - 1f)
        morph.show(R.id.widget_separator, at.separator)

        // A hora (sol), 15 mais acima do que no 4 x 2. Com "Reduce motion" muda de sítio sem deslizar.
        val wakeWidth = at.wakeRight(shownActions) - Inset
        row(R.id.widget_wake_icon, R.id.widget_wake_text, CycloAppIconPaths.Sunny, content.wake, wakeWidth)
        placeLine(R.id.widget_wake, wakeWidth, at.wakeTop)
        morph.rise(R.id.widget_wake, at.wakeTop - SlotPad, raised = !at.separator && !calm)

        // A repetição (autorenew ou counter_1). A vista de fora sobe, a de dentro apaga-se.
        morph.show(R.id.widget_repeat_row, at.tall)
        val repeatWidth = at.width - Inset * 2
        val summary = if (you) repeatSummary(context, routine, off = 0) else content.repeat
        row(R.id.widget_repeat_icon, R.id.widget_repeat_text, CycloAppIconPaths.repeat(routine.repeat), summary, repeatWidth)
        if (you) {
            line(R.id.widget_repeat_off, repeatWidth) {
                if (routine.repeat == RepeatOption.JustOnce) return@line
                text(repeatSummary(context, routine, on = 0, off = YouDayOff), IconToText, 0f, regular, repeatWidth - IconToText)
            }
        }
        placeLine(R.id.widget_repeat, repeatWidth, at.repeatTop)
        morph.rise(R.id.widget_repeat, at.repeatTop - SlotPad, raised = at.columns < 4 && !calm)

        val side = WidgetCanvas.ButtonSize + ButtonPad * 2
        fun buttonLayer(id: Int, draw: Canvas.() -> Unit) {
            val padded: Canvas.() -> Unit = {
                translate(ButtonPad, ButtonPad)
                draw()
            }
            views.setImageViewBitmap(id, if (you) mask(side, side, padded) else bitmap(side, side, padded))
        }

        /** O círculo de 39 de um botão; [onTop] desenha-se por cima no aspeto normal. */
        fun circle(id: Int, fill: Int, border: Int? = null, onTop: Canvas.() -> Unit) = buttonLayer(id) {
            if (you) {
                val r = WidgetCanvas.ButtonSize / 2f
                drawCircle(r, r, r, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WidgetCanvas.White })
            } else {
                circleButton(0f, 0f, fill, border, borderWidth = 2f)
                onTop()
            }
        }

        fun placeButton(id: Int, left: Float) =
            morph.place(id, side, side, right = at.fromRight(left) - ButtonPad, bottom = at.buttonsBottom - ButtonPad)
        // edit-routine-b e os outros do cartão: #A3A2A7 a 24 %, já misturado sobre o #101011.
        cardActions.forEachIndexed { index, action ->
            val (_, view, fill, icon) = ActionViews[cardActions.lastIndex - index]
            circle(fill, 0xFF333335.toInt()) { icon(action.icon, ButtonIconInset, ButtonIconInset, WidgetCanvas.White) }
            if (you) buttonLayer(icon) { icon(action.icon, ButtonIconInset, ButtonIconInset, WidgetCanvas.White, shadow = false) }
            placeButton(view, at.actionLeft(index, cardActions.size))
        }
        // return/pause-routine-b, como o das rotinas guardadas: ligado #4A3C99 com a pausa; desligado
        // #A3A2A7 a 24 %, borda de 2 a 9 % e o play. Desenham-se os dois; o ícone é uma vista à parte, que muda de forma.
        circle(R.id.widget_toggle_on_fill, 0xFF4A3C99.toInt()) { iconShadow(toggleIcon(true), ButtonIconInset, ButtonIconInset) }
        circle(R.id.widget_toggle_off_fill, 0xFF333335.toInt(), border = 0x17A3A2A7) { iconShadow(toggleIcon(false), ButtonIconInset, ButtonIconInset) }
        views.setViewVisibility(R.id.widget_toggle_morph, if (calm) View.GONE else View.VISIBLE)
        views.setViewVisibility(R.id.widget_toggle_calm, if (calm) View.VISIBLE else View.GONE)
        placeButton(R.id.widget_toggle_button, at.toggleLeft)
    }

    // --- Wake Time Widget -------------------------------------------------------------------

    /** Uma hora do wake-time-container já posta: o ícone, o texto e a caixa (unidades do Figma). */
    private class Slot(val icon: String, val text: String, val left: Float, val width: Float, val row: Int)

    /** O que o Wake Time Widget mostra: o wake-time-container do Feed (a hora de acordar e as seis horas). */
    private class WakeContent(val wakeText: String?, val none: TimeToRest, val bedtimes: List<Bedtime>, val times: List<String>)

    private fun wakeContent(context: Context, data: CycloData): WakeContent {
        val now = LocalDateTime.now()
        val formatter = BedtimeReminder.timeFormatter(context, data.use24Hour)
        // Os mesmos dados do Feed: a primeira hora de acordar a 24 h e as seis horas para adormecer.
        val next = BedtimeEngine.feedWake(data.routines, now)
        val wakeText = next?.let { (routine, _) -> LocalTime.of(routine.wakeHour, routine.wakeMinute).format(formatter) }
        val bedtimes = next?.let { (routine, wake) ->
            BedtimeEngine.feedBedtimes(routine, wake, now, data.age, data.chronotype, data.fallAsleep, data.logNow(now), cycloDay(data.routines, now))
        }.orEmpty()
        // Sem hora de acordar a 24 h, diz o mesmo que o widget do tempo até acordar.
        val none = when {
            data.routines.isEmpty() -> TimeToRest.NoRoutines
            BedtimeEngine.nextWake(data.routines, now) == null -> TimeToRest.NoWake
            else -> TimeToRest.MoreThanADay
        }
        return WakeContent(wakeText, none, bedtimes, bedtimes.map { it.time.format(formatter) })
    }

    private fun updateWakeTime(context: Context, manager: AppWidgetManager, appWidgetId: Int, data: CycloData, animate: Boolean) {
        val formatter = BedtimeReminder.timeFormatter(context, data.use24Hour)
        val content = wakeContent(context, data)
        val wakeText = content.wakeText
        val bedtimes = content.bedtimes
        val times = content.times
        val none = TimeToRestWidget.lines(context, content.none)

        // O estado de cada ViewFlipper: a hora antiga fica à vista e a nova entra no outro filho.
        val prefs = context.getSharedPreferences(WakePrefs, Context.MODE_PRIVATE)
        val edit = prefs.edit()
        val flips = times.mapIndexed { i, text -> flip(prefs, edit, appWidgetId, i, text, animate) }
        edit.apply()

        val description = if (wakeText == null) {
            TimeToRestWidget.spoken(content.none, none.first, none.second)
        } else {
            context.getString(R.string.feed_wake_title) + " " + wakeText + ". " +
                bedtimes.joinToString(", ") {
                    context.resources.getQuantityString(R.plurals.feed_bedtime_description, it.cycles, it.time.format(formatter), it.cycles)
                }
        }

        val you = systemPalette(context)
        // As horas rolam ou, com "Reduce motion" (o da app ou o do Android), trocam com um fade.
        val calm = data.reduceMotion || animatorScale(context.contentResolver) == 0f
        val layout = when {
            you -> if (calm) R.layout.widget_wake_time_you_calm else R.layout.widget_wake_time_you
            else -> if (calm) R.layout.widget_wake_time_calm else R.layout.widget_wake_time
        }

        fun build(size: SizeF): RemoteViews {
            val scale = fit(size, WakeHeight)
            val canvas = WidgetCanvas(context, scale * context.resources.displayMetrics.density)
            val timePaint = canvas.paint(bold = false, size = timeSize(canvas, times), shadow = !you)
            val slots = layoutSlots(canvas, bedtimes, flips.map { it.texts.values.toList() }, timePaint)
            val views = RemoteViews(context.packageName, layout)
            sizeCard(views, scale, Width, WakeHeight)
            if (you) {
                wakeLayers(canvas, views, wakeText, none, slots)
            } else {
                views.setImageViewBitmap(R.id.widget_image, canvas.bitmap(Width, WakeHeight) { wakeCard(canvas, wakeText, none, slots) })
            }
            views.setContentDescription(R.id.widget_image, description)
            views.setOnClickPendingIntent(R.id.widget_root, openApp(context))

            SlotIds.forEachIndexed { i, id ->
                val slot = slots.getOrNull(i)
                val flipState = flips.getOrNull(i)
                if (slot == null || flipState == null) {
                    views.setViewVisibility(id, View.GONE)
                    return@forEachIndexed
                }
                views.setViewVisibility(id, View.VISIBLE)
                val boxW = slot.width + SlotPad * 2
                val boxH = WidgetCanvas.LineHeight + SlotPad * 2
                place(views, id, scale, slot.left - SlotPad, RowTextTop[slot.row] - SlotPad, boxW, boxH)
                flipState.texts.forEach { (child, label) ->
                    val draw: Canvas.() -> Unit = {
                        with(canvas) { text(label, boxW / 2f, SlotPad, timePaint, slot.width + SlotPad, centerX = true) }
                    }
                    val bitmap = if (you) canvas.mask(boxW, boxH, draw) else canvas.bitmap(boxW, boxH, draw)
                    views.setImageViewBitmap(SlotChildren[i][child], bitmap)
                }
                views.setDisplayedChild(id, flipState.child)
            }
            return views
        }

        // Sempre a atualização completa: com o mesmo layout, o lançador reaplica-a sobre a vista que
        // está no ecrã (RemoteViews.canRecycleView), por isso o ViewFlipper anima a troca.
        manager.updateAppWidget(appWidgetId, RemoteViews(sizes(manager, appWidgetId, WakeHeight).associateWith { build(it) }))
    }

    /**
     * O cartão do Wake Time Widget (Figma 244:107) sem as horas (essas são ViewFlippers por cima),
     * em unidades do Figma: o mesmo desenho no ecrã principal e na pré-visualização. [wakeText] null =
     * nenhuma hora de acordar nas próximas 24 h: só os textos de [none].
     */
    private fun Canvas.wakeCard(canvas: WidgetCanvas, wakeText: String?, none: Pair<String, String>?, slots: List<Slot>) {
        with(canvas) {
            card(Width, WakeHeight)
            if (wakeText == null) {
                none?.let { wakeNone(canvas, it, shadow = true) }
                return
            }
            // wake-time-text: o sol e a hora de acordar (Medium 15, com a sombra do Feed).
            icon(CycloAppIconPaths.Sunny, Inset, 17f, WidgetCanvas.Grey)
            text(
                wakeText,
                Inset + IconToText,
                15f,
                paint(bold = false, shadow = true),
                Width - Inset * 2 - IconToText,
            )
            // separator (244:148): 2, pontas redondas, #A3A2A7 a 15 % (sobre o #101011 sólido).
            drawLine(
                Inset,
                49f,
                Width - Inset,
                49f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x26A3A2A7
                    strokeWidth = 2f
                    strokeCap = Paint.Cap.ROUND
                },
            )
            // Os ícones das horas (os do Feed, a #FCFCFE), centrados por cima de cada hora.
            slots.forEach { slot ->
                icon(slot.icon, slot.left + slot.width / 2f - 7.5f, RowIconTop[slot.row], WidgetCanvas.White)
            }
        }
    }

    /** Os textos sem hora de acordar, em baixo à esquerda como no widget do tempo até acordar. */
    private fun Canvas.wakeNone(canvas: WidgetCanvas, none: Pair<String, String>, shadow: Boolean) {
        translate(Inset, WakeHeight - Inset - WidgetCanvas.MessageHeight)
        with(canvas) { message(none.first, none.second, Width - Inset * 2, shadow) }
    }

    /**
     * O Wake Time Widget com a Paleta de cores do Android (Cyclo 3.2.8, widget_wake_time_you.xml): as
     * mesmas posições do [wakeCard], cada papel de cor numa máscara. Cartão surfaceContainer; a hora
     * de acordar onSurface (as seis horas também, nos ViewFlippers); o sol e os ícones das horas
     * primary; o separador outlineVariant. Sem grão nem sombras.
     */
    private fun wakeLayers(canvas: WidgetCanvas, views: RemoteViews, wakeText: String?, none: Pair<String, String>, slots: List<Slot>) {
        with(canvas) {
            views.setImageViewBitmap(R.id.widget_you_surface, mask(Width, WakeHeight) { cardShape(Width, WakeHeight) })
            views.setImageViewBitmap(R.id.widget_image, mask(Width, WakeHeight) {
                if (wakeText == null) return@mask wakeNone(canvas, none, shadow = false)
                text(
                    wakeText,
                    Inset + IconToText,
                    15f,
                    paint(bold = false, shadow = false),
                    Width - Inset * 2 - IconToText,
                )
            })
            views.setImageViewBitmap(R.id.widget_you_primary, mask(Width, WakeHeight) {
                if (wakeText == null) return@mask
                icon(CycloAppIconPaths.Sunny, Inset, 17f, WidgetCanvas.White, shadow = false)
                slots.forEach { slot ->
                    icon(slot.icon, slot.left + slot.width / 2f - 7.5f, RowIconTop[slot.row], WidgetCanvas.White, shadow = false)
                }
            })
            views.setImageViewBitmap(R.id.widget_you_variant, mask(Width, WakeHeight) {
                if (wakeText == null) return@mask
                drawLine(
                    Inset,
                    49f,
                    Width - Inset,
                    49f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = WidgetCanvas.White
                        strokeWidth = 2f
                        strokeCap = Paint.Cap.ROUND
                    },
                )
            })
        }
    }

    /**
     * A pré-visualização do Wake Time Widget no lançador (lista de widgets), desenhada com o mesmo código
     * do widget real e os valores de exemplo do Figma (Componentes 4), com [pxPerUnit] píxeis por unidade
     * do Figma. A do Routine Widget é o próprio [routineViews]. Geradas para res/drawable-nodpi (e -pt-nodpi) como
     * widget_*_preview_image.png pelo teste instrumentado WidgetPreviewGenerator: o lançador mostra
     * a pré-visualização sem correr código da app.
     */
    internal fun wakePreview(context: Context, pxPerUnit: Float): Bitmap {
        val canvas = WidgetCanvas(context, pxPerUnit)
        val times = listOf(
            R.string.widget_preview_bed_0,
            R.string.widget_preview_bed_1,
            R.string.widget_preview_bed_2,
            R.string.widget_preview_bed_3,
            R.string.widget_preview_bed_4,
            R.string.widget_preview_bed_5,
        ).map(context::getString)
        val timePaint = canvas.paint(bold = false, size = timeSize(canvas, times), shadow = true)
        // Os ícones do Feed pela mesma ordem (6 ciclos primeiro).
        val slots = layoutSlots(canvas, bedtimesFor(6, 0), times.map { listOf(it) }, timePaint)
        val wake = canvas.bitmap(Width, WakeHeight) {
            wakeCard(canvas, context.getString(R.string.widget_preview_wake), none = null, slots)
            // As horas no sítio delas (o mesmo que o bitmap de cada ViewFlipper desenha, sem a margem).
            slots.forEach { slot ->
                with(canvas) { text(slot.text, slot.left + slot.width / 2f, RowTextTop[slot.row], timePaint, slot.width + SlotPad, centerX = true) }
            }
        }
        return wake
    }

    /**
     * O tamanho das horas: 15 (Figma) ou, se uma fila não couber nos 315 do cartão (horas de 12 h
     * longas), o maior que cabe. As filas são as do Feed: duas horas e depois quatro.
     */
    private fun timeSize(canvas: WidgetCanvas, times: List<String>): Float {
        var size = WidgetCanvas.TextSize
        while (size > 9f) {
            val paint = canvas.paint(bold = false, size = size)
            val fits = listOf(times.take(2), times.drop(2)).all { row ->
                row.sumOf { maxOf(15f, canvas.width(it, paint)).toDouble() } + ItemGap * (row.size - 1).coerceAtLeast(0) <= Width - Inset * 2
            }
            if (fits) return size
            size -= 0.5f
        }
        return size
    }

    /**
     * Põe as horas como no Feed (BedtimeRow): duas na primeira fila e quatro na segunda, centradas,
     * a 24 umas das outras, cada uma da largura do texto (pelo menos a do ícone). Num ViewFlipper a
     * meio de uma troca conta o texto mais largo dos dois.
     */
    private fun layoutSlots(canvas: WidgetCanvas, bedtimes: List<Bedtime>, texts: List<List<String>>, paint: android.text.TextPaint): List<Slot> {
        val widths = texts.map { options -> options.maxOf { maxOf(15f, canvas.width(it, paint)) } }
        val rows = listOf(0 until minOf(2, bedtimes.size), 2 until bedtimes.size)
        val result = ArrayList<Slot>(bedtimes.size)
        rows.forEachIndexed { row, range ->
            if (range.isEmpty()) return@forEachIndexed
            val rowWidth = range.sumOf { widths[it].toDouble() }.toFloat() + ItemGap * (range.count() - 1)
            var x = Width / 2f - rowWidth / 2f
            range.forEach { i ->
                result += Slot(CycloAppIconPaths.bedtime(bedtimes[i].cycles), texts[i].last(), x, widths[i], row)
                x += widths[i] + ItemGap
            }
        }
        return result
    }

    private fun shownKey(id: Int, slot: Int) = "shown_${id}_$slot"
    private fun childKey(id: Int, slot: Int) = "child_${id}_$slot"

    /** O que pôr numa hora: o texto de cada filho do ViewFlipper (0 ou 1) e qual fica à vista. */
    private class FlipState(val texts: Map<Int, String>, val child: Int)

    /** Se a hora mudou e [animate], a antiga fica no filho à vista e a nova vai para o outro. */
    private fun flip(prefs: SharedPreferences, edit: SharedPreferences.Editor, appWidgetId: Int, slot: Int, text: String, animate: Boolean): FlipState {
        val shown = prefs.getString(shownKey(appWidgetId, slot), null)
        var child = prefs.getInt(childKey(appWidgetId, slot), 0)
        val texts = if (shown != null && shown != text && animate) {
            val old = child
            child = 1 - child
            linkedMapOf(old to shown, child to text)
        } else {
            linkedMapOf(child to text)
        }
        edit.putString(shownKey(appWidgetId, slot), text).putInt(childKey(appWidgetId, slot), child)
        return FlipState(texts, child)
    }

    // --- Comum ------------------------------------------------------------------------------

    /** A escala que cabe em [size] mantendo a proporção do Figma (345 x [height]). */
    private fun fit(size: SizeF, height: Float): Float = min(size.width / Width, size.height / height).coerceAtLeast(0.1f)

    /** O cartão de [width] x [height] à escala [scale], centrado no espaço do widget. */
    private fun sizeCard(views: RemoteViews, scale: Float, width: Float, height: Float) {
        views.setViewLayoutWidth(R.id.widget_card, width * scale, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(R.id.widget_card, height * scale, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewOutlinePreferredRadius(android.R.id.background, WidgetBackground.HiddenRadius * scale, TypedValue.COMPLEX_UNIT_DIP)
    }

    /** Põe a vista [id] em ([x], [y]) com [w] x [h], em unidades do Figma à escala [scale]. */
    private fun place(views: RemoteViews, id: Int, scale: Float, x: Float, y: Float, w: Float, h: Float) {
        views.setViewLayoutMargin(id, RemoteViews.MARGIN_LEFT, x * scale, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutMargin(id, RemoteViews.MARGIN_TOP, y * scale, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutWidth(id, w * scale, TypedValue.COMPLEX_UNIT_DIP)
        views.setViewLayoutHeight(id, h * scale, TypedValue.COMPLEX_UNIT_DIP)
    }

    /** Abre a app como o ícone dela: só com esta intenção é que o Android mostra logo o último ecrã, em vez de um preto. */
    internal fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * Os tamanhos em que o widget está no lançador (um por orientação), em dp. Sem eles (antes de o
     * lançador os dar), os mínimos e máximos das opções; sem nada, o tamanho do Figma.
     */
    internal fun sizes(manager: AppWidgetManager, appWidgetId: Int, height: Float): List<SizeF> {
        val options = runCatching { manager.getAppWidgetOptions(appWidgetId) }.getOrNull()
        val reported = runCatching {
            options?.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java).orEmpty()
        }.getOrDefault(emptyList()).filter { it.width > 0f && it.height > 0f }
        if (reported.isNotEmpty()) return reported.distinct()
        val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) ?: 0
        val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) ?: 0
        val maxW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH) ?: 0
        val minH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) ?: 0
        val fromOptions = listOf(SizeF(minW.toFloat(), maxH.toFloat()), SizeF(maxW.toFloat(), minH.toFloat()))
            .filter { it.width > 0f && it.height > 0f }
            .distinct()
        return fromOptions.ifEmpty { listOf(SizeF(Width, height)) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)

    /** Corre [block] com os dados atuais, fora da thread principal (para os receivers). */
    internal fun withData(receiver: BroadcastReceiver, context: Context, block: (CycloData) -> Unit) =
        inBackground(receiver) { block(CycloRepository(context.applicationContext).data.first()) }

    /** Corre [block] fora da thread principal, sem ler nada. */
    internal fun inBackground(receiver: BroadcastReceiver, block: suspend () -> Unit) {
        val pending = receiver.goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                block()
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * O Routine Widget no lançador (APPWIDGET_UPDATE e companhia): desenha-se com os dados atuais
 * quando aparece, quando o sistema pede, quando muda de tamanho e quando é reposto de uma cópia do
 * lançador. Apagado, esquece a rotina a que estava ligado. (O nome da classe é o de antes, para os
 * widgets já postos no ecrã principal continuarem a funcionar depois de atualizar a app.)
 *
 * Não há WorkManager nem updatePeriodMillis: os dados vêm todos do DataStore da app, o CycloSync
 * redesenha quando eles mudam, e o alarme de refrescar do [BedtimeReminder] trata das mudanças que
 * só dependem da hora.
 */
class BedtimeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        BedtimeWidgets.withData(this, context) { BedtimeWidgets.updateAll(context, it, animate = false) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        // Outro tamanho (redimensionado, rodado): o cartão volta a ser desenhado à escala que cabe.
        BedtimeWidgets.withData(this, context) { BedtimeWidgets.updateAll(context, it, animate = false) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        BedtimeWidgets.forget(context, appWidgetIds)
    }

    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) {
        // Lançador reposto (ex.: telemóvel novo): os ids mudam, a rotina de cada widget mantém-se.
        BedtimeWidgets.remap(context, oldWidgetIds, newWidgetIds)
    }
}

/** O Wake Time Widget no lançador: como o [BedtimeWidgetProvider], sem rotina ligada. */
class WakeTimeWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        BedtimeWidgets.withData(this, context) { BedtimeWidgets.updateAll(context, it, animate = false) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        BedtimeWidgets.withData(this, context) { BedtimeWidgets.updateAll(context, it, animate = false) }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        BedtimeWidgets.forgetWake(context, appWidgetIds)
    }
}

/** O visto do Routine Widget: liga ou desliga a rotina (como o botão do cartão) e redesenha os widgets. */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != BedtimeWidgets.ActionToggle) return
        val routineId = intent.getLongExtra(BedtimeWidgets.ExtraRoutineId, -1L)
        if (routineId < 0) return
        val app = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val repository = CycloRepository(app)
                val routine = repository.data.first().routines.firstOrNull { it.id == routineId } ?: return@launch
                repository.setRoutineActive(routineId, !routine.active, System.currentTimeMillis())
                // Já com a mudança: o widget responde logo, e o lembrete é reagendado (a app pode
                // não estar a correr, e o CycloSync só reage depois do debounce).
                val changed = repository.data.first()
                com.gaebriu.cyclo.reminder.CycloSync.apply(app, changed, animateWidgets = false)
                // Mudou uma rotina: a cópia automática (Cyclo 3.1), ainda dentro do tempo do recetor.
                runCatching { com.gaebriu.cyclo.data.AutoBackup.backUp(app, changed) }
            } catch (e: Exception) {
                // Falhou a escrita: o widget fica como estava (nada mudou).
            } finally {
                pending.finish()
            }
        }
    }
}

/** O lançador confirmou o Routine Widget fixado a partir de uma rotina: liga-o a ela e desenha-o. */
class WidgetPinnedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val routineId = intent.getLongExtra(BedtimeWidgets.ExtraRoutineId, -1L)
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID || routineId < 0) return
        BedtimeWidgets.bind(context, appWidgetId, routineId)
        BedtimeWidgets.withData(this, context) { BedtimeWidgets.updateAll(context, it, animate = false) }
    }
}
