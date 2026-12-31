package com.gaebriu.cyclo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.util.SizeF
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.ui.routine.RepeatOption
import com.gaebriu.cyclo.widget.BedtimeWidgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.roundToInt

/**
 * A One UI redimensiona um widget mudando a moldura dele fotograma a fotograma, já com o desenho do tamanho final
 * lá dentro. Aqui faz-se o mesmo sem lançador: aplica-se o desenho final e a moldura vai do tamanho antigo ao novo.
 */
@RunWith(AndroidJUnit4::class)
class WidgetMorphTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val density = context.resources.displayMetrics.density
    private val sizes = mapOf(
        "4x2" to SizeF(345f, 176f), "4x1" to SizeF(345f, 83f),
        "3x2" to SizeF(255f, 176f), "3x1" to SizeF(255f, 83f),
        "2x2" to SizeF(165f, 176f), "2x1" to SizeF(165f, 83f),
    )
    private val buttons = listOf(CardAction.AddToClock, CardAction.Edit)

    private fun views(size: SizeF, you: Boolean, active: Boolean = true, actions: List<CardAction> = buttons, calm: Boolean = false): RemoteViews {
        val routine = Routine(1, "Morning run", 7, 30, RepeatOption.DuringWeek, 0, active, 0L)
        val content = BedtimeWidgets.RoutineContent(routine, routine.name, "10:00 AM", BedtimeWidgets.repeatSummary(context, routine), active)
        return BedtimeWidgets.routineViews(context, 1, content, actions, size, you, calm = calm)
    }

    /** Os botões do cartão que cada tamanho mostra, com zero, um e dois escolhidos. Se só cabe um, fica o segundo. */
    @Test
    fun theButtonsOfEachSize() = onMain {
        val room = mapOf("4x2" to 2, "4x1" to 2, "3x2" to 2, "3x1" to 1, "2x2" to 1, "2x1" to 0)
        for ((name, size) in sizes) for (you in listOf(false, true)) for (count in 0..2) {
            val actions = buttons.takeLast(count)
            val host = FrameLayout(context)
            host.addView(views(size, you, actions = actions).apply(context, host))
            save("buttons-$name-$count-${if (you) "you" else "solid"}", host.shot(size))
            fun shown(button: Int, zone: Int): Boolean {
                val visible = host.findViewById<View>(button).run { isEnabled && alpha == 1f }
                assertEquals("$name com $count: o toque acompanha o desenho", visible, host.findViewById<View>(zone).visibility == View.VISIBLE)
                return visible
            }
            val expected = actions.takeLast(room.getValue(name))
            assertEquals("$name com $count", CardAction.Edit in expected, shown(R.id.widget_edit_button, R.id.widget_edit))
            assertEquals("$name com $count", CardAction.AddToClock in expected, shown(R.id.widget_action_button, R.id.widget_action))
            assertTrue(shown(R.id.widget_toggle_button, R.id.widget_toggle))
            // Só o 4 x 2 tem separador; a repetição está nos três de duas linhas.
            assertEquals(name, name == "4x2", host.findViewById<View>(R.id.widget_separator).isEnabled)
            assertEquals(name, name.endsWith("2"), host.findViewById<View>(R.id.widget_repeat_row).isEnabled)
        }
    }

    /** A moldura [frame] a mostrar o widget, sobre magenta, com as animações já no fim. */
    private fun ViewGroup.shot(frame: SizeF): Bitmap {
        val w = (frame.width * density).roundToInt()
        val h = (frame.height * density).roundToInt()
        measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        layout(0, 0, w, h)
        settle()
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            it.eraseColor(Color.MAGENTA)
            draw(Canvas(it))
        }
    }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    private fun save(name: String, bitmap: Bitmap) {
        val out = File(context.getExternalFilesDir(null), "widget-morph").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Sem rotinas, só os dois textos; e o mesmo widget volta a mostrar uma rotina (e o contrário) sem restos. */
    @Test
    fun withoutRoutines() = onMain {
        for ((name, size) in sizes) for (you in listOf(false, true)) {
            fun empty() = BedtimeWidgets.routineViews(context, 1, BedtimeWidgets.RoutineContent(null, "", null, null, false), emptyList(), size, you)
            val host = FrameLayout(context)
            host.addView(empty().apply(context, host))
            val fresh = host.shot(size)
            save("none-$name-${if (you) "you" else "solid"}", fresh)
            fun visibility(id: Int) = host.findViewById<View>(id).visibility
            assertEquals(name, View.GONE, visibility(R.id.widget_content))
            assertEquals(name, View.GONE, visibility(R.id.widget_toggle))
            assertEquals(name, 0f, host.findViewById<View>(R.id.widget_toggle_button).alpha, 0.001f)

            views(size, you).reapply(context, host.getChildAt(0))
            host.shot(size)
            assertEquals(name, View.VISIBLE, visibility(R.id.widget_content))
            assertEquals(name, View.GONE, visibility(R.id.widget_empty))
            empty().reapply(context, host.getChildAt(0))
            assertTrue(name, host.shot(size).looksLike(fresh))
        }
    }

    /** Em repouso: guarda as imagens (para ver à mão) e confirma as cores do Figma no 4 x 2. */
    @Test
    fun restingSizes() = onMain {
        for ((name, size) in sizes) for (you in listOf(false, true)) for (active in listOf(true, false)) {
            val host = FrameLayout(context)
            host.addView(views(size, you, active).apply(context, host))
            val shot = host.shot(size)
            save("rest-$name-${if (you) "you" else "solid"}-${if (active) "on" else "off"}", shot)
            if (name != "4x2" || you || !active) continue
            fun at(x: Float, y: Float) = shot.getPixel((x * density).roundToInt(), (y * density).roundToInt())
            assertEquals("fundo", 0xFF101011.toInt(), at(172f, 80f))
            // #A3A2A7 a 15 % sobre o #101011 (com a folga de um arredondamento).
            assertEquals("separador", 0x26, Color.red(at(172f, 49f)), 1)
            assertEquals("pausa", 0xFF4A3C99.toInt(), at(296f, 137.5f))
        }
    }

    /** Desligar e voltar a ligar no mesmo widget acaba igual a um desenhado de novo, com e sem "Reduce motion". */
    @Test
    fun turningOffAndOn() = onMain {
        val size = sizes.getValue("4x2")
        for (you in listOf(false, true)) for (calm in listOf(false, true)) {
            fun fresh(active: Boolean) = FrameLayout(context).also { it.addView(views(size, you, active, calm = calm).apply(context, it)) }
            val host = fresh(active = true)
            host.shot(size)
            for (active in listOf(false, true)) {
                views(size, you, active, calm = calm).reapply(context, host.getChildAt(0))
                val shot = host.shot(size)
                save("toggle-${if (you) "you" else "solid"}-${if (calm) "calm" else "full"}-$active", shot)
                assertEquals("you=$you calm=$calm", if (active) 1f else 0.37f, host.findViewById<View>(R.id.widget_content).alpha, 0.001f)
                assertEquals(if (active) 1f else 0f, host.findViewById<View>(R.id.widget_toggle_on_fill).alpha, 0f)
                val again = fresh(active)
                val expected = again.shot(size)
                for (h in listOf(host, again)) assertEquals("you=$you calm=$calm active=$active: o círculo de desligado", if (active) 0f else 1f, h.findViewById<View>(R.id.widget_toggle_off_fill).alpha, 0f)
                assertTrue("you=$you calm=$calm active=$active", shot.looksLike(expected))
            }
        }
    }

    /** Em cada fotograma o cartão enche a moldura: as bordas a meio são cartão e os cantos continuam redondos. */
    @Test
    fun theCardFollowsTheFrame() = onMain {
        val wrong = ArrayList<String>()
        for ((from, old) in sizes) for ((to, new) in sizes) for (you in listOf(false, true)) {
            if (from == to) continue
            val host = FrameLayout(context)
            host.addView(views(old, you).apply(context, host))
            host.shot(old)
            views(new, you).reapply(context, host.getChildAt(0))
            for (step in 0..4) {
                val t = step / 4f
                val frame = SizeF(old.width + (new.width - old.width) * t, old.height + (new.height - old.height) * t)
                val shot = host.shot(frame)
                if (!you) save("morph-$from-$to-$step", shot)
                val right = shot.width - 1
                val bottom = shot.height - 1
                val edges = listOf(0 to bottom / 2, right to bottom / 2, right / 2 to 0, right / 2 to bottom)
                val corners = listOf(0 to 0, right to 0, 0 to bottom, right to bottom)
                if (edges.any { (x, y) -> shot.getPixel(x, y) == Color.MAGENTA }) wrong += "$from-$to-$step you=$you: edge"
                if (corners.any { (x, y) -> shot.getPixel(x, y) != Color.MAGENTA }) wrong += "$from-$to-$step you=$you: corner"
            }
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}

private fun assertEquals(what: String, expected: Int, actual: Int, tolerance: Int) =
    assertTrue("$what: esperado $expected, saiu $actual", kotlin.math.abs(expected - actual) <= tolerance)

/** Iguais a olho nu: a tinta das máscaras arredonda de outra maneira no contorno dos círculos (2 em 255). */
private fun Bitmap.looksLike(other: Bitmap): Boolean {
    fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
    fun near(a: Int, b: Int) = listOf(Color.red(a) - Color.red(b), Color.green(a) - Color.green(b), Color.blue(a) - Color.blue(b)).all { kotlin.math.abs(it) <= 3 }
    val (mine, theirs) = pixels(this) to pixels(other)
    return mine.size == theirs.size && mine.indices.all { mine[it] == theirs[it] || near(mine[it], theirs[it]) }
}

/**
 * Leva as animações das peças ao fim: sem janela, o Android não as corre. A superfície do lançador (sempre tapada pelo
 * cartão) sai: um Canvas de software não a recorta e via-se nos cantos.
 */
internal fun View.settle() {
    if (id == android.R.id.background) visibility = View.INVISIBLE
    jumpDrawablesToCurrentState()
    if (this is ViewGroup) for (i in 0 until childCount) getChildAt(i).settle()
}
