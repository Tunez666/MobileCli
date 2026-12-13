package com.tunez.lifetree.ui.screens.calendar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tunez.lifetree.R
import com.tunez.lifetree.data.model.task.Task
import com.tunez.lifetree.data.model.task.TaskStatus
import com.tunez.lifetree.data.model.task.taskDateKey
import com.tunez.lifetree.data.model.task.taskDateRange
import com.tunez.lifetree.di.AppModule
import com.tunez.lifetree.ui.components.AdaptivePageNavigation
import com.tunez.lifetree.ui.components.FormDialogShape
import com.tunez.lifetree.ui.components.NavigationIcon
import com.tunez.lifetree.ui.components.NavigationSymbol
import com.tunez.lifetree.ui.components.RefreshPage
import com.tunez.lifetree.ui.components.WorkspaceSelector
import com.tunez.lifetree.ui.screens.dashboard.SidebarNavigation
import com.tunez.lifetree.ui.screens.dashboard.SidebarToggleButton
import com.tunez.lifetree.viewmodel.calendar.CalendarViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    initialWorkspaceId: Int?,
    onBack: () -> Unit,
    onDashboard: () -> Unit,
    onTasks: (Int?) -> Unit,
    onNotes: (Int?) -> Unit,
    onSettings: () -> Unit
) {
    val context = LocalContext.current
    val factory = remember(context, initialWorkspaceId) { AppModule.provideCalendarViewModelFactory(context, initialWorkspaceId) }
    val model: CalendarViewModel = viewModel(factory = factory)
    val state by model.state.collectAsStateWithLifecycle()
    val drawer = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    var sidebarVisible by rememberSaveable { mutableStateOf(true) }
    val closeDrawer: () -> Unit = { if (!wide) scope.launch { drawer.close() } }
    val today = todayKey()
    var day by rememberSaveable { mutableStateOf(today) }
    var detailId by rememberSaveable(state.workspaceId) { mutableStateOf<Int?>(null) }

    BackHandler {
        if (!wide && drawer.isOpen) closeDrawer() else onBack()
    }

    val dated = remember(state.tasks) { state.tasks.mapNotNull { task -> taskDateRange(task)?.let { task to it } } }
    val dayTasks = remember(dated, day) { dated.filter { day in it.second }.map { it.first } }
    val undated = remember(state.tasks) { state.tasks.filter { taskDateRange(it) == null } }

    AdaptivePageNavigation(
        wide = wide,
        sidebarVisible = sidebarVisible,
        drawerState = drawer,
        gesturesEnabled = true,
        sidebar = {
            SidebarNavigation(
                onCreateWorkspaceClick = null,
                selectedSection = "calendar",
                onDashboardClick = { closeDrawer(); onDashboard() },
                onTasksClick = { closeDrawer(); onTasks(state.workspaceId) },
                onNotesClick = { closeDrawer(); onNotes(state.workspaceId) },
                onCalendarClick = closeDrawer,
                onSettingsClick = { closeDrawer(); onSettings() },
                onCloseClick = { if (wide) sidebarVisible = false else closeDrawer() }
            )
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Календарь") },
                    navigationIcon = {
                        SidebarToggleButton(onClick = {
                            if (wide) sidebarVisible = !sidebarVisible else scope.launch { drawer.open() }
                        })
                    }
                )
            }
        ) { padding ->
            RefreshPage(
                modifier = Modifier.fillMaxSize().padding(padding),
                refreshing = state.refreshing,
                enabled = !state.refreshing,
                onRefresh = model::refresh
            ) {
                LazyColumn(
                    modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 760.dp).fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.workspaces.isNotEmpty()) item {
                        WorkspaceSelector(state.workspaces, state.workspaceId, model::selectWorkspace)
                    }
                    state.error?.let { error ->
                        item {
                            Text(error, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = model::retry) { Text("Повторить") }
                        }
                    }
                    if (state.loading) {
                        item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        } }
                    } else if (state.workspaceId == null) {
                        if (state.error == null) item { Text("Создайте рабочее пространство на дашборде") }
                    } else {
                        item {
                            MonthCard(
                                day = day,
                                today = today,
                                countTasks = { date -> dated.count { date in it.second } },
                                onSelect = { day = it }
                            )
                        }
                        item { Text(dayTitle(day), style = MaterialTheme.typography.titleLarge) }
                        if (dayTasks.isEmpty()) item { Text("На этот день задач нет", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        items(dayTasks, key = { it.id }) { task -> CalendarTaskCard(task) { detailId = task.id } }
                        if (undated.isNotEmpty()) item { Text("Без даты", style = MaterialTheme.typography.titleMedium) }
                        items(undated, key = { it.id }) { task -> CalendarTaskCard(task) { detailId = task.id } }
                    }
                }
            }
        }
    }
    state.tasks.find { it.id == detailId }?.let { task ->
        AlertDialog(
            shape = FormDialogShape,
            onDismissRequest = { detailId = null },
            title = { Text(task.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(taskStatusLabel(task))
                    taskDateKey(task.start_date)?.let { Text("Начало: ${dayTitle(it)}") }
                    taskDateKey(task.due_date)?.let { Text("Срок: ${dayTitle(it)}") }
                    task.description?.takeIf(String::isNotBlank)?.let { Text(it) }
                }
            },
            confirmButton = { TextButton(onClick = { detailId = null }) { Text("Закрыть") } }
        )
    }
}

@Composable
private fun MonthCard(day: String, today: String, countTasks: (String) -> Int, onSelect: (String) -> Unit) {
    val month = monthOf(day)
    val weeks = remember(month) { monthCells(month).chunked(7) }
    val colors = MaterialTheme.colorScheme
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerLow)
    ) {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MonthArrow("Предыдущий месяц", NavigationSymbol.ChevronLeft) { onSelect("${moveMonth(month, -1)}-01") }
                Text(monthTitle(month), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                MonthArrow("Следующий месяц", NavigationSymbol.ChevronRight) { onSelect("${moveMonth(month, 1)}-01") }
            }
            TextButton(onClick = { onSelect(today) }, enabled = day != today) { Text("Сегодня") }
            Row(Modifier.fillMaxWidth()) {
                listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс").forEach { label ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant)
                    }
                }
            }
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { cell ->
                        val modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        if (cell == null) Box(modifier)
                        else {
                            val count = countTasks(cell)
                            Surface(
                                onClick = { onSelect(cell) },
                                modifier = modifier.semantics {
                                    selected = cell == day
                                    contentDescription = "${dayTitle(cell)}, задач: $count"
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = when (cell) {
                                    day -> colors.primary
                                    today -> colors.primaryContainer
                                    else -> colors.surfaceContainerLow
                                },
                                contentColor = when (cell) {
                                    day -> colors.onPrimary
                                    today -> colors.onPrimaryContainer
                                    else -> colors.onSurface
                                }
                            ) {
                                Column(Modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(cell.takeLast(2).toInt().toString(), style = MaterialTheme.typography.bodyMedium)
                                    if (count > 0) {
                                        val dotColor = when (cell) {
                                            day -> colors.onPrimary
                                            today -> colors.onPrimaryContainer
                                            else -> colors.primary
                                        }
                                        Box(
                                            Modifier.padding(top = 3.dp).size(5.dp)
                                                .background(dotColor, CircleShape)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthArrow(label: String, icon: NavigationSymbol, action: () -> Unit) {
    IconButton(onClick = action, modifier = Modifier.semantics { contentDescription = label }) { NavigationIcon(icon) }
}

@Composable
private fun CalendarTaskCard(task: Task, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                task.name, style = MaterialTheme.typography.titleMedium, maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (task.status == TaskStatus.DONE) TextDecoration.LineThrough else TextDecoration.None
            )
            Text(taskStatusLabel(task), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun taskStatusLabel(task: Task): String = stringResource(when (task.status) {
    TaskStatus.IN_PROGRESS -> R.string.tasks_filter_in_progress
    TaskStatus.DONE -> R.string.tasks_filter_done
    else -> R.string.tasks_filter_todo
})

