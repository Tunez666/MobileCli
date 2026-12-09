package com.tunez.lifetree.di

import android.content.Context
import androidx.lifecycle.ViewModelProvider
import com.tunez.lifetree.data.api.ApiClient
import com.tunez.lifetree.data.local.TokenStorage
import com.tunez.lifetree.data.repository.AuthRepository
import com.tunez.lifetree.data.repository.NotesRepository
import com.tunez.lifetree.data.repository.TaskRepository
import com.tunez.lifetree.data.repository.UsersRepository
import com.tunez.lifetree.data.repository.WorkspaceRepository
import com.tunez.lifetree.viewmodel.auth.LoginViewModelFactory
import com.tunez.lifetree.viewmodel.auth.RegisterViewModelFactory
import com.tunez.lifetree.viewmodel.auth.SessionViewModelFactory
import com.tunez.lifetree.viewmodel.dashboard.DashboardViewModelFactory
import com.tunez.lifetree.viewmodel.notes.NotesViewModelFactory
import com.tunez.lifetree.viewmodel.settings.SettingsViewModelFactory
import com.tunez.lifetree.viewmodel.tasks.TasksViewModelFactory

object AppModule {

    fun provideTokenStorage(
        context: Context
    ): TokenStorage {
        return TokenStorage(
            context.applicationContext
        )
    }

    fun provideAuthRepository(
        context: Context
    ): AuthRepository {

        val tokenStorage =
            provideTokenStorage(context)

        val authApi =
            ApiClient.createAuthApi(
                tokenStorage = tokenStorage
            )

        return AuthRepository(
            authApi = authApi,
            tokenStorage = tokenStorage
        )
    }

    fun provideWorkspaceRepository(
        context: Context
    ): WorkspaceRepository {

        val tokenStorage =
            provideTokenStorage(context)

        val workspaceApi =
            ApiClient.createWorkspaceApi(
                tokenStorage = tokenStorage
            )

        return WorkspaceRepository(
            workspaceApi = workspaceApi
        )
    }

    fun provideTaskRepository(
        context: Context
    ): TaskRepository {
        val taskApi = ApiClient.createTaskApi(
            tokenStorage = provideTokenStorage(context)
        )
        return TaskRepository(taskApi)
    }

    fun provideRegisterViewModelFactory(
        context: Context
    ): RegisterViewModelFactory {

        return RegisterViewModelFactory(
            authRepository = provideAuthRepository(context)
        )
    }

    fun provideLoginViewModelFactory(
        context: Context
    ): LoginViewModelFactory {

        return LoginViewModelFactory(
            authRepository = provideAuthRepository(context)
        )
    }

    fun provideSessionViewModelFactory(
        context: Context
    ): SessionViewModelFactory {

        return SessionViewModelFactory(
            authRepository = provideAuthRepository(context)
        )
    }

    fun provideDashboardViewModelFactory(
        context: Context
    ): DashboardViewModelFactory {

        return DashboardViewModelFactory(
            workspaceRepository = provideWorkspaceRepository(context),
            taskRepository = provideTaskRepository(context)
        )
    }

    fun provideSettingsViewModelFactory(context: Context): SettingsViewModelFactory =
        SettingsViewModelFactory(UsersRepository(ApiClient.createUsersApi(provideTokenStorage(context))))

    fun provideNotesViewModelFactory(
        context: Context,
        initialWorkspaceId: Int?
    ): NotesViewModelFactory = NotesViewModelFactory(
        workspaces = provideWorkspaceRepository(context),
        repository = NotesRepository(ApiClient.createNotesApi(provideTokenStorage(context))),
        initialWorkspaceId = initialWorkspaceId
    )

    fun provideTasksViewModelFactory(
        context: Context,
        initialWorkspaceId: Int?,
        initialAllStatuses: Boolean
    ): TasksViewModelFactory {
        return TasksViewModelFactory(
            workspaceRepository = provideWorkspaceRepository(context),
            taskRepository = provideTaskRepository(context),
            initialWorkspaceId = initialWorkspaceId,
            initialAllStatuses = initialAllStatuses
        )
    }
}