package com.seren.foodmanager.ui.screens

import androidx.compose.animation.AnimatedContent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.ui.viewmodel.RecipesViewModel
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeListScreen(
    familyId: String,
    viewModel: RecipesViewModel = hiltViewModel(),
    onRecipeClick: (String) -> Unit,
    onAddRecipe: () -> Unit,
    onImportRecipe: (Int) -> Unit,
    isFriend: Boolean = false,
    onExploreFriendsClick: (() -> Unit)? = null
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(familyId) { viewModel.loadRecipes(familyId) }

    val showImage by hiltViewModel<com.seren.foodmanager.ui.viewmodel.SettingsViewModel>().showRecipeImage.collectAsState()
    val showCategory by hiltViewModel<com.seren.foodmanager.ui.viewmodel.SettingsViewModel>().showRecipeCategory.collectAsState()
    val showPrepTime by hiltViewModel<com.seren.foodmanager.ui.viewmodel.SettingsViewModel>().showRecipePrepTime.collectAsState()
    val showServings by hiltViewModel<com.seren.foodmanager.ui.viewmodel.SettingsViewModel>().showRecipeServings.collectAsState()
    val showRating by hiltViewModel<com.seren.foodmanager.ui.viewmodel.SettingsViewModel>().showRecipeRating.collectAsState()
    val showUsageCount by hiltViewModel<com.seren.foodmanager.ui.viewmodel.SettingsViewModel>().showRecipeUsageCount.collectAsState()
    val showNutritionalIndex by hiltViewModel<com.seren.foodmanager.ui.viewmodel.SettingsViewModel>().showNutritionalIndex.collectAsState()

    var showAddOptions by remember { mutableStateOf(false) }
    var showFriendsOptions by remember { mutableStateOf(false) }
    var inviteCode by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val isFabExpanded = false
    var sortMenuOpen by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Dopo un'eliminazione: messaggio con "Annulla"
    LaunchedEffect(uiState.lastDeleted) {
        val deleted = uiState.lastDeleted ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = "\"${deleted.name}\" eliminata",
            actionLabel = "Annulla",
            duration = SnackbarDuration.Long
        )
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete() else viewModel.clearLastDeleted()
    }

    Box(Modifier.fillMaxSize().statusBarsPadding()) {
        if (showAddOptions && !isFriend) {
            ModalBottomSheet(onDismissRequest = { showAddOptions = false }) {
                Column(Modifier.fillMaxWidth().padding(bottom = 32.dp)) {
                    Text("Aggiungi Ricetta", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(16.dp))
                    ListItem(
                        headlineContent = { Text("Manuale") },
                        leadingContent = { Icon(Icons.Default.Edit, contentDescription = null) },
                        modifier = Modifier.clickable { showAddOptions = false; onAddRecipe() }
                    )
                    ListItem(
                        headlineContent = { Text("Da URL") },
                        leadingContent = { Icon(Icons.Default.Link, contentDescription = null) },
                        modifier = Modifier.clickable { showAddOptions = false; onImportRecipe(0) }
                    )
                    ListItem(
                        headlineContent = { Text("Da Testo") },
                        leadingContent = { Icon(Icons.Default.Description, contentDescription = null) },
                        modifier = Modifier.clickable { showAddOptions = false; onImportRecipe(1) }
                    )
                    ListItem(
                        headlineContent = { Text("Scatta Foto") },
                        leadingContent = { Icon(Icons.Default.PhotoCamera, contentDescription = null) },
                        modifier = Modifier.clickable { showAddOptions = false; onImportRecipe(2) }
                    )
                }
            }
        }
        if (showFriendsOptions && !isFriend) {
            val friendsViewModel: com.seren.foodmanager.ui.viewmodel.FriendsViewModel = hiltViewModel()
            val addResult by friendsViewModel.addFriendResult.collectAsState()
            val context = androidx.compose.ui.platform.LocalContext.current

            LaunchedEffect(addResult) {
                addResult?.let { result ->
                    if (result.isSuccess) {
                        android.widget.Toast.makeText(context, "Famiglia aggiunta con successo!", android.widget.Toast.LENGTH_SHORT).show()
                        showFriendsOptions = false
                    } else {
                        android.widget.Toast.makeText(context, result.exceptionOrNull()?.message ?: "Errore", android.widget.Toast.LENGTH_SHORT).show()
                    }
                    friendsViewModel.resetAddResult()
                }
            }

            ModalBottomSheet(onDismissRequest = { showFriendsOptions = false }) {
                Column(Modifier.fillMaxWidth().padding(bottom = 32.dp, start = 16.dp, end = 16.dp)) {
                    Text("Gestione Amici", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 16.dp))
                    
                    ListItem(
                        headlineContent = { Text("Esplora ricettari amici") },
                        leadingContent = { Icon(Icons.Default.Explore, contentDescription = null) },
                        modifier = Modifier.clickable {
                            showFriendsOptions = false
                            onExploreFriendsClick?.invoke()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    
                    Text("Aggiungi famiglia amici", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = inviteCode,
                            onValueChange = { inviteCode = it.uppercase().take(6) },
                            label = { Text("Codice amico (6 caratteri)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (inviteCode.length == 6) {
                                    friendsViewModel.addFriend(familyId, inviteCode)
                                }
                            },
                            enabled = inviteCode.length == 6,
                            shape = androidx.compose.foundation.shape.CircleShape
                        ) {
                            Text("Aggiungi")
                        }
                    }
                }
            }
        }
        Column {
            // Search bar + ordinamento
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = viewModel::setSearch,
                    placeholder = { Text("Cerca ricette o ingredienti...", style = MaterialTheme.typography.bodyMedium) },
                    leadingIcon = { Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.primary) },
                    trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                        { IconButton(onClick = { viewModel.setSearch("") }) { Icon(Icons.Default.Close, "Cancella") } }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                        focusedBorderColor = androidx.compose.ui.graphics.Color.Transparent
                    ),
                    shape = androidx.compose.foundation.shape.CircleShape
                )
                Box {
                    IconButton(onClick = { sortMenuOpen = true }) {
                        Icon(Icons.Default.Sort, "Ordina", tint = MaterialTheme.colorScheme.primary)
                    }
                    DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                        Text("Ordina per", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                        com.seren.foodmanager.ui.viewmodel.RecipeSort.values().forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(sort.label, fontWeight = if (sort == uiState.sort) FontWeight.Bold else null) },
                                trailingIcon = if (sort == uiState.sort) { { Icon(Icons.Default.Check, null) } } else null,
                                onClick = { viewModel.setSort(sort); sortMenuOpen = false }
                            )
                        }
                    }
                }
            }

            // Category filter chips
            if (uiState.recipes.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    item {
                        FilterChip(
                            selected = uiState.quickOnly,
                            onClick = { viewModel.toggleQuickOnly() },
                            label = { Text("⏱ Veloci (≤30')") },
                            shape = androidx.compose.foundation.shape.CircleShape
                        )
                    }
                    item {
                        FilterChip(
                            selected = uiState.selectedCategory.isEmpty(),
                            onClick = { viewModel.setCategory("") },
                            label = { Text("Tutte") },
                            shape = androidx.compose.foundation.shape.CircleShape
                        )
                    }
                    items(uiState.categories.filter { it.isNotBlank() }) { cat ->
                        FilterChip(
                            selected = uiState.selectedCategory == cat,
                            onClick = { viewModel.setCategory(if (uiState.selectedCategory == cat) "" else cat) },
                            label = { Text(cat) },
                            shape = androidx.compose.foundation.shape.CircleShape
                        )
                    }
                }
            }

            if (uiState.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (uiState.filteredRecipes.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            Icons.Default.MenuBook, 
                            null, 
                            modifier = Modifier.size(120.dp), 
                            tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(if (uiState.recipes.isEmpty()) "Nessuna ricetta ancora" else "Nessuna ricetta trovata",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary)
                        if (uiState.recipes.isNotEmpty() && (uiState.searchQuery.isNotBlank() || uiState.quickOnly || uiState.selectedCategory.isNotBlank())) {
                            TextButton(onClick = {
                                viewModel.setSearch("")
                                viewModel.setCategory("")
                                if (uiState.quickOnly) viewModel.toggleQuickOnly()
                            }) { Text("Togli i filtri") }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(uiState.filteredRecipes, key = { it.id }) { recipe ->
                        RecipeCard(
                            recipe = recipe,
                            onClick = { onRecipeClick(recipe.id) },
                            onDelete = { viewModel.deleteRecipe(recipe.id) },
                            showImage = showImage,
                            showCategory = showCategory,
                            showPrepTime = showPrepTime,
                            showServings = showServings,
                            showRating = showRating,
                            showUsageCount = showUsageCount,
                            showNutritionalIndex = showNutritionalIndex,
                            isFriend = isFriend
                        )
                    }
                }
            }
        }
        
        if (!isFriend) {
            AnimatedContent(
                targetState = isFabExpanded,
                label = "fabFriends",
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 8.dp)
            ) { expanded ->
                if (expanded) {
                    FloatingActionButton(
                        onClick = { showFriendsOptions = true },
                        modifier = Modifier.padding(start = 16.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp)
                    ) {
                        Icon(Icons.Default.Group, "Amici")
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .width(32.dp)
                            .height(80.dp)
                            .clickable { showFriendsOptions = true },
                        shape = RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        tonalElevation = 0.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Group,
                                contentDescription = "Amici",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            AnimatedContent(
                targetState = isFabExpanded,
                label = "fabRecipe",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = 8.dp)
            ) { expanded ->
                if (expanded) {
                    FloatingActionButton(
                        onClick = { showAddOptions = true },
                        modifier = Modifier.padding(end = 16.dp),
                        shape = androidx.compose.foundation.shape.CircleShape,
                        elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp)
                    ) {
                        Icon(Icons.Default.Add, "Nuova ricetta")
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .width(32.dp)
                            .height(80.dp)
                            .clickable { showAddOptions = true },
                        shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        tonalElevation = 0.dp
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Nuova ricetta",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        } // end if (!isFriend)

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 48.dp, vertical = 8.dp)
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RecipeCard(
    recipe: Recipe,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    showImage: Boolean = true,
    showCategory: Boolean = true,
    showPrepTime: Boolean = true,
    showServings: Boolean = true,
    showRating: Boolean = true,
    showUsageCount: Boolean = true,
    showNutritionalIndex: Boolean = true,
    isFriend: Boolean = false
) {
    var showMenu by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium, // 24dp
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp), // Flat design
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showImage && recipe.imageUrl.isNotBlank()) {
                coil.compose.AsyncImage(
                    model = androidx.compose.runtime.remember(recipe.imageUrl) { com.seren.foodmanager.utils.RecipeImage.model(recipe.imageUrl) },
                    contentDescription = "Immagine ricetta",
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
                Spacer(Modifier.width(14.dp))
            } else if (showImage) {
                // Placeholder colorato se non c'è immagine
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Text("🍽️", style = MaterialTheme.typography.titleLarge)
                }
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    recipe.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val isAnyShowing = (showCategory && recipe.category.isNotBlank()) ||
                                   (showPrepTime && recipe.prepTimeMinutes > 0) ||
                                   (showServings && recipe.servings > 0) ||
                                   (showRating && recipe.rating > 0) ||
                                   (showUsageCount && recipe.usageCount > 0) ||
                                   (showNutritionalIndex && recipe.nutritionalIndex > 0)
                if (isAnyShowing) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (showCategory && recipe.category.isNotBlank()) {
                            SuggestionChip(
                                onClick = {},
                                label = { Text(recipe.category, style = MaterialTheme.typography.labelSmall) },
                                colors = SuggestionChipDefaults.suggestionChipColors(
                                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                    labelColor = MaterialTheme.colorScheme.onTertiaryContainer
                                ),
                                border = SuggestionChipDefaults.suggestionChipBorder(enabled = true, borderColor = MaterialTheme.colorScheme.tertiaryContainer),
                                shape = androidx.compose.foundation.shape.CircleShape
                            )
                        }
                        if (showPrepTime && recipe.prepTimeMinutes > 0) {
                            SuggestionChip(onClick = {}, label = { Text("⏱ ${recipe.prepTimeMinutes}'", style = MaterialTheme.typography.labelSmall) }, shape = androidx.compose.foundation.shape.CircleShape)
                        }
                        if (showServings && recipe.servings > 0) {
                            SuggestionChip(onClick = {}, label = { Text("👥 ${recipe.servings}", style = MaterialTheme.typography.labelSmall) }, shape = androidx.compose.foundation.shape.CircleShape)
                        }
                        if (showRating && recipe.rating > 0) {
                            SuggestionChip(onClick = {}, label = { Text("⭐ ${recipe.rating}/10", style = MaterialTheme.typography.labelSmall) }, shape = androidx.compose.foundation.shape.CircleShape)
                        }
                        if (showUsageCount && recipe.usageCount > 0) {
                            SuggestionChip(onClick = {}, label = { Text("🍽 ${recipe.usageCount}×", style = MaterialTheme.typography.labelSmall) }, shape = androidx.compose.foundation.shape.CircleShape)
                        }
                        if (showNutritionalIndex && recipe.nutritionalIndex > 0) {
                            SuggestionChip(onClick = {}, label = { Text("🥗 Nutri: ${recipe.nutritionalIndex}", style = MaterialTheme.typography.labelSmall) }, shape = androidx.compose.foundation.shape.CircleShape)
                        }
                    }
                }
            }
            if (!isFriend) {
                Box {
                    IconButton(onClick = { showMenu = true }) {
                        Icon(Icons.Default.MoreVert, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("Elimina", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = { showMenu = false; onDelete() }
                        )
                    }
                }
            }
        }
    }
}
