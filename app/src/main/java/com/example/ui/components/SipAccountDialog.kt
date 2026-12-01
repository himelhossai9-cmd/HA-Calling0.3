package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.local.SipAccountEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SipAccountDialog(
    existing: SipAccountEntity?,
    onSave: (
        id: Long,
        displayName: String,
        username: String,
        authId: String,
        password: String,
        domain: String,
        port: Int,
        transport: String,
        autoRegister: Boolean
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var displayName by remember(existing) { mutableStateOf(existing?.displayName.orEmpty()) }
    var username by remember(existing) { mutableStateOf(existing?.username.orEmpty()) }
    var authId by remember(existing) { mutableStateOf(existing?.authId.orEmpty()) }
    var password by remember(existing) { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var domain by remember(existing) { mutableStateOf(existing?.domain.orEmpty()) }
    var portText by remember(existing) { mutableStateOf((existing?.port ?: 5060).toString()) }
    var transport by remember(existing) { mutableStateOf(existing?.transport ?: "UDP") }
    var autoRegister by remember(existing) { mutableStateOf(existing?.autoRegister ?: true) }
    var validationError by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "SIP Account Login" else "Edit SIP Account",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Enter your SIP provider or PBX extension credentials to make & receive VoIP calls.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Account Label (e.g. Office Line)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sip_display_name_input")
            )

            OutlinedTextField(
                value = username,
                onValueChange = { username = it },
                label = { Text("SIP Username / Extension *") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sip_username_input")
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = {
                    Text(if (existing == null) "SIP Password *" else "SIP Password (leave blank to keep)")
                },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showPassword) "Hide password" else "Show password"
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sip_password_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = domain,
                    onValueChange = { domain = it },
                    label = { Text("SIP Domain / Host *") },
                    placeholder = { Text("sip.example.com") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(2f)
                        .testTag("sip_domain_input")
                )

                OutlinedTextField(
                    value = portText,
                    onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text("Port") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sip_port_input")
                )
            }

            OutlinedTextField(
                value = authId,
                onValueChange = { authId = it },
                label = { Text("Auth ID (optional, defaults to username)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Transport Protocol",
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("UDP", "TCP").forEach { proto ->
                        FilterChip(
                            selected = transport == proto,
                            onClick = { transport = proto },
                            label = { Text(proto) }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Auto-register on launch", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Keep SIP line online for incoming calls",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(checked = autoRegister, onCheckedChange = { autoRegister = it })
            }

            validationError?.let { errorMsg ->
                Text(
                    text = errorMsg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancel")
                }
                Button(
                    onClick = {
                        val u = username.trim()
                        val d = domain.trim()
                        val p = portText.toIntOrNull() ?: 5060
                        if (u.isEmpty() || d.isEmpty()) {
                            validationError = "Username and SIP Domain are required."
                            return@Button
                        }
                        if (existing == null && password.isEmpty()) {
                            validationError = "Please enter your SIP password."
                            return@Button
                        }
                        validationError = null
                        onSave(
                            existing?.id ?: 0L,
                            displayName,
                            u,
                            authId,
                            password,
                            d,
                            p,
                            transport,
                            autoRegister
                        )
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("sip_save_button")
                ) {
                    Text("Login & Register")
                }
            }
        }
    }
}
