package com.tunez.lifetree.ui.screens.settings

import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tunez.lifetree.R
import com.tunez.lifetree.data.model.user.User
import com.tunez.lifetree.data.sync.OfflineRuntime
import com.tunez.lifetree.di.AppModule
import com.tunez.lifetree.ui.components.AdaptivePageNavigation
import com.tunez.lifetree.ui.components.RefreshPage
import com.tunez.lifetree.ui.components.SyncControls
import com.tunez.lifetree.ui.screens.dashboard.SidebarNavigation
import com.tunez.lifetree.ui.screens.dashboard.SidebarToggleButton
import com.tunez.lifetree.viewmodel.settings.SettingsOperation
import com.tunez.lifetree.viewmodel.settings.SettingsViewModel
import kotlinx.coroutines.launch

private enum class SettingsDialog { Name, Email, Password, Logout, Delete }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onDashboard: () -> Unit,
    onTasks: () -> Unit,
    onNotes: () -> Unit,
    onCalendar: () -> Unit,
    cachedProfile: User?,
    onProfileChanged: (User) -> Unit,
    onEndSession: () -> Unit,
    onAccountDeleted: () -> Unit
) {
    val context = LocalContext.current
    val sync = remember(context) { OfflineRuntime.get(context) }
    val syncStatus by sync.status.collectAsStateWithLifecycle()
    var refreshingSync by remember { mutableStateOf(false) }
    val factory = remember(context) { AppModule.provideSettingsViewModelFactory(context) }
    val model: SettingsViewModel = viewModel(factory = factory)
    val state by model.state.collectAsStateWithLifecycle()
    val profile = if (state.sessionEnding) null else state.profile ?: cachedProfile
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    var sidebarVisible by rememberSaveable { mutableStateOf(true) }
    val closeDrawer: () -> Unit = { if (!wide) scope.launch { drawer.close() } }
    val mutatingAccount = state.sessionEnding || state.operation?.let {
        it != SettingsOperation.Load && it != SettingsOperation.Refresh
    } == true
    val profileEditable = syncStatus.online && profile != null && !state.busy && state.loadError?.expiredSession != true

    LaunchedEffect(state.profile) {
        state.profile?.let(onProfileChanged)
    }
    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        dialog = null
        model.clearMessage()
        scope.launch { snackbar.showSnackbar(message) }
    }
    LaunchedEffect(state.sessionEnding) {
        if (state.sessionEnding) {
            Toast.makeText(context, "Аккаунт успешно удалён", Toast.LENGTH_SHORT).show()
            onAccountDeleted()
        }
    }
    BackHandler {
        if (!wide && drawer.isOpen) closeDrawer() else if (!mutatingAccount) onBack()
    }

    fun openDialog(target: SettingsDialog) {
        if (!mutatingAccount) {
            model.clearActionError()
            dialog = target
        }
    }

    fun navigate(action: () -> Unit) {
        closeDrawer()
        if (!mutatingAccount) action()
    }

    AdaptivePageNavigation(
        wide = wide,
        sidebarVisible = sidebarVisible,
        drawerState = drawer,
        gesturesEnabled = !mutatingAccount,
        sidebar = {
            SidebarNavigation(
                onCreateWorkspaceClick = null,
                selectedSection = "settings",
                onDashboardClick = { navigate(onDashboard) },
                onTasksClick = { navigate(onTasks) },
                onNotesClick = { navigate(onNotes) },
                onCalendarClick = { navigate(onCalendar) },
                onSettingsClick = closeDrawer,
                onCloseClick = { if (wide) sidebarVisible = false else closeDrawer() }
            )
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Настройки") },
                    navigationIcon = {
                        SidebarToggleButton(onClick = {
                            if (!mutatingAccount) {
                                if (wide) sidebarVisible = !sidebarVisible else scope.launch { drawer.open() }
                            }
                        })
                    }
                )
            },
            snackbarHost = { SnackbarHost(snackbar) }
        ) { padding ->
            RefreshPage(
                modifier = Modifier.fillMaxSize().padding(padding),
                refreshing = refreshingSync || state.operation == SettingsOperation.Refresh,
                enabled = !state.busy && !refreshingSync && dialog == null,
                onRefresh = {
                    if (!refreshingSync) {
                        refreshingSync = true
                        model.refresh()
                        scope.launch {
                            try {
                                sync.refreshFromServer()
                            } finally {
                                refreshingSync = false
                            }
                        }
                    }
                }
            ) {
                LazyColumn(
                    modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (profile != null) {
                        item { ProfileCard(profile) }
                    } else if (state.operation == SettingsOperation.Load) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                    }
                    state.loadError?.let { error ->
                        item { SettingsErrorText(error, onEndSession, onRetry = model::reload) }
                    }
                    item {
                        SettingsSection("Профиль") {
                            SettingsAction("Изменить имя пользователя", enabled = profileEditable) {
                                openDialog(SettingsDialog.Name)
                            }
                            SettingsDivider()
                            SettingsAction("Изменить электронную почту", enabled = profileEditable) {
                                openDialog(SettingsDialog.Email)
                            }
                            if (!syncStatus.online) {
                                Text(
                                    "Для изменения имени, почты или пароля подключитесь к интернету",
                                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    item {
                        SettingsSection("Безопасность") {
                            SettingsAction("Изменить пароль", enabled = profileEditable) {
                                openDialog(SettingsDialog.Password)
                            }
                        }
                    }
                    item {
                        SettingsSection("Аккаунт") {
                            SettingsAction("Выйти из аккаунта", enabled = !mutatingAccount) {
                                openDialog(SettingsDialog.Logout)
                            }
                            SettingsDivider()
                            SettingsAction(
                                text = "Удалить аккаунт",
                                enabled = syncStatus.online && !state.busy && state.loadError?.expiredSession != true,
                                destructive = true
                            ) { openDialog(SettingsDialog.Delete) }
                            if (!syncStatus.online) {
                                Text(
                                    "Для удаления аккаунта подключитесь к интернету",
                                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                    item {
                        SettingsSection("Синхронизация") {
                            SyncControls(syncStatus, sync, onEndSession)
                        }
                    }
                    item {
                        SettingsSection("Уведомления") {
                            TaskReminderSettings(sync)
                        }
                    }
                    item {
                        SettingsSection("О приложении") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(context.getString(R.string.app_name), style = MaterialTheme.typography.titleSmall)
                                val version = remember(context) { installedVersion(context) }
                                if (version != null) {
                                    Text(
                                        "Версия $version",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val dismiss: () -> Unit = {
        if (!mutatingAccount) {
            dialog = null
            model.clearActionError()
        }
    }
    when (dialog) {
        SettingsDialog.Name -> profile?.let {
            ProfileEditDialog(
                current = it.username,
                editEmail = false,
                online = syncStatus.online,
                busy = state.busy,
                error = state.actionError,
                onSignIn = onEndSession,
                onDismiss = dismiss,
                onSave = model::changeName
            )
        }
        SettingsDialog.Email -> profile?.let {
            ProfileEditDialog(
                current = it.email,
                editEmail = true,
                online = syncStatus.online,
                busy = state.busy,
                error = state.actionError,
                onSignIn = onEndSession,
                onDismiss = dismiss,
                onSave = model::changeEmail
            )
        }
        SettingsDialog.Password -> PasswordEditDialog(
            online = syncStatus.online,
            busy = state.busy,
            error = state.actionError,
            onSignIn = onEndSession,
            onDismiss = dismiss,
            onSave = model::changePassword
        )
        SettingsDialog.Logout -> LogoutDialog(syncStatus.pending, onDismiss = dismiss, onConfirm = onEndSession)
        SettingsDialog.Delete -> DeleteAccountDialog(
            busy = state.busy,
            error = state.actionError,
            onSignIn = onEndSession,
            onDismiss = dismiss,
            onDelete = model::deleteAccount
        )
        null -> Unit
    }
}

@Composable
private fun ProfileCard(profile: User) {
    val name = profile.username.trim()
    val initial = if (name.isEmpty()) "?" else String(Character.toChars(name.codePointAt(0))).uppercase()
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(initial, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    profile.email,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleMedium)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsAction(text: String, enabled: Boolean, destructive: Boolean = false, onClick: () -> Unit) {
    TextButton(onClick = onClick, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
            Text(
                text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (destructive && enabled) MaterialTheme.colorScheme.error
                else androidx.compose.ui.graphics.Color.Unspecified
            )
        }
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

@Suppress("DEPRECATION")
private fun installedVersion(context: Context): String? =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName

