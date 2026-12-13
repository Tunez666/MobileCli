package com.tunez.lifetree.ui.screens.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tunez.lifetree.data.reminders.TaskReminders
import com.tunez.lifetree.data.sync.OfflineRuntime
import com.tunez.lifetree.ui.components.lifeTreeSwitchColors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun TaskReminderSettings(runtime: OfflineRuntime) {
    val context = LocalContext.current
    val enabled by runtime.tokens.taskRemindersEnabled.collectAsStateWithLifecycle(initialValue = false)
    val scope = rememberCoroutineScope()
    var available by remember { mutableStateOf(TaskReminders.canNotify(context)) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { available = TaskReminders.canNotify(context) }

    fun save(enabled: Boolean) {
        if (saving) return
        saving = true
        error = false
        scope.launch {
            try {
                runtime.setTaskReminders(enabled)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                error = true
            } finally {
                saving = false
            }
        }
    }

    val requestPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        available = TaskReminders.canNotify(context)
        if (granted && available) save(true)
    }

    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Напоминания о задачах", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            Switch(
                checked = enabled,
                enabled = !saving,
                colors = lifeTreeSwitchColors(),
                onCheckedChange = { checked ->
                    when {
                        !checked || TaskReminders.canNotify(context) -> save(checked)
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                            android.content.pm.PackageManager.PERMISSION_GRANTED ->
                            requestPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else -> available = false
                    }
                }
            )
        }
        Text(
            "Около 08:00, 13:00 и 19:00 по времени устройства",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!available) {
            TextButton(onClick = {
                try {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    )
                } catch (_: ActivityNotFoundException) {
                    error = true
                }
            }) { Text("Настройки уведомлений Android") }
        }
        if (error) Text("Не удалось изменить настройку", color = MaterialTheme.colorScheme.error)
    }
}
