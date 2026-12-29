package com.homemate.app.feature.family.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.homemate.app.R
import com.homemate.app.core.ui.AppScreen
import com.homemate.app.core.ui.ConfirmDialog
import com.homemate.app.core.ui.SoftCard
import com.homemate.app.feature.auth.ui.Relation
import com.homemate.app.feature.family.data.Member

@Composable
fun MembersScreen(onBack: () -> Unit, viewModel: FamilyViewModel = hiltViewModel()) {
    val failure by viewModel.failure.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pending by remember { mutableStateOf<Pair<Member, MemberAction>?>(null) }

    val noConnection = stringResource(R.string.error_no_connection)
    val retry = stringResource(R.string.action_retry)
    LaunchedEffect(failure) {
        val failed = failure ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(
            message = failed.message ?: noConnection,
            actionLabel = retry.takeIf { failed.message == null },
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.perform(failed.member, failed.action)
        } else {
            viewModel.failureShown()
        }
    }

    AppScreen(stringResource(R.string.title_members), onBack = onBack, snackbar = snackbar) {
        FamilyContent(viewModel) { members ->
            JoinRequests(viewModel)
            val iAmAdmin = members.any { it.you && it.admin }
            members.forEach { member ->
                MemberRow(
                    member = member,
                    canManage = iAmAdmin && !member.you,
                    onAction = { pending = member to it },
                )
            }
        }
    }

    pending?.let { (member, action) ->
        val name = member.displayName()
        ConfirmDialog(
            title = stringResource(action.question, name),
            message = stringResource(action.explanation),
            confirmText = stringResource(action.label),
            onConfirm = { viewModel.perform(member, action) },
            onDismiss = { pending = null },
        )
    }
}

/** Only admins are sent any, so only they see this. */
@Composable
private fun JoinRequests(viewModel: FamilyViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val error by viewModel.requestError.collectAsStateWithLifecycle()
    val requests = (state as? FamilyState.Loaded)?.requests.orEmpty()

    error?.let {
        Text(
            it.ifEmpty { stringResource(R.string.error_no_connection) },
            color = MaterialTheme.colorScheme.error,
        )
    }
    requests.forEach { request ->
        val relation = stringResource(
            (Relation.entries.find { it.code == request.relation } ?: Relation.OTHER).label,
        )
        val name = request.name.ifEmpty { relation }
        SoftCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(
                        if (request.newPhone) R.string.wants_to_sign_in else R.string.wants_to_join,
                        name,
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.joins_as, relation))
                Text(stringResource(R.string.match_check_code, request.code))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { viewModel.answer(request, accept = true) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.action_accept)) }
                    OutlinedButton(
                        onClick = { viewModel.answer(request, accept = false) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.action_decline)) }
                }
            }
        }
    }
}

private val MemberAction.label
    get() = when (this) {
        MemberAction.MAKE_ADMIN -> R.string.action_make_admin
        MemberAction.MAKE_MEMBER -> R.string.action_make_member
        MemberAction.REMOVE -> R.string.action_remove
    }

private val MemberAction.question
    get() = when (this) {
        MemberAction.MAKE_ADMIN -> R.string.ask_make_admin
        MemberAction.MAKE_MEMBER -> R.string.ask_make_member
        MemberAction.REMOVE -> R.string.ask_remove
    }

private val MemberAction.explanation
    get() = when (this) {
        MemberAction.MAKE_ADMIN -> R.string.explain_make_admin
        MemberAction.MAKE_MEMBER -> R.string.explain_make_member
        MemberAction.REMOVE -> R.string.explain_remove
    }

@Composable
private fun Member.relationName(): String =
    stringResource((Relation.entries.find { it.code == relation } ?: Relation.OTHER).label)

@Composable
private fun Member.displayName(): String = name.ifEmpty { relationName() }

@Composable
private fun MemberRow(member: Member, canManage: Boolean, onAction: (MemberAction) -> Unit) {
    val displayName = member.displayName()
    val details = listOfNotNull(
        member.relationName().takeIf { member.name.isNotEmpty() },
        stringResource(if (member.admin) R.string.role_admin else R.string.role_member),
        stringResource(R.string.tag_you).takeIf { member.you },
    )

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        ListItem(
            leadingContent = { Initial(displayName) },
            headlineContent = { Text(displayName) },
            supportingContent = { Text(details.joinToString(" · ")) },
            trailingContent = if (canManage) {
                { MemberMenu(member, onAction) }
            } else {
                null
            },
        )
    }
}

@Composable
private fun Initial(name: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun MemberMenu(member: Member, onAction: (MemberAction) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val actions = listOf(
        if (member.admin) MemberAction.MAKE_MEMBER else MemberAction.MAKE_ADMIN,
        MemberAction.REMOVE,
    )
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                painterResource(R.drawable.ic_menu_dots),
                contentDescription = stringResource(R.string.action_member_options),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(stringResource(action.label)) },
                    onClick = {
                        open = false
                        onAction(action)
                    },
                )
            }
        }
    }
}
