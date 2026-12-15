package com.somesh.arnav.nav

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.somesh.arnav.ui.ArNavigationScreen
import com.somesh.arnav.ui.NavigationViewModel
import com.somesh.arnav.ui.RoutePreviewScreen
import com.somesh.arnav.ui.SearchScreen

object Routes {
    const val SEARCH = "search"
    const val PREVIEW = "preview"
    const val AR = "ar"
}

@Composable
fun AppNavHost(modifier: Modifier = Modifier) {
    val navController = rememberNavController()
    // Scope the ViewModel to the activity so every screen shares the same instance.
    val activity = LocalContext.current as ComponentActivity
    val vm: NavigationViewModel = viewModel(viewModelStoreOwner = activity)

    NavHost(navController = navController, startDestination = Routes.SEARCH, modifier = modifier) {
        composable(Routes.SEARCH) {
            SearchScreen(vm = vm, onDestinationSelected = {
                vm.selectDestination(it)
                navController.navigate(Routes.PREVIEW)
            })
        }
        composable(Routes.PREVIEW) {
            RoutePreviewScreen(
                vm = vm,
                onStartAr = { navController.navigate(Routes.AR) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.AR) {
            ArNavigationScreen(vm = vm, onExit = { navController.popBackStack() })
        }
    }
}
