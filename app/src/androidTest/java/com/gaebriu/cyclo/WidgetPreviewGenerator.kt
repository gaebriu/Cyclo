package com.gaebriu.cyclo

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.SizeF
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.data.TimeToRest
import com.gaebriu.cyclo.ui.routine.RepeatOption
import com.gaebriu.cyclo.widget.BedtimeWidgets
import com.gaebriu.cyclo.widget.TimeToRestWidget
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale

/**
 * Gera as pré-visualizações dos widgets para a lista de widgets do lançador, com o MESMO código de
 * desenho dos widgets reais (BedtimeWidgets.routineViews e wakePreview, TimeToRestWidget.views) e os valores de exemplo do Figma.
 *
 * Não é um teste de comportamento: corre-se à mão quando o desenho dos widgets muda, e os PNG vão
 * para res/drawable-nodpi (inglês) e res/drawable-pt-nodpi (português):
 *
 *   ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.gaebriu.cyclo.WidgetPreviewGenerator
 *   adb pull /sdcard/Android/data/<applicationId>/files/widget-previews
 */
@RunWith(AndroidJUnit4::class)
class WidgetPreviewGenerator {
    @Test
    fun generate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val out = File(context.getExternalFilesDir(null), "widget-previews").apply { mkdirs() }
        for ((folder, locale) in listOf("drawable-nodpi" to Locale.ENGLISH, "drawable-pt-nodpi" to Locale.forLanguageTag("pt-PT"))) {
            val config = Configuration(context.resources.configuration).apply { setLocale(locale); densityDpi = 640 }
            val localized = context.createConfigurationContext(config)
            // 4 píxeis por unidade do Figma (xxxhdpi): nítido em qualquer ecrã.
            lateinit var routine: Bitmap
            lateinit var rest: Bitmap
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                routine = routinePreview(localized)
                rest = preview(localized, TimeToRestWidget.views(localized, TimeToRest.Left(7 * 60 + 30), SizeF(345f, 176f), you = false))
            }
            val wake = BedtimeWidgets.wakePreview(localized, pxPerUnit = 4f)
            val dir = File(out, folder).apply { mkdirs() }
            File(dir, "widget_routine_preview_image.png").outputStream().use { routine.compress(Bitmap.CompressFormat.PNG, 100, it) }
            File(dir, "widget_rest_preview_image.png").outputStream().use { rest.compress(Bitmap.CompressFormat.PNG, 100, it) }
            File(dir, "widget_wake_time_preview_image.png").outputStream().use { wake.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** O 4 x 2 do Figma, com as vistas do widget real. */
    private fun routinePreview(context: Context): Bitmap {
        val routine = Routine(1, context.getString(R.string.widget_preview_name), 0, 0, RepeatOption.JustOnce, 0, true, 0L)
        val content = BedtimeWidgets.RoutineContent(
            routine,
            routine.name,
            context.getString(R.string.widget_preview_wake),
            context.getString(R.string.repeat_just_once),
            active = true,
        )
        return preview(context, BedtimeWidgets.routineViews(context, 0, content, listOf(CardAction.Edit), SizeF(345f, 176f), you = false))
    }

    /** As vistas de um widget de 345 x 176, como o lançador as mostra. */
    private fun preview(context: Context, views: RemoteViews): Bitmap {
        val host = FrameLayout(context)
        host.addView(views.apply(context, host))
        val bitmap = Bitmap.createBitmap(345 * 4, 176 * 4, Bitmap.Config.ARGB_8888)
        host.measure(MeasureSpec.makeMeasureSpec(bitmap.width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(bitmap.height, MeasureSpec.EXACTLY))
        host.layout(0, 0, bitmap.width, bitmap.height)
        host.settle()
        host.draw(Canvas(bitmap))
        return bitmap
    }
}
