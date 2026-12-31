package com.gaebriu.cyclo.ui.settings

import com.gaebriu.cyclo.ui.components.smoothRoundRectPath
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import com.gaebriu.cyclo.ui.components.CycloRoundButton
import com.gaebriu.cyclo.ui.components.MorphGlyphs
import com.gaebriu.cyclo.ui.components.MorphIcon
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalResources
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.CardButtonSlots
import com.gaebriu.cyclo.ui.components.BarHeight
import com.gaebriu.cyclo.ui.components.playRejectShake
import com.gaebriu.cyclo.ui.main.LocalPageSwipeExclusions
import com.gaebriu.cyclo.ui.main.PageSwipeExclusions
import com.gaebriu.cyclo.ui.main.label
import com.gaebriu.cyclo.ui.theme.rubberBand
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.FrameRateCategory
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.preferredFrameRate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.AgeRange
import com.gaebriu.cyclo.data.Chronotype
import com.gaebriu.cyclo.data.CycloData
import com.gaebriu.cyclo.data.CycloPrompt
import com.gaebriu.cyclo.data.PromptRules
import com.gaebriu.cyclo.data.FallAsleepTime
import com.gaebriu.cyclo.ui.components.ActionMenuItem
import com.gaebriu.cyclo.ui.components.AnchoredMenuHost
import com.gaebriu.cyclo.ui.components.BottomSheetHost
import com.gaebriu.cyclo.ui.components.CycloActionMenu
import com.gaebriu.cyclo.ui.components.CycloBigSheet
import com.gaebriu.cyclo.ui.components.CycloIcon
import com.gaebriu.cyclo.ui.components.SwitchRow
import androidx.compose.runtime.key
import androidx.compose.ui.layout.layout
import com.gaebriu.cyclo.ui.components.cycloCard
import com.gaebriu.cyclo.ui.components.growsWithContent
import com.gaebriu.cyclo.ui.components.leavingBox
import com.gaebriu.cyclo.ui.components.rememberSwaps
import com.gaebriu.cyclo.ui.components.cycloPressable
import com.gaebriu.cyclo.ui.effects.BackGestureVelocity
import com.gaebriu.cyclo.ui.effects.Backdrop
import com.gaebriu.cyclo.ui.effects.LocalBackdrop
import com.gaebriu.cyclo.ui.effects.LocalCoverDrag
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.backdropSource
import com.gaebriu.cyclo.ui.effects.chromeHidden
import com.gaebriu.cyclo.ui.effects.keepLiveDuringCrossfade
import com.gaebriu.cyclo.ui.effects.rememberBackdropLayer
import com.gaebriu.cyclo.ui.effects.rememberChromeHide
import com.gaebriu.cyclo.ui.effects.trackChromeHide
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.i18n.AppLanguage
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.icons.CycloIconPaths
import com.gaebriu.cyclo.ui.main.MainEdgeFades
import com.gaebriu.cyclo.ui.main.PromptCard
import com.gaebriu.cyclo.ui.main.PromptSlot
import com.gaebriu.cyclo.ui.screens.IntroSwipe
import com.gaebriu.cyclo.ui.screens.introSwipeDecision
import com.gaebriu.cyclo.ui.screens.PagePosition
import com.gaebriu.cyclo.ui.main.LocalCoverChrome
import com.gaebriu.cyclo.ui.main.PublishTopChrome
import com.gaebriu.cyclo.ui.main.TopChromeState
import com.gaebriu.cyclo.ui.main.coverChromeHidden
import com.gaebriu.cyclo.ui.components.PressState
import com.gaebriu.cyclo.ui.components.rememberPressState
import com.gaebriu.cyclo.ui.scroll.cycloVerticalScroll
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.theme.CycloType
import com.gaebriu.cyclo.ui.time.LocalTimeFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.math.abs

// Medidas do Figma (Settings 6012:34 e as subpáginas 6013:224…533, frames de 393 x 852).
/** Do título ao texto por baixo dele (Sleep profile e About), e do cabeçalho ao conteúdo. */
private val TitleToDescription = 15.dp
private val HeaderToContent = 24.dp
private val RowGap = 15.dp

/** No Sleep profile, as linhas ficam a 14 dp umas das outras. */
private val SleepRowGap = 14.dp


/** As linhas do Format & Language têm 48 dp; as outras, [CycloDimens.RowHeight]. */
private val FormatRowHeight = 48.dp

/** As linhas com o círculo e o ícone (a página principal, Export, Restore, What's new, GitHub). */
private val NavRowHeight = 54.dp

/** card-buttons-b (8151:174): 345 x 49. */
private val CardButtonsRowHeight = 49.dp

/** Do fim de um grupo ao seguinte (ex.: o new-update-group antes das linhas). */
private val SectionGap = 24.dp

/** Da linha ao texto de ajuda por baixo (15 dp, como todas as distâncias das subpáginas). */
private val RowToDescription = 15.dp
private val RowInset = 15.dp

/** Espaço mínimo entre o nome e o valor de uma linha. */
private val RowLabelGap = 9.dp

/** Onde o valor acaba quando há seta (a seta de 24 dp fica a 15 dp da direita, 6 dp depois do valor). */
private val ValueEndWithArrow = 45.dp

/** As linhas da página principal (sleep-profile-group-b…): o círculo de 24 dp a 15 dp da esquerda, o ícone de 16 dp e o texto a 54 dp. */
private val NavCircle = 24.dp
private val NavIcon = 16.dp
private val NavTextStart = 54.dp

/**
 * A página principal, por baixo da subpágina que entra: recua para a esquerda este tanto da largura
 * (como no iOS) e escurece com o véu dos ecrãs que recuam.
 */

/** O swipe para a direita só começa quando o movimento é pelo menos isto mais horizontal do que vertical. */
private const val HorizontalDominance = 1.2f

/** Os menus das definições (só um aberto de cada vez). */
private enum class SettingsMenu { None, Chronotype, FallAsleep, TimeFormat, Language }

/**
 * As subpáginas (Cyclo 3.1, 6013:224…533; Routines 8151:155 na 3.4.2): o nome (o título da subpágina e o da linha na página
 * principal), a cor do círculo e o ícone (16 dp).
 */
private enum class SettingsPage(
    @StringRes val title: Int,
    val color: Color,
    val icon: String,
) {
    SleepProfile(R.string.settings_sleep_profile, Color(0xFF4A3C99), CycloAppIconPaths.PersonRow),
    Routines(R.string.settings_routines, Color(0xFF0E7C8C), CycloAppIconPaths.BookmarkRow),
    Reminders(R.string.settings_reminders, Color(0xFFB5473B), CycloAppIconPaths.NotificationsRow),
    FormatLanguage(R.string.settings_format_language, Color(0xFF3E5FC4), CycloAppIconPaths.GlobeRow),
    Interface(R.string.settings_interface, Color(0xFFA93D7C), CycloAppIconPaths.PaletteRow),
    Data(R.string.settings_data, Color(0xFF1F7A63), CycloAppIconPaths.FolderRow),
    About(R.string.settings_about, Color(0xFF6B6A72), CycloAppIconPaths.InfoRow),
}

/**
 * Definições (Cyclo 3.1, Settings 6012:34): uma página principal com as sete linhas e, por cima, a
 * subpágina de cada uma.
 *
 * Linhas: Sleep profile, Routines, Reminders, Format & Language, Interface, Data, About.
 *
 * **Navegação (como no iOS).** Uma só posição contínua ([slide]: 0 = página principal, 1 = a
 * subpágina): tocar numa linha faz a subpágina entrar da direita, por cima da principal, que recua um
 * pouco para a esquerda e escurece. Arrastar para a direita leva a subpágina a seguir o dedo, e o
 * gesto de voltar do Android também; ao largar, a mola das páginas acaba o caminho a partir da
 * velocidade do dedo ([introSwipeDecision]: um lançamento ou passar de metade). O back-b faz o mesmo
 * que o gesto.
 *
 * **Fechar.** O close-b fecha as definições; arrastar para baixo (em qualquer página) leva o ecrã a
 * descer com o dedo ([LocalCoverDrag]) e, ao largar, desce até ao fim ou volta a subir. Fecha-se
 * sempre para onde se estava (o Feed ou as rotinas guardadas ficam por baixo, tal como estavam).
 * Enquanto o dedo arrasta na vertical, o close-b e o back-b saem de cena ([trackChromeHide]).
 *
 * **Conteúdo.**
 * - Sleep profile: a idade (escreve-se na linha: o visto guarda; fora de 5–100 a caixa abana com um
 *   háptico de erro), o cronótipo e o tempo a adormecer (action-menu do Componentes 3).
 * - Routines (Cyclo 3.4.2): "Card buttons" (uma página abaixo, [CardButtonsEditor]) e "Remove one-time
 *   routines".
 * - Reminders: "Bedtime", "Log sleep" e "Hydration" (pedem a autorização de notificações).
 * - Format & Language: o formato das horas e a língua (muda logo a língua da app toda).
 * - Interface: "Advanced textures".
 * - Data: "Automatic backups", "Export my data" e "Restore my data".
 * - About: "View on GitHub" (mostra primeiro o action-menu-big-open-github) e a versão.
 * - O topo da página principal tem os prompts (Cyclo 3.2.3): o new-update-group (com uma versão nova)
 *   e o keep-your-progress-safe, no mesmo lugar, a trocar de lado com o dedo (ver [SettingsPrompts]).
 * - Voltar (botão, gesto) fecha primeiro o menu, a folha ou a caixa da idade, se estiverem abertos.
 *
 * @param reminderOn o interruptor "Bedtime" como se vê: ligado nas definições e com autorização.
 * @param logSleepOn o interruptor "Log sleep", da mesma forma; [hydrationOn] o "Hydration".
 * @param reminderAsks ligar um lembrete abre primeiro o pedido de autorização do sistema (o toque
 *        tem então o háptico de botão, e não o de ligar).
 */
@Composable
fun SettingsScreen(
    data: CycloData,
    reminderOn: Boolean,
    onSetUse24Hour: (Boolean) -> Unit,
    onSetAge: (Int) -> Unit,
    onSetChronotype: (Chronotype) -> Unit,
    onSetFallAsleep: (FallAsleepTime) -> Unit,
    onToggleReminder: () -> Unit,
    logSleepOn: Boolean,
    onToggleLogSleep: () -> Unit,
    hydrationOn: Boolean,
    onToggleHydration: () -> Unit,
    autoBackupOn: Boolean,
    onToggleAutoBackup: () -> Unit,
    reminderAsks: Boolean,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    onOpenGitHub: () -> Unit,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetAdvancedTextures: (Boolean) -> Unit,
    onSetPauseInBatterySaver: (Boolean) -> Unit,
    onSetReduceMotion: (Boolean) -> Unit,
    onSetCardButtons: (List<CardAction>) -> Unit,
    onSetRemoveOneTime: (Boolean) -> Unit,
    /** Uma recusa dos Card buttons (cartão cheio, lugar por preencher). */
    onCardButtonsRefused: (text: String) -> Unit,
    /** "Defaults restored", com o que o "Undo" faz; e a mesma mensagem a sair, porque um botão mudou. */
    onCardButtonsRestored: (text: String, undo: () -> Unit) -> Unit,
    onCardButtonsChanged: () -> Unit,
    onClose: () -> Unit,
    update: UpdateUi? = null,
    onUpdateOpen: () -> Unit = {},
    onUpdateDismiss: () -> Unit = {},
    /** Os prompts do topo (Cyclo 3.2.3, [PromptRules.settings]): new-update-group, keep-your-progress-safe e cyclo-running-slow. */
    prompts: List<CycloPrompt> = emptyList(),
    onBackupTurnOn: () -> Unit = {},
    onTexturesTurnOff: () -> Unit = {},
    onPromptDismiss: (CycloPrompt) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // A língua em que os textos estão (muda com eles).
    val language = AppLanguage.fromTag(stringResource(R.string.locale_tag))
    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val effects = LocalVisualEffects.current
    val coverDrag = LocalCoverDrag.current
    val bottomInset = maxOf(
        CycloDimens.MinBottomInset,
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )
    val use24Hour = LocalTimeFormat.current.use24Hour
    var menu by remember { mutableStateOf(SettingsMenu.None) }
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }
    var githubOpen by remember { mutableStateOf(false) }
    var ageEditing by remember { mutableStateOf(false) }
    val textShadow = remember(density) { Shadow(Color.Black.copy(alpha = 0.24f), Offset.Zero, with(density) { 15.dp.toPx() }) }
    val labelStyle = remember(textShadow) { CycloType.SectionLabel.copy(shadow = textShadow) }
    val chrome = rememberChromeHide()

    // A subpágina escolhida (-1 = a principal) e a que se mostra (fica enquanto sai); [slide] é a
    // posição contínua das duas. Limiar fino, como as páginas (sem paragens antes do fim).
    var page by rememberSaveable { mutableIntStateOf(-1) }
    var shownPage by remember { mutableIntStateOf(page) }
    val slide = remember { PagePosition(if (page >= 0) 1f else 0f, scope) }
    // O segundo nível, com a sua própria posição ([detailSlide]: 0 = a subpágina, 1 = a página abaixo
    // dela): Settings - News (8003:114, Cyclo 3.2.9) no About e Settings - Card buttons (8165:118, Cyclo
    // 3.4.2) nas Routines. O dedo e o voltar do Android mexem nela primeiro.
    var detailOpen by rememberSaveable { mutableStateOf(false) }
    var detailShown by remember { mutableStateOf(detailOpen) }
    val detailSlide = remember { PagePosition(if (detailOpen) 1f else 0f, scope) }
    val slideNow: () -> Float = { slide.value }
    val detailNow: () -> Float = { detailSlide.value }
    val moving by remember { derivedStateOf { slide.dragging || slide.running || detailSlide.dragging || detailSlide.running } }
    // As páginas que já saíram deixam de existir quando a mola assenta.
    LaunchedEffect(Unit) {
        snapshotFlow { slide.value <= 0f && page < 0 && !slide.dragging }.collect { if (it) shownPage = -1 }
    }
    LaunchedEffect(Unit) {
        snapshotFlow { detailSlide.value <= 0f && !detailOpen && !detailSlide.dragging }.collect { if (it) detailShown = false }
    }
    val pageSpring = if (effects.animationsEnabled) CycloSprings.Page.precise else CycloMotion.FadeSpring
    // O scroll de cada página (vive aqui: a faixa fixa de baixo lê-o). O da subpágina e o do segundo nível
    // voltam ao topo sempre que a página volta a entrar.
    val mainScroll = rememberScrollState()
    val subScroll = remember(shownPage >= 0) { ScrollState(0) }
    val detailScroll = remember(detailShown) { ScrollState(0) }

    /** Leva as páginas para a subpágina [target] (-1 = a principal), a partir de onde estão. */
    fun goTo(target: Int, velocity: Float = slide.velocity) {
        page = target
        if (target >= 0) shownPage = target
        // Ao mudar de página, o teclado e os menus fecham.
        menu = SettingsMenu.None
        ageEditing = false
        focusManager.clearFocus()
        slide.springTo(if (target >= 0) 1f else 0f, pageSpring, velocity)
    }

    // Settings - Card buttons: os botões na página (ver CardButtonsState).
    val cardButtons = remember { CardButtonsState(data.cardButtons).also { if (detailOpen) it.open(data.cardButtons) } }
    val fullText = stringResource(R.string.card_buttons_full)
    val fillText = stringResource(R.string.card_buttons_fill)
    val restoredText = stringResource(R.string.card_buttons_restored)
    val resources = LocalResources.current
    SideEffect {
        cardButtons.view = view
        cardButtons.animations = effects.animationsEnabled
        cardButtons.onSave = onSetCardButtons
        cardButtons.onFull = { onCardButtonsRefused(fullText) }
        cardButtons.onRestored = { undo -> onCardButtonsRestored(restoredText, undo) }
        cardButtons.onChanged = onCardButtonsChanged
        cardButtons.announce = { action ->
            val name = resources.getString(action.label)
            val slot = cardButtons.slots.indexOf(action)
            view.announceForAccessibility(
                if (slot < 0) resources.getString(R.string.card_buttons_now_in_menu, name)
                else resources.getString(R.string.card_buttons_now_on_card, name, slot + 1, CardButtonSlots),
            )
        }
    }
    LaunchedEffect(data.cardButtons) { cardButtons.onData(data.cardButtons) }
    DisposableEffect(cardButtons) { onDispose { cardButtons.close() } }

    /** Com um lugar por preencher não se sai dos Card buttons: a página cede um pouco e volta. */
    fun held() = detailOpen && page == SettingsPage.Routines.ordinal && cardButtons.incomplete
    val latestRefused by rememberUpdatedState(onCardButtonsRefused)
    val latestFillText by rememberUpdatedState(fillText)

    /** Quantas saídas se recusaram: a cada uma o botão de voltar abana, como a caixa da idade. */
    var refusals by remember { mutableIntStateOf(0) }
    fun refuseLeave() {
        refusals++
        latestRefused(latestFillText)
    }

    /** Abre ([open]) ou fecha o segundo nível, a partir de onde está. */
    fun showDetail(open: Boolean, velocity: Float = detailSlide.velocity) {
        if (page == SettingsPage.Routines.ordinal) {
            if (!open) cardButtons.close() else if (!detailOpen) cardButtons.open(data.cardButtons)
        }
        detailOpen = open
        if (open) detailShown = true
        detailSlide.springTo(if (open) 1f else 0f, pageSpring, velocity)
    }

    val overlayOpen = menu != SettingsMenu.None || githubOpen || ageEditing

    // O botão de baixo: fecha as definições ou volta à página anterior.
    val latestOnClose by rememberUpdatedState(onClose)
    val onButton = remember {
        {
            when {
                page < 0 -> latestOnClose()
                held() -> refuseLeave()
                detailOpen -> showDetail(false)
                else -> goTo(-1)
            }
        }
    }
    PublishTopChrome(remember { TopChromeState(MorphGlyphs.CloseToBack, MorphGlyphs.Back, toBack = slideNow, onLeading = onButton) })

    // Arrastar para baixo: o ecrã desce com o dedo (ver [LocalCoverDrag]). O scroll das páginas anda
    // primeiro; o ecrã só segue o que sobra no topo (o mesmo gesto das Introduction, [IntroSwipe]).
    val latestOverlayOpen by rememberUpdatedState(overlayOpen)
    val dismissSwipe = remember(coverDrag) {
        IntroSwipe(object : IntroSwipe.Target {
            private var holding = false
            private var pulled = 0f

            override fun begin(): Boolean =
                // Quando o dedo leva a página, o botão fica à vista e transforma-se com ela.
                (coverDrag != null && !latestOverlayOpen && !slide.dragging && !detailSlide.dragging && coverDrag.start()).also {
                    if (it) chrome.show()
                    holding = held()
                    pulled = 0f
                }

            override fun drag(pages: Float) {
                pulled = (-pages).coerceAtLeast(0f)
                coverDrag?.drag(if (holding) heldBack(pulled) else pulled)
            }

            override fun release(pagesPerSecond: Float) {
                if (!holding) {
                    coverDrag?.release(-pagesPerSecond)
                    return
                }
                // Volta sempre a subir (parada, a menos de metade do ecrã).
                coverDrag?.release(0f)
                if (wantsToLeave(pulled, -pagesPerSecond)) refuseLeave()
            }
        }, downOnly = true)
    }

    // Voltar do Android numa subpágina: ela sai para a direita a seguir ao dedo (o alcance das
    // páginas, [CycloMotion.PageBackReach]) e, ao largar, a mola acaba o caminho ou volta.
    PredictiveBackHandler(enabled = page >= 0 && !overlayOpen) { progress ->
        val gesture = BackGestureVelocity()
        val detail = detailOpen
        val holding = held()
        val target = if (detail) detailSlide else slide
        try {
            target.grab()
            progress.collect { event ->
                gesture.add(event.progress)
                val back = event.progress * CycloMotion.PageBackReach
                target.moveTo(1f - if (holding) heldBack(back) else back)
            }
            val velocity = -gesture.progressPerSecond * CycloMotion.PageBackReach
            if (holding) {
                target.springTo(1f, pageSpring, 0f)
                refuseLeave()
            } else if (detail) showDetail(false, velocity) else goTo(-1, velocity)
        } catch (e: CancellationException) {
            target.springTo(1f, pageSpring, if (holding) 0f else -gesture.progressPerSecond * CycloMotion.PageBackReach)
        }
    }

    // Arrastar para a direita numa subpágina (como o swipe das páginas principais): só começa com um
    // movimento claramente horizontal, fora das zonas de gesto do sistema, e só se nenhum filho o
    // consumir. A subpágina segue o dedo sem atraso.
    val gestureInsets = WindowInsets.systemGestures
    val layoutDirection = LocalLayoutDirection.current
    val latestPage by rememberUpdatedState(page)
    val latestDetailOpen by rememberUpdatedState(detailOpen)
    // Os botões do cartão arrastam-se: um gesto que comece neles não volta atrás nem esconde o botão.
    val exclusions = remember { PageSwipeExclusions() }
    val root = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val excluded: (Offset) -> Boolean = remember {
        { at -> root[0]?.takeIf { it.isAttached }?.let { exclusions.contains(it.localToWindow(at)) } == true }
    }
    val backSwipe = Modifier.pointerInput(effects.animationsEnabled) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (excluded(down.position)) return@awaitEachGesture
            val width = size.width.toFloat()
            // Também a meio de fechar: a subpágina agarra-se e volta para trás.
            val between = slide.running || detailSlide.running
            if ((latestPage < 0 && !between) || latestOverlayOpen || width <= 0f) return@awaitEachGesture
            val left = gestureInsets.getLeft(this@pointerInput, layoutDirection)
            val right = gestureInsets.getRight(this@pointerInput, layoutDirection)
            if (down.position.x < left || down.position.x > width - right) return@awaitEachGesture
            val slop = viewConfiguration.touchSlop
            var claimed: PointerInputChange? = null
            while (claimed == null) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                if (!change.pressed) return@awaitEachGesture
                val total = change.position - down.position
                val across = if (between) abs(total.x) else total.x
                if (across > slop && across > abs(total.y) * HorizontalDominance) {
                    change.consume()
                    claimed = change
                } else if (abs(total.y) > slop || abs(total.x) > slop) {
                    return@awaitEachGesture
                } else {
                    val final = awaitPointerEvent(PointerEventPass.Final)
                    if (final.changes.any { it.isConsumed }) return@awaitEachGesture
                }
            }
            val detail = latestDetailOpen || detailSlide.running
            val holding = held()
            var pulled = 0f
            val target = if (detail) detailSlide else slide
            val shownIndex = shownPage
            val from = target.value
            val tracker = VelocityTracker()
            tracker.addPointerInputChange(claimed)
            target.grab()
            fun follow(x: Float) {
                pulled = ((x - down.position.x) / width).coerceAtLeast(0f)
                target.moveTo((from - if (holding) heldBack(pulled) else (x - down.position.x) / width).coerceIn(0f, 1f))
            }
            follow(claimed.position.x)
            var completed = true
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                    completed = false
                    break
                }
                change.consume()
                if (!change.pressed) break
                tracker.addPointerInputChange(change)
                follow(change.position.x)
            }
            // Velocidade em páginas por segundo, positiva para fechar (o dedo para a direita).
            val velocity = if (completed) tracker.calculateVelocity().x / width else 0f
            if (holding) {
                target.springTo(1f, pageSpring, 0f)
                if (completed && wantsToLeave(pulled, velocity)) refuseLeave()
                return@awaitEachGesture
            }
            val close = introSwipeDecision(1f - target.value, velocity) > 0
            if (detail) showDetail(!close, -velocity) else goTo(if (close) -1 else shownIndex, -velocity)
        }
    }

    fun openMenu(which: SettingsMenu): (Rect) -> Unit = { menuAnchor = it; menu = which }

    val chronotypeLabels = listOf(
        stringResource(R.string.settings_chronotype_hummingbird),
        stringResource(R.string.settings_chronotype_early_bird),
        stringResource(R.string.settings_chronotype_night_owl),
    )
    // Pela ordem do [FallAsleepTime].
    val fallAsleepLabels = listOf(
        stringResource(R.string.settings_fall_asleep_right_away),
        stringResource(R.string.settings_fall_asleep_quickly),
        stringResource(R.string.settings_fall_asleep_a_while),
        stringResource(R.string.settings_fall_asleep_long_time),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CycloColors.Background)
            // Em ecrãs de taxa adaptável, só mexer camadas vota 60 Hz: a deslizar pede-se a taxa alta.
            .preferredFrameRate(if (moving) FrameRateCategory.High else FrameRateCategory.Default)
            // Não deixa os toques passarem para o Feed, por baixo.
            .pointerInput(Unit) { detectTapGestures { } }
            .onGloballyPositioned { root[0] = it }
            .trackChromeHide(chrome, ignores = excluded)
            .then(with(dismissSwipe) { Modifier.introSwipe() })
            .then(backSwipe),
    ) {
        // O que os menus e a folha desfocam: o ecrã todo (páginas, faixas e botões).
        val screen = rememberBackdropLayer()
        // O que as faixas fixas desfocam: só as páginas (não podem usar uma camada que as contenha).
        val pages = rememberBackdropLayer()
        Box(modifier = Modifier.fillMaxSize().backdropSource(screen)) {
        Box(modifier = Modifier.fillMaxSize().backdropSource(pages)) {
            // As páginas estão lado a lado: a subpágina empurra a principal, e o segundo nível empurra a subpágina.
            SettingsPageFrame(
                title = stringResource(R.string.settings_title),
                buttonDescription = stringResource(R.string.close),
                onButton = onClose,
                chrome = chrome,
                active = page < 0,
                textShadow = textShadow,
                modifier = Modifier.graphicsLayer {
                    val s = slideNow()
                    // Toda tapada: não se desenha (fica composta, com o scroll).
                    alpha = if (s >= 1f) 0f else 1f
                    if (effects.animationsEnabled) translationX = -s * size.width
                },
                scroll = mainScroll,
                ownChrome = false,
            ) {
                SettingsPrompts(prompts, update, onUpdateOpen, onUpdateDismiss, onBackupTurnOn, onTexturesTurnOff, onPromptDismiss)
                SettingsPage.entries.forEachIndexed { index, entry ->
                    if (index > 0) Spacer(Modifier.height(RowGap))
                    SettingsNavRow(
                        label = stringResource(entry.title),
                        color = entry.color,
                        icon = entry.icon,
                        onClick = { goTo(entry.ordinal) },
                    )
                }
            }

            val current = shownPage
            if (current >= 0) {
                val entry = SettingsPage.entries[current]
                SettingsPageFrame(
                    title = stringResource(entry.title),
                    description = when (entry) {
                        SettingsPage.SleepProfile -> stringResource(R.string.settings_sleep_profile_description)
                        SettingsPage.About -> stringResource(R.string.settings_version_by, rememberVersionLabel())
                        else -> null
                    },
                    buttonDescription = stringResource(R.string.back),
                    onButton = { goTo(-1, 0f) },
                    chrome = chrome,
                    active = page == current && !detailOpen,
                    textShadow = textShadow,
                    modifier = Modifier.graphicsLayer {
                        val s = slideNow()
                        val n = detailNow()
                        // Com o segundo nível todo por cima, a subpágina não se desenha.
                        if (n >= 1f) alpha = 0f
                        else if (effects.animationsEnabled) translationX = (1f - s - n) * size.width
                        else alpha = s
                    },
                    scroll = subScroll,
                    ownChrome = false,
                ) {
                    when (entry) {
                        SettingsPage.SleepProfile -> {
                            AgeRow(
                                age = data.age,
                                editing = ageEditing,
                                onEdit = { ageEditing = true },
                                onDone = { value ->
                                    onSetAge(value)
                                    ageEditing = false
                                },
                                onCancel = { ageEditing = false },
                            )
                            Spacer(Modifier.height(SleepRowGap))
                            SettingsRow(
                                label = stringResource(R.string.settings_chronotype),
                                value = chronotypeLabels[data.chronotype.ordinal],
                                arrow = true,
                                onClickAt = openMenu(SettingsMenu.Chronotype),
                            )
                            Spacer(Modifier.height(SleepRowGap))
                            SettingsRow(
                                label = stringResource(R.string.settings_fall_asleep),
                                value = fallAsleepLabels[data.fallAsleep.ordinal],
                                arrow = true,
                                onClickAt = openMenu(SettingsMenu.FallAsleep),
                            )
                        }
                        SettingsPage.Routines -> {
                            // card-buttons-b (8151:174) e, 15 dp abaixo, delete-one-time-routines-b (8151:193).
                            SettingsNavRow(
                                stringResource(R.string.settings_card_buttons),
                                Color(0xFF0F6A94),
                                CycloAppIconPaths.MoreRow,
                                minHeight = CardButtonsRowHeight,
                            ) { showDetail(true) }
                            Spacer(Modifier.height(RowGap))
                            SwitchRow(
                                label = stringResource(R.string.settings_remove_one_time),
                                on = data.removeOneTime,
                                onToggle = { onSetRemoveOneTime(!data.removeOneTime) },
                            )
                            Description(stringResource(R.string.settings_remove_one_time_description), labelStyle)
                        }
                        SettingsPage.Reminders -> {
                            SwitchRow(
                                label = stringResource(R.string.settings_bedtime_reminder),
                                on = reminderOn,
                                onToggle = onToggleReminder,
                                toggleHaptic = reminderOn || !reminderAsks,
                            )
                            Spacer(Modifier.height(RowGap))
                            SwitchRow(
                                label = stringResource(R.string.settings_log_sleep_reminder),
                                on = logSleepOn,
                                onToggle = onToggleLogSleep,
                                toggleHaptic = logSleepOn || !reminderAsks,
                            )
                            Spacer(Modifier.height(RowGap))
                            // hydration (6031:58, Cyclo 3.1): o lembrete da água.
                            SwitchRow(
                                label = stringResource(R.string.settings_hydration_reminder),
                                on = hydrationOn,
                                onToggle = onToggleHydration,
                                toggleHaptic = hydrationOn || !reminderAsks,
                            )
                        }
                        SettingsPage.FormatLanguage -> {
                            SettingsRow(
                                label = stringResource(R.string.settings_time_format),
                                value = stringResource(if (use24Hour) R.string.settings_24_hour else R.string.settings_12_hour),
                                arrow = true,
                                height = FormatRowHeight,
                                onClickAt = openMenu(SettingsMenu.TimeFormat),
                            )
                            Spacer(Modifier.height(RowGap))
                            SettingsRow(
                                label = stringResource(R.string.settings_language),
                                value = stringResource(language.label),
                                arrow = true,
                                height = FormatRowHeight,
                                onClickAt = openMenu(SettingsMenu.Language),
                            )
                        }
                        SettingsPage.Interface -> {
                            // Durante a passagem do desenho, as duas linhas ficam fora da fotografia (sem fantasma).
                            Column(Modifier.keepLiveDuringCrossfade()) {
                                SwitchRow(
                                    label = stringResource(R.string.settings_advanced_textures),
                                    on = data.advancedTextures,
                                    onToggle = { onSetAdvancedTextures(!data.advancedTextures) },
                                )
                                // Line 2 (8146:66): 15 dp de pontas redondas a ligar as duas linhas, 27 dp entre elas.
                                Box(
                                    Modifier
                                        .padding(start = 14.dp, top = 5.dp, bottom = 5.dp)
                                        .size(width = 2.dp, height = 17.dp)
                                        .background(CycloColors.TextSecondary.copy(alpha = 0.24f), CircleShape),
                                )
                                SwitchRow(
                                    label = stringResource(R.string.settings_pause_battery_saver),
                                    on = data.pauseInBatterySaver,
                                    onToggle = { onSetPauseInBatterySaver(!data.pauseInBatterySaver) },
                                )
                            }
                            Description(stringResource(R.string.settings_advanced_textures_description), labelStyle)
                            Spacer(Modifier.height(RowGap))
                            SwitchRow(
                                label = stringResource(R.string.settings_reduce_motion),
                                on = data.reduceMotion,
                                onToggle = { onSetReduceMotion(!data.reduceMotion) },
                            )
                            Description(stringResource(R.string.settings_reduce_motion_description), labelStyle)
                        }
                        SettingsPage.Data -> {
                            // automatic-backups (6031:72, Cyclo 3.1) e, 15 dp abaixo, exportar e repor.
                            SwitchRow(
                                label = stringResource(R.string.settings_auto_backup),
                                on = autoBackupOn,
                                onToggle = onToggleAutoBackup,
                            )
                            Description(stringResource(R.string.settings_auto_backup_description), labelStyle)
                            Spacer(Modifier.height(RowGap))
                            SettingsNavRow(stringResource(R.string.settings_export_data), Color(0xFF1F7A4D), CycloAppIconPaths.UploadRow, onClick = onExport)
                            Spacer(Modifier.height(RowGap))
                            SettingsNavRow(stringResource(R.string.settings_restore_data), Color(0xFF1F637A), CycloAppIconPaths.DownloadRow, onClick = onRestore)
                        }
                        SettingsPage.About -> {
                            // news (8003:110, Cyclo 3.2.9) por cima do GitHub, 15 dp entre os dois.
                            SettingsNavRow(stringResource(R.string.settings_news), Color(0xFF6240A8), CycloAppIconPaths.CampaignRow) { showDetail(true) }
                            Spacer(Modifier.height(RowGap))
                            SettingsNavRow(stringResource(R.string.settings_github), Color(0xFF6B6A72), CycloAppIconPaths.GithubRow) { githubOpen = true }
                        }
                    }
                }
            }
            // Settings - News (8003:114): entra da direita por cima do About, como as subpáginas.
            if (detailShown && shownPage == SettingsPage.About.ordinal) {
                SettingsPageFrame(
                    // "What’s new in Cyclo 3.2.9": o mesmo rótulo da versão do About.
                    title = stringResource(R.string.news_title, stringResource(R.string.settings_version, rememberVersionLabel())),
                    buttonDescription = stringResource(R.string.back),
                    onButton = { showDetail(false, 0f) },
                    chrome = chrome,
                    active = detailOpen,
                    textShadow = textShadow,
                    modifier = Modifier.graphicsLayer {
                        val n = detailNow()
                        if (effects.animationsEnabled) translationX = (1f - n) * size.width else alpha = n
                    },
                    scroll = detailScroll,
                    ownChrome = false,
                ) {
                    NewsList()
                }
            }
            // Settings - Card buttons (8165:118): o mesmo, por cima das Routines.
            if (detailShown && shownPage == SettingsPage.Routines.ordinal) {
                SettingsPageFrame(
                    title = stringResource(R.string.settings_card_buttons),
                    buttonDescription = stringResource(R.string.back),
                    onButton = onButton,
                    chrome = chrome,
                    active = detailOpen,
                    textShadow = textShadow,
                    modifier = Modifier.graphicsLayer {
                        val n = detailNow()
                        if (effects.animationsEnabled) translationX = (1f - n) * size.width else alpha = n
                    },
                    scroll = detailScroll,
                    ownChrome = false,
                    help = { CardButtonsHelp(labelStyle) },
                ) {
                    CompositionLocalProvider(LocalPageSwipeExclusions provides exclusions) {
                        CardButtonsEditor(cardButtons, labelStyle)
                    }
                    // Com uma mensagem à vista, o "Restore defaults" ainda se consegue trazer para cima dela.
                    Spacer(Modifier.height(BarHeight + CycloDimens.Spacing))
                }
            }
        }

        // As faixas das bordas e os botões ficam FIXOS por cima de todas as páginas: as faixas não andam
        // com o deslize nem com o scroll.
        val bandsTopExtra = (WindowInsets.statusBars.asPaddingValues().calculateTopPadding() - 24.dp).coerceAtLeast(0.dp)
        CompositionLocalProvider(LocalBackdrop provides Backdrop.of(pages)) {
            MainEdgeFades(topExtra = bandsTopExtra, modifier = Modifier.coverChromeHidden())
            // Um só botão, sempre no mesmo sítio: o X passa a seta com o deslize (o dedo, a mola e o voltar
            // do sistema) e volta. Entre o About e as novidades continua a ser a seta.
            val closes = page < 0
            SettingsPageButton(
                description = stringResource(if (closes) R.string.close else R.string.back),
                onClick = onButton,
                chrome = chrome,
                // Com um lugar vazio o toque é uma recusa, e a mensagem já toca a dela.
                haptic = !held(),
                refusals = refusals,
            ) {
                MorphIcon(
                    from = MorphGlyphs.CloseToBack,
                    to = MorphGlyphs.Back,
                    progress = slideNow,
                    press = it,
                )
            }
        }
        }

        CompositionLocalProvider(LocalBackdrop provides Backdrop.of(screen)) {
            // Os menus nascem do canto de cima à direita da linha.
            AnchoredMenuHost(
                visible = menu != SettingsMenu.None,
                anchor = { menuAnchor },
                onDismiss = { menu = SettingsMenu.None },
                bottomMargin = bottomInset,
                alignEnd = true,
            ) {
                // Durante a saída o menu continua a mostrar o que tinha.
                var shown by remember { mutableStateOf(menu) }
                if (menu != SettingsMenu.None) shown = menu
                when (shown) {
                    SettingsMenu.Chronotype -> CycloActionMenu(
                        items = chronotypeLabels.map(::ActionMenuItem),
                        selectedIndex = data.chronotype.ordinal,
                        onItemClick = { index ->
                            menu = SettingsMenu.None
                            val chosen = Chronotype.entries[index]
                            if (chosen != data.chronotype) onSetChronotype(chosen)
                        },
                    )
                    SettingsMenu.FallAsleep -> CycloActionMenu(
                        items = fallAsleepLabels.map(::ActionMenuItem),
                        selectedIndex = data.fallAsleep.ordinal,
                        onItemClick = { index ->
                            menu = SettingsMenu.None
                            val chosen = FallAsleepTime.entries[index]
                            if (chosen != data.fallAsleep) onSetFallAsleep(chosen)
                        },
                    )
                    // action-menu-lang (Componentes 4, 238:73): "English" e "Portuguese", com o
                    // visto na atual. A escolha muda a língua da app toda, sem reiniciar.
                    SettingsMenu.Language -> CycloActionMenu(
                        items = AppLanguage.entries.map { ActionMenuItem(stringResource(it.label)) },
                        selectedIndex = language.ordinal,
                        onItemClick = { index ->
                            menu = SettingsMenu.None
                            val chosen = AppLanguage.entries[index]
                            if (chosen != language) onSetLanguage(chosen)
                        },
                    )
                    // Como no Componentes 3: "24-hour" primeiro.
                    SettingsMenu.TimeFormat, SettingsMenu.None -> CycloActionMenu(
                        items = listOf(
                            ActionMenuItem(stringResource(R.string.settings_24_hour)),
                            ActionMenuItem(stringResource(R.string.settings_12_hour)),
                        ),
                        selectedIndex = if (use24Hour) 0 else 1,
                        onItemClick = { index ->
                            menu = SettingsMenu.None
                            // Escolher no menu é sempre uma escolha explícita, também quando é igual
                            // ao formato do sistema: daí em diante vale esta, mesmo que o sistema mude.
                            val chosen = index == 0
                            if (chosen != data.use24Hour) onSetUse24Hour(chosen)
                        },
                    )
                }
            }

            BottomSheetHost(
                visible = githubOpen,
                onDismiss = { githubOpen = false },
                bottomMargin = bottomInset,
            ) {
                CycloBigSheet(
                    title = stringResource(R.string.github_sheet_title),
                    texts = listOf(
                        stringResource(R.string.github_sheet_text_1),
                        stringResource(R.string.github_sheet_text_2),
                    ),
                    buttonText = stringResource(R.string.github_sheet_open),
                    onButtonClick = {
                        githubOpen = false
                        onOpenGitHub()
                    },
                )
            }
        }
    }

    // Vem depois do voltar das subpáginas: fecha primeiro o que estiver aberto.
    BackHandler(enabled = overlayOpen) {
        when {
            menu != SettingsMenu.None -> menu = SettingsMenu.None
            githubOpen -> githubOpen = false
            else -> ageEditing = false
        }
    }
}

/**
 * Uma página das definições (a principal e cada subpágina têm o mesmo esqueleto do Figma): fundo
 * #010101 opaco, o título a 63 dp (com [description] 15 dp por baixo), o conteúdo com scroll 24 dp
 * depois ([HeaderToContent]), as faixas das bordas e, em baixo ao centro, o botão redondo de 72 dp
 * (close-b na principal, back-b nas subpáginas).
 */
@Composable
internal fun SettingsPageFrame(
    title: String,
    buttonDescription: String,
    onButton: () -> Unit,
    chrome: com.gaebriu.cyclo.ui.effects.ChromeHide,
    active: Boolean,
    textShadow: Shadow,
    modifier: Modifier = Modifier,
    description: String? = null,
    /** Mais texto entre o título e o conteúdo (Card buttons). */
    help: @Composable ColumnScope.() -> Unit = {},
    scroll: ScrollState = rememberScrollState(),
    // Cyclo 3.2.9: nas definições, as faixas e o botão ficam numa camada fixa por cima de todas as
    // páginas (SettingsScreen); só o Arquivo, sozinho, os desenha aqui.
    ownChrome: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val topExtra = (statusTop - 24.dp).coerceAtLeast(0.dp)
    val bottomInset = maxOf(
        CycloDimens.MinBottomInset,
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )
    val content0 = if (ownChrome) rememberBackdropLayer() else null
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CycloColors.Background)
            // Só a página à frente chega ao TalkBack.
            .then(if (active) Modifier else Modifier.clearAndSetSemantics { }),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (content0 != null) Modifier.backdropSource(content0) else Modifier)
                .background(CycloColors.Background)
                .cycloVerticalScroll(scroll, alwaysBounce = true)
                .padding(horizontal = CycloDimens.ScreenMargin)
                .padding(top = CycloDimens.HeaderTop + topExtra, bottom = bottomInset + CycloDimens.RoundButtonSize + CycloDimens.Spacing),
        ) {
            BasicText(
                text = title,
                style = CycloType.Greeting.copy(shadow = textShadow),
                modifier = Modifier.semantics { heading() },
            )
            if (description != null) {
                Spacer(Modifier.height(TitleToDescription))
                BasicText(text = description, style = CycloType.SectionLabel.copy(shadow = textShadow))
            }
            help()
            Spacer(Modifier.height(HeaderToContent))
            content()
        }

        if (content0 != null) {
            CompositionLocalProvider(LocalBackdrop provides Backdrop.of(content0)) {
                MainEdgeFades(topExtra = topExtra, modifier = Modifier.coverChromeHidden())
                SettingsPageButton(buttonDescription, onButton, chrome) {
                    MorphIcon(from = MorphGlyphs.CloseToBack, to = MorphGlyphs.Back, progress = { 0f }, press = it)
                }
            }
        }
    }
}

/** close-b / back-b (8124:210, 8129:137): em baixo ao centro. Sai de cena enquanto o dedo arrasta na vertical. */
@Composable
private fun SettingsPageButton(
    description: String,
    onClick: () -> Unit,
    chrome: com.gaebriu.cyclo.ui.effects.ChromeHide,
    haptic: Boolean = true,
    refusals: Int = 0,
    icon: @Composable (PressState) -> Unit,
) {
    val press = LocalCoverChrome.current?.leading ?: rememberPressState()
    // A recusa da caixa da idade ([AgeInputBox]): abana ou, com Reduce motion, acende. O háptico é o da mensagem.
    val shake = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    val animations = LocalVisualEffects.current.animationsEnabled
    LaunchedEffect(refusals) {
        if (refusals == 0) return@LaunchedEffect
        if (animations) {
            shake.playRejectShake()
        } else {
            flash.animateTo(1f, CycloSprings.LightIn.float)
            flash.animateTo(0f, CycloSprings.LightOut.float)
        }
    }
    val bottomInset = maxOf(
        CycloDimens.MinBottomInset,
        WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
    )
    Box(modifier = Modifier.fillMaxSize().coverChromeHidden().padding(bottom = bottomInset), contentAlignment = Alignment.BottomCenter) {
        CycloRoundButton(
            contentDescription = description,
            onClick = onClick,
            modifier = Modifier
                .chromeHidden(chrome)
                .graphicsLayer { translationX = shake.value.dp.toPx() }
                .drawWithContent {
                    drawContent()
                    if (flash.value > 0f) drawCircle(CycloColors.TextPrimary, alpha = 0.15f * flash.value.coerceAtMost(1f))
                },
            press = press,
            haptic = haptic,
        ) { icon(press) }
    }
}

/**
 * Uma linha com ícone (sleep-profile-group-b…, export-data-b, news, git: 345 x 54, raio 15): o círculo
 * de 24 dp na cor dela, com o ícone de 16 dp #FCFCFE, e o nome a 54 dp da esquerda.
 */
@Composable
private fun SettingsNavRow(label: String, color: Color, icon: String, minHeight: Dp = NavRowHeight, onClick: () -> Unit) {
    val path = remember(icon) { PathParser().parsePathString(icon).toPath() }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .cycloPressable(onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .cycloCard(shadowColor = null, veil = true)
            .growsWithContent()
            .heightIn(min = minHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        Canvas(modifier = Modifier.padding(start = RowInset).size(NavCircle)) {
            drawCircle(color = color)
            val iconPx = NavIcon.toPx()
            val inset = (size.width - iconPx) / 2f
            translate(inset, inset) {
                val scale = density
                // O caminho está em dp (grelha de 16): escala-se para píxeis.
                drawContext.transform.scale(scale, scale, Offset.Zero)
                drawPath(path = path, color = CycloColors.TextPrimary)
            }
        }
        BasicText(
            text = label,
            style = CycloType.CardValue,
            modifier = Modifier.padding(start = NavTextStart, end = RowInset, top = CycloDimens.RowTextVertical, bottom = CycloDimens.RowTextVertical),
        )
    }
}

/**
 * O topo da página principal (Cyclo 3.2.3): o new-update-group (com uma versão nova, até ao X nesta
 * abertura da app) e o keep-your-progress-safe ([PromptRules.settings]), no mesmo lugar, com o
 * side swipe e a física dos prompts do Feed ([PromptSlot]). O que se vê do aviso segue a atualização
 * disponível; um aviso que deixou de ser o disponível nunca responde, mesmo enquanto sai. Outra
 * versão no lugar da que se via funde-se (a chave é a tag; o mesmo aviso não anima).
 */
@Composable
private fun SettingsPrompts(
    prompts: List<CycloPrompt>,
    update: UpdateUi?,
    onUpdateOpen: () -> Unit,
    onUpdateDismiss: () -> Unit,
    onBackupTurnOn: () -> Unit,
    onTexturesTurnOff: () -> Unit,
    onPromptDismiss: (CycloPrompt) -> Unit,
) {
    val animationsEnabled = LocalVisualEffects.current.animationsEnabled
    val latestUpdate by rememberUpdatedState(update)
    // A sair, o aviso continua com a última versão que mostrou.
    var shownUpdate by remember { mutableStateOf(update) }
    if (update != null) shownUpdate = update
    fun forShown(tag: String, action: () -> Unit): () -> Unit = { if (latestUpdate?.tag == tag) action() }
    PromptSlot(prompts = prompts, bottomGap = SectionGap) { prompt, promptChrome ->
        when (prompt) {
            CycloPrompt.NewUpdate -> shownUpdate?.let { first ->
                AnimatedContent(
                    targetState = first,
                    contentKey = { it.tag },
                    transitionSpec = {
                        if (animationsEnabled) {
                            (fadeIn(CycloSprings.Enter.float) togetherWith fadeOut(CycloSprings.Exit.float))
                                .using(SizeTransform(clip = false) { _, _ -> CycloSprings.Enter.intSize })
                        } else {
                            fadeIn(CycloMotion.FadeSpring) togetherWith fadeOut(CycloMotion.FadeSpring)
                        }
                    },
                    label = "update",
                ) { state ->
                    UpdateGroup(
                        update = state,
                        onOpen = forShown(state.tag, onUpdateOpen),
                        onDismiss = forShown(state.tag, onUpdateDismiss),
                        chrome = promptChrome,
                    )
                }
            }
            CycloPrompt.KeepProgressSafe -> PromptCard(
                icon = CycloAppIconPaths.Save,
                title = stringResource(R.string.prompt_backup_title),
                text = stringResource(R.string.prompt_backup_text),
                buttonText = stringResource(R.string.prompt_backup_turn_on),
                onButton = onBackupTurnOn,
                closeDescription = stringResource(R.string.sleep_prompt_close),
                onClose = { onPromptDismiss(CycloPrompt.KeepProgressSafe) },
                chrome = promptChrome,
            )
            CycloPrompt.RunningSlow -> PromptCard(
                icon = CycloAppIconPaths.Speed,
                title = stringResource(R.string.prompt_slow_title),
                text = stringResource(R.string.prompt_slow_text),
                buttonText = stringResource(R.string.prompt_slow_turn_off),
                onButton = onTexturesTurnOff,
                closeDescription = stringResource(R.string.sleep_prompt_close),
                onClose = { onPromptDismiss(CycloPrompt.RunningSlow) },
                chrome = promptChrome,
            )
            else -> Unit
        }
    }
}

/**
 * A versão instalada como se mostra ao utilizador (lida do versionName do pacote, não escrita à
 * mão): "beta-1.0.0" fica "Beta 1.0", "alpha-0.7.2" fica "Alpha 0.7.2" e uma versão final
 * ("1.0.0") fica só o número ("1.0"). A mesma regra de [AppVersion.label].
 */
@Composable
private fun rememberVersionLabel(): String {
    val context = LocalContext.current
    return remember(context) {
        val name = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
        versionLabel(name)
    }
}

internal fun versionLabel(versionName: String): String =
    com.gaebriu.cyclo.update.AppVersion.parse(versionName)?.label() ?: versionName

/** Texto de ajuda por baixo de uma linha: a 15 dp da esquerda, 315 dp de largura. */
@Composable
private fun Description(text: String, style: TextStyle, top: Dp = RowToDescription) {
    Spacer(Modifier.height(top))
    BasicText(text = text, style = style, modifier = Modifier.padding(horizontal = RowInset))
}

/**
 * Uma linha das definições (age, chronotype, time-format...): 345 dp de largura, raio 15. O nome à esquerda; à direita o valor (#A3A2A7) e, nas que abrem um menu, a seta.
 * Sem [onClickAt], não responde ao toque. [onClickAt] recebe onde a linha está (para o menu).
 */
@Composable
private fun SettingsRow(
    label: String,
    value: String? = null,
    arrow: Boolean = false,
    height: Dp = CycloDimens.RowHeight,
    onClickAt: ((Rect) -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val coordinates = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val click: (() -> Unit)? = when {
        onClickAt != null -> {
            {
                // O menu nasce do canto de cima à direita da linha.
                coordinates[0]?.takeIf { it.isAttached }?.let { onClickAt(it.boundsInWindow()) }
            }
        }
        else -> onClick
    }
    // O nome à esquerda e o valor (e a seta) à direita, lado a lado: com letra grande, cada um
    // passa para a linha seguinte e a linha cresce, em vez de se sobreporem.
    // Ao mudar (3.4.5), a altura e o valor animam-se como no when-to-show-b; o nome só se funde se mudar de linhas.
    val rows = rememberSwaps(RowText(label, value))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            // A posição mede-se antes do zoom do toque, para o menu não "tremer".
            .onGloballyPositioned { coordinates[0] = it }
            .then(if (click != null) Modifier.cycloPressable(onClick = click) else Modifier)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                if (value != null) stateDescription = value
            }
            .cycloCard(shadowColor = null, veil = true)
            .growsWithContent()
            .heightIn(min = height)
            .padding(horizontal = RowInset),
        contentAlignment = Alignment.CenterStart,
    ) {
        rows.items.forEach { item -> key(item) {
            val isCurrent = item === rows.current
            LabelValueRow(
                modifier = Modifier.leavingBox(!isCurrent),
                label = {
                    BasicText(
                        text = item.value.label,
                        style = CycloType.CardValue,
                        modifier = Modifier
                            .graphicsLayer {
                                val other = (if (isCurrent) rows.previous else rows.current)?.value
                                alpha = when {
                                    other != null && !item.value.hasSameLabel(other) -> item.opacity
                                    isCurrent -> 1f
                                    else -> 0f
                                }
                            }
                            .layout { measurable, constraints ->
                                val placeable = measurable.measure(constraints)
                                item.value.labelHeight = placeable.height
                                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                            }
                            .padding(end = RowLabelGap)
                            .padding(vertical = CycloDimens.RowTextVertical),
                    )
                },
                value = {
                    // O valor e a seta juntos, encostados à direita.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (item.value.value != null) {
                            // Medium 15 #A3A2A7 (Cyclo 3.2.10; antes SemiBold, como o "Tap to write" da caixa da idade).
                            BasicText(
                                text = item.value.value,
                                style = CycloType.SectionLabel.copy(textAlign = TextAlign.End),
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .graphicsLayer { alpha = item.opacity }
                                    .padding(vertical = CycloDimens.RowTextVertical),
                            )
                        }
                        if (arrow) {
                            Spacer(Modifier.width(ValueEndWithArrow - RowInset - 24.dp))
                            // A seta não se troca: a do texto que sai só guarda o lugar.
                            if (isCurrent) CycloIcon(path = CycloIconPaths.DropDown, size = 24.dp, tint = CycloColors.TextPrimary, luminosity = false)
                            else Spacer(Modifier.width(24.dp))
                        }
                    }
                },
            )
        } }
    }
}

/** O nome e o valor de uma linha. [labelHeight] é a altura do nome na última medida: diz se mudou de linhas. */
private data class RowText(val label: String, val value: String?) {
    var labelHeight = 0

    fun hasSameLabel(other: RowText) = label == other.label && labelHeight == other.labelHeight
}

/**
 * O nome à esquerda e o valor à direita, centrados na vertical.
 *
 * Cada um fica com a largura de que precisa; quando não há espaço para os dois numa linha (ecrã
 * estreito ou letra grande), o valor (curto: "Hummingbird", "15 min") fica inteiro e é o nome que
 * passa para a linha seguinte, pelas palavras. Só se nem assim couber é que o valor também quebra,
 * sempre entre palavras enquanto a palavra mais longa couber. Antes, cada lado tinha metade da
 * linha: a 320 dp "Hummingbird" partia-se a meio ("Hummingbir / d").
 */
@Composable
private fun LabelValueRow(
    label: @Composable () -> Unit,
    value: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(contents = listOf(label, value), modifier = modifier) { (labels, values), constraints ->
        val labelMeasurable = labels.first()
        val valueMeasurable = values.first()
        val available = constraints.maxWidth
        val valueMax = valueMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        val valueMin = valueMeasurable.minIntrinsicWidth(Constraints.Infinity)
        val labelMin = labelMeasurable.minIntrinsicWidth(Constraints.Infinity)
        // O valor inteiro, se o nome ainda couber pela palavra mais longa; senão, o que sobrar
        // (mas nunca menos do que a palavra mais longa do valor).
        val valueWidth = minOf(valueMax, maxOf(valueMin, available - labelMin), available).coerceAtLeast(0)
        val valuePlaceable = valueMeasurable.measure(Constraints(maxWidth = valueWidth))
        val labelPlaceable = labelMeasurable.measure(Constraints(maxWidth = (available - valuePlaceable.width).coerceAtLeast(0)))
        val height = maxOf(labelPlaceable.height, valuePlaceable.height, constraints.minHeight)
        // O mesmo centro que uma Row com CenterVertically (arredondado da mesma maneira).
        layout(available, height) {
            labelPlaceable.place(0, Alignment.CenterVertically.align(labelPlaceable.height, height))
            valuePlaceable.place(available - valuePlaceable.width, Alignment.CenterVertically.align(valuePlaceable.height, height))
        }
    }
}

/**
 * A idade. Sem estar a escrever, é uma linha como as outras ("Your age", e o valor ou
 * "Tap to write"). Ao tocar, passa à caixa de escrever da idade (tap-to-write-box-age, Componentes 3):
 * "Tap to write" à esquerda, o visto de 24 dp à direita e o teclado numérico.
 */
@Composable
private fun AgeRow(
    age: Int?,
    editing: Boolean,
    onEdit: () -> Unit,
    onDone: (Int) -> Unit,
    onCancel: () -> Unit,
) {
    Crossfade(
        targetState = editing,
        // Cyclo 3.2.3: a mola dos fades (antes uma curva fixa de 220 ms), como o resto da app.
        animationSpec = CycloSprings.Gentle.float,
        label = "age",
    ) { isEditing ->
        if (isEditing) {
            AgeInputBox(initial = age, onDone = onDone, onCancel = onCancel)
        } else {
            SettingsRow(
                label = stringResource(R.string.settings_age),
                value = if (age != null) pluralStringResource(R.plurals.settings_age_value, age, age) else stringResource(R.string.settings_age_unset),
                onClick = onEdit,
            )
        }
    }
}

/**
 * tap-to-write-box-age: 345 x 48, raio 15, #101011 com desfoque de fundo; o texto a 15 dp da
 * esquerda e o visto (24 dp, #A3A2A7) a 15 dp da direita, com zona de toque de 48 dp.
 * Um valor fora de 5–100 faz a caixa abanar com o háptico de erro, e fica por guardar. Sem animações
 * completas, em vez de abanar, clareia por um instante.
 */
@Composable
private fun AgeInputBox(initial: Int?, onDone: (Int) -> Unit, onCancel: () -> Unit) {
    val view = LocalView.current
    val effects = LocalVisualEffects.current
    val keyboard = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    var text by remember { mutableStateOf(initial?.toString().orEmpty()) }
    var hadFocus by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val flash = remember { Animatable(0f) }
    val ageLabel = stringResource(R.string.settings_age)
    val saveLabel = stringResource(R.string.settings_age_done)
    val invalidText = stringResource(R.string.settings_age_invalid)

    fun submit() {
        val value = text.toIntOrNull()
        if (value != null && value in AgeRange) {
            CycloHaptics.confirm(view)
            keyboard?.hide()
            onDone(value)
        } else {
            CycloHaptics.reject(view)
            // Para o TalkBack, o porquê (a caixa só abana).
            view.announceForAccessibility(invalidText)
            scope.launch {
                if (effects.animationsEnabled) {
                    shake.playRejectShake()
                } else {
                    flash.animateTo(1f, CycloSprings.LightIn.float)
                    flash.animateTo(0f, CycloSprings.LightOut.float)
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focus.requestFocus() }
        keyboard?.show()
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = CycloDimens.RowHeight)
            .graphicsLayer { translationX = shake.value.dp.toPx() }
            .cycloCard(shadowColor = null)
            .drawBehind {
                val shape = smoothRoundRectPath(size.width, size.height, CycloDimens.InputRadius.toPx())
                if (flash.value > 0f) drawPath(shape, CycloColors.TextPrimary, alpha = 0.15f * flash.value.coerceAtMost(1f))
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = text,
            onValueChange = { new -> text = new.filter(Char::isDigit).take(3) },
            singleLine = true,
            textStyle = CycloType.Input,
            cursorBrush = SolidColor(CycloColors.TextPrimary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = RowInset, end = RowInset + CycloDimens.TouchTarget)
                .focusRequester(focus)
                .onFocusChanged { state ->
                    // Sair da caixa sem guardar (tocar fora, fechar o teclado com voltar) cancela.
                    if (state.isFocused) hadFocus = true else if (hadFocus) onCancel()
                }
                .semantics { contentDescription = ageLabel },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) BasicText(stringResource(R.string.settings_age_unset), style = CycloType.InputHint)
                    inner()
                }
            },
        )
        // O visto (no Figma a camada chama-se voice-input-b): 24 dp a 15 dp da direita, #FCFCFE (Cyclo 3.2.5; antes #A3A2A7).
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = RowInset - (CycloDimens.TouchTarget - 24.dp) / 2)
                .size(CycloDimens.TouchTarget)
                .cycloPressable(onClick = ::submit, haptic = false, pressedScale = CycloMotion.IconButtonPressScale)
                .semantics { contentDescription = saveLabel },
            contentAlignment = Alignment.Center,
        ) {
            CycloIcon(path = AgeCheckPath, size = 24.dp, tint = CycloColors.TextPrimary)
        }
    }
}

/** Presa por um lugar vazio, a página cede só um pouco ao dedo que a puxou [pulled] (em ecrãs). */
private fun heldBack(pulled: Float): Float = rubberBand(pulled, 1f, HeldResistance)

/** Quem puxou a página [pulled] ecrãs, a [velocity] ecrãs/s, queria sair (um toque tremido não). */
private fun wantsToLeave(pulled: Float, velocity: Float): Boolean =
    pulled > HeldIntent || introSwipeDecision(pulled.coerceIn(0f, 1f), velocity) > 0

private const val HeldResistance = 0.2f
private const val HeldIntent = 0.12f

/** O visto da caixa da idade (check, 24 x 24), do SVG do Componentes 3. */
private const val AgeCheckPath =
    "M9.55 14.6695L17.7708 6.449C18.0366 6.183 18.3499 6.05 18.7108 6.05C19.0718 6.05 19.3852 6.183 19.651 6.449C19.917 6.71483 20.05 7.03 20.05 7.3945C20.05 7.759 19.917 8.07425 19.651 8.34025L10.4902 17.512C10.2242 17.778 9.91083 17.911 9.55 17.911C9.18917 17.911 8.87575 17.778 8.60975 17.512L4.338 13.2402C4.072 12.9742 3.94083 12.659 3.9445 12.2945C3.94817 11.93 4.083 11.6148 4.349 11.349C4.61483 11.083 4.93 10.95 5.2945 10.95C5.659 10.95 5.97425 11.083 6.24025 11.349L9.55 14.6695Z"

/**
 * As novidades (Settings - News, 8003:114): as desta versão, uma linha (345 x 2 dp, #A3A2A7 a 24 %),
 * "Previously added:" e as anteriores.
 */
@Composable
private fun NewsList() {
    NewsItem(R.string.news_rest_widget)
    Spacer(Modifier.height(15.dp))
    NewsItem(R.string.news_widget_two_columns)
    Spacer(Modifier.height(15.dp))
    NewsItem(R.string.news_interface, CycloAppIconPaths.Mood)
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth().height(2.dp).background(CycloColors.TextSecondary.copy(alpha = 0.24f)))
    Spacer(Modifier.height(14.dp))
    BasicText(text = stringResource(R.string.news_previously), style = CycloType.SectionLabel)
    Spacer(Modifier.height(15.dp))
    NewsItem(R.string.news_describe)
    Spacer(Modifier.height(15.dp))
    NewsItem(R.string.news_widget_sizes)
    Spacer(Modifier.height(15.dp))
    NewsItem(R.string.news_card_buttons)
    Spacer(Modifier.height(15.dp))
    NewsItem(R.string.news_one_time)
    Spacer(Modifier.height(15.dp))
    NewsItem(R.string.news_clock_feed)
    Spacer(Modifier.height(15.dp))
    NewsItem(R.string.news_battery_saver)
    Spacer(Modifier.height(15.dp))
    NewsItem(R.string.news_reduce_motion)
}

/** Uma novidade: o [icon] de 15 dp #A3A2A7 (o "add", se não for outro), ao centro da altura do texto, e 6 dp depois o texto. */
@Composable
private fun NewsItem(@StringRes text: Int, icon: String = CycloAppIconPaths.AddSmall) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CycloIcon(path = icon, size = 15.dp, tint = CycloColors.TextSecondary)
        Spacer(Modifier.width(6.dp))
        BasicText(text = stringResource(text), style = CycloType.CardValue)
    }
}
