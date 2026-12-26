package com.seren.foodmanager.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.model.RecipeIngredient
import com.seren.foodmanager.data.repository.RecipeRepository
import com.seren.foodmanager.ui.viewmodel.RecipesViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import androidx.lifecycle.viewModelScope
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip

import androidx.activity.compose.BackHandler

// Inline ViewModel for recipe detail
@HiltViewModel
class RecipeDetailViewModel @Inject constructor(
    private val repository: RecipeRepository,
    private val menuRepository: com.seren.foodmanager.data.repository.MenuRepository,
    private val imageRepository: com.seren.foodmanager.data.repository.ImageRepository,
    private val settingsRepository: com.seren.foodmanager.data.repository.SettingsRepository
) : androidx.lifecycle.ViewModel() {
    private val _recipe = kotlinx.coroutines.flow.MutableStateFlow<Recipe?>(null)
    val recipe: StateFlow<Recipe?> = _recipe

    /** Pasti attivi nelle impostazioni, nell'ordine della giornata. */
    val enabledMeals: StateFlow<List<String>> = kotlinx.coroutines.flow.combine(
        settingsRepository.breakfastEnabledFlow,
        settingsRepository.snackEnabledFlow,
        settingsRepository.lunchEnabledFlow,
        settingsRepository.dinnerEnabledFlow
    ) { b, s, l, d ->
        buildList {
            if (b) add("breakfast")
            if (l) add("lunch")
            if (s) add("snack")
            if (d) add("dinner")
        }.ifEmpty { listOf("lunch", "dinner") }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("lunch", "dinner"))

    private var loadJob: kotlinx.coroutines.Job? = null

    fun loadRecipe(id: String, familyId: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            kotlinx.coroutines.flow.combine(
                repository.getRecipe(familyId, id),
                menuRepository.getMenuHistory(familyId)
            ) { recipe, plans ->
                if (recipe == null) return@combine null

                val count = plans.sumOf { plan ->
                    if (plan.status != com.seren.foodmanager.data.model.WeekStatus.PLANNING) {
                        val fromLists = listOf(plan.breakfastList, plan.snackList, plan.lunchList, plan.dinnerList).sumOf { mealMap ->
                            mealMap.values.sumOf { slots ->
                                slots.count { it.recipeId == id }
                            }
                        }
                        val fromLegacy = listOf(plan.breakfastSlots, plan.snackSlots, plan.lunchSlots, plan.dinnerSlots).sumOf { slotMap ->
                            slotMap.values.count { it.recipeId == id }
                        }
                        fromLists + fromLegacy
                    } else 0
                }
                recipe.copy(usageCount = count)
            }.collect { _recipe.value = it }
        }
    }

    /**
     * Salva la ricetta. Chi l'ha creata e quando restano quelli originali:
     * vengono impostati solo per una ricetta nuova.
     */
    fun saveRecipe(recipe: Recipe, familyId: String, userId: String) {
        viewModelScope.launch {
            // Save new ingredients to settings
            val currentIngredients = settingsRepository.ingredientsFlow.first()
            recipe.ingredients.forEach { ing ->
                val cleanName = ing.name.trim().replaceFirstChar { char -> char.uppercase() }
                if (cleanName.isNotBlank() && !currentIngredients.any { it.equals(cleanName, ignoreCase = true) }) {
                    settingsRepository.addIngredient(cleanName)
                }
            }
            // Categoria nuova scritta a mano: la aggiungo all'elenco
            val cat = recipe.category.trim()
            if (cat.isNotBlank() && settingsRepository.categoriesFlow.first().none { it.equals(cat, ignoreCase = true) }) {
                settingsRepository.addCategory(cat)
            }

            val id = recipe.id.ifEmpty { UUID.randomUUID().toString() }
            val currentNickname = settingsRepository.nicknameFlow.first()
            val currentName = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.displayName ?: ""
            val authorN = recipe.authorName.ifEmpty { currentName }
            val authorNick = recipe.authorNickname.ifEmpty { currentNickname ?: "" }

            repository.saveRecipe(recipe.copy(
                id = id,
                familyId = familyId,
                createdBy = recipe.createdBy.ifEmpty { userId },
                authorName = authorN,
                authorNickname = authorNick,
                createdAt = if (recipe.createdAt == 0L) System.currentTimeMillis() else recipe.createdAt
            ))
        }
    }

    fun deleteRecipe(familyId: String, id: String) {
        viewModelScope.launch {
            repository.deleteRecipe(familyId, id)
        }
    }

    /** Mette la ricetta nel menù del giorno e pasto scelti (anche in una settimana non ancora aperta). */
    fun addToMenu(recipe: Recipe, familyId: String, date: java.time.LocalDate, mealType: String, servings: Int, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = runCatching {
                val firstDay = settingsRepository.firstDayOfWeekFlow.first()
                val weekFields = java.time.temporal.WeekFields.of(java.time.DayOfWeek.of(firstDay), 4)
                val week = date.get(weekFields.weekOfWeekBasedYear())
                val year = date.get(weekFields.weekBasedYear())
                val plan = menuRepository.getWeeklyPlan(familyId, year, week).first()
                    ?: error("Settimana non trovata")
                menuRepository.assignRecipe(plan, date.toString(), mealType, recipe.id, recipe.name, servings)
            }.isSuccess
            onDone(ok)
        }
    }

    fun uploadImage(uri: Uri, onUrlReady: (String) -> Unit, onError: (String) -> Unit) {
        viewModelScope.launch {
            val tempId = UUID.randomUUID().toString()
            imageRepository.uploadRecipeImage(tempId, uri)
                .onSuccess { url ->
                    onUrlReady(url)
                }
                .onFailure { e ->
                    onError(e.message ?: "Errore durante il caricamento dell'immagine")
                }
        }
    }
}

/** Valori del modulo di modifica, come li scrive l'utente. */
data class RecipeForm(
    val name: String = "",
    val category: String = "",
    val servings: String = "2",
    val prepTime: String = "",
    val instructions: String = "",
    val ingredients: List<RecipeIngredient> = emptyList(),
    val imageUrl: String = "",
    val rating: Int = 0,
    val calories: String = "",
    val carbs: String = "",
    val fats: String = "",
    val proteins: String = "",
    val nutritionalIndex: Int = 0,
    val notes: String = ""
) {
    /** Applica il modulo alla ricetta originale, così tag, autore e data di creazione restano com'erano. */
    fun toRecipe(base: Recipe?): Recipe = (base ?: Recipe()).copy(
        name = name.trim(),
        category = category.trim(),
        servings = servings.toIntOrNull()?.takeIf { it > 0 } ?: 2,
        prepTimeMinutes = prepTime.toIntOrNull() ?: 0,
        instructions = instructions,
        ingredients = ingredients.filter { it.name.isNotBlank() },
        imageUrl = imageUrl,
        rating = rating,
        calories = calories.toIntOrNull() ?: 0,
        carbohydrates = carbs.replace(",", ".").toFloatOrNull() ?: 0f,
        fats = fats.replace(",", ".").toFloatOrNull() ?: 0f,
        proteins = proteins.replace(",", ".").toFloatOrNull() ?: 0f,
        nutritionalIndex = nutritionalIndex,
        notes = notes.trim()
    )

    companion object {
        private fun num(f: Float) = if (f == 0f) "" else f.toString()
        fun from(r: Recipe?): RecipeForm = if (r == null) RecipeForm() else RecipeForm(
            name = r.name,
            category = r.category,
            servings = r.servings.toString(),
            prepTime = if (r.prepTimeMinutes > 0) r.prepTimeMinutes.toString() else "",
            instructions = r.instructions,
            ingredients = r.ingredients,
            imageUrl = r.imageUrl,
            rating = r.rating,
            calories = if (r.calories > 0) r.calories.toString() else "",
            carbs = num(r.carbohydrates),
            fats = num(r.fats),
            proteins = num(r.proteins),
            nutritionalIndex = r.nutritionalIndex,
            notes = r.notes
        )
    }
}

private val MEAL_LABELS = mapOf(
    "breakfast" to "Colazione",
    "snack" to "Spuntino",
    "lunch" to "Pranzo",
    "dinner" to "Cena"
)

private fun dayLabel(date: java.time.LocalDate): String {
    val today = java.time.LocalDate.now()
    return when (date) {
        today -> "Oggi"
        today.plusDays(1) -> "Domani"
        else -> date.format(java.time.format.DateTimeFormatter.ofPattern("EEE d", java.util.Locale.ITALIAN))
            .replaceFirstChar { it.uppercase() }
    }
}

/** Sposta un elemento della lista in un'altra posizione. */
fun <T> List<T>.moveItem(from: Int, to: Int): List<T> {
    if (from !in indices || to !in indices) return this
    return toMutableList().also { it.add(to, it.removeAt(from)) }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun RecipeDetailScreen(
    recipeId: String?,   // null = new recipe
    familyId: String,
    userId: String,
    viewModel: RecipeDetailViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onAddToShoppingList: ((Recipe) -> Unit)? = null,
    myFamilyId: String? = null,
    isFriendRecipe: Boolean = false
) {
    val existingRecipe by viewModel.recipe.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current

    // Determine initial mode: edit mode if creating new, view mode if opening existing
    var isEditMode by remember(recipeId) { mutableStateOf(recipeId == null) }
    // Copia della ricetta presa quando si entra in modifica: gli aggiornamenti dal cloud
    // che arrivano mentre si scrive non azzerano più il modulo.
    var editSnapshot by remember(recipeId) { mutableStateOf<Recipe?>(null) }

    LaunchedEffect(recipeId, familyId) {
        if (recipeId != null) viewModel.loadRecipe(recipeId, familyId)
    }

    val formSource = if (isEditMode) editSnapshot else existingRecipe
    var form by remember(formSource) { mutableStateOf(RecipeForm.from(formSource)) }
    val isDirty = isEditMode && form != RecipeForm.from(formSource)

    var displayedServings by remember(existingRecipe?.servings) { mutableIntStateOf(existingRecipe?.servings ?: 2) }

    var isUploadingImage by remember { mutableStateOf(false) }
    var uploadError by remember { mutableStateOf<String?>(null) }

    var showDiscardDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showShoppingSheet by remember { mutableStateOf(false) }
    var showMenuDialog by remember { mutableStateOf(false) }
    var showCooking by remember { mutableStateOf(false) }

    fun startEditing() {
        editSnapshot = existingRecipe
        isEditMode = true
    }

    fun leaveEditing() {
        if (recipeId == null) onNavigateBack() else isEditMode = false
    }

    /** Indietro durante la modifica: se ci sono modifiche chiede prima conferma. */
    fun requestExitEdit() {
        if (isDirty) showDiscardDialog = true else leaveEditing()
    }

    BackHandler(enabled = isEditMode && !isFriendRecipe) { requestExitEdit() }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            isUploadingImage = true
            uploadError = null
            viewModel.uploadImage(
                uri = uri,
                onUrlReady = { url ->
                    form = form.copy(imageUrl = url)
                    isUploadingImage = false
                },
                onError = { errorMsg ->
                    uploadError = errorMsg
                    isUploadingImage = false
                    android.widget.Toast.makeText(context, "Errore foto: $errorMsg", android.widget.Toast.LENGTH_LONG).show()
                }
            )
        }
    }

    val settingsViewModel: com.seren.foodmanager.ui.viewmodel.SettingsViewModel = hiltViewModel()
    val categories by settingsViewModel.categories.collectAsState()
    val existingIngredients by settingsViewModel.ingredients.collectAsState()
    var menuExpanded by remember { mutableStateOf(false) }

    // Ingredienti ricalcolati sulle porzioni scelte
    val scaledIngredients = remember(existingRecipe, displayedServings) {
        val originalServings = existingRecipe?.servings ?: 2
        existingRecipe?.ingredients?.map { ing ->
            ing.copy(quantity = scaleQuantity(ing.quantity, originalServings, displayedServings))
        } ?: emptyList()
    }

    // ── Modalità cucina: schermata a parte, a tutto schermo ──
    val cookingRecipe = existingRecipe
    if (showCooking && cookingRecipe != null) {
        CookingModeScreen(
            recipe = cookingRecipe,
            servings = displayedServings,
            ingredients = scaledIngredients,
            onClose = { showCooking = false }
        )
        return
    }

    if (showDiscardDialog) {
        AlertDialog(
            onDismissRequest = { showDiscardDialog = false },
            title = { Text("Scartare le modifiche?") },
            text = { Text("Le modifiche non salvate andranno perse.") },
            confirmButton = {
                TextButton(onClick = { showDiscardDialog = false; leaveEditing() }) {
                    Text("Scarta", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardDialog = false }) { Text("Continua a modificare") }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            icon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Eliminare la ricetta?") },
            text = { Text("\"${existingRecipe?.name ?: ""}\" verrà eliminata per tutta la famiglia.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    recipeId?.let { viewModel.deleteRecipe(familyId, it) }
                    onNavigateBack()
                }) { Text("Elimina", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Annulla") } }
        )
    }

    if (showShoppingSheet && existingRecipe != null && onAddToShoppingList != null) {
        ShoppingPickSheet(
            ingredients = scaledIngredients,
            servings = displayedServings,
            onDismiss = { showShoppingSheet = false },
            onConfirm = { chosen ->
                showShoppingSheet = false
                val r = existingRecipe ?: return@ShoppingPickSheet
                onAddToShoppingList(r.copy(ingredients = chosen, servings = displayedServings))
            }
        )
    }

    if (showMenuDialog && existingRecipe != null) {
        val meals by viewModel.enabledMeals.collectAsState()
        AddToMenuDialog(
            meals = meals,
            initialServings = displayedServings,
            onDismiss = { showMenuDialog = false },
            onConfirm = { date, meal, servings ->
                showMenuDialog = false
                val r = existingRecipe ?: return@AddToMenuDialog
                viewModel.addToMenu(r, familyId, date, meal, servings) { ok ->
                    val msg = if (ok) "Aggiunta al menù: ${dayLabel(date)}, ${MEAL_LABELS[meal]?.lowercase()}"
                    else "Non sono riuscito ad aggiungerla al menù"
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (recipeId == null) "Nuova Ricetta" else if (isEditMode) "Modifica Ricetta" else "Dettaglio Ricetta") },
                navigationIcon = {
                    IconButton(onClick = { if (isEditMode && !isFriendRecipe) requestExitEdit() else onNavigateBack() }) {
                        Icon(Icons.Default.ArrowBack, "Indietro")
                    }
                },
                actions = {
                    if (isEditMode && !isFriendRecipe) {
                        IconButton(onClick = {
                            if (form.name.isBlank()) {
                                android.widget.Toast.makeText(context, "Scrivi il nome della ricetta", android.widget.Toast.LENGTH_SHORT).show()
                                return@IconButton
                            }
                            if (isUploadingImage) {
                                android.widget.Toast.makeText(context, "Attendi il caricamento della foto", android.widget.Toast.LENGTH_SHORT).show()
                                return@IconButton
                            }
                            // Parto dalla ricetta più recente, così non perdo campi che il modulo non mostra
                            val base = existingRecipe ?: editSnapshot
                            val recipe = form.toRecipe(base).copy(id = recipeId ?: "")
                            viewModel.saveRecipe(recipe, familyId, userId)
                            leaveEditing()
                        }) {
                            Icon(Icons.Default.Check, "Salva")
                        }
                    } else if (!isFriendRecipe) {
                        if (onAddToShoppingList != null && recipeId != null) {
                            IconButton(onClick = { if (existingRecipe != null) showShoppingSheet = true }) {
                                Icon(Icons.Default.ShoppingCart, "Aggiungi alla spesa")
                            }
                        }
                        Box {
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(Icons.Default.MoreVert, "Opzioni")
                            }
                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Modifica") },
                                    onClick = {
                                        menuExpanded = false
                                        startEditing()
                                    },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Aggiungi al menù") },
                                    onClick = { menuExpanded = false; showMenuDialog = true },
                                    leadingIcon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Modalità cucina") },
                                    onClick = { menuExpanded = false; showCooking = true },
                                    leadingIcon = { Icon(Icons.Default.Restaurant, contentDescription = null) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Elimina", color = MaterialTheme.colorScheme.error) },
                                    onClick = { menuExpanded = false; showDeleteDialog = true },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (isEditMode && !isFriendRecipe) {
            RecipeEditForm(
                form = form,
                onChange = { form = it },
                categories = categories,
                existingIngredients = existingIngredients,
                isUploadingImage = isUploadingImage,
                uploadError = uploadError,
                onPickImage = { imagePicker.launch("image/*") },
                modifier = Modifier.padding(padding)
            )
        } else if (existingRecipe == null) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
        val r = existingRecipe!!
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (r.imageUrl.isNotBlank()) {
                item {
                    AsyncImage(
                        model = remember(r.imageUrl) { com.seren.foodmanager.utils.RecipeImage.model(r.imageUrl) },
                        contentDescription = "Foto Ricetta",
                        modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(8.dp)),
                        contentScale = ContentScale.Crop
                    )
                }
            }
            item {
                Text(r.name, style = MaterialTheme.typography.displayLarge)
                if (r.category.isNotBlank()) {
                    Text(r.category.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                }
                if (r.authorNickname.isNotBlank() || r.authorName.isNotBlank()) {
                    var showFullName by remember { mutableStateOf(false) }
                    val nameToShow = if (showFullName) {
                        r.authorName.ifBlank { r.authorNickname }
                    } else {
                        r.authorNickname.ifBlank { r.authorName }
                    }
                    if (nameToShow.isNotBlank()) {
                        Text(
                            text = "Censita da: $nameToShow",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(top = 4.dp)
                                .clickable { showFullName = !showFullName }
                        )
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min).padding(bottom = 8.dp)) {
                    ElevatedCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        Row(
                            modifier = Modifier.padding(vertical = 8.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            IconButton(
                                onClick = { if (displayedServings > 1) displayedServings-- },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Text("-", style = MaterialTheme.typography.titleLarge)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text("Porzioni", style = MaterialTheme.typography.labelMedium)
                                Text(displayedServings.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            IconButton(
                                onClick = { displayedServings++ },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Text("+", style = MaterialTheme.typography.titleLarge)
                            }
                        }
                    }
                    if (r.prepTimeMinutes > 0) {
                        ElevatedCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            Column(modifier = Modifier.padding(12.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text("Tempo", style = MaterialTheme.typography.labelMedium)
                                Text("${r.prepTimeMinutes} min", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = { showCooking = true },
                        modifier = Modifier.weight(1f),
                        shape = androidx.compose.foundation.shape.CircleShape
                    ) {
                        Icon(Icons.Default.Restaurant, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Cucina")
                    }
                    if (!isFriendRecipe) {
                        FilledTonalButton(
                            onClick = { showMenuDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = androidx.compose.foundation.shape.CircleShape
                        ) {
                            Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Al menù")
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        com.seren.foodmanager.utils.BitepalSender.send(
                            context,
                            com.seren.foodmanager.utils.BitepalText.forRecipe(r)
                        )
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    shape = androidx.compose.foundation.shape.CircleShape
                ) {
                    Icon(Icons.Default.Send, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Manda a Bitepal (1 persona)")
                }
            }
            val hasNutrition = r.calories > 0 || r.carbohydrates > 0f || r.fats > 0f || r.proteins > 0f || r.nutritionalIndex > 0
            if (hasNutrition) {
                item {
                    val nutritionalIndex = r.nutritionalIndex
                    ElevatedCard(
                        modifier = Modifier.padding(top = 8.dp)
                    ) {
                        Column(Modifier.padding(12.dp).fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Text("Valori nutrizionali per porzione", style = MaterialTheme.typography.labelMedium)
                                if (nutritionalIndex > 0) {
                                    Surface(
                                        color = when {
                                            nutritionalIndex >= 8 -> MaterialTheme.colorScheme.tertiaryContainer
                                            nutritionalIndex >= 5 -> MaterialTheme.colorScheme.secondaryContainer
                                            else -> MaterialTheme.colorScheme.errorContainer
                                        },
                                        shape = androidx.compose.foundation.shape.CircleShape
                                    ) {
                                        Text(
                                            "Indice: $nutritionalIndex/10",
                                            Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = when {
                                                nutritionalIndex >= 8 -> MaterialTheme.colorScheme.onTertiaryContainer
                                                nutritionalIndex >= 5 -> MaterialTheme.colorScheme.onSecondaryContainer
                                                else -> MaterialTheme.colorScheme.onErrorContainer
                                            },
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
                                NutriItem("Calorie", "${r.calories}kcal")
                                NutriItem("Carbo", "${r.carbohydrates}g")
                                NutriItem("Grassi", "${r.fats}g")
                                NutriItem("Prot", "${r.proteins}g")
                            }
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Voto: ")
                    Text(if (r.rating > 0) "${r.rating}/10" else "non ancora votata", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
            if (r.usageCount > 0) {
                item {
                    Text(
                        if (r.usageCount == 1) "Inserita nel menù 1 volta" else "Inserita nel menù ${r.usageCount} volte",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            if (r.notes.isNotBlank()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Text("📝 Note", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            Spacer(Modifier.height(4.dp))
                            Text(r.notes, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    }
                }
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Text("Ingredienti", style = MaterialTheme.typography.headlineSmall)
            }
            itemsIndexed(scaledIngredients) { _, ingredient ->
                val quantityText = if (ingredient.quantity.isNotBlank() && ingredient.quantity != "0") "${ingredient.quantity} ${ingredient.unit}" else ""
                ListItem(
                    headlineContent = { Text(ingredient.name.replaceFirstChar { it.uppercase() }) },
                    trailingContent = if (quantityText.isNotBlank()) { { Text(quantityText, fontWeight = FontWeight.Bold) } } else null,
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                )
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Text("Procedimento", style = MaterialTheme.typography.headlineSmall)
            }
            item {
                Text(
                    text = r.instructions.ifBlank { "Nessun procedimento specificato." },
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            if (isFriendRecipe) {
                item {
                    Button(
                        onClick = {
                            val recipeToSave = r.copy(
                                id = "",
                                usageCount = 0,
                                createdBy = "",
                                createdAt = System.currentTimeMillis()
                            )
                            viewModel.saveRecipe(recipeToSave, myFamilyId ?: familyId, userId)
                            android.widget.Toast.makeText(context, "Ricetta aggiunta!", android.widget.Toast.LENGTH_SHORT).show()
                            onNavigateBack()
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        shape = androidx.compose.foundation.shape.CircleShape
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Aggiungi alle mie ricette")
                    }
                }
            }
        }
        }
    }
}

/** Modulo di modifica / nuova ricetta. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RecipeEditForm(
    form: RecipeForm,
    onChange: (RecipeForm) -> Unit,
    categories: List<String>,
    existingIngredients: List<String>,
    isUploadingImage: Boolean,
    uploadError: String?,
    onPickImage: () -> Unit,
    modifier: Modifier = Modifier
) {
    val numberKeyboard = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
    val decimalKeyboard = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            if (form.imageUrl.isNotBlank()) {
                Box {
                    AsyncImage(
                        model = remember(form.imageUrl) { com.seren.foodmanager.utils.RecipeImage.model(form.imageUrl) },
                        contentDescription = "Foto Ricetta",
                        modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(8.dp)).clickable { onPickImage() },
                        contentScale = ContentScale.Crop
                    )
                    Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (com.seren.foodmanager.utils.RecipeImage.isEmbedded(form.imageUrl)) {
                            val scope = rememberCoroutineScope()
                            var rotating by remember { mutableStateOf(false) }
                            val latestForm by rememberUpdatedState(form)
                            FilledTonalIconButton(
                                enabled = !rotating,
                                onClick = {
                                    val startUrl = form.imageUrl
                                    rotating = true
                                    scope.launch {
                                        val rotated = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                            com.seren.foodmanager.utils.RecipeImage.rotate(startUrl)
                                        }
                                        if (rotated != null && latestForm.imageUrl == startUrl) onChange(latestForm.copy(imageUrl = rotated))
                                        rotating = false
                                    }
                                }
                            ) { Icon(Icons.Default.RotateRight, "Ruota foto") }
                        }
                        FilledTonalIconButton(onClick = onPickImage) { Icon(Icons.Default.Edit, "Cambia foto") }
                        FilledTonalIconButton(onClick = { onChange(form.copy(imageUrl = "")) }) { Icon(Icons.Default.Delete, "Rimuovi foto") }
                    }
                }
            } else {
                OutlinedButton(onClick = onPickImage, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.PhotoCamera, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isUploadingImage) "Caricamento in corso..." else "Aggiungi foto")
                }
            }
            if (isUploadingImage && form.imageUrl.isNotBlank()) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
            }
            if (uploadError != null) {
                Text(text = uploadError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item {
            OutlinedTextField(
                value = form.name, onValueChange = { onChange(form.copy(name = it)) },
                label = { Text("Nome ricetta *") }, modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        }
        item {
            CategoryField(category = form.category, categories = categories, onChange = { onChange(form.copy(category = it)) })
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(value = form.servings, onValueChange = { onChange(form.copy(servings = it.filter(Char::isDigit))) },
                    label = { Text("Porzioni") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = numberKeyboard)
                OutlinedTextField(value = form.prepTime, onValueChange = { onChange(form.copy(prepTime = it.filter(Char::isDigit))) },
                    label = { Text("Tempo (min)") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = numberKeyboard)
            }
        }
        item {
            Text("Valori nutrizionali (stima x porzione)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = form.calories, onValueChange = { onChange(form.copy(calories = it)) },
                    label = { Text("Kcal") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = numberKeyboard)
                OutlinedTextField(value = form.carbs, onValueChange = { onChange(form.copy(carbs = it)) },
                    label = { Text("Carbo") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = decimalKeyboard)
                OutlinedTextField(value = form.fats, onValueChange = { onChange(form.copy(fats = it)) },
                    label = { Text("Grassi") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = decimalKeyboard)
                OutlinedTextField(value = form.proteins, onValueChange = { onChange(form.copy(proteins = it)) },
                    label = { Text("Proteine") }, modifier = Modifier.weight(1f), singleLine = true, keyboardOptions = decimalKeyboard)
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Text("Indice Nutrizionale: ${form.nutritionalIndex}/10", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Slider(
                    value = form.nutritionalIndex.toFloat(),
                    onValueChange = { onChange(form.copy(nutritionalIndex = it.toInt())) },
                    valueRange = 0f..10f,
                    steps = 9,
                    modifier = Modifier.weight(2f)
                )
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Voto: ")
                Slider(
                    value = form.rating.toFloat(),
                    onValueChange = { onChange(form.copy(rating = it.toInt())) },
                    valueRange = 0f..10f,
                    steps = 9,
                    modifier = Modifier.weight(1f)
                )
                Text(form.rating.toString(), modifier = Modifier.padding(start = 8.dp))
            }
        }
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Ingredienti", style = MaterialTheme.typography.headlineSmall)
        }
        itemsIndexed(form.ingredients) { idx, ingredient ->
            val list = form.ingredients
            IngredientRow(
                ingredient = ingredient,
                existingIngredients = existingIngredients,
                onUpdate = { updated -> onChange(form.copy(ingredients = list.toMutableList().also { it[idx] = updated })) },
                onDelete = { onChange(form.copy(ingredients = list.toMutableList().also { it.removeAt(idx) })) },
                onMoveUp = if (idx > 0) { { onChange(form.copy(ingredients = list.moveItem(idx, idx - 1))) } } else null,
                onMoveDown = if (idx < list.lastIndex) { { onChange(form.copy(ingredients = list.moveItem(idx, idx + 1))) } } else null
            )
        }
        item {
            OutlinedButton(
                onClick = { onChange(form.copy(ingredients = form.ingredients + RecipeIngredient())) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(8.dp))
                Text("Aggiungi ingrediente")
            }
        }
        item {
            Spacer(modifier = Modifier.height(8.dp))
            Text("Procedimento", style = MaterialTheme.typography.headlineSmall)
        }
        item {
            OutlinedTextField(
                value = form.instructions, onValueChange = { onChange(form.copy(instructions = it)) },
                label = { Text("Scrivi le istruzioni, un passo per riga...") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp),
                minLines = 5
            )
        }
        item {
            OutlinedTextField(
                value = form.notes, onValueChange = { onChange(form.copy(notes = it)) },
                label = { Text("Note personali") },
                placeholder = { Text("Varianti, consigli, \"la prossima volta meno sale\"...") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )
        }
    }
}

/** Categoria: si sceglie dall'elenco oppure se ne scrive una nuova. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryField(category: String, categories: List<String>, onChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val options = remember(category, categories) {
        val typed = category.trim()
        if (typed.isBlank() || categories.any { it.equals(typed, ignoreCase = true) }) categories
        else categories.filter { it.contains(typed, ignoreCase = true) }
    }
    val isNew = category.isNotBlank() && categories.none { it.equals(category.trim(), ignoreCase = true) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = category,
            onValueChange = { onChange(it); expanded = true },
            label = { Text("Categoria") },
            supportingText = if (isNew) { { Text("Nuova categoria: verrà aggiunta all'elenco") } } else null,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor()
        )
        if (options.isNotEmpty()) {
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                options.forEach { cat ->
                    DropdownMenuItem(text = { Text(cat) }, onClick = { onChange(cat); expanded = false })
                }
            }
        }
    }
}

/** Scelta degli ingredienti da mandare alla spesa: si tolgono quelli che si hanno già. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShoppingPickSheet(
    ingredients: List<RecipeIngredient>,
    servings: Int,
    onDismiss: () -> Unit,
    onConfirm: (List<RecipeIngredient>) -> Unit
) {
    var selected by remember(ingredients) { mutableStateOf(ingredients.indices.toSet()) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text("Cosa ti serve?", style = MaterialTheme.typography.titleLarge)
            Text(
                "Per $servings porzioni. Togli la spunta a quello che hai già in casa.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { selected = ingredients.indices.toSet() }) { Text("Tutti") }
                TextButton(onClick = { selected = emptySet() }) { Text("Nessuno") }
            }
            LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 420.dp)) {
                itemsIndexed(ingredients) { idx, ing ->
                    val checked = idx in selected
                    Row(
                        Modifier.fillMaxWidth()
                            .clickable { selected = if (checked) selected - idx else selected + idx }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { selected = if (it) selected + idx else selected - idx })
                        Text(ing.name.replaceFirstChar { it.uppercase() }, modifier = Modifier.weight(1f))
                        val qty = listOf(ing.quantity, ing.unit).filter { it.isNotBlank() }.joinToString(" ")
                        if (qty.isNotBlank()) Text(qty, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Button(
                onClick = { onConfirm(ingredients.filterIndexed { i, _ -> i in selected }) },
                enabled = selected.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                shape = androidx.compose.foundation.shape.CircleShape
            ) {
                Icon(Icons.Default.ShoppingCart, null)
                Spacer(Modifier.width(8.dp))
                Text(if (selected.size == 1) "Aggiungi 1 ingrediente" else "Aggiungi ${selected.size} ingredienti")
            }
        }
    }
}

/** Scelta di giorno, pasto e persone per mettere la ricetta nel menù. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AddToMenuDialog(
    meals: List<String>,
    initialServings: Int,
    onDismiss: () -> Unit,
    onConfirm: (java.time.LocalDate, String, Int) -> Unit
) {
    val today = remember { java.time.LocalDate.now() }
    val days = remember(today) { (0L until 14L).map { today.plusDays(it) } }
    var day by remember { mutableStateOf(today) }
    var meal by remember(meals) { mutableStateOf(if ("dinner" in meals) "dinner" else meals.first()) }
    var servings by remember { mutableIntStateOf(initialServings.coerceAtLeast(1)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Aggiungi al menù") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Giorno", style = MaterialTheme.typography.labelLarge)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(days.size) { i ->
                        val d = days[i]
                        FilterChip(selected = d == day, onClick = { day = d }, label = { Text(dayLabel(d)) })
                    }
                }
                Text("Pasto", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    meals.forEach { m ->
                        FilterChip(selected = m == meal, onClick = { meal = m }, label = { Text(MEAL_LABELS[m] ?: m) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Persone", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { if (servings > 1) servings-- }) { Text("-", style = MaterialTheme.typography.titleLarge) }
                    Text(servings.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    IconButton(onClick = { servings++ }) { Text("+", style = MaterialTheme.typography.titleLarge) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(day, meal, servings) }) { Text("Aggiungi") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } }
    )
}

/** Divide il procedimento in passi: uno per riga, oppure per frase se è tutto su una riga. */
fun splitSteps(instructions: String): List<String> {
    val numbering = Regex("^\\s*(\\d+\\s*[.)\\-:]|[-•*])\\s*")
    val lines = instructions.lines().map { it.replace(numbering, "").trim() }.filter { it.isNotBlank() }
    if (lines.size > 1) return lines
    val single = lines.firstOrNull() ?: return emptyList()
    return single.split(Regex("(?<=[.!?])\\s+(?=[A-ZÀ-Ý])")).map { it.trim() }.filter { it.isNotBlank() }
}

/** Modalità cucina: schermo sempre acceso, ingredienti e passi grandi da spuntare. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CookingModeScreen(
    recipe: Recipe,
    servings: Int,
    ingredients: List<RecipeIngredient>,
    onClose: () -> Unit
) {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler { onClose() }

    val steps = remember(recipe.instructions) { splitSteps(recipe.instructions) }
    var doneIngredients by remember { mutableStateOf(setOf<Int>()) }
    var doneSteps by remember { mutableStateOf(setOf<Int>()) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(recipe.name, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Chiudi") } }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Text(
                    "Lo schermo resta acceso. Tocca un ingrediente o un passo per spuntarlo.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (ingredients.isNotEmpty()) {
                item { Text("Ingredienti · $servings porzioni", style = MaterialTheme.typography.headlineSmall) }
                itemsIndexed(ingredients) { idx, ing ->
                    val done = idx in doneIngredients
                    val qty = listOf(ing.quantity, ing.unit).filter { it.isNotBlank() && it != "0" }.joinToString(" ")
                    Row(
                        Modifier.fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { doneIngredients = if (done) doneIngredients - idx else doneIngredients + idx }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = done, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            ing.name.replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.titleLarge,
                            textDecoration = if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        if (qty.isNotBlank()) Text(qty, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text("Procedimento", style = MaterialTheme.typography.headlineSmall)
            }
            if (steps.isEmpty()) {
                item { Text("Nessun procedimento specificato.", style = MaterialTheme.typography.bodyLarge) }
            }
            itemsIndexed(steps) { idx, step ->
                val done = idx in doneSteps
                Card(
                    onClick = { doneSteps = if (done) doneSteps - idx else doneSteps + idx },
                    colors = CardDefaults.cardColors(
                        containerColor = if (done) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(16.dp)) {
                        Text(
                            if (done) "✓" else "${idx + 1}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.width(40.dp)
                        )
                        Text(
                            step,
                            style = MaterialTheme.typography.titleLarge,
                            textDecoration = if (done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            if (recipe.notes.isNotBlank()) {
                item {
                    Spacer(Modifier.height(8.dp))
                    Text("📝 ${recipe.notes}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IngredientRow(
    ingredient: RecipeIngredient,
    existingIngredients: List<String> = emptyList(),
    onUpdate: (RecipeIngredient) -> Unit,
    onDelete: () -> Unit,
    onMoveUp: (() -> Unit)? = null,
    onMoveDown: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onMoveUp != null || onMoveDown != null) {
            // Frecce per cambiare l'ordine degli ingredienti
            Column {
                IconButton(onClick = { onMoveUp?.invoke() }, enabled = onMoveUp != null, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.KeyboardArrowUp, "Sposta su")
                }
                IconButton(onClick = { onMoveDown?.invoke() }, enabled = onMoveDown != null, modifier = Modifier.size(28.dp)) {
                    Icon(Icons.Default.KeyboardArrowDown, "Sposta giù")
                }
            }
        }
        var expanded by remember { mutableStateOf(false) }
        val filteredIngredients = existingIngredients.filter { it.contains(ingredient.name, ignoreCase = true) }
        
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded },
            modifier = Modifier.weight(2f)
        ) {
            OutlinedTextField(
                value = ingredient.name,
                onValueChange = { 
                    onUpdate(ingredient.copy(name = it)) 
                    expanded = true
                },
                label = { Text("Ingrediente") },
                singleLine = true,
                modifier = Modifier.menuAnchor()
            )
            if (filteredIngredients.isNotEmpty() && expanded) {
                ExposedDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    filteredIngredients.take(5).forEach { selectionOption ->
                        DropdownMenuItem(
                            text = { Text(selectionOption) },
                            onClick = {
                                onUpdate(ingredient.copy(name = selectionOption))
                                expanded = false
                            }
                        )
                    }
                }
            }
        }
        
        OutlinedTextField(
            value = ingredient.quantity,
            onValueChange = { onUpdate(ingredient.copy(quantity = it)) },
            label = { Text("Qtà") },
            modifier = Modifier.weight(1f),
            singleLine = true
        )
        OutlinedTextField(
            value = ingredient.unit,
            onValueChange = { onUpdate(ingredient.copy(unit = it)) },
            label = { Text("Um") },
            modifier = Modifier.weight(1f),
            singleLine = true
        )
        IconButton(onClick = onDelete) {
            Icon(Icons.Default.Close, "Rimuovi", tint = MaterialTheme.colorScheme.error)
        }
    }
}

fun scaleQuantity(quantityStr: String, originalServings: Int, newServings: Int): String {
    if (quantityStr.isBlank() || originalServings == 0 || originalServings == newServings) return quantityStr
    
    val normalizedStr = quantityStr.replace(',', '.')
    val number = normalizedStr.toFloatOrNull() ?: return quantityStr
    
    val scaled = number * newServings / originalServings
    val rounded = Math.round(scaled * 10f) / 10f
    
    return if (rounded == rounded.toLong().toFloat()) {
        rounded.toLong().toString()
    } else {
        rounded.toString().replace('.', ',')
    }
}

@Composable
fun NutriItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
