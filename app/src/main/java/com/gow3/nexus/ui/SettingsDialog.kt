package com.gow3.nexus.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.gow3.nexus.R
import com.gow3.nexus.data.LaunchParam
import com.gow3.nexus.data.LaunchParams
import com.gow3.nexus.data.ParamGroup
import com.gow3.nexus.ui.components.EmberDivider
import com.gow3.nexus.ui.theme.Bronze
import com.gow3.nexus.ui.theme.Gold

/**
 * Settings sheet. Every row is generated from [LaunchParams], so a new runtime
 * option only has to be declared in the data layer to appear here.
 *
 * The picker deliberately avoids `ExposedDropdownMenuBox` and the disabled-color
 * overloads: a read-only field plus a transparent click target behaves the same,
 * needs no experimental opt-in, and cannot break as Material 3 evolves.
 */
@Composable
internal fun SettingsDialog(
    values: Map<String, String>,
    onDismiss: () -> Unit,
    onSave: (Map<String, String>) -> Unit,
    onReset: () -> Unit,
) {
    // A fresh draft each time the dialog opens, so Cancel really cancels.
    var draft by remember(values) { mutableStateOf(LinkedHashMap(values)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LaunchParams.grouped().forEach { (group, params) ->
                    GroupHeader(group)
                    params.forEach { param ->
                        ParamRow(
                            param = param,
                            value = draft[param.key] ?: param.defaultValue,
                            onChange = { draft[param.key] = it },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(LaunchParams.resolve(draft)) }) {
                Text(stringResource(R.string.settings_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onReset) {
                    Text(stringResource(R.string.settings_reset))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        },
        shape = RoundedCornerShape(6.dp),
        containerColor = MaterialTheme.colorScheme.surface,
    )
}

@Composable
private fun GroupHeader(group: ParamGroup) {
    Column(Modifier.padding(top = 6.dp)) {
        Text(
            text = stringResource(group.labelRes),
            style = MaterialTheme.typography.labelLarge,
            color = Gold,
        )
        EmberDivider(Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun ParamRow(
    param: LaunchParam,
    value: String,
    onChange: (String) -> Unit,
) {
    val description = stringResource(param.descriptionRes)

    if (param.isFreeForm) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(stringResource(param.labelRes)) },
            supportingText = {
                Text(description, style = MaterialTheme.typography.labelSmall)
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        return
    }

    var expanded by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(param.labelRes)) },
            supportingText = {
                Text(description, style = MaterialTheme.typography.labelSmall)
            },
            trailingIcon = {
                Icon(
                    imageVector = Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = Gold,
                )
            },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Gold,
                unfocusedBorderColor = Bronze.copy(alpha = 0.6f),
                unfocusedLabelColor = Bronze,
            ),
            modifier = Modifier.fillMaxWidth(),
        )

        // Transparent hit target: the read-only field still accepts focus, so this
        // overlay is what opens the menu.
        Box(
            Modifier
                .matchParentSize()
                .clickable { expanded = true },
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            param.options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = option,
                            color = if (option == value) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    },
                    onClick = {
                        onChange(option)
                        expanded = false
                    },
                )
            }
        }
    }
}
