package com.example.ui.admin

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.DriveConnectInfo
import com.example.domain.model.AppLanguage
import com.example.domain.model.CloudUsageMetrics
import com.example.domain.model.Doctor
import com.example.domain.model.Hospital
import com.example.domain.model.PendingDriveUpload
import com.example.domain.model.SavedRegisterRecord
import com.example.domain.model.StaffMember
import com.example.domain.model.UserRole
import com.example.i18n.AppStrings
import com.example.pdf.DailyRegisterPdfGenerator
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.QrCodeCard
import com.example.ui.components.WarningBanner
import com.example.ui.theme.AmberTint
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedSage
import com.example.ui.theme.SageTint
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TealTint
import com.example.ui.theme.WarmIvory
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminScreen(
    strings: AppStrings,
    currentLanguage: AppLanguage,
    hospital: Hospital?,
    doctor: Doctor?,
    staffMembers: List<StaffMember>,
    savedRegisters: List<SavedRegisterRecord>,
    signedInStaffName: String = "",
    usageMetrics: CloudUsageMetrics = CloudUsageMetrics(),
    pendingDriveUploads: List<PendingDriveUpload> = emptyList(),
    issuedResetCode: String? = null,
    driveConnectInfo: DriveConnectInfo? = null,
    onLogout: () -> Unit = {},
    onUpdateHospital: (Hospital) -> Unit,
    onUpdateDoctor: (Doctor) -> Unit,
    onToggleStaffPermission: (String, Boolean?, Boolean?, Boolean?) -> Unit,
    onCreateStaffAccount: (
        username: String,
        fullName: String,
        role: UserRole,
        password: String,
        canUpdateDoctorStatus: Boolean,
        canVerifyUpi: Boolean,
        canCloseRegister: Boolean,
        onResult: (Result<StaffMember>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onRequestPasswordReset: (String) -> Unit = {},
    onConnectGoogleDrive: ((DriveConnectInfo) -> Unit) -> Unit = {},
    onDisconnectDrive: () -> Unit = {},
    onRetryDriveBackups: () -> Unit = {},
    onRefreshUsage: () -> Unit = {},
    onOpenLanguagePicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (hospital == null || doctor == null) return
    val context = LocalContext.current

    var hospName by remember(hospital.id) { mutableStateOf(hospital.name) }
    var branchPlace by remember(hospital.id) { mutableStateOf(hospital.branchPlace) }
    var address by remember(hospital.id) { mutableStateOf(hospital.address) }
    var contactPhone by remember(hospital.id) { mutableStateOf(hospital.contactNumber) }
    var feeText by remember(hospital.id) { mutableStateOf(hospital.consultationFee.toString()) }
    var tokenText by remember(hospital.id) { mutableStateOf(hospital.defaultTokenAdvance.toString()) }
    var retentionText by remember(hospital.id) { mutableStateOf(hospital.retentionPolicyDays.toString()) }
    var upiId by remember(hospital.id) { mutableStateOf(hospital.upiId) }
    var upiRecipient by remember(hospital.id) { mutableStateOf(hospital.upiRecipientName) }
    var qrPayload by remember(hospital.id) { mutableStateOf(hospital.upiQrPayload) }

    var docName by remember(doctor.id) { mutableStateOf(doctor.name) }
    var docSpec by remember(doctor.id) { mutableStateOf(doctor.speciality) }
    var savedBanner by remember { mutableStateOf(false) }

    // Create Staff Account form
    var newStaffUser by remember { mutableStateOf("") }
    var newStaffName by remember { mutableStateOf("") }
    var newStaffPass by remember { mutableStateOf("") }
    var newStaffRole by remember { mutableStateOf(UserRole.RECEPTIONIST) }
    var newStaffStatusPerm by remember { mutableStateOf(true) }
    var newStaffUpiPerm by remember { mutableStateOf(true) }
    var newStaffClosePerm by remember { mutableStateOf(false) }
    var staffCreateFeedback by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 880.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(strings.adminTitle, style = MaterialTheme.typography.headlineSmall, color = DeepTeal)
                        if (signedInStaffName.isNotBlank()) {
                            Text("${strings.signedInAsLabel}: $signedInStaffName", style = MaterialTheme.typography.labelSmall, color = SecondaryInk)
                        }
                    }
                    OutlinedButton(
                        onClick = onLogout,
                        modifier = Modifier.height(42.dp).testTag("admin_logout_btn")
                    ) {
                        Icon(Icons.Filled.Logout, contentDescription = strings.logoutBtn, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.logoutBtn)
                    }
                }

                if (savedBanner) {
                    Surface(color = SageTint, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = "${strings.saveLabel} ✓",
                            color = MutedSage,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                // Hospital & Branch Details
                ClinicSurfaceCard {
                    Text(strings.hospitalDetailsSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(value = hospName, onValueChange = { hospName = it; savedBanner = false }, label = { Text(strings.hospitalNameField) }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = branchPlace, onValueChange = { branchPlace = it; savedBanner = false }, label = { Text(strings.branchPlaceField) }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = address, onValueChange = { address = it; savedBanner = false }, label = { Text(strings.addressField) }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = contactPhone, onValueChange = { contactPhone = it; savedBanner = false }, label = { Text(strings.contactPhoneField) }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = retentionText,
                        onValueChange = { if (it.all(Char::isDigit)) { retentionText = it; savedBanner = false } },
                        label = { Text(strings.retentionPolicyDaysField) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth().testTag("admin_retention_input")
                    )
                }

                // Doctor Profile & Consultation Fee + UPI Config
                ClinicSurfaceCard {
                    Text(strings.doctorProfileSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(value = docName, onValueChange = { docName = it; savedBanner = false }, label = { Text(strings.doctorNameField) }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = docSpec, onValueChange = { docSpec = it; savedBanner = false }, label = { Text(strings.specialityField) }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = feeText,
                        onValueChange = { if (it.all(Char::isDigit)) { feeText = it; savedBanner = false } },
                        label = { Text(strings.feeField) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_consultation_fee_input")
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tokenText,
                        onValueChange = { if (it.all(Char::isDigit)) { tokenText = it; savedBanner = false } },
                        label = { Text(strings.tokenAdvanceField) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_token_advance_input")
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(strings.upiConfigSection, style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(value = upiId, onValueChange = { upiId = it; savedBanner = false }, label = { Text(strings.upiIdField) }, modifier = Modifier.fillMaxWidth())
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = upiRecipient,
                        onValueChange = { upiRecipient = it; savedBanner = false },
                        label = { Text(strings.upiRecipientField) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("UPI QR code data (paste the UPI payment link or QR payload)", style = MaterialTheme.typography.labelMedium, color = SecondaryInk)
                    OutlinedTextField(
                        value = qrPayload,
                        onValueChange = { qrPayload = it; savedBanner = false },
                        placeholder = { Text("upi://pay?pa=yourid@bank&pn=Clinic") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth().testTag("admin_upi_qr_payload_input")
                    )
                    Text(
                        "You can replace or clear this value later. Staff must verify every payment in the clinic bank account.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryInk
                    )
                    if (qrPayload.isNotBlank()) {
                        QrCodeCard(
                            payload = qrPayload,
                            caption = "Clinic UPI payment QR preview",
                            modifier = Modifier.fillMaxWidth(),
                            qrSizeDp = 160
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            onUpdateHospital(
                                hospital.copy(
                                    name = hospName.trim().ifBlank { hospital.name },
                                    branchPlace = branchPlace.trim().ifBlank { hospital.branchPlace },
                                    address = address.trim().ifBlank { hospital.address },
                                    contactNumber = contactPhone.trim().ifBlank { hospital.contactNumber },
                                    consultationFee = feeText.toIntOrNull() ?: hospital.consultationFee,
                                    defaultTokenAdvance = tokenText.toIntOrNull() ?: hospital.defaultTokenAdvance,
                                    upiId = upiId.trim(),
                                    upiRecipientName = upiRecipient.trim(),
                                    upiQrPayload = qrPayload.trim(),
                                    retentionPolicyDays = (retentionText.toIntOrNull() ?: hospital.retentionPolicyDays).coerceAtLeast(30)
                                )
                            )
                            onUpdateDoctor(
                                doctor.copy(
                                    name = docName.trim().ifBlank { doctor.name },
                                    speciality = docSpec.trim().ifBlank { doctor.speciality }
                                )
                            )
                            savedBanner = true
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_save_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.saveLabel)
                    }
                }

                // Create Staff Account & Receptionist Permissions + Password Reset
                ClinicSurfaceCard {
                    Text(strings.createStaffSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(UserRole.DOCTOR, UserRole.RECEPTIONIST, UserRole.ADMIN).forEach { r ->
                            FilterChip(
                                selected = newStaffRole == r,
                                onClick = { newStaffRole = r },
                                label = { Text(strings.roleText(r)) }
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newStaffName,
                        onValueChange = { newStaffName = it; staffCreateFeedback = null },
                        label = { Text(strings.fullNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_new_staff_name")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newStaffUser,
                        onValueChange = { newStaffUser = it; staffCreateFeedback = null },
                        label = { Text(strings.usernameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_new_staff_user")
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = newStaffPass,
                        onValueChange = { newStaffPass = it; staffCreateFeedback = null },
                        label = { Text(strings.passwordLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("admin_new_staff_pass")
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = newStaffStatusPerm, onCheckedChange = { newStaffStatusPerm = it })
                        Text(strings.chamberStatusTitle, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = newStaffUpiPerm, onCheckedChange = { newStaffUpiPerm = it })
                        Text(strings.verifyUpiBtn, style = MaterialTheme.typography.bodySmall)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = newStaffClosePerm, onCheckedChange = { newStaffClosePerm = it })
                        Text(strings.closeTodayRegisterBtn, style = MaterialTheme.typography.bodySmall)
                    }
                    if (staffCreateFeedback != null) {
                        Text(staffCreateFeedback!!, style = MaterialTheme.typography.bodySmall, color = MutedSage, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    Button(
                        onClick = {
                            onCreateStaffAccount(
                                newStaffUser,
                                newStaffName,
                                newStaffRole,
                                newStaffPass,
                                newStaffStatusPerm,
                                newStaffUpiPerm,
                                newStaffClosePerm
                            ) { res ->
                                res.onSuccess { created ->
                                    staffCreateFeedback = "${created.name} (${created.username}) ✓"
                                    newStaffUser = ""
                                    newStaffName = ""
                                    newStaffPass = ""
                                }.onFailure { err ->
                                    staffCreateFeedback = err.message
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("admin_create_staff_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                    ) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.createStaffBtn)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = SubtleDivider)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(strings.staffPermissionsSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    if (issuedResetCode != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Surface(color = AmberTint, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "${strings.resetCodeLabel}: $issuedResetCode",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepTeal,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    staffMembers.forEach { staff ->
                        Surface(
                            color = WarmIvory,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("${staff.name} (${strings.roleText(staff.role)})", fontWeight = FontWeight.SemiBold, color = DeepTeal)
                                    if (staff.username.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = { onRequestPasswordReset(staff.username) },
                                            modifier = Modifier.height(34.dp)
                                        ) {
                                            Text(strings.generateResetCodeBtn, style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = staff.canUpdateDoctorStatus,
                                        onCheckedChange = { onToggleStaffPermission(staff.id, it, null, null) }
                                    )
                                    Text(strings.chamberStatusTitle, style = MaterialTheme.typography.bodySmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = staff.canVerifyUpi,
                                        onCheckedChange = { onToggleStaffPermission(staff.id, null, it, null) }
                                    )
                                    Text(strings.verifyUpiBtn, style = MaterialTheme.typography.bodySmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = staff.canCloseRegister,
                                        onCheckedChange = { onToggleStaffPermission(staff.id, null, null, it) }
                                    )
                                    Text(strings.closeTodayRegisterBtn, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                // Hospital QR & Booking Link + Language + Google Drive OAuth
                ClinicSurfaceCard {
                    Text(strings.hospitalQrLinkSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        QrCodeCard(
                            payload = hospital.qrPayload,
                            caption = hospital.bookingLink,
                            qrSizeDp = 160
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            DailyRegisterPdfGenerator.sharePlainText(
                                context,
                                "${hospital.name}\n${hospital.bookingLink}",
                                strings.shareHospitalLinkBtn
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.shareHospitalLinkBtn)
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = SubtleDivider)
                    Spacer(modifier = Modifier.height(12.dp))

                    // Per-Hospital Google Drive Backup Settings (OAuth drive.file)
                    Text(strings.googleDriveSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (hospital.googleDriveConnected) Icons.Filled.CloudDone else Icons.Filled.CloudOff,
                            contentDescription = null,
                            tint = if (hospital.googleDriveConnected) MutedSage else SecondaryInk
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hospital.googleDriveConnected) {
                                "${strings.driveReadyMessage} (${hospital.googleDriveAccount})"
                            } else {
                                strings.driveNotConfiguredMessage
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkCharcoal
                        )
                    }
                    if (driveConnectInfo != null && !driveConnectInfo.configured) {
                        Spacer(modifier = Modifier.height(8.dp))
                        WarningBanner(
                            message = "${strings.awaitingOAuthNotice} (${driveConnectInfo.awaitingCredentials.joinToString(", ")})",
                            isError = false
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                if (hospital.googleDriveConnected) {
                                    onDisconnectDrive()
                                } else {
                                    onConnectGoogleDrive { info ->
                                        if (info.configured && !info.authUrl.isNullOrBlank()) {
                                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(info.authUrl))
                                            context.startActivity(intent)
                                        }
                                    }
                                }
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("admin_drive_oauth_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                        ) {
                            Text(if (hospital.googleDriveConnected) strings.disconnectDriveBtn else strings.connectDriveBtn)
                        }
                        if (pendingDriveUploads.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onRetryDriveBackups,
                                modifier = Modifier.height(48.dp).testTag("admin_retry_drive_btn")
                            ) {
                                Text("${strings.retryDriveBackupBtn} (${pendingDriveUploads.size})")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = SubtleDivider)
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                            Text(currentLanguage.nativeName, style = MaterialTheme.typography.bodyMedium, color = SecondaryInk)
                        }
                        OutlinedButton(onClick = onOpenLanguagePicker, modifier = Modifier.height(44.dp)) {
                            Icon(Icons.Filled.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.languageLabel)
                        }
                    }
                }

                // Usage & Soft-Capacity Monitor
                ClinicSurfaceCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Storage, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(strings.usageMonitorSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                        }
                        OutlinedButton(onClick = onRefreshUsage, modifier = Modifier.height(36.dp)) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(strings.softCapacityNote, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(color = TealTint, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${strings.totalBookingsLabel}: ${usageMetrics.appointmentsCount}", style = MaterialTheme.typography.bodySmall)
                            Text("${strings.waitingCountLabel}: ${usageMetrics.activeQueueCount}", style = MaterialTheme.typography.bodySmall)
                            Text("${strings.staffAuditLogTitle}: ${usageMetrics.auditLogsCount}", style = MaterialTheme.typography.bodySmall)
                            Text("${strings.savedRegistersSection}: ${usageMetrics.savedRegistersCount}", style = MaterialTheme.typography.bodySmall)
                            Text("${strings.pendingDriveBackupsLabel}: ${pendingDriveUploads.size}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }

                // Saved Daily Register PDFs Archive (never deleted on daily reset!)
                ClinicSurfaceCard {
                    Text(strings.savedRegistersSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    Spacer(modifier = Modifier.height(8.dp))
                    if (savedRegisters.isEmpty()) {
                        Text(strings.noSavedRegistersYet, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                    } else {
                        savedRegisters.forEach { rec ->
                            val file = File(rec.filePath)
                            Surface(
                                color = WarmIvory,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("${rec.dateIso} • ${rec.doctorName}", fontWeight = FontWeight.SemiBold, color = DeepTeal)
                                    Text(
                                        "${strings.pdfClosingTimeLabel}: ${rec.closingTimeDisplay} • ${strings.totalCollectionLabel}: ₹${rec.summary.totalCollection} • ${rec.driveBackupStatus.name}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = SecondaryInk
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                if (file.exists()) {
                                                    DailyRegisterPdfGenerator.printPdfFile(context, file, file.name, landscape = true)
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(40.dp)
                                        ) {
                                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.openPrintPdfBtn)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (file.exists()) {
                                                    DailyRegisterPdfGenerator.sharePdfFile(context, file, file.name)
                                                }
                                            },
                                            modifier = Modifier.weight(1f).height(40.dp)
                                        ) {
                                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(strings.sharePdfBtn)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
