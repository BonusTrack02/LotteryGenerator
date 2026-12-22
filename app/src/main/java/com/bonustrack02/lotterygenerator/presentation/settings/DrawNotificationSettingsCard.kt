package com.bonustrack02.lotterygenerator.presentation.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.bonustrack02.lotterygenerator.R
import com.bonustrack02.lotterygenerator.notification.DrawNotificationChannel

@Composable
fun DrawNotificationSettingsCard(
    enabled: Boolean,
    isLoading: Boolean,
    hasError: Boolean,
    onEnabledChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    var notificationsAllowed by remember { mutableStateOf(DrawNotificationChannel.canPost(context)) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val label = stringResource(R.string.settings_draw_notifications)

    LifecycleResumeEffect(Unit) {
        notificationsAllowed = DrawNotificationChannel.canPost(context)
        if (notificationsAllowed) permissionDenied = false
        onPauseOrDispose { }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = DrawNotificationChannel.canPost(context)
        permissionDenied = !granted || !notificationsAllowed
        if (!permissionDenied) onEnabledChange(true)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.settings_draw_notification_description),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = enabled,
                    enabled = !isLoading,
                    modifier = Modifier.semantics { contentDescription = label },
                    onCheckedChange = { checked ->
                        notificationsAllowed = DrawNotificationChannel.canPost(context)
                        when {
                            !checked -> {
                                permissionDenied = false
                                onEnabledChange(false)
                            }
                            notificationsAllowed -> onEnabledChange(true)
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                                PackageManager.PERMISSION_GRANTED -> {
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            else -> permissionDenied = true
                        }
                    },
                )
            }
            if (permissionDenied || (enabled && !notificationsAllowed)) {
                Text(
                    stringResource(R.string.draw_notification_permission_required),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    })
                }) {
                    Text(stringResource(R.string.open_notification_settings))
                }
            }
            if (hasError) {
                Text(
                    stringResource(R.string.draw_notification_save_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
