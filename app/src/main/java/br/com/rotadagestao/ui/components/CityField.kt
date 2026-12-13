@file:OptIn(ExperimentalFoundationApi::class)

package br.com.rotadagestao.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import br.com.rotadagestao.data.CityDatabase
import br.com.rotadagestao.domain.City
import br.com.rotadagestao.domain.CitySearch
import br.com.rotadagestao.domain.Formats
import br.com.rotadagestao.ui.theme.LocalExtra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Campo de cidade com sugestões automáticas (base IBGE offline).
 *
 * - sugestões a partir de 2 letras, com pequeno atraso para não pesquisar a cada tecla;
 * - sem diferença de maiúsculas/minúsculas e acentos;
 * - um toque escolhe a cidade, preenche "Cidade - UF" e fecha a lista;
 * - o texto pode continuar sendo editado à mão (aí a cidade escolhida é desfeita);
 * - a lista aparece logo abaixo do campo, empurrando o resto da tela (nunca cobre outros campos);
 * - teclado físico: setas ↑ ↓ navegam, Enter escolhe, Esc fecha. No teclado do celular, "Próximo" escolhe a 1ª sugestão.
 */
@Composable
fun CityField(
    label: String,
    text: String,
    selected: City?,
    onTextChange: (String) -> Unit,
    onSelect: (City?) -> Unit,
    modifier: Modifier = Modifier,
    usage: Map<Int, Int> = emptyMap()
) {
    val cities by CityDatabase.cities.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    var suggestions by remember { mutableStateOf<List<City>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var highlighted by remember { mutableIntStateOf(-1) }
    var dismissed by remember { mutableStateOf(false) }

    val isSelectedText = selected != null && text == selected.label
    val bringIntoView = remember { BringIntoViewRequester() }
    LaunchedEffect(suggestions) {
        // Garante que a lista fique visível acima do teclado.
        if (suggestions.isNotEmpty()) { delay(120); bringIntoView.bringIntoView() }
    }

    // Pesquisa com atraso (debounce): reinicia a cada tecla e só busca após 250 ms sem digitar.
    LaunchedEffect(text, focused, cities, dismissed) {
        if (!focused || dismissed || isSelectedText || CitySearch.normalize(text).length < CitySearch.MIN_CHARS) {
            suggestions = emptyList(); searching = false; highlighted = -1
            return@LaunchedEffect
        }
        searching = true
        delay(250)
        val found = withContext(Dispatchers.Default) { CitySearch.search(cities, text, 6, usage) }
        suggestions = found
        highlighted = if (found.isNotEmpty()) 0 else -1
        searching = false
    }

    fun choose(c: City) {
        onTextChange(c.label)
        onSelect(c)
        suggestions = emptyList()
        highlighted = -1
        focusManager.moveFocus(FocusDirection.Down)
    }

    val ext = LocalExtra.current
    Column(modifier.fillMaxWidth().bringIntoViewRequester(bringIntoView)) {
        OutlinedTextField(
            value = text,
            onValueChange = { v ->
                dismissed = false
                onTextChange(v)
                // Editou à mão: a cidade escolhida deixa de valer até escolher de novo.
                if (selected != null && v != selected.label) onSelect(null)
            },
            label = { Text(label) },
            singleLine = true,
            leadingIcon = {
                if (isSelectedText) Icon(Icons.Default.CheckCircle, null, tint = ext.positive)
                else Icon(Icons.Outlined.Place, null)
            },
            trailingIcon = {
                when {
                    searching -> CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    text.isNotEmpty() -> IconButton(onClick = { onTextChange(""); onSelect(null) }) { Icon(Icons.Default.Close, "Limpar") }
                }
            },
            supportingText = {
                val msg = when {
                    isSelectedText -> "Cidade da base IBGE · " + selected!!.uf
                    focused && searching -> "Digitando…"
                    focused && !dismissed && suggestions.isEmpty() && CitySearch.normalize(text).length >= CitySearch.MIN_CHARS && cities.isNotEmpty() ->
                        "Nenhuma cidade encontrada. Você pode manter o texto digitado."
                    focused && text.isNotEmpty() && CitySearch.normalize(text).length < CitySearch.MIN_CHARS -> "Digite pelo menos 2 letras"
                    else -> null
                }
                if (msg != null) Text(msg)
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = {
                val pick = suggestions.getOrNull(highlighted.coerceAtLeast(0))
                if (pick != null) choose(pick) else focusManager.moveFocus(FocusDirection.Down)
            }),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { st ->
                    focused = st.isFocused
                    if (!st.isFocused) { suggestions = emptyList(); highlighted = -1 }
                }
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown || suggestions.isEmpty()) return@onPreviewKeyEvent false
                    when (e.key) {
                        Key.DirectionDown -> { highlighted = (highlighted + 1).coerceAtMost(suggestions.lastIndex); true }
                        Key.DirectionUp -> { highlighted = (highlighted - 1).coerceAtLeast(0); true }
                        Key.Enter, Key.NumPadEnter -> { suggestions.getOrNull(highlighted)?.let { choose(it) }; true }
                        Key.Escape -> { dismissed = true; true }
                        else -> false
                    }
                }
        )

        AnimatedVisibility(
            visible = suggestions.isNotEmpty(),
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Card(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                border = BorderStroke(1.dp, ext.cardBorder)
            ) {
                Column(Modifier.heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                    suggestions.forEachIndexed { i, c ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        SuggestionRow(c, text, i == highlighted) { choose(c) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuggestionRow(city: City, query: String, highlighted: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    // Destaca em azul o trecho que corresponde ao que foi digitado (mesmo digitado sem acento).
    val norm = CitySearch.normalize(city.name)
    val q0 = CitySearch.normalize(query)
    val q = if (norm.contains(q0) || !q0.contains(' ')) q0 else q0.substringBeforeLast(' ')
    val start = if (q.isNotEmpty() && norm.length == city.name.length) norm.indexOf(q) else -1
    val name = buildAnnotatedString {
        if (start >= 0) {
            append(city.name.substring(0, start))
            withStyle(SpanStyle(color = primary)) { append(city.name.substring(start, start + q.length)) }
            append(city.name.substring(start + q.length))
        } else {
            append(city.name)
        }
        withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = muted)) { append(" - " + city.uf) }
    }
    Row(
        Modifier.fillMaxWidth()
            .background(if (highlighted) primary.copy(alpha = 0.10f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Outlined.Place, null, tint = muted, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (city.population > 0) {
            val pop = if (city.population >= 1000) Formats.decimal(city.population / 1000.0, 0) + " mil hab." else city.population.toString() + " hab."
            Text(pop, style = MaterialTheme.typography.labelSmall, color = muted)
        }
    }
}
