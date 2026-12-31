package com.gaebriu.cyclo.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.asAndroidPath
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.CycloData
import com.gaebriu.cyclo.data.CycloRepository
import com.gaebriu.cyclo.data.RestPlan
import com.gaebriu.cyclo.data.TimeToRest
import com.gaebriu.cyclo.ui.components.smoothRoundRectPath
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.main.greetingAt
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId
import kotlin.math.min

/**
 * O widget que mostra quanto tempo falta para acordar (Cyclo 3.4.5, Figma 8207:65, 345 x 176). Só está desenhado em
 * 4 x 2: não se redimensiona, mas o fundo enche a moldura que o lançador dá (o botão preso em cima, o resto em baixo).
 *
 * Acerta-se a cada minuto com UM alarme exato que não acorda o telemóvel (RTC): a dormir, o alarme espera; quando
 * se pega nele, dispara e o widget acerta. Cada disparo é leve ([tick]): lê as horas de acordar guardadas
 * ([RestPlan]), desenha só este widget e marca o alarme seguinte. O caminho completo ([update], com os dados da
 * app) fica para quando os dados ou a hora do telemóvel mudam, quando a hora de acordar passa e para o botão.
 */
internal object TimeToRestWidget {
    const val ActionTick = "com.gaebriu.cyclo.action.TIME_TO_REST_TICK"
    const val ActionUpdate = "com.gaebriu.cyclo.action.TIME_TO_REST_UPDATE"

    private const val Prefs = "time_to_rest_widget"
    private const val RoutinesKey = "routines"
    private const val WokeKey = "woke"
    private const val WakeKey = "wake"
    private const val SpinKey = "spin"

    // Medidas do Figma (8207:65).
    private const val Width = 345f
    private const val Height = 176f
    private const val Inset = 15f

    /** A altura de que o conteúdo precisa: só abaixo dela é que a altura manda na escala. */
    private const val ContentHeight = 156f

    private const val BarWidth = 28f
    private const val BarHeight = 9f
    private const val BarStep = 34f
    private const val CyclesTextLeft = 204f
    private const val CyclesTextWidth = 111f

    /** A folga à volta dos textos e das barras, para a sombra. */
    private const val Pad = 8f
    private const val ButtonPad = 14f

    /** O ícone de 15 dentro do botão, e o centro da seta dele (é à volta dele que roda). */
    private const val IconInset = 12f
    private const val IconScale = 15f / 24f
    private const val IconCentreDrop = 0.68f

    private val Bars = intArrayOf(R.id.rest_bar_0, R.id.rest_bar_1, R.id.rest_bar_2, R.id.rest_bar_3, R.id.rest_bar_4, R.id.rest_bar_5)

    private val UpdateButton = intArrayOf(R.id.rest_update_fill, R.id.rest_update_icon, R.id.rest_update)

    private fun ids(context: Context, manager: AppWidgetManager) =
        manager.getAppWidgetIds(ComponentName(context, TimeToRestWidgetProvider::class.java))

    /** Calcula tudo de novo com [data], desenha e marca o alarme. Com [spin], o ícone de atualizar dá uma volta. */
    fun update(context: Context, data: CycloData, spin: Boolean = false) {
        val now = Instant.now()
        val plan = RestPlan.of(data.routines, now, ZoneId.systemDefault())
        val prefs = prefs(context)
        prefs.edit()
            .putBoolean(RoutinesKey, plan.hasRoutines)
            .putLong(WokeKey, plan.woke?.toEpochMilli() ?: 0L)
            .putLong(WakeKey, plan.wake?.toEpochMilli() ?: 0L)
            .putBoolean(SpinKey, prefs.getBoolean(SpinKey, false) != spin)
            .apply()
        show(context, plan, now)
    }

    /** O alarme de cada minuto. false = a hora de acordar passou (ou não há nada guardado): é preciso o [update]. */
    fun tick(context: Context): Boolean {
        val prefs = prefs(context)
        if (!prefs.contains(WakeKey)) return false
        fun time(key: String) = prefs.getLong(key, 0L).takeIf { it > 0L }?.let(Instant::ofEpochMilli)
        val plan = RestPlan(prefs.getBoolean(RoutinesKey, false), time(WokeKey), time(WakeKey))
        val now = Instant.now()
        if (plan.isOver(now)) return false
        show(context, plan, now)
        return true
    }

    private fun show(context: Context, plan: RestPlan, now: Instant) {
        val manager = AppWidgetManager.getInstance(context)
        val ids = ids(context, manager)
        schedule(context, plan.nextChange(now).takeIf { ids.isNotEmpty() })
        if (ids.isEmpty()) return
        val rest = plan.at(now)
        val you = BedtimeWidgets.systemPalette(context)
        val spin = prefs(context).getBoolean(SpinKey, false)
        ids.forEach { id ->
            val views = BedtimeWidgets.sizes(manager, id, Height).associateWith { views(context, rest, it, you, spin) }
            runCatching { manager.updateAppWidget(id, RemoteViews(views)) }
        }
    }

    /** Marca o único alarme para [at]; null = nenhum. */
    private fun schedule(context: Context, at: Instant?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val tick = broadcast(context, ActionTick)
        if (at == null) return alarms.cancel(tick)
        val millis = at.toEpochMilli()
        try {
            // Sem AllowWhileIdle, ligar a poupança de bateria prendia o alarme já marcado e o widget parava. Com RTC
            // não acorda o telemóvel: de ecrã apagado, espera.
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC, millis, tick)
        } catch (e: SecurityException) {
            // Sem alarmes exatos, mais vale uns minutos atrasado do que parado.
            alarms.set(AlarmManager.RTC, millis, tick)
        }
    }

    fun cancel(context: Context) = schedule(context, null)

    private fun broadcast(context: Context, action: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, TimeToRestWidgetProvider::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun prefs(context: Context) = context.getSharedPreferences(Prefs, Context.MODE_PRIVATE)

    /** As duas linhas de texto. A saudação é a do Feed a esta hora. */
    fun lines(context: Context, rest: TimeToRest): Pair<String, String> = with(context) {
        when (rest) {
            TimeToRest.WakeUp -> getString(greetingAt(java.time.LocalTime.now().hour)) to getString(R.string.widget_rest_wake_up)
            TimeToRest.NoRoutines -> getString(R.string.widget_no_routine) to getString(R.string.widget_rest_create)
            TimeToRest.NoWake -> getString(R.string.widget_rest_no_wake) to getString(R.string.widget_rest_set)
            TimeToRest.MoreThanADay -> getString(R.string.widget_rest_more_than_a_day) to getString(R.string.widget_rest_until)
            is TimeToRest.Left -> {
                val hours = resources.getQuantityString(R.plurals.widget_rest_hours, rest.hours, rest.hours)
                val minutes = resources.getQuantityString(R.plurals.widget_rest_minutes, rest.minutes, rest.minutes)
                val time = when {
                    rest.minutes == 0 -> hours
                    rest.hours == 0 -> minutes
                    else -> getString(R.string.widget_rest_hours_minutes, hours, minutes)
                }
                time to getString(R.string.widget_rest_until)
            }
        }
    }

    /** O que o TalkBack lê: "Mais de um dia até acordares", mas "Ainda não há rotinas, Cria uma para começar". */
    fun spoken(rest: TimeToRest, title: String, text: String) =
        "$title${if (rest is TimeToRest.Left || rest == TimeToRest.MoreThanADay) " " else ", "}$text"

    /** O widget com [rest] num espaço de [size] dp. [spin] trocar de valor faz o ícone de atualizar dar uma volta. */
    fun views(context: Context, rest: TimeToRest, size: SizeF, you: Boolean, spin: Boolean = false): RemoteViews {
        val scale = min(size.width / Width, size.height / ContentHeight).coerceAtLeast(0.1f)
        val density = context.resources.displayMetrics.density
        val canvas = WidgetCanvas(context, scale * density)
        val views = RemoteViews(context.packageName, if (you) R.layout.widget_rest_you else R.layout.widget_rest)
        val morph = WidgetMorph(views, canvas, density)
        morph.surface(size.width / scale, size.height / scale, if (you) R.color.widget_you_surface else R.color.widget_solid_surface)

        /** Uma peça de [w] x [h] com [pad] de folga à volta: um bitmap ou, com [you], uma máscara. */
        fun piece(id: Int, w: Float, h: Float, pad: Float, draw: Canvas.() -> Unit) {
            val padded: Canvas.() -> Unit = {
                translate(pad, pad)
                draw()
            }
            views.setImageViewBitmap(id, if (you) canvas.mask(w + pad * 2, h + pad * 2, padded) else canvas.bitmap(w + pad * 2, h + pad * 2, padded))
        }

        val (title, text) = lines(context, rest)
        val room = Width - Inset * 2
        with(canvas) {
            piece(R.id.rest_message, room, WidgetCanvas.MessageHeight, Pad) { message(title, text, room, shadow = !you) }
        }
        morph.place(R.id.rest_message, room + Pad * 2, WidgetCanvas.MessageHeight + Pad * 2, left = Inset - Pad, bottom = Inset - Pad)

        val cycles = (rest as? TimeToRest.Left)?.cycles
        // O zero vai à parte: o português do Brasil conta-o como singular ("0 ciclo").
        val cyclesText = cycles?.let { context.resources.getQuantityString(R.plurals.widget_rest_cycles, if (it == 0) 2 else it, it) }
        cycles(canvas, morph, ::piece, cycles, cyclesText, you)
        updateButton(context, canvas, morph, views, ::piece, scale, you, spin)
        // Sem um tempo para acertar, o botão não mudava nada: o toque aí abre a app, como no resto do widget.
        val button = if (rest is TimeToRest.Left) View.VISIBLE else View.GONE
        UpdateButton.forEach { views.setViewVisibility(it, button) }

        val description = spoken(rest, title, text)
        views.setContentDescription(R.id.widget_root, if (cyclesText == null) description else "$description, $cyclesText")
        views.setOnClickPendingIntent(R.id.widget_root, BedtimeWidgets.openApp(context))
        return views
    }

    /** number-of-cycles-graph (8207:101) e "5 cycles" (8207:102). As barras cheias contam da esquerda. */
    private fun cycles(
        canvas: WidgetCanvas,
        morph: WidgetMorph,
        piece: (Int, Float, Float, Float, Canvas.() -> Unit) -> Unit,
        cycles: Int?,
        text: String?,
        you: Boolean,
    ) = with(canvas) {
        val room = Width - Inset * 2
        val bar = smoothRoundRectPath(BarWidth, BarHeight, BarHeight / 2f).asAndroidPath()
        fun fill(color: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        morph.show(R.id.rest_cycles, cycles != null)
        morph.place(R.id.rest_cycles, room + Pad * 2, WidgetCanvas.LineHeight + Pad * 2, left = Inset - Pad, bottom = 83f - Pad)
        piece(R.id.rest_cycles_text, room, WidgetCanvas.LineHeight, Pad) {
            text(text.orEmpty(), CyclesTextLeft, 0f, paint(bold = false, color = WidgetCanvas.Grey, shadow = !you), CyclesTextWidth)
        }
        piece(R.id.rest_bars_empty, room, WidgetCanvas.LineHeight, Pad) {
            translate(0f, BarsTop)
            repeat(Bars.size) {
                drawPath(bar, fill(EmptyBar))
                translate(BarStep, 0f)
            }
        }
        Bars.forEachIndexed { index, id ->
            piece(id, BarWidth, BarHeight, 0f) { drawPath(bar, fill(FullBar)) }
            morph.place(id, BarWidth, BarHeight, left = Pad + BarStep * index, top = Pad + BarsTop)
            morph.show(id, index < (cycles ?: 0))
        }
    }

    /** reload-b (8207:75). O ícone é uma vista à parte, com o centro da seta ao centro dela, para poder rodar. */
    private fun updateButton(
        context: Context,
        canvas: WidgetCanvas,
        morph: WidgetMorph,
        views: RemoteViews,
        piece: (Int, Float, Float, Float, Canvas.() -> Unit) -> Unit,
        scale: Float,
        you: Boolean,
        spin: Boolean,
    ) = with(canvas) {
        val side = WidgetCanvas.ButtonSize
        piece(R.id.rest_update_fill, side, side, ButtonPad) {
            if (you) drawCircle(side / 2f, side / 2f, side / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = WidgetCanvas.White })
            // #A3A2A7 a 24 %, já misturado sobre o #101011, como os botões do Routine Widget.
            else circleButton(0f, 0f, 0xFF333335.toInt(), border = null)
        }
        piece(R.id.rest_update_icon, side, side, 0f) {
            translate(IconInset, IconInset - IconCentreDrop)
            scale(IconScale, IconScale)
            icon(CycloAppIconPaths.Replay, 0f, 0f, WidgetCanvas.White, shadow = !you)
        }
        morph.place(R.id.rest_update_fill, side + ButtonPad * 2, side + ButtonPad * 2, top = Inset - ButtonPad, right = Inset - ButtonPad)
        morph.place(R.id.rest_update_icon, side, side, top = Inset + IconCentreDrop, right = Inset)
        views.setBoolean(R.id.rest_update_icon, "setEnabled", spin)

        // 48 dp de zona de toque.
        val outset = (48f / scale - side).div(2f).coerceIn(4.5f, Inset)
        morph.place(R.id.rest_update, side + outset * 2, side + outset * 2, top = Inset - outset, right = Inset - outset)
        views.setContentDescription(R.id.rest_update, context.getString(R.string.widget_rest_update))
        views.setOnClickPendingIntent(R.id.rest_update, broadcast(context, ActionUpdate))
    }

    /** As barras começam 5 abaixo do topo do texto dos ciclos (79 e 74). */
    private const val BarsTop = 5f
    private const val FullBar = 0xFF4A3C99.toInt()

    /** #A3A2A7 a 24 %. Com a Paleta de cores do Android só conta o alfa: onSurfaceVariant a 24 %. */
    private const val EmptyBar = 0x3DA3A2A7
}

/** O widget do tempo até acordar no lançador, o alarme de cada minuto e o botão de atualizar (ver [TimeToRestWidget]). */
class TimeToRestWidgetProvider : AppWidgetProvider() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            TimeToRestWidget.ActionTick -> BedtimeWidgets.inBackground(this) {
                if (!TimeToRestWidget.tick(context)) TimeToRestWidget.update(context, CycloRepository(context.applicationContext).data.first())
            }
            TimeToRestWidget.ActionUpdate -> BedtimeWidgets.withData(this, context) { TimeToRestWidget.update(context, it, spin = !it.reduceMotion) }
            else -> super.onReceive(context, intent)
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        BedtimeWidgets.withData(this, context) { TimeToRestWidget.update(context, it) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) {
        BedtimeWidgets.withData(this, context) { TimeToRestWidget.update(context, it) }
    }

    override fun onDisabled(context: Context) = TimeToRestWidget.cancel(context)
}
