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
import com.tunez.lifetree.ui.screens.dashboard.DashboardScreen
import com.tunez.lifetree.ui.screens.tasks.TasksScreen
import com.tunez.lifetree.ui.screens.welcome.WelcomeScreen
import com.tunez.lifetree.viewmodel.auth.SessionState
import com.tunez.lifetree.viewmodel.auth.SessionViewModel

object LifeTreeRoutes {
    const val WELCOME = "welcome"
    const val LOGIN = "login"
    const val REGISTER = "register"
    const val DASHBOARD = "dashboard"
    const val DASHBOARD_REFRESH = "dashboard_refresh"
    const val TASKS = "tasks"
    const val TASKS_WITH_WORKSPACE = "tasks?workspaceId={workspaceId}"

    fun tasks(workspaceId: Int?): String = "tasks?workspaceId=${workspaceId ?: 0}"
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

    when (sessionState) {

        SessionState.CHECKING -> {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        SessionState.AUTHENTICATED -> {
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
                        onNavigateToTasks = { workspaceId ->
                            navController.navigate(LifeTreeRoutes.tasks(workspaceId))
                        }
                    )
                }

                composable(
                    route = LifeTreeRoutes.TASKS_WITH_WORKSPACE,
                    arguments = listOf(
                        navArgument("workspaceId") {
                            type = NavType.IntType
                            defaultValue = 0
                        }
                    )
                ) { backStackEntry ->
                    TasksScreen(
                        initialWorkspaceId = backStackEntry.arguments
                            ?.getInt("workspaceId")
                            ?.takeIf { it > 0 },
                        onNavigateDashboard = {
                            navController.previousBackStackEntry?.savedStateHandle?.let { stateHandle ->
                                val previousToken = stateHandle.get<Long>(LifeTreeRoutes.DASHBOARD_REFRESH) ?: 0L
                                stateHandle[LifeTreeRoutes.DASHBOARD_REFRESH] = previousToken + 1L
                            }
                            navController.popBackStack()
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
                            navController.popBackStack()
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
                startDestination = LifeTreeRoutes.WELCOME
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
                            navController.popBackStack()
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

        SessionState.UNAVAILABLE -> {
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
                        text = "Не удалось проверить сессию. Проверьте подключение и повторите попытку.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Button(onClick = sessionViewModel::retrySessionCheck) {
                        Text("Повторить")
                    }
                    TextButton(onClick = sessionViewModel::logout) {
                        Text("Перейти ко входу")
                    }
                }
            }
        }
    }
}