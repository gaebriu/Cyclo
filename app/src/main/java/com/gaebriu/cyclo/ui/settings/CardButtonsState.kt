package com.gaebriu.cyclo.ui.settings

import android.view.View
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.CardButtonSlots
import com.gaebriu.cyclo.data.DefaultCardButtons
import com.gaebriu.cyclo.data.menuActions
import com.gaebriu.cyclo.ui.components.SpringValue
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.theme.CycloSpring
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.springProgress
import kotlinx.coroutines.channels.Channel
import kotlin.math.abs
import kotlin.math.hypot

/** O movimento de um botão: a posição do ícone na página (px), o nome ao lado e o levantar. */
internal class ButtonMotion {
    val x = SpringValue(Float.NaN)
    val y = SpringValue(Float.NaN)

    /** O lugar do último layout. */
    var slotX = Float.NaN
    var slotY = Float.NaN
    var spring: CycloSpring = CycloSprings.Reflow

    /** O que ainda espera antes de partir (a cascata do "Restore defaults"), em segundos. */
    var wait = 0f

    /** O nome da linha do menu: 1 no menu, 0 no cartão. */
    val label = SpringValue(0f)
    val lift = SpringValue(0f)

    /** Falta-lhe o tique da chegada (mudou de sítio com um toque). */
    var tick = false

    /** Mudou entre o cartão e o menu: passa por cima dos que só abrem espaço. */
    var crossing = false

    /** Quanto lhe falta para o lugar dele (px). */
    val distance: Float get() = hypot(x.value - slotX, y.value - slotY)
}

/**
 * O estado da página Settings - Card buttons (Cyclo 3.4.2, 8165:118).
 *
 * Uma só verdade: [slots], os lugares do cartão (null = vazio). Tocar, arrastar, "Restore defaults" e
 * "Undo" só mudam [slots]; o layout dá a cada botão o lugar novo e a mola leva-o até lá a partir de onde
 * ele está, com a velocidade que tem (como o [com.gaebriu.cyclo.ui.components.ReorderableColumn]).
 * Por isso qualquer movimento se pode interromper a meio.
 *
 * Cada configuração completa guarda-se logo ([onSave]); uma com lugares vazios só existe aqui.
 */
@Stable
internal class CardButtonsState(initial: List<CardAction>) {
    var slots by mutableStateOf<List<CardAction?>>(initial)
        private set

    /** O botão no dedo, e o que acabou de ser largado (fica por cima até assentar). */
    var dragging by mutableStateOf<CardAction?>(null)
        private set
    var dropping by mutableStateOf<CardAction?>(null)
        private set

    /** Alguma coisa mexe-se (para pedir a taxa de fotogramas alta). */
    var moving by mutableStateOf(false)
        private set

    val incomplete: Boolean get() = null in slots
    val isDefault: Boolean get() = slots == DefaultCardButtons

    var view: View? = null
    var animations = true
    var onSave: (List<CardAction>) -> Unit = {}
    var onFull: () -> Unit = {}
    var onRestored: (undo: () -> Unit) -> Unit = {}

    /** Um botão mudou: a mensagem do "Restore defaults" deixa de valer. */
    var onChanged: () -> Unit = {}
    var announce: (CardAction) -> Unit = {}

    /** A página está aberta (o "Undo" pode vir depois de ela sair). */
    private var open = false
    private var visits = 0

    /** A última configuração completa, e as que se mandaram guardar e ainda não voltaram dos dados. */
    private var saved = initial
    private val pending = ArrayDeque<List<CardAction>>()

    val motions = CardAction.entries.associateWith { ButtonMotion() }
    val menuHeight = SpringValue(Float.NaN)

    /** Quanto se vê cada lugar vazio (0 a 1). Um lugar preenchido só desaparece quando o botão o tapa. */
    val empty = List(CardButtonSlots) { SpringValue(0f) }

    /** Os lugares do último layout (null = a página ainda não se mediu). */
    var laidSlots: List<CardAction?>? = null

    /** Onde estão os lugares do cartão (px, o canto do ícone) e quanto vale 1 dp. */
    var slotX = FloatArray(CardButtonSlots)
    var cardY = 0f
    var px = 1f

    private var staggered = emptyList<CardAction>()
    private var origin: List<CardAction?> = initial
    private val wake = Channel<Unit>(Channel.CONFLATED)

    fun open(data: List<CardAction>) {
        pending.clear()
        saved = data
        slots = data
        laidSlots = null
        dragging = null
        dropping = null
        motions.values.forEach { it.slotX = Float.NaN }
        empty.forEach { it.snap(0f) }
        open = true
        visits++
    }

    fun close() {
        open = false
    }

    /** A configuração guardada mudou: as nossas escritas já se veem aqui; uma de fora (o "Undo" depois de sair, repor uma cópia) aplica-se. */
    fun onData(data: List<CardAction>) {
        val ours = pending.indexOf(data)
        if (ours >= 0) {
            repeat(ours + 1) { pending.removeFirst() }
        } else if (data != saved) {
            pending.clear()
            saved = data
            if (dragging == null) commit(data)
        }
    }

    // --- Mudanças ---------------------------------------------------------------------------

    fun tap(action: CardAction) {
        if (dragging != null) return
        val slot = slots.indexOf(action)
        val to = if (slot >= 0) slot else slots.indexOf(null)
        if (to < 0) {
            // Cheio: nada mexe. O háptico de recusa é o da mensagem.
            onFull()
            return
        }
        view?.let(CycloHaptics::buttonTap)
        motions.getValue(action).tick = animations
        change(slots.toMutableList().apply { set(to, if (slot >= 0) null else action) })
        announce(action)
    }

    /** Troca [action] com o lugar ao lado ([by] = -1 ou 1): as ações do leitor de ecrã. */
    fun move(action: CardAction, by: Int) {
        val from = slots.indexOf(action)
        if (dragging != null || from < 0 || from + by !in slots.indices) return
        change(slots.toMutableList().apply { set(from, slots[from + by]); set(from + by, action) })
        announce(action)
    }

    fun restore() {
        if (dragging != null || isDefault) return
        val before = slots
        val savedBefore = saved
        val visit = visits
        cascadeTo(DefaultCardButtons, RestoreStrength)
        save()
        onRestored {
            // Quem saiu da página (mesmo que já tenha voltado) recebe a última configuração completa.
            if (open) cascadeTo(if (visit == visits) before else savedBefore, UndoStrength) else slots = savedBefore
            save(savedBefore)
        }
    }

    private fun change(new: List<CardAction?>) {
        onChanged()
        commit(new)
        save()
    }

    private fun commit(new: List<CardAction?>) {
        staggered = emptyList()
        slots = new
        wake.trySend(Unit)
    }

    private fun cascadeTo(new: List<CardAction?>, strength: Float) {
        val old = slots
        // Primeiro os que vão para o cartão, da esquerda para a direita, e depois os do menu, de cima para baixo.
        val moved = (new.filterNotNull() + menuActions(new)).filter { old.indexOf(it) != new.indexOf(it) }
        commit(new)
        staggered = moved
        // Um tique por botão, quando chega.
        val step = if (animations) StaggerMs else 0
        val travel = if (animations) ReflowArrivalMs else 0
        view?.let { CycloHaptics.cascade(it, moved.indices.map { i -> travel + i * step }, moved.map { strength }) }
    }

    private fun save(config: List<CardAction?> = slots) {
        val complete = config.filterNotNull()
        if (complete.size != CardButtonSlots || complete == saved) return
        saved = complete
        pending += complete
        onSave(complete)
    }

    // --- Arrastar ---------------------------------------------------------------------------

    fun startDrag(action: CardAction): Boolean {
        if (dragging != null || action !in slots) return false
        origin = slots
        dragging = action
        dropping = null
        motions.getValue(action).lift.target = 1f
        view?.let(CycloHaptics::dragStart)
        wake.trySend(Unit)
        return true
    }

    /** O dedo levou o ícone para [x], [y]: fica lá, sem mola, e o vizinho dá-lhe o lugar mais perto. */
    fun dragTo(x: Float, y: Float) {
        val action = dragging ?: return
        val m = motions.getValue(action)
        m.x.snap(x)
        m.y.snap(y)
        val current = slots.indexOf(action)
        val outside = abs(y - cardY) > OutsideDp * px || x < slotX.first() - OutsideDp * px || x > slotX.last() + OutsideDp * px
        val target = when {
            // Longe do cartão, tudo volta ao que era: largado aqui, regressa ao lugar dele.
            outside -> origin.indexOf(action)
            else -> {
                val nearest = slotX.indices.minBy { abs(x - slotX[it]) }
                if (abs(x - slotX[nearest]) + SwapHysteresisDp * px < abs(x - slotX[current])) nearest else current
            }
        }
        if (target == current) return
        view?.let(CycloHaptics::reorderStep)
        commit(slots.toMutableList().apply { set(current, slots[target]); set(target, action) })
    }

    /** O dedo largou, à velocidade dada (px/s). Interrompido ([completed] falso), volta ao lugar de onde saiu. */
    fun endDrag(velocityX: Float, velocityY: Float, completed: Boolean) {
        val action = dragging ?: return
        val m = motions.getValue(action)
        dropping = action
        dragging = null
        m.lift.target = 0f
        m.spring = CycloSprings.Drop
        m.wait = 0f
        m.x.velocity = velocityX
        m.y.velocity = velocityY
        m.x.target = m.slotX
        m.y.target = m.slotY
        if (!animations) {
            m.x.snap(m.slotX)
            m.y.snap(m.slotY)
        }
        if (completed) view?.let(CycloHaptics::drop)
        if (!completed) commit(origin) else if (slots != origin) change(slots)
        if (completed && slots != origin) announce(action)
        wake.trySend(Unit)
    }

    // --- Layout e física --------------------------------------------------------------------

    /** O layout pôs [action] em ([x], [y]). [structural]: os lugares mudaram, e a mola leva-o até lá. */
    fun place(action: CardAction, x: Float, y: Float, inMenu: Boolean, structural: Boolean) {
        val m = motions.getValue(action)
        val label = if (inMenu) 1f else 0f
        when {
            m.slotX.isNaN() -> {
                m.x.snap(x)
                m.y.snap(y)
                m.label.snap(label)
            }
            action == dragging -> Unit
            m.slotX != x || m.slotY != y -> if (structural) {
                val resting = m.x.settled && m.y.settled
                m.x.target = x
                m.y.target = y
                m.spring = if (action == dropping) CycloSprings.Drop else CycloSprings.Reflow
                // Só espera quem está parado: um botão a meio do caminho continua logo para o lugar novo.
                val order = staggered.indexOf(action)
                m.wait = if (order > 0 && resting) order * StaggerMs / 1000f else 0f
                m.crossing = m.label.target != label
                if (!animations) {
                    m.x.snap(x)
                    m.y.snap(y)
                }
            } else {
                // Só mudou a medida da página (letra, língua): acompanha logo.
                m.x.value += x - m.slotX
                m.y.value += y - m.slotY
                m.x.target = x
                m.y.target = y
            }
        }
        m.label.target = label
        if (!animations) m.label.snap(label)
        m.slotX = x
        m.slotY = y
    }

    fun layoutDone(structural: Boolean) {
        slots.forEachIndexed { i, action ->
            if (action == null) empty[i].target = 1f
            if (!animations || laidSlots == null) empty[i].snap(if (action == null) 1f else 0f)
        }
        laidSlots = slots
        if (structural) wake.trySend(Unit)
    }

    /** Quanto do lugar [i] está destapado: 0 com um botão em cima, 1 a um botão de distância. */
    fun uncovered(i: Int): Float = motions.values.minOf { m ->
        (hypot(m.x.value - slotX[i], m.y.value - cardY) / (ButtonDp * px)).coerceIn(0f, 1f)
    }

    /** O relógio da página: corre só enquanto alguma mola anda. */
    suspend fun run() {
        while (true) {
            wake.receive()
            var last = 0L
            moving = true
            while (true) {
                val now = withFrameNanos { it }
                val dt = if (last == 0L) 1f / 60f else ((now - last) / 1e9f).coerceIn(0.001f, 0.05f)
                last = now
                // Com um botão no dedo e o resto parado não há nada a animar: é o dedo que o põe.
                var busy = false
                motions.forEach { (action, m) ->
                    if (m.x.value.isNaN()) return@forEach
                    if (action != dragging && !(m.x.settled && m.y.settled)) {
                        busy = true
                        if (m.wait > 0f) {
                            m.wait -= dt
                        } else {
                            m.x.step(dt, m.spring, RestDp * px, RestVelocityDp * px)
                            m.y.step(dt, m.spring, RestDp * px, RestVelocityDp * px)
                        }
                    }
                    if (m.tick && hypot(m.x.value - m.x.target, m.y.value - m.y.target) < ArrivalDp * px) {
                        m.tick = false
                        // Um tique leve ao chegar (não se partiu a meio para o dedo).
                        if (action != dragging) view?.let { CycloHaptics.pickerTick(it, manyChoices = true) }
                    }
                    if (!m.label.settled) {
                        busy = true
                        // O nome só aparece perto da linha dele: a meio caminho ficava por cima dos outros.
                        if (m.label.target == 0f || m.distance < ButtonDp * px) m.label.step(dt, if (m.label.target > 0f) CycloSprings.Gentle else CycloSprings.Exit, 0.005f, 0.05f)
                    }
                    if (!m.lift.settled) {
                        busy = true
                        m.lift.step(dt, if (m.lift.target > 0f && animations) CycloSprings.Lift else CycloSprings.Drop, 0.001f, 0.01f)
                    }
                }
                if (!menuHeight.value.isNaN() && !menuHeight.settled) {
                    busy = true
                    menuHeight.step(dt, CycloSprings.Reflow, RestDp * px, RestVelocityDp * px)
                }
                empty.forEachIndexed { i, e ->
                    if (slots[i] != null && e.value > 0f && uncovered(i) < 0.02f) e.snap(0f)
                    if (!e.settled) {
                        busy = true
                        e.step(dt, CycloSprings.Gentle, 0.005f, 0.05f)
                    } else if (slots[i] != null && e.value > 0f) {
                        busy = true
                    }
                }
                dropping?.let { a ->
                    val m = motions.getValue(a)
                    if (m.x.settled && m.y.settled && m.lift.settled) dropping = null
                }
                if (!busy) break
            }
            moving = false
        }
    }
}

/** O botão levantado cresce isto (39 dp: os 4 % dos cartões não se viam). */
internal const val ButtonLiftScale = 1.12f
private const val ButtonDp = 39f

/** A esta distância do cartão, o botão arrastado está fora dele. */
private const val OutsideDp = 54f

/** Histerese da troca de lugar, como nas listas ([com.gaebriu.cyclo.ui.components.ReorderableColumn]). */
private const val SwapHysteresisDp = 12f
private const val RestDp = 0.5f
private const val RestVelocityDp = 6f
private const val ArrivalDp = 2f

/** A cascata do "Restore defaults": curta, só para se ler a ordem. */
private const val StaggerMs = 30
private const val RestoreStrength = 0.9f
private const val UndoStrength = 0.5f

/** Quando um botão que parte do repouso chega ao lugar com a [CycloSprings.Reflow] (a 97 % do caminho). */
private val ReflowArrivalMs = (0..1000 step 4).first { springProgress(it / 1000f, CycloSprings.Reflow) >= 0.97f }
