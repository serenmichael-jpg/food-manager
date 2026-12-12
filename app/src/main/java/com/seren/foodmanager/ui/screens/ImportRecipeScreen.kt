package com.seren.foodmanager.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.model.RecipeIngredient
import com.seren.foodmanager.ui.viewmodel.ImportRecipeViewModel
import com.seren.foodmanager.ui.viewmodel.ImportState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportRecipeScreen(
    familyId: String,
    userId: String,
    initialTab: Int = 0,
    viewModel: ImportRecipeViewModel = hiltViewModel(),
    onNavigateBack: () -> Unit,
    onImportSuccess: () -> Unit
) {
    val importState by viewModel.importState.collectAsState()
    var tabIndex by remember { mutableIntStateOf(initialTab) }
    var urlInput by remember { mutableStateOf("") }
    var textInput by remember { mutableStateOf("") }
    val context = androidx.compose.ui.platform.LocalContext.current

    // Ricetta condivisa da un'altra app: compilo il campo giusto e parto da solo
    LaunchedEffect(Unit) {
        val shared = com.seren.foodmanager.utils.SharedContent.take() ?: return@LaunchedEffect
        val sharedUrl = shared.url
        when {
            shared.imageUri != null -> {
                tabIndex = 2
                val bitmap = com.seren.foodmanager.utils.CameraImageHelper.getBitmapFromUri(context, shared.imageUri)
                if (bitmap != null) viewModel.importFromImage(bitmap, familyId)
                else android.widget.Toast.makeText(context, "Impossibile leggere l'immagine condivisa", android.widget.Toast.LENGTH_LONG).show()
            }
            sharedUrl != null -> {
                tabIndex = 0
                urlInput = sharedUrl
                viewModel.importFromUrl(sharedUrl, familyId)
            }
            !shared.text.isNullOrBlank() -> {
                tabIndex = 1
                textInput = shared.text
                viewModel.importFromText(shared.text, familyId)
            }
        }
    }

    LaunchedEffect(importState) {
        if (importState is ImportState.Saved) {
            onImportSuccess()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Importa Ricetta") },
                navigationIcon = {
                    IconButton(onClick = { viewModel.reset(); onNavigateBack() }) {
                        Icon(Icons.Default.ArrowBack, "Indietro")
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when (val state = importState) {
                is ImportState.Preview -> {
                    // Show editable preview of parsed recipe
                    EditableRecipePreview(
                        recipe = state.recipe,
                        duplicateName = state.duplicateName,
                        onUpdate = viewModel::updatePreview,
                        onSave = { finalizedRecipe -> viewModel.confirmImport(finalizedRecipe, familyId, userId) },
                        onCancel = { viewModel.reset() }
                    )
                }

                is ImportState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                            Spacer(Modifier.height(16.dp))
                            Text("Gemini AI sta analizzando la ricetta...",
                                style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }

                else -> {
                    // Removed TabRow to enforce the distinct choices from previous screen

                    if (state is ImportState.Error) {
                        Card(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                                Spacer(Modifier.width(8.dp))
                                Text(state.message, color = MaterialTheme.colorScheme.onErrorContainer)
                            }
                        }
                    }

                    when (tabIndex) {
                        0 -> UrlImportTab(
                            url = urlInput,
                            onUrlChange = { urlInput = it },
                            onImport = { viewModel.importFromUrl(urlInput, familyId) }
                        )
                        1 -> TextImportTab(
                            text = textInput,
                            onTextChange = { textInput = it },
                            onImport = { viewModel.importFromText(textInput, familyId) }
                        )
                        2 -> PhotoImportTab(
                            onImport = { bitmap -> viewModel.importFromImage(bitmap, familyId) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UrlImportTab(url: String, onUrlChange: (String) -> Unit, onImport: () -> Unit) {
    Column(Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Incolla il link di una pagina web con una ricetta. Gemini AI estrarrà automaticamente tutte le informazioni.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = url,
            onValueChange = onUrlChange,
            label = { Text("URL della ricetta") },
            placeholder = { Text("https://...") },
            leadingIcon = { Icon(Icons.Default.Search, null) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        Spacer(Modifier.weight(1f))
        Button(
            onClick = onImport,
            enabled = url.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.CircleShape
        ) {
            Icon(Icons.Default.Add, null)
            Spacer(Modifier.width(8.dp))
            Text("Importa da URL")
        }
    }
}

@Composable
fun TextImportTab(text: String, onTextChange: (String) -> Unit, onImport: () -> Unit) {
    Column(Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            "Incolla qui il testo di una ricetta (da un libro, da un messaggio, da qualsiasi fonte). Gemini AI la strutturerà automaticamente.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            label = { Text("Testo della ricetta") },
            placeholder = { Text("Incolla qui il testo...") },
            modifier = Modifier.fillMaxWidth().weight(1f),
            minLines = 8
        )
        Button(
            onClick = onImport,
            enabled = text.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.CircleShape
        ) {
            Icon(Icons.Default.Star, null)
            Spacer(Modifier.width(8.dp))
            Text("Analizza con AI")
        }
    }
}

@Composable
fun PhotoImportTab(onImport: (android.graphics.Bitmap) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var currentPhotoUri by remember { mutableStateOf<android.net.Uri?>(null) }
    
    val cameraLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.TakePicture()
    ) { success ->
        if (success) {
            currentPhotoUri?.let { uri ->
                val bitmap = com.seren.foodmanager.utils.CameraImageHelper.getBitmapFromUri(context, uri)
                if (bitmap != null) {
                    onImport(bitmap)
                } else {
                    android.widget.Toast.makeText(context, "Errore caricamento immagine", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val galleryLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val bitmap = com.seren.foodmanager.utils.CameraImageHelper.getBitmapFromUri(context, uri)
            if (bitmap != null) {
                onImport(bitmap)
            } else {
                android.widget.Toast.makeText(context, "Errore caricamento immagine", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(Modifier.padding(16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "Scatta una foto a una ricetta su un libro o seleziona un'immagine dalla galleria. L'Intelligenza Artificiale la leggerà e capirà ingredienti e istruzioni per te.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        
        Spacer(Modifier.weight(1f))

        Button(
            onClick = {
                val uri = com.seren.foodmanager.utils.CameraImageHelper.createImageUri(context)
                currentPhotoUri = uri
                cameraLauncher.launch(uri)
            },
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.CircleShape,
            contentPadding = PaddingValues(16.dp)
        ) {
            Icon(Icons.Default.PhotoCamera, null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Text("Scatta Foto", style = MaterialTheme.typography.titleMedium)
        }

        OutlinedButton(
            onClick = {
                galleryLauncher.launch("image/*")
            },
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.CircleShape,
            contentPadding = PaddingValues(16.dp)
        ) {
            Icon(Icons.Default.PhotoLibrary, null, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Text("Scegli da Galleria", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun EditableRecipePreview(
    recipe: Recipe,
    duplicateName: String? = null,
    onUpdate: (Recipe) -> Unit,
    onSave: (Recipe) -> Unit,
    onCancel: () -> Unit
) {
    var name by remember(recipe.id) { mutableStateOf(recipe.name) }
    var category by remember(recipe.id) { mutableStateOf(recipe.category) }
    var servings by remember(recipe.id) { mutableStateOf(recipe.servings.toString()) }
    var prepTime by remember(recipe.id) { mutableStateOf(recipe.prepTimeMinutes.toString()) }
    var instructions by remember(recipe.id) { mutableStateOf(recipe.instructions) }
    var ingredients by remember(recipe.id) { mutableStateOf(recipe.ingredients) }
    var imageUrl by remember(recipe.id) { mutableStateOf(recipe.imageUrl) }
    
    var calories by remember(recipe.id) { mutableStateOf(recipe.calories.toString()) }
    var carbs by remember(recipe.id) { mutableStateOf(recipe.carbohydrates.toString()) }
    var fats by remember(recipe.id) { mutableStateOf(recipe.fats.toString()) }
    var proteins by remember(recipe.id) { mutableStateOf(recipe.proteins.toString()) }
    var nutritionalIndex by remember(recipe.id) { mutableIntStateOf(recipe.nutritionalIndex) }
    val settingsViewModel: com.seren.foodmanager.ui.viewmodel.SettingsViewModel = hiltViewModel()
    val categories by settingsViewModel.categories.collectAsState()
    val existingIngredients by settingsViewModel.ingredients.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Star, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Ricetta estratta da AI – verifica e modifica se necessario",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }

        if (duplicateName != null) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.width(8.dp))
                    Text("Hai già una ricetta chiamata \"$duplicateName\". Puoi salvarla comunque, magari con un altro nome, oppure annullare.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer)
                }
            }
        }

        if (imageUrl.isNotBlank()) {
            Box {
                coil.compose.AsyncImage(
                    model = remember(imageUrl) { com.seren.foodmanager.utils.RecipeImage.model(imageUrl) },
                    contentDescription = "Foto ricetta",
                    modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop
                )
                val rotateScope = rememberCoroutineScope()
                Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalIconButton(onClick = {
                        val current = imageUrl
                        rotateScope.launch {
                            val rotated = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                com.seren.foodmanager.utils.RecipeImage.rotate(current)
                            }
                            if (rotated != null && imageUrl == current) imageUrl = rotated
                        }
                    }) { Icon(Icons.Default.RotateRight, "Ruota foto") }
                    FilledTonalIconButton(onClick = { imageUrl = "" }) { Icon(Icons.Default.Delete, "Rimuovi foto") }
                }
            }
        }

        OutlinedTextField(value = name, onValueChange = { name = it },
            label = { Text("Nome ricetta") }, modifier = Modifier.fillMaxWidth())

        CategoryField(category = category, categories = categories, onChange = { category = it })

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(value = servings, onValueChange = { servings = it },
                label = { Text("Porzioni") }, modifier = Modifier.weight(1f))
            OutlinedTextField(value = prepTime, onValueChange = { prepTime = it },
                label = { Text("Tempo (min)") }, modifier = Modifier.weight(1f))
        }

        Text("Ingredienti", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        ingredients.forEachIndexed { idx, ingredient ->
            IngredientRow(
                ingredient = ingredient,
                existingIngredients = existingIngredients,
                onUpdate = { updated -> ingredients = ingredients.toMutableList().also { it[idx] = updated } },
                onDelete = { ingredients = ingredients.toMutableList().also { it.removeAt(idx) } },
                onMoveUp = if (idx > 0) { { ingredients = ingredients.moveItem(idx, idx - 1) } } else null,
                onMoveDown = if (idx < ingredients.lastIndex) { { ingredients = ingredients.moveItem(idx, idx + 1) } } else null
            )
        }
        OutlinedButton(
            onClick = { ingredients = ingredients + RecipeIngredient() },
            modifier = Modifier.fillMaxWidth(),
            shape = androidx.compose.foundation.shape.CircleShape
        ) {
            Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("Aggiungi ingrediente")
        }

        Text("Procedimento", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(
            value = instructions, onValueChange = { instructions = it },
            label = { Text("Istruzioni") },
            modifier = Modifier.fillMaxWidth().heightIn(min = 150.dp), minLines = 5
        )

        Text("Valori nutrizionali (x porzione)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
                label = { Text("Prot") }, modifier = Modifier.weight(1f), singleLine = true,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Indice Nutrizionale: $nutritionalIndex/10", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Slider(
                value = nutritionalIndex.toFloat(),
                onValueChange = { nutritionalIndex = it.toInt() },
                valueRange = 0f..10f,
                steps = 9,
                modifier = Modifier.weight(2f)
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f), shape = androidx.compose.foundation.shape.CircleShape) { Text("Annulla") }
            Button(
                onClick = {
                    val finalRecipe = recipe.copy(
                        name = name.trim(), category = category.trim(),
                        imageUrl = imageUrl,
                        ingredients = ingredients.filter { it.name.isNotBlank() },
                        servings = servings.toIntOrNull() ?: recipe.servings,
                        prepTimeMinutes = prepTime.toIntOrNull() ?: recipe.prepTimeMinutes,
                        instructions = instructions,
                        calories = calories.toIntOrNull() ?: 0,
                        carbohydrates = carbs.replace(",", ".").toFloatOrNull() ?: 0f,
                        fats = fats.replace(",", ".").toFloatOrNull() ?: 0f,
                        proteins = proteins.replace(",", ".").toFloatOrNull() ?: 0f,
                        nutritionalIndex = nutritionalIndex
                    )
                    onUpdate(finalRecipe)
                    onSave(finalRecipe)
                },
                modifier = Modifier.weight(1f),
                enabled = name.isNotBlank(),
                shape = androidx.compose.foundation.shape.CircleShape
            ) {
                Icon(Icons.Default.Check, null); Spacer(Modifier.width(4.dp)); Text("Salva Ricetta")
            }
        }
    }
}
