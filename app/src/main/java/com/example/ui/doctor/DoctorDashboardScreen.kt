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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PriorityHigh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Timer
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import android.app.DatePickerDialog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.AlertDeliveryStatus
import com.example.domain.model.Appointment
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.BookingType
import com.example.domain.model.ChamberStatus
import com.example.domain.model.Doctor
import com.example.domain.model.DoctorLocationStatus
import com.example.domain.model.Hospital
import com.example.domain.model.PaymentState
import com.example.domain.model.PhoneOwner
import com.example.domain.model.QueueAlertLog
import com.example.domain.model.QueueStatus
import com.example.i18n.AppStrings
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.DoctorStatusSummaryRow
import com.example.ui.components.QueueTimingEditDialog
import com.example.ui.components.WalkInOrCounterBookingDialog
import com.example.ui.theme.AmberTint
import com.example.ui.theme.BrassTint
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoctorDashboardScreen(
    strings: AppStrings,
    hospital: Hospital?,
    doctor: Doctor?,
    activeDateIso: String,
    appointments: List<Appointment>,
    calendarPatientCounts: Map<String, Int> = emptyMap(),
    onSelectCalendarDate: (String) -> Unit = {},
    signedInStaffName: String = "",
    bannerMessage: String? = null,
    queueAlertLogs: List<QueueAlertLog> = emptyList(),
    onDismissBanner: () -> Unit = {},
    onLogout: () -> Unit = {},
    onOpenClinicSettings: (() -> Unit)? = null,
    onQuickAddPatient: (
        bookingType: BookingType,
        name: String,
        mobile: String,
        village: String,
        owner: PhoneOwner,
        window: ArrivalWindow,
        override: Boolean,
        onResult: (Result<Appointment>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, onResult ->
        onResult(Result.failure(IllegalStateException("Not configured")))
    },
    onStartConsultation: (String) -> Unit,
    onCompleteConsultation: (String) -> Unit,
    onMarkAbsent: (String) -> Unit,
    onMarkPatientReturnedPriority: (String) -> Unit = {},
    onToggleEmergency: (String) -> Unit,
    onUpdateQueueAndTiming: (appointmentId: String, newQueueNumber: Int?, newIssuedTiming: String) -> Unit = { _, _, _ -> },
    onRetryPendingAlerts: () -> Unit = {},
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
        .sortedWith(compareByDescending<Appointment> { it.isPriorityReturn }.thenByDescending { it.isEmergencyPriority }.thenBy { it.queueNumber })
    val nextPatient = waitingQueue.firstOrNull()
    val nextThreeEligible = remember(appointments) {
        QueueCalculator.selectNextEligibleForAlert(appointments, 3)
    }
    val completedHistory = remember(appointments) {
        appointments
            .filter { it.status == QueueStatus.COMPLETED }
            .sortedByDescending { it.consultEndedAtMs }
    }
    val completedCount = completedHistory.size
    val absentPatients = appointments.filter { it.status == QueueStatus.ABSENT }.sortedBy { it.queueNumber }

    var outOfStationFromDate by remember(activeDateIso) { mutableStateOf<String?>(null) }
    var availableAgainFromDate by remember(activeDateIso) { mutableStateOf<String?>(null) }
    var showAddPatientDialog by remember { mutableStateOf(false) }
    var showCalendarPicker by remember { mutableStateOf(false) }

    if (showCalendarPicker && doctor != null && hospital != null) {
        val calendar = Calendar.getInstance()
        val parts = activeDateIso.split("-")
        if (parts.size == 3) calendar.set(
            parts[0].toIntOrNull() ?: calendar.get(Calendar.YEAR),
            (parts[1].toIntOrNull() ?: 1) - 1,
            parts[2].toIntOrNull() ?: 1
        )
        DatePickerDialog(
            LocalContext.current,
            { _, year, month, day ->
                onSelectCalendarDate(String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, day))
                showCalendarPicker = false
            },
            calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH), calendar.get(Calendar.DAY_OF_MONTH)
        ).apply { setOnDismissListener { showCalendarPicker = false } }.show()
    }
    var editingTimingApptId by remember { mutableStateOf<String?>(null) }
    val editingTimingAppt = appointments.firstOrNull { it.id == editingTimingApptId }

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
                    if (absentPatients.isNotEmpty()) {
                        ClinicSurfaceCard {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Missed turn — patients on hold", fontWeight = FontWeight.Bold, color = DarkCharcoal)
                                absentPatients.forEach { absent ->
                                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Q-${absent.queueNumber} · ${absent.patientName}", fontWeight = FontWeight.SemiBold)
                                            Text(absent.mobileNumber, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                        }
                                        OutlinedButton(onClick = { onMarkPatientReturnedPriority(absent.id) }, modifier = Modifier.defaultMinSize(minHeight = 44.dp)) {
                                            Text("Returned — priority")
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (bannerMessage != null) {
                        ClinicSurfaceCard(containerColor = AmberTint) {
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

                    // Top Summary Header (responsive stacking on phones)
                    ClinicSurfaceCard {
                        if (isCompactWidth) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Column {
                                    Text(strings.doctorDashboardTitle, style = MaterialTheme.typography.labelMedium, color = MutedSage)
                                    Text(doctor.name, style = MaterialTheme.typography.titleLarge, color = DeepTeal)
                                    Text("${hospital.name} • $activeDateIso", style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                    TextButton(onClick = { showCalendarPicker = true }) {
                                        Text("Calendar • ${calendarPatientCounts[activeDateIso] ?: 0} booked")
                                    }
                                    val monthCalendar = remember(activeDateIso) {
                                        Calendar.getInstance().apply {
                                            val dateParts = activeDateIso.split("-")
                                            if (dateParts.size == 3) set(
                                                dateParts[0].toIntOrNull() ?: get(Calendar.YEAR),
                                                (dateParts[1].toIntOrNull() ?: 1) - 1,
                                                1
                                            )
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        for (day in 1..monthCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)) {
                                            val dateKey = String.format(
                                                Locale.US, "%04d-%02d-%02d",
                                                monthCalendar.get(Calendar.YEAR),
                                                monthCalendar.get(Calendar.MONTH) + 1,
                                                day
                                            )
                                            OutlinedButton(
                                                onClick = { onSelectCalendarDate(dateKey) },
                                                contentPadding = PaddingValues(horizontal = 5.dp, vertical = 2.dp),
                                                modifier = Modifier.defaultMinSize(minWidth = 38.dp, minHeight = 42.dp)
                                            ) {
                                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                    Text("$day", style = MaterialTheme.typography.labelSmall)
                                                    Text(
                                                        "${calendarPatientCounts[dateKey] ?: 0}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = DeepTeal
                                                    )
                                                }
                                            }
                                        }
                                    }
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
                                NextThreeAlertsCard(
                                    strings = strings,
                                    nextThree = nextThreeEligible,
                                    appointments = appointments,
                                    alertLogs = queueAlertLogs,
                                    onRetryPendingAlerts = onRetryPendingAlerts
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
                                    defaultSessionName = hospital.activeSessionName,
                                    waitingQueue = waitingQueue,
                                    hasActiveConsult = currentPatient != null,
                                    onStartConsultation = onStartConsultation,
                                    onToggleEmergency = onToggleEmergency,
                                    onEditTiming = { editingTimingApptId = it.id }
                                )
                                ConsultationHistoryCard(
                                    strings = strings,
                                    completedHistory = completedHistory
                                )
                                FutureAvailabilityCard(
                                    strings = strings,
                                    doctor = doctor,
                                    activeDateIso = activeDateIso,
                                    outOfStationFromDate = outOfStationFromDate,
                                    availableFromDate = availableAgainFromDate,
                                    onOutOfStationFromDateSelected = { outOfStationFromDate = it },
                                    onAvailableFromDateSelected = { availableAgainFromDate = it },
                                    onPublish = {
                                        val start = outOfStationFromDate
                                        val returnDate = availableAgainFromDate
                                        if (start != null && returnDate != null && returnDate > start) {
                                            onSetScheduleVisibility(
                                                start,
                                                addDaysIso(returnDate, -1),
                                                false,
                                                true,
                                                DoctorLocationStatus.OUT_OF_STATION,
                                                "Doctor out of station"
                                            )
                                            onSetScheduleVisibility(
                                                returnDate,
                                                availabilityRangeEndDate(returnDate),
                                                true,
                                                false,
                                                DoctorLocationStatus.IN_TOWN,
                                                "Doctor returned to clinic"
                                            )
                                            outOfStationFromDate = null
                                            availableAgainFromDate = null
                                        }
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
                        NextThreeAlertsCard(
                            strings = strings,
                            nextThree = nextThreeEligible,
                            appointments = appointments,
                            alertLogs = queueAlertLogs,
                            onRetryPendingAlerts = onRetryPendingAlerts
                        )
                        DoctorWaitingListCard(
                            strings = strings,
                            defaultSessionName = hospital.activeSessionName,
                            waitingQueue = waitingQueue,
                            hasActiveConsult = currentPatient != null,
                            onStartConsultation = onStartConsultation,
                            onToggleEmergency = onToggleEmergency,
                            onEditTiming = { editingTimingApptId = it.id }
                        )
                        ConsultationHistoryCard(
                            strings = strings,
                            completedHistory = completedHistory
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
                                    outOfStationFromDate = outOfStationFromDate,
                                    availableFromDate = availableAgainFromDate,
                                    onOutOfStationFromDateSelected = { outOfStationFromDate = it },
                                    onAvailableFromDateSelected = { availableAgainFromDate = it },
                                    onPublish = {
                                        val start = outOfStationFromDate
                                        val returnDate = availableAgainFromDate
                                        if (start != null && returnDate != null && returnDate > start) {
                                            onSetScheduleVisibility(
                                                start,
                                                addDaysIso(returnDate, -1),
                                                false,
                                                true,
                                                DoctorLocationStatus.OUT_OF_STATION,
                                                "Doctor out of station"
                                            )
                                            onSetScheduleVisibility(
                                                returnDate,
                                                availabilityRangeEndDate(returnDate),
                                                true,
                                                false,
                                                DoctorLocationStatus.IN_TOWN,
                                                "Doctor returned to clinic"
                                            )
                                            outOfStationFromDate = null
                                            availableAgainFromDate = null
                                        }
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
            onSubmit = { name, mobile, village, owner, window, override, onResult ->
                onQuickAddPatient(BookingType.WALK_IN, name, mobile, village, owner, window, override, onResult)
            }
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
    var nowMs by remember(currentPatient?.id, currentPatient?.consultStartedAtMs) {
        mutableLongStateOf(System.currentTimeMillis())
    }
    LaunchedEffect(currentPatient?.id, currentPatient?.consultStartedAtMs) {
        val startedAt = currentPatient?.consultStartedAtMs ?: 0L
        if (currentPatient != null && startedAt > 0L) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    ClinicSurfaceCard(containerColor = TealTint) {
        Text(strings.currentPatientLabel, style = MaterialTheme.typography.labelMedium, color = SecondaryInk)
        Spacer(modifier = Modifier.height(6.dp))
        if (currentPatient != null) {
            val elapsedSeconds = if (currentPatient.consultStartedAtMs > 0L) {
                ((nowMs - currentPatient.consultStartedAtMs).coerceAtLeast(0L) / 1000L).toInt()
            } else {
                0
            }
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
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    color = PureWhite,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, DeepTeal.copy(alpha = 0.25f)),
                    modifier = Modifier.testTag("doc_consult_elapsed_timer")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Timer,
                                contentDescription = strings.elapsedConsultTimerLabel,
                                tint = DeepTeal,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = strings.elapsedConsultTimerLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryInk
                                )
                                if (currentPatient.consultStartedAtMs > 0L) {
                                    Text(
                                        text = "${strings.startedAtLabel}: ${formatEpochClock(currentPatient.consultStartedAtMs)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryInk
                                    )
                                }
                            }
                        }
                        Text(
                            text = QueueCalculator.formatDuration(elapsedSeconds),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = DeepTeal
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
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
            Spacer(modifier = Modifier.height(2.dp))
            Text(strings.timerNotStartedNotice, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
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
            Column(modifier = Modifier.fillMaxWidth()) {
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
                if (currentPatient != null) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.errActiveConsultExists,
                        style = MaterialTheme.typography.labelSmall,
                        color = DelayAmber
                    )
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
                                ChamberStatus.NOT_CONFIRMED -> Icons.Filled.HelpOutline
                            },
                            contentDescription = null,
                            tint = when (ch) {
                                ChamberStatus.IN_CHAMBER_ACTIVE -> MutedSage
                                ChamberStatus.PAUSED_NOT_IN_CHAMBER -> RestrainedCoral
                                ChamberStatus.DELAYED -> DelayAmber
                                ChamberStatus.NOT_CONFIRMED -> SecondaryInk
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
                            ChamberStatus.NOT_CONFIRMED -> BrassTint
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
    defaultSessionName: String,
    waitingQueue: List<Appointment>,
    hasActiveConsult: Boolean,
    onStartConsultation: (String) -> Unit,
    onToggleEmergency: (String) -> Unit,
    onEditTiming: (Appointment) -> Unit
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
                val issuedTiming = appt.issuedTimingDisplay.ifBlank {
                    appt.sessionName.ifBlank { defaultSessionName }
                }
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
                                    if (appt.alertStatus != AlertDeliveryStatus.NONE) {
                                        AlertDeliveryBadge(strings, appt.alertStatus)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${strings.fullMobileLabel}: ${appt.mobileNumber} • ${appt.villagePlace}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = DarkCharcoal
                                )
                                Text(
                                    text = "${strings.hospitalIssuedTimingLabel}: $issuedTiming • ~${QueueCalculator.formatMinutesToClock(appt.estimatedConsultMinutes)}",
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
                            OutlinedButton(
                                onClick = { onEditTiming(appt) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_edit_timing_${appt.id}")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.editQueueTimingBtn)
                            }
                            if (!hasActiveConsult) {
                                Button(
                                    onClick = { onStartConsultation(appt.id) },
                                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_start_${appt.id}"),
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
private fun AlertDeliveryBadge(strings: AppStrings, status: AlertDeliveryStatus) {
    val (bg, fg) = when (status) {
        AlertDeliveryStatus.DELIVERED -> SageTint to MutedSage
        AlertDeliveryStatus.SENT -> TealTint to DeepTeal
        AlertDeliveryStatus.QUEUED_RETRY -> AmberTint to DelayAmber
        AlertDeliveryStatus.NONE -> BrassTint to SecondaryInk
    }
    Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
        Text(
            text = strings.alertStatusText(status),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun NextThreeAlertsCard(
    strings: AppStrings,
    nextThree: List<Appointment>,
    appointments: List<Appointment>,
    alertLogs: List<QueueAlertLog>,
    onRetryPendingAlerts: () -> Unit
) {
    val queuedCount = appointments.count { it.alertStatus == AlertDeliveryStatus.QUEUED_RETRY } +
        alertLogs.count { it.status == AlertDeliveryStatus.QUEUED_RETRY }
    ClinicSurfaceCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = DeepTeal,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = strings.nextThreeAlertsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = DeepTeal
                )
            }
            if (queuedCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onRetryPendingAlerts,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("doc_retry_alerts_btn")
                ) {
                    Text(strings.retryPendingAlertsBtn)
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Surface(color = TealTint, shape = RoundedCornerShape(10.dp)) {
            Text(
                text = strings.kannadaAlertMessageDisplay,
                style = MaterialTheme.typography.bodySmall,
                color = DeepTeal,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(10.dp)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        if (nextThree.isEmpty()) {
            Text(strings.noBookingsFound, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
        } else {
            nextThree.forEach { appt ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Q-${appt.queueNumber} • ${appt.patientName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = DarkCharcoal
                        )
                        if (appt.lastAlertedAtDisplay.isNotBlank()) {
                            Text(
                                text = appt.lastAlertedAtDisplay,
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryInk
                            )
                        }
                    }
                    AlertDeliveryBadge(strings, appt.alertStatus)
                }
            }
        }
    }
}

@Composable
private fun ConsultationHistoryCard(
    strings: AppStrings,
    completedHistory: List<Appointment>
) {
    ClinicSurfaceCard {
        Text(
            text = "${strings.consultationHistoryTitle} (${completedHistory.size})",
            style = MaterialTheme.typography.titleMedium,
            color = DeepTeal
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (completedHistory.isEmpty()) {
            Text(strings.noBookingsFound, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
        } else {
            completedHistory.take(8).forEach { appt ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp),
                    color = SageTint.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Q-${appt.queueNumber} • ${appt.patientName}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = DarkCharcoal
                            )
                            val startStr = if (appt.consultStartedAtMs > 0L) formatEpochClock(appt.consultStartedAtMs) else "-"
                            val endStr = if (appt.consultEndedAtMs > 0L) formatEpochClock(appt.consultEndedAtMs) else "-"
                            Text(
                                text = "${strings.startedAtLabel}: $startStr • ${strings.endedAtLabel}: $endStr",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryInk
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(color = PureWhite, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = "${strings.consultDurationLabel}: ${QueueCalculator.formatDuration(appt.actualConsultDurationSeconds)}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = DeepTeal,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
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

@Composable
private fun FutureAvailabilityCard(
    strings: AppStrings,
    doctor: Doctor,
    activeDateIso: String,
    outOfStationFromDate: String?,
    availableFromDate: String?,
    onOutOfStationFromDateSelected: (String?) -> Unit,
    onAvailableFromDateSelected: (String?) -> Unit,
    onPublish: () -> Unit
) {
    val context = LocalContext.current

    fun showDatePicker(
        initialDateIso: String,
        minimumDateIso: String,
        onPicked: (String) -> Unit
    ) {
        val initial = initialDateIso.split("-").mapNotNull { it.toIntOrNull() }
        val minimum = minimumDateIso.split("-").mapNotNull { it.toIntOrNull() }
        val year = initial.getOrNull(0) ?: Calendar.getInstance().get(Calendar.YEAR)
        val month = (initial.getOrNull(1) ?: 1) - 1
        val day = initial.getOrNull(2) ?: 1
        DatePickerDialog(context, { _, y, m, d ->
            onPicked(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d))
        }, year, month, day).apply {
            if (minimum.size == 3) {
                val minDate = Calendar.getInstance().apply {
                    set(minimum[0], minimum[1] - 1, minimum[2], 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                datePicker.minDate = minDate.timeInMillis
            }
        }.show()
    }

    val validReturnDate = outOfStationFromDate != null &&
        availableFromDate != null && availableFromDate > outOfStationFromDate

    ClinicSurfaceCard {
        Text(strings.manageFutureDatesTitle, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            "For an out-of-station visit, set the departure date and the date you will return to the clinic.",
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryInk
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                showDatePicker(outOfStationFromDate ?: activeDateIso, activeDateIso, onOutOfStationFromDateSelected)
            },
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("doc_unavailable_date_picker")
        ) {
            Icon(Icons.Filled.Schedule, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(outOfStationFromDate?.let { "Out of station from: $it" } ?: "Select departure date")
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                val minimum = outOfStationFromDate ?: activeDateIso
                showDatePicker(availableFromDate ?: minimum, minimum, onAvailableFromDateSelected)
            },
            enabled = outOfStationFromDate != null,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("doc_available_again_date_picker")
        ) {
            Text(availableFromDate?.let { "Return to clinic: $it" } ?: "Select return-to-clinic date")
        }
        if (outOfStationFromDate != null && availableFromDate != null && !validReturnDate) {
            Text(
                "Return date must be after the departure date.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFB3261E)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            onClick = onPublish,
            enabled = validReturnDate,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("doc_publish_visibility_btn"),
            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
        ) {
            Text("Save out-of-station period")
        }
    }
}

private fun availabilityRangeEndDate(startDateIso: String): String {
    val parts = startDateIso.split("-").mapNotNull { it.toIntOrNull() }
    if (parts.size != 3) return startDateIso
    val end = Calendar.getInstance().apply {
        set(parts[0], parts[1] - 1, parts[2], 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_YEAR, 365)
    }
    return String.format(
        Locale.US,
        "%04d-%02d-%02d",
        end.get(Calendar.YEAR),
        end.get(Calendar.MONTH) + 1,
        end.get(Calendar.DAY_OF_MONTH)
    )
}

private fun formatEpochClock(epochMs: Long): String {
    if (epochMs <= 0L) return "-"
    return try {
        SimpleDateFormat("hh:mm a", Locale.US).format(Date(epochMs))
    } catch (_: Exception) {
        "-"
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
