package com.homemate.app.navigation

import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.homemate.app.R
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.ConfirmDialog

@Composable
fun MoreScreen(onMembers: () -> Unit, onLogOut: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }

    AppScreen(stringResource(R.string.tab_more)) {
        MenuRow(R.drawable.ic_family, stringResource(R.string.title_members), onMembers)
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
}

@Composable
private fun MenuRow(icon: Int, label: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        headlineContent = { Text(label) },
    )
}
