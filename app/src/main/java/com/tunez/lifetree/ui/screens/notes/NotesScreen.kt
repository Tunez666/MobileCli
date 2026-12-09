package com.tunez.lifetree.ui.screens.notes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tunez.lifetree.data.model.note.Note
import com.tunez.lifetree.di.AppModule
import com.tunez.lifetree.ui.components.RefreshPage
import com.tunez.lifetree.ui.components.WorkspaceSelector
import com.tunez.lifetree.ui.screens.dashboard.SidebarNavigation
import com.tunez.lifetree.ui.screens.dashboard.SidebarToggleButton
import com.tunez.lifetree.viewmodel.notes.NotesError
import com.tunez.lifetree.viewmodel.notes.NotesUiState
import com.tunez.lifetree.viewmodel.notes.NotesViewModel
import kotlinx.coroutines.launch

private enum class NotesDestination { Back, Dashboard, Tasks, Notes, Settings, SignIn }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    initialWorkspaceId: Int?,
    onBack: () -> Unit,
    onNavigateDashboard: () -> Unit,
    onNavigateTasks: (Int?) -> Unit,
    onNavigateSettings: () -> Unit,
    onSignIn: () -> Unit
) {
    val context = LocalContext.current
    val factory = remember(context, initialWorkspaceId) {
        AppModule.provideNotesViewModelFactory(context, initialWorkspaceId)
    }
    val model: NotesViewModel = viewModel(factory = factory)
    val state by model.state.collectAsStateWithLifecycle()
    val editor = state.editor
    var pendingDestination by rememberSaveable { mutableStateOf<NotesDestination?>(null) }
    var manageTags by rememberSaveable(state.workspaceId) { mutableStateOf(false) }
    var deleteId by rememberSaveable(state.workspaceId) { mutableStateOf<Int?>(null) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val openDrawer: () -> Unit = { drawerScope.launch { drawerState.open() } }
    val closeDrawer: () -> Unit = { drawerScope.launch { drawerState.close() } }

    fun navigate(destination: NotesDestination) {
        when (destination) {
            NotesDestination.Back -> if (editor == null) onBack() else model.closeEditor()
            NotesDestination.Dashboard -> onNavigateDashboard()
            NotesDestination.Tasks -> onNavigateTasks(state.workspaceId)
            NotesDestination.Notes -> if (editor != null) model.closeEditor() else Unit
            NotesDestination.Settings -> {
                if (editor != null) model.closeEditor()
                onNavigateSettings()
            }
            NotesDestination.SignIn -> onSignIn()
        }
    }

    fun requestNavigation(destination: NotesDestination) {
        if (state.saving || (editor != null && state.loading)) return
        if (editor?.dirty == true) pendingDestination = destination else navigate(destination)
    }

    val signIn: () -> Unit = { requestNavigation(NotesDestination.SignIn) }
    BackHandler {
        if (drawerState.isOpen) closeDrawer() else requestNavigation(NotesDestination.Back)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !state.saving,
        drawerContent = {
            ModalDrawerSheet(modifier = Modifier.width(280.dp)) {
                SidebarNavigation(
                    onCreateWorkspaceClick = null,
                    selectedSection = "notes",
                    onDashboardClick = {
                        closeDrawer()
                        requestNavigation(NotesDestination.Dashboard)
                    },
                    onTasksClick = {
                        closeDrawer()
                        requestNavigation(NotesDestination.Tasks)
                    },
                    onNotesClick = {
                        closeDrawer()
                        requestNavigation(NotesDestination.Notes)
                    },
                    onSettingsClick = {
                        closeDrawer()
                        requestNavigation(NotesDestination.Settings)
                    },
                    onCloseClick = closeDrawer
                )
            }
        }
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            text = when {
                                editor == null -> "Заметки"
                                editor.id == null -> "Новая заметка"
                                else -> "Редактирование заметки"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = { SidebarToggleButton(onClick = openDrawer) },
                    actions = {
                        if (editor != null) {
                            TextButton(
                                onClick = model::saveNote,
                                enabled = !state.busy && editor.draft?.validTitle == true
                            ) { Text("Сохранить") }
                        }
                    }
                )
            }
        ) { padding ->
            RefreshPage(
                refreshing = state.refreshing,
                onRefresh = model::refreshFromGesture,
                modifier = Modifier.fillMaxSize().padding(padding),
                enabled = !state.busy && (editor == null || (editor.id != null && !editor.dirty))
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                    if (editor != null) {
                        NoteEditor(state, editor, model, signIn)
                    } else {
                        NotesList(
                            state = state,
                            model = model,
                            onManageTags = {
                                model.clearError()
                                manageTags = true
                            },
                            onDelete = {
                                model.clearError()
                                deleteId = it
                            },
                            showError = deleteId == null && !manageTags,
                            onSignIn = onSignIn
                        )
                    }
                }
            }
        }
    }

    val destination = pendingDestination
    if (destination != null && editor != null) {
        val signingIn = destination == NotesDestination.SignIn
        ConfirmNotesAction(
            title = if (signingIn) "Войти снова?" else "Выйти без сохранения?",
            message = "Несохранённые изменения будут потеряны.",
            confirmLabel = if (signingIn) "Войти снова" else "Выйти",
            busy = state.busy,
            error = null,
            onSignIn = onSignIn,
            onDismiss = { pendingDestination = null },
            onConfirm = {
                pendingDestination = null
                navigate(destination)
            }
        )
    }

    val noteToDelete = state.notes.find { it.id == deleteId }
    if (noteToDelete != null) {
        ConfirmNotesAction(
            title = "Удалить заметку?",
            message = "Заметка «${noteToDelete.title}» будет удалена. Это действие невозможно отменить.",
            confirmLabel = "Удалить",
            busy = state.busy,
            error = state.error,
            onSignIn = onSignIn,
            onDismiss = {
                deleteId = null
                model.clearError()
            },
            onConfirm = { model.deleteNote(noteToDelete.id) { deleteId = null } }
        )
    }
    if (manageTags) {
        ManageTagsDialog(state, model, onSignIn) {
            manageTags = false
            model.clearError()
        }
    }
}

@Composable
private fun NotesList(
    state: NotesUiState,
    model: NotesViewModel,
    onManageTags: () -> Unit,
    onDelete: (Int) -> Unit,
    showError: Boolean,
    onSignIn: () -> Unit
) {
    Column(
        Modifier.widthIn(max = 1100.dp).fillMaxSize()
            .then(if (state.notes.isEmpty()) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.workspaces.isNotEmpty()) {
            WorkspaceSelector(state.workspaces, state.workspaceId, model::selectWorkspace, enabled = !state.busy)
        }
        if (state.workspaceId != null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onManageTags, enabled = state.loaded && !state.busy) { Text("Управление тегами") }
                Button(
                    onClick = { model.openEditor() },
                    enabled = state.loaded && !state.busy,
                    shape = RoundedCornerShape(16.dp)
                ) { Text("Создать") }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.tagId == null,
                    onClick = { model.selectTag(null) },
                    label = { Text("Все заметки") },
                    enabled = !state.busy
                )
                state.tags.forEach { tag ->
                    FilterChip(
                        selected = state.tagId == tag.id,
                        onClick = { model.selectTag(tag.id) },
                        label = { TagLabel(tag) },
                        enabled = !state.busy
                    )
                }
            }
        }
        if (showError) {
            NotesErrorMessage(state.error, onSignIn, onRetry = model::reload)
        }
        if (state.busy && !state.refreshing) LinearProgressIndicator(Modifier.fillMaxWidth())
        when {
            state.notes.isNotEmpty() -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 300.dp),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.notes, key = { it.id }) { note ->
                    NoteCard(
                        note = note,
                        enabled = !state.busy,
                        onEdit = { model.openEditor(note.id) },
                        onPin = { model.togglePinned(note) },
                        onDelete = { onDelete(note.id) }
                    )
                }
            }
            !state.loaded || state.loading -> Unit
            state.workspaceId == null -> EmptyNotesCard("Создайте рабочее пространство на дашборде")
            state.tagId != null -> EmptyNotesCard("Нет заметок с выбранным тегом")
            else -> EmptyNotesCard("В этом пространстве пока нет заметок")
        }
    }
}

@Composable
private fun NoteCard(note: Note, enabled: Boolean, onEdit: () -> Unit, onPin: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            Modifier.fillMaxWidth().combinedClickable(
                enabled = enabled,
                onClick = onEdit,
                onLongClickLabel = "Действия с заметкой",
                onLongClick = { menu = true }
            ).padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (note.isPinned) {
                    Text(
                        "Закреплена",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Text(note.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (note.content.isNotEmpty()) {
                    Text(
                        note.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                NoteTagStrip(note.tags.map { it.tag })
            }
            DropdownMenu(expanded = menu && enabled, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Редактировать") }, onClick = { menu = false; onEdit() })
                DropdownMenuItem(
                    text = { Text(if (note.isPinned) "Открепить" else "Закрепить") },
                    onClick = { menu = false; onPin() }
                )
                DropdownMenuItem(text = { Text("Удалить") }, onClick = { menu = false; onDelete() })
            }
        }
    }
}

@Composable
private fun EmptyNotesCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Text(message, Modifier.padding(24.dp), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
internal fun NotesErrorMessage(error: NotesError?, onSignIn: () -> Unit, onRetry: (() -> Unit)? = null) {
    if (error == null) return
    Column {
        Text(error.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        if (error.sessionExpired) {
            TextButton(onClick = onSignIn) { Text("Войти снова") }
        } else if (onRetry != null) {
            TextButton(onClick = onRetry) { Text("Повторить") }
        }
    }
}

@Composable
internal fun ConfirmNotesAction(
    title: String,
    message: String,
    confirmLabel: String,
    busy: Boolean,
    error: NotesError?,
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(message)
                NotesErrorMessage(error, onSignIn)
                if (busy) CircularProgressIndicator()
            }
        },
        onDismissRequest = { if (!busy) onDismiss() },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") } },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = !busy) {
                Text(confirmLabel, color = if (busy) androidx.compose.ui.graphics.Color.Unspecified else MaterialTheme.colorScheme.error)
            }
        }
    )
}
