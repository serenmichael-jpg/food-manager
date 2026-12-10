package com.seren.foodmanager.utils

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

object IngredientScaling {
    fun scaleQuantity(quantityStr: String, originalServings: Int, newServings: Int): String {
        if (originalServings <= 0 || newServings <= 0 || originalServings == newServings) return quantityStr
        
        val numberStr = quantityStr.replace(',', '.').trim()
        val number = numberStr.toFloatOrNull() ?: return quantityStr
        
        val scaled = number * newServings / originalServings
        // Arrotonda a 1 decimale per evitare numeri troppo lunghi (es. 1.333...)
        val rounded = Math.round(scaled * 10f) / 10f
        
        // Formatta per rimuovere il .0 se è intero
        val format = DecimalFormat("0.#", DecimalFormatSymbols(Locale.US))
        return format.format(rounded)
    }
}
