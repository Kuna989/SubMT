package pl.submt.ui.settings

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import pl.submt.R
import pl.submt.reminders.PaymentNotifications
import pl.submt.ui.components.SubMtTopAppBar

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val settingsModel = viewModel<SettingsViewModel> {
        SettingsViewModel(context.applicationContext as android.app.Application)
    }
    val preferences by settingsModel.state.collectAsStateWithLifecycle()
    val saveError by settingsModel.saveError.collectAsStateWithLifecycle()
    var enabled by remember { mutableStateOf(PaymentNotifications.enabled(context)) }
    var needsPermission by remember { mutableStateOf(PaymentNotifications.needsPermission(context)) }
    fun refreshStatus() {
        enabled = PaymentNotifications.enabled(context)
        needsPermission = PaymentNotifications.needsPermission(context)
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        refreshStatus()
    }
    LifecycleResumeEffect(context) {
        refreshStatus()
        onPauseOrDispose { }
    }
    Scaffold(modifier = modifier, topBar = { SubMtTopAppBar(title = stringResource(R.string.nav_settings)) }) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (val state = preferences) {
                PreferencesState.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth())
                PreferencesState.ReadError -> {
                    Text(stringResource(R.string.pref_read_error), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                    TextButton(onClick = settingsModel::retry) { Text(stringResource(R.string.rates_retry)) }
                }
                is PreferencesState.Ready -> PreferenceFields(state.settings, settingsModel)
            }
            if (saveError) Text(stringResource(R.string.pref_save_error), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = MaterialTheme.colorScheme.error)
            HorizontalDivider()
            Text(stringResource(R.string.reminder_channel), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(stringResource(if (enabled) R.string.reminders_enabled else R.string.reminders_disabled),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            if (needsPermission) {
                Button(onClick = { permissionRequest.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text(stringResource(R.string.reminders_allow))
                }
            }
            TextButton(onClick = {
                val manager = requireNotNull(context.getSystemService(android.app.NotificationManager::class.java))
                val intent = if (manager.areNotificationsEnabled()) {
                    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_CHANNEL_ID, PaymentNotifications.CHANNEL_ID)
                } else {
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                }
                context.startActivity(intent.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }) { Text(stringResource(R.string.reminders_manage)) }
        }
    }
}
