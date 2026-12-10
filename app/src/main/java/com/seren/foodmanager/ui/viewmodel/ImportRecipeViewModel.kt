package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seren.foodmanager.data.ai.GeminiRecipeParser
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.repository.RecipeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class ImportState {
    object Idle : ImportState()
    object Loading : ImportState()
    data class Preview(val recipe: Recipe) : ImportState()
    data class Error(val message: String) : ImportState()
    object Saved : ImportState()
}

@HiltViewModel
class ImportRecipeViewModel @Inject constructor(
    private val parser: GeminiRecipeParser,
    private val recipeRepository: RecipeRepository,
    private val settingsRepository: com.seren.foodmanager.data.repository.SettingsRepository
) : ViewModel() {

    private val _importState = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _importState.asStateFlow()

    fun importFromUrl(url: String) {
        if (url.isBlank()) {
            _importState.value = ImportState.Error("Inserisci un URL valido")
            return
        }
        viewModelScope.launch {
            _importState.value = ImportState.Loading
            val existingIngredients = settingsRepository.ingredientsFlow.first()
            val result = parser.parseFromUrl(url, existingIngredients)
            _importState.value = result.fold(
                onSuccess = { ImportState.Preview(it) },
                onFailure = { ImportState.Error(it.message ?: "Errore sconosciuto") }
            )
        }
    }

    fun importFromText(text: String) {
        if (text.isBlank()) {
            _importState.value = ImportState.Error("Incolla il testo della ricetta")
            return
        }
        viewModelScope.launch {
            _importState.value = ImportState.Loading
            val existingIngredients = settingsRepository.ingredientsFlow.first()
            val result = parser.parseFromText(text, existingIngredients)
            _importState.value = result.fold(
                onSuccess = { ImportState.Preview(it) },
                onFailure = { ImportState.Error(it.message ?: "Errore sconosciuto") }
            )
        }
    }

    fun importFromImage(bitmap: android.graphics.Bitmap) {
        viewModelScope.launch {
            _importState.value = ImportState.Loading
            val existingIngredients = settingsRepository.ingredientsFlow.first()
            val result = parser.parseFromImage(bitmap, existingIngredients)
            _importState.value = result.fold(
                onSuccess = { ImportState.Preview(it) },
                onFailure = { ImportState.Error(it.message ?: "Errore sconosciuto") }
            )
        }
    }

    /** Called when user edits the preview before saving */
    fun updatePreview(recipe: Recipe) {
        _importState.value = ImportState.Preview(recipe)
    }

    fun confirmImport(recipe: Recipe, familyId: String, userId: String) {
        viewModelScope.launch {
            _importState.value = ImportState.Loading
            try {
                // Add any new ingredients to settings
                val currentIngredients = settingsRepository.ingredientsFlow.first()
                recipe.ingredients.forEach { ing ->
                    val cleanName = ing.name.trim().replaceFirstChar { it.uppercase() }
                    if (cleanName.isNotBlank() && !currentIngredients.any { it.equals(cleanName, ignoreCase = true) }) {
                        settingsRepository.addIngredient(cleanName)
                    }
                }
                
                val currentNickname = settingsRepository.nicknameFlow.first()
                val currentName = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.displayName ?: ""
                val authorN = recipe.authorName.ifEmpty { currentName }
                val authorNick = recipe.authorNickname.ifEmpty { currentNickname ?: "" }
                
                val toSave = recipe.copy(
                    familyId = familyId, 
                    createdBy = userId,
                    authorName = authorN,
                    authorNickname = authorNick
                )
                recipeRepository.saveRecipe(toSave)
                _importState.value = ImportState.Saved
            } catch (e: Exception) {
                _importState.value = ImportState.Error("Errore salvataggio: ${e.message}")
            }
        }
    }

    fun reset() {
        _importState.value = ImportState.Idle
    }
}
