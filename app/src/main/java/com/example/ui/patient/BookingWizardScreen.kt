package com.example.ui.patient

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OfflineDraftSavedException
import com.example.domain.logic.BookingValidator
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.Appointment
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.ChamberStatus
import com.example.domain.model.Doctor
import com.example.domain.model.DoctorLocationStatus
import com.example.domain.model.Hospital
import com.example.domain.model.PhoneOwner
import com.example.i18n.AppStrings
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.DoctorStatusSummaryRow
import com.example.ui.components.QrCodeCard
import com.example.ui.components.WarningBanner
import com.example.ui.theme.BrassTint
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedSage
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SageTint
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.SubtleDivider
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BookingWizardScreen(
    strings: AppStrings,
    hospitals: List<Hospital>,
    doctors: List<Doctor>,
    activeHospital: Hospital?,
    activeDateIso: String,
    existingAppointments: List<Appointment>,
    onSelectHospital: (String) -> Unit,
    onSubmitBookingAsync: (
        hospitalId: String,
        doctorId: String,
        dateIso: String,
        arrivalWindow: ArrivalWindow,
        patientName: String,
        mobileNumber: String,
        phoneOwner: PhoneOwner,
        villagePlace: String,
        payTokenViaUpi: Boolean,
        onResult: (Result<Appointment>) -> Unit
    ) -> Unit,
    onBookingConfirmed: (Appointment) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Streamlined 3-step flow:
    // Step 1: Clinic/Doctor Status + Date & Arrival Window
    // Step 2: Patient Details
    // Step 3: Review & Payment
    var step by remember { mutableIntStateOf(1) }
    var selectedHospitalId by remember(activeHospital?.id) {
        mutableStateOf(activeHospital?.id ?: hospitals.firstOrNull()?.id.orEmpty())
    }
    val selectedHospital = hospitals.firstOrNull { it.id == selectedHospitalId } ?: hospitals.firstOrNull()
    val selectedDoctor = doctors.firstOrNull { it.hospitalId == selectedHospital?.id } ?: doctors.firstOrNull()

    val context = LocalContext.current
    val dateOptions = remember { buildUpcomingDates() }
    var selectedDateIso by remember { mutableStateOf(todayIndiaDateIso()) }
    val selectedDateAvailability = selectedDoctor?.visibilityRanges?.firstOrNull {
        selectedDateIso >= it.startDateIso && selectedDateIso <= it.endDateIso
    }
    val isSelectedDateSunday = remember(selectedDateIso) {
        runCatching {
            val parts = selectedDateIso.split("-").map { it.toInt() }
            parts.size == 3 && Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
                set(parts[0], parts[1] - 1, parts[2], 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
        }.getOrDefault(false)
    }
    val sundayDateOverride = selectedDateAvailability?.let {
        it.scheduleVisible && !it.isHolidayOrLeave && it.blockedReason.contains("Receptionist marked Sunday as working", ignoreCase = true)
    } == true
    val clinicClosedForSelectedDate = (isSelectedDateSunday &&
        selectedDoctor?.sundayWorking != true && !sundayDateOverride) ||
        selectedDateAvailability?.blockedReason?.contains("Clinic closed by receptionist", ignoreCase = true) == true
    val displayedLocationStatus = selectedDateAvailability?.locationStatus
        ?: selectedDoctor?.futureLocationOverrides?.firstOrNull { it.dateIso == selectedDateIso }?.locationStatus
        ?: selectedDoctor?.locationStatus ?: DoctorLocationStatus.NOT_CONFIRMED
    val displayedChamberStatus = selectedDateAvailability?.chamberStatus
        ?: selectedDoctor?.chamberStatus ?: ChamberStatus.NOT_CONFIRMED
    var selectedWindow by remember { mutableStateOf(ArrivalWindow.MORNING_LATE) }

    var patientName by remember { mutableStateOf("") }
    var mobileNumber by remember { mutableStateOf("") }
    var villagePlace by remember { mutableStateOf("") }
    var phoneOwner by remember { mutableStateOf(PhoneOwner.PATIENT_OWN) }
    var payTokenViaUpi by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    BackHandler {
        if (step > 1) {
            step -= 1
            validationError = null
        } else {
            onBack()
        }
    }

    val stepTitle = when (step) {
        1 -> strings.step3DateArrivalWindow
        2 -> strings.step4PatientDetails
        else -> strings.step5ReviewConfirm
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompactPhone = maxWidth < 380.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Streamlined 3-step Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (step > 1) {
                                    step -= 1
                                    validationError = null
                                } else {
                                    onBack()
                                }
                            },
                            modifier = Modifier
                                .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                .testTag("booking_back_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = strings.backLabel,
                                tint = DeepTeal
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.bookingStepPrefix} $step / 3",
                                style = MaterialTheme.typography.labelMedium,
                                color = MutedSage,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stepTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepTeal
                            )
                        }
                    }
                    LinearProgressIndicator(
                        progress = { step / 3f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = MutedSage,
                        trackColor = SubtleDivider
                    )

                    when (step) {
                        1 -> {
                            // Optional clinic selector chips only when > 1 clinic exists
                            if (hospitals.size > 1) {
                                ClinicSurfaceCard {
                                    Text(
                                        text = strings.step1SelectHospital,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DeepTeal
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        hospitals.forEach { hosp ->
                                            FilterChip(
                                                selected = hosp.id == selectedHospitalId,
                                                onClick = {
                                                    selectedHospitalId = hosp.id
                                                    onSelectHospital(hosp.id)
                                                },
                                                label = { Text(hosp.name) },
                                                modifier = Modifier.testTag("select_hospital_${hosp.id}")
                                            )
                                        }
                                    }
                                }
                            }

                            if (selectedHospital != null && selectedDoctor != null) {
                                ClinicSurfaceCard {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_doctor_avatar),
                                            contentDescription = selectedDoctor.name,
                                            modifier = Modifier
                                                .size(56.dp)
                                                .clip(CircleShape),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = selectedDoctor.name,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = DeepTeal
                                            )
                                            Text(
                                                text = "${selectedDoctor.qualification} • ${selectedDoctor.speciality}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SecondaryInk
                                            )
                                            Text(
                                                text = "${selectedHospital.name} • ${selectedHospital.branchPlace}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = DarkCharcoal
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    HorizontalDivider(color = SubtleDivider)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = strings.consultationFeeLabel,
                                            color = SecondaryInk,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "₹${selectedHospital.consultationFee}",
                                            fontWeight = FontWeight.Bold,
                                            color = DeepTeal
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Phone, contentDescription = null, tint = SecondaryInk, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(selectedHospital.contactNumber, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (selectedDoctor.publishContactToPatients && selectedDoctor.publishedContactNumber.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "${strings.roleDoctor}: ${selectedDoctor.publishedContactNumber}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedSage
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Surface(
                                        color = if (clinicClosedForSelectedDate) BrassTint else SageTint,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                            Text(
                                                text = if (clinicClosedForSelectedDate) {
                                                    "Hospital: Closed — Sunday clinic holiday"
                                                } else {
                                                    "Hospital: Open"
                                                },
                                                color = DeepTeal,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(modifier = Modifier.height(4.dp))
                                            val consultationLabel = when {
                                                selectedDateIso == activeDateIso && selectedDoctor.currentlyConsulting -> "In Consultation"
                                                displayedChamberStatus == ChamberStatus.IN_CHAMBER_ACTIVE -> "Available"
                                                displayedChamberStatus == ChamberStatus.DELAYED -> "Delayed"
                                                displayedChamberStatus == ChamberStatus.PAUSED_NOT_IN_CHAMBER -> "Not Available"
                                                else -> "Not Confirmed"
                                            }
                                            Text(
                                                text = "Consultation: $consultationLabel",
                                                color = SecondaryInk,
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    DoctorStatusSummaryRow(
                                        locationStatus = displayedLocationStatus,
                                        chamberStatus = displayedChamberStatus,
                                        strings = strings
                                    )
                                }

                                if (selectedDateAvailability?.scheduleVisible == false || (selectedDateAvailability == null && !selectedDoctor.scheduleVisible)) {
                                    WarningBanner(message = strings.errScheduleVisibilityOff, isError = true)
                                }
                                if (selectedDateAvailability?.isHolidayOrLeave == true || (selectedDateAvailability == null && selectedDoctor.isHolidayOrLeave)) {
                                    WarningBanner(message = strings.errDoctorOnLeave, isError = true)
                                }
                                if (displayedLocationStatus == DoctorLocationStatus.OUT_OF_STATION) {
                                    WarningBanner(message = strings.outOfStationBookingWarning, isError = true)
                                }
                                if (displayedChamberStatus == ChamberStatus.PAUSED_NOT_IN_CHAMBER) {
                                    WarningBanner(message = strings.pausedBookingWarning, isError = true)
                                }
                                if (displayedChamberStatus == ChamberStatus.DELAYED) {
                                    WarningBanner(message = strings.delayedNoticeBanner, isError = false)
                                }

                                // Date & Preferred Arrival Window
                                ClinicSurfaceCard {
                                    Text(
                                        text = strings.selectDateLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DeepTeal
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        dateOptions.forEach { dateIso ->
                                            val isSelected = selectedDateIso == dateIso
                                            Surface(
                                                modifier = Modifier
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("date_option_$dateIso")
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { selectedDateIso = dateIso },
                                                color = if (isSelected) DeepTeal else PureWhite,
                                                border = BorderStroke(1.dp, if (isSelected) DeepTeal else SubtleDivider),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text(
                                                    text = formatCompactDateLabel(dateIso),
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = if (isSelected) PureWhite else DarkCharcoal,
                                                    maxLines = 1,
                                                    modifier = Modifier.padding(vertical = 12.dp, horizontal = 14.dp)
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = {
                                            val initial = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"))
                                            val parts = selectedDateIso.split("-").mapNotNull { it.toIntOrNull() }
                                            val year = parts.getOrNull(0) ?: initial.get(Calendar.YEAR)
                                            val month = (parts.getOrNull(1) ?: (initial.get(Calendar.MONTH) + 1)) - 1
                                            val day = parts.getOrNull(2) ?: initial.get(Calendar.DAY_OF_MONTH)
                                            DatePickerDialog(
                                                context,
                                                { _, chosenYear, chosenMonth, chosenDay ->
                                                    val chosen = String.format(Locale.US, "%04d-%02d-%02d", chosenYear, chosenMonth + 1, chosenDay)
                                                    if (chosen !in dateOptions) {
                                                        AlertDialog.Builder(context)
                                                            .setTitle("Booking date limit")
                                                            .setMessage("Booking is for today and tomorrow only, sir.")
                                                            .setPositiveButton("OK", null)
                                                            .show()
                                                    } else {
                                                        selectedDateIso = chosen
                                                        validationError = null
                                                    }
                                                },
                                                year,
                                                month,
                                                day
                                            ).apply {
                                                val todayStart = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata")).apply {
                                                    set(Calendar.HOUR_OF_DAY, 0)
                                                    set(Calendar.MINUTE, 0)
                                                    set(Calendar.SECOND, 0)
                                                    set(Calendar.MILLISECOND, 0)
                                                }
                                                datePicker.minDate = todayStart.timeInMillis
                                            }.show()
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Choose another date")
                                    }

                                    val dateLocation = displayedLocationStatus

                                    if (dateLocation == DoctorLocationStatus.OUT_OF_STATION) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        WarningBanner(message = strings.outOfStationBookingWarning, isError = true)
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))
                                    Text(
                                        text = strings.hospitalIssuedTimingLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DeepTeal
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        color = SageTint,
                                        border = BorderStroke(1.dp, MutedSage.copy(alpha = 0.5f)),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Schedule,
                                                contentDescription = null,
                                                tint = DeepTeal,
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = selectedHospital.activeSessionName,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = DeepTeal
                                                )
                                                Spacer(modifier = Modifier.height(2.dp))
                                                Text(
                                                    text = strings.hospitalAssignedSessionNotice,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = DarkCharcoal
                                                )
                                            }
                                        }
                                    }
                                }

                                ClinicSurfaceCard(containerColor = BrassTint) {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Icon(Icons.Filled.Info, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(strings.hybridModelExplanation, style = MaterialTheme.typography.bodySmall, color = DarkCharcoal)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(strings.estimateDisclaimer, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                        }
                                    }
                                }
                            }
                        }

                        2 -> {
                            ClinicSurfaceCard {
                                OutlinedTextField(
                                    value = patientName,
                                    onValueChange = {
                                        patientName = it
                                        validationError = null
                                    },
                                    label = { Text(strings.patientFullNameLabel) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_patient_name")
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = mobileNumber,
                                    onValueChange = {
                                        if (it.count { ch -> ch.isDigit() } <= 10) {
                                            mobileNumber = it
                                            validationError = null
                                        }
                                    },
                                    label = { Text(strings.mobileNumberLabel) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_mobile_number")
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                OutlinedTextField(
                                    value = villagePlace,
                                    onValueChange = {
                                        villagePlace = it
                                        validationError = null
                                    },
                                    label = { Text(strings.villagePlaceLabel) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("input_village_place")
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = strings.mobileBelongsToLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DeepTeal
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                PhoneOwner.entries.forEach { owner ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { phoneOwner = owner }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = phoneOwner == owner,
                                            onClick = { phoneOwner = owner }
                                        )
                                        Text(
                                            text = strings.phoneOwnerText(owner),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = DarkCharcoal,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = strings.familyMobileHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryInk
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = strings.noOtpAccountNotice,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedSage,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        else -> {
                            if (selectedHospital != null && selectedDoctor != null) {
                                val nextQueue = QueueCalculator.nextQueueNumber(
                                    existingAppointments.filter {
                                        it.hospitalId == selectedHospital.id && it.dateIso == selectedDateIso
                                    }
                                )
                                val previewRef = BookingValidator.createBookingReference(
                                    selectedHospital.id,
                                    nextQueue,
                                    selectedDateIso
                                )

                                ClinicSurfaceCard {
                                    Text(
                                        text = "${selectedHospital.name} • ${selectedDoctor.name}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = DeepTeal
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    ReviewRow(strings.selectDateLabel, formatCompactDateLabel(selectedDateIso))
                                    ReviewRow(strings.hospitalIssuedTimingLabel, selectedHospital.activeSessionName)
                                    ReviewRow(strings.patientFullNameLabel, patientName)
                                    ReviewRow(strings.fullMobileLabel, "$mobileNumber (${strings.phoneOwnerText(phoneOwner)})")
                                    ReviewRow(strings.villagePlaceLabel, villagePlace)
                                    ReviewRow(strings.consultationFeeLabel, "₹${selectedHospital.consultationFee}")
                                }

                                ClinicSurfaceCard {
                                    Text(
                                        text = strings.paymentOptionTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = DeepTeal
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    val fullFee = selectedHospital.consultationFee
                                    val tokenAmt = selectedHospital.defaultTokenAdvance
                                    val remAmt = (fullFee - tokenAmt).coerceAtLeast(0)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { payTokenViaUpi = false }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = !payTokenViaUpi, onClick = { payTokenViaUpi = false })
                                        Text(
                                            text = String.format(Locale.US, strings.payAtClinicDynamic, fullFee),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { payTokenViaUpi = true }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = payTokenViaUpi, onClick = { payTokenViaUpi = true })
                                        Text(
                                            text = String.format(Locale.US, strings.payTokenUpiDynamic, tokenAmt, remAmt),
                                            style = MaterialTheme.typography.bodyMedium,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    if (payTokenViaUpi) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        val upiUri = BookingValidator.buildUpiPaymentUri(
                                            hospital = selectedHospital,
                                            amountRupees = selectedHospital.defaultTokenAdvance,
                                            bookingRef = previewRef
                                        )
                                        val paymentContext = LocalContext.current
                                        Column(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            QrCodeCard(
                                                payload = selectedHospital.upiQrPayload.ifBlank { upiUri },
                                                caption = "${selectedHospital.upiRecipientName} (${selectedHospital.upiId}) • ₹${selectedHospital.defaultTokenAdvance}",
                                                qrSizeDp = 150,
                                                modifier = Modifier.clickable {
                                                    runCatching {
                                                        val paymentIntent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
                                                        paymentContext.startActivity(Intent.createChooser(paymentIntent, "Choose UPI app"))
                                                    }
                                                }
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(
                                                text = "Tap the QR to open a UPI app on this phone, or scan it from another device.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SecondaryInk
                                            )
                                            Text(
                                                text = strings.upiDirectNotice,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = SecondaryInk
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (validationError != null) {
                        WarningBanner(message = validationError!!, isError = true)
                    }

                    // Step Navigation Buttons
                    val onNextOrConfirm = {
                        val hosp = selectedHospital
                        val doc = selectedDoctor
                        if (hosp != null && doc != null) {
                            when (step) {
                                1 -> {
                                    val block = BookingValidator.checkBookingAllowed(
                                        doctor = doc,
                                        hospital = hosp,
                                        dateIso = selectedDateIso
                                    )
                                    validationError = when (block) {
                                        BookingValidator.ValidationIssue.SCHEDULE_VISIBILITY_OFF -> strings.errScheduleVisibilityOff
                                        BookingValidator.ValidationIssue.DOCTOR_ON_LEAVE -> strings.errDoctorOnLeave
                                        BookingValidator.ValidationIssue.CLINIC_CLOSED -> "Clinic is closed on Sundays."
                                        BookingValidator.ValidationIssue.DOCTOR_OUT_OF_STATION -> strings.errBookingBlockedOutOfStation
                                        BookingValidator.ValidationIssue.CHAMBER_PAUSED -> strings.errBookingBlockedPaused
                                        else -> null
                                    }
                                    if (block == null) {
                                        step = 2
                                    }
                                }

                                2 -> {
                                    val issues = BookingValidator.validatePatientForm(
                                        patientName,
                                        mobileNumber,
                                        villagePlace
                                    )
                                    if (issues.isNotEmpty()) {
                                        validationError = when (issues.first()) {
                                            BookingValidator.ValidationIssue.NAME_REQUIRED -> strings.errNameRequired
                                            BookingValidator.ValidationIssue.MOBILE_INVALID -> strings.errMobileInvalid
                                            BookingValidator.ValidationIssue.VILLAGE_REQUIRED -> strings.errVillageRequired
                                            else -> strings.errBookingBlockedPaused
                                        }
                                    } else {
                                        validationError = null
                                        step = 3
                                    }
                                }

                                else -> {
                                    isSubmitting = true
                                    validationError = null
                                    onSubmitBookingAsync(
                                        hosp.id,
                                        doc.id,
                                        selectedDateIso,
                                        selectedWindow,
                                        patientName,
                                        mobileNumber,
                                        phoneOwner,
                                        villagePlace,
                                        payTokenViaUpi
                                    ) { result ->
                                        isSubmitting = false
                                        result.onSuccess { appt ->
                                            onBookingConfirmed(appt)
                                        }.onFailure { err ->
                                            validationError = when (err) {
                                                is OfflineDraftSavedException -> strings.offlineDraftSavedWarning
                                                else -> when (err.message) {
                                                    "SCHEDULE_VISIBILITY_OFF" -> strings.errScheduleVisibilityOff
                                                    "DOCTOR_ON_LEAVE" -> strings.errDoctorOnLeave
                                                    "DOCTOR_OUT_OF_STATION" -> strings.errBookingBlockedOutOfStation
                                                    "CLINIC_SUNDAY_HOLIDAY" -> "Clinic is closed on Sundays."
                                                    "HOSPITAL_CLOSED" -> "The clinic is closed today."
                                                    "CHAMBER_PAUSED" -> strings.errBookingBlockedPaused
                                                    else -> err.message ?: strings.errBookingBlockedPaused
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (isCompactPhone && step > 1) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                enabled = !isSubmitting,
                                onClick = onNextOrConfirm,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("booking_next_confirm_btn"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (step == 3) MutedSage else DeepTeal
                                )
                            ) {
                                Text(if (step == 3) strings.reviewAndConfirmBtn else strings.nextStepBtn)
                            }
                            OutlinedButton(
                                onClick = {
                                    step -= 1
                                    validationError = null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("booking_prev_btn")
                            ) {
                                Text(strings.previousStepBtn)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (step > 1) {
                                OutlinedButton(
                                    onClick = {
                                        step -= 1
                                        validationError = null
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("booking_prev_btn")
                                ) {
                                    Text(strings.previousStepBtn)
                                }
                            }
                            Button(
                                enabled = !isSubmitting,
                                onClick = onNextOrConfirm,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("booking_next_confirm_btn"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (step == 3) MutedSage else DeepTeal
                                )
                            ) {
                                Text(if (step == 3) strings.reviewAndConfirmBtn else strings.nextStepBtn)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = SecondaryInk,
            modifier = Modifier.weight(0.42f)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = DarkCharcoal,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.58f)
        )
    }
}

private fun todayIndiaDateIso(): String {
    val zone = TimeZone.getTimeZone("Asia/Kolkata")
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }
        .format(Calendar.getInstance(zone).time)
}

private fun buildUpcomingDates(): List<String> {
    val zone = TimeZone.getTimeZone("Asia/Kolkata")
    val calendar = Calendar.getInstance(zone)
    val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = zone }
    return (0..1).map { offset ->
        (calendar.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, offset) }
            .let { formatter.format(it.time) }
    }
}

private fun formatCompactDateLabel(dateIso: String): String {
    return try {
        val inFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val outFmt = SimpleDateFormat("dd MMM", Locale.US)
        val parsed = inFmt.parse(dateIso) ?: return dateIso
        outFmt.format(parsed)
    } catch (_: Exception) {
        dateIso
    }
}
