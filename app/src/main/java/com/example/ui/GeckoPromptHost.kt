package com.example.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import java.util.Calendar
import java.util.Locale

sealed interface ActiveGeckoPrompt {
    data class Alert(
        val prompt: GeckoSession.PromptDelegate.AlertPrompt,
        val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) : ActiveGeckoPrompt

    data class Confirm(
        val prompt: GeckoSession.PromptDelegate.ButtonPrompt,
        val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) : ActiveGeckoPrompt

    data class TextInput(
        val prompt: GeckoSession.PromptDelegate.TextPrompt,
        val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) : ActiveGeckoPrompt

    data class Choice(
        val prompt: GeckoSession.PromptDelegate.ChoicePrompt,
        val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) : ActiveGeckoPrompt

    data class Auth(
        val prompt: GeckoSession.PromptDelegate.AuthPrompt,
        val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) : ActiveGeckoPrompt

    data class Popup(
        val prompt: GeckoSession.PromptDelegate.PopupPrompt,
        val result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
    ) : ActiveGeckoPrompt
}

private data class FlatChoiceItem(
    val choice: GeckoSession.PromptDelegate.ChoicePrompt.Choice,
    val groupLabel: String? = null
)

private fun flattenChoices(
    choices: Array<GeckoSession.PromptDelegate.ChoicePrompt.Choice>?,
    groupLabel: String? = null
): List<FlatChoiceItem> {
    if (choices == null) return emptyList()
    val out = mutableListOf<FlatChoiceItem>()
    for (item in choices) {
        if (item.separator) continue
        val nested = item.items
        if (nested != null && nested.isNotEmpty()) {
            out.addAll(flattenChoices(nested, item.label.takeIf { !it.isNullOrBlank() }))
        } else {
            out.add(FlatChoiceItem(choice = item, groupLabel = groupLabel))
        }
    }
    return out
}

fun GeckoResult<GeckoSession.PromptDelegate.PromptResponse>.completeSafe(
    response: GeckoSession.PromptDelegate.PromptResponse
) {
    runCatching { complete(response) }
}

fun launchGeckoDateTimePicker(
    context: android.content.Context,
    prompt: GeckoSession.PromptDelegate.DateTimePrompt,
    result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>
) {
    val cal = Calendar.getInstance()
    when (prompt.type) {
        GeckoSession.PromptDelegate.DateTimePrompt.Type.TIME -> {
            val defaultParts = prompt.defaultValue.orEmpty().split(":")
            val hour = defaultParts.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.HOUR_OF_DAY)
            val minute = defaultParts.getOrNull(1)?.toIntOrNull() ?: cal.get(Calendar.MINUTE)
            val dialog = TimePickerDialog(
                context,
                { _, h, m ->
                    val formatted = String.format(Locale.US, "%02d:%02d", h, m)
                    result.completeSafe(prompt.confirm(formatted))
                },
                hour,
                minute,
                false
            )
            dialog.setOnCancelListener { result.completeSafe(prompt.dismiss()) }
            dialog.show()
        }
        else -> {
            val datePart = prompt.defaultValue.orEmpty().substringBefore("T")
            val parts = datePart.split("-")
            val year = parts.getOrNull(0)?.toIntOrNull() ?: cal.get(Calendar.YEAR)
            val month = (parts.getOrNull(1)?.toIntOrNull()?.minus(1)) ?: cal.get(Calendar.MONTH)
            val day = parts.getOrNull(2)?.toIntOrNull() ?: cal.get(Calendar.DAY_OF_MONTH)
            val dialog = DatePickerDialog(
                context,
                { _, y, m, d ->
                    val formatted = when (prompt.type) {
                        GeckoSession.PromptDelegate.DateTimePrompt.Type.MONTH ->
                            String.format(Locale.US, "%04d-%02d", y, m + 1)
                        GeckoSession.PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL ->
                            String.format(Locale.US, "%04d-%02d-%02dT12:00", y, m + 1, d)
                        else ->
                            String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d)
                    }
                    result.completeSafe(prompt.confirm(formatted))
                },
                year,
                month,
                day
            )
            dialog.setOnCancelListener { result.completeSafe(prompt.dismiss()) }
            dialog.show()
        }
    }
}

@Composable
fun GeckoPromptHost(
    activePrompt: ActiveGeckoPrompt?,
    onDismissed: () -> Unit
) {
    if (activePrompt == null) return
    val context = LocalContext.current

    when (activePrompt) {
        is ActiveGeckoPrompt.Alert -> {
            AlertDialog(
                onDismissRequest = {
                    activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                    onDismissed()
                },
                title = { Text(activePrompt.prompt.title?.takeIf { it.isNotBlank() } ?: "Firefox") },
                text = { Text(activePrompt.prompt.message.orEmpty()) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                            onDismissed()
                        }
                    ) { Text("OK") }
                }
            )
        }

        is ActiveGeckoPrompt.Confirm -> {
            AlertDialog(
                onDismissRequest = {
                    activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                    onDismissed()
                },
                title = { Text(activePrompt.prompt.title?.takeIf { it.isNotBlank() } ?: "Confirm") },
                text = { Text(activePrompt.prompt.message.orEmpty()) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            activePrompt.result.completeSafe(
                                activePrompt.prompt.confirm(
                                    GeckoSession.PromptDelegate.ButtonPrompt.Type.POSITIVE
                                )
                            )
                            onDismissed()
                        }
                    ) { Text("OK") }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            activePrompt.result.completeSafe(
                                activePrompt.prompt.confirm(
                                    GeckoSession.PromptDelegate.ButtonPrompt.Type.NEGATIVE
                                )
                            )
                            onDismissed()
                        }
                    ) { Text("Cancel") }
                }
            )
        }

        is ActiveGeckoPrompt.TextInput -> {
            var inputText by remember(activePrompt) {
                mutableStateOf(activePrompt.prompt.defaultValue.orEmpty())
            }
            AlertDialog(
                onDismissRequest = {
                    activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                    onDismissed()
                },
                title = { Text(activePrompt.prompt.title?.takeIf { it.isNotBlank() } ?: "Prompt") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val msg = activePrompt.prompt.message.orEmpty()
                        if (msg.isNotBlank()) Text(msg)
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = { inputText = it },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            activePrompt.result.completeSafe(activePrompt.prompt.confirm(inputText))
                            onDismissed()
                        }
                    ) { Text("OK") }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                            onDismissed()
                        }
                    ) { Text("Cancel") }
                }
            )
        }

        is ActiveGeckoPrompt.Choice -> {
            val isMultiple = activePrompt.prompt.type ==
                GeckoSession.PromptDelegate.ChoicePrompt.Type.MULTIPLE
            val flatItems = remember(activePrompt) { flattenChoices(activePrompt.prompt.choices) }
            var selectedIds by remember(activePrompt) {
                mutableStateOf(
                    flatItems.filter { it.choice.selected }.map { it.choice.id }.toSet()
                )
            }

            AlertDialog(
                onDismissRequest = {
                    activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                    onDismissed()
                },
                title = {
                    Text(
                        activePrompt.prompt.title?.takeIf { it.isNotBlank() }
                            ?: activePrompt.prompt.message?.takeIf { it.isNotBlank() }
                            ?: "Select Option"
                    )
                },
                text = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        var lastGroup: String? = null
                        flatItems.forEachIndexed { idx, flat ->
                            val c = flat.choice
                            if (flat.groupLabel != null && flat.groupLabel != lastGroup) {
                                lastGroup = flat.groupLabel
                                Text(
                                    text = flat.groupLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp, start = 4.dp)
                                )
                            }
                            val isChecked = c.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable(enabled = !c.disabled) {
                                        if (isMultiple) {
                                            selectedIds = if (isChecked) selectedIds - c.id else selectedIds + c.id
                                        } else {
                                            activePrompt.result.completeSafe(activePrompt.prompt.confirm(c))
                                            onDismissed()
                                        }
                                    }
                                    .padding(horizontal = 4.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isMultiple) {
                                    Checkbox(
                                        checked = isChecked,
                                        enabled = !c.disabled,
                                        onCheckedChange = {
                                            selectedIds = if (isChecked) selectedIds - c.id else selectedIds + c.id
                                        }
                                    )
                                } else {
                                    RadioButton(
                                        selected = isChecked,
                                        enabled = !c.disabled,
                                        onClick = {
                                            activePrompt.result.completeSafe(activePrompt.prompt.confirm(c))
                                            onDismissed()
                                        }
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = c.label.orEmpty(),
                                    fontSize = 14.sp,
                                    color = if (c.disabled) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f)
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            if (idx < flatItems.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
                            }
                        }
                    }
                },
                confirmButton = {
                    if (isMultiple) {
                        TextButton(
                            onClick = {
                                val chosen = flatItems
                                    .map { it.choice }
                                    .filter { it.id in selectedIds }
                                    .toTypedArray()
                                activePrompt.result.completeSafe(activePrompt.prompt.confirm(chosen))
                                onDismissed()
                            }
                        ) { Text("OK") }
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                            onDismissed()
                        }
                    ) { Text("Cancel") }
                }
            )
        }

        is ActiveGeckoPrompt.Auth -> {
            var username by remember(activePrompt) {
                mutableStateOf(activePrompt.prompt.authOptions.username.orEmpty())
            }
            var password by remember(activePrompt) { mutableStateOf("") }
            val onlyPassword = (activePrompt.prompt.authOptions.flags and
                GeckoSession.PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD) != 0

            AlertDialog(
                onDismissRequest = {
                    activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                    onDismissed()
                },
                title = { Text(activePrompt.prompt.title?.takeIf { it.isNotBlank() } ?: "Sign In Required") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val msg = activePrompt.prompt.message.orEmpty()
                        if (msg.isNotBlank()) Text(msg)
                        if (!onlyPassword) {
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = { Text("Username") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val response = if (onlyPassword) {
                                activePrompt.prompt.confirm(password)
                            } else {
                                activePrompt.prompt.confirm(username, password)
                            }
                            activePrompt.result.completeSafe(response)
                            onDismissed()
                        }
                    ) { Text("Sign In") }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                            onDismissed()
                        }
                    ) { Text("Cancel") }
                }
            )
        }

        is ActiveGeckoPrompt.Popup -> {
            AlertDialog(
                onDismissRequest = {
                    activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                    onDismissed()
                },
                title = { Text("Open Popup?") },
                text = {
                    Text(
                        activePrompt.prompt.targetUri?.takeIf { it.isNotBlank() }
                            ?: "This site wants to open a popup window."
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            activePrompt.result.completeSafe(
                                activePrompt.prompt.confirm(org.mozilla.geckoview.AllowOrDeny.ALLOW)
                            )
                            onDismissed()
                        }
                    ) { Text("Allow") }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            activePrompt.result.completeSafe(activePrompt.prompt.dismiss())
                            onDismissed()
                        }
                    ) { Text("Block") }
                }
            )
        }
    }
}

fun confirmGeckoFiles(
    context: android.content.Context,
    prompt: GeckoSession.PromptDelegate.FilePrompt,
    result: GeckoResult<GeckoSession.PromptDelegate.PromptResponse>,
    uris: List<Uri>
) {
    if (uris.isEmpty()) {
        result.completeSafe(prompt.dismiss())
        return
    }
    runCatching {
        if (uris.size == 1 && prompt.type == GeckoSession.PromptDelegate.FilePrompt.Type.SINGLE) {
            result.completeSafe(prompt.confirm(context, uris.first()))
        } else {
            result.completeSafe(prompt.confirm(context, uris.toTypedArray()))
        }
    }.onFailure {
        result.completeSafe(prompt.dismiss())
    }
}
