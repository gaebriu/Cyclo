package com.gaebriu.cyclo.widget

import android.util.TypedValue
import android.widget.RemoteViews
import androidx.annotation.ColorRes
import androidx.annotation.IdRes
import com.gaebriu.cyclo.R
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * O morph dos widgets que mudam de tamanho. Ao redimensionar, a One UI anima a moldura do widget fotograma a
 * fotograma, já com o desenho do tamanho final lá dentro. Por isso nada tem o tamanho do cartão: o fundo estica com
 * a moldura ([surface]), cada peça fica presa às margens dela ([place]) e o que só existe nalguns tamanhos aparece
 * e desaparece com um fade ([show]).
 *
 * Ao abrir a app, o lançador estica o @android:id/background do @layout/widget_surface até ela (e ao contrário ao
 * fechar): tem de haver um só, liso, por baixo de tudo.
 *
 * Um widget novo: o layout começa por @layout/widget_surface, cada peça é uma vista com o estilo CycloWidgetPiece
 * (presa em cima, à esquerda) ou CycloWidgetPieceEnd (em baixo, à direita), e TODOS os tamanhos usam o mesmo layout
 * e desenham todas as peças, também as escondidas: é o que deixa o lançador animar de um para o outro. As zonas de
 * toque são vistas à parte (uma vista desativada engole os toques).
 *
 * As medidas são unidades do Figma, à escala de [canvas].
 */
internal class WidgetMorph(private val views: RemoteViews, private val canvas: WidgetCanvas, private val density: Float) {
    /** O fundo de um cartão de [width] x [height], da cor [color]: quatro cantos que nunca se deformam e duas faixas entre eles. */
    fun surface(width: Float, height: Float, @ColorRes color: Int) {
        val side = min(WidgetBackground.CornerExtent, min(width, height) / 2f)
        // Os cantos entram um pouco nas faixas: a One UI mostra o widget a uma escala fracionada e, só encostados,
        // via-se o fundo de ecrã numa risca fina entre eles.
        val corner = canvas.mask(side + Overlap, side + Overlap) { with(canvas) { cardShape(width, height) } }
        for (id in Corners) {
            views.setImageViewBitmap(id, corner)
            views.setColorStateList(id, "setImageTintList", color)
            size(id, corner.width, corner.height)
        }
        views.setColor(android.R.id.background, "setBackgroundColor", color)
        views.setViewOutlinePreferredRadius(android.R.id.background, WidgetBackground.HiddenRadius * canvas.pxPerUnit, TypedValue.COMPLEX_UNIT_PX)
        views.setColor(R.id.widget_surface_rows, "setBackgroundColor", color)
        views.setColor(R.id.widget_surface_columns, "setBackgroundColor", color)
        val inset = px(side)
        margin(R.id.widget_surface_rows, RemoteViews.MARGIN_TOP, inset)
        margin(R.id.widget_surface_rows, RemoteViews.MARGIN_BOTTOM, inset)
        margin(R.id.widget_surface_columns, RemoteViews.MARGIN_LEFT, inset)
        margin(R.id.widget_surface_columns, RemoteViews.MARGIN_RIGHT, inset)
    }

    /** Põe a peça [id] às distâncias dadas das margens da moldura. Sem [width], estica entre [left] e [right]. */
    fun place(@IdRes id: Int, width: Float?, height: Float, left: Float? = null, top: Float? = null, right: Float? = null, bottom: Float? = null) {
        if (width != null) views.setViewLayoutWidth(id, canvas.px(width).toFloat(), TypedValue.COMPLEX_UNIT_PX)
        views.setViewLayoutHeight(id, canvas.px(height).toFloat(), TypedValue.COMPLEX_UNIT_PX)
        left?.let { margin(id, RemoteViews.MARGIN_LEFT, px(it)) }
        top?.let { margin(id, RemoteViews.MARGIN_TOP, px(it)) }
        right?.let { margin(id, RemoteViews.MARGIN_RIGHT, px(it)) }
        bottom?.let { margin(id, RemoteViews.MARGIN_BOTTOM, px(it)) }
    }

    /** Mostra ou esconde a peça [id] com um fade. Sem mudança, o Android não repete a animação. */
    fun show(@IdRes id: Int, visible: Boolean) = views.setBoolean(id, "setEnabled", visible)

    /**
     * O topo de uma peça com o estilo CycloWidgetPieceRise, que está [RiseDp] mais acima nalguns tamanhos
     * ([raised]): desliza até lá em vez de saltar.
     */
    fun rise(@IdRes id: Int, top: Float, raised: Boolean) {
        views.setBoolean(id, "setEnabled", !raised)
        margin(id, RemoteViews.MARGIN_TOP, px(top) + if (raised) (RiseDp * density).roundToInt() else 0)
    }

    private fun px(units: Float) = (units * canvas.pxPerUnit).roundToInt()

    private fun size(id: Int, width: Int, height: Int) {
        views.setViewLayoutWidth(id, width.toFloat(), TypedValue.COMPLEX_UNIT_PX)
        views.setViewLayoutHeight(id, height.toFloat(), TypedValue.COMPLEX_UNIT_PX)
    }

    private fun margin(id: Int, side: Int, px: Int) = views.setViewLayoutMargin(id, side, px.toFloat(), TypedValue.COMPLEX_UNIT_PX)

    private companion object {
        /** O mesmo valor de animator/widget_rise.xml. */
        const val RiseDp = 15f

        /** Quanto cada canto entra nas faixas do fundo, em unidades do Figma. */
        const val Overlap = 2f

        val Corners = intArrayOf(R.id.widget_corner_0, R.id.widget_corner_1, R.id.widget_corner_2, R.id.widget_corner_3)
    }
}
