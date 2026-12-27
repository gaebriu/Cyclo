package com.gaebriu.cyclo.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp

/**
 * Tempos e curvas das animações. O Figma não os define, por isso são PROPOSTAS
 * para afinares à vista na app a correr.
 *
 * As molas vêm todas dos presets do motor de animações ([CycloSprings], em Springs.kt); aqui ficam
 * com o nome do sítio onde se usam. Animações novas usam os presets.
 */
object CycloMotion {
    // Introduction 0
    const val GlowDurationMs = 1800
    /**
     * Beta 2.2: as letras começam quando a luz do Introduction 0 já vai a ~1/3 (a mola [LightRise]
     * do brilho); o "Hello!" acaba com a cena já assente e a respiração do brilho começa aí.
     */
    const val LettersStartDelayMs = 300

    /**
     * O "Hello" dura 2,3 s, do início da primeira letra ao fim da última (Beta 2.2; era 2 s): cada
     * letra 1,7 s, 120 ms depois da anterior. É o ritmo de todos os textos letra a letra.
     */
    const val HelloDurationMs = 2300
    const val LetterStaggerMs = 120

    /** Espaçamento máximo entre letras do "Hello" (20 % do tamanho da letra; era 15 %), a fechar até zero. */
    const val HelloLetterSpacingEm = 0.2f

    /** O Get started entra com a última letra a meio (o "Hello!" acaba aos 2,6 s). */
    const val ButtonsDelayMs = 1900
    const val ButtonsDurationMs = 700

    /** Distância de onde os botões sobem. */
    val ButtonsRise = 72.dp

    /** Desaceleração suave (Material 3, "emphasized decelerate"). */
    val Decelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /**
     * Subida e descida de ecrãs inteiros (Introduction 1...). Mola sem ressalto, ao estilo
     * de uma folha do iOS / Material You: reage ao toque e pode ser interrompida sem saltos.
     * O fade e o desfoque dos textos seguem o progresso desta mola, por isso têm a mesma duração.
     */
    val ScreenRiseSpring = CycloSprings.Sheet.precise

    /**
     * Onde as molas das páginas e dos ecrãs que sobem (o `cover` do CycloApp, as Introduction e o
     * editor, o deslize das Settings, Feed ↔ Saved) dão o movimento por acabado, em fração de ecrã.
     * Cyclo 3.2.2: com 0,0005 a mola parava a ~1,3 px do fim num ecrã de 2400 px, quando já só andava
     * ~0,17 px por fotograma, e o último fotograma saltava esse 1,3 px (o "teletransporte" ao chegar ao
     * topo; o mesmo mecanismo do 0,01 da Beta 2.2, só mais pequeno). Com este valor, o último salto fica
     * abaixo de 0,25 px até em ecrãs de 3200 px: invisível. O movimento à vista não muda; só a cauda
     * sub-píxel fica ~0,1 s mais longa. Ver RiseEndTest.
     *
     * Cyclo 3.2.3: este limiar tem de ir NA MOLA ([CycloSpring.precise]); passado só ao Animatable
     * não chegava às molas dadas no animateTo, que acabavam no 0,01 do Compose.
     */
    const val PageThreshold = 0.00006f

    /**
     * Páginas (Feed / rotinas guardadas / Tracking, lado a lado; as Introduction e o editor,
     * empilhadas): quanto andam com o gesto de voltar completo (o resto faz a mola ao largar).
     */
    const val PageBackReach = 0.35f


    /** Desaparecimento do texto "Scroll or tap to interact". */
    const val HintFadeDurationMs = 350

    /** Transição da caixa do nome entre escrever e ouvir (ícones, borda, textos). */
    val ListeningSpring = CycloSprings.fromStiffness(Spring.StiffnessMediumLow, 0.8f).float

    /** O texto da caixa vazia a afastar-se com a primeira letra: rápido e sem ressalto. */
    val PlaceholderSpring = CycloSprings.fromStiffness(1600f, 1f).float

    /** Volta de um ciclo dos gradientes animados da caixa a ouvir (texto e borda, da esquerda para a direita). */
    const val ListeningShimmerMs = 2200

    /** A caixa do nome a ir para cima do teclado (e a voltar). Mola suave, ao estilo iOS / Material You. */
    val KeyboardSpring = CycloSprings.Overlay.float

    /** Fades de elementos soltos (ex.: o subtítulo do Introduction 3 com o teclado). Mola sem ressalto. */
    val FadeSpring = CycloSprings.Gentle.float

    /** Zoom out subtil de um botão enquanto está carregado: botões grandes e botões só de ícone. */
    const val ButtonPressScale = 0.96f
    const val IconButtonPressScale = 0.88f

    /** Mola do zoom dos botões: responde logo ao toque e assenta com um ligeiro ressalto. */
    val PressSpring = CycloSprings.Press.float

    /** Caixa do nome ao completar o ditado: a de escrever entra com zoom in, a de ouvir sai com zoom out. */
    const val CompletionZoom = 0.94f
    val CompletionSpring = spring<Float>(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)

    /** Menus e folhas que aparecem por cima do ecrã (entrada e saída). */
    val OverlaySpring = CycloSprings.Overlay.float

    /**
     * Fade do ecrã de abertura (#010101) para o primeiro ecrã. Curto, porque a entrada do
     * Introduction 0 já começa por trás da abertura.
     */
    const val SplashFadeDurationMs = 250L

    /**
     * O sol do Introduction 2 roda com as rodas da hora (Beta 2.2: com o movimento CONTÍNUO delas,
     * e não um salto por valor). Graus por valor, iguais nos dois formatos e nas duas rodas: à mesma
     * velocidade da roda, o sol roda à mesma velocidade. 15° por valor: as 24 horas dão uma volta.
     * (Até à 3.4.3 um minuto valia 6°, e com os minutos o sol andava 2,5 vezes mais devagar.)
     * Sentido horário ao aumentar, anti-horário ao diminuir. O AM-PM-Slider não mexe o sol (Beta 2.3).
     */
    const val SunDegreesPerValue = 15f

    /**
     * Regresso do scroll à ponta depois de esticar (rubber band) e o bounce de um lançamento que
     * bate na ponta, como no iOS: mola criticamente amortecida, sem oscilar.
     */
    val ScrollBounceSpring = CycloSprings.Bounce.float

    /** A caixa do nome do Introduction 5 a alargar ao escrever (e a voltar): a mesma mola do teclado. */
    val NameFieldExpandSpring = KeyboardSpring

    /** Introduction 7: tempo de espera depois das animações, antes de ir para o Feed. */
    const val AllSetHoldMs = 1000L

    /**
     * Entrada do Feed (ao abrir a app ou ao acabar o tutorial): cada bloco aparece com fade,
     * desfoque 6 a 0 e uma subida curta, um a seguir ao outro. PROPOSTAS.
     */
    const val FeedRevealStaggerMs = 90
    val FeedRevealRise = 24.dp

    /**
     * Os blocos do Feed começam a entrar quando o brilho do topo ([CycloSprings.FeedGlow]) já vai
     * nesta fração (Beta 2.2: ~0,2 s depois de ele nascer).
     */
    const val FeedRevealGlowStart = 0.3f

    /** Troca entre o Feed e as rotinas guardadas sem animações no sistema: só o fade. */
    const val TabSwitchDurationMs = 320

    /** Feed ⇄ rotinas guardadas com o dedo: fração da largura a partir da qual a página muda ao largar. */
    const val PageSwipeThreshold = 0.5f

    /** Velocidade (larguras por segundo) a partir da qual um lançamento muda de página, mesmo curto. */
    const val PageFlingVelocity = 0.55f

    /** A página que sai, enquanto a outra entra, fica um pouco mais escura (opacidade mínima). */
    const val PageOutgoingAlpha = 0.4f

    /** Reordenar (long press e arrastar): o cartão cresce um pouco e ganha sombra. */
    const val DragLiftScale = 1.04f

    /** Arrastar perto do topo ou do fundo faz scroll, até esta velocidade (dp por frame a 60 Hz). */
    const val DragAutoScrollMaxDp = 14f


    /** Quanto tempo a barra de baixo (undo-action) fica à vista antes de sair sozinha. */
    const val MessageDurationMs = 4000L

    /** A barra de baixo (undo-action) a entrar e a sair. */
    val MessageSpring = OverlaySpring

    /** Caixa de pesquisa das rotinas guardadas a abrir e fechar. */
    val SearchSpring = KeyboardSpring

    /** Cartões das rotinas a mudar (ligar/desligar, aparecer, desaparecer). */
    val CardSpring = CycloSprings.Gentle.float

    /** Cores do brilho a mudar de faixa horária (ex.: às 15 h). Lento, para quase não se notar. PROPOSTA. */
    const val SkyChangeDurationMs = 2400

    /**
     * Número da cafeína a rolar: o novo entra por baixo (ou por cima, ao tirar) e o antigo sai,
     * com fade e desfoque. Mola rápida com um ressalto muito leve. PROPOSTA.
     */
    val CounterSpring = CycloSprings.Snappy.float

    /** Quanto o número da cafeína se desloca a rolar, em fração da sua altura. */
    const val CounterRollDistance = 0.7f

    /**
     * Beta 3.1: nos contadores, cada algarismo rola sozinho, da direita para a esquerda; este é o
     * atraso entre um algarismo que muda e o seguinte à esquerda.
     */
    const val CounterDigitStaggerMs = 40L

    /** A largura de cada algarismo a abrir ou fechar espaço (o "−" vai atrás): como os vizinhos no reordenar. */
    val CounterWidthSpring = CycloSprings.Reflow.float

    /**
     * A bola acaba a menos de um píxel do ponto (fração do medidor). O 0,01 do Compose parava-a a ~3 dp
     * e saltava o resto (ver [CycloSpring.precise]).
     */
    private const val MoodSettleThreshold = 0.001f

    /**
     * Bola do medidor de emoções a assentar num ponto depois de a largar: parte com a velocidade do
     * dedo e assenta com um ressalto curto. PROPOSTA.
     */
    val MoodSettleSpring = CycloSprings.MoodSettle.spec(MoodSettleThreshold)
    val MoodSettleEndSpring = CycloSprings.MoodSettleEnd.spec(MoodSettleThreshold)

    /** A bola do medidor cresce um pouco enquanto se segura (e volta com uma mola). */
    const val MoodBallHeldScale = 1.2f
    val MoodBallScaleSpring = CycloSprings.MoodHold.float

    /** A caixa das horas (e dos minutos) cresce um nadinha enquanto se segura, com a mola da bola. */
    const val PickerHeldScale = 1.05f

    /** Quanto o lançamento conta para escolher o ponto (segundos de movimento projetado). */
    const val MoodFlingProjectionS = 0.12f

    /** Resistência para lá das pontas do medidor (fração do que o dedo anda) e o máximo que passa. */
    const val MoodRubberBand = 0.3f
    const val MoodRubberBandMax = 0.06f

    /** Menus (action-menu): de onde partem, a crescer do botão, com desfoque (a altura chega depois). */
    const val MenuStartScale = 0.72f
    const val MenuStartScaleY = 0.64f

    /** Menus (action-menu) a abrir: mola com um ressalto muito leve no zoom. PROPOSTA. */
    val MenuOpenSpring = CycloSprings.Enter.float

    /** Menus (action-menu) a fechar: mais rápido e sem ressalto. PROPOSTA. */
    val MenuCloseSpring = CycloSprings.Exit.float
}
