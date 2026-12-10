package com.seren.foodmanager.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.data.model.ShoppingItem
import com.seren.foodmanager.ui.viewmodel.ShoppingListViewModel
import com.seren.foodmanager.ui.viewmodel.SortOption

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShoppingListScreen(
    familyId: String,
    userId: String,
    viewModel: ShoppingListViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var itemToEdit by remember { mutableStateOf<ShoppingItem?>(null) }
    var itemToReadd by remember { mutableStateOf<ShoppingItem?>(null) }
    val listState = rememberLazyListState()
    val isFabExpanded = false
    LaunchedEffect(familyId) { viewModel.loadList(familyId) }

    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = { viewModel.setSearchQuery(it) },
                        placeholder = { Text("Cerca articolo...", style = MaterialTheme.typography.bodyMedium) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, "Cerca", tint = MaterialTheme.colorScheme.primary) },
                        colors = OutlinedTextFieldDefaults.colors(
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                            focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent
                        ),
                        shape = androidx.compose.foundation.shape.CircleShape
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
                            Text("Aggiungi articoli o importa dal menu",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    val activeItems = uiState.displayItems.filter { !it.archived }
                    val archivedItems = uiState.displayItems.filter { it.archived }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (activeItems.isNotEmpty()) {
                            items(activeItems, key = { "${it.id}_${it.checked}_${it.archived}" }) { item ->
                                ShoppingItemRow(
                                    item = item,
                                    onToggle = { viewModel.setItemChecked(item, !item.checked) },
                                    onDelete = { viewModel.archiveItem(item) },
                                    onEdit = { itemToEdit = item }
                                )
                            }
                        }

                        if (archivedItems.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(16.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        "Articoli archiviati",
                                        modifier = Modifier.padding(horizontal = 12.dp),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    HorizontalDivider(Modifier.weight(1f), color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                            }

                            items(archivedItems, key = { "${it.id}_${it.checked}_${it.archived}" }) { item ->
                                ShoppingItemRow(
                                    item = item,
                                    onToggle = { itemToReadd = item },
                                    onDelete = { viewModel.deleteItem(familyId, item.id) },
                                    onEdit = { itemToEdit = item }
                                )
                            }
                        }
                    }
                }
            }

            // FABs moved here
            Column(
                modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 8.dp),
                horizontalAlignment = Alignment.End, 
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (uiState.items.any { it.checked }) {
                    SmallFloatingActionButton(
                        onClick = { viewModel.clearCheckedItems(familyId) },
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    ) {
                        Icon(Icons.Default.Delete, "Rimuovi spuntati", tint = MaterialTheme.colorScheme.onErrorContainer)
                    }
                }
                AnimatedContent(
                    targetState = isFabExpanded,
                    label = "addFab"
                ) { expanded ->
                    if (expanded) {
                        FloatingActionButton(onClick = { showAddDialog = true }) {
                            Icon(Icons.Default.Add, "Aggiungi articolo")
                        }
                    } else {
                        Surface(
                            modifier = Modifier
                                .width(32.dp)
                                .height(80.dp)
                                .clickable { showAddDialog = true },
                            shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            tonalElevation = 0.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Default.Add,
                                    contentDescription = "Aggiungi articolo",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

    if (showAddDialog) {
        AddShoppingItemDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { name, quantity, category ->
                viewModel.addItem(familyId, name, quantity, category, userId)
                showAddDialog = false
            }
        )
    }

    itemToEdit?.let { item ->
        EditShoppingItemDialog(
            item = item,
            onDismiss = { itemToEdit = null },
            onConfirm = { name, quantity ->
                viewModel.updateItem(item, name, quantity)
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
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ShoppingItemRow(item: ShoppingItem, onToggle: () -> Unit, onDelete: () -> Unit, onEdit: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium, // 24dp
        colors = CardDefaults.cardColors(
            containerColor = if (item.archived) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f)
                             else if (item.checked) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                             else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier
                .combinedClickable(
                    onClick = { onToggle() },
                    onLongClick = { onEdit() }
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (!item.archived) {
                Checkbox(
                    checked = item.checked,
                    onCheckedChange = { onToggle() }
                )
                Spacer(Modifier.width(8.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (item.checked || item.archived) FontWeight.Normal else FontWeight.SemiBold,
                    textDecoration = if (item.checked && !item.archived) TextDecoration.LineThrough else TextDecoration.None,
                    color = if (item.archived) MaterialTheme.colorScheme.onErrorContainer
                            else if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface
                )
                if (!item.archived && item.quantity.isNotBlank()) {
                    Text(item.quantity, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.Close, "Elimina", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
@Composable
fun AddShoppingItemDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, quantity: String, category: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var quantity by remember { mutableStateOf("") }
    val category = "Altro"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aggiungi articolo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onAdd(name, quantity, category) }, 
                enabled = name.isNotBlank(),
                shape = androidx.compose.foundation.shape.CircleShape) {
                Text("Aggiungi")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}

@Composable
fun EditShoppingItemDialog(
    item: ShoppingItem,
    onDismiss: () -> Unit,
    onConfirm: (name: String, quantity: String) -> Unit
) {
    var name by remember { mutableStateOf(item.name) }
    var quantity by remember { mutableStateOf(item.quantity) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifica articolo") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            }
        },
        confirmButton = {
            Button(onClick = { if (name.isNotBlank()) onConfirm(name, quantity) }, 
                enabled = name.isNotBlank(),
                shape = androidx.compose.foundation.shape.CircleShape) {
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
