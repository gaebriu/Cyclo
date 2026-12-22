package com.gaebriu.cyclo.ui.main

import androidx.compose.foundation.layout.offset
import com.gaebriu.cyclo.ui.effects.staggeredReveal
import com.gaebriu.cyclo.ui.effects.StaggeredReveal
import com.gaebriu.cyclo.ui.components.smoothRoundRectPath
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.gaebriu.cyclo.R
import com.gaebriu.cyclo.data.Routine
import com.gaebriu.cyclo.data.RoutineSearch
import com.gaebriu.cyclo.ui.components.CycloIcon
import com.gaebriu.cyclo.ui.components.RoutineNameInput
import com.gaebriu.cyclo.ui.components.cycloCard
import com.gaebriu.cyclo.ui.components.cycloPressable
import com.gaebriu.cyclo.ui.components.rememberRoutineNameInput
import com.gaebriu.cyclo.ui.effects.LocalVisualEffects
import com.gaebriu.cyclo.ui.effects.drawInnerShadow
import com.gaebriu.cyclo.ui.haptics.CycloHaptics
import com.gaebriu.cyclo.ui.icons.CycloAppIconPaths
import com.gaebriu.cyclo.ui.routine.RepeatOption
import com.gaebriu.cyclo.ui.routine.Weekday
import com.gaebriu.cyclo.ui.routine.hasDay
import com.gaebriu.cyclo.ui.scroll.ClimbNearTop
import com.gaebriu.cyclo.ui.scroll.climbToTop
import com.gaebriu.cyclo.ui.scroll.cycloVerticalScroll
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloDimens
import com.gaebriu.cyclo.ui.theme.CycloMotion
import com.gaebriu.cyclo.ui.theme.CycloType
import com.gaebriu.cyclo.ui.theme.CycloSprings
import com.gaebriu.cyclo.ui.components.ReorderableColumn
import com.gaebriu.cyclo.ui.effects.CardExitOverlay
import com.gaebriu.cyclo.ui.effects.CardExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.coroutineScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import com.gaebriu.cyclo.ui.time.LocalTimeFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalTime
import androidx.compose.runtime.CompositionLocalProvider
import com.gaebriu.cyclo.ui.effects.LocalBackdrop
import com.gaebriu.cyclo.ui.effects.backdropSource
import com.gaebriu.cyclo.ui.effects.rememberBackdropLayer
import com.gaebriu.cyclo.ui.components.AnchoredMenuHost
import com.gaebriu.cyclo.ui.components.ActionMenuItem
import com.gaebriu.cyclo.ui.components.CycloActionMenu


// Medidas do Figma (Saved routines, frame de 393 x 852).
/** Os cartões começam a 126 dp do topo (39 dp abaixo do mini-menu). */
val SavedContentTop = 126.dp

/** Quanto tempo a caixa de pesquisa espera, depois de o teclado e o ditado pararem, para dar a escrita por acabada. */
private const val SearchFinishDelayMs = 350L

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
 * Com a pesquisa aberta ([searchOpen]), a caixa de pesquisa (search-box) aparece no topo da lista
 * e só ficam as rotinas que respondem à pesquisa ([RoutineSearch]: nome, dias, hora, estado...). [onSearchFinished] avisa quando se acaba de escrever
 * (quem mostra decide se a caixa fecha); [onSearchEnter] avisa do Enter e diz se há resultados.
 *
 * Sem rotinas nenhumas, mostra o estado vazio do Figma (Saved routines (no routines), 255:40), que
 * entra de baixo para cima com a cascata do Feed na primeira vez que se vê nesta sessão ([emptyReveal]).
 *
 * @param restoredId a rotina reposta do arquivo (entra com zoom, quando [covered] baixa de metade, e
 *                   a lista desce até ela).
 */
@Composable
fun SavedRoutinesScreen(
    routines: List<Routine>,
    searchOpen: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearchFinished: () -> Unit,
    onSearchEnter: (hasResults: Boolean) -> Unit,
    bottomReserve: Dp,
    emptyReveal: StaggeredReveal,
    onEmptyShown: () -> Unit,
    /** A página está à vista (ou a entrar): só então o estado vazio faz a entrada dele (Cyclo 3.1). */
    inView: Boolean = true,
    onDelete: (Routine) -> Unit,
    onEdit: (Routine) -> Unit,
    onToggleActive: (Routine) -> Unit,
    onAddWidget: (Routine) -> Unit,
    onAddToClock: (Routine) -> Unit,
    onArchive: (Routine) -> Unit,
    onReorder: (List<Routine>) -> Unit,
    modifier: Modifier = Modifier,
    restoredId: Long = -1L,
    covered: () -> Float = { 0f },
) {
    val effects = LocalVisualEffects.current
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    // A lupa com a página lá em baixo: primeiro a página sobe até ao topo (a mola das páginas, o
    // movimento do aviso de atualização da release-1.1) e só então a caixa abre, já à vista e sem
    // empurrar a lista a meio da subida. Um dedo que interrompa a subida abre-a logo.
    var searchShown by remember { mutableStateOf(searchOpen) }
    val climbNear = with(density) { ClimbNearTop.roundToPx() }
    LaunchedEffect(searchOpen) {
        if (searchOpen && !searchShown) scroll.climbToTop(scope, effects.animationsEnabled, climbNear)
        searchShown = searchOpen
    }
    val search = animateFloatAsState(
        targetValue = if (searchShown) 1f else 0f,
        animationSpec = CycloMotion.SearchSpring,
        label = "search",
    )
    val motion = rememberRoutineCardMotion(routines)
    val entering = remember(routines) { motion.returning.update(routines, restoredId) }
    val filtering = searchOpen && query.isNotBlank()
    // Cyclo 3.2.2: a pesquisa (RoutineSearch, no aparelho) prepara os nomes uma vez por lista de rotinas;
    // cada tecla só lê a pesquisa e percorre as rotinas uma vez (os resultados vêm pela relevância).
    val routineSearch = remember(routines) { RoutineSearch(routines) }
    val visible = remember(routineSearch, query, searchOpen) {
        if (!filtering) routines else routineSearch.find(query)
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .backdropSource(content)
                .cycloVerticalScroll(scroll)
                // O espaço entre cartões vai dentro de cada um (encolhe com ele ao sair): tira-se o do último.
                .padding(top = SavedContentTop, bottom = (bottomReserve - CycloDimens.Spacing).coerceAtLeast(0.dp)),
        ) {
            if (searchShown || search.value > 0f) {
                SearchBox(
                    query = query,
                    onQueryChange = onQueryChange,
                    onFinished = onSearchFinished,
                    onEnter = { onSearchEnter(visible.isNotEmpty()) },
                    open = searchShown,
                    progress = { search.value },
                )
            }
            ReorderableColumn(
                items = visible,
                key = { it.id },
                onReorder = { ordered -> if (ordered.map { it.id } != routines.map { it.id }) onReorder(ordered) },
                moveUpLabel = stringResource(R.string.reorder_move_up),
                moveDownLabel = stringResource(R.string.reorder_move_down),
                enabled = !filtering,
                scrollState = scroll,
                modifier = Modifier.padding(horizontal = CycloDimens.ScreenMargin),
            ) { routine, handle, surface ->
                Column {
                    PoppingIn(
                        entering = routine.id in entering,
                        onStarted = {
                            entering -= routine.id
                            // Reposta do arquivo: vai para o fim da lista, que desce até ela.
                            if (routine.id == restoredId) scope.launch { scroll.animateScrollTo(scroll.maxValue) }
                        },
                        ready = { covered() < 0.5f },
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
                            RoundActionButton(
                                iconPath = CycloAppIconPaths.RoutineDelete,
                                description = stringResource(R.string.saved_delete, routine.name),
                                onClick = {
                                    motion.leave(routine.id, effects.animationsEnabled, effects.textures, density, view, { size ->
                                        // A saída parte do botão de apagar (o primeiro dos três).
                                        buttonCenter(size, 0, 3)
                                    }) { onDelete(routine) }
                                },
                            )
                            RoundActionButton(
                                iconPath = CycloAppIconPaths.RoutineEdit,
                                description = stringResource(R.string.saved_edit, routine.name),
                                onClick = { onEdit(routine) },
                            )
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
        if (routines.isEmpty()) {
            SavedEmptyState(reveal = emptyReveal, onShown = onEmptyShown, inView = inView)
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
                val addWidget = stringResource(R.string.action_add_widget)
                val toClock = stringResource(R.string.routine_add_to_clock)
                val archive = stringResource(R.string.routine_archive)
                CycloActionMenu(
                    items = remember(addWidget, toClock, archive) {
                        listOf(ActionMenuItem(addWidget), ActionMenuItem(toClock), ActionMenuItem(archive))
                    },
                    selectedIndex = -1,
                    onItemClick = { index ->
                        menuOpen = false
                        val routine = menuRoutine ?: return@CycloActionMenu
                        when (index) {
                            0 -> onAddWidget(routine)
                            1 -> onAddToClock(routine)
                            // Arquivar sai como apagar (a mesma animação), a recolher para o more-b.
                            else -> motion.leave(routine.id, effects.animationsEnabled, effects.textures, density, view, { size ->
                                moreButtonCenter(size)
                            }) { onArchive(routine) }
                        }
                    },
                )
            }
        }
    }
}

/**
 * Saved routines (no routines), Figma 255:40: "Nothing here just yet" e "Tap the + to create your
 * first routine", Google Sans Medium 15, #A3A2A7, centrados, a 27 um do outro (topos a 391 e 418 num
 * ecrã de 852: o meio do grupo fica 12,5 acima do meio do ecrã). O glow, o mini-menu e a barra de
 * navegação são os de sempre (fixos). Entra como os blocos do Feed ([StaggeredReveal]), uma só vez
 * por sessão: [onShown] marca-a como vista quando a cascata começa.
 */
@Composable
private fun SavedEmptyState(reveal: StaggeredReveal, onShown: () -> Unit, inView: Boolean) {
    val latestOnShown by rememberUpdatedState(onShown)
    // Composta fora de vista (Cyclo 3.1, as páginas ficam compostas): a entrada espera que se veja.
    LaunchedEffect(inView) {
        if (!inView) return@LaunchedEffect
        latestOnShown()
        reveal.play()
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
            Spacer(Modifier.height(9.dp))
            BasicText(
                text = stringResource(R.string.saved_empty_text),
                style = CycloType.Body,
                modifier = Modifier.staggeredReveal(reveal, 1),
            )
        }
    }
}


/**
 * search-box: a caixa de escrever/ditar com "What are you looking for?", com o vidro do Figma
 * (desfoque de fundo, brilho e borda em gradiente). Abre com foco e teclado.
 *
 * [onFinished] é chamado quando se acaba de escrever: Enter, teclado fechado (também pelo gesto de
 * voltar) ou fim do ditado. Espera um instante, para a passagem entre o ditado e o teclado (em que
 * nenhum dos dois está ativo durante uns frames) não contar.
 */
@Composable
private fun SearchBox(
    query: String,
    onQueryChange: (String) -> Unit,
    onFinished: () -> Unit,
    onEnter: () -> Unit,
    open: Boolean,
    progress: () -> Float,
) {
    val effects = LocalVisualEffects.current
    val density = LocalDensity.current
    val input = rememberRoutineNameInput(onQueryChange)
    val ime = WindowInsets.ime
    val latestOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        var wasActive = false
        snapshotFlow { ime.getBottom(density) > 0 || input.isBusy }
            .distinctUntilChanged()
            .collectLatest { active ->
                if (active) {
                    wasActive = true
                } else if (wasActive) {
                    delay(SearchFinishDelayMs)
                    wasActive = false
                    latestOnFinished()
                }
            }
    }
    // A caixa ocupa o seu lugar só à medida que abre (a lista desce com ela).
    Box(
        modifier = Modifier
            .layoutHeightFraction(progress)
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                alpha = p
                if (effects.animationsEnabled) translationY = (1f - p) * -12.dp.toPx()
            },
    ) {
        Column {
            RoutineNameInput(
                state = input,
                value = query,
                onValueChange = onQueryChange,
                placeholder = stringResource(R.string.saved_search_placeholder),
                lift = false,
                search = true,
                onEnter = onEnter,
                modifier = Modifier.padding(horizontal = CycloDimens.ScreenMargin),
            )
            Spacer(Modifier.height(CycloDimens.Spacing))
        }
    }
    // Ao abrir, a caixa fica logo com o teclado.
    LaunchedEffect(open) {
        if (open) input.openKeyboard()
    }
}

/** Mede o conteúdo inteiro mas só ocupa a fração [fraction] da altura (para abrir e fechar sem saltos). */
private fun Modifier.layoutHeightFraction(fraction: () -> Float): Modifier =
    this.then(
        Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val height = (placeable.height * fraction().coerceIn(0f, 1f)).toInt()
            layout(placeable.width, height) { placeable.place(0, 0) }
        },
    )
