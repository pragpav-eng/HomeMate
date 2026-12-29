package com.homemate.app.navigation

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.designsystem.ThemeMode
import com.homemate.app.core.designsystem.ThemeStore
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.ConfirmDialog
import com.homemate.app.core.ui.SectionHeader
import com.homemate.app.feature.auth.ui.LogOutProblem
import com.homemate.app.feature.notifications.Reminders
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class AppearanceViewModel @Inject constructor(private val themes: ThemeStore) : ViewModel() {
    val mode = themes.mode
    fun choose(mode: ThemeMode) = themes.choose(mode)
}

@Composable
fun MoreScreen(
    onMembers: () -> Unit,
    onLogOut: () -> Unit,
    logOutProblem: LogOutProblem?,
    onProblemShown: () -> Unit,
    appearance: AppearanceViewModel = hiltViewModel(),
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val mode by appearance.mode.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var notifying by rememberSaveable { mutableStateOf(Reminders.allowed(context)) }
    LifecycleResumeEffect(Unit) {
        // They may have just changed it in the phone's settings.
        notifying = Reminders.allowed(context)
        onPauseOrDispose {}
    }

    AppScreen(stringResource(R.string.tab_more)) {
        MenuRow(R.drawable.ic_family, stringResource(R.string.title_members), onMembers)
        HorizontalDivider()
        ListItem(
            modifier = Modifier.clickable {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            },
            leadingContent = {
                Icon(painterResource(R.drawable.ic_clock), contentDescription = null)
            },
            headlineContent = { Text(stringResource(R.string.title_notifications)) },
            supportingContent = {
                Text(
                    stringResource(
                        if (notifying) R.string.notifications_on else R.string.notifications_off,
                    ),
                )
            },
        )
        HorizontalDivider()
        SectionHeader(stringResource(R.string.title_appearance))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { option ->
                FilterChip(
                    selected = mode == option,
                    onClick = { appearance.choose(option) },
                    label = { Text(stringResource(option.label)) },
                )
            }
        }
        HorizontalDivider()
        MenuRow(R.drawable.ic_logout, stringResource(R.string.action_log_out)) {
            confirming = true
        }
    }

    if (confirming) {
        ConfirmDialog(
            title = stringResource(R.string.log_out_question),
            message = stringResource(R.string.log_out_explanation),
            confirmText = stringResource(R.string.action_log_out),
            onConfirm = onLogOut,
            onDismiss = { confirming = false },
        )
    }
    logOutProblem?.let { problem ->
        AlertDialog(
            onDismissRequest = onProblemShown,
            title = { Text(stringResource(R.string.title_cannot_log_out)) },
            text = {
                Text(
                    problem.message ?: stringResource(R.string.error_no_connection),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onProblemShown()
                        if (problem.needsAdmin) onMembers()
                    },
                ) {
                    Text(
                        stringResource(
                            if (problem.needsAdmin) R.string.action_choose_admin
                            else R.string.action_ok,
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun MenuRow(icon: Int, label: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        headlineContent = { Text(label) },
    )
}
