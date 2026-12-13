package com.tunez.lifetree.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tunez.lifetree.di.AppModule
import com.tunez.lifetree.ui.screens.auth.LoginScreen
import com.tunez.lifetree.ui.screens.auth.RegisterScreen
import com.tunez.lifetree.ui.screens.calendar.CalendarScreen
import com.tunez.lifetree.ui.screens.dashboard.DashboardScreen
import com.tunez.lifetree.ui.screens.notes.NotesScreen
import com.tunez.lifetree.ui.screens.settings.SettingsScreen
import com.tunez.lifetree.ui.screens.tasks.TasksScreen
import com.tunez.lifetree.ui.screens.welcome.WelcomeScreen
import com.tunez.lifetree.viewmodel.auth.SessionState
import com.tunez.lifetree.viewmodel.auth.SessionViewModel

object LifeTreeRoutes {
    const val WELCOME = "welcome"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val DASHBOARD = "dashboard"
    const val SETTINGS = "settings"
    const val CALENDAR = "calendar?workspaceId={workspaceId}"

    fun calendar(workspaceId: Int?) = "calendar?workspaceId=${workspaceId ?: 0}"
    const val DASHBOARD_REFRESH = "dashboard_refresh"
    const val TASKS = "tasks"
    const val TASKS_WITH_WORKSPACE = "tasks?workspaceId={workspaceId}&allStatuses={allStatuses}"
    const val NOTES_WITH_WORKSPACE = "notes?workspaceId={workspaceId}"

    fun notes(workspaceId: Int?): String = "notes?workspaceId=${workspaceId ?: 0}"

    fun tasks(workspaceId: Int?, allStatuses: Boolean = false): String =
        "tasks?workspaceId=${workspaceId ?: 0}&allStatuses=$allStatuses"
}

@Composable
fun LifeTreeNavigation() {

    val navController = rememberNavController()
    val context = LocalContext.current

    val sessionViewModel: SessionViewModel = viewModel(
        factory = AppModule.provideSessionViewModelFactory(context)
    )

    val sessionState by sessionViewModel
        .sessionState
        .collectAsStateWithLifecycle()

    val endSession: () -> Unit = {
        if (sessionState == SessionState.AUTHENTICATED) {
            navController.popBackStack(LifeTreeRoutes.DASHBOARD, inclusive = true)
        }
        sessionViewModel.logout()
    }

    when (sessionState) {

        SessionState.CHECKING, SessionState.SIGNING_OUT -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        SessionState.AUTHENTICATED -> {
            val openCalendar: (Int?) -> Unit = { id ->
                navController.navigate(LifeTreeRoutes.calendar(id)) { launchSingleTop = true }
            }
            NavHost(
                navController = navController,
                startDestination = LifeTreeRoutes.DASHBOARD
            ) {

                composable(LifeTreeRoutes.DASHBOARD) { backStackEntry ->
                    val refreshFlow = remember(backStackEntry) {
                        backStackEntry.savedStateHandle.getStateFlow(
                            LifeTreeRoutes.DASHBOARD_REFRESH,
                            0L
                        )
                    }
                    val refreshToken by refreshFlow.collectAsStateWithLifecycle()
                    DashboardScreen(
                        refreshToken = refreshToken,
                        onNavigateToCalendar = openCalendar,
                        onNavigateToSettings = {
                            navController.navigate(LifeTreeRoutes.SETTINGS) { launchSingleTop = true }
                        },
                        onNavigateToNotes = { workspaceId ->
                            navController.navigate(LifeTreeRoutes.notes(workspaceId)) { launchSingleTop = true }
                        },
                        onNavigateToTasks = { workspaceId, allStatuses ->
                            navController.navigate(LifeTreeRoutes.tasks(workspaceId, allStatuses))
                        }
                    )
                }

                composable(
                    route = LifeTreeRoutes.TASKS_WITH_WORKSPACE,
                    arguments = listOf(
                        navArgument("workspaceId") {
                            type = NavType.IntType
                            defaultValue = 0
                        },
                        navArgument("allStatuses") {
                            type = NavType.BoolType
                            defaultValue = false
                        }
                    )
                ) { backStackEntry ->
                    TasksScreen(
                        initialWorkspaceId = backStackEntry.arguments
                            ?.getInt("workspaceId")
                            ?.takeIf { it > 0 },
                        initialAllStatuses = backStackEntry.arguments?.getBoolean("allStatuses") == true,
                        onNavigateCalendar = openCalendar,
                        onNavigateSettings = {
                            navController.navigate(LifeTreeRoutes.SETTINGS) { launchSingleTop = true }
                        },
                        onNavigateNotes = { workspaceId ->
                            navController.navigate(LifeTreeRoutes.notes(workspaceId)) { launchSingleTop = true }
                        },
                        onNavigateDashboard = {
                            navController.previousBackStackEntry?.savedStateHandle?.let { stateHandle ->
                                val previousToken = stateHandle.get<Long>(LifeTreeRoutes.DASHBOARD_REFRESH) ?: 0L
                                stateHandle[LifeTreeRoutes.DASHBOARD_REFRESH] = previousToken + 1L
                            }
                            navController.popBackStack()
                        }
                    )
                }

                composable(
                    route = LifeTreeRoutes.NOTES_WITH_WORKSPACE,
                    arguments = listOf(navArgument("workspaceId") {
                        type = NavType.IntType
                        defaultValue = 0
                    })
                ) { backStackEntry ->
                    NotesScreen(
                        initialWorkspaceId = backStackEntry.arguments?.getInt("workspaceId")?.takeIf { it > 0 },
                        onBack = { navController.popBackStack() },
                        onNavigateDashboard = { navController.popBackStack(LifeTreeRoutes.DASHBOARD, false) },
                        onNavigateTasks = { workspaceId ->
                            navController.navigate(LifeTreeRoutes.tasks(workspaceId)) {
                                popUpTo(LifeTreeRoutes.DASHBOARD)
                                launchSingleTop = true
                            }
                        },
                        onNavigateCalendar = openCalendar,
                        onNavigateSettings = {
                            navController.navigate(LifeTreeRoutes.SETTINGS) { launchSingleTop = true }
                        },
                        onSignIn = endSession
                    )
                }

                composable(
                    route = LifeTreeRoutes.CALENDAR,
                    arguments = listOf(navArgument("workspaceId") {
                        type = NavType.IntType
                        defaultValue = 0
                    })
                ) { entry ->
                    CalendarScreen(
                        initialWorkspaceId = entry.arguments?.getInt("workspaceId")?.takeIf { it > 0 },
                        onBack = { navController.popBackStack() },
                        onDashboard = { navController.popBackStack(LifeTreeRoutes.DASHBOARD, false) },
                        onTasks = { id ->
                            navController.navigate(LifeTreeRoutes.tasks(id, allStatuses = true)) {
                                popUpTo(LifeTreeRoutes.DASHBOARD)
                                launchSingleTop = true
                            }
                        },
                        onNotes = { id ->
                            navController.navigate(LifeTreeRoutes.notes(id)) {
                                popUpTo(LifeTreeRoutes.DASHBOARD)
                                launchSingleTop = true
                            }
                        },
                        onSettings = { navController.navigate(LifeTreeRoutes.SETTINGS) { launchSingleTop = true } }
                    )
                }

                composable(LifeTreeRoutes.SETTINGS) {
                    val profile by sessionViewModel.profile.collectAsStateWithLifecycle()
                    SettingsScreen(
                        onBack = { navController.popBackStack() },
                        onDashboard = { navController.popBackStack(LifeTreeRoutes.DASHBOARD, false) },
                        onTasks = {
                            if (!navController.popBackStack(LifeTreeRoutes.TASKS_WITH_WORKSPACE, false)) {
                                navController.navigate(LifeTreeRoutes.tasks(null)) {
                                    popUpTo(LifeTreeRoutes.DASHBOARD)
                                }
                            }
                        },
                        onNotes = {
                            if (!navController.popBackStack(LifeTreeRoutes.NOTES_WITH_WORKSPACE, false)) {
                                navController.navigate(LifeTreeRoutes.notes(null)) {
                                    popUpTo(LifeTreeRoutes.DASHBOARD)
                                }
                            }
                        },
                        onCalendar = {
                            if (!navController.popBackStack(LifeTreeRoutes.CALENDAR, false)) openCalendar(null)
                        },
                        cachedProfile = profile,
                        onProfileChanged = sessionViewModel::updateProfile,
                        onEndSession = endSession,
                        onAccountDeleted = {
                            navController.popBackStack(LifeTreeRoutes.DASHBOARD, inclusive = true)
                            sessionViewModel.deleteAccountSession()
                        }
                    )
                }

                composable(LifeTreeRoutes.LOGIN) {
                    LoginScreen(
                        viewModelFactory =
                            AppModule.provideLoginViewModelFactory(context),

                        onLoginSuccess = {
                            navController.navigate(
                                LifeTreeRoutes.DASHBOARD
                            ) {
                                popUpTo(
                                    LifeTreeRoutes.LOGIN
                                ) {
                                    inclusive = true
                                }
                            }
                        },

                        onRegister = {
                            navController.navigate(
                                LifeTreeRoutes.REGISTER
                            )
                        },

                        onBack = {
                            if (sessionViewModel.loginAfterSignOut && navController.previousBackStackEntry == null) {
                                navController.navigate(LifeTreeRoutes.WELCOME) {
                                    popUpTo(LifeTreeRoutes.LOGIN) { inclusive = true }
                                }
                            } else {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(LifeTreeRoutes.REGISTER) {
                    RegisterScreen(
                        viewModelFactory =
                            AppModule.provideRegisterViewModelFactory(context),

                        onRegisterSuccess = {
                            navController.navigate(
                                LifeTreeRoutes.DASHBOARD
                            ) {
                                popUpTo(
                                    LifeTreeRoutes.REGISTER
                                ) {
                                    inclusive = true
                                }
                            }
                        },

                        onLogin = {
                            navController.popBackStack()
                        },

                        onBack = {
                            navController.popBackStack()
                        }
                    )
                }
            }
        }

        SessionState.UNAUTHENTICATED -> {
            NavHost(
                navController = navController,
                startDestination = if (sessionViewModel.loginAfterSignOut) LifeTreeRoutes.LOGIN else LifeTreeRoutes.WELCOME
            ) {

                composable(LifeTreeRoutes.WELCOME) {
                    WelcomeScreen(
                        onContinue = {
                            navController.navigate(
                                LifeTreeRoutes.LOGIN
                            )
                        }
                    )
                }

                composable(LifeTreeRoutes.LOGIN) {
                    LoginScreen(
                        viewModelFactory =
                            AppModule.provideLoginViewModelFactory(context),

                        onLoginSuccess = {
                            sessionViewModel.markAuthenticated()
                        },

                        onRegister = {
                            navController.navigate(
                                LifeTreeRoutes.REGISTER
                            )
                        },

                        onBack = {
                            if (sessionViewModel.loginAfterSignOut && navController.previousBackStackEntry == null) {
                                navController.navigate(LifeTreeRoutes.WELCOME) {
                                    popUpTo(LifeTreeRoutes.LOGIN) { inclusive = true }
                                }
                            } else {
                                navController.popBackStack()
                            }
                        }
                    )
                }

                composable(LifeTreeRoutes.REGISTER) {
                    RegisterScreen(
                        viewModelFactory =
                            AppModule.provideRegisterViewModelFactory(context),

                        onRegisterSuccess = {
                            navController.popBackStack()
                        },

                        onLogin = {
                            navController.popBackStack()
                        },

                        onBack = {
                            navController.popBackStack()
                        }
                    )
                }

            }
        }

        SessionState.UNAVAILABLE, SessionState.SIGN_OUT_FAILED -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        text = if (sessionState == SessionState.SIGN_OUT_FAILED) {
                            "Не удалось очистить данные сессии. Повторите выход."
                        } else {
                            "Не удалось проверить сессию. Проверьте подключение и повторите попытку."
                        },
                        style = MaterialTheme.typography.bodyLarge
                    )
                    if (sessionState == SessionState.SIGN_OUT_FAILED) {
                        Button(onClick = sessionViewModel::logout) { Text("Повторить выход") }
                    } else {
                        Button(onClick = sessionViewModel::retrySessionCheck) { Text("Повторить") }
                        TextButton(onClick = endSession) { Text("Перейти ко входу") }
                    }
                }
            }
        }
    }
}