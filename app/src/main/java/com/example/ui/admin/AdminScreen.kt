package com.example.ui.admin

import android.content.Intent
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
    onBack: (() -> Unit)? = null,
    onLogout: () -> Unit = {},
    onSaveHospital: (Hospital, (Result<Unit>) -> Unit) -> Unit,
    onUpdateDoctor: (Doctor) -> Unit,
    onToggleStaffPermission: (String, Boolean?, Boolean?, Boolean?) -> Unit,
    onGrantFullAuthority: (String, Boolean) -> Unit = { staffId, granted ->
        onToggleStaffPermission(staffId, granted, granted, granted)
    },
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
    val patientBookingLink = "https://doctor-appointments-pwa-bd4.pages.dev/?hospital=${Uri.encode(hospital.id)}"
    var upiQrPayload by remember(hospital.id) { mutableStateOf(hospital.upiQrPayload) }
    var qrUploadMessage by remember(hospital.id) { mutableStateOf("") }
    // Keep this clinic payment QR upload screen in the current live-connected APK build.
    var savedBanner by remember { mutableStateOf(false) }
    var isSavingSettings by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf("") }
    val upiQrPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            try {
                val source = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                    ?: throw IllegalArgumentException("Unable to read selected image")
                val scale = minOf(1f, 640f / maxOf(source.width, source.height).toFloat())
                val resized = if (scale < 1f) Bitmap.createScaledBitmap(
                    source, (source.width * scale).toInt().coerceAtLeast(1),
                    (source.height * scale).toInt().coerceAtLeast(1), true
                ) else source
                val bytes = ByteArrayOutputStream()
                resized.compress(Bitmap.CompressFormat.PNG, 100, bytes)
                val encoded = Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
                if (encoded.length > 280_000) {
                    qrUploadMessage = "Image is too large. Please choose a smaller QR image."
                } else {
                    upiQrPayload = "data:image/png;base64,$encoded"
                    qrUploadMessage = "Payment QR selected. Tap Save Settings to publish it."
                    savedBanner = false
                }
                if (resized !== source) resized.recycle()
                source.recycle()
            } catch (_: Exception) {
                qrUploadMessage = "Could not read this image. Please choose another QR image."
            }
        }
    }

    var hospName by remember(hospital.id) { mutableStateOf(hospital.name) }
    var branchPlace by remember(hospital.id) { mutableStateOf(hospital.branchPlace) }
    var address by remember(hospital.id) { mutableStateOf(hospital.address) }
    var contactPhone by remember(hospital.id) { mutableStateOf(hospital.contactNumber) }
    var feeText by remember(hospital.id) { mutableStateOf(hospital.consultationFee.toString()) }
    var tokenText by remember(hospital.id) { mutableStateOf(hospital.defaultTokenAdvance.toString()) }
    var minimumBookingText by remember(hospital.id) { mutableStateOf(hospital.minimumBookingPayment.toString()) }
    var retentionText by remember(hospital.id) { mutableStateOf(hospital.retentionPolicyDays.toString()) }
    var upiId by remember(hospital.id) { mutableStateOf(hospital.upiId) }
    var upiRecipient by remember(hospital.id) { mutableStateOf(hospital.upiRecipientName) }

    var docName by remember(doctor.id) { mutableStateOf(doctor.name) }
    var docSpec by remember(doctor.id) { mutableStateOf(doctor.speciality) }
    var docSpecEdited by remember(doctor.id) { mutableStateOf(false) }
    LaunchedEffect(docSpec, docSpecEdited, doctor.id) {
        if (docSpecEdited) {
            delay(650)
            onUpdateDoctor(doctor.copy(speciality = docSpec.trim()))
            docSpecEdited = false
        }
    }

    // Create Staff Account form
    var newStaffUser by remember { mutableStateOf("") }
    var newStaffName by remember { mutableStateOf("") }
    var newStaffPass by remember { mutableStateOf("") }
    var newStaffRole by remember { mutableStateOf(UserRole.RECEPTIONIST) }
    var newStaffStatusPerm by remember { mutableStateOf(true) }
    var newStaffUpiPerm by remember { mutableStateOf(true) }
    var newStaffClosePerm by remember { mutableStateOf(false) }
    var staffCreateFeedback by remember { mutableStateOf<String?>(null) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompactPhone = maxWidth < 400.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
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
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (onBack != null) {
                                IconButton(
                                    onClick = onBack,
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .testTag("admin_back_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = strings.backLabel,
                                        tint = DeepTeal
                                    )
                                }
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.clinicSettingsBtn, style = MaterialTheme.typography.headlineSmall, color = DeepTeal)
                                if (signedInStaffName.isNotBlank()) {
                                    Text("${strings.signedInAsLabel}: $signedInStaffName", style = MaterialTheme.typography.labelSmall, color = SecondaryInk)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = onLogout,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("admin_logout_btn")
                        ) {
                            Icon(Icons.Filled.Logout, contentDescription = strings.logoutBtn, modifier = Modifier.size(16.dp))
                            if (!isCompactPhone) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.logoutBtn)
                            }
                        }
                    }

                    if (savedBanner) {
                        Surface(color = SageTint, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = "Hospital settings saved and verified on the server ✓",
                                color = MutedSage,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    if (saveError.isNotBlank()) {
                        Text(saveError, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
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
                        OutlinedTextField(
                            value = docSpec,
                            onValueChange = { docSpec = it; docSpecEdited = true; savedBanner = false },
                            label = { Text(strings.specialityField) },
                            supportingText = { Text("Automatically saves after you finish typing.") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = feeText,
                                onValueChange = { if (it.all(Char::isDigit)) { feeText = it; savedBanner = false } },
                                label = { Text(strings.feeField) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = tokenText,
                                onValueChange = { if (it.all(Char::isDigit)) { tokenText = it; savedBanner = false } },
                                label = { Text(strings.tokenAdvanceField) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = minimumBookingText,
                            onValueChange = { if (it.all(Char::isDigit)) { minimumBookingText = it; savedBanner = false } },
                            label = { Text("Minimum booking payment (₹)") },
                            supportingText = { Text("Patients must enter at least this amount to book online.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(strings.upiConfigSection, style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(value = upiId, onValueChange = { upiId = it; savedBanner = false }, label = { Text(strings.upiIdField) }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(value = upiRecipient, onValueChange = { upiRecipient = it; savedBanner = false }, label = { Text(strings.upiRecipientField) }, modifier = Modifier.fillMaxWidth())
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Payment QR Code", style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                        Text(
                            if (upiQrPayload.isBlank()) "No payment QR uploaded yet." else "A payment QR is saved for patients.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryInk
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { upiQrPicker.launch("image/*") }) {
                                Text(if (upiQrPayload.isBlank()) "Upload Payment QR" else "Replace Payment QR")
                            }
                            if (upiQrPayload.isNotBlank()) {
                                OutlinedButton(onClick = {
                                    upiQrPayload = ""
                                    qrUploadMessage = "Payment QR will be removed when you save."
                                    savedBanner = false
                                }) { Text("Remove") }
                            }
                        }
                        if (qrUploadMessage.isNotBlank()) {
                            Text(qrUploadMessage, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                if (!isSavingSettings) {
                                    isSavingSettings = true
                                    savedBanner = false
                                    saveError = ""
                                    val updatedHospital = hospital.copy(
                                        name = hospName.trim().ifBlank { hospital.name },
                                        branchPlace = branchPlace.trim().ifBlank { hospital.branchPlace },
                                        address = address.trim().ifBlank { hospital.address },
                                        contactNumber = contactPhone.trim().ifBlank { hospital.contactNumber },
                                        consultationFee = feeText.toIntOrNull() ?: hospital.consultationFee,
                                        defaultTokenAdvance = tokenText.toIntOrNull() ?: hospital.defaultTokenAdvance,
                                        minimumBookingPayment = (minimumBookingText.toIntOrNull() ?: hospital.minimumBookingPayment).coerceAtLeast(1),
                                        upiId = upiId.trim(),
                                        upiRecipientName = upiRecipient.trim(),
                                        upiQrPayload = upiQrPayload,
                                        retentionPolicyDays = (retentionText.toIntOrNull() ?: hospital.retentionPolicyDays).coerceAtLeast(30)
                                    )
                                    onSaveHospital(updatedHospital) { result ->
                                        isSavingSettings = false
                                        result.onSuccess {
                                            onUpdateDoctor(doctor.copy(
                                                name = docName.trim().ifBlank { doctor.name },
                                                speciality = docSpec.trim().ifBlank { doctor.speciality }
                                            ))
                                            savedBanner = true
                                        }.onFailure { error ->
                                            saveError = error.message ?: "Could not save settings. Please try again."
                                        }
                                    }
                                }
                            },
                            enabled = !isSavingSettings,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("admin_save_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                        ) {
                            Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isSavingSettings) "Saving to hospital server…" else strings.saveLabel)
                        }
                    }

                    // Staff Authority & Accounts (Doctor owns clinic; can delegate full authority to Receptionist)
                    ClinicSurfaceCard {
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
                            val hasAllAuthority = staff.canUpdateDoctorStatus && staff.canVerifyUpi && staff.canCloseRegister
                            Surface(
                                color = WarmIvory,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "${staff.name} (${strings.roleText(staff.role)})",
                                            fontWeight = FontWeight.SemiBold,
                                            color = DeepTeal,
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        )
                                        if (staff.username.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = { onRequestPasswordReset(staff.username) },
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .align(Alignment.CenterVertically)
                                            ) {
                                                Text(strings.generateResetCodeBtn, style = MaterialTheme.typography.labelMedium)
                                            }
                                        }
                                    }

                                    if (staff.role == UserRole.RECEPTIONIST) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Surface(
                                            color = if (hasAllAuthority) SageTint else TealTint,
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = strings.grantReceptionAuthorityLabel,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = DeepTeal,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Switch(
                                                    checked = hasAllAuthority,
                                                    onCheckedChange = { onGrantFullAuthority(staff.id, it) },
                                                    modifier = Modifier.testTag("grant_full_authority_${staff.id}")
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onToggleStaffPermission(staff.id, !staff.canUpdateDoctorStatus, null, null) },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = staff.canUpdateDoctorStatus,
                                            onCheckedChange = { onToggleStaffPermission(staff.id, it, null, null) }
                                        )
                                        Text(strings.chamberStatusTitle, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onToggleStaffPermission(staff.id, null, !staff.canVerifyUpi, null) },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = staff.canVerifyUpi,
                                            onCheckedChange = { onToggleStaffPermission(staff.id, null, it, null) }
                                        )
                                        Text(strings.verifyUpiBtn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onToggleStaffPermission(staff.id, null, null, !staff.canCloseRegister) },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = staff.canCloseRegister,
                                            onCheckedChange = { onToggleStaffPermission(staff.id, null, null, it) }
                                        )
                                        Text(strings.closeTodayRegisterBtn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = SubtleDivider)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(strings.createStaffSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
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
                        Row(
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = newStaffStatusPerm, onCheckedChange = { newStaffStatusPerm = it })
                            Text(strings.chamberStatusTitle, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = newStaffUpiPerm, onCheckedChange = { newStaffUpiPerm = it })
                            Text(strings.verifyUpiBtn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = newStaffClosePerm, onCheckedChange = { newStaffClosePerm = it })
                            Text(strings.closeTodayRegisterBtn, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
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
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("admin_create_staff_btn"),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                        ) {
                            Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.createStaffBtn)
                        }
                    }

                    // Hospital QR & Booking Link + Language + Google Drive OAuth
                    ClinicSurfaceCard {
                        Text(strings.hospitalQrLinkSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                        Spacer(modifier = Modifier.height(10.dp))
                        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            QrCodeCard(
                                payload = patientBookingLink,
                                caption = patientBookingLink,
                                qrSizeDp = 160
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = {
                                DailyRegisterPdfGenerator.sharePlainText(
                                    context,
                                    "${hospital.name}\n${patientBookingLink}",
                                    strings.shareHospitalLinkBtn
                                )
                            },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.shareHospitalLinkBtn)
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        HorizontalDivider(color = SubtleDivider)
                        Spacer(modifier = Modifier.height(12.dp))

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
                                color = DarkCharcoal,
                                modifier = Modifier.weight(1f)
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
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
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
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("admin_drive_oauth_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                            ) {
                                Text(if (hospital.googleDriveConnected) strings.disconnectDriveBtn else strings.connectDriveBtn)
                            }
                            if (pendingDriveUploads.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = onRetryDriveBackups,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("admin_retry_drive_btn")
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall, color = DeepTeal)
                                Text(currentLanguage.nativeName, style = MaterialTheme.typography.bodyMedium, color = SecondaryInk)
                            }
                            OutlinedButton(
                                onClick = onOpenLanguagePicker,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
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
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Storage, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.usageMonitorSection, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                            }
                            OutlinedButton(
                                onClick = onRefreshUsage,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = strings.retrySyncBtn, modifier = Modifier.size(18.dp))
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

                    // Saved Daily Register PDFs Archive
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
                                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                                            ) {
                                                Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(strings.openPrintPdfBtn)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    if (file.exists()) {
                                                        DailyRegisterPdfGenerator.sharePdfFile(context, file, file.name)
                                                    }
                                                },
                                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                                            ) {
                                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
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
}
