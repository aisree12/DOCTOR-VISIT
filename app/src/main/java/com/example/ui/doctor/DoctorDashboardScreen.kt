package com.example.ui.doctor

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.Appointment
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.BookingType
import com.example.domain.model.ChamberStatus
import com.example.domain.model.Doctor
import com.example.domain.model.DoctorLocationStatus
import com.example.domain.model.Hospital
import com.example.domain.model.PaymentState
import com.example.domain.model.PhoneOwner
import com.example.domain.model.QueueStatus
import com.example.i18n.AppStrings
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.DoctorStatusSummaryRow
import com.example.ui.components.WalkInOrCounterBookingDialog
import com.example.ui.theme.AmberTint
import com.example.ui.theme.CoralTint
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
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoctorDashboardScreen(
    strings: AppStrings,
    hospital: Hospital?,
    doctor: Doctor?,
    activeDateIso: String,
    appointments: List<Appointment>,
    signedInStaffName: String = "",
    onLogout: () -> Unit = {},
    onOpenClinicSettings: (() -> Unit)? = null,
    onQuickAddPatient: (
        bookingType: BookingType,
        name: String,
        mobile: String,
        village: String,
        owner: PhoneOwner,
        window: ArrivalWindow,
        override: Boolean
    ) -> Result<Appointment> = { _, _, _, _, _, _, _ ->
        Result.failure(IllegalStateException("Not configured"))
    },
    onStartConsultation: (String) -> Unit,
    onCompleteConsultation: (String) -> Unit,
    onMarkAbsent: (String) -> Unit,
    onToggleEmergency: (String) -> Unit,
    onUpdateLocationStatus: (DoctorLocationStatus) -> Unit,
    onUpdateChamberStatus: (ChamberStatus, Int) -> Unit,
    onAddBreak: (Int) -> Unit,
    onResumeEarly: () -> Unit,
    onExtendHours: (Int) -> Unit,
    onSetFutureLocation: (String, DoctorLocationStatus, String) -> Unit,
    onSetScheduleVisibility: (
        startDateIso: String,
        endDateIso: String,
        scheduleVisible: Boolean,
        isHolidayOrLeave: Boolean,
        locationStatus: DoctorLocationStatus,
        blockedReason: String
    ) -> Unit = { _, _, _, _, _, _ -> },
    onTogglePublishPhone: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (doctor == null || hospital == null) return

    val currentPatient = appointments.firstOrNull { it.status == QueueStatus.IN_CONSULTATION }
    val waitingQueue = appointments
        .filter { it.status == QueueStatus.WAITING }
        .sortedWith(compareByDescending<Appointment> { it.isEmergencyPriority }.thenBy { it.queueNumber })
    val nextPatient = waitingQueue.firstOrNull()
    val completedCount = appointments.count { it.status == QueueStatus.COMPLETED }

    var futureDate by remember(activeDateIso) { mutableStateOf(activeDateIso) }
    var futureEndDate by remember(activeDateIso) { mutableStateOf(activeDateIso) }
    var futureStatus by remember(doctor.locationStatus) { mutableStateOf(doctor.locationStatus) }
    var futureVisible by remember(doctor.scheduleVisible) { mutableStateOf(doctor.scheduleVisible) }
    var futureHolidayLeave by remember(doctor.isHolidayOrLeave) { mutableStateOf(doctor.isHolidayOrLeave) }
    var showAddPatientDialog by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 840.dp
        val isCompactWidth = maxWidth < 600.dp
        val isCompactPhone = maxWidth < 400.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 1040.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Top Summary Header (responsive stacking on phones)
                    ClinicSurfaceCard {
                        if (isCompactWidth) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column {
                                    Text(strings.doctorDashboardTitle, style = MaterialTheme.typography.labelMedium, color = MutedSage)
                                    Text(doctor.name, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                                    Text("${hospital.name} • $activeDateIso", style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                    if (signedInStaffName.isNotBlank()) {
                                        Text("${strings.signedInAsLabel}: $signedInStaffName", style = MaterialTheme.typography.labelSmall, color = SecondaryInk)
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    StatPill(strings.waitingCountLabel, "${waitingQueue.size}", TealTint, DeepTeal)
                                    StatPill(strings.completedCountLabel, "$completedCount", SageTint, MutedSage)
                                    OutlinedButton(
                                        onClick = onLogout,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_logout_btn")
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
                                    Text(strings.doctorDashboardTitle, style = MaterialTheme.typography.labelMedium, color = MutedSage)
                                    Text(doctor.name, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                                    Text("${hospital.name} • $activeDateIso", style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                    if (signedInStaffName.isNotBlank()) {
                                        Text("${strings.signedInAsLabel}: $signedInStaffName", style = MaterialTheme.typography.labelSmall, color = SecondaryInk)
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    StatPill(strings.waitingCountLabel, "${waitingQueue.size}", TealTint, DeepTeal)
                                    StatPill(strings.completedCountLabel, "$completedCount", SageTint, MutedSage)
                                    OutlinedButton(
                                        onClick = onLogout,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_logout_btn")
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
                                onClick = { showAddPatientDialog = true },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_add_patient_btn"),
                                colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                            ) {
                                Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.registerWalkInBtn)
                            }
                            if (onOpenClinicSettings != null) {
                                OutlinedButton(
                                    onClick = onOpenClinicSettings,
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_clinic_settings_btn")
                                ) {
                                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.clinicSettingsBtn)
                                }
                            }
                        }
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CurrentAndNextConsultationCards(
                                    strings = strings,
                                    currentPatient = currentPatient,
                                    nextPatient = nextPatient,
                                    isCompact = false,
                                    onStartConsultation = onStartConsultation,
                                    onCompleteConsultation = onCompleteConsultation,
                                    onMarkAbsent = onMarkAbsent
                                )
                                DoctorQuickControlsCard(
                                    strings = strings,
                                    doctor = doctor,
                                    onUpdateLocationStatus = onUpdateLocationStatus,
                                    onUpdateChamberStatus = onUpdateChamberStatus,
                                    onAddBreak = onAddBreak,
                                    onResumeEarly = onResumeEarly,
                                    onExtendHours = onExtendHours,
                                    onTogglePublishPhone = onTogglePublishPhone
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                DoctorWaitingListCard(
                                    strings = strings,
                                    waitingQueue = waitingQueue,
                                    hasActiveConsult = currentPatient != null,
                                    onStartConsultation = onStartConsultation,
                                    onToggleEmergency = onToggleEmergency
                                )
                                FutureAvailabilityCard(
                                    strings = strings,
                                    doctor = doctor,
                                    activeDateIso = activeDateIso,
                                    futureDate = futureDate,
                                    futureEndDate = futureEndDate,
                                    futureStatus = futureStatus,
                                    scheduleVisible = futureVisible,
                                    isHolidayOrLeave = futureHolidayLeave,
                                    onDateRangeSelected = { s, e ->
                                        futureDate = s
                                        futureEndDate = e
                                    },
                                    onStatusSelected = { futureStatus = it },
                                    onVisibilityChanged = { futureVisible = it },
                                    onHolidayLeaveChanged = { futureHolidayLeave = it },
                                    onPublish = {
                                        onSetScheduleVisibility(
                                            futureDate,
                                            futureEndDate,
                                            futureVisible,
                                            futureHolidayLeave,
                                            futureStatus,
                                            if (futureHolidayLeave) "Leave / Holiday" else ""
                                        )
                                    }
                                )
                            }
                        }
                    } else {
                        CurrentAndNextConsultationCards(
                            strings = strings,
                            currentPatient = currentPatient,
                            nextPatient = nextPatient,
                            isCompact = isCompactPhone,
                            onStartConsultation = onStartConsultation,
                            onCompleteConsultation = onCompleteConsultation,
                            onMarkAbsent = onMarkAbsent
                        )
                        DoctorWaitingListCard(
                            strings = strings,
                            waitingQueue = waitingQueue,
                            hasActiveConsult = currentPatient != null,
                            onStartConsultation = onStartConsultation,
                            onToggleEmergency = onToggleEmergency
                        )
                        DoctorQuickControlsCard(
                            strings = strings,
                            doctor = doctor,
                            onUpdateLocationStatus = onUpdateLocationStatus,
                            onUpdateChamberStatus = onUpdateChamberStatus,
                            onAddBreak = onAddBreak,
                            onResumeEarly = onResumeEarly,
                            onExtendHours = onExtendHours,
                            onTogglePublishPhone = onTogglePublishPhone
                        )
                        FutureAvailabilityCard(
                            strings = strings,
                            doctor = doctor,
                            activeDateIso = activeDateIso,
                            futureDate = futureDate,
                            futureEndDate = futureEndDate,
                            futureStatus = futureStatus,
                            scheduleVisible = futureVisible,
                            isHolidayOrLeave = futureHolidayLeave,
                            onDateRangeSelected = { s, e ->
                                futureDate = s
                                futureEndDate = e
                            },
                            onStatusSelected = { futureStatus = it },
                            onVisibilityChanged = { futureVisible = it },
                            onHolidayLeaveChanged = { futureHolidayLeave = it },
                            onPublish = {
                                onSetScheduleVisibility(
                                    futureDate,
                                    futureEndDate,
                                    futureVisible,
                                    futureHolidayLeave,
                                    futureStatus,
                                    if (futureHolidayLeave) "Leave / Holiday" else ""
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddPatientDialog) {
        WalkInOrCounterBookingDialog(
            strings = strings,
            bookingType = BookingType.WALK_IN,
            onDismiss = { showAddPatientDialog = false },
            onSubmit = { name, mobile, village, owner, window, override ->
                onQuickAddPatient(BookingType.WALK_IN, name, mobile, village, owner, window, override)
            }
        )
    }
}

@Composable
private fun StatPill(label: String, value: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(12.dp)) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = fg)
            Text(label, style = MaterialTheme.typography.labelSmall, color = SecondaryInk)
        }
    }
}

@Composable
private fun CurrentAndNextConsultationCards(
    strings: AppStrings,
    currentPatient: Appointment?,
    nextPatient: Appointment?,
    isCompact: Boolean,
    onStartConsultation: (String) -> Unit,
    onCompleteConsultation: (String) -> Unit,
    onMarkAbsent: (String) -> Unit
) {
    ClinicSurfaceCard(containerColor = TealTint) {
        Text(strings.currentPatientLabel, style = MaterialTheme.typography.labelMedium, color = SecondaryInk)
        Spacer(modifier = Modifier.height(6.dp))
        if (currentPatient != null) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Q-${currentPatient.queueNumber} • ${currentPatient.patientName}",
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepTeal
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${strings.fullMobileLabel}: ${currentPatient.mobileNumber} • ${currentPatient.villagePlace}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DarkCharcoal
                )
                Spacer(modifier = Modifier.height(6.dp))
                DoctorPaymentSummaryChip(strings = strings, appt = currentPatient)
            }
            Spacer(modifier = Modifier.height(12.dp))
            if (isCompact) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onCompleteConsultation(currentPatient.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("doc_complete_consult_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.completeConsultationBtn)
                    }
                    OutlinedButton(
                        onClick = { onMarkAbsent(currentPatient.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("doc_mark_absent_btn")
                    ) {
                        Text(strings.markAbsentBtn)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { onCompleteConsultation(currentPatient.id) },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("doc_complete_consult_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.completeConsultationBtn)
                    }
                    OutlinedButton(
                        onClick = { onMarkAbsent(currentPatient.id) },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("doc_mark_absent_btn")
                    ) {
                        Text(strings.markAbsentBtn)
                    }
                }
            }
        } else {
            Text(strings.noActiveConsultation, style = MaterialTheme.typography.bodyLarge, color = DarkCharcoal)
            if (nextPatient != null) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onStartConsultation(nextPatient.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("doc_start_next_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("${strings.startConsultationBtn} (Q-${nextPatient.queueNumber})")
                }
            }
        }

        if (nextPatient != null) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = SubtleDivider)
            Spacer(modifier = Modifier.height(8.dp))
            Text(strings.nextPatientLabel, style = MaterialTheme.typography.labelMedium, color = SecondaryInk)
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Q-${nextPatient.queueNumber} • ${nextPatient.patientName}",
                        style = MaterialTheme.typography.titleSmall,
                        color = DeepTeal,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${strings.fullMobileLabel}: ${nextPatient.mobileNumber} • ${nextPatient.villagePlace}",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryInk
                    )
                }
                if (currentPatient != null) {
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = { onStartConsultation(nextPatient.id) },
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.startConsultationBtn)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoctorQuickControlsCard(
    strings: AppStrings,
    doctor: Doctor,
    onUpdateLocationStatus: (DoctorLocationStatus) -> Unit,
    onUpdateChamberStatus: (ChamberStatus, Int) -> Unit,
    onAddBreak: (Int) -> Unit,
    onResumeEarly: () -> Unit,
    onExtendHours: (Int) -> Unit,
    onTogglePublishPhone: (Boolean) -> Unit
) {
    ClinicSurfaceCard {
        Text(strings.locationStatusTitle, style = MaterialTheme.typography.titleSmall, color = DeepTeal)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DoctorLocationStatus.entries.forEach { loc ->
                val selected = doctor.locationStatus == loc
                FilterChip(
                    selected = selected,
                    onClick = { onUpdateLocationStatus(loc) },
                    label = { Text(strings.locationText(loc)) },
                    leadingIcon = {
                        Icon(
                            imageVector = when (loc) {
                                DoctorLocationStatus.IN_TOWN -> Icons.Filled.CheckCircle
                                DoctorLocationStatus.OUT_OF_STATION -> Icons.Filled.FlightTakeoff
                                DoctorLocationStatus.NOT_CONFIRMED -> Icons.Filled.HelpOutline
                            },
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("doc_loc_${loc.name}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = if (loc == DoctorLocationStatus.OUT_OF_STATION) CoralTint else SageTint
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Text(strings.chamberStatusTitle, style = MaterialTheme.typography.titleSmall, color = DeepTeal)
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ChamberStatus.entries.forEach { ch ->
                val selected = doctor.chamberStatus == ch
                FilterChip(
                    selected = selected,
                    onClick = {
                        onUpdateChamberStatus(ch, if (ch == ChamberStatus.DELAYED) 20 else 0)
                    },
                    label = { Text(strings.chamberText(ch)) },
                    leadingIcon = {
                        Icon(
                            imageVector = when (ch) {
                                ChamberStatus.IN_CHAMBER_ACTIVE -> Icons.Filled.CheckCircle
                                ChamberStatus.PAUSED_NOT_IN_CHAMBER -> Icons.Filled.PauseCircle
                                ChamberStatus.DELAYED -> Icons.Filled.Schedule
                            },
                            contentDescription = null,
                            tint = when (ch) {
                                ChamberStatus.IN_CHAMBER_ACTIVE -> MutedSage
                                ChamberStatus.PAUSED_NOT_IN_CHAMBER -> RestrainedCoral
                                ChamberStatus.DELAYED -> DelayAmber
                            },
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    modifier = Modifier.testTag("doc_chamber_${ch.name}"),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = when (ch) {
                            ChamberStatus.IN_CHAMBER_ACTIVE -> SageTint
                            ChamberStatus.PAUSED_NOT_IN_CHAMBER -> CoralTint
                            ChamberStatus.DELAYED -> AmberTint
                        }
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (doctor.chamberStatus == ChamberStatus.PAUSED_NOT_IN_CHAMBER) {
                Button(
                    onClick = onResumeEarly,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_resume_early_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.resumeEarlyBtn)
                }
            } else {
                OutlinedButton(
                    onClick = { onUpdateChamberStatus(ChamberStatus.PAUSED_NOT_IN_CHAMBER, 0) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_pause_btn")
                ) {
                    Icon(Icons.Filled.PauseCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.pauseClinicBtn)
                }
            }
            OutlinedButton(
                onClick = { onAddBreak(15) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_break_btn")
            ) {
                Icon(Icons.Filled.Coffee, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.addBreakBtn)
            }
            OutlinedButton(
                onClick = { onExtendHours(30) },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_extend_btn")
            ) {
                Icon(Icons.Filled.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(strings.extendHoursBtn)
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = SubtleDivider)
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(strings.doctorContactVisibleLabel, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = doctor.publishContactToPatients,
                onCheckedChange = onTogglePublishPhone
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoctorWaitingListCard(
    strings: AppStrings,
    waitingQueue: List<Appointment>,
    hasActiveConsult: Boolean,
    onStartConsultation: (String) -> Unit,
    onToggleEmergency: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val filteredQueue = remember(waitingQueue, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) waitingQueue
        else waitingQueue.filter {
            it.patientName.lowercase().contains(q) ||
                it.mobileNumber.contains(q) ||
                it.villagePlace.lowercase().contains(q) ||
                it.bookingRef.lowercase().contains(q)
        }
    }

    ClinicSurfaceCard {
        Text("${strings.waitingCountLabel} (${waitingQueue.size})", style = MaterialTheme.typography.titleMedium, color = DeepTeal)
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            label = { Text(strings.enterRefOrMobileHint) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("doc_queue_search")
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (filteredQueue.isEmpty()) {
            Text(strings.noBookingsFound, style = MaterialTheme.typography.bodyMedium, color = SecondaryInk)
        } else {
            filteredQueue.forEach { appt ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    color = if (appt.isEmergencyPriority) CoralTint else PureWhite,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SubtleDivider)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        "Q-${appt.queueNumber}",
                                        fontWeight = FontWeight.Bold,
                                        color = DeepTeal,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    Text(
                                        appt.patientName,
                                        fontWeight = FontWeight.SemiBold,
                                        color = DarkCharcoal,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    if (appt.isEmergencyPriority) {
                                        Surface(
                                            color = RestrainedCoral,
                                            shape = RoundedCornerShape(6.dp),
                                            modifier = Modifier.align(Alignment.CenterVertically)
                                        ) {
                                            Text(
                                                strings.emergencyBadge,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PureWhite,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${strings.fullMobileLabel}: ${appt.mobileNumber} • ${appt.villagePlace}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DarkCharcoal
                                )
                                Text(
                                    text = "${strings.bookingTypeText(appt.bookingType)} • ~${QueueCalculator.formatMinutesToClock(appt.estimatedConsultMinutes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryInk
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        DoctorPaymentSummaryChip(strings = strings, appt = appt)
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onToggleEmergency(appt.id) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("btn_emergency_${appt.id}")
                            ) {
                                Icon(Icons.Filled.PriorityHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.markEmergencyBtn)
                            }
                            if (!hasActiveConsult) {
                                Button(
                                    onClick = { onStartConsultation(appt.id) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                                ) {
                                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.startConsultationBtn)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DoctorPaymentSummaryChip(strings: AppStrings, appt: Appointment) {
    val isPaid = appt.paymentState == PaymentState.COLLECTED || appt.paymentState == PaymentState.VERIFIED
    val bg = when {
        isPaid -> SageTint
        appt.paymentState == PaymentState.BALANCE_DUE -> AmberTint
        else -> TealTint
    }
    val fg = when {
        isPaid -> MutedSage
        appt.paymentState == PaymentState.BALANCE_DUE -> DelayAmber
        else -> DeepTeal
    }
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Text(
            text = "${strings.paymentStateText(appt.paymentState)} (${strings.paymentModeText(appt.paymentMode)}) • ${strings.pdfColTokenPaid}: ₹${appt.tokenPaid} • ${strings.pdfColBalanceDue}: ₹${appt.balanceDue}",
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FutureAvailabilityCard(
    strings: AppStrings,
    doctor: Doctor,
    activeDateIso: String,
    futureDate: String,
    futureEndDate: String,
    futureStatus: DoctorLocationStatus,
    scheduleVisible: Boolean,
    isHolidayOrLeave: Boolean,
    onDateRangeSelected: (String, String) -> Unit,
    onStatusSelected: (DoctorLocationStatus) -> Unit,
    onVisibilityChanged: (Boolean) -> Unit,
    onHolidayLeaveChanged: (Boolean) -> Unit,
    onPublish: () -> Unit
) {
    val tomorrowIso = remember(activeDateIso) { addDaysIso(activeDateIso, 1) }
    val rangeStartIso = remember(activeDateIso) { addDaysIso(activeDateIso, 2) }
    val rangeEndIso = remember(activeDateIso) { addDaysIso(activeDateIso, 4) }

    ClinicSurfaceCard {
        Text(strings.manageFutureDatesTitle, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
        Spacer(modifier = Modifier.height(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = futureDate == activeDateIso && futureEndDate == activeDateIso,
                onClick = { onDateRangeSelected(activeDateIso, activeDateIso) },
                label = { Text(activeDateIso) }
            )
            FilterChip(
                selected = futureDate == tomorrowIso && futureEndDate == tomorrowIso,
                onClick = { onDateRangeSelected(tomorrowIso, tomorrowIso) },
                label = { Text(tomorrowIso) }
            )
            FilterChip(
                selected = futureDate == rangeStartIso && futureEndDate == rangeEndIso,
                onClick = { onDateRangeSelected(rangeStartIso, rangeEndIso) },
                label = { Text("$rangeStartIso .. ${rangeEndIso.takeLast(2)}") }
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DoctorLocationStatus.entries.forEach { st ->
                FilterChip(
                    selected = futureStatus == st,
                    onClick = { onStatusSelected(st) },
                    label = { Text(strings.locationText(st)) }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(strings.scheduleVisibilityLabel, style = MaterialTheme.typography.bodyMedium, color = DeepTeal)
                Text(
                    text = if (scheduleVisible) strings.scheduleVisibleOn else strings.scheduleVisibleOff,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (scheduleVisible) MutedSage else RestrainedCoral
                )
            }
            Switch(
                checked = scheduleVisible,
                onCheckedChange = onVisibilityChanged,
                modifier = Modifier.testTag("doc_schedule_visibility_switch")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(strings.markHolidayLeaveLabel, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Switch(
                checked = isHolidayOrLeave,
                onCheckedChange = onHolidayLeaveChanged,
                modifier = Modifier.testTag("doc_holiday_leave_switch")
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onPublish,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("doc_publish_visibility_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
        ) {
            Text(strings.applyVisibilityRangeBtn)
        }
        if (doctor.visibilityRanges.isNotEmpty() || doctor.futureLocationOverrides.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            doctor.visibilityRanges.forEach { rng ->
                Text(
                    text = "${rng.startDateIso}..${rng.endDateIso}: ${if (rng.scheduleVisible) strings.scheduleVisibleOn else strings.scheduleVisibleOff}${if (rng.isHolidayOrLeave) " • ${strings.markHolidayLeaveLabel}" else ""}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryInk
                )
            }
            doctor.futureLocationOverrides.forEach { ov ->
                Text(
                    text = "${ov.dateIso}: ${strings.locationText(ov.locationStatus)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryInk
                )
            }
        }
    }
}

private fun addDaysIso(baseDateIso: String, days: Int): String {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val parsed = sdf.parse(baseDateIso) ?: return baseDateIso
        val cal = Calendar.getInstance().apply {
            time = parsed
            add(Calendar.DAY_OF_MONTH, days)
        }
        sdf.format(cal.time)
    } catch (_: Exception) {
        baseDateIso
    }
}
