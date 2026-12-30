package com.studiocell.app.ui

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument

/**
 * Casca de navegação do StudioCell v2.
 *
 * Rotas:
 * - "projects"            -> [ProjectsScreen] (home estilo Sketchware)
 * - "settings"            -> [SettingsScreen]
 * - "workspace/{projectId}" -> [WorkspaceScreen] (outro ajudante, mesmo pacote)
 */
@Composable
fun StudioCellApp(vm: StudioCellViewModel) {
    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "projects") {
        composable("projects") {
            ProjectsScreen(
                vm = vm,
                onOpenProject = { id ->
                    vm.openProject(id)
                    navController.navigate("workspace/$id")
                },
                onOpenSettings = {
                    navController.navigate("settings")
                }
            )
        }

        composable("settings") {
            SettingsScreen(
                vm = vm,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "workspace/{projectId}",
            arguments = listOf(navArgument("projectId") { type = NavType.StringType })
        ) {
            WorkspaceScreen(
                vm = vm,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
