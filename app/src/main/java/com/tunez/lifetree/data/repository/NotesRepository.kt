package com.tunez.lifetree.data.repository

import com.tunez.lifetree.data.model.note.CreateNoteRequest
import com.tunez.lifetree.data.model.note.CreateTagRequest
import com.tunez.lifetree.data.model.note.Note
import com.tunez.lifetree.data.model.note.Tag
import com.tunez.lifetree.data.model.note.UpdateNoteRequest
import com.tunez.lifetree.data.model.note.UpdateTagRequest
import com.tunez.lifetree.data.sync.AccountTransaction
import com.tunez.lifetree.data.sync.EntityKind
import com.tunez.lifetree.data.sync.OfflineData
import com.tunez.lifetree.data.sync.OfflineValidation
import com.tunez.lifetree.data.sync.Record
import com.tunez.lifetree.data.sync.fields
import com.tunez.lifetree.data.sync.note
import com.tunez.lifetree.data.sync.required
import com.tunez.lifetree.data.sync.string
import com.tunez.lifetree.data.sync.tag

class NotesRepository internal constructor(private val data: OfflineData) {
    suspend fun getNotes(workspaceId: Int, tagId: Int?) = data.read {
        val workspace = raw(EntityKind.Workspace, workspaceId)?.key?.uuid
        list(EntityKind.Note).filter { it.data?.string("workspaceId") == workspace }
            .map { note(it) }
            .filter { note -> tagId == null || note.tags.any { it.tag.id == tagId } }
            .sortedWith(compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt })
    }

    suspend fun getNote(id: Int) = data.read { note(visible(EntityKind.Note, id)) }

    suspend fun createNote(request: CreateNoteRequest): Note = data.edit {
        val workspace = projection().visible(EntityKind.Workspace, request.workspaceId).key.uuid
        val key = create(EntityKind.Note, fields(
            "workspaceId" to workspace, "title" to request.title, "content" to request.content, "isPinned" to request.isPinned
        ))
        changeLinks(projection().get(key), request.tagIds)
        val view = projection()
        view.note(view.get(key))
    }

    suspend fun updateNote(
        id: Int,
        request: UpdateNoteRequest,
        version: Int?,
        originalLinks: Map<Int, String?>? = null
    ): Note = data.edit {
        val record = projection().visible(EntityKind.Note, id)
        val patch = listOfNotNull(
            request.title?.let { "title" to it },
            request.content?.let { "content" to it },
            request.isPinned?.let { "isPinned" to it }
        )
        update(record, fields(*patch.toTypedArray()), version)
        request.tagIds?.let { changeLinks(record, it, originalLinks) }
        val view = projection()
        view.note(view.get(record.key))
    }

    private fun AccountTransaction.changeLinks(note: Record, tagIds: List<Int>, originalLinks: Map<Int, String?>? = null) {
        val workspace = note.data!!.required("workspaceId")
        val view = projection()
        val desired = tagIds.toSet()
        val desiredAdditions = if (originalLinks == null) desired else desired - originalLinks.keys
        val additions = desiredAdditions.map { id ->
            view.visible(EntityKind.Tag, id).also {
                if (it.data?.string("workspaceId") != workspace) throw OfflineValidation("Тег из другого пространства.")
            }.key.uuid
        }.toSet()
        val current = view.list(EntityKind.NoteTag).filter { it.data?.string("noteId") == note.key.uuid }
        val removableLinks = originalLinks?.filterKeys { it !in desired }?.values
        current.filter { if (removableLinks == null) it.data?.string("tagId") !in additions else it.key.uuid in removableLinks }
            .forEach { delete(it) }
        val attached = current.mapNotNull { it.data?.string("tagId") }.toSet()
        (additions - attached).forEach { tag ->
            create(EntityKind.NoteTag, fields("noteId" to note.key.uuid, "tagId" to tag), fields("workspaceId" to workspace))
        }
    }

    suspend fun deleteNote(id: Int, version: Int?) = data.edit { delete(projection().visible(EntityKind.Note, id), version) }

    suspend fun getTags(workspaceId: Int) = data.read {
        val workspace = raw(EntityKind.Workspace, workspaceId)?.key?.uuid
        list(EntityKind.Tag).filter { it.data?.string("workspaceId") == workspace }.map { tag(it) }.sortedBy { it.name }
    }

    suspend fun createTag(request: CreateTagRequest): Tag = data.edit {
        val workspace = projection().visible(EntityKind.Workspace, request.workspaceId).key.uuid
        checkTagName(workspace, request.name)
        val key = create(EntityKind.Tag, fields("workspaceId" to workspace, "name" to request.name, "color" to request.color))
        val view = projection()
        view.tag(view.get(key))
    }

    suspend fun updateTag(id: Int, request: UpdateTagRequest, version: Int?): Tag = data.edit {
        val record = projection().visible(EntityKind.Tag, id)
        checkTagName(record.data!!.required("workspaceId"), request.name, id)
        update(record, fields("name" to request.name, "color" to request.color), version)
        val view = projection()
        view.tag(view.get(record.key))
    }

    private fun AccountTransaction.checkTagName(workspace: String, name: String, except: Int? = null) {
        val taken = projection().list(EntityKind.Tag).any {
            it.alias != except && it.data?.string("workspaceId") == workspace &&
                it.data?.string("name") == name
        }
        if (taken) throw OfflineValidation("Тег с таким названием уже существует.")
    }

    suspend fun deleteTag(id: Int, version: Int?) = data.edit { delete(projection().visible(EntityKind.Tag, id), version) }
}
