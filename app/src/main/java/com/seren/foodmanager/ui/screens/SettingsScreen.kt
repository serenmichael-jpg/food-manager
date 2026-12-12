package com.seren.foodmanager.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.seren.foodmanager.ui.viewmodel.SettingsViewModel
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Refresh
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.filled.Edit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    familyId: String,
    onOpenStats: () -> Unit = {},
    onCheckUpdates: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val darkMode by viewModel.darkMode.collectAsState()
    val nickname by viewModel.nickname.collectAsState()

    val showImage by viewModel.showRecipeImage.collectAsState()
    val showCategory by viewModel.showRecipeCategory.collectAsState()
    val showPrepTime by viewModel.showRecipePrepTime.collectAsState()
    val showServings by viewModel.showRecipeServings.collectAsState()
    val showRating by viewModel.showRecipeRating.collectAsState()
    val showUsageCount by viewModel.showRecipeUsageCount.collectAsState()
    val showNutritionalIndex by viewModel.showNutritionalIndex.collectAsState()

    val breakfastEnabled by viewModel.breakfastEnabled.collectAsState()
    val snackEnabled by viewModel.snackEnabled.collectAsState()
    val lunchEnabled by viewModel.lunchEnabled.collectAsState()
    val dinnerEnabled by viewModel.dinnerEnabled.collectAsState()

    var showNicknameDialog by remember { mutableStateOf(false) }

    LaunchedEffect(familyId) {
        viewModel.loadFamily(familyId)
    }
    val familyGroup by viewModel.familyGroup.collectAsState()

    if (showNicknameDialog) {
        var tempName by remember { mutableStateOf(nickname ?: "") }
        AlertDialog(
            onDismissRequest = { showNicknameDialog = false },
            title = { Text("Imposta Nickname") },
            text = {
                OutlinedTextField(
                    value = tempName,
                    onValueChange = { tempName = it },
                    label = { Text("Nickname") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setNickname(tempName.ifBlank { null })
                    showNicknameDialog = false
                }) {
                    Text("Salva")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNicknameDialog = false }) {
                    Text("Annulla")
                }
            }
        )
    }

        LazyColumn(
            modifier = Modifier
                .statusBarsPadding()
                .fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 24.dp)
        ) {
            item {
                Text(
                    "Impostazioni",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
            }

            // Scheda profilo verde: nickname + famiglia (tocca per cambiare nickname)
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.primary)
                        .clickable { showNicknameDialog = true }
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onPrimary),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            (nickname?.takeIf { it.isNotBlank() } ?: "?").take(1).uppercase(),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            nickname?.takeIf { it.isNotBlank() } ?: "Imposta un nickname",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Text(
                            "Famiglia " + (familyGroup?.name ?: "…"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                    Icon(Icons.Default.Edit, contentDescription = "Cambia nickname", tint = MaterialTheme.colorScheme.onPrimary)
                }
                SectionTitle("Generale")
            }

            item {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text("Versione ${com.seren.foodmanager.BuildConfig.VERSION_NAME}") },
                    supportingContent = { Text("Tocca per cercare aggiornamenti") },
                    leadingContent = { Icon(Icons.Default.SystemUpdate, contentDescription = null) },
                    modifier = Modifier.clickable { onCheckUpdates() }
                )
                HorizontalDivider()
            }

            item {
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text("Statistiche d'uso") },
                    supportingContent = { Text("Cosa usate di più, dal registro delle operazioni") },
                    leadingContent = { Icon(Icons.Default.BarChart, contentDescription = null) },
                    modifier = Modifier.clickable { onOpenStats() }
                )
                HorizontalDivider()
            }

            item {
                val inviteCode = familyGroup?.inviteCode ?: "Caricamento..."
                val context = LocalContext.current
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text("Codice Invito") },
                    supportingContent = { Text(inviteCode) },
                    leadingContent = { Icon(Icons.Default.VpnKey, contentDescription = null) },
                    trailingContent = { Icon(Icons.Default.ContentCopy, contentDescription = "Copia") },
                    modifier = Modifier.clickable {
                        if (familyGroup != null) {
                            val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            val clip = android.content.ClipData.newPlainText("Codice Invito", inviteCode)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Codice invito copiato", Toast.LENGTH_SHORT).show()
                        }
                    }
                )
                HorizontalDivider()
            }

            item {
                val isDark = darkMode ?: false
                val themeText = if (isDark) "Attivato" else "Disattivato"

                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text("Tema Scuro") },
                    supportingContent = { Text(themeText) },
                    leadingContent = { Icon(Icons.Default.Bedtime, contentDescription = null) },
                    trailingContent = {
                        Switch(
                            checked = isDark,
                            onCheckedChange = { viewModel.setDarkMode(it) }
                        )
                    },
                    modifier = Modifier.clickable { viewModel.setDarkMode(!isDark) }
                )
                HorizontalDivider()
            }

            item {
                SectionTitle("Schede ricette")
            }

            val recipeSettings = listOf(
                "Immagine copertina" to (showImage to { v: Boolean -> viewModel.setShowRecipeImage(v) }),
                "Categoria" to (showCategory to { v: Boolean -> viewModel.setShowRecipeCategory(v) }),
                "Tempo di preparazione" to (showPrepTime to { v: Boolean -> viewModel.setShowRecipePrepTime(v) }),
                "Numero porzioni" to (showServings to { v: Boolean -> viewModel.setShowRecipeServings(v) }),
                "Voto" to (showRating to { v: Boolean -> viewModel.setShowRecipeRating(v) }),
                "Utilizzi nel menu" to (showUsageCount to { v: Boolean -> viewModel.setShowRecipeUsageCount(v) }),
                "Indice nutrizionale" to (showNutritionalIndex to { v: Boolean -> viewModel.setShowNutritionalIndex(v) })
            )

            items(recipeSettings.size) { index ->
                val (label, stateAndAction) = recipeSettings[index]
                val (isChecked, onCheckedChange) = stateAndAction
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text(label) },
                    trailingContent = {
                        Switch(
                            checked = isChecked,
                            onCheckedChange = onCheckedChange
                        )
                    },
                    modifier = Modifier.clickable { onCheckedChange(!isChecked) }
                )
                HorizontalDivider()
            }

            item {
                SectionTitle("Menù settimanale")
            }

            item {
                val defaultServings by viewModel.defaultMenuServings.collectAsState()
                var showServingsDialog by remember { mutableStateOf(false) }

                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text("Porzioni di default nel Menù") },
                    supportingContent = { Text("$defaultServings persone") },
                    leadingContent = { Icon(Icons.Default.Group, contentDescription = null) },
                    modifier = Modifier.clickable { showServingsDialog = true }
                )
                HorizontalDivider()

                if (showServingsDialog) {
                    var tempServings by remember { mutableStateOf(defaultServings.toString()) }
                    AlertDialog(
                        onDismissRequest = { showServingsDialog = false },
                        title = { Text("Imposta Porzioni Default") },
                        text = {
                            OutlinedTextField(
                                value = tempServings,
                                onValueChange = { if (it.isEmpty() || it.toIntOrNull() != null) tempServings = it },
                                label = { Text("Numero persone") },
                                singleLine = true,
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                            )
                        },
                        confirmButton = {
                            TextButton(onClick = {
                                val s = tempServings.toIntOrNull() ?: 4
                                viewModel.setDefaultMenuServings(if (s > 0) s else 4)
                                showServingsDialog = false
                            }) {
                                Text("Salva")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showServingsDialog = false }) {
                                Text("Annulla")
                            }
                        }
                    )
                }
            }



            item {
                val firstDay by viewModel.firstDayOfWeek.collectAsState()
                var expandedStartDay by remember { mutableStateOf(false) }
                val days = listOf("Lunedì", "Martedì", "Mercoledì", "Giovedì", "Venerdì", "Sabato", "Domenica")
                
                ExposedDropdownMenuBox(
                    expanded = expandedStartDay,
                    onExpandedChange = { expandedStartDay = !expandedStartDay },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    OutlinedTextField(
                        readOnly = true,
                        value = days[firstDay - 1],
                        onValueChange = { },
                        label = { Text("Giorno di inizio settimana") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedStartDay) },
                        modifier = Modifier.menuAnchor().fillMaxWidth(),
                        colors = ExposedDropdownMenuDefaults.outlinedTextFieldColors()
                    )
                    ExposedDropdownMenu(
                        expanded = expandedStartDay,
                        onDismissRequest = { expandedStartDay = false }
                    ) {
                        days.forEachIndexed { index, selectionOption ->
                            DropdownMenuItem(
                                text = { Text(text = selectionOption) },
                                onClick = {
                                    viewModel.setFirstDayOfWeek(index + 1)
                                    expandedStartDay = false
                                }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            val mealSettings = listOf(
                "Colazione" to (breakfastEnabled to { v: Boolean -> viewModel.setBreakfastEnabled(v) }),
                "Spuntino" to (snackEnabled to { v: Boolean -> viewModel.setSnackEnabled(v) }),
                "Pranzo" to (lunchEnabled to { v: Boolean -> viewModel.setLunchEnabled(v) }),
                "Cena" to (dinnerEnabled to { v: Boolean -> viewModel.setDinnerEnabled(v) })
            )

            items(mealSettings.size) { index ->
                val (label, stateAndAction) = mealSettings[index]
                val (isChecked, onCheckedChange) = stateAndAction
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text(label) },
                    trailingContent = {
                        Switch(
                            checked = isChecked,
                            onCheckedChange = onCheckedChange
                        )
                    },
                    modifier = Modifier.clickable { onCheckedChange(!isChecked) }
                )
                HorizontalDivider()
            }

            item {
                var showCategoryDialog by remember { mutableStateOf(false) }
                val categories by viewModel.categories.collectAsState()
                val scope = rememberCoroutineScope()
                val context = LocalContext.current

                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text("Gestisci categorie") },
                    leadingContent = { Icon(Icons.Default.Category, contentDescription = null) },
                    modifier = Modifier.clickable { showCategoryDialog = true }
                )
                HorizontalDivider()

                if (showCategoryDialog) {
                    var newCategoryName by remember { mutableStateOf("") }
                    AlertDialog(
                        onDismissRequest = { showCategoryDialog = false },
                        title = { Text("Categorie Ricette") },
                        text = {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newCategoryName,
                                        onValueChange = { newCategoryName = it },
                                        label = { Text("Nuova categoria") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    IconButton(
                                        onClick = {
                                            if (newCategoryName.isNotBlank()) {
                                                viewModel.addCategory(newCategoryName.trim().replaceFirstChar { it.uppercase() })
                                                newCategoryName = ""
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Add, "Aggiungi")
                                    }
                                }
                                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                                    items(categories.size) { idx ->
                                        val cat = categories[idx]
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(cat, modifier = Modifier.weight(1f))
                                            IconButton(onClick = {
                                                scope.launch {
                                                    val success = viewModel.removeCategoryIfUnused(cat, familyId)
                                                    if (!success) {
                                                        Toast.makeText(context, "Impossibile eliminare: categoria in uso.", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }) {
                                                Icon(Icons.Default.Delete, "Elimina", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                        HorizontalDivider()
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showCategoryDialog = false }) {
                                Text("Chiudi")
                            }
                        }
                    )
                }

                var showIngredientDialog by remember { mutableStateOf(false) }
                val ingredients by viewModel.ingredients.collectAsState()

                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { Text("Gestisci ingredienti") },
                    leadingContent = { Icon(Icons.Default.Kitchen, contentDescription = null) },
                    modifier = Modifier.clickable { showIngredientDialog = true }
                )
                HorizontalDivider()

                if (showIngredientDialog) {
                    var newIngredientName by remember { mutableStateOf("") }
                    AlertDialog(
                        onDismissRequest = { showIngredientDialog = false },
                        title = { Text("Ingredienti Censiti") },
                        text = {
                            Column {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
                                ) {
                                    OutlinedTextField(
                                        value = newIngredientName,
                                        onValueChange = { newIngredientName = it },
                                        label = { Text("Nuovo ingrediente") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    IconButton(
                                        onClick = {
                                            if (newIngredientName.isNotBlank()) {
                                                viewModel.addIngredient(newIngredientName.trim().replaceFirstChar { it.uppercase() })
                                                newIngredientName = ""
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Add, "Aggiungi")
                                    }
                                }
                                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                                    items(ingredients.size) { idx ->
                                        val ing = ingredients[idx]
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(ing, modifier = Modifier.weight(1f))
                                            IconButton(onClick = {
                                                scope.launch {
                                                    val success = viewModel.removeIngredientIfUnused(ing, familyId)
                                                    if (!success) {
                                                        Toast.makeText(context, "Impossibile eliminare: ingrediente in uso in alcune ricette.", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            }) {
                                                Icon(Icons.Default.Delete, "Elimina", tint = MaterialTheme.colorScheme.error)
                                            }
                                        }
                                        HorizontalDivider()
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { showIngredientDialog = false }) {
                                Text("Chiudi")
                            }
                        }
                    )
                }
            }
            item {
                SectionTitle("Strumenti IA")
            }

            item {
                val recipesViewModel: com.seren.foodmanager.ui.viewmodel.RecipesViewModel = hiltViewModel()
                val isUpdating by recipesViewModel.isUpdating.collectAsState()
                val uiState by recipesViewModel.uiState.collectAsState()
                
                ListItem(
                    colors = ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    headlineContent = { 
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Aggiorna storico")
                            if (isUpdating && uiState.totalToUpdate > 0) {
                                Text(" (${uiState.updatedCount}/${uiState.totalToUpdate})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    },
                    supportingContent = { Text("Calcola i valori nutrizionali per tutte le ricette nel tuo ricettario usando l'AI. (Solo per ricette che non li hanno)") },
                    leadingContent = { Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.secondary) },
                    trailingContent = {
                        if (isUpdating) {
                            CircularProgressIndicator(
                                progress = if (uiState.totalToUpdate > 0) uiState.updatedCount.toFloat() / uiState.totalToUpdate else 0f,
                                modifier = Modifier.size(24.dp),
                            )
                        } else {
                            IconButton(onClick = { recipesViewModel.bulkUpdateNutritionalInfo(familyId) }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Aggiorna")
                            }
                        }
                    },
                    modifier = Modifier.clickable(!isUpdating) { recipesViewModel.bulkUpdateNutritionalInfo(familyId) }
                )
            }
        }
    }


@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = androidx.compose.ui.unit.TextUnit(0.06f, androidx.compose.ui.unit.TextUnitType.Em),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 24.dp, bottom = 4.dp)
    )
}
