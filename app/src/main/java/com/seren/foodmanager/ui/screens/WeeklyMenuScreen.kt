package com.seren.foodmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.data.ai.MenuSuggestion
import com.seren.foodmanager.data.model.MealSlot
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.model.WeekStatus
import com.seren.foodmanager.data.model.WeeklyPlan
import com.seren.foodmanager.ui.viewmodel.AiSuggestState
import com.seren.foodmanager.ui.viewmodel.ShoppingPreviewState
import com.seren.foodmanager.ui.viewmodel.WeeklyMenuViewModel
import com.seren.foodmanager.utils.BitepalSender
import com.seren.foodmanager.utils.BitepalText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val MEAL_ORDER = listOf("breakfast", "snack", "lunch", "dinner")

private fun mealLabel(mealType: String) = when (mealType) {
    "breakfast" -> "☕ Colazione"
    "snack" -> "🍎 Spuntino"
    "lunch" -> "☀️ Pranzo"
    "dinner" -> "🌙 Cena"
    else -> mealType
}

private val dayShortFmt = DateTimeFormatter.ofPattern("EEE d", Locale.ITALIAN)

private fun dayShort(date: LocalDate) = date.format(dayShortFmt).replaceFirstChar { it.uppercase() }

/** "15 – 21 dicembre 2026" oppure "29 dicembre – 4 gennaio 2027" */
private fun weekRangeLabel(days: List<LocalDate>): String {
    if (days.isEmpty()) return ""
    val first = days.first()
    val last = days.last()
    val month = DateTimeFormatter.ofPattern("MMMM", Locale.ITALIAN)
    val full = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ITALIAN)
    return if (first.month == last.month) {
        "${first.dayOfMonth} – ${last.format(full)}"
    } else {
        "${first.dayOfMonth} ${first.format(month)} – ${last.format(full)}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyMenuScreen(
    familyId: String,
    userId: String,
    viewModel: WeeklyMenuViewModel = hiltViewModel(),
    recipesForMenu: List<Recipe> = emptyList(),
    onGoToShoppingList: () -> Unit = {},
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
    var slotActions by remember { mutableStateOf<Triple<LocalDate, String, MealSlot>?>(null) }
    var showMonthlyCalendar by remember { mutableStateOf(false) }
    val tabs = listOf("Storico", "Corrente", "Prossima")
    val listState = rememberLazyListState()
    var isEditMode by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    val settingsViewModel: com.seren.foodmanager.ui.viewmodel.SettingsViewModel = hiltViewModel()
    val defaultServings by settingsViewModel.defaultMenuServings.collectAsState()

    // Si aggiorna anche quando le ricette finiscono di caricare
    LaunchedEffect(familyId, recipesForMenu) {
        viewModel.init(familyId, recipesForMenu)
    }

    val isEditable = when (currentStatus) {
        WeekStatus.PAST -> false
        WeekStatus.CURRENT -> isEditMode
        WeekStatus.PLANNING -> true
    }
    val addedKeys = remember(uiState.plan.shoppingAddedKeys) { uiState.plan.shoppingAddedKeys.toSet() }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.background)) {
                Spacer(modifier = Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Menù", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.weight(1f))
                }
                // Storico / Corrente / Prossima come pillole
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tabs.forEachIndexed { index, tab ->
                        FilterChip(
                            selected = tabIndex == index,
                            onClick = {
                                showMonthlyCalendar = index == 0
                                viewModel.jumpToTab(index)
                            },
                            label = { Text(tab) },
                            shape = CircleShape,
                            colors = freshChipColors(),
                            border = null
                        )
                    }
                }
                if (!showMonthlyCalendar) {
                    // Frecce per scorrere le settimane, con le date della settimana mostrata
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 4.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.prevWeek() }) {
                            Icon(Icons.Default.ChevronLeft, contentDescription = "Settimana precedente")
                        }
                        Column(
                            Modifier.weight(1f).clickable { showMonthlyCalendar = true },
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            uiState.days.firstOrNull()?.let { first ->
                                Text(
                                    "Settimana ${first.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                weekRangeLabel(uiState.days),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { viewModel.nextWeek() }) {
                            Icon(Icons.Default.ChevronRight, contentDescription = "Settimana successiva")
                        }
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
            } else if (showMonthlyCalendar) {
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
                        shape = CircleShape
                    ) {
                        Text("Visualizza Settimana")
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        top = padding.calculateTopPadding(),
                        // spazio per i pulsanti in basso
                        bottom = padding.calculateBottomPadding() + if (currentStatus == WeekStatus.PAST) 8.dp else 150.dp
                    )
                ) {
                    items(uiState.days) { date ->
                        DayCard(
                            date = date,
                            plan = uiState.plan,
                            isEditable = isEditable,
                            addedKeys = addedKeys,
                            onMealClick = { mealType, clickDate ->
                                if (isEditable) selectionState = clickDate to mealType
                            },
                            onRemoveRecipe = { mealType, clickDate, slot ->
                                if (isEditable) viewModel.removeRecipe(clickDate, mealType, slot)
                            },
                            onSlotClick = { mealType, clickDate, slot ->
                                if (isEditable) slotActions = Triple(clickDate, mealType, slot)
                                else if (slot.recipeId.isNotEmpty()) onRecipeClick(slot.recipeId)
                            },
                            onSendToBitepal = { slots ->
                                // I piatti scritti a mano (senza ricetta) vanno con il solo nome
                                val text = slots.joinToString("\n\n") { slot ->
                                    val recipe = recipesForMenu.find { slot.recipeId.isNotEmpty() && it.id == slot.recipeId }
                                    BitepalText.forRecipe(recipe ?: Recipe(name = slot.recipeName))
                                }
                                BitepalSender.send(context, text)
                            }
                        )
                    }
                }

                // Pulsanti in basso a destra
                if (currentStatus != WeekStatus.PAST) {
                    Column(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 16.dp),
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (currentStatus == WeekStatus.CURRENT) {
                            SmallFloatingActionButton(
                                onClick = { isEditMode = !isEditMode },
                                containerColor = if (isEditMode) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                if (isEditMode) Icon(Icons.Default.EditOff, "Fine modifica")
                                else Icon(Icons.Default.Edit, "Modifica menù")
                            }
                        }
                        if (isEditable) {
                            SmallFloatingActionButton(
                                onClick = { viewModel.requestAiSuggestions() },
                                containerColor = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Icon(Icons.Default.AutoAwesome, "Riempi i pasti vuoti con l'IA")
                            }
                        }
                        ExtendedFloatingActionButton(
                            onClick = { viewModel.openShoppingPreview() },
                            icon = { Icon(Icons.Default.ShoppingCart, null) },
                            text = { Text("Manda alla spesa") },
                            shape = RoundedCornerShape(18.dp),
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }

            // ---------- Dialoghi ----------

            var pendingRecipeAssignment by remember { mutableStateOf<Recipe?>(null) }

            if (selectionState != null) {
                val (date, mealType) = selectionState!!

                if (pendingRecipeAssignment != null) {
                    ServingsDialog(
                        title = "Quante persone?",
                        initial = defaultServings,
                        confirmLabel = "Aggiungi",
                        onDismiss = {
                            pendingRecipeAssignment = null
                            selectionState = null
                        },
                        onConfirm = { servings ->
                            val recipe = pendingRecipeAssignment!!
                            viewModel.assignRecipe(date, mealType, recipe.id, recipe.name, servings)
                            pendingRecipeAssignment = null
                            selectionState = null
                        }
                    )
                } else {
                    RecipePickerDialog(
                        recipes = recipesForMenu,
                        history = uiState.recipeHistory,
                        weekDays = uiState.days,
                        onDismiss = { selectionState = null },
                        onSelect = { recipe -> pendingRecipeAssignment = recipe },
                        onAddFreeText = { freeText ->
                            viewModel.assignRecipe(date, mealType, "", freeText)
                            selectionState = null
                        }
                    )
                }
            }

            slotActions?.let { (date, mealType, slot) ->
                SlotActionsDialog(
                    date = date,
                    mealType = mealType,
                    slot = slot,
                    days = uiState.days,
                    meals = MEAL_ORDER.filter {
                        when (it) {
                            "breakfast" -> uiState.plan.breakfastEnabled
                            "snack" -> uiState.plan.snackEnabled
                            "lunch" -> uiState.plan.lunchEnabled
                            else -> uiState.plan.dinnerEnabled
                        }
                    },
                    defaultServings = defaultServings,
                    onDismiss = { slotActions = null },
                    onOpenRecipe = {
                        slotActions = null
                        onRecipeClick(slot.recipeId)
                    },
                    onMove = { toDate, toMeal, newServings ->
                        viewModel.moveRecipe(date, mealType, slot, toDate, toMeal, newServings)
                        slotActions = null
                    },
                    onServings = { servings ->
                        viewModel.updateServings(date, mealType, slot, servings)
                        slotActions = null
                    },
                    onRemove = {
                        viewModel.removeRecipe(date, mealType, slot)
                        slotActions = null
                    }
                )
            }

            uiState.shoppingPreview?.let { preview ->
                ShoppingPreviewDialog(
                    state = preview,
                    onDismiss = { viewModel.dismissShoppingPreview() },
                    onAddAllAgain = { viewModel.openShoppingPreview(includeAlreadyAdded = true) },
                    onConfirm = { selected ->
                        viewModel.confirmShoppingImport(selected, userId) { ok -> if (ok) onGoToShoppingList() }
                    }
                )
            }

            uiState.aiSuggest?.let { ai ->
                AiSuggestDialog(
                    state = ai,
                    defaultServings = defaultServings,
                    onDismiss = { viewModel.dismissAiSuggestions() },
                    onRetry = { viewModel.requestAiSuggestions() },
                    onConfirm = { chosen, servings -> viewModel.applyAiSuggestions(chosen, servings) }
                )
            }
        }
    }
}

@Composable
fun DayCard(
    date: LocalDate,
    plan: WeeklyPlan,
    isEditable: Boolean,
    addedKeys: Set<String>,
    onMealClick: (String, LocalDate) -> Unit,
    onRemoveRecipe: (String, LocalDate, MealSlot) -> Unit,
    onSlotClick: (String, LocalDate, MealSlot) -> Unit,
    onSendToBitepal: (List<MealSlot>) -> Unit
) {
    val today = LocalDate.now()
    val isToday = date == today
    // Si registra quello che si è mangiato: il collegamento compare solo per oggi e ieri
    val canSendToBitepal = isToday || date == today.minusDays(1)
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 5.dp),
        shape = MaterialTheme.shapes.medium,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        border = if (isToday) androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            // Giorno: "MER" sopra, numero grande sotto
            Column(Modifier.width(48.dp)) {
                Text(
                    date.format(DateTimeFormatter.ofPattern("EEE", Locale.ITALIAN)).uppercase().take(3),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "${date.dayOfMonth}",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val d = date.toString()
                MEAL_ORDER.filter {
                    when (it) {
                        "breakfast" -> plan.breakfastEnabled
                        "snack" -> plan.snackEnabled
                        "lunch" -> plan.lunchEnabled
                        else -> plan.dinnerEnabled
                    }
                }.forEach { mealType ->
                    val slots = plan.getMealsFor(mealType, d)
                    MealChip(
                        label = mealLabel(mealType),
                        recipes = slots,
                        isEditable = isEditable,
                        modifier = Modifier.fillMaxWidth(),
                        isAdded = { WeeklyPlan.slotKey(mealType, d, it) in addedKeys },
                        onAddClick = { onMealClick(mealType, date) },
                        onRemove = { onRemoveRecipe(mealType, date, it) },
                        onSlotClick = { onSlotClick(mealType, date, it) },
                        onSendToBitepal = if (canSendToBitepal && slots.isNotEmpty()) {
                            { onSendToBitepal(slots) }
                        } else null
                    )
                }
            }
        }
    }
}

@Composable
fun MealChip(
    label: String,
    recipes: List<MealSlot>,
    isEditable: Boolean,
    modifier: Modifier,
    isAdded: (MealSlot) -> Boolean,
    onAddClick: () -> Unit,
    onRemove: (MealSlot) -> Unit,
    onSlotClick: (MealSlot) -> Unit,
    onSendToBitepal: (() -> Unit)? = null
) {
    // Etichetta senza emoji: "☀️ Pranzo" -> "Pranzo"
    val cleanLabel = label.substringAfter(' ', label)
    Row(modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
        Column(Modifier.width(76.dp)) {
            Text(
                cleanLabel,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
            if (onSendToBitepal != null) {
                Row(
                    modifier = Modifier
                        .clickable(onClickLabel = "Manda a Bitepal", onClick = onSendToBitepal)
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Default.Send,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Bitepal",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        Column(Modifier.weight(1f)) {
            if (recipes.isEmpty()) {
                if (isEditable) {
                    Text(
                        "+ aggiungi",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable(onClick = onAddClick).padding(vertical = 2.dp)
                    )
                } else {
                    Text("—", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                recipes.forEach { recipe ->
                    val clickable = isEditable || recipe.recipeId.isNotEmpty()
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                        Column(
                            modifier = Modifier.weight(1f).then(
                                if (clickable) Modifier.clickable { onSlotClick(recipe) } else Modifier
                            )
                        ) {
                            Text(
                                recipe.recipeName,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val extra = buildList {
                                recipe.servings?.let { add("$it pers.") }
                                if (recipe.recipeId.isNotEmpty() && isAdded(recipe)) add("in lista spesa")
                            }
                            if (extra.isNotEmpty()) {
                                Text(
                                    extra.joinToString(" · "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (isEditable) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Rimuovi",
                                modifier = Modifier.size(18.dp).clickable { onRemove(recipe) },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (isEditable) {
                    Text(
                        "+ altro",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable(onClick = onAddClick).padding(vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ServingsDialog(
    title: String,
    initial: Int,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (Int) -> Unit
) {
    var servings by remember { mutableIntStateOf(initial.coerceAtLeast(1)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { ServingsStepper(servings) { servings = it } },
        confirmButton = { TextButton(onClick = { onConfirm(servings) }) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}

@Composable
private fun ServingsStepper(value: Int, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { if (value > 1) onChange(value - 1) }) {
            Icon(Icons.Default.Remove, contentDescription = "Meno")
        }
        Text(
            "$value ${if (value == 1) "persona" else "persone"}",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp)
        )
        FilledTonalIconButton(onClick = { if (value < 50) onChange(value + 1) }) {
            Icon(Icons.Default.Add, contentDescription = "Più")
        }
    }
}

/** Azioni su un piatto già nel menù: apri ricetta, porzioni, sposta, rimuovi. */
@Composable
private fun SlotActionsDialog(
    date: LocalDate,
    mealType: String,
    slot: MealSlot,
    days: List<LocalDate>,
    meals: List<String>,
    defaultServings: Int,
    onDismiss: () -> Unit,
    onOpenRecipe: () -> Unit,
    onMove: (LocalDate, String, Int?) -> Unit,
    onServings: (Int) -> Unit,
    onRemove: () -> Unit
) {
    var servings by remember { mutableIntStateOf(slot.servings ?: defaultServings.coerceAtLeast(1)) }
    var targetDate by remember { mutableStateOf(date) }
    var targetMeal by remember { mutableStateOf(mealType) }
    val moved = targetDate != date || targetMeal != mealType
    val servingsChanged = slot.recipeId.isNotEmpty() && servings != slot.servings

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(slot.recipeName, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (slot.recipeId.isNotEmpty()) {
                    TextButton(onClick = onOpenRecipe, contentPadding = PaddingValues(0.dp)) {
                        Icon(Icons.Default.MenuBook, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Apri la ricetta")
                    }
                    Text("Persone", style = MaterialTheme.typography.labelMedium)
                    ServingsStepper(servings) { servings = it }
                }

                Text("Sposta in", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(days) { d ->
                        FilterChip(
                            selected = d == targetDate,
                            onClick = { targetDate = d },
                            label = { Text(dayShort(d)) }
                        )
                    }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(meals) { m ->
                        FilterChip(
                            selected = m == targetMeal,
                            onClick = { targetMeal = m },
                            label = { Text(mealLabel(m)) }
                        )
                    }
                }

                TextButton(onClick = onRemove, contentPadding = PaddingValues(0.dp)) {
                    Icon(Icons.Default.Delete, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text("Togli dal menù", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = moved || servingsChanged,
                onClick = {
                    if (moved) onMove(targetDate, targetMeal, if (servingsChanged) servings else null)
                    else if (servingsChanged) onServings(servings)
                }
            ) { Text(if (moved) "Sposta" else "Salva") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Chiudi") } }
    )
}

@Composable
fun RecipePickerDialog(
    recipes: List<Recipe>,
    history: Map<String, List<LocalDate>>,
    weekDays: List<LocalDate>,
    onDismiss: () -> Unit,
    onSelect: (Recipe) -> Unit,
    onAddFreeText: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    val today = remember { LocalDate.now() }
    val categories = remember(recipes) { recipes.map { it.category }.filter { it.isNotBlank() }.distinct().sorted() }

    // Più usate in alto, poi quelle con voto più alto, poi in ordine alfabetico
    val sorted = remember(recipes, history) {
        recipes.sortedWith(
            compareByDescending<Recipe> { r -> history[r.id]?.count { !it.isAfter(today) } ?: 0 }
                .thenByDescending { it.rating }
                .thenBy { it.name.lowercase() }
        )
    }
    val filtered = remember(query, category, sorted) {
        sorted.filter { recipe ->
            (category == null || recipe.category == category) &&
                (query.isBlank() ||
                    recipe.name.contains(query, ignoreCase = true) ||
                    recipe.ingredients.any { it.name.contains(query, ignoreCase = true) })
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
                if (categories.size > 1) {
                    Spacer(Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(selected = category == null, onClick = { category = null }, label = { Text("Tutte") })
                        }
                        items(categories) { c ->
                            FilterChip(
                                selected = category == c,
                                onClick = { category = if (category == c) null else c },
                                label = { Text(c) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 380.dp)) {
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
                        val info = recipeUsageInfo(history[recipe.id].orEmpty(), weekDays, today)
                        ListItem(
                            leadingContent = { RecipeThumb(recipe) },
                            headlineContent = { Text(recipe.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                val parts = buildList {
                                    if (recipe.category.isNotBlank()) add(recipe.category)
                                    if (recipe.rating > 0) add("⭐ ${recipe.rating}")
                                }
                                Column {
                                    if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        info.text,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (info.warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            },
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

private data class UsageInfo(val text: String, val warn: Boolean)

/** "già in questa settimana", "fatta 3 giorni fa", "mai fatta"… */
private fun recipeUsageInfo(dates: List<LocalDate>, weekDays: List<LocalDate>, today: LocalDate): UsageInfo {
    if (weekDays.isNotEmpty() && dates.any { it in weekDays }) return UsageInfo("Già in questa settimana", true)
    val past = dates.lastOrNull { !it.isAfter(today) }
    val count = dates.count { !it.isAfter(today) }
    val times = if (count > 1) " · $count volte" else ""
    return when {
        past == null -> {
            val next = dates.firstOrNull { it.isAfter(today) }
            if (next != null) UsageInfo("In programma ${dayShort(next).lowercase()}", false)
            else UsageInfo("Mai fatta", false)
        }
        else -> {
            val days = ChronoUnit.DAYS.between(past, today)
            val text = when (days) {
                0L -> "Fatta oggi"
                1L -> "Fatta ieri"
                else -> "Fatta $days giorni fa"
            }
            UsageInfo(text + times, days < 7)
        }
    }
}

@Composable
private fun RecipeThumb(recipe: Recipe) {
    val shape = RoundedCornerShape(8.dp)
    if (recipe.imageUrl.isNotBlank()) {
        coil.compose.AsyncImage(
            model = remember(recipe.imageUrl) { com.seren.foodmanager.utils.RecipeImage.model(recipe.imageUrl) },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(44.dp).clip(shape)
        )
    } else {
        Box(
            modifier = Modifier.size(44.dp).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.Restaurant, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

/** Anteprima degli ingredienti da portare nella lista della spesa. */
@Composable
private fun ShoppingPreviewDialog(
    state: ShoppingPreviewState,
    onDismiss: () -> Unit,
    onAddAllAgain: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    val preview = state.preview
    var selected by remember(preview) { mutableStateOf(preview?.items?.map { it.key }?.toSet() ?: emptySet()) }

    AlertDialog(
        onDismissRequest = { if (!state.isLoading) onDismiss() },
        title = { Text("Aggiungi alla spesa") },
        text = {
            when {
                state.isLoading -> Box(Modifier.fillMaxWidth().height(120.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                state.error != null -> Text(state.error)
                preview == null -> Text("Nessun dato.")
                preview.items.isEmpty() -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (preview.alreadyAddedCount > 0) {
                        Text("Tutti i piatti di questa settimana sono già nella lista della spesa.")
                        Text(
                            "Se vuoi, puoi aggiungerli di nuovo: le quantità verranno sommate a quelle già in lista.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Text("In questa settimana non ci sono ricette con ingredienti da aggiungere.")
                    }
                }
                else -> Column {
                    val headline = buildString {
                        append(if (preview.dishCount == 1) "1 piatto" else "${preview.dishCount} piatti")
                        append(if (state.includeAlreadyAdded) " (tutti, anche quelli già aggiunti)" else " nuovi")
                        if (!state.includeAlreadyAdded && preview.alreadyAddedCount > 0) append(" · ${preview.alreadyAddedCount} già in lista")
                    }
                    Text(headline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Togli la spunta a quello che hai già in casa.", style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(onClick = { selected = preview.items.map { it.key }.toSet() }) { Text("Tutti") }
                        TextButton(onClick = { selected = emptySet() }) { Text("Nessuno") }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(preview.items, key = { it.key }) { item ->
                            val checked = item.key in selected
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selected = if (checked) selected - item.key else selected + item.key }
                                    .padding(vertical = 2.dp)
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { selected = if (it) selected + item.key else selected - item.key })
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (item.quantity.isNotBlank()) "${item.name} · ${item.quantity}" else item.name,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        item.recipes.joinToString(", "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                state.isLoading || state.error != null || preview == null -> {}
                preview.items.isEmpty() -> if (preview.alreadyAddedCount > 0) {
                    TextButton(onClick = onAddAllAgain) { Text("Aggiungi di nuovo") }
                }
                else -> TextButton(onClick = { onConfirm(selected) }) {
                    Text(if (selected.isEmpty()) "Ho già tutto" else "Aggiungi (${selected.size})")
                }
            }
        },
        dismissButton = {
            if (!state.isLoading) TextButton(onClick = onDismiss) { Text(if (state.error != null) "Chiudi" else "Annulla") }
        }
    )
}

/** Proposte dell'IA per i pasti vuoti: si possono togliere prima di inserirle. */
@Composable
private fun AiSuggestDialog(
    state: AiSuggestState,
    defaultServings: Int,
    onDismiss: () -> Unit,
    onRetry: () -> Unit,
    onConfirm: (List<MenuSuggestion>, Int) -> Unit
) {
    var selected by remember(state.suggestions) { mutableStateOf(state.suggestions.indices.toSet()) }
    var servings by remember { mutableIntStateOf(defaultServings.coerceAtLeast(1)) }

    AlertDialog(
        onDismissRequest = { if (!state.isLoading) onDismiss() },
        title = { Text("✨ Riempi i pasti vuoti") },
        text = {
            when {
                state.isLoading -> Column(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Scelgo tra le vostre ricette…")
                }
                state.error != null -> Text(state.error)
                else -> Column {
                    Text(
                        "Proposte scelte tra le vostre ricette, evitando quelle fatte da poco. Togli la spunta a quelle che non vuoi.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(state.suggestions.size) { i ->
                            val s = state.suggestions[i]
                            val checked = i in selected
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selected = if (checked) selected - i else selected + i }
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { selected = if (it) selected + i else selected - i })
                                Column(Modifier.weight(1f)) {
                                    Text("${dayShort(s.date)} · ${mealLabel(s.mealType)}", style = MaterialTheme.typography.labelSmall)
                                    Text(s.recipe.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Persone", style = MaterialTheme.typography.labelMedium)
                    ServingsStepper(servings) { servings = it }
                }
            }
        },
        confirmButton = {
            if (!state.isLoading && state.error == null) {
                TextButton(
                    enabled = selected.isNotEmpty(),
                    onClick = { onConfirm(selected.sorted().map { state.suggestions[it] }, servings) }
                ) { Text("Inserisci (${selected.size})") }
            }
        },
        dismissButton = {
            if (!state.isLoading) {
                Row {
                    TextButton(onClick = onRetry) { Text("Altre proposte") }
                    TextButton(onClick = onDismiss) { Text("Chiudi") }
                }
            }
        }
    )
}
