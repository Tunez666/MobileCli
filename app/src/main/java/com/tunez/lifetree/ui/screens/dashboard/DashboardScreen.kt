package com.tunez.lifetree.ui.screens.dashboard

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tunez.lifetree.R
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.sync.OfflineRuntime
import com.tunez.lifetree.di.AppModule
import com.tunez.lifetree.ui.components.LifeTreeMenuAction
import com.tunez.lifetree.ui.components.MoreActionsButton
import com.tunez.lifetree.ui.components.NavigationIcon
import com.tunez.lifetree.ui.components.NavigationSymbol
import com.tunez.lifetree.ui.components.RefreshPage
import com.tunez.lifetree.ui.components.SyncStatusLine
import com.tunez.lifetree.viewmodel.dashboard.CreateWorkspaceUiState
import com.tunez.lifetree.viewmodel.dashboard.DashboardUiState
import com.tunez.lifetree.viewmodel.dashboard.DashboardViewModel
import com.tunez.lifetree.viewmodel.dashboard.DashboardViewModelFactory
import com.tunez.lifetree.viewmodel.dashboard.WorkspaceChangeState
import com.tunez.lifetree.viewmodel.dashboard.WorkspaceTaskPreviewState
import kotlinx.coroutines.launch
import java.time.LocalTime
import com.tunez.lifetree.ui.components.LifeTreeMenu
import com.tunez.lifetree.ui.components.FormFieldShape
import com.tunez.lifetree.ui.components.FormDialogShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onNavigateToTasks: (Int?, Boolean) -> Unit,
    onNavigateToNotes: (Int?) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCalendar: (Int?) -> Unit,
    refreshToken: Long = 0L
) {
    val context = LocalContext.current
    val sync = remember(context) { OfflineRuntime.get(context) }
    val syncStatus by sync.status.collectAsStateWithLifecycle()
    val viewModel: DashboardViewModel = viewModel(
        factory = AppModule.provideDashboardViewModelFactory(context)
    )
    LaunchedEffect(refreshToken) {
        if (refreshToken != 0L) viewModel.loadDashboard()
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isRefreshing by viewModel.isRefreshing.collectAsStateWithLifecycle()
    val createWorkspaceState by viewModel.createWorkspaceState.collectAsStateWithLifecycle()
    val selectedWorkspaceId by viewModel.selectedWorkspaceId.collectAsStateWithLifecycle()
    val workspaceChangeState by viewModel.workspaceChangeState.collectAsStateWithLifecycle()
    var workspaceAction by rememberSaveable { mutableStateOf<WorkspaceAction?>(null) }
    var workspaceActionId by rememberSaveable { mutableStateOf<Int?>(null) }
    var workspaceActionVersion by rememberSaveable { mutableStateOf<Int?>(null) }
    var workspaceName by rememberSaveable { mutableStateOf("") }
    var workspaceDescription by rememberSaveable { mutableStateOf("") }
    var originalName by rememberSaveable { mutableStateOf("") }
    var originalDescription by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(workspaceChangeState) {
        if (workspaceChangeState == WorkspaceChangeState.Success) {
            workspaceAction = null
            viewModel.resetWorkspaceChangeState()
        }
    }

    val onWorkspaceAction: (Workspace, WorkspaceAction) -> Unit = { workspace, action ->
        if (!isRefreshing) {
            viewModel.resetWorkspaceChangeState()
            workspaceActionId = workspace.id
            workspaceActionVersion = workspace.version
            workspaceName = workspace.name
            originalName = workspace.name
            workspaceDescription = workspace.description.orEmpty()
            originalDescription = workspaceDescription
            workspaceAction = action
        }
    }

    val action = workspaceAction
    val actionId = workspaceActionId
    if (action != null && actionId != null && workspaceChangeState != WorkspaceChangeState.Success) {
        WorkspaceActionDialog(
            action = action,
            name = workspaceName,
            onNameChange = { workspaceName = it },
            description = workspaceDescription,
            onDescriptionChange = { workspaceDescription = it },
            state = workspaceChangeState,
            onDismiss = {
                workspaceAction = null
                viewModel.resetWorkspaceChangeState()
            },
            onConfirm = {
                when (action) {
                    WorkspaceAction.Rename -> viewModel.updateWorkspace(
                        id = actionId,
                        name = workspaceName.trim().takeIf { it != originalName },
                        description = workspaceDescription.trim().takeIf(String::isNotEmpty),
                        changeDescription = workspaceDescription.trim() != originalDescription,
                        version = workspaceActionVersion
                    )
                    WorkspaceAction.Delete -> viewModel.deleteWorkspace(actionId, workspaceActionVersion)
                }
            }
        )
    }

    val showCreateWorkspaceDialog = remember { mutableStateOf(false) }
    val newWorkspaceName = remember { mutableStateOf("") }
    val newWorkspaceDescription = remember { mutableStateOf("") }

    val timeOfDayGreeting = remember { getTimeOfDayGreeting() }

    // Handle create workspace dialog state changes
    androidx.compose.runtime.LaunchedEffect(createWorkspaceState) {
        when (createWorkspaceState) {
            CreateWorkspaceUiState.Success -> {
                showCreateWorkspaceDialog.value = false
                newWorkspaceName.value = ""
                newWorkspaceDescription.value = ""
                viewModel.resetCreateWorkspaceState()
            }
            is CreateWorkspaceUiState.Error -> {
                // Keep dialog open to show error
            }
            else -> {}
        }
    }

    val isTablet = LocalConfiguration.current.screenWidthDp >= 600
    var isSidebarVisible by rememberSaveable { mutableStateOf(true) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val openDrawer: () -> Unit = { coroutineScope.launch { drawerState.open() } }
    val closeDrawer: () -> Unit = { coroutineScope.launch { drawerState.close() } }
    val onCreateWorkspace: () -> Unit = { if (!isRefreshing) showCreateWorkspaceDialog.value = true }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isTablet,
        drawerContent = {
            if (!isTablet) {
                ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                    SidebarNavigation(
                        onCreateWorkspaceClick = onCreateWorkspace,
                        selectedSection = "dashboard",
                        onDashboardClick = closeDrawer,
                        onTasksClick = {
                            closeDrawer()
                            onNavigateToTasks(selectedWorkspaceId, false)
                        },
                        onNotesClick = {
                            closeDrawer()
                            onNavigateToNotes(selectedWorkspaceId)
                        },
                        onCalendarClick = {
                            closeDrawer()
                            onNavigateToCalendar(selectedWorkspaceId)
                        },
                        onSettingsClick = {
                            closeDrawer()
                            onNavigateToSettings()
                        },
                        onCloseClick = closeDrawer
                    )
                }
            }
        }
    ) {
        Scaffold(
            topBar = {
                Column(modifier = if (isTablet) Modifier.statusBarsPadding() else Modifier) {
                    if (!isTablet) {
                        TopAppBar(
                            title = { Text("LifeTree") },
                            navigationIcon = { SidebarToggleButton(onClick = openDrawer) },
                            colors = TopAppBarDefaults.topAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            )
                        )
                    }
                    SyncStatusLine(syncStatus, Modifier.padding(horizontal = 16.dp, vertical = 6.dp), maxLines = 1)
                }
            }
        ) { innerPadding ->
            if (isTablet) {
                TabletLayout(
                    innerPadding = innerPadding,
                    uiState = uiState,
                    timeOfDayGreeting = timeOfDayGreeting,
                    selectedWorkspaceId = selectedWorkspaceId,
                    isSidebarVisible = isSidebarVisible,
                    onHideSidebar = { isSidebarVisible = false },
                    onShowSidebar = { isSidebarVisible = true },
                    isRefreshing = isRefreshing,
                    onRefresh = viewModel::refreshDashboard,
                    onNavigateToNotes = onNavigateToNotes,
                    onNavigateToSettings = onNavigateToSettings,
                    onNavigateToCalendar = onNavigateToCalendar,
                    onCreateWorkspaceClick = onCreateWorkspace,
                    onWorkspaceClick = { viewModel.selectWorkspace(it.id) },
                    onWorkspaceAction = onWorkspaceAction,
                    onRetry = viewModel::loadDashboard,
                    onNavigateToTasks = onNavigateToTasks,
                    onRetryWorkspacePreview = viewModel::retryWorkspacePreview
                )
            } else {
                PhoneLayout(
                    innerPadding = innerPadding,
                    isRefreshing = isRefreshing,
                    onRefresh = viewModel::refreshDashboard,
                    uiState = uiState,
                    timeOfDayGreeting = timeOfDayGreeting,
                    selectedWorkspaceId = selectedWorkspaceId,
                    onCreateWorkspaceClick = onCreateWorkspace,
                    onWorkspaceClick = { viewModel.selectWorkspace(it.id) },
                    onWorkspaceAction = onWorkspaceAction,
                    onRetry = viewModel::loadDashboard,
                    onNavigateToTasks = { id -> onNavigateToTasks(id, true) },
                    onRetryWorkspacePreview = viewModel::retryWorkspacePreview
                )
            }
        }
    }

    // Create Workspace Dialog
    if (showCreateWorkspaceDialog.value) {
        CreateWorkspaceDialog(
            onDismiss = { showCreateWorkspaceDialog.value = false },
            onCreate = { name, description ->
                viewModel.createWorkspace(name, description)
            },
            createWorkspaceState = createWorkspaceState,
            name = newWorkspaceName,
            description = newWorkspaceDescription
        )
    }
}

private enum class WorkspaceAction(val label: Int) {
    Rename(R.string.workspace_rename),
    Delete(R.string.workspace_delete)
}

@Composable
private fun WorkspaceActionDialog(
    action: WorkspaceAction,
    name: String,
    onNameChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    state: WorkspaceChangeState,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val saving = state == WorkspaceChangeState.Loading
    val renaming = action == WorkspaceAction.Rename
    val validName = name.trim().length in 3..100
    AlertDialog(
        shape = FormDialogShape,
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Text(stringResource(if (renaming) R.string.workspace_rename else R.string.workspace_delete_title))
        },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (renaming) {
                    OutlinedTextField(
                        shape = FormFieldShape,
                        value = name,
                        onValueChange = onNameChange,
                        enabled = !saving,
                        singleLine = true,
                        label = { Text(stringResource(R.string.workspace_name)) },
                        isError = !validName,
                        supportingText = {
                            if (!validName) Text(stringResource(R.string.workspace_name_length))
                        }
                    )
                    OutlinedTextField(
                        shape = FormFieldShape,
                        value = description,
                        onValueChange = { onDescriptionChange(it.take(500)) },
                        enabled = !saving,
                        label = { Text("Описание") },
                        minLines = 2,
                        maxLines = 4
                    )
                } else {
                    Text(stringResource(R.string.workspace_delete_message))
                }
                if (state is WorkspaceChangeState.Error) {
                    Text(state.message, color = MaterialTheme.colorScheme.error)
                }
                if (saving) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !saving && (!renaming || validName)) {
                Text(
                    stringResource(if (renaming) R.string.workspace_save else R.string.workspace_delete),
                    color = if (!renaming && !saving) MaterialTheme.colorScheme.error else Color.Unspecified
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) {
                Text(stringResource(R.string.workspace_cancel))
            }
        }
    )
}

@Composable
private fun PhoneLayout(
    innerPadding: androidx.compose.foundation.layout.PaddingValues,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    uiState: DashboardUiState,
    timeOfDayGreeting: String,
    selectedWorkspaceId: Int?,
    onCreateWorkspaceClick: () -> Unit,
    onWorkspaceClick: (Workspace) -> Unit,
    onWorkspaceAction: (Workspace, WorkspaceAction) -> Unit,
    onRetry: () -> Unit,
    onNavigateToTasks: (Int?) -> Unit,
    onRetryWorkspacePreview: (Int) -> Unit
) {
    RefreshPage(
        refreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize().padding(innerPadding)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(16.dp)
        ) {
            item {
                WelcomeCard(greeting = timeOfDayGreeting, compact = true)
            }
            item {
                WorkspacesSection(
                    uiState = uiState,
                    selectedWorkspaceId = selectedWorkspaceId,
                    onCreateWorkspaceClick = onCreateWorkspaceClick,
                    onWorkspaceClick = onWorkspaceClick,
                    onWorkspaceAction = onWorkspaceAction,
                    onRetry = onRetry,
                    onNavigateToTasks = onNavigateToTasks,
                    onRetryWorkspacePreview = onRetryWorkspacePreview,
                    isTablet = false
                )
            }
        }
    }
}

@Composable
private fun TabletLayout(
    innerPadding: androidx.compose.foundation.layout.PaddingValues,
    uiState: DashboardUiState,
    timeOfDayGreeting: String,
    selectedWorkspaceId: Int?,
    isSidebarVisible: Boolean,
    onHideSidebar: () -> Unit,
    onShowSidebar: () -> Unit,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
    onNavigateToNotes: (Int?) -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCalendar: (Int?) -> Unit,
    onCreateWorkspaceClick: () -> Unit,
    onWorkspaceClick: (Workspace) -> Unit,
    onWorkspaceAction: (Workspace, WorkspaceAction) -> Unit,
    onRetry: () -> Unit,
    onNavigateToTasks: (Int?, Boolean) -> Unit,
    onRetryWorkspacePreview: (Int) -> Unit
) {
    Box(modifier = androidx.compose.ui.Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Row(
            modifier = androidx.compose.ui.Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            if (isSidebarVisible) {
                SidebarNavigation(
                    onCreateWorkspaceClick = onCreateWorkspaceClick,
                    selectedSection = "dashboard",
                    onDashboardClick = {},
                    onTasksClick = { onNavigateToTasks(selectedWorkspaceId, false) },
                    onNotesClick = { onNavigateToNotes(selectedWorkspaceId) },
                    onCalendarClick = { onNavigateToCalendar(selectedWorkspaceId) },
                    onSettingsClick = onNavigateToSettings,
                    onCloseClick = onHideSidebar
                )
            }

            RefreshPage(
                refreshing = isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.weight(1f).fillMaxHeight()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().then(
                        if (uiState is DashboardUiState.Success) Modifier
                        else Modifier.verticalScroll(rememberScrollState())
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!isSidebarVisible) {
                        SidebarToggleButton(onClick = onShowSidebar)
                    }
                    WelcomeCard(greeting = timeOfDayGreeting)

                    WorkspacesSection(
                        uiState = uiState,
                        selectedWorkspaceId = selectedWorkspaceId,
                        onCreateWorkspaceClick = onCreateWorkspaceClick,
                        onWorkspaceClick = onWorkspaceClick,
                        onWorkspaceAction = onWorkspaceAction,
                        onRetry = onRetry,
                        onNavigateToTasks = { id -> onNavigateToTasks(id, true) },
                        onRetryWorkspacePreview = onRetryWorkspacePreview,
                        isTablet = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
fun WelcomeCard(greeting: String, compact: Boolean = false) {
    Card(
        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(24.dp)
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier.padding(if (compact) 16.dp else 24.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
                Text(
                    text = "Привет!",
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$greeting, чтобы продолжить работу над своими проектами.",
                    style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun WorkspacesSection(
    uiState: DashboardUiState,
    selectedWorkspaceId: Int?,
    onCreateWorkspaceClick: () -> Unit,
    onWorkspaceClick: (Workspace) -> Unit,
    onWorkspaceAction: (Workspace, WorkspaceAction) -> Unit,
    onRetry: () -> Unit,
    onNavigateToTasks: (Int?) -> Unit,
    onRetryWorkspacePreview: (Int) -> Unit,
    isTablet: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Рабочие пространства",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            if (!isTablet) {
                TextButton(onClick = onCreateWorkspaceClick) {
                    Text("Создать")
                }
            }
        }

        when (uiState) {
            is DashboardUiState.Loading -> {
                Box(
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth().height(200.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            is DashboardUiState.Empty -> {
                EmptyWorkspacesState(onCreateWorkspaceClick = onCreateWorkspaceClick)
            }
            is DashboardUiState.Error -> {
                ErrorState(message = uiState.message, onRetry = onRetry)
            }
            is DashboardUiState.Success -> {
                if (isTablet) {
                    WorkspacesGrid(
                        workspaces = uiState.workspaces,
                        selectedWorkspaceId = selectedWorkspaceId,
                        onWorkspaceClick = onWorkspaceClick,
                        onWorkspaceAction = onWorkspaceAction,
                        taskPreviews = uiState.taskPreviews,
                        onOpenTasks = onNavigateToTasks,
                        onRetryPreview = onRetryWorkspacePreview,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    WorkspacesList(
                        workspaces = uiState.workspaces,
                        selectedWorkspaceId = selectedWorkspaceId,
                        onWorkspaceClick = onWorkspaceClick,
                        onWorkspaceAction = onWorkspaceAction,
                        taskPreviews = uiState.taskPreviews,
                        onOpenTasks = onNavigateToTasks,
                        onRetryPreview = onRetryWorkspacePreview
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkspacesList(
    workspaces: List<Workspace>,
    selectedWorkspaceId: Int?,
    onWorkspaceClick: (Workspace) -> Unit,
    onWorkspaceAction: (Workspace, WorkspaceAction) -> Unit,
    taskPreviews: Map<Int, WorkspaceTaskPreviewState>,
    onOpenTasks: (Int?) -> Unit,
    onRetryPreview: (Int) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        workspaces.forEach { workspace ->
            WorkspaceCard(
                workspace = workspace,
                isSelected = workspace.id == selectedWorkspaceId,
                onClick = { onWorkspaceClick(workspace) },
                onAction = { onWorkspaceAction(workspace, it) },
                taskPreview = taskPreviews[workspace.id] ?: WorkspaceTaskPreviewState.Loading,
                onOpenTasks = { onOpenTasks(workspace.id) },
                onRetryPreview = { onRetryPreview(workspace.id) }
            )
        }
    }
}

@Composable
private fun WorkspacesGrid(
    workspaces: List<Workspace>,
    selectedWorkspaceId: Int?,
    onWorkspaceClick: (Workspace) -> Unit,
    onWorkspaceAction: (Workspace, WorkspaceAction) -> Unit,
    taskPreviews: Map<Int, WorkspaceTaskPreviewState>,
    onOpenTasks: (Int?) -> Unit,
    onRetryPreview: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        modifier = modifier.fillMaxWidth(),
        columns = GridCells.Adaptive(minSize = 300.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        items(workspaces, key = { it.id }) { workspace ->
            WorkspaceCard(
                workspace = workspace,
                isSelected = workspace.id == selectedWorkspaceId,
                onClick = { onWorkspaceClick(workspace) },
                onAction = { onWorkspaceAction(workspace, it) },
                taskPreview = taskPreviews[workspace.id] ?: WorkspaceTaskPreviewState.Loading,
                onOpenTasks = { onOpenTasks(workspace.id) },
                onRetryPreview = { onRetryPreview(workspace.id) }
            )
        }
    }
}

@Composable
private fun WorkspaceCard(
    workspace: Workspace,
    isSelected: Boolean,
    onClick: () -> Unit,
    onAction: (WorkspaceAction) -> Unit,
    taskPreview: WorkspaceTaskPreviewState,
    onOpenTasks: () -> Unit,
    onRetryPreview: () -> Unit
) {
    var menuExpanded by remember(workspace.id) { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
        ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onClick = onClick,
                    onLongClickLabel = stringResource(R.string.workspace_actions),
                    onLongClick = { menuExpanded = true }
                )
                .padding(20.dp)
        ) {
            Column(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = workspace.name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface
                    )
                    Box {
                        MoreActionsButton(stringResource(R.string.workspace_actions), { menuExpanded = true })
                        LifeTreeMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            WorkspaceAction.entries.forEach { action ->
                                LifeTreeMenuAction(
                                    label = stringResource(action.label),
                                    symbol = if (action == WorkspaceAction.Delete) NavigationSymbol.Delete else NavigationSymbol.Edit,
                                    destructive = action == WorkspaceAction.Delete,
                                    onClick = {
                                        menuExpanded = false
                                        onAction(action)
                                    }
                                )
                            }
                        }
                    }
                }
                workspace.description?.takeIf { it.isNotBlank() }?.let { description ->
                    Text(
                        text = description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                WorkspaceTasksPreview(
                    state = taskPreview,
                    onOpenTasks = onOpenTasks,
                    onRetry = onRetryPreview
                )
                androidx.compose.foundation.layout.Box(
                    modifier = androidx.compose.ui.Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                ) {
                    Row(
                        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = if (isSelected) "Текущее пространство" else "Выбрать",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceTasksPreview(
    state: WorkspaceTaskPreviewState,
    onOpenTasks: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "Открытые задачи",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        when (state) {
            WorkspaceTaskPreviewState.Loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(
                    text = " Загружаем…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            is WorkspaceTaskPreviewState.Loaded -> {
                if (state.tasks.isEmpty()) {
                    Text(
                        text = "Пока нет открытых задач",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    state.tasks.take(3).forEach { task ->
                        Text(
                            text = "• ${task.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                TextButton(onClick = onOpenTasks) {
                    Text("Все задачи")
                }
            }
            WorkspaceTaskPreviewState.Error -> Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Не удалось загрузить задачи",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(onClick = onRetry) { Text("Повторить") }
            }
        }
    }
}

@Composable
fun EmptyWorkspacesState(onCreateWorkspaceClick: () -> Unit) {
    Card(
        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(24.dp)
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = androidx.compose.ui.Modifier
                .fillMaxWidth()
                .padding(32.dp)
        ) {
            Column(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = "▱",
                    fontSize = 48.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(64.dp)
                )
                Text(
                    text = "У вас пока нет рабочих пространств",
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Создайте первое пространство, чтобы начать организацию проектов и задач",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
                androidx.compose.material3.Button(onClick = onCreateWorkspaceClick) {
                    Text("Создать пространство")
                }
            }
        }
    }
}

@Composable
fun ErrorState(message: String, onRetry: () -> Unit) {
    Card(
        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        androidx.compose.foundation.layout.Box(
            modifier = androidx.compose.ui.Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Ошибка: $message",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                TextButton(onClick = onRetry) {
                    Text("Повторить")
                }
            }
        }
    }
}

@Composable
fun SidebarNavigation(
    onCreateWorkspaceClick: (() -> Unit)?,
    selectedSection: String,
    onDashboardClick: () -> Unit,
    onTasksClick: () -> Unit,
    onNotesClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCalendarClick: () -> Unit,
    onCloseClick: (() -> Unit)? = null
) {
    Card(
        modifier = androidx.compose.ui.Modifier
            .width(280.dp)
            .fillMaxHeight(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            modifier = androidx.compose.ui.Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LifeTree",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                onCloseClick?.let { close ->
                    IconButton(
                        onClick = close,
                        modifier = Modifier.semantics {
                            contentDescription = "Закрыть меню"
                        }
                    ) {
                        NavigationIcon(NavigationSymbol.Close)
                    }
                }
            }

            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))

            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                NavItem(
                    icon = NavigationSymbol.Dashboard,
                    text = "Дашборд",
                    selected = selectedSection == "dashboard",
                    enabled = true,
                    onClick = onDashboardClick
                )
                NavItem(
                    icon = NavigationSymbol.Tasks,
                    text = "Мои задачи",
                    selected = selectedSection == "tasks",
                    enabled = true,
                    onClick = onTasksClick
                )
                NavItem(
                    icon = NavigationSymbol.Notes,
                    text = "Мои заметки",
                    selected = selectedSection == "notes",
                    enabled = true,
                    onClick = onNotesClick
                )
                NavItem(
                    icon = NavigationSymbol.Calendar,
                    text = "Календарь",
                    selected = selectedSection == "calendar",
                    enabled = true,
                    onClick = onCalendarClick
                )
                NavItem(
                    icon = NavigationSymbol.Knowledge,
                    text = "База знаний"
                )
                NavItem(
                    icon = NavigationSymbol.Statistics,
                    text = "Статистика"
                )
            }

            // Create Workspace Button
            onCreateWorkspaceClick?.let { onCreate ->
                Button(
                    onClick = onCreate,
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        NavigationIcon(NavigationSymbol.Add)
                        androidx.compose.foundation.layout.Spacer(modifier = androidx.compose.ui.Modifier.width(8.dp))
                        Text("Создать пространство")
                    }
                }
            }

            // Settings
            NavItem(
                icon = NavigationSymbol.Settings,
                text = "Настройки",
                selected = selectedSection == "settings",
                enabled = true,
                onClick = onSettingsClick
            )
        }
    }
}

@Composable
fun SidebarToggleButton(onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = "Разделы" }
    ) {
        NavigationIcon(NavigationSymbol.Menu)
    }
}

@Composable
private fun NavItem(
    icon: NavigationSymbol,
    text: String,
    selected: Boolean = false,
    enabled: Boolean = selected,
    onClick: () -> Unit = {}
) {
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    TextButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.textButtonColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            contentColor = contentColor,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavigationIcon(
                symbol = icon,
                color = if (enabled) contentColor else contentColor.copy(alpha = 0.6f)
            )
            androidx.compose.foundation.layout.Spacer(modifier = androidx.compose.ui.Modifier.width(16.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            if (!enabled) {
                Text("Скоро", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreateWorkspaceDialog(
    onDismiss: () -> Unit,
    onCreate: (String, String?) -> Unit,
    createWorkspaceState: CreateWorkspaceUiState,
    name: androidx.compose.runtime.MutableState<String>,
    description: androidx.compose.runtime.MutableState<String>
) {
    val isCreating = createWorkspaceState is CreateWorkspaceUiState.Loading

    AlertDialog(
        shape = FormDialogShape,
        onDismissRequest = { if (!isCreating) onDismiss() },
        confirmButton = {
            TextButton(
                enabled = name.value.isNotBlank() && !isCreating,
                onClick = {
                    onCreate(name.value.trim(), description.value.trim().ifBlank { null })
                },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.primary
                )
            ) {
                if (isCreating) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Text("Создать")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isCreating,
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Text("Отмена")
            }
        },
        title = { Text("Новое рабочее пространство") },
        text = {
            Column(
                modifier = androidx.compose.ui.Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OutlinedTextField(
                    shape = FormFieldShape,
                    value = name.value,
                    onValueChange = { name.value = it },
                    label = { Text("Название *") },
                    placeholder = { Text("Например: Работа, Учеба, Личное") },
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = createWorkspaceState is CreateWorkspaceUiState.Error,
                    supportingText = {
                        if (createWorkspaceState is CreateWorkspaceUiState.Error) {
                            Text(createWorkspaceState.message, color = MaterialTheme.colorScheme.error)
                        }
                    }
                )
                OutlinedTextField(
                    shape = FormFieldShape,
                    value = description.value,
                    onValueChange = { description.value = it },
                    label = { Text("Описание (необязательно)") },
                    placeholder = { Text("Краткое описание пространства") },
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4
                )
            }
        }
    )
}

fun getTimeOfDayGreeting(): String {
    val hour = LocalTime.now().hour
    return when {
        hour in 6..11 -> "Отличное утро"
        hour in 12..17 -> "Отличный день"
        hour in 18..23 -> "Отличный вечер"
        else -> "Отличная ночь"
    }
}
