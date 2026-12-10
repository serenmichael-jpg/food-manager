package com.seren.foodmanager.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.seren.foodmanager.data.model.ShoppingItem
import com.seren.foodmanager.data.model.ItemSource
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.repository.ShoppingListRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

enum class SortOption {
    DEFAULT,
    ALPHA_ASC,
    ALPHA_DESC
}

data class ShoppingListUiState(
    val items: List<ShoppingItem> = emptyList(),
    val sortOption: SortOption = SortOption.DEFAULT,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val error: String? = null
) {
    val displayItems: List<ShoppingItem>
        get() {
            return items.filter { item ->
                searchQuery.isBlank() || item.name.contains(searchQuery, ignoreCase = true)
            }.sortedWith { a, b ->
                if (a.archived != b.archived) {
                    if (a.archived) 1 else -1
                } else if (a.checked != b.checked) {
                    if (a.checked) 1 else -1
                } else {
                    when (sortOption) {
                        SortOption.ALPHA_ASC -> a.name.compareTo(b.name, ignoreCase = true)
                        SortOption.ALPHA_DESC -> b.name.compareTo(a.name, ignoreCase = true)
                        SortOption.DEFAULT -> 0
                    }
                }
            }
        }
}

/** Chiave per riconoscere i doppioni nei Recenti: nome senza maiuscole e spazi in più. */
fun recentKey(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")

/**
 * Recenti senza doppioni: un solo articolo per nome (il più recente) e niente articoli
 * che sono già in lista.
 */
fun dedupedRecents(items: List<ShoppingItem>): List<ShoppingItem> {
    val activeKeys = items.filter { !it.archived }.map { recentKey(it.name) }.toSet()
    return items.filter { it.archived && recentKey(it.name) !in activeKeys }
        .groupBy { recentKey(it.name) }
        .map { (_, copies) -> copies.maxByOrNull { it.createdAt } ?: copies.first() }
}

@HiltViewModel
class ShoppingListViewModel @Inject constructor(
    private val repository: ShoppingListRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShoppingListUiState())
    val uiState: StateFlow<ShoppingListUiState> = _uiState.asStateFlow()

    fun loadList(familyId: String) {
        viewModelScope.launch {
            repository.getShoppingList(familyId)
                .catch { e -> _uiState.update { it.copy(error = e.message) } }
                .collect { items ->
                    _uiState.update {
                        it.copy(
                            items = items,
                            isLoading = false
                        )
                    }
                    cleanupArchivedDuplicates(familyId, items)
                }
        }
    }

    private val cleaningIds = mutableSetOf<String>()

    /**
     * Controllo dei doppi nei Recenti: se ci sono più copie archiviate con lo stesso nome
     * tiene solo la più recente ed elimina le altre. Gira a ogni aggiornamento della lista,
     * così i doppioni già presenti spariscono e non possono riformarsi.
     */
    private fun cleanupArchivedDuplicates(familyId: String, items: List<ShoppingItem>) {
        val extras = items.filter { it.archived }
            .groupBy { recentKey(it.name) }
            .values
            .filter { it.size > 1 }
            .flatMap { copies ->
                val keep = copies.maxByOrNull { it.createdAt } ?: copies.first()
                copies.filter { it.id != keep.id }
            }
            .filter { it.id !in cleaningIds }
        if (extras.isEmpty()) return
        cleaningIds += extras.map { it.id }
        viewModelScope.launch {
            extras.forEach { dup ->
                try { repository.deleteItem(familyId, dup.id) } catch (_: Exception) { cleaningIds -= dup.id }
            }
        }
    }

    fun setSortOption(option: SortOption) {
        _uiState.update { it.copy(sortOption = option) }
    }

    fun addItem(familyId: String, name: String, quantity: String, category: String, userId: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addItem(ShoppingItem(
                familyId = familyId,
                name = name.trim(),
                quantity = quantity.trim(),
                category = category.ifBlank {
                    com.seren.foodmanager.utils.ShoppingCategories.guess(name)
                },
                addedBy = userId,
                source = ItemSource.MANUAL
            ))
        }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setItemChecked(item: ShoppingItem, checked: Boolean) {
        viewModelScope.launch {
            repository.updateItem(item.copy(checked = checked))
        }
    }

    /** Copie archiviate (Recenti) con lo stesso nome di [item], escluso [item] stesso. */
    private fun archivedDuplicatesOf(item: ShoppingItem): List<ShoppingItem> {
        val key = recentKey(item.name)
        return _uiState.value.items.filter { it.archived && it.id != item.id && recentKey(it.name) == key }
    }

    /** Elimina le copie doppie nei Recenti: ne resta una sola per nome. */
    private suspend fun removeArchivedDuplicates(item: ShoppingItem) {
        archivedDuplicatesOf(item).forEach { dup ->
            repository.deleteItem(dup.familyId.ifBlank { item.familyId }, dup.id)
        }
    }

    fun archiveItem(item: ShoppingItem) {
        viewModelScope.launch {
            repository.updateItem(item.copy(archived = true, quantity = "", checked = false))
            removeArchivedDuplicates(item)
        }
    }

    fun restoreArchivedItem(item: ShoppingItem, newQuantity: String) {
        viewModelScope.launch {
            repository.updateItem(item.copy(archived = false, checked = false, quantity = newQuantity.trim()))
            removeArchivedDuplicates(item)
        }
    }

    /** Elimina definitivamente un articolo dai Recenti, insieme alle sue copie doppie. */
    fun deleteRecent(familyId: String, item: ShoppingItem) {
        viewModelScope.launch {
            repository.deleteItem(familyId, item.id)
            removeArchivedDuplicates(item)
        }
    }

    fun archiveCheckedItems(familyId: String) {
        viewModelScope.launch {
            val checkedItems = _uiState.value.items.filter { it.checked && !it.archived }
            checkedItems.forEach { item ->
                repository.updateItem(item.copy(archived = true, quantity = "", checked = false))
                removeArchivedDuplicates(item)
            }
        }
    }

    fun updateItem(item: ShoppingItem, newName: String, newQuantity: String, newCategory: String? = null) {
        if (newName.isBlank()) return
        viewModelScope.launch {
            repository.updateItem(
                item.copy(
                    name = newName.trim(),
                    quantity = newQuantity.trim(),
                    category = newCategory?.ifBlank { null } ?: item.category
                )
            )
        }
    }

    /** "Comprato": l'articolo va subito tra i recenti (archiviato), come il vecchio cestino. */
    fun markBought(item: ShoppingItem) = archiveItem(item)

    /** Annulla l'ultima azione rimettendo l'articolo esattamente com'era. */
    fun undo(original: ShoppingItem) {
        viewModelScope.launch {
            repository.updateItem(original)
        }
    }

    fun deleteItem(familyId: String, itemId: String) {
        viewModelScope.launch {
            repository.deleteItem(familyId, itemId)
        }
    }

    fun clearCheckedItems(familyId: String) {
        viewModelScope.launch {
            archiveCheckedItems(familyId) // Fallback behavior: archive instead of hard delete
        }
    }

    fun importFromRecipe(familyId: String, recipe: Recipe, userId: String) {
        viewModelScope.launch {
            repository.addItemsFromRecipe(familyId, recipe, userId)
        }
    }

    fun importFromMenu(familyId: String, weekId: String, userId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true) }
            try {
                repository.addItemsFromMenu(familyId, weekId, userId)
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Errore importazione: ${e.message}") }
            } finally {
                _uiState.update { it.copy(isLoading = false) }
            }
        }
    }
}
