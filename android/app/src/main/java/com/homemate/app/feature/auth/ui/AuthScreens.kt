package com.homemate.app.feature.auth.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.ErrorState
import com.homemate.app.core.ui.LinkButton
import com.homemate.app.core.ui.PrimaryButton

private data class Wording(val title: Int, val hint: Int, val action: Int, val pin: Int)

private fun AuthMode.wording() = when (this) {
    AuthMode.CREATE -> Wording(
        R.string.title_create,
        R.string.subtitle_create,
        R.string.action_create,
        R.string.label_set_pin,
    )
    AuthMode.JOIN -> Wording(
        R.string.title_join,
        R.string.subtitle_join,
        R.string.action_join,
        R.string.label_pin,
    )
    AuthMode.RESET_PIN -> Wording(
        R.string.title_reset_pin,
        R.string.subtitle_reset_pin,
        R.string.action_reset_pin,
        R.string.label_new_pin,
    )
}

@Composable
fun AuthScreen(
    mode: AuthMode,
    onBack: () -> Unit,
    onForgotPin: () -> Unit = {},
    viewModel: AuthViewModel = hiltViewModel(),
) {
    val form by viewModel.form.collectAsStateWithLifecycle()
    val submit = { viewModel.submit(mode) }
    val wording = mode.wording()

    AppScreen(title = stringResource(wording.title), onBack = onBack) {
        Text(
            stringResource(wording.hint),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Field(
            form.familyName,
            viewModel::onFamilyName,
            stringResource(R.string.label_family_name),
            words,
            icon = R.drawable.ic_family,
        )
        RelationDropdown(form.relation, viewModel::onRelation)
        Field(
            form.name,
            viewModel::onName,
            stringResource(R.string.label_name),
            words,
            icon = R.drawable.ic_person,
        )
        if (mode == AuthMode.RESET_PIN) {
            Field(
                form.recoveryCode,
                viewModel::onRecoveryCode,
                stringResource(R.string.label_recovery_code),
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Next,
                ),
            )
        }
        Field(
            form.pin,
            viewModel::onPin,
            stringResource(wording.pin),
            KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            icon = R.drawable.ic_lock,
            secret = true,
            onDone = submit,
        )

        when (val error = form.error) {
            null -> Unit
            AuthError.NoConnection ->
                ErrorState(stringResource(R.string.error_no_connection), onRetry = submit)
            else -> Text(error.text(), color = MaterialTheme.colorScheme.error)
        }
        PrimaryButton(stringResource(wording.action), submit, busy = form.submitting)
        if (mode == AuthMode.JOIN) {
            LinkButton(stringResource(R.string.action_forgot_pin), onForgotPin)
        }
    }
}

private val words = KeyboardOptions(
    capitalization = KeyboardCapitalization.Words,
    imeAction = ImeAction.Next,
)

@Composable
private fun AuthError.text(): String = when (this) {
    AuthError.ShortFamilyName -> stringResource(R.string.error_family_name)
    AuthError.MissingRelation -> stringResource(R.string.error_relation)
    AuthError.BadPin -> stringResource(R.string.error_pin)
    AuthError.MissingRecoveryCode -> stringResource(R.string.error_recovery_code)
    AuthError.NoConnection -> stringResource(R.string.error_no_connection)
    is AuthError.FromServer -> message
}

@Composable
private fun Field(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    keyboard: KeyboardOptions,
    icon: Int? = null,
    secret: Boolean = false,
    onDone: (() -> Unit)? = null,
) {
    var shown by rememberSaveable { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = keyboard,
        keyboardActions = onDone?.let { done -> KeyboardActions(onDone = { done() }) }
            ?: KeyboardActions.Default,
        leadingIcon = icon?.let { { Icon(painterResource(it), contentDescription = null) } },
        trailingIcon = if (secret) {
            { ShowPinButton(shown) { shown = !shown } }
        } else {
            null
        },
        visualTransformation = if (secret && !shown) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun ShowPinButton(shown: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            painterResource(
                if (shown) R.drawable.ic_visibility_off else R.drawable.ic_visibility,
            ),
            contentDescription = stringResource(
                if (shown) R.string.action_hide_pin else R.string.action_show_pin,
            ),
        )
    }
}
