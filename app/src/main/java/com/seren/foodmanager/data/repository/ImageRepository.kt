package com.seren.foodmanager.data.repository

import android.net.Uri

interface ImageRepository {
    /** Comprime la foto e restituisce un data URI da salvare nel campo imageUrl della ricetta. */
    suspend fun uploadRecipeImage(recipeId: String, uri: Uri): Result<String>

    /**
     * Copia nel database le foto ancora su Firebase Storage.
     * Se Storage non è raggiungibile (es. fatturazione chiusa) non fa nulla e riprova al prossimo avvio.
     */
    suspend fun migrateStorageImages(familyId: String)
}
