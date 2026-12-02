package com.gaebriu.cyclo

import android.app.Application
import android.content.res.Configuration
import com.gaebriu.cyclo.reminder.CycloSync
import com.gaebriu.cyclo.widget.BedtimeWidgets

/** Arranca o que acompanha os dados enquanto a app corre: o lembrete e os widgets (ver [CycloSync]). */
class CycloApplication : Application() {
    private var fontScale = 0f
    private var palette = true

    override fun onCreate() {
        super.onCreate()
        fontScale = resources.configuration.fontScale
        palette = BedtimeWidgets.systemPalette(this)
        CycloSync.start(this)
        // O grão dos brilhos (Noise do Figma) calcula-se já, em segundo plano, para o primeiro ecrã.
        com.gaebriu.cyclo.ui.effects.FigmaNoise.prewarm(resources.displayMetrics.density)
    }

    /**
     * O tamanho de letra do sistema mudou: os textos dos widgets (desenhados com a Inter em
     * bitmaps, ver WidgetText) voltam a ser desenhados no tamanho novo. A Paleta de cores do
     * Android foi ligada ou desligada (Cyclo 3.2.8): os widgets trocam de aspeto. (As cores da
     * paleta e o modo claro/escuro não precisam disto: o lançador resolve-as sozinho.)
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val nowPalette = BedtimeWidgets.systemPalette(this)
        if (newConfig.fontScale != fontScale || nowPalette != palette) {
            fontScale = newConfig.fontScale
            palette = nowPalette
            CycloSync.refresh(this)
        }
    }
}
