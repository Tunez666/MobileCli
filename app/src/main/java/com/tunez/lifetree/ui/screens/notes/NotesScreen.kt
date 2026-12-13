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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tunez.lifetree.data.model.note.Note
import com.tunez.lifetree.di.AppModule
import com.tunez.lifetree.ui.components.AdaptivePageNavigation
import com.tunez.lifetree.ui.components.FormFieldShape
import com.tunez.lifetree.ui.components.LifeTreeMenuAction
import com.tunez.lifetree.ui.components.MoreActionsButton
import com.tunez.lifetree.ui.components.NavigationIcon
import com.tunez.lifetree.ui.components.NavigationSymbol
import com.tunez.lifetree.ui.components.RefreshPage
import com.tunez.lifetree.ui.components.WorkspaceSelector
import com.tunez.lifetree.ui.screens.dashboard.SidebarNavigation
import com.tunez.lifetree.ui.screens.dashboard.SidebarToggleButton
import com.tunez.lifetree.viewmodel.notes.NotesError
import com.tunez.lifetree.viewmodel.notes.NotesUiState
import com.tunez.lifetree.viewmodel.notes.NotesViewModel
import kotlinx.coroutines.launch
import com.tunez.lifetree.ui.components.LifeTreeMenu
import com.tunez.lifetree.ui.components.FormDialogShape

private enum class NotesDestination { Back, Dashboard, Tasks, Notes, Calendar, Settings, SignIn }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotesScreen(
    initialWorkspaceId: Int?,
    onBack: () -> Unit,
    onNavigateDashboard: () -> Unit,
    onNavigateTasks: (Int?) -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateCalendar: (Int?) -> Unit,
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
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable(state.workspaceId) { mutableStateOf("") }
    var manageTags by rememberSaveable(state.workspaceId) { mutableStateOf(false) }
    var deleteId by rememberSaveable(state.workspaceId) { mutableStateOf<Int?>(null) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val drawerScope = rememberCoroutineScope()
    val wide = LocalConfiguration.current.screenWidthDp >= 600
    var sidebarVisible by rememberSaveable { mutableStateOf(true) }
    val openDrawer: () -> Unit = {
        if (wide) sidebarVisible = !sidebarVisible else drawerScope.launch { drawerState.open() }
    }
    val closeDrawer: () -> Unit = { if (!wide) drawerScope.launch { drawerState.close() } }

    fun navigate(destination: NotesDestination) {
        when (destination) {
            NotesDestination.Back -> if (editor == null) onBack() else model.closeEditor()
            NotesDestination.Dashboard -> onNavigateDashboard()
            NotesDestination.Tasks -> onNavigateTasks(state.workspaceId)
            NotesDestination.Notes -> if (editor != null) model.closeEditor() else Unit
            NotesDestination.Calendar -> {
                if (editor != null) model.closeEditor()
                onNavigateCalendar(state.workspaceId)
            }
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
        when {
            !wide && drawerState.isOpen -> closeDrawer()
            editor == null && searchOpen -> {
                searchOpen = false
                searchQuery = ""
            }
            else -> requestNavigation(NotesDestination.Back)
        }
    }

    AdaptivePageNavigation(
        wide = wide,
        sidebarVisible = sidebarVisible,
        drawerState = drawerState,
        gesturesEnabled = !state.saving,
        sidebar = {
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
                onCalendarClick = {
                    closeDrawer()
                    requestNavigation(NotesDestination.Calendar)
                },
                onSettingsClick = {
                    closeDrawer()
                    requestNavigation(NotesDestination.Settings)
                },
                onCloseClick = { if (wide) sidebarVisible = false else closeDrawer() }
            )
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
                        } else if (state.workspaceId != null) {
                            IconButton(
                                onClick = {
                                    searchOpen = !searchOpen
                                    if (!searchOpen) searchQuery = ""
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = if (searchOpen) "Закрыть поиск" else "Поиск заметок"
                                }
                            ) {
                                NavigationIcon(if (searchOpen) NavigationSymbol.Close else NavigationSymbol.Search)
                            }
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
                            searchQuery = searchQuery.takeIf { searchOpen },
                            onSearchQueryChange = { searchQuery = it },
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
    searchQuery: String?,
    onSearchQueryChange: (String) -> Unit,
    onManageTags: () -> Unit,
    onDelete: (Int) -> Unit,
    showError: Boolean,
    onSignIn: () -> Unit
) {
    val query = searchQuery?.trim().orEmpty()
    val visibleNotes = remember(state.notes, query) {
        if (query.isEmpty()) state.notes else state.notes.filter { note ->
            note.title.contains(query, ignoreCase = true) || note.content.contains(query, ignoreCase = true)
        }
    }
    Column(
        Modifier.widthIn(max = 1100.dp).fillMaxSize()
            .then(if (visibleNotes.isEmpty()) Modifier.verticalScroll(rememberScrollState()) else Modifier)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.workspaces.isNotEmpty()) {
            WorkspaceSelector(state.workspaces, state.workspaceId, model::selectWorkspace, enabled = !state.busy)
        }
        if (searchQuery != null && state.workspaceId != null) {
            val searchFocus = remember { FocusRequester() }
            LaunchedEffect(searchFocus) { searchFocus.requestFocus() }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchQueryChange,
                label = { Text("Поиск по названию и тексту") },
                shape = FormFieldShape,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(searchFocus)
            )
        }
        if (state.workspaceId != null) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onManageTags,
                    modifier = Modifier.weight(1f, fill = false),
                    enabled = state.loaded && !state.busy,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Text("Управление тегами")
                }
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
            visibleNotes.isNotEmpty() -> LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 300.dp),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(visibleNotes, key = { it.id }) { note ->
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
            query.isNotEmpty() && state.notes.isNotEmpty() -> EmptyNotesCard(
                "По этому запросу ничего не найдено",
                "Очистить поиск",
                { onSearchQueryChange("") }
            )
            state.tagId != null -> EmptyNotesCard(
                "Нет заметок с выбранным тегом",
                "Сбросить фильтр",
                { model.selectTag(null) }
            )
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
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        note.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box {
                        MoreActionsButton("Действия с заметкой", { menu = true }, enabled = enabled)
                        LifeTreeMenu(expanded = menu && enabled, onDismissRequest = { menu = false }) {
                            LifeTreeMenuAction("Редактировать", NavigationSymbol.Edit, onClick = {
                                menu = false
                                onEdit()
                            })
                            LifeTreeMenuAction(
                                if (note.isPinned) "Открепить" else "Закрепить",
                                NavigationSymbol.Pin,
                                onClick = {
                                    menu = false
                                    onPin()
                                }
                            )
                            LifeTreeMenuAction("Удалить", NavigationSymbol.Delete, destructive = true, onClick = {
                                menu = false
                                onDelete()
                            })
                        }
                    }
                }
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
        }
    }
}

@Composable
private fun EmptyNotesCard(message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(message, style = MaterialTheme.typography.titleMedium)
            if (actionLabel != null && onAction != null) TextButton(onClick = onAction) { Text(actionLabel) }
        }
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
        shape = FormDialogShape,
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
