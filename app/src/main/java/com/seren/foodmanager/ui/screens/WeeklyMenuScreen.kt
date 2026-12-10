package com.seren.foodmanager.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.data.model.MealSlot
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.model.WeekStatus
import com.seren.foodmanager.ui.viewmodel.WeeklyMenuViewModel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyMenuScreen(
    familyId: String,
    userId: String,
    viewModel: WeeklyMenuViewModel = hiltViewModel(),
    recipesForMenu: List<Recipe> = emptyList(),
    onAddToShoppingList: (weekId: String) -> Unit = {},
    onRecipeClick: (String) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    val currentStatus = uiState.plan.status
    val tabIndex = when (currentStatus) {
        WeekStatus.PAST -> 0
        WeekStatus.CURRENT -> 1
        WeekStatus.PLANNING -> 2
    }
    var selectionState by remember { mutableStateOf<Pair<LocalDate, String>?>(null) }
    var showMonthlyCalendar by remember { mutableStateOf(false) }
    val tabs = listOf("Storico", "Corrente", "Prossima")
    val listState = rememberLazyListState()
    val isFabExpanded = false
    var isEditMode by remember { mutableStateOf(false) }

    LaunchedEffect(familyId) {
        viewModel.init(familyId, recipesForMenu)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                Spacer(modifier = Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                TabRow(selectedTabIndex = tabIndex) {
                tabs.forEachIndexed { index, tab ->
                    Tab(
                        selected = tabIndex == index, 
                        onClick = { 
                            if (index == 0) {
                                showMonthlyCalendar = true
                                viewModel.jumpToTab(0)
                            } else {
                                showMonthlyCalendar = false
                                viewModel.jumpToTab(index) 
                            }
                        }, 
                        text = { Text(tab) }
                    )
                }
            }
        }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize()) {
            if (uiState.isLoading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val isEditable = when (currentStatus) {
                    WeekStatus.PAST -> false
                    WeekStatus.CURRENT -> isEditMode
                    WeekStatus.PLANNING -> true
                }
                
                if (showMonthlyCalendar) {
                    Column(modifier = Modifier.padding(padding).fillMaxSize()) {
                        val datePickerState = rememberDatePickerState(
                            initialSelectedDateMillis = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                        )
                        
                        DatePicker(
                            state = datePickerState,
                            title = { Text("Scegli una data", modifier = Modifier.padding(16.dp)) },
                            headline = { Text("Si aprirà la settimana ad essa collegata", modifier = Modifier.padding(horizontal = 16.dp)) },
                            showModeToggle = false,
                            modifier = Modifier.weight(1f)
                        )
                        
                        Button(
                            onClick = {
                                val millis = datePickerState.selectedDateMillis
                                if (millis != null) {
                                    val selectedDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
                                    viewModel.jumpToDate(selectedDate)
                                    showMonthlyCalendar = false
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 32.dp),
                            shape = androidx.compose.foundation.shape.CircleShape
                        ) {
                            Text("Visualizza Settimana")
                        }
                    }
                } else {
                    LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = padding) {
                        items(uiState.days) { date ->
                            DayCard(
                                date = date,
                                plan = uiState.plan,
                                isEditable = isEditable,
                                onMealClick = { mealType, clickDate ->
                                    if (isEditable) selectionState = clickDate to mealType
                                },
                                onRemoveRecipe = { mealType, clickDate, slot ->
                                    if (isEditable) viewModel.removeRecipe(clickDate, mealType, slot)
                                },
                                onRecipeClick = onRecipeClick
                            )
                        }
                    }
                }

                // FABs moved here
                Box(Modifier.align(Alignment.BottomEnd).padding(bottom = 8.dp)) {
                    if (tabIndex == 2) {
                        AnimatedContent(
                            targetState = isFabExpanded,
                            label = "fabAnimation"
                        ) { expanded ->
                            if (expanded) {
                                ExtendedFloatingActionButton(
                                    onClick = { onAddToShoppingList(uiState.plan.id) },
                                    icon = { Icon(Icons.Default.ShoppingCart, null) },
                                    text = { Text("Aggiungi alla Spesa") },
                                    shape = androidx.compose.foundation.shape.CircleShape
                                )
                            } else {
                                Surface(
                                    modifier = Modifier
                                        .width(32.dp)
                                        .height(80.dp)
                                        .clickable { onAddToShoppingList(uiState.plan.id) },
                                    shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    tonalElevation = 0.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.ShoppingCart,
                                            contentDescription = "Spesa",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else if (tabIndex == 1) {
                        AnimatedContent(
                            targetState = isFabExpanded,
                            label = "fabEditAnimation"
                        ) { expanded ->
                            if (expanded) {
                                FloatingActionButton(
                                    onClick = { isEditMode = !isEditMode },
                                    containerColor = if (isEditMode) MaterialTheme.colorScheme.tertiaryContainer else FloatingActionButtonDefaults.containerColor,
                                    shape = androidx.compose.foundation.shape.CircleShape
                                ) {
                                    if (isEditMode) Icon(Icons.Default.EditOff, "Fine Modifica", tint = MaterialTheme.colorScheme.onTertiaryContainer)
                                    else Icon(Icons.Default.Edit, "Modifica Menu")
                                }
                            } else {
                                Surface(
                                    modifier = Modifier
                                        .width(32.dp)
                                        .height(80.dp)
                                        .clickable { isEditMode = !isEditMode },
                                    shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                                    color = if (isEditMode) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.primaryContainer,
                                    tonalElevation = 0.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            if (isEditMode) Icons.Default.EditOff else Icons.Default.Edit,
                                            contentDescription = "Modifica",
                                            tint = if (isEditMode) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            var pendingRecipeAssignment by remember { mutableStateOf<com.seren.foodmanager.data.model.Recipe?>(null) }
            val settingsViewModel: com.seren.foodmanager.ui.viewmodel.SettingsViewModel = hiltViewModel()
            val defaultServings by settingsViewModel.defaultMenuServings.collectAsState()

            if (selectionState != null) {
                val (date, mealType) = selectionState!!
                
                if (pendingRecipeAssignment != null) {
                    var tempServings by remember { mutableStateOf(defaultServings.toString()) }
                    AlertDialog(
                        onDismissRequest = { 
                            pendingRecipeAssignment = null 
                            selectionState = null 
                        },
                        title = { Text("Quante persone?") },
                        text = {
                            OutlinedTextField(
                                value = tempServings,
                                onValueChange = { if (it.isEmpty() || it.toIntOrNull() != null) tempServings = it },
                                label = { Text("Numero porzioni") },
                                singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val servings = tempServings.toIntOrNull() ?: defaultServings
                                val recipe = pendingRecipeAssignment!!
                                viewModel.assignRecipe(date, mealType, recipe.id, recipe.name, servings)
                                pendingRecipeAssignment = null
                                selectionState = null
                            }) { Text("Aggiungi") }
                        },
                        dismissButton = {
                            TextButton(onClick = { 
                                pendingRecipeAssignment = null 
                                selectionState = null
                            }) { Text("Annulla") }
                        }
                    )
                } else {
                    RecipePickerDialog(
                        recipes = recipesForMenu,
                        onDismiss = { selectionState = null },
                        onSelect = { recipe ->
                            pendingRecipeAssignment = recipe
                        },
                        onAddFreeText = { freeText ->
                            viewModel.assignRecipe(date, mealType, "", freeText)
                            selectionState = null
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun DayCard(
    date: LocalDate,
    plan: com.seren.foodmanager.data.model.WeeklyPlan,
    isEditable: Boolean,
    onMealClick: (String, LocalDate) -> Unit,
    onRemoveRecipe: ((String, LocalDate, com.seren.foodmanager.data.model.MealSlot) -> Unit)? = null,
    onRecipeClick: (String) -> Unit
) {
    val fmt = DateTimeFormatter.ofPattern("EEEE dd MMMM", Locale.ITALIAN)
    val isToday = date == LocalDate.now()
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = MaterialTheme.shapes.medium, // 24dp
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (isToday) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                date.format(fmt).replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(8.dp))
            
            if (plan.breakfastEnabled || plan.snackEnabled) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (plan.breakfastEnabled) {
                        MealChip("☕ Colazione", plan.getMealsFor("breakfast", date.toString()), isEditable, Modifier.weight(1f), { onMealClick("breakfast", date) }, { onRemoveRecipe?.invoke("breakfast", date, it) }, onRecipeClick)
                    }
                    if (plan.snackEnabled) {
                        MealChip("🍎 Spuntino", plan.getMealsFor("snack", date.toString()), isEditable, Modifier.weight(1f), { onMealClick("snack", date) }, { onRemoveRecipe?.invoke("snack", date, it) }, onRecipeClick)
                    }
                }
                if (plan.lunchEnabled || plan.dinnerEnabled) {
                    Spacer(Modifier.height(8.dp))
                }
            }
            
            if (plan.lunchEnabled || plan.dinnerEnabled) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (plan.lunchEnabled) {
                        MealChip("☀️ Pranzo", plan.getMealsFor("lunch", date.toString()), isEditable, Modifier.weight(1f), { onMealClick("lunch", date) }, { onRemoveRecipe?.invoke("lunch", date, it) }, onRecipeClick)
                    }
                    if (plan.dinnerEnabled) {
                        MealChip("🌙 Cena", plan.getMealsFor("dinner", date.toString()), isEditable, Modifier.weight(1f), { onMealClick("dinner", date) }, { onRemoveRecipe?.invoke("dinner", date, it) }, onRecipeClick)
                    }
                }
            }
        }
    }
}

@Composable
fun MealChip(
    label: String, 
    recipes: List<com.seren.foodmanager.data.model.MealSlot>, 
    isEditable: Boolean, 
    modifier: Modifier, 
    onAddClick: () -> Unit,
    onRemove: ((com.seren.foodmanager.data.model.MealSlot) -> Unit)? = null,
    onRecipeClick: (String) -> Unit
) {
    val bg = if (recipes.isNotEmpty()) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .padding(10.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                if (isEditable) {
                    Box(
                        modifier = Modifier
                            .clickable(onClick = onAddClick)
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Aggiungi", modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            if (recipes.isEmpty()) {
                if (!isEditable) {
                    Text(
                        "—",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                recipes.forEach { recipe ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(
                            recipe.recipeName,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f).then(
                                if (recipe.recipeId.isNotEmpty()) 
                                    Modifier.clickable { onRecipeClick(recipe.recipeId) } 
                                else Modifier
                            )
                        )
                        if (isEditable && onRemove != null) {
                            Icon(
                                Icons.Default.Close, 
                                contentDescription = "Rimuovi", 
                                modifier = Modifier.size(18.dp).clickable { onRemove(recipe) },
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RecipePickerDialog(
    recipes: List<Recipe>,
    onDismiss: () -> Unit,
    onSelect: (Recipe) -> Unit,
    onAddFreeText: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, recipes) {
        if (query.isBlank()) recipes else recipes.filter { recipe -> 
            recipe.name.contains(query, ignoreCase = true) ||
            recipe.ingredients.any { it.name.contains(query, ignoreCase = true) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Appunta Ricetta o Nota") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Ricerca o Testo Libero...") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.height(300.dp)) {
                    if (query.isNotBlank()) {
                        item {
                            ListItem(
                                headlineContent = { Text("Aggiungi: \"${query.trim()}\"") },
                                leadingContent = { Icon(Icons.Default.Edit, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                                modifier = Modifier.clickable { onAddFreeText(query.trim()) }
                            )
                            HorizontalDivider()
                        }
                    }
                    items(filtered) { recipe ->
                        ListItem(
                            headlineContent = { Text(recipe.name) },
                            supportingContent = { Text(recipe.category, style = MaterialTheme.typography.bodySmall) },
                            modifier = Modifier.clickable { onSelect(recipe) }
                        )
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}
