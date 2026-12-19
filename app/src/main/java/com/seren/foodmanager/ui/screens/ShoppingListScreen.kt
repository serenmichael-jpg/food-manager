package com.seren.foodmanager.ui.screens

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.em
import androidx.compose.foundation.shape.RoundedCornerShape
import com.seren.foodmanager.ui.theme.*

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.data.model.ShoppingItem
import com.seren.foodmanager.ui.viewmodel.ShoppingListViewModel
import com.seren.foodmanager.ui.viewmodel.SortOption
import com.seren.foodmanager.ui.viewmodel.dedupedRecents
import com.seren.foodmanager.utils.ShoppingCategories
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListScreen(
    familyId: String,
    userId: String,
    viewModel: ShoppingListViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var itemToEdit by remember { mutableStateOf<ShoppingItem?>(null) }
    var itemToReadd by remember { mutableStateOf<ShoppingItem?>(null) }
    var itemToDelete by remember { mutableStateOf<ShoppingItem?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    LaunchedEffect(familyId) { viewModel.loadList(familyId) }

    // Durante la spesa lo schermo non va mai in stand-by: resta acceso finché
    // questa schermata è visibile e torna normale appena si cambia sezione.
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    fun showUndo(message: String, original: ShoppingItem) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = "Annulla",
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undo(original)
        }
    }

    val query = uiState.searchQuery.trim()

    fun addTyped() {
        if (query.isBlank()) return
        // Stessa aggiunta manuale di prima (nessuna modifica alla gestione dei duplicati)
        viewModel.addItem(familyId, query, "", "", userId)
        viewModel.setSearchQuery("")
    }

    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
            // ── Intestazione grande ───────────────────────────────────────
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp)) {
                Text("Spesa", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                val toBuy = uiState.items.count { !it.archived && !it.checked }
                Text(
                    when (toBuy) { 0 -> "Niente da comprare"; 1 -> "1 cosa da comprare"; else -> "$toBuy cose da comprare" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // ── Barra unica: cerca o aggiungi ─────────────────────────────
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextField(
                    value = uiState.searchQuery,
                    onValueChange = { viewModel.setSearchQuery(it) },
                    placeholder = { Text("Aggiungi un prodotto", style = MaterialTheme.typography.bodyMedium) },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Add, "Aggiungi", tint = MaterialTheme.colorScheme.primary) },
                    trailingIcon = {
                        if (uiState.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.setSearchQuery("") }) {
                                Icon(Icons.Default.Close, "Svuota")
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { addTyped() }),
                    colors = TextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedIndicatorColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent
                    ),
                    shape = RoundedCornerShape(22.dp)
                )

                var showSortMenu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Default.Sort, contentDescription = "Ordina")
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Predefinito") },
                            onClick = { viewModel.setSortOption(SortOption.DEFAULT); showSortMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("A - Z") },
                            onClick = { viewModel.setSortOption(SortOption.ALPHA_ASC); showSortMenu = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Z - A") },
                            onClick = { viewModel.setSortOption(SortOption.ALPHA_DESC); showSortMenu = false }
                        )
                    }
                }
            }

            // ── Suggerimenti mentre scrivi ────────────────────────────────
            if (query.isNotEmpty()) {
                val recentMatches = dedupedRecents(uiState.items)
                    .filter { it.name.contains(query, ignoreCase = true) }
                    .sortedBy { it.name.lowercase() }
                    .take(15)
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)
                ) {
                    item(key = "add_new") {
                        AssistChip(
                            onClick = { addTyped(); focusManager.clearFocus() },
                            label = { Text("Aggiungi «$query»") },
                            leadingIcon = { Icon(Icons.Default.Add, null, Modifier.size(18.dp)) },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                    items(recentMatches, key = { "sugg_${it.id}" }) { item ->
                        SuggestionChip(
                            onClick = {
                                viewModel.restoreArchivedItem(item, "")
                                viewModel.setSearchQuery("")
                                focusManager.clearFocus()
                            },
                            label = { Text("${ShoppingCategories.emojiFor(ShoppingCategories.displayCategory(item.category, item.name))} ${item.name}") },
                            icon = { Icon(Icons.Default.History, null, Modifier.size(18.dp)) }
                        )
                    }
                }
            }

            if (uiState.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.items.isEmpty() && uiState.searchQuery.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.ShoppingCart,
                            null,
                            modifier = Modifier.size(120.dp),
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text("Lista vuota", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                        Text("Scrivi qui sopra per aggiungere o importa dal menu",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                val display = uiState.displayItems
                val activeItems = display.filter { !it.archived }
                val recentIds = dedupedRecents(uiState.items).map { it.id }.toSet()
                val archivedItems = display.filter { it.archived && it.id in recentIds }
                    .let { list ->
                        if (uiState.sortOption == SortOption.DEFAULT) list.sortedBy { it.name.lowercase() } else list
                    }
                // Raggruppa per reparto, nell'ordine dei reparti del supermercato
                val groups = activeItems
                    .groupBy { ShoppingCategories.displayCategory(it.category, it.name) }
                    .toList()
                    .sortedBy { ShoppingCategories.orderOf(it.first) }

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 100.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (activeItems.isEmpty() && query.isEmpty()) {
                        item(key = "all_done", span = { GridItemSpan(maxLineSpan) }) {
                            Column(
                                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("🎉", style = MaterialTheme.typography.displaySmall)
                                Text("Tutto comprato!", style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary)
                                Text("Tocca un articolo recente per rimetterlo in lista",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    groups.forEach { (category, catItems) ->
                        item(key = "h_$category", span = { GridItemSpan(maxLineSpan) }) {
                            SectionHeader(category, catItems.size)
                        }
                        items(catItems, key = { it.id }) { item ->
                            ShoppingTile(
                                item = item,
                                recent = false,
                                onClick = {
                                    viewModel.markBought(item)
                                    showUndo("${item.name}: comprato", item)
                                },
                                onLongClick = { itemToEdit = item }
                            )
                        }
                    }

                    if (archivedItems.isNotEmpty()) {
                        item(key = "h_recent", span = { GridItemSpan(maxLineSpan) }) {
                            Column {
                                Spacer(Modifier.height(12.dp))
                                SectionHeader("Recenti", archivedItems.size)
                                Text(
                                    "Tocca per rimettere in lista, tieni premuto per eliminare",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )
                            }
                        }
                        items(archivedItems, key = { it.id }) { item ->
                            ShoppingTile(
                                item = item,
                                recent = true,
                                onClick = { itemToReadd = item },
                                onLongClick = { itemToDelete = item }
                            )
                        }
                    }
                }
            }
        }

        // Articoli spuntati con la versione precedente dell'app: si possono ancora archiviare
        if (uiState.items.any { it.checked && !it.archived }) {
            ExtendedFloatingActionButton(
                onClick = { viewModel.clearCheckedItems(familyId) },
                icon = { Icon(Icons.Default.DoneAll, null) },
                text = { Text("Archivia spuntati") },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp)
        )
    }

    itemToEdit?.let { item ->
        EditShoppingItemDialog(
            item = item,
            onDismiss = { itemToEdit = null },
            onConfirm = { name, quantity, category ->
                viewModel.updateItem(item, name, quantity, category)
                itemToEdit = null
            },
            onDelete = {
                viewModel.archiveItem(item)
                showUndo("${item.name}: spostato nei recenti", item)
                itemToEdit = null
            }
        )
    }

    itemToReadd?.let { item ->
        ReaddShoppingItemDialog(
            item = item,
            onDismiss = { itemToReadd = null },
            onConfirm = { quantity ->
                viewModel.restoreArchivedItem(item, quantity)
                itemToReadd = null
            }
        )
    }

    itemToDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = { Text("Eliminare «${item.name}»?") },
            text = { Text("Verrà tolto anche dai recenti.") },
            confirmButton = {
                Button(
                    onClick = { viewModel.deleteRecent(familyId, item); itemToDelete = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    shape = CircleShape
                ) { Text("Elimina") }
            },
            dismissButton = { TextButton(onClick = { itemToDelete = null }) { Text("Annulla") } }
        )
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold,
            letterSpacing = 0.06.em, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Text("$count", style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShoppingTile(item: ShoppingItem, recent: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val category = ShoppingCategories.displayCategory(item.category, item.name)
    val (tint, onTint) = aisleTint(category)
    val container = when {
        recent -> Color.Transparent
        item.checked -> MaterialTheme.colorScheme.surfaceVariant
        else -> tint
    }
    val content = when {
        recent || item.checked -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> onTint
    }
    Card(
        modifier = Modifier.fillMaxWidth().height(if (recent) 72.dp else 88.dp),
        border = if (recent) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = container),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick)
                .padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                item.name.trim().take(1).uppercase(),
                style = if (recent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                color = content
            )
            Text(
                item.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (recent) FontWeight.Normal else FontWeight.SemiBold,
                textDecoration = if (item.checked && !recent) TextDecoration.LineThrough else TextDecoration.None,
                color = content,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!recent && item.quantity.isNotBlank()) {
                Text(
                    item.quantity,
                    style = MaterialTheme.typography.labelSmall,
                    color = content.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditShoppingItemDialog(
    item: ShoppingItem,
    onDismiss: () -> Unit,
    onConfirm: (name: String, quantity: String, category: String) -> Unit,
    onDelete: () -> Unit
) {
    var name by remember { mutableStateOf(item.name) }
    var quantity by remember { mutableStateOf(item.quantity) }
    var category by remember { mutableStateOf(ShoppingCategories.displayCategory(item.category, item.name)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifica articolo") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text("Nome articolo") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                OutlinedTextField(
                    value = quantity, onValueChange = { quantity = it },
                    label = { Text("Quantità (es. 500g)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Text("Reparto", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    ShoppingCategories.all.forEach { cat ->
                        FilterChip(
                            selected = category == cat.name,
                            onClick = { category = cat.name },
                            label = { Text("${cat.emoji} ${cat.name}") }
                        )
                    }
                }
                if (!item.archived) {
                    TextButton(onClick = onDelete) {
                        Icon(Icons.Default.History, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sposta nei recenti")
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onConfirm(name, quantity, category) },
                enabled = name.isNotBlank(),
                shape = CircleShape) {
                Text("Salva")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}

@Composable
fun ReaddShoppingItemDialog(
    item: ShoppingItem,
    onDismiss: () -> Unit,
    onConfirm: (quantity: String) -> Unit
) {
    var quantity by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reinserisci in lista") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Articolo: ${item.name}", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = quantity, onValueChange = { quantity = it },
                    label = { Text("Nuova quantità (es. 500g)") },
                    modifier = Modifier.fillMaxWidth(), singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(quantity) }, shape = androidx.compose.foundation.shape.CircleShape) {
                Text("Reinserisci")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}


/** Tinta pastello per reparto (stile "Fresco"): ogni reparto ha il suo colore. */
@Composable
private fun aisleTint(category: String): Pair<Color, Color> {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val light = listOf(TileGreen, TileBlue, TileAmber, TileRose, TileLilac, TileSand)
    val night = listOf(TileGreenDark, TileBlueDark, TileAmberDark, TileRoseDark, TileLilacDark, TileSandDark)
    val idx = (ShoppingCategories.orderOf(category).coerceAtLeast(0)) % light.size
    return if (dark) night[idx] else light[idx]
}
