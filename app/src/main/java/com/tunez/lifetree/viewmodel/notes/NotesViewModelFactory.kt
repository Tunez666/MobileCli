package com.tunez.lifetree.viewmodel.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.tunez.lifetree.data.repository.NotesRepository
import com.tunez.lifetree.data.repository.WorkspaceRepository

class NotesViewModelFactory(
    private val workspaces: WorkspaceRepository,
    private val repository: NotesRepository,
    private val initialWorkspaceId: Int?
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass == NotesViewModel::class.java)
        return NotesViewModel(workspaces, repository, initialWorkspaceId) as T
    }
}
