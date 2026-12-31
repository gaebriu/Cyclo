package com.gaebriu.cyclo

import android.app.Application
import android.content.res.Configuration
import com.gaebriu.cyclo.reminder.CycloSync
import com.gaebriu.cyclo.widget.BedtimeWidgets

/**
 * O que é do processo inteiro. O [CycloSync] arranca com o ecrã da app (MainActivity) e não aqui (Cyclo 3.4.5): o
 * widget do tempo até acordar pode acordar o processo a cada minuto, e cada arranque recalculava tudo.
 */
class CycloApplication : Application() {
    private var fontScale = 0f
    private var palette = true

    override fun onCreate() {
        super.onCreate()
        fontScale = resources.configuration.fontScale
        palette = BedtimeWidgets.systemPalette(this)
    }

    /**
     * O tamanho de letra do sistema mudou: os textos dos widgets (desenhados com a Google Sans em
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
