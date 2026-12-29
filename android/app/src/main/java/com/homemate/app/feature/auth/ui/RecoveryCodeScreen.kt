package com.homemate.app.feature.auth.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.homemate.app.R
import com.homemate.app.core.ui.PrimaryButton
import com.homemate.app.core.ui.AppScreen

@Composable
fun RecoveryCodeScreen(code: String, onSaved: () -> Unit) {
    AppScreen(stringResource(R.string.title_recovery_code)) {
        Text(stringResource(R.string.recovery_explanation), style = MaterialTheme.typography.bodyLarge)
        Card(modifier = Modifier.fillMaxWidth()) {
            SelectionContainer {
                Text(
                    code,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
        PrimaryButton(stringResource(R.string.action_saved_code), onSaved)
    }
}
