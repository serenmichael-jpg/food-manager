package com.seren.foodmanager.ui.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination

/** Apre una sezione della barra in basso, ritrovandola come la si era lasciata. */
fun NavController.navigateToTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Chiude l'importazione di una ricetta e mostra il ricettario. */
fun NavController.finishImport() {
    navigate(Screen.Recipes.route) {
        popUpTo(Screen.ImportRecipe.route) { inclusive = true }
    }
}
