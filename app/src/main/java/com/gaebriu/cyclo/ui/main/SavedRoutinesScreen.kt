package com.gaebriu.cyclo.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.ui.theme.CycloSprings
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.layout.offset
import com.gaebriu.cyclo.ui.effects.staggeredReveal
import com.gaebriu.cyclo.ui.effects.StaggeredReveal
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.CardAction
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.data.RoutineSearch
import com.gaebriu.cyclo.data.menuActions
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import com.gaebriu.cyclo.ui.components.RoutineNameInput
import com.gaebriu.cyclo.ui.components.rememberRoutineNameInput
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.scroll.ClimbNearTop
import com.gaebriu.cyclo.ui.scroll.climbToTop
import com.gaebriu.cyclo.ui.scroll.cycloVerticalScroll
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloType
import com.gaebriu.cyclo.ui.components.ReorderableColumn
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.CompositionLocalProvider
import com.gaebriu.cyclo.ui.effects.CardExitOverlay
import com.gaebriu.cyclo.ui.effects.LocalBackdrop
import com.gaebriu.cyclo.ui.effects.backdropSource
import com.gaebriu.cyclo.ui.effects.rememberBackdropLayer
import com.gaebriu.cyclo.ui.components.AnchoredMenuHost
import com.gaebriu.cyclo.ui.components.ActionMenuItem
import com.gaebriu.cyclo.ui.components.CycloActionMenu


// Medidas do Figma (Saved routines, frame de 393 x 852).
/**
 * A pesquisa das rotinas guardadas, para quem trata do voltar e dos toques fora da caixa ([MainScreen]).
 * "Cancelar" ([cancel]) limpa o texto, fecha o teclado e volta a mostrar todas as rotinas.
 */
@Stable
class SavedSearch {
    /** A caixa está a ser escrita: tem o foco, e o teclado aberto. */
    var focused by mutableStateOf(false)

    /** Há uma pesquisa escrita e nenhuma rotina lhe responde. */
    var noResults by mutableStateOf(false)

    /** O último toque começou na caixa (com o microfone). Só muda com os toques: não é estado do Compose. */
    var touched = false

    /** A lista ainda desliza: o toque que a pára faz parte do scroll. */
    var scrolling: () -> Boolean = { false }

    var cancel: () -> Unit = {}
}

/** A search-box só existe com duas rotinas ou mais (com uma não há o que procurar). */
private const val SearchMinRoutines = 2

/**
 * Rotinas guardadas: um cartão por rotina ([RoutineCard]) com o nome e o more-b, a hora de acordar e
 * quando aparece, e os botões apagar, editar e ligar/desligar. As rotinas desligadas ficam veladas
 * (o véu aparece e desaparece com uma mola), menos o nome, o more-b e os botões.
 *
 * - Long press num cartão e arrastar muda a ordem (ver [ReorderableColumn]); a nova ordem guarda-se
 *   ao largar ([onReorder]). Com uma pesquisa escrita não se reordena (a lista está filtrada).
 * - Apagar e arquivar (Cyclo 3.2.5 e 3.2.9, [RoutineCardMotion]): o cartão recolhe para o botão tocado
 *   (o de apagar, ou o more-b) e apaga-se; a meio da saída os de baixo sobem para o lugar dele.
 *   Repor (o "Undo", ou "Add back" no arquivo): volta com zoom, opacidade e um ligeiro overshoot.
 * - O more-b (Cyclo 3.2.9) abre o action-menu-from-more-b-in-routine: "Add widget", "Add to clock
 *   app" e "Archive".
 *
 * A search-box é o primeiro elemento da lista e anda com o scroll, como uma rotina. Com texto, só
 * ficam as rotinas que respondem à pesquisa ([RoutineSearch]: nome, dias, hora, estado...), e a lista
 * sobe ao topo ao começar a escrever. [onSearchEnter] avisa do Enter e diz se há resultados.
 *
 * Sem rotinas nenhumas, mostra o estado vazio do Figma (Saved routines (no routines), 255:40), que
 * entra de baixo para cima com a cascata do Feed na primeira vez que se vê nesta sessão ([emptyReveal]).
 *
 * @param restoredId a rotina reposta do arquivo (entra com zoom, quando [covered] baixa de metade, e
 *                   a lista desce até ela).
 */
@Composable
internal fun SavedRoutinesScreen(
    routines: List<Routine>,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchEnter: (hasResults: Boolean) -> Unit,
    bottomReserve: Dp,
    emptyReveal: StaggeredReveal,
    onEmptyShown: () -> Unit,
    /** A página está à vista (ou a entrar): só então o estado vazio faz a entrada dele (Cyclo 3.1). */
    inView: Boolean = true,
    /** Os dois botões do cartão (Settings - Card buttons, Cyclo 3.4.2); os outros ficam no menu do more-b. */
    cardButtons: List<CardAction>,
    onDelete: (Routine) -> Unit,
    onEdit: (Routine) -> Unit,
    onToggleActive: (Routine) -> Unit,
    onAddWidget: (Routine) -> Unit,
    onAddToClock: (Routine) -> Unit,
    onArchive: (Routine) -> Unit,
    onReorder: (List<Routine>) -> Unit,
    modifier: Modifier = Modifier,
    searchState: SavedSearch = remember { SavedSearch() },
    restoredId: Long = -1L,
    covered: () -> Float = { 0f },
    /** Descrever uma rotina em voz alta: a caixa ocupa o lugar da pesquisa. */
    describe: DescribeRoutineState,
    /** A altura que a caixa pode ter sem tapar o X. */
    describeMaxHeight: Dp,
    /** Apagar sem mensagem: o "Undo" de "Routine created". */
    onUndoCreate: (Long) -> Unit,
) {
    val effects = LocalVisualEffects.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val hasSearch = routines.size >= SearchMinRoutines
    val search by animateFloatAsState(
        targetValue = if (hasSearch && !describe.isOpen) 1f else 0f,
        animationSpec = if (effects.animationsEnabled) CycloMotion.SearchSpring else CycloMotion.FadeSpring,
        label = "search",
    )
    val filtering = hasSearch && query.isNotBlank()
    val climbNear = with(density) { ClimbNearTop.roundToPx() }
    LaunchedEffect(filtering) {
        if (filtering) scroll.climbToTop(scope, climbNear)
    }
    val describing by remember(describe) { derivedStateOf { describe.isOpen || describe.open() > 0f } }
    LaunchedEffect(describe.isOpen) {
        if (describe.isOpen) scroll.climbToTop(scope, climbNear)
    }
    // Ficou só uma rotina com uma pesquisa escrita: a caixa sai e a pesquisa com ela.
    LaunchedEffect(hasSearch) {
        if (!hasSearch && query.isNotEmpty()) onQueryChange("")
    }
    val motion = rememberRoutineCardMotion(routines)
    val entering = remember(routines) { motion.returning.update(routines, restoredId) }
    // Cyclo 3.2.2: a pesquisa (RoutineSearch, no aparelho) prepara os nomes uma vez por lista de rotinas;
    // cada tecla só lê a pesquisa e percorre as rotinas uma vez (os resultados vêm pela relevância).
    val routineSearch = remember(routines) { RoutineSearch(routines) }
    val visible = remember(routineSearch, query, filtering) {
        if (!filtering) routines else routineSearch.find(query)
    }
    SideEffect {
        searchState.noResults = filtering && visible.isEmpty()
        searchState.scrolling = { scroll.isScrollInProgress }
    }
    val visibleIds = remember(visible) { visible.mapTo(HashSet()) { it.id } }
    // Uma letra a mais ou a menos: os cartões que deixam de contar recolhem e os que voltam entram.
    val onSearch: (String) -> Unit = { text ->
        if (hasSearch) {
            val next = (if (text.isBlank()) routines else routineSearch.find(text)).mapTo(HashSet()) { it.id }
            motion.filterOut(visibleIds - next, effects.animationsEnabled, density)
        }
        onQueryChange(text)
    }

    /** O que cada botão faz. Remover e arquivar recolhem o cartão para [origin], onde se tocou. */
    fun perform(action: CardAction, routine: Routine, origin: Density.(IntSize) -> Offset) {
        fun leave(commit: () -> Unit) =
            motion.leave(routine.id, effects.animationsEnabled, effects.textures, density, view, origin, commit)
        when (action) {
            CardAction.Remove -> leave { onDelete(routine) }
            CardAction.Edit -> onEdit(routine)
            CardAction.AddWidget -> onAddWidget(routine)
            CardAction.AddToClock -> onAddToClock(routine)
            CardAction.Archive -> leave { onArchive(routine) }
        }
    }

    DisposableEffect(describe, onUndoCreate) {
        describe.undo = { id ->
            motion.leave(id, effects.animationsEnabled, effects.textures, density, view, { Offset(it.width / 2f, it.height / 2f) }) { onUndoCreate(id) }
        }
        onDispose { describe.undo = null }
    }

    // O menu do more-b (Cyclo 3.2.9): a rotina dele e onde se ancora.
    var menuRoutine by remember { mutableStateOf<Routine?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var menuAnchor by remember { mutableStateOf(Rect.Zero) }
    val moreBounds = remember { HashMap<Long, Rect>() }
    // A lista fica por baixo do menu: é o que ele desfoca.
    val content = rememberBackdropLayer()
    val menuBackdrop = LocalBackdrop.current + content

    Box(modifier = modifier.fillMaxSize().onGloballyPositioned { motion.overlay = it }) {
        CardExitOverlay(motion.filtered, Modifier.fillMaxSize())
        Column(
            modifier = Modifier
                .fillMaxSize()
                .backdropSource(content)
                .cycloVerticalScroll(scroll)
                // O espaço entre cartões vai dentro de cada um (encolhe com ele ao sair): tira-se o do último.
                .padding(top = CycloDimens.HeaderTop, bottom = (bottomReserve - CycloDimens.Spacing).coerceAtLeast(0.dp)),
        ) {
            // A pesquisa e a caixa de descrever estão no mesmo sítio: enquanto uma dá lugar à outra, a
            // lista só anda a diferença entre as duas.
            TopSlot {
            if (search > 0f) {
                SearchBox(
                    state = searchState,
                    query = query,
                    onQueryChange = onSearch,
                    onEnter = { onSearchEnter(visible.isNotEmpty()) },
                    enabled = hasSearch && !describe.isOpen,
                    modifier = Modifier
                        // Fora de vista, uma tecla de um teclado físico não a abre.
                        .focusProperties { canFocus = inView }
                        // A aparecer ou a sair, os cartões acompanham o espaço dela.
                        .layout { measurable, constraints ->
                            val box = measurable.measure(constraints)
                            layout(box.width, (box.height * search).roundToInt().coerceAtLeast(0)) { box.place(0, 0) }
                        }
                        .graphicsLayer { alpha = search.coerceIn(0f, 1f) }
                        .padding(bottom = CycloDimens.Spacing),
                )
            }
            if (describing) {
                DescribeBox(
                    state = describe,
                    maxHeight = describeMaxHeight,
                    modifier = Modifier
                        .layout { measurable, constraints ->
                            val box = measurable.measure(constraints)
                            layout(box.width, (box.height * describe.open()).roundToInt().coerceAtLeast(0)) { box.place(0, 0) }
                        }
                        .graphicsLayer {
                            val shown = describe.open().coerceIn(0f, 1f)
                            alpha = shown
                            val zoom = if (effects.animationsEnabled) lerp(DescribeStartScale, 1f, describe.open()) else 1f
                            scaleX = zoom
                            scaleY = zoom
                            transformOrigin = TransformOrigin(0.5f, 0f)
                        }
                        .padding(start = CycloDimens.ScreenMargin, end = CycloDimens.ScreenMargin, bottom = CycloDimens.Spacing),
                )
            }
            }
            ReorderableColumn(
                items = visible,
                all = routines,
                key = { it.id },
                onReorder = { ordered -> if (ordered.map { it.id } != routines.map { it.id }) onReorder(ordered) },
                moveUpLabel = stringResource(R.string.reorder_move_up),
                moveDownLabel = stringResource(R.string.reorder_move_down),
                enabled = !filtering && !describe.isOpen,
                scrollState = scroll,
                modifier = Modifier.padding(horizontal = CycloDimens.ScreenMargin),
            ) { routine, handle, surface ->
                Column {
                    PoppingIn(
                        entering = routine.id in entering,
                        shown = routine.id in visibleIds,
                        onStarted = {
                            entering -= routine.id
                            // Reposta do arquivo: vai para o fim da lista, que desce até ela.
                            if (routine.id == restoredId || restoredId == AnyNewRoutine) scope.launch { scroll.animateScrollTo(scroll.maxValue) }
                        },
                        // E a criada por voz, quando a caixa já deu lugar à pesquisa.
                        ready = { covered() < 0.5f && describe.open() < 0.5f },
                    ) {
                        RoutineCard(
                            routine = routine,
                            modifier = motion.card(routine.id).then(handle).then(surface),
                            onMore = {
                                menuRoutine = routine
                                menuAnchor = moreBounds[routine.id] ?: Rect.Zero
                                menuOpen = true
                            },
                            onMoreBounds = { moreBounds[routine.id] = it },
                        ) { active ->
                            cardButtons.forEachIndexed { index, action ->
                                RoundActionButton(
                                    iconPath = action.icon,
                                    description = stringResource(action.spoken, routine.name),
                                    onClick = { perform(action, routine) { size -> buttonCenter(size, index, cardButtons.size + 1) } },
                                )
                            }
                            ActiveToggleButton(
                                active = active,
                                isActive = routine.active,
                                description = stringResource(R.string.saved_toggle, routine.name),
                                onClick = { onToggleActive(routine) },
                            )
                        }
                    }
                    Spacer(Modifier.height(CycloDimens.Spacing))
                }
            }
        }
        RoutineCardExits(motion, Modifier.fillMaxSize())
        // Com a primeira rotina, o texto sai com calma; sem nenhuma, está lá logo.
        val empty = remember { Animatable(if (routines.isEmpty()) 1f else 0f) }
        LaunchedEffect(routines.isEmpty()) {
            if (routines.isEmpty()) empty.snapTo(1f) else empty.animateTo(0f, CycloSprings.Gentle.float)
        }
        val emptyInView by remember { derivedStateOf { empty.value > 0f } }
        if (routines.isEmpty() || emptyInView) {
            Box(Modifier.graphicsLayer { alpha = if (routines.isEmpty()) 1f else empty.value.coerceIn(0f, 1f) }) {
                SavedEmptyState(reveal = emptyReveal, onShown = onEmptyShown, inView = inView)
            }
        }

        // action-menu-from-more-b-in-routine (8010:162): ancorado ao more-b, alinhado pela direita do cartão.
        CompositionLocalProvider(LocalBackdrop provides menuBackdrop) {
            AnchoredMenuHost(
                visible = menuOpen && menuRoutine != null,
                anchor = { menuAnchor },
                onDismiss = { menuOpen = false },
                bottomMargin = bottomReserve,
                alignEnd = true,
            ) {
                val actions = remember(cardButtons) { menuActions(cardButtons) }
                val labels = actions.map { stringResource(it.label) }
                CycloActionMenu(
                    items = remember(labels) { labels.map { ActionMenuItem(it) } },
                    selectedIndex = -1,
                    onItemClick = { index ->
                        menuOpen = false
                        val routine = menuRoutine ?: return@CycloActionMenu
                        perform(actions[index], routine) { size -> moreButtonCenter(size) }
                    },
                )
            }
        }
    }
}

/** Põe os filhos uns sobre os outros, com a altura de todos somada (a de cada um encolhe com ele). */
@Composable
private fun TopSlot(content: @Composable () -> Unit) = Layout(content) { measurables, constraints ->
    val boxes = measurables.map { it.measure(constraints) }
    layout(constraints.maxWidth, boxes.sumOf { it.height }) { boxes.forEach { it.place(0, 0) } }
}

/** A caixa de descrever cresce um nadinha ao entrar. */
private const val DescribeStartScale = 0.94f

/**
 * Saved routines (no routines), Figma 255:40: dois textos Google Sans Medium 15, #A3A2A7, centrados, a
 * 15 dp um do outro (topos a 387 e 421 num ecrã de 852: o meio do grupo fica 12,5 acima do meio do
 * ecrã). Entra como os blocos do Feed ([StaggeredReveal]), uma só vez
 * por sessão: [onShown] marca-a como vista quando a cascata começa.
 */
@Composable
private fun SavedEmptyState(reveal: StaggeredReveal, onShown: () -> Unit, inView: Boolean) {
    val latestOnShown by rememberUpdatedState(onShown)
    val animations = LocalVisualEffects.current.animationsEnabled
    // Composta fora de vista (Cyclo 3.1, as páginas ficam compostas): a entrada espera que se veja.
    LaunchedEffect(inView) {
        if (!inView) return@LaunchedEffect
        latestOnShown()
        reveal.play(stagger = animations)
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .offset(y = (-12.5).dp)
                .semantics(mergeDescendants = true) { },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BasicText(
                text = stringResource(R.string.saved_empty_title),
                style = CycloType.Body,
                modifier = Modifier.staggeredReveal(reveal, 0),
            )
            Spacer(Modifier.height(CycloDimens.Spacing))
            BasicText(
                text = stringResource(R.string.saved_empty_text),
                style = CycloType.Body,
                modifier = Modifier.staggeredReveal(reveal, 1),
            )
        }
    }
}


/** search-box: a caixa de escrever e ditar, com o vidro do Figma. Com o teclado fechado, perde o foco. */
@Composable
private fun SearchBox(
    state: SavedSearch,
    query: String,
    onQueryChange: (String) -> Unit,
    onEnter: () -> Unit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val focusManager = LocalFocusManager.current
    val input = rememberRoutineNameInput(onQueryChange)
    SideEffect {
        state.cancel = {
            // A ouvir: o que o ditado ainda trouxesse voltava a escrever a pesquisa.
            input.dictation.cancel()
            onQueryChange("")
            focusManager.clearFocus()
        }
    }
    val ime = WindowInsets.ime
    LaunchedEffect(Unit) {
        var wasOpen = false
        snapshotFlow { ime.getBottom(density) > 0 }.distinctUntilChanged().collect { open ->
            if (wasOpen && !open && !input.isBusy) focusManager.clearFocus()
            wasOpen = open
        }
    }
    RoutineNameInput(
        state = input,
        value = query,
        onValueChange = { if (enabled) onQueryChange(it) },
        placeholder = stringResource(R.string.saved_search_placeholder),
        lift = false,
        search = true,
        onEnter = onEnter,
        modifier = modifier
            .padding(horizontal = CycloDimens.ScreenMargin)
            .onFocusChanged { state.focused = it.hasFocus }
            .pointerInput(state) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    state.touched = true
                }
            },
    )
}
