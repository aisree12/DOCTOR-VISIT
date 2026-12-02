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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.domain.logic.BookingValidator
import com.example.domain.logic.QueueCalculator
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
import com.example.ui.components.WarningBanner
import com.example.ui.theme.BrassTint
import com.example.ui.theme.CoralTint
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedSage
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RestrainedCoral
import com.example.ui.theme.SageTint
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TealTint

import androidx.compose.material.icons.filled.Logout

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
    val activeReceptionist = signedInStaffName.ifBlank {
        staffMembers.firstOrNull { it.active }?.name ?: "Kavita Desai"
    }

    var searchQuery by remember { mutableStateOf("") }
    var showWalkInDialog by remember { mutableStateOf<BookingType?>(null) }
    var showSummaryDialog by remember { mutableStateOf(false) }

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
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 1120.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (bannerMessage != null) {
                        ClinicSurfaceCard(containerColor = SageTint) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(bannerMessage, color = DeepTeal, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                OutlinedButton(onClick = onDismissBanner) { Text(strings.closeLabel) }
                            }
                        }
                    }

                    // Responsive counter header: never place clinic identity beside narrow action columns.
                    ClinicSurfaceCard {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(strings.receptionCounterTitle, style = MaterialTheme.typography.labelLarge, color = MutedSage)
                                Text(
                                    hospital.name,
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = DeepTeal
                                )
                                Text(doctor.name, style = MaterialTheme.typography.titleSmall, color = SecondaryInk)
                                Text("$activeDateIso • ${hospital.activeSessionName}", style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                if (signedInStaffName.isNotBlank()) {
                                    Text("${strings.signedInAsLabel}: $signedInStaffName", style = MaterialTheme.typography.labelSmall, color = SecondaryInk)
                                }
                            }
                            HorizontalDivider(color = SubtleDivider)
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(color = TealTint, shape = RoundedCornerShape(10.dp)) {
                                    Text(
                                        text = "${strings.totalCollectionLabel}: ₹${dailySummary.totalCollection}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DeepTeal,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                                OutlinedButton(
                                    onClick = onLogout,
                                    modifier = Modifier.height(42.dp).testTag("rec_logout_btn")
                                ) {
                                    Icon(Icons.Filled.Logout, contentDescription = strings.logoutBtn, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.logoutBtn)
                                }
                            }
                            DoctorStatusSummaryRow(doctor.locationStatus, doctor.chamberStatus, strings)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showWalkInDialog = BookingType.WALK_IN },
                                modifier = Modifier.height(48.dp).testTag("rec_walkin_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.registerWalkInBtn)
                            }
                            Button(
                                onClick = { showWalkInDialog = BookingType.RECEPTION_BOOKING },
                                modifier = Modifier.height(48.dp).testTag("rec_book_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.bookForPatientBtn)
                            }
                            OutlinedButton(
                                onClick = onOpenQrVerifier,
                                modifier = Modifier.height(48.dp).testTag("rec_verify_qr_btn")
                            ) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.verifyQrBtn)
                            }
                            OutlinedButton(
                                onClick = { showSummaryDialog = true },
                                modifier = Modifier.height(48.dp).testTag("rec_daily_summary_btn")
                            ) {
                                Icon(Icons.Filled.Assessment, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.dailySummaryBtn)
                            }
                            Button(
                                onClick = { onInitiateCloseRegister(activeReceptionist) },
                                modifier = Modifier.height(48.dp).testTag("rec_close_register_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = RestrainedCoral)
                            ) {
                                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.closeTodayRegisterBtn)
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
                                    hospital = hospital,
                                    doctor = doctor,
                                    searchQuery = searchQuery,
                                    onSearchQueryChange = { searchQuery = it },
                                    appointments = filteredAppointments,
                                    onCollectCash = onCollectCash,
                                    onSubmitUpiRef = onSubmitUpiRef,
                                    onVerifyUpi = onVerifyUpi,
                                    onMarkBalanceDue = onMarkBalanceDue,
                                    onRefundPayment = onRefundPayment,
                                    onStartConsult = onStartConsult,
                                    onCompleteConsult = onCompleteConsult,
                                    onViewReceipt = onViewReceipt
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
                                    onUpdateChamberStatus = onUpdateChamberStatus
                                )
                            }
                        }
                    } else {
                        ReceptionQueueSection(
                            strings = strings,
                            hospital = hospital,
                            doctor = doctor,
                            searchQuery = searchQuery,
                            onSearchQueryChange = { searchQuery = it },
                            appointments = filteredAppointments,
                            onCollectCash = onCollectCash,
                            onSubmitUpiRef = onSubmitUpiRef,
                            onVerifyUpi = onVerifyUpi,
                            onMarkBalanceDue = onMarkBalanceDue,
                            onRefundPayment = onRefundPayment,
                            onStartConsult = onStartConsult,
                            onCompleteConsult = onCompleteConsult,
                            onViewReceipt = onViewReceipt
                        )
                        ReceptionSummaryAndStatusPanel(
                            strings = strings,
                            doctor = doctor,
                            dailySummary = dailySummary,
                            auditLogs = auditLogs,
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
                        modifier = Modifier.fillMaxWidth().height(48.dp),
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
                DailyRegisterPdfGenerator.printPdfFile(context, file, "DoctorVisit_Register_$activeDateIso", landscape = true)
            },
            onSharePdf = { file ->
                DailyRegisterPdfGenerator.sharePdfFile(context, file, "${strings.pdfRegisterTitle} - $activeDateIso")
            },
            onStartFreshTomorrow = { onConfirmStartFreshTomorrow(activeReceptionist) },
            onDismiss = onDismissClosingDialog
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReceptionQueueSection(
    strings: AppStrings,
    hospital: Hospital,
    doctor: Doctor,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    appointments: List<Appointment>,
    onCollectCash: (Appointment) -> Unit,
    onSubmitUpiRef: (Appointment, String) -> Unit,
    onVerifyUpi: (Appointment) -> Unit,
    onMarkBalanceDue: (Appointment) -> Unit,
    onRefundPayment: (Appointment) -> Unit,
    onStartConsult: (String) -> Unit,
    onCompleteConsult: (String) -> Unit,
    onViewReceipt: (Appointment) -> Unit
) {
    val context = LocalContext.current
    ClinicSurfaceCard {
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            label = { Text(strings.enterRefOrMobileHint) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("rec_search_input")
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(strings.upiVerificationChecklist, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
        Spacer(modifier = Modifier.height(10.dp))

        if (appointments.isEmpty()) {
            Text(strings.noBookingsFound, style = MaterialTheme.typography.bodyMedium, color = SecondaryInk)
        } else {
            appointments.forEach { appt ->
                var upiRefInput by remember(appt.id, appt.transactionRef) { mutableStateOf(appt.transactionRef) }
                Surface(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                    color = if (appt.status == QueueStatus.IN_CONSULTATION) TealTint else PureWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SubtleDivider)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Q-${appt.queueNumber} • ${appt.patientName} (${strings.bookingTypeText(appt.bookingType)})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DeepTeal,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${appt.bookingRef} • ${appt.mobileNumber} • ${appt.villagePlace}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryInk
                                )
                            }
                            Surface(color = SageTint, shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    strings.queueStatusText(appt.status),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DeepTeal,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            "${strings.paymentStateText(appt.paymentState)} (${strings.paymentModeText(appt.paymentMode)}) • ${strings.pdfColTokenPaid}: ₹${appt.tokenPaid} • ${strings.pdfColBalanceDue}: ₹${appt.balanceDue}",
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkCharcoal,
                            fontWeight = FontWeight.Medium
                        )
                        if (appt.transactionRef.isNotBlank() || appt.verifiedByStaff.isNotBlank()) {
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
                        if (appt.paymentState != PaymentState.COLLECTED && appt.paymentState != PaymentState.VERIFIED) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = upiRefInput,
                                    onValueChange = { upiRefInput = it },
                                    label = { Text(strings.upiTransactionRefHint) },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("rec_upi_ref_input_${appt.id}")
                                )
                                OutlinedButton(
                                    onClick = { onSubmitUpiRef(appt, upiRefInput) },
                                    enabled = upiRefInput.isNotBlank(),
                                    modifier = Modifier.height(44.dp).testTag("rec_save_upi_ref_${appt.id}")
                                ) {
                                    Text(strings.saveUpiRefBtn, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (appt.paymentState != PaymentState.COLLECTED && appt.paymentState != PaymentState.VERIFIED) {
                                OutlinedButton(
                                    onClick = { onCollectCash(appt) },
                                    modifier = Modifier.height(38.dp).testTag("rec_cash_${appt.id}")
                                ) {
                                    Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.collectCashBtn)
                                }
                                OutlinedButton(
                                    onClick = { onVerifyUpi(appt) },
                                    modifier = Modifier.height(38.dp).testTag("rec_verify_upi_${appt.id}")
                                ) {
                                    Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.verifyUpiBtn)
                                }
                            }
                            if (appt.balanceDue > 0 && appt.paymentState != PaymentState.BALANCE_DUE) {
                                OutlinedButton(
                                    onClick = { onMarkBalanceDue(appt) },
                                    modifier = Modifier.height(38.dp)
                                ) { Text(strings.markBalanceDueBtn) }
                            }
                            if (appt.tokenPaid > 0 && appt.paymentState != PaymentState.REFUNDED) {
                                OutlinedButton(
                                    onClick = { onRefundPayment(appt) },
                                    modifier = Modifier.height(38.dp)
                                ) { Text(strings.refundPaymentBtn) }
                            }
                            if (appt.status == QueueStatus.WAITING) {
                                OutlinedButton(
                                    onClick = { onStartConsult(appt.id) },
                                    modifier = Modifier.height(38.dp)
                                ) { Text(strings.startConsultationBtn) }
                            } else if (appt.status == QueueStatus.IN_CONSULTATION) {
                                OutlinedButton(
                                    onClick = { onCompleteConsult(appt.id) },
                                    modifier = Modifier.height(38.dp)
                                ) { Text(strings.completeConsultationBtn) }
                            }
                            OutlinedButton(
                                onClick = {
                                    val pdf = DailyRegisterPdfGenerator.generateBookingReceiptPdf(
                                        context, hospital, doctor, appt, strings
                                    )
                                    DailyRegisterPdfGenerator.printPdfFile(context, pdf, "Receipt_${appt.bookingRef}", landscape = false)
                                },
                                modifier = Modifier.height(38.dp)
                            ) {
                                Icon(Icons.Filled.Print, contentDescription = strings.printReceiptBtn, modifier = Modifier.size(14.dp))
                            }
                            OutlinedButton(
                                onClick = { onViewReceipt(appt) },
                                modifier = Modifier.height(38.dp)
                            ) {
                                Text("QR")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceptionSummaryAndStatusPanel(
    strings: AppStrings,
    doctor: Doctor,
    dailySummary: DailySummary,
    auditLogs: List<StatusAuditEntry>,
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChamberStatus.entries.forEach { ch ->
                val isSelected = doctor.chamberStatus == ch
                Button(
                    onClick = { onUpdateChamberStatus(ch) },
                    modifier = Modifier.weight(1f).height(44.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isSelected) DeepTeal else PureWhite,
                        contentColor = if (isSelected) PureWhite else DarkCharcoal
                    ),
                    border = BorderStroke(1.dp, SubtleDivider)
                ) {
                    Text(
                        text = strings.chamberText(ch).substringBefore(" /"),
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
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
private fun WalkInOrCounterBookingDialog(
    strings: AppStrings,
    bookingType: BookingType,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        mobile: String,
        village: String,
        owner: PhoneOwner,
        window: ArrivalWindow,
        override: Boolean
    ) -> Result<Appointment>
) {
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var village by remember { mutableStateOf("") }
    var owner by remember { mutableStateOf(PhoneOwner.PATIENT_OWN) }
    var window by remember { mutableStateOf(ArrivalWindow.MORNING_LATE) }
    var overrideBlock by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = PureWhite) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (bookingType == BookingType.WALK_IN) strings.registerWalkInBtn else strings.bookForPatientBtn,
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepTeal
                )
                if (bookingType == BookingType.WALK_IN) {
                    Text(strings.walkInSameQueueNote, style = MaterialTheme.typography.bodySmall, color = MutedSage)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text(strings.patientFullNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rec_modal_name")
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { if (it.count(Char::isDigit) <= 10) { mobile = it; errorText = null } },
                    label = { Text(strings.mobileNumberLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rec_modal_mobile")
                )
                OutlinedTextField(
                    value = village,
                    onValueChange = { village = it; errorText = null },
                    label = { Text(strings.villagePlaceLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rec_modal_village")
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PhoneOwner.entries.forEach { o ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            RadioButton(selected = owner == o, onClick = { owner = o })
                            Text(strings.phoneOwnerText(o), style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = overrideBlock, onCheckedChange = { overrideBlock = it })
                    Text(strings.authoriseOverrideLabel, style = MaterialTheme.typography.bodySmall)
                }
                if (errorText != null) {
                    WarningBanner(message = errorText!!, isError = true)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) {
                        Text(strings.cancelLabel)
                    }
                    Button(
                        onClick = {
                            val issues = BookingValidator.validatePatientForm(name, mobile, village)
                            if (issues.isNotEmpty()) {
                                errorText = when (issues.first()) {
                                    BookingValidator.ValidationIssue.NAME_REQUIRED -> strings.errNameRequired
                                    BookingValidator.ValidationIssue.MOBILE_INVALID -> strings.errMobileInvalid
                                    else -> strings.errVillageRequired
                                }
                            } else {
                                onSubmit(name, mobile, village, owner, window, overrideBlock)
                                    .onSuccess { onDismiss() }
                                    .onFailure { errorText = it.message }
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("rec_modal_submit"),
                        colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                    ) {
                        Text(strings.confirmLabel)
                    }
                }
            }
        }
    }
}

@Composable
private fun CloseRegisterWorkflowDialog(
    strings: AppStrings,
    hospital: Hospital,
    closingDialogState: ClosingDialogState,
    onPrintPdf: (java.io.File) -> Unit,
    onSharePdf: (java.io.File) -> Unit,
    onStartFreshTomorrow: () -> Unit,
    onDismiss: () -> Unit
) {
    val pdfFile = closingDialogState.generatedFile
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = PureWhite) {
            Column(
                modifier = Modifier.padding(20.dp),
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
                            modifier = Modifier.weight(1f).height(46.dp).testTag("close_print_pdf_btn")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.openPrintPdfBtn)
                        }
                        OutlinedButton(
                            onClick = { onSharePdf(pdfFile) },
                            modifier = Modifier.weight(1f).height(46.dp).testTag("close_share_pdf_btn")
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
                            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_start_fresh_tomorrow"),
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
                            modifier = Modifier.fillMaxWidth().height(48.dp),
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
        Text(label, style = MaterialTheme.typography.bodyMedium, color = if (bold) DeepTeal else SecondaryInk, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = DeepTeal, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold)
    }
}
