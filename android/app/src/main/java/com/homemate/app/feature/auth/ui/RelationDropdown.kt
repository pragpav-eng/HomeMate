package com.homemate.app.feature.auth.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import com.homemate.app.R

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RelationDropdown(selected: Relation?, onSelect: (Relation) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current

    ExposedDropdownMenuBox(
        expanded = open,
        onExpandedChange = {
            focus.clearFocus() // close the keyboard so the whole list shows
            open = it
        },
    ) {
        OutlinedTextField(
            value = selected?.let { stringResource(it.label) }.orEmpty(),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.label_relation)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Relation.entries.forEach { relation ->
                DropdownMenuItem(
                    text = { Text(stringResource(relation.label)) },
                    onClick = {
                        onSelect(relation)
                        open = false
                    },
                )
            }
        }
    }
}
