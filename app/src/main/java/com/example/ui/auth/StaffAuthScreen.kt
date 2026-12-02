package com.example.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.model.Hospital
import com.example.domain.model.StaffSession
import com.example.domain.model.UserRole
import com.example.i18n.AppStrings
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.WarningBanner
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedSage
import com.example.ui.theme.RestrainedCoral
import com.example.ui.theme.SecondaryInk

@Composable
fun StaffAuthGateScreen(
    strings: AppStrings,
    hospital: Hospital?,
    requestedRole: UserRole,
    staffSession: StaffSession?,
    adminClaimRequired: Boolean,
    authBusy: Boolean,
    authError: String?,
    onRegisterClinic: (code: String, clinicName: String, branchPlace: String, contactNumber: String, username: String, fullName: String, password: String) -> Unit,
    onLogin: (username: String, password: String) -> Unit,
    onConfirmReset: (username: String, resetCode: String, newPassword: String, onDone: () -> Unit) -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    var username by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var invitationCode by remember { mutableStateOf("") }
    var clinicName by remember { mutableStateOf("") }
    var branchPlace by remember { mutableStateOf("") }
    var contactNumber by remember { mutableStateOf("") }
    var resetMode by remember { mutableStateOf(false) }
    var resetCode by remember { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 520.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (staffSession != null) {
                    ClinicSurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = RestrainedCoral)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${strings.signedInAsLabel}: ${staffSession.fullName} (${strings.roleText(staffSession.role)})",
                                style = MaterialTheme.typography.titleMedium,
                                color = DeepTeal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        WarningBanner(message = strings.accessRestrictedLabel, isError = true)
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onLogout,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("auth_logout_btn")
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.logoutBtn)
                        }
                    }
                } else if (adminClaimRequired) {
                    ClinicSurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = DeepTeal)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Register your clinic",
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepTeal
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Enter the one-time invitation code provided by the app owner. This creates your clinic and your first administrator account.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SecondaryInk
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = invitationCode,
                            onValueChange = { invitationCode = it.uppercase() },
                            label = { Text("Clinic invitation code") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("clinic_invitation_code_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = clinicName,
                            onValueChange = { clinicName = it },
                            label = { Text("Clinic / hospital name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("clinic_name_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = branchPlace,
                            onValueChange = { branchPlace = it },
                            label = { Text("Place / city") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("clinic_place_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = contactNumber,
                            onValueChange = { contactNumber = it },
                            label = { Text("Clinic mobile number") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("clinic_mobile_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text("Doctor / owner full name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("claim_fullname_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Create username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("claim_username_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Create password (minimum 8 characters)") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("claim_password_input")
                        )
                        if (authError != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            WarningBanner(message = authError, isError = true)
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = { onRegisterClinic(invitationCode, clinicName, branchPlace, contactNumber, username, fullName, password) },
                            enabled = !authBusy,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("clinic_register_submit_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                        ) {
                            if (authBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Register clinic and continue", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else {
                    ClinicSurfaceCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.VpnKey, contentDescription = null, tint = DeepTeal)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${strings.staffLoginTitle} — ${strings.roleText(requestedRole)}",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = DeepTeal
                                )
                                if (hospital != null) {
                                    Text(
                                        text = "${hospital.name} • ${hospital.branchPlace}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryInk
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text(strings.usernameLabel) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("login_username_input")
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (!resetMode) {
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(strings.passwordLabel) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("login_password_input")
                            )
                            if (authError != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                WarningBanner(message = authError, isError = true)
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = { onLogin(username, password) },
                                enabled = !authBusy,
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("login_submit_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                            ) {
                                if (authBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Text(strings.staffSignInBtn)
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = resetCode,
                                onValueChange = { resetCode = it },
                                label = { Text(strings.resetCodeLabel) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reset_code_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = newPassword,
                                onValueChange = { newPassword = it },
                                label = { Text(strings.newPasswordLabel) },
                                visualTransformation = PasswordVisualTransformation(),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("reset_new_password_input")
                            )
                            if (authError != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                WarningBanner(message = authError, isError = true)
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Button(
                                onClick = {
                                    onConfirmReset(username, resetCode, newPassword) {
                                        resetMode = false
                                        resetCode = ""
                                        newPassword = ""
                                    }
                                },
                                enabled = !authBusy,
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("reset_confirm_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                            ) {
                                Text(strings.confirmResetPasswordBtn)
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(
                            onClick = { resetMode = !resetMode },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(if (resetMode) strings.staffSignInBtn else strings.forgotResetPasswordBtn)
                        }
                    }
                }
            }
        }
    }
}
