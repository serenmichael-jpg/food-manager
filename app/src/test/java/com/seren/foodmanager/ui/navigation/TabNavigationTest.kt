package com.seren.foodmanager.ui.navigation

import android.app.Application
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import androidx.navigation.navArgument
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Il pulsante "Menù" deve sempre aprire il menù, da qualunque percorso si arrivi. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class TabNavigationTest {

    private lateinit var nav: NavHostController
    private val current get() = nav.currentDestination?.route
    private val importRoute = Screen.ImportRecipe.route + "?tab={tab}"

    @Before
    fun setUp() {
        nav = NavHostController(RuntimeEnvironment.getApplication())
        nav.navigatorProvider.addNavigator(ComposeNavigator())
        nav.graph = nav.createGraph(startDestination = Screen.Menu.route) {
            composable(Screen.Menu.route) {}
            composable(Screen.Recipes.route) {}
            composable(Screen.ShoppingList.route) {}
            composable(Screen.Settings.route) {}
            composable(Screen.RecipeDetail.route) {}
            composable(importRoute, listOf(navArgument("tab") {
                type = NavType.IntType
                defaultValue = 0
            })) {}
        }
    }

    @Test
    fun menuOpensAfterSendingARecipeOpenedFromTheMenuToShopping() {
        nav.navigate(Screen.RecipeDetail.createRoute("carbonara"))
        nav.navigateToTab(Screen.ShoppingList.route)
        assertEquals(Screen.ShoppingList.route, current)

        nav.navigateToTab(Screen.Menu.route)
        assertEquals(Screen.Menu.route, current)
    }

    @Test
    fun menuOpensAfterImportingASharedRecipe() {
        nav.navigate(Screen.ImportRecipe.createRoute(0))
        nav.finishImport()
        assertEquals(Screen.Recipes.route, current)

        nav.navigateToTab(Screen.Menu.route)
        assertEquals(Screen.Menu.route, current)
        nav.navigateToTab(Screen.ShoppingList.route)
        nav.navigateToTab(Screen.Menu.route)
        assertEquals(Screen.Menu.route, current)
    }

    @Test
    fun importClosesWhenItFinishes() {
        nav.navigateToTab(Screen.Recipes.route)
        nav.navigate(Screen.ImportRecipe.createRoute(1))
        nav.finishImport()
        assertEquals(Screen.Recipes.route, current)

        nav.popBackStack()
        assertEquals(Screen.Menu.route, current)
    }

    @Test
    fun otherTabsKeepTheirState() {
        nav.navigateToTab(Screen.Recipes.route)
        nav.navigate(Screen.RecipeDetail.createRoute("carbonara"))
        nav.navigateToTab(Screen.ShoppingList.route)
        nav.navigateToTab(Screen.Menu.route)
        assertEquals(Screen.Menu.route, current)

        nav.navigateToTab(Screen.Recipes.route)
        assertEquals(Screen.RecipeDetail.route, current)
    }

    @Test
    fun tappingMenuTwiceStaysOnMenu() {
        nav.navigateToTab(Screen.Menu.route)
        nav.navigateToTab(Screen.Menu.route)
        assertEquals(Screen.Menu.route, current)
    }
}
