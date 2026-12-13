package com.tunez.lifetree.ui.screens.tasks

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.ContentUris
import android.provider.CalendarContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tunez.lifetree.R
import com.tunez.lifetree.data.local.GoogleCalendar
import com.tunez.lifetree.data.local.GoogleCalendarExporter
import com.tunez.lifetree.data.model.task.CreateTaskRequest
import com.tunez.lifetree.data.model.task.EditTaskRequest
import com.tunez.lifetree.data.model.task.Task
import com.tunez.lifetree.data.model.task.TaskStatus
import com.tunez.lifetree.di.AppModule
import com.tunez.lifetree.ui.components.LifeTreeMenuAction
import com.tunez.lifetree.ui.components.MoreActionsButton
import com.tunez.lifetree.ui.components.NavigationIcon
import com.tunez.lifetree.ui.components.NavigationSymbol
import com.tunez.lifetree.ui.components.RefreshPage
import com.tunez.lifetree.ui.components.lifeTreeSwitchColors
import com.tunez.lifetree.ui.components.WorkspaceSelector
import com.tunez.lifetree.ui.screens.dashboard.SidebarNavigation
import com.tunez.lifetree.ui.screens.dashboard.SidebarToggleButton
import com.tunez.lifetree.ui.theme.DarkInfo
import com.tunez.lifetree.ui.theme.DarkSuccess
import com.tunez.lifetree.ui.theme.DarkWarning
import com.tunez.lifetree.ui.theme.Info
import com.tunez.lifetree.ui.theme.Success
import com.tunez.lifetree.ui.theme.Warning
import com.tunez.lifetree.viewmodel.tasks.TaskSort
import com.tunez.lifetree.viewmodel.tasks.TasksUiState
import com.tunez.lifetree.viewmodel.tasks.TasksViewModel
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.tunez.lifetree.ui.components.LifeTreeMenu
import com.tunez.lifetree.ui.components.FormFieldShape
import com.tunez.lifetree.ui.components.FormDialogShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    initialWorkspaceId: Int?,
    initialAllStatuses: Boolean,
    onNavigateDashboard: () -> Unit,
    onNavigateNotes: (Int?) -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateCalendar: (Int?) -> Unit
) {
    val context = LocalContext.current
    val factory = remember(context, initialWorkspaceId, initialAllStatuses) {
        AppModule.provideTasksViewModelFactory(context, initialWorkspaceId, initialAllStatuses)
    }
    val viewModel: TasksViewModel = viewModel(factory = factory)
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isWide = LocalConfiguration.current.screenWidthDp >= 600
    var isSidebarVisible by rememberSaveable { mutableStateOf(true) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val coroutineScope = rememberCoroutineScope()
    val openDrawer: () -> Unit = { coroutineScope.launch { drawerState.open() } }
    val closeDrawer: () -> Unit = { coroutineScope.launch { drawerState.close() } }
    val toggleSidebar: () -> Unit = if (isWide) {
        { isSidebarVisible = !isSidebarVisible }
    } else {
        openDrawer
    }

    BackHandler {
        if (drawerState.isOpen) closeDrawer() else onNavigateDashboard()
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var taskToReveal by rememberSaveable { mutableStateOf<Int?>(null) }
    val snackbar = remember { SnackbarHostState() }
    var taskToEdit by remember { mutableStateOf<Task?>(null) }

    LaunchedEffect(uiState.createdTask) {
        val task = uiState.createdTask ?: return@LaunchedEffect
        val exported = uiState.calendarExported == true
        val calendarDay = if (exported) calendarDayMillis(task.start_date, task.due_date) else null
        val message = when (uiState.calendarExported) {
            true -> "Событие сохранено на устройстве. Google Календарь может показать его после синхронизации."
            false -> "Задача создана. Не удалось добавить событие в Google Календарь"
            null -> "Задача создана"
        }
        coroutineScope.launch {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar(
                message = message,
                actionLabel = if (calendarDay == null) "Показать задачу" else "Открыть день",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) {
                if (calendarDay != null) {
                    val dayUri = ContentUris.withAppendedId(
                        CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build(),
                        calendarDay
                    )
                    try {
                        context.startActivity(Intent(Intent.ACTION_VIEW, dayUri))
                    } catch (_: ActivityNotFoundException) {
                        snackbar.showSnackbar("На устройстве нет приложения для открытия календаря")
                    } catch (_: SecurityException) {
                        snackbar.showSnackbar("Не удалось открыть календарь")
                    }
                } else {
                    viewModel.uiState.first { !it.isRefreshing && !it.isSaving }
                    val saved = try {
                        viewModel.showCreatedTask(task)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    if (saved != null) {
                        taskToReveal = saved.id
                        taskToEdit = saved
                    } else {
                        snackbar.showSnackbar("Задача больше недоступна")
                    }
                }
            }
        }
        viewModel.consumeCreatedTask()
    }
    var taskToDelete by remember { mutableStateOf<Task?>(null) }

    LaunchedEffect(uiState.operationSucceeded) {
        if (uiState.operationSucceeded) {
            showCreateDialog = false
            taskToEdit = null
            taskToDelete = null
            viewModel.clearOperationSucceeded()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !isWide,
        drawerContent = {
            if (!isWide) {
                ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                    SidebarNavigation(
                        selectedSection = "tasks",
                        onDashboardClick = {
                            closeDrawer()
                            onNavigateDashboard()
                        },
                        onTasksClick = closeDrawer,
                        onNotesClick = {
                            closeDrawer()
                            onNavigateNotes(uiState.selectedWorkspaceId)
                        },
                        onCreateWorkspaceClick = null,
                        onCalendarClick = {
                            closeDrawer()
                            onNavigateCalendar(uiState.selectedWorkspaceId)
                        },
                        onSettingsClick = {
                            closeDrawer()
                            onNavigateSettings()
                        },
                        onCloseClick = closeDrawer
                    )
                }
            }
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = {
                SnackbarHost(snackbar) { data ->
                    val colors = MaterialTheme.colorScheme
                    Snackbar(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(18.dp),
                        containerColor = colors.primaryContainer,
                        contentColor = colors.onPrimaryContainer,
                        actionOnNewLine = true,
                        action = data.visuals.actionLabel?.let { label ->
                            {
                                TextButton(
                                    onClick = data::performAction,
                                    colors = ButtonDefaults.textButtonColors(contentColor = colors.onPrimaryContainer)
                                ) { Text(label, fontWeight = FontWeight.SemiBold) }
                            }
                        }
                    ) {
                        Text(data.visuals.message)
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(
                        horizontal = if (isWide) 24.dp else 16.dp,
                        vertical = if (isWide) 16.dp else 8.dp
                    ),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                if (isWide && isSidebarVisible) {
                    SidebarNavigation(
                        selectedSection = "tasks",
                        onDashboardClick = onNavigateDashboard,
                        onTasksClick = {},
                        onNotesClick = { onNavigateNotes(uiState.selectedWorkspaceId) },
                        onCreateWorkspaceClick = null,
                        onCalendarClick = { onNavigateCalendar(uiState.selectedWorkspaceId) },
                        onSettingsClick = onNavigateSettings,
                        onCloseClick = { isSidebarVisible = false }
                    )
                }
                RefreshPage(
                    refreshing = uiState.isRefreshing,
                    onRefresh = viewModel::refreshFromGesture,
                    enabled = !uiState.isLoadingWorkspaces && !uiState.isLoadingTasks && !uiState.isSaving,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                ) {
                    TasksContent(
                        uiState = uiState,
                        taskToReveal = taskToReveal,
                        onTaskRevealed = { taskToReveal = null },
                        modifier = Modifier
                            .fillMaxSize(),
                        showSidebarToggle = !isWide || !isSidebarVisible,
                        onToggleSidebar = toggleSidebar,
                        onSelectWorkspace = viewModel::selectWorkspace,
                        onSelectStatus = viewModel::selectStatusFilter,
                        onSelectSort = viewModel::selectSort,
                        onCreateTask = { showCreateDialog = true },
                        onEditTask = { taskToEdit = it },
                        onDeleteTask = { taskToDelete = it },
                        onStatusChange = { task, status ->
                            viewModel.updateTaskStatus(task.id, status)
                        },
                        onRetry = viewModel::refresh
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        TaskEditorDialog(
            task = null,
            isSaving = uiState.isSaving,
            error = uiState.error,
            onDismiss = { if (!uiState.isSaving) showCreateDialog = false },
            onSave = { form ->
                viewModel.createTask(
                    CreateTaskRequest(
                        name = form.name,
                        description = form.description,
                        start_date = form.startDate,
                        due_date = form.dueDate,
                        all_day = form.allDay
                    ),
                    googleCalendarId = form.googleCalendarId
                )
            }
        )
    }

    taskToEdit?.let { task ->
        TaskEditorDialog(
            task = task,
            isSaving = uiState.isSaving,
            error = uiState.error,
            onDismiss = { if (!uiState.isSaving) taskToEdit = null },
            onSave = { form ->
                viewModel.editTask(
                    task.id,
                    EditTaskRequest(
                        name = form.name,
                        description = form.description,
                        start_date = form.startDate,
                        due_date = form.dueDate,
                        all_day = form.allDay
                    ),
                    task.version
                )
            }
        )
    }

    taskToDelete?.let { task ->
        AlertDialog(
            shape = FormDialogShape,
            onDismissRequest = { if (!uiState.isSaving) taskToDelete = null },
            title = { Text("Удалить задачу?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("«${task.name}» будет удалена без возможности восстановления.")
                    uiState.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.deleteTask(task.id, task.version) },
                    enabled = !uiState.isSaving
                ) {
                    if (uiState.isSaving && uiState.operationTaskId == task.id) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { taskToDelete = null },
                    enabled = !uiState.isSaving
                ) {
                    Text("Отмена")
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}

@Composable
private fun TasksContent(
    uiState: TasksUiState,
    taskToReveal: Int?,
    onTaskRevealed: () -> Unit,
    modifier: Modifier = Modifier,
    showSidebarToggle: Boolean,
    onToggleSidebar: () -> Unit,
    onSelectWorkspace: (Int) -> Unit,
    onSelectStatus: (String?) -> Unit,
    onSelectSort: (TaskSort) -> Unit,
    onCreateTask: () -> Unit,
    onEditTask: (Task) -> Unit,
    onDeleteTask: (Task) -> Unit,
    onStatusChange: (Task, String) -> Unit,
    onRetry: () -> Unit
) {
    val visibleTasks = uiState.visibleTasks
    val taskListState = rememberLazyListState()
    LaunchedEffect(taskToReveal, visibleTasks, uiState.isLoadingTasks) {
        if (taskToReveal != null && !uiState.isLoadingTasks) {
            val index = visibleTasks.indexOfFirst { it.id == taskToReveal }
            if (index >= 0) {
                taskListState.animateScrollToItem(index)
                onTaskRevealed()
            }
        }
    }
    val hasScrollableList = visibleTasks.isNotEmpty() &&
        (uiState.isRefreshing || (!uiState.isLoadingTasks && !uiState.isLoadingWorkspaces))
    Column(
        modifier = modifier.then(
            if (hasScrollableList) Modifier else Modifier.verticalScroll(rememberScrollState())
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showSidebarToggle) {
                SidebarToggleButton(onClick = onToggleSidebar)
            }
            Text(
                text = "Задачи",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (uiState.selectedWorkspaceId != null) {
                Button(
                    onClick = onCreateTask,
                    enabled = !uiState.isSaving && !uiState.isRefreshing,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("＋")
                    Spacer(Modifier.width(6.dp))
                    Text("Создать")
                }
            }
        }

        when {
            uiState.isLoadingWorkspaces && !uiState.isRefreshing -> LoadingCard("Загружаем пространства…")
            uiState.isRefreshing && uiState.workspaces.isEmpty() -> Unit
            uiState.error != null && uiState.workspaces.isEmpty() -> {
                ErrorCard(message = uiState.error, onRetry = onRetry)
            }
            uiState.workspaces.isEmpty() -> EmptyWorkspacesCard()
            else -> {
                WorkspaceSelector(
                    workspaces = uiState.workspaces,
                    selectedWorkspaceId = uiState.selectedWorkspaceId,
                    onSelect = onSelectWorkspace,
                    enabled = !uiState.isRefreshing
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    TaskStatusFilter(status = uiState.statusFilter, onSelect = onSelectStatus)
                    TaskSortMenu(uiState.sort, onSelectSort)
                }

                uiState.error?.let { message ->
                    ErrorCard(message = message, onRetry = onRetry)
                }

                when {
                    uiState.isLoadingTasks && !uiState.isRefreshing -> LoadingCard("Загружаем задачи…")
                    uiState.error != null && uiState.tasks.isEmpty() -> Unit
                    uiState.isRefreshing && visibleTasks.isEmpty() -> Unit
                    visibleTasks.isEmpty() -> EmptyTasksCard(
                        hasTasks = uiState.tasks.isNotEmpty(),
                        onShowAll = { onSelectStatus(null) },
                        onCreateTask = onCreateTask
                    )
                    else -> LazyColumn(
                        state = taskListState,
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(visibleTasks, key = { it.id }) { task ->
                            TaskCard(
                                task = task,
                                isWorking = uiState.isSaving && uiState.operationTaskId == task.id,
                                isEnabled = !uiState.isSaving && !uiState.isRefreshing,
                                onEdit = { onEditTask(task) },
                                onDelete = { onDeleteTask(task) },
                                onStatusChange = { status -> onStatusChange(task, status) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TaskStatusFilter(status: String?, onSelect: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    Box {
        Button(
            onClick = { expanded = true },
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.primaryContainer,
                contentColor = colors.onPrimaryContainer
            ),
            border = BorderStroke(1.dp, colors.primary)
        ) {
            Text(stringResource(taskFilterLabel(status)), fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(8.dp))
            NavigationIcon(NavigationSymbol.ChevronDown)
        }
        LifeTreeMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            listOf(null, TaskStatus.TODO, TaskStatus.IN_PROGRESS, TaskStatus.DONE).forEach { option ->
                val selected = option == status
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(taskFilterLabel(option)),
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    },
                    trailingIcon = if (selected) {
                        { NavigationIcon(NavigationSymbol.Check, colors.primary) }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun TaskSortMenu(sort: TaskSort, onSelect: (TaskSort) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.semantics { contentDescription = "Сортировка задач" }
        ) { NavigationIcon(NavigationSymbol.Sort) }
        LifeTreeMenu(expanded, onDismissRequest = { expanded = false }) {
            TaskSort.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(when (option) {
                        TaskSort.Newest -> "Сначала новые"
                        TaskSort.DueDate -> "По сроку"
                        TaskSort.Name -> "По названию"
                    }) },
                    trailingIcon = if (option == sort) {
                        { NavigationIcon(NavigationSymbol.Check) }
                    } else null,
                    onClick = {
                        expanded = false
                        onSelect(option)
                    }
                )
            }
        }
    }
}

private fun taskFilterLabel(status: String?): Int = when (status) {
    TaskStatus.TODO -> R.string.tasks_filter_todo
    TaskStatus.IN_PROGRESS -> R.string.tasks_filter_in_progress
    TaskStatus.DONE -> R.string.tasks_filter_done
    else -> R.string.tasks_filter_all
}

@Composable
private fun TaskCard(
    task: Task,
    isWorking: Boolean,
    isEnabled: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStatusChange: (String) -> Unit
) {
    val isDone = task.status == TaskStatus.DONE
    var menu by remember(task.id) { mutableStateOf(false) }
    Card(
        onClick = onEdit,
        enabled = isEnabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isDone) {
                MaterialTheme.colorScheme.surfaceVariant
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = task.name,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isDone) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                )
                Spacer(Modifier.width(10.dp))
                Box {
                    MoreActionsButton("Действия с задачей", { menu = true }, enabled = isEnabled)
                    LifeTreeMenu(expanded = menu && isEnabled, onDismissRequest = { menu = false }) {
                        LifeTreeMenuAction("Изменить", NavigationSymbol.Edit, onClick = {
                            menu = false
                            onEdit()
                        })
                        LifeTreeMenuAction("Удалить", NavigationSymbol.Delete, destructive = true, onClick = {
                            menu = false
                            onDelete()
                        })
                    }
                }
            }
            task.description?.takeIf(String::isNotBlank)?.let { description ->
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val dates = listOfNotNull(
                task.start_date?.let { "Начало: ${formatTaskDate(it)}" },
                task.due_date?.let { "Завершение: ${formatTaskDate(it)}" }
            )
            if (dates.isNotEmpty()) {
                Text(
                    text = dates.joinToString("  ·  "),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                TaskStatusPicker(status = task.status, enabled = isEnabled, onStatusChange = onStatusChange)
                if (isWorking) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            }
        }
    }
}

@Composable
private fun TaskStatusPicker(
    status: String,
    enabled: Boolean,
    onStatusChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        TextButton(onClick = { expanded = true }, enabled = enabled) {
            TaskStatusBadge(status)
            Text(" ▾")
        }
        LifeTreeMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            listOf(TaskStatus.TODO, TaskStatus.IN_PROGRESS, TaskStatus.DONE).forEach { option ->
                DropdownMenuItem(
                    text = { TaskStatusBadge(option) },
                    enabled = option != status,
                    onClick = {
                        expanded = false
                        onStatusChange(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun TaskStatusBadge(status: String) {
    val isDarkTheme = isSystemInDarkTheme()
    val label: String
    val color: Color
    when (status) {
        TaskStatus.TODO -> {
            label = "К выполнению"
            color = MaterialTheme.colorScheme.primary
        }
        TaskStatus.IN_PROGRESS -> {
            label = "В процессе"
            color = if (isDarkTheme) DarkInfo else Info
        }
        TaskStatus.DONE -> {
            label = "Выполнена"
            color = if (isDarkTheme) DarkSuccess else Success
        }
        else -> {
            label = status
            color = if (isDarkTheme) DarkWarning else Warning
        }
    }
    Card(
        shape = RoundedCornerShape(50),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.12f))
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
    }
}

@Composable
private fun LoadingCard(message: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
            Spacer(Modifier.width(12.dp))
            Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = message,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onErrorContainer,
                style = MaterialTheme.typography.bodyMedium
            )
            TextButton(onClick = onRetry) { Text("Повторить") }
        }
    }
}

@Composable
private fun EmptyWorkspacesCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Сначала создайте пространство", style = MaterialTheme.typography.titleMedium)
            Text(
                "Задачи будут связаны с выбранным рабочим пространством.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyTasksCard(hasTasks: Boolean, onShowAll: () -> Unit, onCreateTask: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                if (hasTasks) stringResource(R.string.tasks_filter_empty)
                else "В этом пространстве пока нет задач",
                style = MaterialTheme.typography.titleMedium
            )
            if (!hasTasks) {
                Text(
                    "Добавьте первую задачу, когда будете готовы.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (hasTasks) TextButton(onClick = onShowAll) { Text("Показать все задачи") }
            else TextButton(onClick = onCreateTask) { Text("Создать задачу") }
        }
    }
}

@Composable
private fun TaskEditorDialog(
    task: Task?,
    isSaving: Boolean,
    error: String?,
    onDismiss: () -> Unit,
    onSave: (TaskFormData) -> Unit
) {
    var name by remember(task?.id) { mutableStateOf(task?.name.orEmpty()) }
    var description by remember(task?.id) { mutableStateOf(task?.description.orEmpty()) }
    var startDate by remember(task?.id) { mutableStateOf(task?.start_date) }
    var dueDate by remember(task?.id) { mutableStateOf(task?.due_date) }
    var allDay by remember(task?.id) { mutableStateOf(task?.all_day ?: false) }
    var exportToGoogle by rememberSaveable(task?.id) { mutableStateOf(false) }
    var googleCalendarId by rememberSaveable(task?.id) { mutableStateOf<Long?>(null) }
    val validName = name.trim().length in 3..100
    val validDescription = description.length <= 500

    AlertDialog(
        shape = FormDialogShape,
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(if (task == null) "Новая задача" else "Изменить задачу") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    shape = FormFieldShape,
                    value = name,
                    onValueChange = { name = it.take(100) },
                    label = { Text("Название") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    isError = name.isNotEmpty() && !validName,
                    supportingText = {
                        if (name.isNotEmpty() && !validName) Text("От 3 до 100 символов")
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    shape = FormFieldShape,
                    value = description,
                    onValueChange = { description = it.take(500) },
                    label = { Text("Описание") },
                    minLines = 2,
                    maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    supportingText = { Text("Необязательно, до 500 символов") },
                    modifier = Modifier.fillMaxWidth()
                )
                DateChooser(
                    label = "Начало",
                    date = startDate,
                    onDateSelected = { startDate = it }
                )
                DateChooser(
                    label = "Завершение",
                    date = dueDate,
                    onDateSelected = { dueDate = it }
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("На весь день")
                    Switch(
                        checked = allDay,
                        onCheckedChange = { allDay = it },
                        enabled = !isSaving,
                        colors = lifeTreeSwitchColors()
                    )
                }
                if (task == null) {
                    GoogleCalendarOption(
                        checked = exportToGoogle,
                        selectedCalendar = googleCalendarId,
                        enabled = !isSaving,
                        onToggle = { exportToGoogle = it },
                        onSelect = { googleCalendarId = it }
                    )
                    if (exportToGoogle && startDate == null && dueDate == null) {
                        Text("Укажите начало или срок для события", style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (error != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val form = TaskFormData(
                        name = name.trim(),
                        description = description.trim().takeIf(String::isNotEmpty),
                        startDate = startDate,
                        dueDate = dueDate,
                        allDay = allDay,
                        googleCalendarId = googleCalendarId.takeIf { exportToGoogle }
                    )
                    onSave(form)
                },
                enabled = validName && validDescription && !isSaving &&
                    (!exportToGoogle || (googleCalendarId != null && (startDate != null || dueDate != null)))
            ) {
                if (isSaving) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Text("Сохранить")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isSaving) { Text("Отмена") }
        },
        containerColor = MaterialTheme.colorScheme.surface
    )
}

@Composable
private fun GoogleCalendarOption(
    checked: Boolean,
    selectedCalendar: Long?,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    onSelect: (Long?) -> Unit
) {
    val context = LocalContext.current
    val exporter = remember(context) { GoogleCalendarExporter(context) }
    var permitted by remember { mutableStateOf(exporter.hasPermissions()) }
    var calendars by remember { mutableStateOf<List<GoogleCalendar>?>(null) }
    var expanded by remember { mutableStateOf(false) }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permitted = exporter.hasPermissions()
    }
    fun requestPermissions() {
        permissionRequest.launch(arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR))
    }
    LaunchedEffect(checked, permitted) {
        if (checked && permitted) {
            val available = try {
                exporter.calendars()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            calendars = available
            if (available.none { it.id == selectedCalendar }) onSelect(available.singleOrNull()?.id)
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Добавить в Google Календарь", Modifier.weight(1f))
        Switch(
            checked = checked,
            enabled = enabled,
            colors = lifeTreeSwitchColors(),
            onCheckedChange = { value ->
                onToggle(value)
                if (value && !permitted) requestPermissions()
            }
        )
    }
    if (!checked) return
    when {
        !permitted -> TextButton(onClick = ::requestPermissions, enabled = enabled) { Text("Разрешить доступ к календарю") }
        calendars == null -> Text("Загружаем календари…")
        calendars.orEmpty().isEmpty() -> Text("Включите показ и синхронизацию календаря Google с правом записи")
        else -> Box {
            val selected = calendars.orEmpty().find { it.id == selectedCalendar }
            TextButton(onClick = { expanded = true }, enabled = enabled) {
                Text(selected?.let { "${it.name} · ${it.account}" } ?: "Выбрать календарь Google")
            }
            LifeTreeMenu(expanded, onDismissRequest = { expanded = false }) {
                calendars.orEmpty().forEach { calendar ->
                    DropdownMenuItem(
                        text = { Text("${calendar.name} · ${calendar.account}") },
                        onClick = {
                            onSelect(calendar.id)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

private data class TaskFormData(
    val name: String,
    val description: String?,
    val startDate: String?,
    val dueDate: String?,
    val allDay: Boolean,
    val googleCalendarId: Long?
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateChooser(
    label: String,
    date: String?,
    onDateSelected: (String?) -> Unit
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(date?.let(::formatTaskDate) ?: "Не задано", style = MaterialTheme.typography.bodyMedium)
        }
        TextButton(onClick = { showPicker = true }) {
            Text(if (date == null) "Выбрать" else "Изменить")
        }
        if (date != null) {
            TextButton(onClick = { onDateSelected(null) }) { Text("Очистить") }
        }
    }
    if (showPicker) {
        val format = remember {
            SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        }
        val selected = remember(date) { date?.let { runCatching { format.parse(it.take(10))?.time }.getOrNull() } }
        val picker = rememberDatePickerState(initialSelectedDateMillis = selected)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            shape = FormDialogShape,
            confirmButton = {
                TextButton(
                    enabled = picker.selectedDateMillis != null,
                    onClick = {
                        picker.selectedDateMillis?.let { millis ->
                            onDateSelected(format.format(java.util.Date(millis)) + "T00:00:00.000Z")
                        }
                        showPicker = false
                    }
                ) { Text("Выбрать") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Отмена") } }
        ) {
            DatePicker(state = picker, title = null, headline = null)
        }
    }
}

private fun calendarDayMillis(start: String?, due: String?): Long? {
    val day = listOfNotNull(start?.take(10), due?.take(10)).minOrNull() ?: return null
    val parser = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).apply { isLenient = false }
    return try {
        parser.parse("$day 12:00")?.time
    } catch (_: java.text.ParseException) {
        null
    }
}

private fun formatTaskDate(value: String): String {
    val utc = TimeZone.getTimeZone("UTC")
    val date = runCatching {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            timeZone = utc
        }.parse(value)
    }.getOrNull() ?: return value.take(10)
    return SimpleDateFormat("d MMM yyyy", Locale.forLanguageTag("ru")).apply {
        timeZone = utc
    }.format(date)
}
