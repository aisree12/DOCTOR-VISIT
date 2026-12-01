package com.example.ui.patient

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.logic.BookingValidator
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.Appointment
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.BookingType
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
import com.example.ui.theme.TealTint
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

import com.example.data.OfflineDraftSavedException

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
    var step by remember { mutableIntStateOf(1) }
    var selectedHospitalId by remember(activeHospital?.id) {
        mutableStateOf(activeHospital?.id ?: hospitals.firstOrNull()?.id.orEmpty())
    }
    val selectedHospital = hospitals.firstOrNull { it.id == selectedHospitalId } ?: hospitals.firstOrNull()
    val selectedDoctor = doctors.firstOrNull { it.hospitalId == selectedHospital?.id } ?: doctors.firstOrNull()

    val dateOptions = remember(activeDateIso) { buildUpcomingDates(activeDateIso) }
    var selectedDateIso by remember(activeDateIso) { mutableStateOf(activeDateIso) }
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
        1 -> strings.step1SelectHospital
        2 -> strings.step2DoctorAvailability
        3 -> strings.step3DateArrivalWindow
        4 -> strings.step4PatientDetails
        else -> strings.step5ReviewConfirm
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Step Header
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
                        modifier = Modifier.testTag("booking_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.backLabel,
                            tint = DeepTeal
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${strings.bookingStepPrefix} $step / 5",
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
                    progress = { step / 5f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = MutedSage,
                    trackColor = SubtleDivider
                )

                // Step Content
                when (step) {
                    1 -> {
                        hospitals.forEach { hosp ->
                            val doc = doctors.firstOrNull { it.hospitalId == hosp.id }
                            val isSelected = hosp.id == selectedHospitalId
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("select_hospital_${hosp.id}")
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        selectedHospitalId = hosp.id
                                        onSelectHospital(hosp.id)
                                    },
                                color = if (isSelected) TealTint else PureWhite,
                                shape = MaterialTheme.shapes.medium,
                                border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) DeepTeal else SubtleDivider)
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = hosp.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = DeepTeal
                                        )
                                        if (isSelected) {
                                            Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MutedSage)
                                        }
                                    }
                                    Text(
                                        text = hosp.branchPlace,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SecondaryInk
                                    )
                                    if (doc != null) {
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "${doc.name} • ${doc.speciality}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = DarkCharcoal
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        DoctorStatusSummaryRow(
                                            locationStatus = doc.locationStatus,
                                            chamberStatus = doc.chamberStatus,
                                            strings = strings
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        if (selectedHospital != null && selectedDoctor != null) {
                            ClinicSurfaceCard {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Image(
                                        painter = painterResource(id = R.drawable.img_doctor_avatar),
                                        contentDescription = selectedDoctor.name,
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column {
                                        Text(
                                            text = selectedDoctor.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = DeepTeal
                                        )
                                        Text(
                                            text = selectedDoctor.qualification,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryInk
                                        )
                                        Text(
                                            text = selectedDoctor.speciality,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = DarkCharcoal
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                HorizontalDivider(color = SubtleDivider)
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "${selectedHospital.name} — ${selectedHospital.branchPlace}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DeepTeal
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(strings.consultationFeeLabel, color = SecondaryInk)
                                    Text(
                                        "₹${selectedHospital.consultationFee}",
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
                                // Doctor phone shown ONLY when explicitly enabled by the doctor
                                if (selectedDoctor.publishContactToPatients && selectedDoctor.publishedContactNumber.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${strings.roleDoctor}: ${selectedDoctor.publishedContactNumber}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MutedSage
                                    )
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                DoctorStatusSummaryRow(
                                    locationStatus = selectedDoctor.locationStatus,
                                    chamberStatus = selectedDoctor.chamberStatus,
                                    strings = strings
                                )
                            }

                            if (!selectedDoctor.scheduleVisible) {
                                WarningBanner(message = strings.errScheduleVisibilityOff, isError = true)
                            }
                            if (selectedDoctor.isHolidayOrLeave) {
                                WarningBanner(message = strings.errDoctorOnLeave, isError = true)
                            }
                            if (selectedDoctor.locationStatus == DoctorLocationStatus.OUT_OF_STATION &&
                                !selectedHospital.hospitalArrangementForOutOfStation
                            ) {
                                WarningBanner(message = strings.outOfStationBookingWarning, isError = true)
                            }
                            if (selectedDoctor.chamberStatus == ChamberStatus.PAUSED_NOT_IN_CHAMBER) {
                                WarningBanner(message = strings.pausedBookingWarning, isError = true)
                            }
                            if (selectedDoctor.chamberStatus == ChamberStatus.DELAYED) {
                                WarningBanner(message = strings.delayedNoticeBanner, isError = false)
                            }
                        }
                    }

                    3 -> {
                        if (selectedHospital != null && selectedDoctor != null) {
                            ClinicSurfaceCard {
                                Text(
                                    text = strings.selectDateLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DeepTeal
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    dateOptions.forEach { dateIso ->
                                        val isSelected = selectedDateIso == dateIso
                                        Surface(
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("date_option_$dateIso")
                                                .clip(RoundedCornerShape(10.dp))
                                                .clickable { selectedDateIso = dateIso },
                                            color = if (isSelected) DeepTeal else PureWhite,
                                            border = BorderStroke(1.dp, if (isSelected) DeepTeal else SubtleDivider),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text(
                                                text = dateIso,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = if (isSelected) PureWhite else DarkCharcoal,
                                                modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp)
                                            )
                                        }
                                    }
                                }

                                val dateLocation = selectedDoctor.futureLocationOverrides
                                    .firstOrNull { it.dateIso == selectedDateIso }
                                    ?.locationStatus ?: selectedDoctor.locationStatus

                                if (dateLocation == DoctorLocationStatus.OUT_OF_STATION &&
                                    !selectedHospital.hospitalArrangementForOutOfStation
                                ) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    WarningBanner(message = strings.outOfStationBookingWarning, isError = true)
                                }

                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = strings.preferredArrivalWindowLabel,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DeepTeal
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                ArrivalWindow.entries.forEach { window ->
                                    val isSelected = selectedWindow == window
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp)
                                            .testTag("window_${window.name}")
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { selectedWindow = window },
                                        color = if (isSelected) SageTint else PureWhite,
                                        border = BorderStroke(1.dp, if (isSelected) MutedSage else SubtleDivider),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Schedule,
                                                contentDescription = null,
                                                tint = if (isSelected) MutedSage else SecondaryInk,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text(
                                                text = window.rangeLabel,
                                                style = MaterialTheme.typography.bodyLarge,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = DarkCharcoal,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isSelected) {
                                                Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MutedSage)
                                            }
                                        }
                                    }
                                }
                            }

                            ClinicSurfaceCard(containerColor = BrassTint) {
                                Row(verticalAlignment = Alignment.Top) {
                                    Icon(Icons.Filled.Info, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(strings.hybridModelExplanation, style = MaterialTheme.typography.bodySmall, color = DarkCharcoal)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(strings.estimateDisclaimer, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                    }
                                }
                            }
                        }
                    }

                    4 -> {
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
                                        color = DarkCharcoal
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

                    5 -> {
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
                                ReviewRow(strings.selectDateLabel, selectedDateIso)
                                ReviewRow(strings.arrivalWindowLabel, selectedWindow.rangeLabel)
                                ReviewRow(strings.patientFullNameLabel, patientName)
                                ReviewRow(strings.mobileNumberLabel, "$mobileNumber (${strings.phoneOwnerText(phoneOwner)})")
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
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { payTokenViaUpi = false }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = !payTokenViaUpi, onClick = { payTokenViaUpi = false })
                                    Text(
                                        text = "${strings.payAtReceptionCash.replace("₹300", "₹$fullFee")}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { payTokenViaUpi = true }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(selected = payTokenViaUpi, onClick = { payTokenViaUpi = true })
                                    Text(
                                        text = strings.payTokenUpiQr
                                            .replace("₹100", "₹$tokenAmt")
                                            .replace("₹200", "₹$remAmt"),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }

                                if (payTokenViaUpi) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    val upiUri = BookingValidator.buildUpiPaymentUri(
                                        hospital = selectedHospital,
                                        amountRupees = selectedHospital.defaultTokenAdvance,
                                        bookingRef = previewRef
                                    )
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        QrCodeCard(
                                            payload = upiUri,
                                            caption = "${selectedHospital.upiRecipientName} (${selectedHospital.upiId}) • ₹${selectedHospital.defaultTokenAdvance}",
                                            qrSizeDp = 150
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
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
                                .height(48.dp)
                                .testTag("booking_prev_btn")
                        ) {
                            Text(strings.previousStepBtn)
                        }
                    }
                    Button(
                        enabled = !isSubmitting,
                        onClick = {
                            val hosp = selectedHospital
                            val doc = selectedDoctor
                            if (hosp == null || doc == null) return@Button

                            when (step) {
                                1 -> step = 2
                                2, 3 -> {
                                    val block = BookingValidator.checkBookingAllowed(
                                        doctor = doc,
                                        hospital = hosp,
                                        dateIso = selectedDateIso
                                    )
                                    validationError = when (block) {
                                        BookingValidator.ValidationIssue.SCHEDULE_VISIBILITY_OFF -> strings.errScheduleVisibilityOff
                                        BookingValidator.ValidationIssue.DOCTOR_ON_LEAVE -> strings.errDoctorOnLeave
                                        BookingValidator.ValidationIssue.DOCTOR_OUT_OF_STATION -> strings.errBookingBlockedOutOfStation
                                        BookingValidator.ValidationIssue.CHAMBER_PAUSED -> strings.errBookingBlockedPaused
                                        BookingValidator.ValidationIssue.CHAMBER_NOT_CONFIRMED -> strings.errBookingBlockedChamberNotConfirmed
                                        else -> null
                                    }
                                    if (block == null) {
                                        step += 1
                                    }
                                }
                                4 -> {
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
                                        step = 5
                                    }
                                }
                                5 -> {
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
                                                    "CHAMBER_PAUSED" -> strings.errBookingBlockedPaused
                                                    else -> err.message ?: strings.errBookingBlockedPaused
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("booking_next_confirm_btn"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (step == 5) MutedSage else DeepTeal
                        )
                    ) {
                        Text(if (step == 5) strings.reviewAndConfirmBtn else strings.nextStepBtn)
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
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = SecondaryInk)
        Spacer(modifier = Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = DarkCharcoal)
    }
}

private fun buildUpcomingDates(startDateIso: String): List<String> {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val base = sdf.parse(startDateIso) ?: return listOf(startDateIso)
        (0..2).map { offset ->
            val cal = Calendar.getInstance().apply {
                time = base
                add(Calendar.DAY_OF_MONTH, offset)
            }
            sdf.format(cal.time)
        }
    } catch (_: Exception) {
        listOf(startDateIso)
    }
}
