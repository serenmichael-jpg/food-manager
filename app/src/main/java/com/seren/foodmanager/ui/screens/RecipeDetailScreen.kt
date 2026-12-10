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

    fun loadRecipe(id: String, familyId: String) {
        viewModelScope.launch {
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

            val id = recipe.id.ifEmpty { UUID.randomUUID().toString() }
            val currentNickname = settingsRepository.nicknameFlow.first()
            val currentName = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.displayName ?: ""
            val authorN = recipe.authorName.ifEmpty { currentName }
            val authorNick = recipe.authorNickname.ifEmpty { currentNickname ?: "" }

            repository.saveRecipe(recipe.copy(
                id = id, 
                familyId = familyId, 
                createdBy = userId,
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

@OptIn(ExperimentalMaterial3Api::class)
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

    // Determine initial mode: edit mode if creating new, view mode if opening existing
    var isEditMode by remember(recipeId) { mutableStateOf(recipeId == null) }

    LaunchedEffect(recipeId, familyId) {
        if (recipeId != null) viewModel.loadRecipe(recipeId, familyId)
    }

    var name by remember(existingRecipe) { mutableStateOf(existingRecipe?.name ?: "") }
    var category by remember(existingRecipe) { mutableStateOf(existingRecipe?.category ?: "") }
    var servings by remember(existingRecipe) { mutableStateOf(existingRecipe?.servings?.toString() ?: "2") }
    var displayedServings by remember(existingRecipe) { mutableIntStateOf(existingRecipe?.servings ?: 2) }
    var prepTime by remember(existingRecipe) { mutableStateOf(existingRecipe?.prepTimeMinutes?.toString() ?: "") }
    var instructions by remember(existingRecipe) { mutableStateOf(existingRecipe?.instructions ?: "") }
    var ingredients by remember(existingRecipe) { mutableStateOf(existingRecipe?.ingredients ?: emptyList()) }
    var imageUrl by remember(existingRecipe) { mutableStateOf(existingRecipe?.imageUrl ?: "") }
    var rating by remember(existingRecipe) { mutableStateOf(existingRecipe?.rating?.toFloat() ?: 0f) }
    
    var calories by remember(existingRecipe) { mutableStateOf(existingRecipe?.calories?.toString() ?: "") }
    var carbs by remember(existingRecipe) { mutableStateOf(existingRecipe?.carbohydrates?.toString() ?: "") }
    var fats by remember(existingRecipe) { mutableStateOf(existingRecipe?.fats?.toString() ?: "") }
    var proteins by remember(existingRecipe) { mutableStateOf(existingRecipe?.proteins?.toString() ?: "") }
    var nutritionalIndex by remember(existingRecipe) { mutableIntStateOf(existingRecipe?.nutritionalIndex ?: 0) }

    var isUploadingImage by remember { mutableStateOf(false) }
    var uploadError by remember { mutableStateOf<String?>(null) }
    val context = androidx.compose.ui.platform.LocalContext.current

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            isUploadingImage = true
            uploadError = null
            viewModel.uploadImage(
                uri = uri,
                onUrlReady = { url ->
                    imageUrl = url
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
    var catExpanded by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (recipeId == null) "Nuova Ricetta" else if (isEditMode) "Modifica Ricetta" else "Dettaglio Ricetta") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, "Indietro")
                    }
                },
                actions = {
                    if (isEditMode && !isFriendRecipe) {
                        IconButton(onClick = {
                            val recipe = Recipe(
                                id = recipeId ?: "",
                                name = name, category = category,
                                servings = servings.toIntOrNull() ?: 2,
                                prepTimeMinutes = prepTime.toIntOrNull() ?: 0,
                                ingredients = ingredients,
                                instructions = instructions,
                                imageUrl = imageUrl,
                                rating = rating.toInt(),
                                authorName = existingRecipe?.authorName ?: "",
                                authorNickname = existingRecipe?.authorNickname ?: "",
                                usageCount = existingRecipe?.usageCount ?: 0,
                                calories = calories.toIntOrNull() ?: 0,
                                carbohydrates = carbs.replace(",", ".").toFloatOrNull() ?: 0f,
                                fats = fats.replace(",", ".").toFloatOrNull() ?: 0f,
                                proteins = proteins.replace(",", ".").toFloatOrNull() ?: 0f,
                                nutritionalIndex = nutritionalIndex
                            )
                            viewModel.saveRecipe(recipe, familyId, userId)
                            if (recipeId == null) {
                                onNavigateBack() // Go back if we just created a new one
                            } else {
                                isEditMode = false // Switch to view mode if edited existing
                            }
                        }) {
                            Icon(Icons.Default.Check, "Salva")
                        }
                    } else if (!isFriendRecipe) {
                        if (onAddToShoppingList != null && recipeId != null) {
                            IconButton(onClick = {
                                val originalServings = existingRecipe?.servings ?: 2
                                val scaledIngredients = existingRecipe?.ingredients?.map { ing ->
                                    val scaledQty = scaleQuantity(ing.quantity, originalServings, displayedServings)
                                    ing.copy(quantity = scaledQty)
                                } ?: emptyList()
                                val scaledRecipe = existingRecipe?.copy(
                                    ingredients = scaledIngredients,
                                    servings = displayedServings
                                )
                                onAddToShoppingList(scaledRecipe ?: return@IconButton)
                            }) {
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
                                        isEditMode = true
                                        menuExpanded = false
                                    },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) }
                                )
                                DropdownMenuItem(
                                    text = { Text("Elimina") },
                                    onClick = {
                                        recipeId?.let { viewModel.deleteRecipe(familyId, it) }
                                        menuExpanded = false
                                        onNavigateBack()
                                    },
                                    leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                if (imageUrl.isNotBlank()) {
                    AsyncImage(
                        model = remember(imageUrl) { com.seren.foodmanager.utils.RecipeImage.model(imageUrl) },
                        contentDescription = "Foto Ricetta",
                        modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(8.dp)).clickable(enabled = isEditMode) { imagePicker.launch("image/*") },
                        contentScale = ContentScale.Crop
                    )
                } else if (isEditMode) {
                    OutlinedButton(onClick = { imagePicker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (isUploadingImage) "Caricamento in corso..." else "Aggiungi foto")
                    }
                    if (uploadError != null) {
                        Text(text = uploadError!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            item {
                if (isEditMode) {
                    OutlinedTextField(value = name, onValueChange = { name = it },
                        label = { Text("Nome ricetta") }, modifier = Modifier.fillMaxWidth())
                } else {
                    Text(name, style = MaterialTheme.typography.displayLarge)
                    Text(category.uppercase(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    if (existingRecipe?.authorNickname?.isNotBlank() == true || existingRecipe?.authorName?.isNotBlank() == true) {
                        var showFullName by remember { mutableStateOf(false) }
                        val nameToShow = if (showFullName) {
                            existingRecipe?.authorName.takeIf { !it.isNullOrBlank() } ?: existingRecipe?.authorNickname ?: ""
                        } else {
                            existingRecipe?.authorNickname.takeIf { !it.isNullOrBlank() } ?: existingRecipe?.authorName ?: ""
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
            }
            if (isEditMode) {
                item {
                    ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                        OutlinedTextField(
                            value = category, onValueChange = {},
                            label = { Text("Categoria") }, readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                            categories.forEach { cat ->
                                DropdownMenuItem(text = { Text(cat) }, onClick = { category = cat; catExpanded = false })
                            }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min).padding(bottom = 8.dp)) {
                    if (isEditMode) {
                        OutlinedTextField(value = servings, onValueChange = { servings = it },
                            label = { Text("Porzioni") }, modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                        OutlinedTextField(value = prepTime, onValueChange = { prepTime = it },
                            label = { Text("Tempo (min)") }, modifier = Modifier.weight(1f),
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                    } else {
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
                        if (prepTime.isNotBlank() && prepTime != "0") {
                            ElevatedCard(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                Column(modifier = Modifier.padding(12.dp).fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text("Tempo", style = MaterialTheme.typography.labelMedium)
                                    Text("$prepTime min", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            item {
                if (isEditMode) {
                    Text("Valori nutrizionali (stima x porzione)", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = calories, onValueChange = { calories = it },
                            label = { Text("Kcal") }, modifier = Modifier.weight(1f), singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                        OutlinedTextField(value = carbs, onValueChange = { carbs = it },
                            label = { Text("Carbo") }, modifier = Modifier.weight(1f), singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                        OutlinedTextField(value = fats, onValueChange = { fats = it },
                            label = { Text("Grassi") }, modifier = Modifier.weight(1f), singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                        OutlinedTextField(value = proteins, onValueChange = { proteins = it },
                            label = { Text("Proteine") }, modifier = Modifier.weight(1f), singleLine = true,
                            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Indice Nutrizionale: $nutritionalIndex/10", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Slider(
                            value = nutritionalIndex.toFloat(),
                            onValueChange = { nutritionalIndex = it.toInt() },
                            valueRange = 0f..10f,
                            steps = 9,
                            modifier = Modifier.weight(2f)
                        )
                    }
                } else if (calories.isNotBlank() && (calories != "0" || carbs != "0.0" || fats != "0.0" || proteins != "0.0" || nutritionalIndex > 0)) {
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
                                NutriItem("Calorie", "${calories}kcal")
                                NutriItem("Carbo", "${carbs}g")
                                NutriItem("Grassi", "${fats}g")
                                NutriItem("Prot", "${proteins}g")
                            }
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Voto: ")
                    if (isEditMode) {
                        Slider(
                            value = rating,
                            onValueChange = { rating = it },
                            valueRange = 0f..10f,
                            steps = 9,
                            modifier = Modifier.weight(1f)
                        )
                        Text(rating.toInt().toString(), modifier = Modifier.padding(start = 8.dp))
                    } else {
                        Text("${rating.toInt()}/10", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            if (existingRecipe?.usageCount != null && existingRecipe!!.usageCount >= 0) {
                item {
                    Text("Inserita nel menu: ${existingRecipe!!.usageCount} volte", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Text("Ingredienti", style = MaterialTheme.typography.headlineSmall)
            }
            if (isEditMode) {
                itemsIndexed(ingredients) { idx, ingredient ->
                    IngredientRow(
                        ingredient = ingredient,
                        existingIngredients = existingIngredients,
                        onUpdate = { updated -> ingredients = ingredients.toMutableList().also { it[idx] = updated } },
                        onDelete = { ingredients = ingredients.toMutableList().also { it.removeAt(idx) } }
                    )
                }
                item {
                    OutlinedButton(
                        onClick = { ingredients = ingredients + RecipeIngredient() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Aggiungi ingrediente")
                    }
                }
            } else {
                itemsIndexed(ingredients) { _, ingredient ->
                    val originalServings = existingRecipe?.servings ?: 2
                    val scaledQuantity = scaleQuantity(ingredient.quantity, originalServings, displayedServings)
                    val quantityText = if (scaledQuantity.isNotBlank() && scaledQuantity != "0") "$scaledQuantity ${ingredient.unit}" else ""
                    ListItem(
                        headlineContent = { Text(ingredient.name.replaceFirstChar { it.uppercase() }) },
                        trailingContent = if (quantityText.isNotBlank()) { { Text(quantityText, fontWeight = FontWeight.Bold) } } else null,
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f))
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
            }
            item {
                Spacer(modifier = Modifier.height(16.dp))
                Text("Procedimento", style = MaterialTheme.typography.headlineSmall)
            }
            item {
                if (isEditMode) {
                    OutlinedTextField(
                        value = instructions, onValueChange = { instructions = it },
                        label = { Text("Scrivi le istruzioni passo per passo...") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp),
                        minLines = 5
                    )
                } else {
                    Text(
                        text = instructions.ifBlank { "Nessun procedimento specificato." },
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            }
            if (isFriendRecipe && existingRecipe != null) {
                item {
                    val context = androidx.compose.ui.platform.LocalContext.current
                    Button(
                        onClick = {
                            val recipeToSave = existingRecipe!!.copy(
                                id = "",
                                usageCount = 0,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IngredientRow(
    ingredient: RecipeIngredient,
    existingIngredients: List<String> = emptyList(),
    onUpdate: (RecipeIngredient) -> Unit,
    onDelete: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
