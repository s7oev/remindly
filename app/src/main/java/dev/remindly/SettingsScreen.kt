package dev.remindly

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

private enum class SettingField(val label: String) {
    DEFAULT("Default snooze (minutes)"),
    AUTOMATIC("Automatic snooze (minutes)"),
    RINGING("Ringing duration (seconds)"),
    PRESETS("Snooze presets");

    fun value(settings: Settings): String = when (this) {
        DEFAULT -> settings.defaultMinutes.toString()
        AUTOMATIC -> settings.autoMinutes.toString()
        RINGING -> settings.ringSeconds.toString()
        PRESETS -> settings.presets.joinToString(", ")
    }

    fun apply(settings: Settings, input: String): Settings? {
        if (this == PRESETS) {
            val parts = input.split(",")
            val values = parts.mapNotNull { it.trim().toLongOrNull() }
            if (parts.size != values.size || values.size !in 1..12 || values.any { it !in 1..525600 }) return null
            return settings.copy(presets = values.distinct())
        }
        val value = input.toLongOrNull() ?: return null
        val limit = if (this == RINGING) 3600 else 525600
        if (value !in 1..limit) return null
        return when (this) {
            DEFAULT -> settings.copy(defaultMinutes = value)
            AUTOMATIC -> settings.copy(autoMinutes = value)
            RINGING -> settings.copy(ringSeconds = value)
            PRESETS -> null
        }
    }
}

@Composable
fun SettingsScreen(settings: Settings, vm: ReminderViewModel, onDiagnostics: () -> Unit) {
    var field by remember { mutableStateOf<SettingField?>(null) }
    val save: (Settings) -> Unit = { vm.saveSettings(it) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Alarm behavior", style = MaterialTheme.typography.titleLarge)
        SettingFields(settings) { field = it }
        SoundSettings(settings, save)
        SettingSwitch("Vibration", settings.vibration) { save(settings.copy(vibration = it)) }
        HorizontalDivider()
        Button(onClick = onDiagnostics, modifier = Modifier.fillMaxWidth()) { Text("Alarm diagnostics and permissions") }
    }
    field?.let { selected ->
        SettingDialog(selected, settings, dismiss = { field = null }) {
            save(it)
            field = null
        }
    }
}

@Composable
private fun SettingFields(settings: Settings, select: (SettingField) -> Unit) {
    SettingField.entries.forEach { field ->
        OutlinedButton(onClick = { select(field) }, modifier = Modifier.fillMaxWidth()) {
            Text("${field.label} · ${field.value(settings)}")
        }
    }
}

@Composable
private fun SettingDialog(field: SettingField, settings: Settings, dismiss: () -> Unit, save: (Settings) -> Unit) {
    var value by remember(field) { mutableStateOf(field.value(settings)) }
    var invalid by remember(field) { mutableStateOf(false) }
    AlertDialog(onDismissRequest = dismiss, title = { Text(field.label) },
        text = {
            OutlinedTextField(value, {
                value = it
                invalid = false
            }, isError = invalid,
                supportingText = { if (invalid) Text("Enter a valid positive value") },
                modifier = Modifier.fillMaxWidth())
        },
        confirmButton = {
            TextButton(onClick = {
                val updated = field.apply(settings, value)
                if (updated == null) invalid = true else save(updated)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
private fun SoundSettings(settings: Settings, save: (Settings) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) save(settings.copy(soundUri = uri.toString()))
        }
    }
    SettingSwitch("Sound", settings.sound) { save(settings.copy(sound = it)) }
    OutlinedButton(onClick = {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
            .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        picker.launch(intent)
    }) { Text("Choose alarm sound") }
    var volume by remember(settings.volume) { mutableFloatStateOf(settings.volume) }
    Text("Volume")
    Slider(volume, { volume = it }, onValueChangeFinished = { save(settings.copy(volume = volume)) })
}

@Composable
private fun SettingSwitch(label: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, change)
    }
}
