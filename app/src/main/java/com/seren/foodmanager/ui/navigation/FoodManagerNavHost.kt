package com.seren.foodmanager.ui.navigation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.*
import androidx.navigation.navArgument
import com.seren.foodmanager.data.model.Recipe
import com.seren.foodmanager.ui.screens.*
import com.seren.foodmanager.ui.viewmodel.AuthState
import com.seren.foodmanager.ui.viewmodel.AuthViewModel
import com.seren.foodmanager.ui.viewmodel.RecipesViewModel
import com.seren.foodmanager.ui.viewmodel.ShoppingListViewModel
import com.seren.foodmanager.ui.viewmodel.AppLoggerViewModel

sealed class Screen(
    val route: String,
    val label: String? = null,
    val icon: ImageVector? = null,
    val iconOutlined: ImageVector? = null
) {
    object Login : Screen("login")
    object FamilySetup : Screen("family_setup/{userId}") {
        fun createRoute(userId: String) = "family_setup/$userId"
    }
    object Menu : Screen(
        "menu", "Menù",
        Icons.Filled.CalendarMonth,
        Icons.Outlined.CalendarMonth
    )
    object Recipes : Screen(
        "recipes", "Ricette",
        Icons.Filled.MenuBook,
        Icons.Outlined.MenuBook
    )
    object ShoppingList : Screen(
        "shopping", "Spesa",
        Icons.Filled.ShoppingCart,
        Icons.Outlined.ShoppingCart
    )
    object RecipeDetail : Screen("recipe_detail/{recipeId}") {
        fun createRoute(id: String) = "recipe_detail/$id"
    }
    object NewRecipe : Screen("recipe_new")
    object ImportRecipe : Screen("recipe_import") {
        fun createRoute(tab: Int) = "recipe_import?tab=$tab"
    }
    object Settings : Screen(
        "settings", "Impostazioni",
        Icons.Filled.Settings,
        Icons.Outlined.Settings
    )
    object Friends : Screen("friends", "Ricettari Amici")
    object Stats : Screen("stats", "Statistiche")
    object FriendRecipes : Screen("friend_recipes/{friendFamilyId}/{friendName}") {
        fun createRoute(friendFamilyId: String, friendName: String) = "friend_recipes/$friendFamilyId/$friendName"
    }
    object FriendRecipeDetail : Screen("friend_recipe_detail/{recipeId}/{friendFamilyId}/{friendName}") {
        fun createRoute(recipeId: String, friendFamilyId: String, friendName: String) = "friend_recipe_detail/$recipeId/$friendFamilyId/$friendName"
    }
}

@Composable
fun FoodManagerNavHost() {
    val navController = rememberNavController()
    val authViewModel: AuthViewModel = hiltViewModel()
    val appLoggerViewModel: AppLoggerViewModel = hiltViewModel()
    val authState by authViewModel.authState.collectAsState()

    DisposableEffect(navController) {
        val listener = androidx.navigation.NavController.OnDestinationChangedListener { _, dest, args ->
            appLoggerViewModel.logEvent(
                eventName = "screen_view",
                params = mapOf("screen_name" to (dest.route ?: "unknown"))
            )
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose {
            navController.removeOnDestinationChangedListener(listener)
        }
    }

    val bottomNavItems = listOf(Screen.Menu, Screen.Recipes, Screen.ShoppingList, Screen.Settings)

    when (val state = authState) {
        is AuthState.Loading -> { /* splash */ }
        is AuthState.Unauthenticated -> {
            LoginScreen(
                viewModel = authViewModel,
                onAuthenticated = {},
                onNeedsFamily = { userId ->
                    navController.navigate(Screen.FamilySetup.createRoute(userId)) {
                        popUpTo(Screen.Login.route) { inclusive = true }
                    }
                }
            )
        }
        is AuthState.NeedsFamily -> {
            FamilySetupScreen(userId = state.userId, viewModel = authViewModel)
        }
        is AuthState.Authenticated -> {
            val familyId = state.familyId
            val userId = state.userId
            val recipesViewModel: RecipesViewModel = hiltViewModel()
            val allRecipes by recipesViewModel.uiState.collectAsState()

            val updateViewModel: com.seren.foodmanager.ui.viewmodel.UpdateViewModel = hiltViewModel()
            LaunchedEffect(Unit) { updateViewModel.check(silent = true) }
            UpdateDialog(updateViewModel)

            LaunchedEffect(familyId) {
                appLoggerViewModel.logger.familyId = familyId
                recipesViewModel.loadRecipes(familyId)
            }

            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination
            val showBottomBar = bottomNavItems.any { screen ->
                currentDestination?.hierarchy?.any { it.route == screen.route } == true
            }

            Scaffold(
                bottomBar = {
                    AnimatedVisibility(
                        visible = showBottomBar,
                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
                    ) {
                        Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavigationBar(
                            tonalElevation = 0.dp,
                            containerColor = MaterialTheme.colorScheme.background
                        ) {
                            bottomNavItems.forEach { screen ->
                                val selected = currentDestination?.hierarchy?.any { it.route == screen.route } == true
                                NavigationBarItem(
                                    icon = {
                                        Icon(
                                            if (selected) screen.icon!! else (screen.iconOutlined ?: screen.icon!!),
                                            contentDescription = screen.label
                                        )
                                    },
                                    label = {
                                        Text(
                                            screen.label ?: "",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1
                                        )
                                    },
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor   = MaterialTheme.colorScheme.primary,
                                        selectedTextColor   = MaterialTheme.colorScheme.onSurface,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        indicatorColor      = MaterialTheme.colorScheme.primaryContainer
                                    )
                                )
                            }
                        }
                        }
                    }
                }
            ) { innerPadding ->
                val shoppingViewModel: ShoppingListViewModel = hiltViewModel()

                NavHost(
                    navController = navController,
                    startDestination = Screen.Menu.route,
                    modifier = Modifier.padding(bottom = innerPadding.calculateBottomPadding())
                ) {
                    composable(Screen.Menu.route) {
                        WeeklyMenuScreen(
                            familyId = familyId,
                            userId = userId,
                            recipesForMenu = allRecipes.recipes,
                            onGoToShoppingList = {
                                navController.navigate(Screen.ShoppingList.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                }
                            },
                            onRecipeClick = { recipeId ->
                                navController.navigate(Screen.RecipeDetail.createRoute(recipeId))
                            }
                        )
                    }

                    composable(Screen.Recipes.route) {
                        RecipeListScreen(
                            familyId = familyId,
                            viewModel = recipesViewModel,
                            onRecipeClick = { id -> navController.navigate(Screen.RecipeDetail.createRoute(id)) },
                            onAddRecipe = { navController.navigate(Screen.NewRecipe.route) },
                            onImportRecipe = { tab -> navController.navigate(Screen.ImportRecipe.createRoute(tab)) },
                            isFriend = false,
                            onExploreFriendsClick = { navController.navigate(Screen.Friends.route) }
                        )
                    }

                    composable(
                        Screen.RecipeDetail.route,
                        arguments = listOf(navArgument("recipeId") { type = NavType.StringType })
                    ) { backstack ->
                        val recipeId = backstack.arguments?.getString("recipeId")
                        RecipeDetailScreen(
                            recipeId = recipeId,
                            familyId = familyId,
                            userId = userId,
                            onNavigateBack = { navController.popBackStack() },
                            onAddToShoppingList = { recipe ->
                                shoppingViewModel.importFromRecipe(familyId, recipe, userId)
                                navController.navigate(Screen.ShoppingList.route) {
                                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable(Screen.NewRecipe.route) {
                        RecipeDetailScreen(
                            recipeId = null,
                            familyId = familyId,
                            userId = userId,
                            onNavigateBack = { navController.popBackStack() }
                        )
                    }

                    composable(
                        route = Screen.ImportRecipe.route + "?tab={tab}",
                        arguments = listOf(navArgument("tab") {
                            type = NavType.IntType
                            defaultValue = 0
                        })
                    ) { backstack ->
                        val tab = backstack.arguments?.getInt("tab") ?: 0
                        ImportRecipeScreen(
                            familyId = familyId,
                            userId = userId,
                            initialTab = tab,
                            onNavigateBack = { navController.popBackStack() },
                            onImportSuccess = {
                                navController.navigate(Screen.Recipes.route) {
                                    popUpTo(Screen.ImportRecipe.route) { inclusive = true }
                                }
                            }
                        )
                    }

                    composable(Screen.ShoppingList.route) {
                        ShoppingListScreen(
                            familyId = familyId,
                            userId = userId,
                            viewModel = shoppingViewModel
                        )
                    }

                    composable(Screen.Friends.route) {
                        FriendsScreen(
                            familyId = familyId,
                            onNavigateBack = { navController.popBackStack() },
                            onFriendClick = { friendId, friendName ->
                                navController.navigate(Screen.FriendRecipes.createRoute(friendId, friendName))
                            }
                        )
                    }

                    composable(
                        Screen.FriendRecipes.route,
                        arguments = listOf(
                            navArgument("friendFamilyId") { type = NavType.StringType },
                            navArgument("friendName") { type = NavType.StringType }
                        )
                    ) { backstack ->
                        val friendFamilyId = backstack.arguments?.getString("friendFamilyId") ?: ""
                        val friendName = backstack.arguments?.getString("friendName") ?: ""
                        val friendViewModel: RecipesViewModel = hiltViewModel()
                        LaunchedEffect(friendFamilyId) { friendViewModel.loadRecipes(friendFamilyId) }
                        RecipeListScreen(
                            familyId = friendFamilyId,
                            viewModel = friendViewModel,
                            onRecipeClick = { id -> navController.navigate(Screen.FriendRecipeDetail.createRoute(id, friendFamilyId, friendName)) },
                            onAddRecipe = {},
                            onImportRecipe = {},
                            isFriend = true,
                            onExploreFriendsClick = null
                        )
                    }

                    composable(
                        Screen.FriendRecipeDetail.route,
                        arguments = listOf(
                            navArgument("recipeId") { type = NavType.StringType },
                            navArgument("friendFamilyId") { type = NavType.StringType },
                            navArgument("friendName") { type = NavType.StringType }
                        )
                    ) { backstack ->
                        val recipeId = backstack.arguments?.getString("recipeId")
                        val friendFamilyId = backstack.arguments?.getString("friendFamilyId") ?: ""
                        RecipeDetailScreen(
                            recipeId = recipeId,
                            familyId = friendFamilyId,
                            userId = userId,
                            onNavigateBack = { navController.popBackStack() },
                            onAddToShoppingList = null,
                            myFamilyId = familyId,
                            isFriendRecipe = true
                        )
                    }

                    composable(Screen.Settings.route) {
                        SettingsScreen(
                            familyId = familyId,
                            onOpenStats = { navController.navigate(Screen.Stats.route) },
                            onCheckUpdates = { updateViewModel.check() }
                        )
                    }

                    composable(Screen.Stats.route) {
                        StatsScreen(familyId = familyId, onNavigateBack = { navController.popBackStack() })
                    }
                }

                // Ricetta condivisa da un'altra app: apro l'import, che la legge e parte da solo
                val sharedRecipe by com.seren.foodmanager.utils.SharedContent.pending.collectAsState()
                LaunchedEffect(sharedRecipe) {
                    val shared = sharedRecipe ?: return@LaunchedEffect
                    val tab = when {
                        shared.imageUri != null -> 2
                        shared.url != null -> 0
                        else -> 1
                    }
                    navController.navigate(Screen.ImportRecipe.createRoute(tab))
                }
            }
        }
        is AuthState.Error -> {
            LoginScreen(viewModel = authViewModel, onAuthenticated = {}, onNeedsFamily = {})
        }
    }
}
