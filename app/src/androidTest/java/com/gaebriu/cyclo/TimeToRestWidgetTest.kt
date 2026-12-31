package com.gaebriu.cyclo

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.SizeF
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaebriu.cyclo.data.TimeToRest
import com.gaebriu.cyclo.widget.TimeToRestWidget
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

/** O widget do tempo até acordar (8207:65), desenhado sem lançador: cada situação nas duas línguas e nos três aspetos. */
@RunWith(AndroidJUnit4::class)
class TimeToRestWidgetTest {
    private val target: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val figma = SizeF(345f, 176f)

    private fun context(language: String, night: Boolean = false) = target.createConfigurationContext(
        Configuration(target.resources.configuration).apply {
            setLocale(Locale.forLanguageTag(language))
            uiMode = uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or
                if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        },
    )

    private fun Context.show(rest: TimeToRest, you: Boolean, size: SizeF = figma): ViewGroup =
        FrameLayout(this).also { it.addView(TimeToRestWidget.views(this, rest, size, you).apply(this, it)) }

    private fun ViewGroup.shot(size: SizeF = figma): Bitmap {
        val density = resources.displayMetrics.density
        val w = (size.width * density).roundToInt()
        val h = (size.height * density).roundToInt()
        measure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
        layout(0, 0, w, h)
        settle()
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { draw(Canvas(it)) }
    }

    private fun save(name: String, bitmap: Bitmap) {
        val out = File(target.getExternalFilesDir(null), "widget-rest").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private val ViewGroup.spoken get() = findViewById<View>(R.id.widget_root).contentDescription.toString()

    private val bars = listOf(R.id.rest_bar_0, R.id.rest_bar_1, R.id.rest_bar_2, R.id.rest_bar_3, R.id.rest_bar_4, R.id.rest_bar_5)

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    @Test
    fun whatTheWidgetSays() = onMain {
        fun left(hours: Int, minutes: Int) = TimeToRest.Left(hours * 60 + minutes)
        val expected = listOf(
            left(7, 30) to listOf("7 hours and 30 minutes until you wake up, 5 cycles", "7 horas e 30 minutos até acordares, 5 ciclos"),
            left(7, 0) to listOf("7 hours until you wake up, 4 cycles", "7 horas até acordares, 4 ciclos"),
            left(1, 30) to listOf("1 hour and 30 minutes until you wake up, 1 cycle", "1 hora e 30 minutos até acordares, 1 ciclo"),
            left(1, 1) to listOf("1 hour and 1 minute until you wake up, 0 cycles", "1 hora e 1 minuto até acordares, 0 ciclos"),
            left(0, 45) to listOf("45 minutes until you wake up, 0 cycles", "45 minutos até acordares, 0 ciclos"),
            left(0, 1) to listOf("1 minute until you wake up, 0 cycles", "1 minuto até acordares, 0 ciclos"),
            left(10, 29) to listOf("10 hours and 29 minutes until you wake up, 6 cycles", "10 horas e 29 minutos até acordares, 6 ciclos"),
            left(10, 30) to listOf("10 hours and 30 minutes until you wake up", "10 horas e 30 minutos até acordares"),
            left(24, 0) to listOf("24 hours until you wake up", "24 horas até acordares"),
            TimeToRest.MoreThanADay to listOf("More than a day until you wake up", "Mais de um dia até acordares"),
            TimeToRest.NoRoutines to listOf("No routines yet, Create one to get started", "Ainda não há rotinas, Cria uma para começar"),
            TimeToRest.NoWake to listOf("No wake-up coming up, Set a routine to get started", "Sem hora de acordar, Marca uma rotina para começar"),
        )
        for ((index, language) in listOf("en", "pt-PT").withIndex()) for ((rest, spoken) in expected) {
            val host = context(language).show(rest, you = false)
            assertEquals(spoken[index], host.spoken)
            val button = if (rest is TimeToRest.Left) View.VISIBLE else View.GONE
            for (id in listOf(R.id.rest_update_fill, R.id.rest_update_icon, R.id.rest_update)) {
                assertEquals("$rest", button, host.findViewById<View>(id).visibility)
            }
            val cycles = (rest as? TimeToRest.Left)?.cycles
            assertEquals("$rest", cycles != null, host.findViewById<View>(R.id.rest_cycles).isEnabled)
            assertEquals("$rest", cycles ?: 0, bars.count { host.findViewById<View>(it).isEnabled })
        }
    }

    /** Guarda as imagens (para ver à mão) e confirma as cores do Figma no aspeto normal. */
    @Test
    fun drawnLikeTheFigma() = onMain {
        val cases = mapOf(
            "0730" to TimeToRest.Left(450), "0045" to TimeToRest.Left(45), "2059" to TimeToRest.Left(20 * 60 + 48),
            "wake" to TimeToRest.WakeUp, "day" to TimeToRest.MoreThanADay, "none" to TimeToRest.NoRoutines, "off" to TimeToRest.NoWake,
        )
        for (language in listOf("en", "pt-PT")) for ((name, rest) in cases) {
            save("$language-$name-solid", context(language).show(rest, you = false).shot())
            save("$language-$name-light", context(language).show(rest, you = true).shot())
            save("$language-$name-dark", context(language, night = true).show(rest, you = true).shot())
        }
        // Uma moldura mais alta: a folga fica a meio.
        save("tall-solid", context("en").show(cases.getValue("0730"), you = false, size = SizeF(356f, 210f)).shot(SizeF(356f, 210f)))

        val density = target.resources.displayMetrics.density
        val shot = context("en").show(cases.getValue("0730"), you = false).shot()
        fun at(x: Float, y: Float) = shot.getPixel((x * density).roundToInt(), (y * density).roundToInt())
        assertEquals("fundo", 0xFF101011.toInt(), at(172f, 40f))
        assertEquals("quinta barra", 0xFF4A3C99.toInt(), at(165f, 83.5f))
        // #A3A2A7 a 24 % sobre o #101011.
        assertEquals("sexta barra", 0x33.toFloat(), android.graphics.Color.red(at(199f, 83.5f)).toFloat(), 1f)
        assertEquals("botão", 0x33.toFloat(), android.graphics.Color.red(at(296f, 34.5f)).toFloat(), 1f)
    }
}
