package com.example.ui.reception

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.AlertDeliveryStatus
import com.example.domain.model.Appointment
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.BookingType
import com.example.domain.model.ChamberStatus
import com.example.domain.model.DailySummary
import com.example.domain.model.Doctor
import com.example.domain.model.Hospital
import com.example.domain.model.PaymentState
import com.example.domain.model.PhoneOwner
import com.example.domain.model.QueueStatus
import com.example.domain.model.StaffMember
import com.example.domain.model.StatusAuditEntry
import com.example.i18n.AppStrings
import com.example.pdf.DailyRegisterPdfGenerator
import com.example.ui.ClosingDialogState
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.DoctorStatusSummaryRow
import com.example.ui.components.QueueTimingEditDialog
import com.example.ui.components.WalkInOrCounterBookingDialog
import com.example.ui.theme.AmberTint
import com.example.ui.theme.BrassTint
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.DelayAmber
import com.example.ui.theme.MutedSage
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RestrainedCoral
import com.example.ui.theme.SageTint
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TealTint
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReceptionDashboardScreen(
    strings: AppStrings,
    hospital: Hospital?,
    doctor: Doctor?,
    activeDateIso: String,
    appointments: List<Appointment>,
    dailySummary: DailySummary,
    staffMembers: List<StaffMember>,
    auditLogs: List<StatusAuditEntry>,
    closingDialogState: ClosingDialogState,
    bannerMessage: String?,
    signedInStaffName: String = "",
    canUpdateDoctorStatus: Boolean = true,
    canVerifyUpi: Boolean = true,
    canCloseRegister: Boolean = true,
    hasFullClinicAuthority: Boolean = false,
    onOpenClinicSettings: (() -> Unit)? = null,
    onMarkSundayWorkingDay: (() -> Unit)? = null,
    clinicClosedToday: Boolean = false,
    onToggleClinicOpen: (() -> Unit)? = null,
    onLogout: () -> Unit = {},
    onRegisterPatient: (
        bookingType: BookingType,
        name: String,
        mobile: String,
        village: String,
        phoneOwner: PhoneOwner,
        window: ArrivalWindow,
        staffOverride: Boolean
    ) -> Result<Appointment>,
    onCollectCash: (Appointment) -> Unit,
    onSubmitUpiRef: (Appointment, String) -> Unit = { _, _ -> },
    onVerifyUpi: (Appointment) -> Unit,
    onMarkBalanceDue: (Appointment) -> Unit,
    onRefundPayment: (Appointment) -> Unit,
    onStartConsult: (String) -> Unit,
    onCompleteConsult: (String) -> Unit,
    onMarkPatientReturnedPriority: (String) -> Unit,
    onUpdateQueueAndTiming: (appointmentId: String, newQueueNumber: Int?, newIssuedTiming: String) -> Unit = { _, _, _ -> },
    onUpdateChamberStatus: (ChamberStatus) -> Unit,
    onOpenQrVerifier: () -> Unit,
    onViewReceipt: (Appointment) -> Unit,
    onInitiateCloseRegister: (String) -> Unit,
    onConfirmStartFreshTomorrow: (String) -> Unit,
    onDismissClosingDialog: () -> Unit,
    onDismissBanner: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (hospital == null || doctor == null) return
    val context = LocalContext.current
    val isSunday = remember(activeDateIso) {
        runCatching {
            val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(activeDateIso)
            parsed != null && Calendar.getInstance().apply { time = parsed }.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
        }.getOrDefault(false)
    }
    val activeReceptionist = signedInStaffName.ifBlank {
        staffMembers.firstOrNull { it.active }?.name ?: "Kavita Desai"
    }

    var searchQuery by remember { mutableStateOf("") }
    var showWalkInDialog by remember { mutableStateOf<BookingType?>(null) }
    var showSummaryDialog by remember { mutableStateOf(false) }
    var selectedPaymentAppointmentId by remember { mutableStateOf<String?>(null) }
    var editingTimingApptId by remember { mutableStateOf<String?>(null) }

    val selectedPaymentAppt = appointments.firstOrNull { it.id == selectedPaymentAppointmentId }
    val editingTimingAppt = appointments.firstOrNull { it.id == editingTimingApptId }
    val hasActiveConsult = appointments.any { it.status == QueueStatus.IN_CONSULTATION }

    val filteredAppointments = remember(appointments, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) appointments
        else appointments.filter {
            it.bookingRef.lowercase().contains(q) ||
                it.mobileNumber.contains(q) ||
                it.patientName.lowercase().contains(q) ||
                it.villagePlace.lowercase().contains(q)
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 840.dp
        val isCompactWidth = maxWidth < 600.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 1120.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (bannerMessage != null) {
                        ClinicSurfaceCard(containerColor = SageTint) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = bannerMessage,
                                    color = DeepTeal,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = onDismissBanner,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                ) {
                                    Text(strings.closeLabel)
                                }
                            }
                        }
                    }

                    // Counter Header & Fast Actions
                    ClinicSurfaceCard {
                        if (isCompactWidth) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column {
                                    Text(strings.receptionCounterTitle, style = MaterialTheme.typography.labelMedium, color = MutedSage)
                                    Text("${hospital.name} • ${doctor.name}", style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                                    Text("$activeDateIso • ${hospital.activeSessionName}", style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                    if (signedInStaffName.isNotBlank()) {
                                        Text("${strings.signedInAsLabel}: $signedInStaffName", style = MaterialTheme.typography.labelSmall, color = SecondaryInk)
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        color = TealTint,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    ) {
                                        Text(
                                            text = "${strings.totalCollectionLabel}: ₹${dailySummary.totalCollection}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = DeepTeal,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        )
                                    }
                                    if (isSunday && onMarkSundayWorkingDay != null) {
                                        OutlinedButton(onClick = onMarkSundayWorkingDay, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                                            Text("Open clinic this Sunday")
                                        }
                                    }
                                    if (onToggleClinicOpen != null) {
                                        OutlinedButton(onClick = onToggleClinicOpen, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                                            Text(if (clinicClosedToday) "Reopen clinic today" else "Close clinic today")
                                        }
                                    }
                                    if (onToggleClinicOpen != null) {
                                        OutlinedButton(onClick = onToggleClinicOpen, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                                            Text(if (clinicClosedToday) "Reopen clinic today" else "Close clinic today")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onLogout,
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 48.dp)
                                            .align(Alignment.CenterVertically)
                                            .testTag("rec_logout_btn")
                                    ) {
                                        Icon(Icons.Filled.Logout, contentDescription = strings.logoutBtn, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.logoutBtn)
                                    }
                                }
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(strings.receptionCounterTitle, style = MaterialTheme.typography.labelMedium, color = MutedSage)
                                    Text("${hospital.name} • ${doctor.name}", style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                                    Text("$activeDateIso • ${hospital.activeSessionName}", style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                    if (signedInStaffName.isNotBlank()) {
                                        Text("${strings.signedInAsLabel}: $signedInStaffName", style = MaterialTheme.typography.labelSmall, color = SecondaryInk)
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(color = TealTint, shape = RoundedCornerShape(10.dp)) {
                                        Text(
                                            text = "${strings.totalCollectionLabel}: ₹${dailySummary.totalCollection}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = DeepTeal,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                        )
                                    }
                                    if (isSunday && onMarkSundayWorkingDay != null) {
                                        OutlinedButton(onClick = onMarkSundayWorkingDay, modifier = Modifier.defaultMinSize(minHeight = 48.dp)) {
                                            Text("Open clinic this Sunday")
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = onLogout,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_logout_btn")
                                    ) {
                                        Icon(Icons.Filled.Logout, contentDescription = strings.logoutBtn, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        DoctorStatusSummaryRow(doctor.locationStatus, doctor.chamberStatus, strings)
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showWalkInDialog = BookingType.WALK_IN },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_walkin_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.registerWalkInBtn)
                            }
                            Button(
                                onClick = { showWalkInDialog = BookingType.RECEPTION_BOOKING },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_book_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.bookForPatientBtn)
                            }
                            OutlinedButton(
                                onClick = onOpenQrVerifier,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_verify_qr_btn")
                            ) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.verifyQrBtn)
                            }
                            OutlinedButton(
                                onClick = { showSummaryDialog = true },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_daily_summary_btn")
                            ) {
                                Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.dailySummaryBtn)
                            }
                            if (canCloseRegister) {
                                Button(
                                    onClick = { onInitiateCloseRegister(activeReceptionist) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_close_register_btn"),
                                    colors = ButtonDefaults.buttonColors(containerColor = RestrainedCoral)
                                ) {
                                    Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.closeTodayRegisterBtn)
                                }
                            }
                            if (hasFullClinicAuthority && onOpenClinicSettings != null) {
                                OutlinedButton(
                                    onClick = onOpenClinicSettings,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_clinic_settings_btn")
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.clinicSettingsBtn)
                                }
                            }
                        }
                    }

                    // Search & Unified Queue + Sidebar on Wide
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1.45f),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ReceptionQueueSection(
                                    strings = strings,
                                    defaultSessionName = hospital.activeSessionName,
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = { searchQuery = it },
                                    appointments = filteredAppointments,
                                    hasActiveConsult = hasActiveConsult,
                                    canVerifyUpi = canVerifyUpi,
                                    onCollectCash = onCollectCash,
                                    onVerifyUpi = onVerifyUpi,
                                    onStartConsult = onStartConsult,
                                    onCompleteConsult = onCompleteConsult,
                                    onMarkPatientReturnedPriority = onMarkPatientReturnedPriority,
                                    onEditTiming = { editingTimingApptId = it.id },
                                    onManagePaymentAndReceipt = { selectedPaymentAppointmentId = it.id }
                                )
                            }
                            Column(
                                modifier = Modifier.weight(0.95f),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ReceptionSummaryAndStatusPanel(
                                    strings = strings,
                                    doctor = doctor,
                                    dailySummary = dailySummary,
                                    auditLogs = auditLogs,
                                    canUpdateDoctorStatus = canUpdateDoctorStatus,
                                    onUpdateChamberStatus = onUpdateChamberStatus
                                )
                            }
                        }
                    } else {
                        ReceptionQueueSection(
                            strings = strings,
                            defaultSessionName = hospital.activeSessionName,
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            appointments = filteredAppointments,
                            hasActiveConsult = hasActiveConsult,
                            canVerifyUpi = canVerifyUpi,
                            onCollectCash = onCollectCash,
                            onVerifyUpi = onVerifyUpi,
                            onStartConsult = onStartConsult,
                            onCompleteConsult = onCompleteConsult,
                            onMarkPatientReturnedPriority = onMarkPatientReturnedPriority,
                            onEditTiming = { editingTimingApptId = it.id },
                            onManagePaymentAndReceipt = { selectedPaymentAppointmentId = it.id }
                        )
                        ReceptionSummaryAndStatusPanel(
                            strings = strings,
                            doctor = doctor,
                            dailySummary = dailySummary,
                            auditLogs = auditLogs,
                            canUpdateDoctorStatus = canUpdateDoctorStatus,
                            onUpdateChamberStatus = onUpdateChamberStatus
                        )
                    }
                }
            }
        }
    }

    // Walk-in / Reception Booking Dialog
    val activeModalType = showWalkInDialog
    if (activeModalType != null) {
        WalkInOrCounterBookingDialog(
            strings = strings,
            bookingType = activeModalType,
            onDismiss = { showWalkInDialog = null },
            onSubmit = { name, mobile, village, owner, window, override ->
                onRegisterPatient(activeModalType, name, mobile, village, owner, window, override)
            }
        )
    }

    // Focused Payment & Receipt Modal (declutters each queue card cleanly)
    if (selectedPaymentAppt != null) {
        PaymentAndReceiptDialog(
            strings = strings,
            hospital = hospital,
            doctor = doctor,
            appointment = selectedPaymentAppt,
            canVerifyUpi = canVerifyUpi,
            onCollectCash = { onCollectCash(selectedPaymentAppt) },
            onSubmitUpiRef = { ref -> onSubmitUpiRef(selectedPaymentAppt, ref) },
            onVerifyUpi = { onVerifyUpi(selectedPaymentAppt) },
            onMarkBalanceDue = { onMarkBalanceDue(selectedPaymentAppt) },
            onRefundPayment = { onRefundPayment(selectedPaymentAppt) },
            onViewReceipt = {
                selectedPaymentAppointmentId = null
                onViewReceipt(selectedPaymentAppt)
            },
            onDismiss = { selectedPaymentAppointmentId = null }
        )
    }

    // Daily Summary Modal
    if (showSummaryDialog) {
        Dialog(onDismissRequest = { showSummaryDialog = false }) {
            Surface(shape = MaterialTheme.shapes.large, color = PureWhite) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.dailySummaryTitle, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                    HorizontalDivider(color = SubtleDivider)
                    SummaryRow(strings.totalBookingsLabel, "${dailySummary.totalBookings}")
                    SummaryRow(strings.completedCountLabel, "${dailySummary.completed}")
                    SummaryRow(strings.waitingCountLabel, "${dailySummary.waitingInQueue}")
                    SummaryRow(strings.cancelledCountLabel, "${dailySummary.cancelled}")
                    SummaryRow(strings.absentCountLabel, "${dailySummary.absent}")
                    HorizontalDivider(color = SubtleDivider)
                    SummaryRow(strings.tokenCollectedLabel, "₹${dailySummary.tokenAdvanceCollected}")
                    SummaryRow(strings.balanceCollectedLabel, "₹${dailySummary.balanceCollected}")
                    SummaryRow(strings.cashCollectionLabel, "₹${dailySummary.cashCollection}")
                    SummaryRow(strings.upiCollectionLabel, "₹${dailySummary.upiCollection}")
                    SummaryRow(strings.totalCollectionLabel, "₹${dailySummary.totalCollection}", bold = true)
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { showSummaryDialog = false },
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                    ) {
                        Text(strings.closeLabel)
                    }
                }
            }
        }
    }

    // Guided Daily Register Close Workflow Dialog
    if (closingDialogState.isOpen) {
        CloseRegisterWorkflowDialog(
            strings = strings,
            hospital = hospital,
            closingDialogState = closingDialogState,
            onPrintPdf = { file ->
                DailyRegisterPdfGenerator.printPdfFile(context, file, "DoctorAppointments_Register_$activeDateIso", landscape = true)
            },
            onSharePdf = { file ->
                DailyRegisterPdfGenerator.sharePdfFile(context, file, "${strings.pdfRegisterTitle} - $activeDateIso")
            },
            onStartFreshTomorrow = { onConfirmStartFreshTomorrow(activeReceptionist) },
            onDismiss = onDismissClosingDialog
        )
    }

    if (editingTimingAppt != null) {
        QueueTimingEditDialog(
            strings = strings,
            appointment = editingTimingAppt,
            defaultSessionTiming = hospital.activeSessionName,
            onDismiss = { editingTimingApptId = null },
            onSave = { newQueue, newTiming ->
                onUpdateQueueAndTiming(editingTimingAppt.id, newQueue, newTiming)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceptionQueueSection(
    strings: AppStrings,
    defaultSessionName: String,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    appointments: List<Appointment>,
    hasActiveConsult: Boolean,
    canVerifyUpi: Boolean,
    onCollectCash: (Appointment) -> Unit,
    onVerifyUpi: (Appointment) -> Unit,
    onStartConsult: (String) -> Unit,
    onCompleteConsult: (String) -> Unit,
    onMarkPatientReturnedPriority: (String) -> Unit,
    onEditTiming: (Appointment) -> Unit,
    onManagePaymentAndReceipt: (Appointment) -> Unit
) {
    ClinicSurfaceCard {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            label = { Text(strings.enterRefOrMobileHint) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("rec_search_input")
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (appointments.isEmpty()) {
            Text(strings.noBookingsFound, style = MaterialTheme.typography.bodyMedium, color = SecondaryInk)
        } else {
            appointments.forEach { appt ->
                val isPaid = appt.paymentState == PaymentState.COLLECTED || appt.paymentState == PaymentState.VERIFIED
                val payBg = when {
                    isPaid -> SageTint
                    appt.paymentState == PaymentState.BALANCE_DUE -> AmberTint
                    else -> TealTint
                }
                val payFg = when {
                    isPaid -> MutedSage
                    appt.paymentState == PaymentState.BALANCE_DUE -> DelayAmber
                    else -> DeepTeal
                }
                val issuedTiming = appt.issuedTimingDisplay.ifBlank {
                    appt.sessionName.ifBlank { defaultSessionName }
                }

                Surface(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    color = if (appt.status == QueueStatus.IN_CONSULTATION) TealTint else PureWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SubtleDivider)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Q-${appt.queueNumber} • ${appt.patientName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DeepTeal,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${strings.fullMobileLabel}: ${appt.mobileNumber} • ${appt.villagePlace}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = DarkCharcoal
                                )
                                Text(
                                    text = "${strings.hospitalIssuedTimingLabel}: $issuedTiming • ${strings.bookingTypeText(appt.bookingType)} • ${appt.bookingRef}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryInk
                                )
                                if (appt.actualConsultDurationSeconds > 0) {
                                    Text(
                                        text = "${strings.consultDurationLabel}: ${QueueCalculator.formatDuration(appt.actualConsultDurationSeconds)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedSage,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Surface(color = SageTint, shape = RoundedCornerShape(8.dp)) {
                                    Text(
                                        text = strings.queueStatusText(appt.status),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = DeepTeal,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (appt.alertStatus != AlertDeliveryStatus.NONE) {
                                    val (alertBg, alertFg) = when (appt.alertStatus) {
                                        AlertDeliveryStatus.DELIVERED -> SageTint to MutedSage
                                        AlertDeliveryStatus.SENT -> TealTint to DeepTeal
                                        AlertDeliveryStatus.QUEUED_RETRY -> AmberTint to DelayAmber
                                        AlertDeliveryStatus.NONE -> BrassTint to SecondaryInk
                                    }
                                    Surface(color = alertBg, shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = strings.alertStatusText(appt.alertStatus),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = alertFg,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(color = payBg, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "${strings.paymentStateText(appt.paymentState)} (${strings.paymentModeText(appt.paymentMode)}) • ${strings.pdfColTokenPaid}: ₹${appt.tokenPaid} • ${strings.pdfColBalanceDue}: ₹${appt.balanceDue}",
                                style = MaterialTheme.typography.labelMedium,
                                color = payFg,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                        if (appt.transactionRef.isNotBlank() || appt.verifiedByStaff.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = buildString {
                                    if (appt.transactionRef.isNotBlank()) append("UTR: ${appt.transactionRef}  ")
                                    if (appt.verifiedByStaff.isNotBlank()) {
                                        append("${strings.verifiedByLabel}: ${appt.verifiedByStaff}")
                                        if (appt.verifiedAtDisplay.isNotBlank()) append(" (${appt.verifiedAtDisplay})")
                                    }
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryInk
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        // Clean, focused queue actions
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (appt.status == QueueStatus.WAITING) {
                                Button(
                                    onClick = { onStartConsult(appt.id) },
                                    enabled = !hasActiveConsult,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_start_${appt.id}"),
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                                ) {
                                    Text(strings.startConsultationBtn)
                                }
                                OutlinedButton(
                                    onClick = { onEditTiming(appt) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_edit_timing_${appt.id}")
                                ) {
                                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.editQueueTimingBtn)
                                }
                            } else if (appt.status == QueueStatus.ABSENT) {
                                OutlinedButton(
                                    onClick = { onMarkPatientReturnedPriority(appt.id) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_return_priority_${appt.id}")
                                ) {
                                    Text("Returned — priority")
                                }
                            } else if (appt.status == QueueStatus.IN_CONSULTATION) {
                                Button(
                                    onClick = { onCompleteConsult(appt.id) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_complete_${appt.id}"),
                                    colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                                ) {
                                    Text(strings.completeConsultationBtn)
                                }
                            }

                            if (!isPaid) {
                                OutlinedButton(
                                    onClick = { onCollectCash(appt) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_cash_${appt.id}")
                                ) {
                                    Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.collectCashBtn)
                                }
                                if (canVerifyUpi && appt.transactionRef.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = { onVerifyUpi(appt) },
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_verify_upi_${appt.id}")
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(strings.verifyUpiBtn)
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = { onManagePaymentAndReceipt(appt) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_manage_pay_${appt.id}")
                            ) {
                                Icon(Icons.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.managePaymentBtn)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PaymentAndReceiptDialog(
    strings: AppStrings,
    hospital: Hospital,
    doctor: Doctor,
    appointment: Appointment,
    canVerifyUpi: Boolean,
    onCollectCash: () -> Unit,
    onSubmitUpiRef: (String) -> Unit,
    onVerifyUpi: () -> Unit,
    onMarkBalanceDue: () -> Unit,
    onRefundPayment: () -> Unit,
    onViewReceipt: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var upiRefInput by remember(appointment.id, appointment.transactionRef) { mutableStateOf(appointment.transactionRef) }
    val isPaid = appointment.paymentState == PaymentState.COLLECTED || appointment.paymentState == PaymentState.VERIFIED

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = PureWhite) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Q-${appointment.queueNumber} • ${appointment.patientName}",
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepTeal
                )
                Text(
                    text = "${strings.fullMobileLabel}: ${appointment.mobileNumber} • ${appointment.villagePlace}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DarkCharcoal
                )
                Text(
                    text = "${strings.paymentStateText(appointment.paymentState)} (${strings.paymentModeText(appointment.paymentMode)}) • ${strings.pdfColTokenPaid}: ₹${appointment.tokenPaid} • ${strings.pdfColBalanceDue}: ₹${appointment.balanceDue}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryInk,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider(color = SubtleDivider)

                if (!isPaid) {
                    Text(strings.upiVerificationChecklist, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                    OutlinedTextField(
                        value = upiRefInput,
                        onValueChange = { upiRefInput = it },
                        label = { Text(strings.upiTransactionRefHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("rec_upi_ref_input_${appointment.id}")
                    )
                    OutlinedButton(
                        onClick = { onSubmitUpiRef(upiRefInput) },
                        enabled = upiRefInput.isNotBlank(),
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("rec_save_upi_ref_${appointment.id}")
                    ) {
                        Text(strings.saveUpiRefBtn)
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onCollectCash,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                        ) {
                            Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.collectCashBtn)
                        }
                        if (canVerifyUpi) {
                            Button(
                                onClick = onVerifyUpi,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("rec_modal_verify_upi_${appointment.id}"),
                                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                            ) {
                                Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.verifyUpiBtn)
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (appointment.balanceDue > 0 && appointment.paymentState != PaymentState.BALANCE_DUE) {
                        OutlinedButton(
                            onClick = onMarkBalanceDue,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) { Text(strings.markBalanceDueBtn) }
                    }
                    if (appointment.tokenPaid > 0 && appointment.paymentState != PaymentState.REFUNDED) {
                        OutlinedButton(
                            onClick = onRefundPayment,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) { Text(strings.refundPaymentBtn) }
                    }
                    OutlinedButton(
                        onClick = {
                            val pdf = DailyRegisterPdfGenerator.generateBookingReceiptPdf(
                                context, hospital, doctor, appointment, strings
                            )
                            DailyRegisterPdfGenerator.printPdfFile(context, pdf, "Receipt_${appointment.bookingRef}", landscape = false)
                        },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.printReceiptBtn)
                    }
                    OutlinedButton(
                        onClick = onViewReceipt,
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Icon(Icons.Filled.QrCode2, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.viewReceiptQrBtn)
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                ) {
                    Text(strings.closeLabel)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceptionSummaryAndStatusPanel(
    strings: AppStrings,
    doctor: Doctor,
    dailySummary: DailySummary,
    auditLogs: List<StatusAuditEntry>,
    canUpdateDoctorStatus: Boolean,
    onUpdateChamberStatus: (ChamberStatus) -> Unit
) {
    ClinicSurfaceCard {
        Text(strings.dailySummaryTitle, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
        Spacer(modifier = Modifier.height(8.dp))
        SummaryRow(strings.totalBookingsLabel, "${dailySummary.totalBookings}")
        SummaryRow(strings.completedCountLabel, "${dailySummary.completed}")
        SummaryRow(strings.waitingCountLabel, "${dailySummary.waitingInQueue}")
        SummaryRow(strings.cashCollectionLabel, "₹${dailySummary.cashCollection}")
        SummaryRow(strings.upiCollectionLabel, "₹${dailySummary.upiCollection}")
        SummaryRow(strings.totalCollectionLabel, "₹${dailySummary.totalCollection}", bold = true)
    }

    ClinicSurfaceCard {
        Text(strings.chamberStatusTitle, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChamberStatus.entries.forEach { ch ->
                val isSelected = doctor.chamberStatus == ch
                FilterChip(
                    selected = isSelected,
                    enabled = canUpdateDoctorStatus,
                    onClick = { onUpdateChamberStatus(ch) },
                    label = { Text(strings.chamberText(ch)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DeepTeal,
                        selectedLabelColor = PureWhite
                    )
                )
            }
        }
        if (!canUpdateDoctorStatus) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(strings.accessRestrictedLabel, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(strings.staffAuditLogTitle, style = MaterialTheme.typography.titleSmall, color = DeepTeal)
        Spacer(modifier = Modifier.height(4.dp))
        auditLogs.take(5).forEach { log ->
            Text(
                text = "${log.timestampDisplay} • ${log.staffName}: ${log.actionSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = SecondaryInk,
                modifier = Modifier.padding(vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun CloseRegisterWorkflowDialog(
    strings: AppStrings,
    hospital: Hospital,
    closingDialogState: ClosingDialogState,
    onPrintPdf: (File) -> Unit,
    onSharePdf: (File) -> Unit,
    onStartFreshTomorrow: () -> Unit,
    onDismiss: () -> Unit
) {
    val pdfFile = closingDialogState.generatedFile
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = PureWhite) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.closeTodayRegisterBtn, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                HorizontalDivider(color = SubtleDivider)
                Text(strings.closingStep1Generate, style = MaterialTheme.typography.bodyMedium)
                if (pdfFile != null) {
                    Surface(color = SageTint, shape = RoundedCornerShape(10.dp)) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(strings.closingStep2SavedConfirm, style = MaterialTheme.typography.labelMedium, color = MutedSage)
                            Text(pdfFile.name, style = MaterialTheme.typography.bodySmall, color = DarkCharcoal, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Text(strings.closingStep3PrintShare, style = MaterialTheme.typography.bodyMedium)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onPrintPdf(pdfFile) },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("close_print_pdf_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.openPrintPdfBtn)
                        }
                        OutlinedButton(
                            onClick = { onSharePdf(pdfFile) },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("close_share_pdf_btn")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.sharePdfBtn)
                        }
                    }
                    Text(strings.closingStep4DriveStatus, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = if (hospital.googleDriveConnected) {
                            "${strings.driveReadyMessage} (${hospital.googleDriveAccount})"
                        } else {
                            strings.driveNotConfiguredMessage
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (hospital.googleDriveConnected) MutedSage else SecondaryInk
                    )

                    if (!closingDialogState.isCompletedAndReset) {
                        Surface(color = BrassTint, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = strings.closingStep5StartFreshAsk,
                                style = MaterialTheme.typography.bodySmall,
                                color = DarkCharcoal,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Button(
                            onClick = onStartFreshTomorrow,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("btn_start_fresh_tomorrow"),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                        ) {
                            Text(strings.startFreshTomorrowBtn)
                        }
                    } else {
                        Surface(color = SageTint, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = strings.queueClearedMessage,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MutedSage,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        Button(
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                        ) {
                            Text(strings.closeLabel)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (bold) DeepTeal else SecondaryInk,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = DeepTeal,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold
        )
    }
}
