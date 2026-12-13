package com.tunez.lifetree.viewmodel.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tunez.lifetree.data.model.note.CreateNoteRequest
import com.tunez.lifetree.data.model.note.CreateTagRequest
import com.tunez.lifetree.data.model.note.Note
import com.tunez.lifetree.data.model.note.Tag
import com.tunez.lifetree.data.model.note.UpdateNoteRequest
import com.tunez.lifetree.data.model.note.UpdateTagRequest
import com.tunez.lifetree.data.model.workspace.Workspace
import com.tunez.lifetree.data.repository.NotesRepository
import com.tunez.lifetree.data.repository.WorkspaceRepository
import com.tunez.lifetree.data.sync.OfflineValidation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException
import java.io.IOException

data class NoteDraft(
    val title: String = "",
    val content: String = "",
    val pinned: Boolean = false,
    val tagIds: Set<Int> = emptySet()
) {
    val validTitle: Boolean get() = title.isNotBlank() && Character.codePointCount(title, 0, title.length) <= 200
}

data class NoteEditorState(
    val id: Int?,
    val original: NoteDraft? = null,
    val draft: NoteDraft? = original,
    val version: Int? = null,
    val originalLinks: Map<Int, String?> = emptyMap()
) {
    val dirty: Boolean get() = draft != original
}

data class NotesError(val message: String, val sessionExpired: Boolean = false)

data class NotesUiState(
    val workspaces: List<Workspace> = emptyList(),
    val workspaceId: Int? = null,
    val tags: List<Tag> = emptyList(),
    val notes: List<Note> = emptyList(),
    val tagId: Int? = null,
    val loading: Boolean = false,
    val saving: Boolean = false,
    val refreshing: Boolean = false,
    val loaded: Boolean = false,
    val editor: NoteEditorState? = null,
    val error: NotesError? = null
) {
    val busy: Boolean get() = loading || saving
}

class NotesViewModel(
    private val workspaces: WorkspaceRepository,
    private val repository: NotesRepository,
    private val initialWorkspaceId: Int?
) : ViewModel() {
    private val _state = MutableStateFlow(NotesUiState())
    val state = _state.asStateFlow()

    init {
        reload()
        viewModelScope.launch {
            workspaces.changes.collect {
                val current = _state.first { !it.busy && it.editor == null }
                try {
                    val updated = readNotesList(current)
                    if (_state.value === current) _state.value = updated
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // Keep the visible list on a failed background read.
                }
            }
        }
    }

    fun reload() = reload(fromGesture = false)

    fun refreshFromGesture() {
        val editor = _state.value.editor
        if (editor == null) reload(fromGesture = true)
        else if (editor.id != null && !editor.dirty) loadEditor(editor, fromGesture = true)
    }

    private fun reload(fromGesture: Boolean) {
        val current = _state.value
        val editor = current.editor
        if (editor != null) {
            if (editor.draft == null) loadEditor(editor)
            return
        }
        runRequest("Не удалось загрузить заметки", refreshing = fromGesture) {
            if (fromGesture) workspaces.refreshFromServer()
            _state.value = readNotesList(_state.value).copy(error = null)
        }
    }

    private suspend fun readNotesList(current: NotesUiState): NotesUiState {
        val available = workspaces.getWorkspaces()
        val selected = available.find { it.id == (current.workspaceId ?: initialWorkspaceId) }
            ?: workspaces.selectedWorkspaceId()?.let { saved -> available.find { it.id == saved } }
            ?: available.firstOrNull()
        val id = selected?.id ?: return current.copy(
            workspaces = available, workspaceId = null, tags = emptyList(),
            notes = emptyList(), tagId = null, loaded = true
        )
        val tags = repository.getTags(id)
        val filter = current.tagId?.takeIf { tagId ->
            id == current.workspaceId && tags.any { it.id == tagId }
        }
        return current.copy(
            workspaces = available, workspaceId = id, tags = tags,
            notes = repository.getNotes(id, filter), tagId = filter, loaded = true
        )
    }

    fun selectWorkspace(id: Int) {
        val current = _state.value
        if (current.busy || current.workspaceId == id || current.editor != null ||
            current.workspaces.none { it.id == id }
        ) return
        _state.update { it.copy(workspaceId = id, tags = emptyList(), notes = emptyList(), tagId = null, loaded = false) }
        runRequest("Не удалось загрузить заметки") {
            workspaces.rememberWorkspace(id)
            loadWorkspace(id, null)
        }
    }

    fun selectTag(id: Int?) {
        val current = _state.value
        val workspaceId = current.workspaceId ?: return
        if (current.busy || current.tagId == id || (id != null && current.tags.none { it.id == id })) return
        _state.update { it.copy(tagId = id, notes = emptyList(), loaded = false) }
        runRequest("Не удалось загрузить заметки") {
            val notes = repository.getNotes(workspaceId, id)
            _state.update { it.copy(notes = notes, loaded = true) }
        }
    }

    private suspend fun loadWorkspace(id: Int, requestedTagId: Int?) {
        val (tags, requestedNotes) = coroutineScope {
            val tags = async { repository.getTags(id) }
            val notes = async { repository.getNotes(id, requestedTagId) }
            tags.await() to notes.await()
        }
        val tagId = requestedTagId?.takeIf { id -> tags.any { it.id == id } }
        val notes = if (tagId == requestedTagId) requestedNotes else repository.getNotes(id, null)
        _state.update { it.copy(tags = tags, notes = notes, tagId = tagId, loaded = true) }
    }

    fun openEditor(id: Int? = null) {
        val current = _state.value
        if (current.busy || !current.loaded || current.workspaceId == null || current.editor != null ||
            (id != null && current.notes.none { it.id == id })
        ) return
        val editor = NoteEditorState(id = id, original = if (id == null) NoteDraft() else null)
        _state.update { it.copy(editor = editor, error = null) }
        if (id != null) loadEditor(editor)
    }

    private fun loadEditor(editor: NoteEditorState, fromGesture: Boolean = false) {
        val id = editor.id ?: return
        val workspaceId = _state.value.workspaceId ?: return
        runRequest("Не удалось загрузить заметку", refreshing = fromGesture) {
            if (fromGesture) workspaces.refreshFromServer()
            val (note, tags) = coroutineScope {
                val note = async { repository.getNote(id) }
                val tags = async { repository.getTags(workspaceId) }
                note.await() to tags.await()
            }
            check(note.id == id && note.workspaceId == workspaceId)
            val draft = NoteDraft(
                title = note.title,
                content = note.content,
                pinned = note.isPinned,
                tagIds = note.tags.map { it.tag.id }.toSet()
            )
            _state.update {
                it.copy(tags = tags, editor = editor.copy(
                    original = draft,
                    draft = draft,
                    version = note.version,
                    originalLinks = note.tags.associate { link -> link.tag.id to link.linkUuid }
                ))
            }
        }
    }

    fun changeDraft(change: (NoteDraft) -> NoteDraft) {
        _state.update { current ->
            val editor = current.editor ?: return@update current
            val draft = editor.draft ?: return@update current
            if (current.busy) current else current.copy(editor = editor.copy(draft = change(draft)))
        }
    }

    fun closeEditor() {
        if (!_state.value.busy) _state.update { it.copy(editor = null, error = null) }
    }

    fun saveNote() {
        val current = _state.value
        val editor = current.editor ?: return
        val draft = editor.draft ?: return
        val workspaceId = current.workspaceId ?: return
        if (!draft.validTitle) return

        val allowedIds = current.tags.map { it.id }.toSet()
        val tagIds = draft.tagIds.filter { it in allowedIds }
        // Unchanged links are left to the server, including those added since the list was loaded.
        val original = editor.original ?: return
        val changedTagIds = tagIds.takeIf { draft.tagIds != original.tagIds }
        runRequest("Не удалось сохранить заметку", saving = true) {
            val note = if (editor.id == null) {
                repository.createNote(CreateNoteRequest(workspaceId, draft.title, draft.content, draft.pinned, tagIds))
            } else {
                if (draft == original) {
                    _state.update { it.copy(editor = null) }
                    return@runRequest
                }
                repository.updateNote(
                    editor.id,
                    UpdateNoteRequest(
                        title = draft.title.takeIf { it != original.title },
                        content = draft.content.takeIf { it != original.content },
                        isPinned = draft.pinned.takeIf { it != original.pinned },
                        tagIds = changedTagIds
                    ),
                    editor.version,
                    editor.originalLinks
                )
            }
            applyNote(note)
            _state.update { it.copy(editor = null) }
        }
    }

    fun togglePinned(note: Note) {
        if (_state.value.notes.none { it.id == note.id }) return
        runRequest("Не удалось изменить закрепление", saving = true) {
            applyNote(repository.updateNote(note.id, UpdateNoteRequest(isPinned = !note.isPinned), note.version))
        }
    }

    fun deleteNote(id: Int, onSuccess: () -> Unit) {
        val note = _state.value.notes.find { it.id == id } ?: return
        runRequest("Не удалось удалить заметку", saving = true) {
            repository.deleteNote(id, note.version)
            _state.update { current -> current.copy(notes = current.notes.filterNot { it.id == id }) }
            onSuccess()
        }
    }

    private fun applyNote(note: Note) {
        _state.update { current ->
            check(note.workspaceId == current.workspaceId)
            val matchesFilter = current.tagId == null || note.tags.any { it.tag.id == current.tagId }
            val remaining = current.notes.filterNot { it.id == note.id }
            current.copy(notes = (if (matchesFilter) remaining + note else remaining)
                .sortedWith(compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt }))
        }
    }

    fun saveTag(id: Int?, name: String, color: String?, attach: Boolean, version: Int? = null, onSuccess: () -> Unit) {
        val current = _state.value
        val workspaceId = current.workspaceId ?: return
        val trimmed = name.trim()
        if (trimmed.isEmpty() || Character.codePointCount(trimmed, 0, trimmed.length) > 50 ||
            (id != null && current.tags.none { it.id == id })
        ) return
        runRequest("Не удалось сохранить тег", saving = true) {
            val tag = if (id == null) repository.createTag(CreateTagRequest(workspaceId, trimmed, color))
                else repository.updateTag(id, UpdateTagRequest(trimmed, color), version)
            _state.update { state ->
                val editor = state.editor
                val draft = editor?.draft
                state.copy(
                    tags = (state.tags.filterNot { it.id == tag.id } + tag).sortedBy { it.name },
                    notes = state.notes.map { note ->
                        note.copy(tags = note.tags.map { if (it.tag.id == tag.id) it.copy(tag = tag) else it })
                    },
                    editor = if (attach && editor != null && draft != null) {
                        editor.copy(draft = draft.copy(tagIds = draft.tagIds + tag.id))
                    } else editor
                )
            }
            onSuccess()
        }
    }

    fun deleteTag(id: Int, onSuccess: () -> Unit) {
        val current = _state.value
        val workspaceId = current.workspaceId ?: return
        val tag = current.tags.find { it.id == id } ?: return
        val resetFilter = current.tagId == id
        runRequest("Не удалось удалить тег", saving = true) {
            repository.deleteTag(id, tag.version)
            _state.update { state ->
                state.copy(
                    tags = state.tags.filterNot { it.id == id },
                    notes = if (resetFilter) emptyList() else state.notes.map { note ->
                        note.copy(tags = note.tags.filterNot { it.tag.id == id })
                    },
                    tagId = if (resetFilter) null else state.tagId,
                    loaded = !resetFilter
                )
            }
            onSuccess()
            if (resetFilter) {
                _state.update { it.copy(loading = true, saving = false) }
                try {
                    val notes = repository.getNotes(workspaceId, null)
                    _state.update { it.copy(notes = notes, loaded = true) }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (exception: Exception) {
                    _state.update { it.copy(error = exception.toNotesError("Не удалось обновить список заметок")) }
                }
            }
        }
    }

    fun clearError() {
        if (!_state.value.busy) _state.update { it.copy(error = null) }
    }

    private fun runRequest(
        fallback: String,
        saving: Boolean = false,
        refreshing: Boolean = false,
        action: suspend () -> Unit
    ) {
        if (_state.value.busy) return
        _state.update { it.copy(loading = !saving, saving = saving, refreshing = refreshing, error = null) }
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                _state.update { it.copy(error = exception.toNotesError(fallback)) }
            } finally {
                _state.update { it.copy(loading = false, saving = false, refreshing = false) }
            }
        }
    }
}

private fun Exception.toNotesError(fallback: String): NotesError {
    val http = this as? HttpException
    return when (http?.code()) {
        401 -> NotesError("Срок действия сессии истёк. Войдите снова.", sessionExpired = true)
        409 -> NotesError("Тег с таким названием уже существует")
        400, 403, 404, 422 -> NotesError(http?.readServerMessage() ?: fallback)
        else -> NotesError(when (this) {
            is OfflineValidation -> message ?: fallback
            is IOException -> "$fallback. Проверьте подключение к интернету."
            else -> fallback
        })
    }
}

private fun HttpException.readServerMessage(): String? = runCatching {
    val body = response()?.errorBody()?.string() ?: return null
    when (val message = (Json.parseToJsonElement(body) as? JsonObject)?.get("message")) {
        is JsonPrimitive -> message.content
        is JsonArray -> message.mapNotNull { (it as? JsonPrimitive)?.content }.joinToString("\n").ifBlank { null }
        else -> null
    }
}.getOrNull()

