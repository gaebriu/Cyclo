package com.gaebriu.cyclo.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gaebriu.cyclo.ui.icons.CycloIconPaths
import com.gaebriu.cyclo.ui.theme.CycloColors
import com.gaebriu.cyclo.ui.theme.CycloType

/** Uma opção do menu; [hint] é o texto pequeno por baixo (os dias escolhidos, em "Choose days"). */
@Immutable
class ActionMenuItem(val label: String, val hint: String? = null)

// Medidas do Figma (redesign 3.4, iguais em todos os action-menu): 24 dp até ao texto em toda a
// volta e um texto a cada 43 dp; o visto (15 dp) 6 dp depois do texto.
private val RowHeight = 43.dp
private val TextInset = 24.dp
private val MenuPadding = 12.dp
private val CheckGap = 6.dp

/** Com um resumo de dias comprido, o menu não passa disto (o resumo parte em linhas). */
private val MaxWidth = 224.dp

/**
 * O menu de ações da Cyclo (todos os action-menu do Figma): a largura é a da opção mais comprida.
 *
 * @param selectedIndex a opção com o visto; -1 para um menu de ações simples, sem escolha.
 * @param veil a segunda camada do fundo (só no menu dos cartões do Feed, 80:727 e 6065:171).
 */
@Composable
fun CycloActionMenu(
    items: List<ActionMenuItem>,
    selectedIndex: Int,
    onItemClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    veil: Boolean = false,
) {
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .then(if (items.any { it.hint != null }) Modifier.widthIn(max = MaxWidth) else Modifier)
            .width(IntrinsicSize.Max)
            .menuSurface(veil)
            // Só anda quando o menu não cabe no espaço que tem.
            .verticalScroll(scroll, enabled = scroll.maxValue > 0)
            .padding(vertical = MenuPadding),
    ) {
        items.forEachIndexed { index, item ->
            ActionMenuRow(
                item = item,
                choice = selectedIndex >= 0,
                isSelected = index == selectedIndex,
                onClick = { onItemClick(index) },
                modifier = Modifier.menuItemReveal(index),
            )
        }
    }
}

@Composable
private fun ActionMenuRow(item: ActionMenuItem, choice: Boolean, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = RowHeight)
            .cycloPressable(onClick = onClick, pressedScale = 0.97f, role = if (choice) Role.RadioButton else Role.Button)
            .then(if (choice) Modifier.semantics { selected = isSelected } else Modifier)
            .padding(horizontal = TextInset, vertical = 6.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(text = item.label, style = CycloType.MenuItem, modifier = Modifier.weight(1f, fill = false))
            if (isSelected) {
                Spacer(Modifier.width(CheckGap))
                CycloIcon(path = CycloIconPaths.Check, size = 15.dp, tint = CycloColors.TextPrimary)
            }
        }
        if (item.hint != null) {
            BasicText(text = item.hint, style = CycloType.MenuHint, modifier = Modifier.padding(top = 9.dp, bottom = 6.dp))
        }
    }
}
