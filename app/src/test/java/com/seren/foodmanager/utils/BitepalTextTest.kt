package com.seren.foodmanager.utils

import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.data.model.RecipeIngredient
import org.junit.Assert.assertEquals
import org.junit.Test

class BitepalTextTest {
    @Test
    fun dividesQuantitiesByServings() {
        assertEquals("80", BitepalText.perPerson("320", 4))
        assertEquals("0,25", BitepalText.perPerson("1", 4))
        assertEquals("0,75", BitepalText.perPerson("1,5", 2))
        assertEquals("83", BitepalText.perPerson("250", 3))
        assertEquals("100", BitepalText.perPerson("400", 4))
    }

    @Test
    fun handlesFractionsRangesAndText() {
        assertEquals("0,25", BitepalText.perPerson("1/2", 2))
        assertEquals("0,75", BitepalText.perPerson("1 1/2", 2))
        assertEquals("0,75", BitepalText.perPerson("1½", 2))
        assertEquals("1-1,5", BitepalText.perPerson("2-3", 2))
        assertEquals("q.b.", BitepalText.perPerson("q.b.", 4))
        assertEquals("", BitepalText.perPerson("", 4))
        assertEquals("1/2", BitepalText.perPerson("1/2", 1))
    }

    @Test
    fun writesOneLinePerIngredient() {
        val recipe = Recipe(
            name = "Carbonara",
            servings = 4,
            ingredients = listOf(
                RecipeIngredient("Spaghetti", "320", "g"),
                RecipeIngredient("Uova", "6", ""),
                RecipeIngredient("Pepe", "q.b.", ""),
                RecipeIngredient("Sale", "", "")
            )
        )
        assertEquals(
            "Carbonara (1 porzione)\n- Spaghetti: 80 g\n- Uova: 1,5\n- Pepe: q.b.\n- Sale",
            BitepalText.forRecipe(recipe)
        )
        assertEquals("Pizza (1 porzione)", BitepalText.forRecipe(Recipe(name = "Pizza")))
    }
}
