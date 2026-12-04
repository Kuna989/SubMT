package pl.submt.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import android.content.Intent
import android.provider.Settings
import pl.submt.security.AppLock
import pl.submt.R
import pl.submt.data.settings.AppSettings
import pl.submt.data.settings.AppTheme
import pl.submt.data.settings.SettingsRepository
import pl.submt.domain.validation.SubscriptionValidator

@Composable
internal fun PreferenceFields(settings: AppSettings, model: SettingsViewModel) {
    PreferenceMenu(stringResource(R.string.pref_currency), settings.baseCurrency,
        SettingsRepository.supportedCurrencies, { it }, model::setCurrency)
    PreferenceMenu(stringResource(R.string.pref_days), settings.defaultReminderDays,
        SubscriptionValidator.REMINDER_DAYS_RANGE.toList(), { it.toString() }, model::setReminderDays)
    PreferenceMenu(stringResource(R.string.pref_theme), settings.theme, AppTheme.entries, { theme ->
        stringResource(when (theme) {
            AppTheme.SYSTEM -> R.string.pref_system
            AppTheme.LIGHT -> R.string.pref_light
            AppTheme.DARK -> R.string.pref_dark
        })
    }, model::setTheme)
    val context = LocalContext.current
    var unavailable by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(settings.lockRequested, role = Role.Switch,
        onValueChange = { requested ->
            unavailable = requested && !AppLock.available(context)
            if (!unavailable) model.setLockRequested(requested)
        }).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.pref_lock))
            Text(stringResource(R.string.pref_lock_detail), style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = settings.lockRequested, onCheckedChange = null)
    }
    if (unavailable) {
        Text(stringResource(R.string.lock_unavailable), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }) {
            Text(stringResource(R.string.lock_device_settings))
        }
    }
}

@Composable
private fun <T> PreferenceMenu(
    title: String, value: T, options: List<T>, label: @Composable (T) -> String, onChange: (T) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(title, Modifier.weight(1f))
            Text(label(value))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(label(option)) }, modifier = Modifier.semantics { selected = option == value }, onClick = {
                    expanded = false
                    onChange(option)
                })
            }
        }
    }
}
