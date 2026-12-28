package com.gaebriu.cyclo.ui.components

import android.graphics.RuntimeShader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.ui.dictation.VoiceMotion
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.FigmaBlur
import com.gaebriu.cyclo.ui.theme.smoothStep
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/*
 * A caixa que ouve (Cyclo 3.4.4): o fundo, a luz e o ícone, iguais na caixa de descrever uma rotina
 * (8186:574) e nas caixas de texto a ouvir (8119:355).
 */

/**
 * A luz da caixa. Tudo se lê só ao desenhar.
 *
 * @param energy de 0 (em repouso, o Figma) a 1 (a voz no máximo).
 * @param wide de 0 (o fx de 102 dp, à esquerda) a 1 (o de 315, a toda a largura).
 * @param red de 0 (#4A3C99) a 1 (#993C53, não se percebeu).
 */
@Stable
internal class VoiceLight(
    val motion: VoiceMotion,
    val energy: () -> Float = { motion.level },
    val wide: () -> Float = { 0f },
    val red: () -> Float = { 0f },
)

private val FailedColor = Color(0xFF993C53)

/**
 * O vidro com a luz por trás, num só desenho. No Figma a luz é um retângulo ("fx", 24 dp de altura a 39 %)
 * ATRÁS da caixa: o desfoque de fundo dela (63) faz dele um gradiente e o #101011 em Luminosity escurece-o,
 * ficando só com a cor. Aqui o shader faz as mesmas contas de uma vez: o retângulo já desfocado (a
 * integral da gaussiana, exata), a Luminosity e a sombra interior (0, -2, desfoque 9, 63 %). Por isso:
 * - é igual com e sem as texturas avançadas (pedido do utilizador: sem o desfoque e a Luminosity não há
 *   luz), sem amostrar o que está por trás, que é sempre o #010101 da página;
 * - a altura pode mudar a cada fotograma sem desfocar nada outra vez;
 * - o grão de meio nível de cor tira as riscas aos roxos muito escuros.
 *
 * Com [energy] a 0 é o Figma (a menos de um nível de cor da imagem exportada). A voz acende uma luz por
 * cima do vidro que nasce do fundo da caixa: fica no roxo e deixa a parte de cima, onde se lê, mais escura.
 */
private const val VoiceGlassShader = """
uniform float2 size;
uniform float dp;
uniform float sigma;
uniform float time;
uniform float calm;
uniform float energy;
uniform float wide;
uniform float tones;
layout(color) uniform half4 base;
layout(color) uniform half4 blue;
layout(color) uniform half4 violet;
layout(color) uniform half4 fill;

float erf(float x) {
    float a = abs(x);
    float d = 1.0 + (0.278393 + (0.230389 + 0.078108 * a * a) * a) * a;
    d *= d;
    return sign(x) * (1.0 - 1.0 / (d * d));
}
// Quanto de um lado do retângulo se vê em p, depois de desfocado com s.
float side(float p, float from, float to, float s) {
    float k = 1.0 / (1.41421 * s);
    return 0.5 * (erf((to - p) * k) - erf((from - p) * k));
}
float lum(float3 c) { return dot(c, float3(0.3, 0.59, 0.11)); }
float3 setLum(float3 c, float l) {
    c += l - lum(c);
    float lo = min(c.r, min(c.g, c.b));
    float hi = max(c.r, max(c.g, c.b));
    if (lo < 0.0) c = l + (c - l) * l / (l - lo);
    if (hi > 1.0) c = l + (c - l) * (1.0 - l) / (hi - l);
    return c;
}
float edge(float2 p, float r) {
    float2 q = abs(p - size * 0.5) - size * 0.5 + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

// O mesmo, com a imagem espelhada nas bordas da caixa, como o desfoque de fundo do Figma.
float mirrored(float p, float from, float to, float end) {
    return side(p, from, to, sigma) + side(-p, from, to, sigma) + side(2.0 * end - p, from, to, sigma);
}

half4 main(float2 p) {
    float open = 1.0 - (1.0 - energy) * (1.0 - energy);
    float left = 15.0 * dp;
    float right = mix(117.0 * dp, size.x - left, max(wide, open));

    // O fx, atrás do vidro.
    float fx = mirrored(p.x, left, right, size.x) * mirrored(p.y, size.y - 25.0 * dp, size.y - dp, size.y);
    float3 behind = mix(float3(0.004), base.rgb, clamp(fx * 0.39 * (1.0 + 0.35 * calm), 0.0, 1.0));
    float3 c = setLum(behind, lum(fill.rgb));

    // A luz da voz: nasce do fundo, sobe com ela e ondula devagar entre os dois tons.
    float x = p.x / size.x;
    float wave = 1.0 + 0.20 * sin(x * 4.7 + time * 1.1) + 0.13 * sin(x * 8.3 - time * 1.7);
    float height = dp * mix(10.0, 24.0, open) * wave;
    float up = size.y - p.y;
    float glow = exp(-up * up / (2.0 * height * height)) * side(p.x, mix(left, 0.0, open), mix(right, size.x, open), 42.0 * dp);
    float3 tone = mix(blue.rgb, violet.rgb, 0.5 + 0.5 * sin(x * 3.1 + time * 0.8));
    float3 lit = mix(base.rgb, tone, 0.55 * tones * open * exp(-up / (9.0 * dp)));
    c = mix(c, lit, 0.62 * open * glow);

    // A sombra interior: a forma, 2 dp acima e desfocada, vista por dentro.
    float d = edge(p + float2(0.0, 2.0 * dp), 16.0 * dp);
    float rim = 0.5 + 0.5 * erf(d / (1.41421 * 3.9 * dp));
    c = mix(c, base.rgb, rim * mix(0.63, 0.85, open));

    float grain = fract(52.9829189 * fract(dot(p, float2(0.06711056, 0.00583715))));
    return half4(half3(c + (grain - 0.5) / 255.0), 1.0);
}
"""

/** O shader de uma caixa, com os valores que não mudam já postos. */
internal class VoiceGlass {
    private val shader = RuntimeShader(VoiceGlassShader).apply {
        setColorUniform("blue", CycloColors.MoodBlue.toArgb())
        setColorUniform("violet", CycloColors.MoodViolet.toArgb())
        setColorUniform("fill", CycloColors.GlassFill.toArgb())
    }
    private val brush = ShaderBrush(shader)

    /** [amount]: quanto dele já se vê, por cima da caixa de escrever (a caixa de texto a passar a ouvir). */
    fun draw(scope: DrawScope, shape: Path, light: VoiceLight, amount: Float = 1f) = with(scope) {
        val motion = light.motion
        val red = light.red().coerceIn(0f, 1f)
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("dp", density)
        shader.setFloatUniform("sigma", FigmaBlur.Voice / 2f * density)
        shader.setFloatUniform("time", motion.time)
        // Em silêncio a luz respira muito devagar (uns 5 s por ciclo).
        shader.setFloatUniform("calm", motion.idle * sin(motion.time * 1.25f))
        shader.setFloatUniform("energy", light.energy().coerceIn(0f, 1f))
        shader.setFloatUniform("wide", light.wide().coerceIn(0f, 1f))
        shader.setFloatUniform("tones", 1f - red)
        shader.setColorUniform("base", lerp(CycloColors.Accent, FailedColor, red).toArgb())
        drawPath(shape, brush, alpha = amount)
    }
}

/** O fundo da caixa de descrever, que muda de altura com o texto. */
@Composable
internal fun Modifier.voiceGlass(light: VoiceLight): Modifier {
    val glass = remember { VoiceGlass() }
    return drawWithCache {
        val shape = roundRectPath(size.width, size.height, CycloDimens.InputRadius.toPx())
        onDrawBehind { glass.draw(this, shape, light) }
    }
}

// graphic_eq (8186:1100), grelha de 15: o centro e a altura de cada barra, todas com 1,52 de largura.
private val BarX = floatArrayOf(2.336f, 4.916f, 7.5f, 10.075f, 12.663f)
private val BarFull = floatArrayOf(2.765f, 7.942f, 13.1f, 7.942f, 2.765f)
private const val BarWidth = 1.52f

/** As barras em baixo: um ponto nas pontas e pouco mais ao meio. */
private val BarLow = floatArrayOf(1.53f, 2.5f, 3.6f, 2.5f, 1.53f)

// wb_sunny (8186:1110): o disco e os oito raios (do centro à ponta de cada um, por dentro do redondo).
private const val SunDisc = 3.75f
private const val RayWidth = 1.656f
private const val RayFrom = 5.7f
private const val RayTo = 6.32f

/**
 * O ícone de 15 dp da caixa: as barras do graphic_eq a seguir a voz e o sol do wb_sunny a respirar. São
 * o mesmo desenho: as barras juntam-se na do meio, que arredonda até ser o disco, e os raios saem dele.
 *
 * @param sun de 0 (as barras) a 1 (o sol).
 * @param breath de 0 (o sol do Figma) a 1 (inspirou: raios mais compridos). O sol não roda.
 */
internal fun DrawScope.drawVoiceIcon(motion: VoiceMotion, sun: Float, breath: Float, color: Color) {
    motion.time
    val u = density
    val c = 7.5f
    val gather = 1f - smoothStep(sun, 0f, 0.6f)
    val round = smoothStep(sun, 0.25f, 0.85f)
    for (i in BarX.indices) {
        val middle = i == 2
        if (!middle && gather <= 0f) continue
        val bar = lerp(BarLow[i], BarFull[i], motion.bars[i])
        val disc = (SunDisc + 0.22f * breath) * 2f
        val w = if (middle) lerp(BarWidth, disc, round) else BarWidth
        val h = maxOf(if (middle) lerp(bar, disc, round) else bar * gather, w)
        val x = c + (BarX[i] - c) * gather
        drawRoundRect(color, Offset((x - w / 2f) * u, (c - h / 2f) * u), Size(w * u, h * u), CornerRadius(w / 2f * u))
    }
    val grow = smoothStep(sun, 0.55f, 1f)
    if (grow <= 0f) return
    for (i in 0 until 8) {
        // Os quatro raios das diagonais vão um nadinha atrás dos outros, como quem enche o peito.
        val b = if (i % 2 == 0) breath else breath.pow(1.5f)
        val from = lerp(SunDisc - RayWidth / 2f, RayFrom, grow)
        val to = lerp(from, RayTo + RayBreath * b, grow)
        val angle = i * PI.toFloat() / 4f
        val dx = cos(angle)
        val dy = sin(angle)
        drawLine(
            color,
            Offset((c + dx * from) * u, (c + dy * from) * u),
            Offset((c + dx * to) * u, (c + dy * to) * u),
            RayWidth * u,
            StrokeCap.Round,
        )
    }
}

/** Quanto cada raio cresce ao inspirar (grelha de 15). */
private const val RayBreath = 1.15f
