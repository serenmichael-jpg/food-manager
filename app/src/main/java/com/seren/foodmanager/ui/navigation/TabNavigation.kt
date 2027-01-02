package com.seren.foodmanager.ui.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination

/**
 * Apre una sezione della barra in basso, ritrovandola come la si era lasciata.
 *
 * Il menù è la schermata iniziale e sta sempre in fondo alla pila: per aprirlo basta chiudere
 * ciò che ha sopra. Non va usato restoreState, perché la navigazione può associare al menù le
 * schermate appena chiuse e riaprirle subito, rendendo il menù irraggiungibile.
 */
fun NavController.navigateToTab(route: String) {
    val start = graph.findStartDestination()
    if (route == start.route) {
        popBackStack(start.id, inclusive = false, saveState = true)
        return
    }
    navigate(route) {
        popUpTo(start.id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** Chiude l'importazione di una ricetta e mostra il ricettario. */
fun NavController.finishImport() {
    popBackStack()
    navigateToTab(Screen.Recipes.route)
}
