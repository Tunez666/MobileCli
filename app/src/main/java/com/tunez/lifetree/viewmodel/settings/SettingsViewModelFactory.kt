package com.tunez.lifetree.viewmodel.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.tunez.lifetree.data.repository.UsersRepository

class SettingsViewModelFactory(
    private val repository: UsersRepository,
    private val networkAvailable: () -> Boolean
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        require(modelClass == SettingsViewModel::class.java)
        return SettingsViewModel(repository, networkAvailable) as T
    }
}

