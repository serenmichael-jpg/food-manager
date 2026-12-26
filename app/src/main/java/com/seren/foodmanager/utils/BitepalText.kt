package com.seren.foodmanager.utils

import com.seren.foodmanager.data.model.Recipe
import java.math.BigDecimal
import java.math.RoundingMode

/** Prepara il testo di un pasto da registrare in Bitepal, sempre con le dosi per 1 persona. */
object BitepalText {

    private val FRACTIONS = mapOf('½' to "1/2", '¼' to "1/4", '¾' to "3/4", '⅓' to "1/3", '⅔' to "2/3")

    // Nell'ordine: "1 1/2", "1/2", "1,5" oppure "320"
    private val NUMBER = Regex("""(\d+)\s+(\d+)/(\d+)|(\d+)/(\d+)|\d+(?:[.,]\d+)?""")

    fun forRecipe(recipe: Recipe): String {
        val ingredients = recipe.ingredients.filter { it.name.isNotBlank() }.joinToString("\n") { ing ->
            val quantity = perPerson(ing.quantity, recipe.servings)
            val amount = if (quantity.isBlank() || quantity == "0") "" else "$quantity ${ing.unit}".trim()
            if (amount.isEmpty()) "- ${ing.name.trim()}" else "- ${ing.name.trim()}: $amount"
        }
        val title = "${recipe.name.trim()} (1 porzione)"
        return if (ingredients.isEmpty()) title else "$title\n$ingredients"
    }

    /**
     * Quantità per 1 persona. Divide ogni numero del testo, quindi funziona anche
     * con "1/2", "1 ½" e "2-3"; "q.b." resta com'è.
     */
    fun perPerson(quantity: String, servings: Int): String {
        if (servings <= 1) return quantity.trim()
        var text = quantity
        FRACTIONS.forEach { (symbol, plain) -> text = text.replace(symbol.toString(), " $plain") }
        return NUMBER.replace(text) { match ->
            val g = match.groupValues
            val value = when {
                g[1].isNotEmpty() -> g[1].toDouble() + ratio(g[2], g[3])
                g[4].isNotEmpty() -> ratio(g[4], g[5])
                else -> match.value.replace(',', '.').toDouble()
            }
            format(value / servings)
        }.trim()
    }

    private fun ratio(top: String, bottom: String): Double =
        bottom.toDouble().let { if (it == 0.0) 0.0 else top.toDouble() / it }

    /** Due decimali sotto 10 (un uovo in 4 è 0,25), numeri interi per le quantità grandi. */
    private fun format(value: Double): String =
        BigDecimal(value).setScale(if (value < 10) 2 else 0, RoundingMode.HALF_UP)
            .stripTrailingZeros().toPlainString().replace('.', ',')
}
