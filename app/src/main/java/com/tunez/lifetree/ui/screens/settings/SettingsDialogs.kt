package com.tunez.lifetree.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.tunez.lifetree.viewmodel.settings.DELETE_ACCOUNT_CONFIRMATION
import com.tunez.lifetree.viewmodel.settings.SettingsError
import com.tunez.lifetree.viewmodel.settings.validEmail
import com.tunez.lifetree.viewmodel.settings.validNewPassword
import com.tunez.lifetree.viewmodel.settings.validUsername
import com.tunez.lifetree.ui.components.FormFieldShape
import com.tunez.lifetree.ui.components.FormDialogShape

@Composable
internal fun ProfileEditDialog(
    current: String,
    editEmail: Boolean,
    online: Boolean,
    busy: Boolean,
    error: SettingsError?,
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var value by rememberSaveable(current, editEmail) { mutableStateOf(if (editEmail) "" else current) }
    val valid = if (editEmail) validEmail(value) else validUsername(value)
    val validation = if (editEmail) "Введите корректный адрес (до 100 символов)" else "Введите имя длиной от 1 до 20 символов"
    SettingsDialogFrame(
        title = if (editEmail) "Изменить электронную почту" else "Изменить имя пользователя",
        confirmText = "Сохранить",
        online = online,
        canConfirm = valid && value.trim() != current,
        busy = busy,
        error = error,
        onSignIn = onSignIn,
        onDismiss = onDismiss,
        onConfirm = { onSave(value) }
    ) {
        if (editEmail) Text("Текущая почта: $current", style = MaterialTheme.typography.bodyMedium)
        OutlinedTextField(
            value = value,
            onValueChange = { value = it },
            label = { Text(if (editEmail) "Новый адрес" else "Имя пользователя") },
            modifier = Modifier.fillMaxWidth(),
            shape = FormFieldShape,
            singleLine = true,
            enabled = !busy,
            keyboardOptions = KeyboardOptions(keyboardType = if (editEmail) KeyboardType.Email else KeyboardType.Text),
            isError = value.isNotEmpty() && !valid,
            supportingText = { if (value.isNotEmpty() && !valid) Text(validation) }
        )
    }
}

@Composable
internal fun PasswordEditDialog(
    online: Boolean,
    busy: Boolean,
    error: SettingsError?,
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, String) -> Unit
) {
    var current by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    val replacementError = when {
        replacement.isEmpty() -> null
        !validNewPassword(replacement) -> "От 8 до 72 символов"
        replacement == current -> "Новый пароль должен отличаться от текущего"
        else -> null
    }
    val mismatch = confirmation.isNotEmpty() && replacement != confirmation
    SettingsDialogFrame(
        title = "Изменить пароль",
        confirmText = "Сохранить",
        online = online,
        canConfirm = current.isNotEmpty() && replacement.isNotEmpty() && replacementError == null &&
            confirmation.isNotEmpty() && !mismatch,
        busy = busy,
        error = error,
        onSignIn = onSignIn,
        onDismiss = onDismiss,
        onConfirm = { onSave(current, replacement, confirmation) }
    ) {
        PasswordField("Текущий пароль", current, { current = it }, visible, busy)
        PasswordField("Новый пароль", replacement, { replacement = it }, visible, busy, replacementError)
        PasswordField(
            "Подтверждение нового пароля",
            confirmation,
            { confirmation = it },
            visible,
            busy,
            if (mismatch) "Пароли не совпадают" else null
        )
        TextButton(onClick = { visible = !visible }, enabled = !busy) {
            Text(if (visible) "Скрыть пароли" else "Показать пароли")
        }
    }
}

@Composable
private fun PasswordField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    visible: Boolean,
    busy: Boolean,
    validationError: String? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        shape = FormFieldShape,
        enabled = !busy,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        isError = validationError != null,
        supportingText = if (validationError != null) {
            { Text(validationError) }
        } else null
    )
}

@Composable
internal fun LogoutDialog(pending: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        shape = FormDialogShape,
        title = { Text("Выйти из аккаунта?") },
        text = {
            Text(
                if (pending > 0) {
                    "Несинхронизированных операций: $pending. Они останутся на устройстве до повторного входа в этот аккаунт."
                } else {
                    "Если есть несинхронизированные изменения, они останутся на устройстве до повторного входа в этот аккаунт."
                }
            )
        },
        onDismissRequest = onDismiss,
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Выйти") } }
    )
}

@Composable
internal fun DeleteAccountDialog(
    busy: Boolean,
    error: SettingsError?,
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
    onDelete: (String) -> Unit
) {
    var confirmation by rememberSaveable { mutableStateOf("") }
    SettingsDialogFrame(
        title = "Удалить аккаунт?",
        confirmText = "Удалить аккаунт",
        canConfirm = confirmation == DELETE_ACCOUNT_CONFIRMATION,
        busy = busy,
        destructive = true,
        error = error,
        onSignIn = onSignIn,
        onDismiss = onDismiss,
        onConfirm = { onDelete(confirmation) }
    ) {
        Text(
            "Ваш аккаунт, рабочие пространства, задачи, заметки и теги будут безвозвратно удалены. " +
                "Это действие невозможно отменить"
        )
        OutlinedTextField(
            value = confirmation,
            onValueChange = { confirmation = it },
            label = { Text("Введите «$DELETE_ACCOUNT_CONFIRMATION»") },
            modifier = Modifier.fillMaxWidth(),
            shape = FormFieldShape,
            singleLine = true,
            enabled = !busy
        )
    }
}

@Composable
internal fun SettingsErrorText(error: SettingsError, onSignIn: () -> Unit, onRetry: (() -> Unit)? = null) {
    Column {
        Text(error.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        if (error.expiredSession) {
            TextButton(onClick = onSignIn) { Text("Войти снова") }
        } else if (onRetry != null) {
            TextButton(onClick = onRetry) { Text("Повторить") }
        }
    }
}

@Composable
private fun SettingsDialogFrame(
    title: String,
    confirmText: String,
    canConfirm: Boolean,
    busy: Boolean,
    error: SettingsError?,
    onSignIn: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    destructive: Boolean = false,
    online: Boolean = true,
    content: @Composable () -> Unit
) {
    val confirmEnabled = online && canConfirm && !busy && error?.expiredSession != true
    AlertDialog(
        shape = FormDialogShape,
        title = { Text(title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                content()
                if (!online) Text("Подключитесь к интернету для сохранения изменений")
                else error?.let { SettingsErrorText(it, onSignIn) }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        onDismissRequest = { if (!busy) onDismiss() },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Отмена") } },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = confirmEnabled) {
                Text(
                    confirmText,
                    color = if (destructive && confirmEnabled) MaterialTheme.colorScheme.error else Color.Unspecified
                )
            }
        }
    )
}

