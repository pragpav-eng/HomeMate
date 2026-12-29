package com.homemate.app.feature.family.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.homemate.app.R
import com.homemate.app.core.ui.AppScreen

/** The dashboard. It only shows things that really exist yet. */
@Composable
fun HomeScreen(
    familyName: String,
    onMembers: () -> Unit,
    viewModel: FamilyViewModel = hiltViewModel(),
) {
    AppScreen(familyName) {
        FamilyContent(viewModel) { members ->
            OutlinedCard(onClick = onMembers, modifier = Modifier.fillMaxWidth()) {
                ListItem(
                    leadingContent = {
                        Icon(
                            painterResource(R.drawable.ic_family),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    },
                    headlineContent = {
                        Text(
                            pluralStringResource(
                                R.plurals.member_count,
                                members.size,
                                members.size,
                            ),
                        )
                    },
                    supportingContent = { Text(stringResource(R.string.home_members_hint)) },
                    trailingContent = {
                        Icon(painterResource(R.drawable.ic_chevron), contentDescription = null)
                    },
                )
            }
            if (members.size == 1) {
                Text(
                    stringResource(R.string.family_only_you, familyName),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
