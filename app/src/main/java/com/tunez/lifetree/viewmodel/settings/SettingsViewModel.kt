package com.tunez.lifetree.viewmodel.settings

import android.util.Patterns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tunez.lifetree.data.model.user.User
import com.tunez.lifetree.data.repository.UsersRepository
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException

internal const val DELETE_ACCOUNT_CONFIRMATION = "УДАЛИТЬ"

internal fun validUsername(value: String): Boolean {
    val name = value.trim()
    return name.isNotEmpty() && Character.codePointCount(name, 0, name.length) <= 20
}

internal fun validEmail(value: String): Boolean {
    val email = value.trim()
    return email.length <= 100 && Patterns.EMAIL_ADDRESS.matcher(email).matches()
}

internal fun validNewPassword(value: String): Boolean =
    Character.codePointCount(value, 0, value.length) in 8..72

enum class SettingsOperation { Load, Refresh, Name, Email, Password, Delete }

data class SettingsError(val message: String, val expiredSession: Boolean = false)

data class SettingsUiState(
    val profile: User? = null,
    val operation: SettingsOperation? = null,
    val loadError: SettingsError? = null,
    val actionError: SettingsError? = null,
    val message: String? = null,
    val sessionEnding: Boolean = false
) {
    val busy: Boolean get() = operation != null || sessionEnding
}

class SettingsViewModel(
    private val repository: UsersRepository,
    private val networkAvailable: () -> Boolean
) : ViewModel() {
    private val _state = MutableStateFlow(SettingsUiState())
    val state = _state.asStateFlow()

    init {
        reload()
    }

    fun reload() = load(SettingsOperation.Load)

    fun refresh() = load(SettingsOperation.Refresh)

    private fun load(operation: SettingsOperation) = runOperation(operation) {
        val profile = repository.getProfile()
        _state.update { it.copy(profile = profile) }
    }

    fun changeName(name: String) {
        if (!validUsername(name)) return
        updateProfile(SettingsOperation.Name, "Имя пользователя обновлено") {
            repository.updateName(name.trim())
        }
    }

    fun changeEmail(email: String) {
        if (!validEmail(email)) return
        updateProfile(SettingsOperation.Email, "Электронная почта обновлена") {
            repository.updateEmail(email.trim())
        }
    }

    fun changePassword(current: String, replacement: String, confirmation: String) {
        if (current.isEmpty() || !validNewPassword(replacement) || replacement != confirmation || replacement == current) return
        updateProfile(SettingsOperation.Password, "Пароль изменён") {
            repository.updatePassword(current, replacement)
        }
    }

    fun deleteAccount(confirmation: String) {
        if (confirmation != DELETE_ACCOUNT_CONFIRMATION) return
        runOperation(SettingsOperation.Delete) {
            repository.deleteAccount()
            _state.value = SettingsUiState(sessionEnding = true)
        }
    }

    fun clearActionError() = _state.update { it.copy(actionError = null) }

    fun clearMessage() = _state.update { it.copy(message = null) }

    private fun updateProfile(
        operation: SettingsOperation,
        message: String,
        update: suspend () -> User
    ) {
        runOperation(operation) {
            if (!networkAvailable()) {
                _state.update { it.copy(actionError = SettingsError("Подключитесь к интернету для сохранения изменений")) }
                return@runOperation
            }
            val user = update()
            _state.update { it.copy(profile = user, message = message) }
        }
    }

    private fun runOperation(operation: SettingsOperation, action: suspend () -> Unit) {
        if (_state.value.busy) return
        val loadingProfile = operation == SettingsOperation.Load || operation == SettingsOperation.Refresh
        _state.update {
            it.copy(
                operation = operation,
                loadError = if (loadingProfile) null else it.loadError,
                actionError = null
            )
        }
        viewModelScope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                val error = exception.toSettingsError(operation)
                _state.update {
                    if (loadingProfile) it.copy(loadError = error) else it.copy(actionError = error)
                }
            } finally {
                _state.update { it.copy(operation = null) }
            }
        }
    }
}

private fun Exception.toSettingsError(operation: SettingsOperation): SettingsError {
    val http = this as? HttpException
    if (http?.code() == 401) {
        val incorrectPassword = operation == SettingsOperation.Password &&
            http.readMessage() == "Введен неверный текущий пароль"
        return if (incorrectPassword) SettingsError("Текущий пароль введён неверно")
        else SettingsError("Срок действия сессии истёк. Войдите снова.", expiredSession = true)
    }
    if (http?.code() == 409) {
        when (operation) {
            SettingsOperation.Email -> return SettingsError("Этот адрес электронной почты уже используется")
            SettingsOperation.Password -> return SettingsError("Новый пароль должен отличаться от текущего")
            else -> Unit
        }
    }
    val status = http?.code()
    if (status == 400 || status == 422) {
        return SettingsError("Сервер отклонил введённые данные. Проверьте поля и попробуйте снова.")
    }
    if (this is IOException) return SettingsError("Проверьте подключение к интернету и попробуйте снова")
    return SettingsError(
        when (operation) {
            SettingsOperation.Load, SettingsOperation.Refresh -> "Не удалось загрузить профиль"
            SettingsOperation.Name -> "Не удалось изменить имя пользователя"
            SettingsOperation.Email -> "Не удалось изменить электронную почту"
            SettingsOperation.Password -> "Не удалось изменить пароль"
            SettingsOperation.Delete -> "Не удалось удалить аккаунт"
        }
    )
}

private fun HttpException.readMessage(): String? = runCatching {
    val raw = response()?.errorBody()?.string() ?: return null
    val error = Json.parseToJsonElement(raw) as? JsonObject ?: return null
    (error["message"] as? JsonPrimitive)?.content
}.getOrNull()

