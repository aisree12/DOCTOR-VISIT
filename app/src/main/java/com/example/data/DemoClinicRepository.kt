package com.example.data

import com.example.domain.logic.BookingValidator
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.AlertDeliveryStatus
import com.example.domain.model.Appointment
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.BookingType
import com.example.domain.model.ChamberStatus
import com.example.domain.model.CloudUsageMetrics
import com.example.domain.model.DailySummary
import com.example.domain.model.Doctor
import com.example.domain.model.DoctorLocationStatus
import com.example.domain.model.FutureDateStatus
import com.example.domain.model.Hospital
import com.example.domain.model.PaymentMode
import com.example.domain.model.PaymentState
import com.example.domain.model.PendingBookingDraft
import com.example.domain.model.PendingDriveUpload
import com.example.domain.model.PhoneOwner
import com.example.domain.model.QueueAlertLog
import com.example.domain.model.QueueStatus
import com.example.domain.model.SavedRegisterRecord
import com.example.domain.model.ScheduleVisibilityRange
import com.example.domain.model.StaffMember
import com.example.domain.model.StaffSession
import com.example.domain.model.StatusAuditEntry
import com.example.domain.model.UserRole
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class DemoClinicRepository(
    private val draftStore: OfflineDraftStore? = null,
    initialDateIso: String? = null
) : ClinicRepository {

    private val pilotHospitalId = "hosp_vijayapura_01"
    private val pilotDoctorId = "doc_kulkarni_01"
    private val demoStartReferenceMs = System.currentTimeMillis()
    // Injectable date keeps demo logic and unit tests deterministic across weekdays.
    private val todayIso = initialDateIso
        ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun dateIsoOffset(days: Int): String {
        // Derive demo-relative dates from the injected/current clinic date so tests
        // remain deterministic and future overrides stay aligned with todayIso.
        return java.time.LocalDate.parse(todayIso).plusDays(days.toLong()).toString()
    }

    private val _activeDateIso = MutableStateFlow(todayIso)
    override val activeDateIso: StateFlow<String> = _activeDateIso.asStateFlow()

    private val _activeHospitalId = MutableStateFlow(pilotHospitalId)
    override val activeHospitalId: StateFlow<String> = _activeHospitalId.asStateFlow()

    override val isOnline: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
    override val backendConfigured: Boolean = false
    private val _staffSession = MutableStateFlow<StaffSession?>(null)
    override val staffSession: StateFlow<StaffSession?> = _staffSession.asStateFlow()
    private val _adminClaimRequired = MutableStateFlow(false)
    override val adminClaimRequired: StateFlow<Boolean> = _adminClaimRequired.asStateFlow()
    private val _pendingBookingDrafts = MutableStateFlow<List<PendingBookingDraft>>(emptyList())
    override val pendingBookingDrafts: StateFlow<List<PendingBookingDraft>> = _pendingBookingDrafts.asStateFlow()
    private val _pendingDriveUploads = MutableStateFlow<List<PendingDriveUpload>>(emptyList())
    override val pendingDriveUploads: StateFlow<List<PendingDriveUpload>> = _pendingDriveUploads.asStateFlow()
    private val _usageMetrics = MutableStateFlow(CloudUsageMetrics())
    override val usageMetrics: StateFlow<CloudUsageMetrics> = _usageMetrics.asStateFlow()

    // Demo mode has no real clinic licence; keep the status empty and never simulate a paid/trial state.
    override val licenseStatus: StateFlow<ClinicLicenseStatus?> = MutableStateFlow<ClinicLicenseStatus?>(null).asStateFlow()

    private val dispatchedAlertKeys = (draftStore?.loadDispatchedAlertKeys() ?: emptySet()).toMutableSet()
    private val _queueAlertLogs = MutableStateFlow(draftStore?.loadQueueAlertLogs() ?: emptyList())
    override val queueAlertLogs: StateFlow<List<QueueAlertLog>> = _queueAlertLogs.asStateFlow()

    private val _hospitals = MutableStateFlow(
        listOf(
            Hospital(
                id = pilotHospitalId,
                name = "Sri Siddheshwara Clinic",
                branchPlace = "Station Road, Vijayapura",
                address = "Near Gandhi Chowk, Station Road, Vijayapura, Karnataka 586101",
                contactNumber = "+91 8352 250142",
                bookingLink = "https://doctorappointments.svanamsofts.com/c/sri-siddheshwara-vijayapura",
                qrPayload = "DOCTORAPPOINTMENTS:HOSPITAL:$pilotHospitalId:https://doctorappointments.svanamsofts.com/c/sri-siddheshwara-vijayapura",
                upiId = "siddheshwaraclinic@sbi",
                upiRecipientName = "Sri Siddheshwara Clinic Vijayapura",
                consultationFee = 300,
                defaultTokenAdvance = 100,
                activeSessionName = "Morning OPD (09:00 AM - 01:00 PM)",
                googleDriveConnected = true,
                googleDriveAccount = "records.siddheshwara@gmail.com",
                hospitalArrangementForOutOfStation = false,
                otherPaymentEnabled = false
            ),
            Hospital(
                id = "hosp_indi_02",
                name = "Basaveshwara Rural Health Care",
                branchPlace = "Indi Road, Vijayapura District",
                address = "Main Market Road, Indi, Vijayapura, Karnataka 586209",
                contactNumber = "+91 8359 224810",
                bookingLink = "https://doctorappointments.svanamsofts.com/c/basaveshwara-indi",
                qrPayload = "DOCTORAPPOINTMENTS:HOSPITAL:hosp_indi_02:https://doctorappointments.svanamsofts.com/c/basaveshwara-indi",
                upiId = "basaveshwaraclinic@ybl",
                upiRecipientName = "Basaveshwara Rural Health Care",
                consultationFee = 250,
                defaultTokenAdvance = 100,
                activeSessionName = "Morning OPD (09:30 AM - 01:30 PM)",
                googleDriveConnected = false
            )
        )
    )
    override val hospitals: StateFlow<List<Hospital>> = _hospitals.asStateFlow()

    private val _doctors = MutableStateFlow(
        listOf(
            Doctor(
                id = pilotDoctorId,
                hospitalId = pilotHospitalId,
                name = "Dr. Raghavendra Kulkarni",
                speciality = "General Medicine & Family Physician",
                qualification = "MBBS, MD (General Medicine)",
                registrationNumber = "KMC-48219",
                publishedContactNumber = "+91 94481 22019",
                publishContactToPatients = false,
                locationStatus = DoctorLocationStatus.IN_TOWN,
                chamberStatus = ChamberStatus.IN_CHAMBER_ACTIVE,
                avgConsultMinutes = 12,
                sessionStartMinutes = 9 * 60,
                sessionEndMinutes = 13 * 60,
                futureLocationOverrides = listOf(
                    FutureDateStatus(dateIsoOffset(2), DoctorLocationStatus.OUT_OF_STATION, "Medical Conference in Hubballi")
                )
            ),
            Doctor(
                id = "doc_patil_02",
                hospitalId = "hosp_indi_02",
                name = "Dr. Mallikarjun Patil",
                speciality = "General Physician & Child Care",
                qualification = "MBBS, DCH",
                registrationNumber = "KMC-53104",
                publishedContactNumber = "+91 98450 71204",
                publishContactToPatients = true,
                locationStatus = DoctorLocationStatus.IN_TOWN,
                chamberStatus = ChamberStatus.IN_CHAMBER_ACTIVE,
                avgConsultMinutes = 10,
                sessionStartMinutes = 9 * 60 + 30,
                sessionEndMinutes = 13 * 60 + 30
            )
        )
    )
    override val doctors: StateFlow<List<Doctor>> = _doctors.asStateFlow()

    private val _staffMembers = MutableStateFlow(
        listOf(
            StaffMember(
                id = "staff_01",
                hospitalId = pilotHospitalId,
                name = "Kavita Desai",
                role = UserRole.RECEPTIONIST,
                canUpdateDoctorStatus = true,
                canVerifyUpi = true,
                canCloseRegister = true
            ),
            StaffMember(
                id = "staff_02",
                hospitalId = pilotHospitalId,
                name = "Sharanappa Biradar",
                role = UserRole.RECEPTIONIST,
                canUpdateDoctorStatus = false,
                canVerifyUpi = true,
                canCloseRegister = false
            )
        )
    )
    override val staffMembers: StateFlow<List<StaffMember>> = _staffMembers.asStateFlow()

    private val _auditLogs = MutableStateFlow(
        listOf(
            StatusAuditEntry(
                id = "aud_1",
                timestampDisplay = "09:02 AM",
                staffName = "Dr. Raghavendra Kulkarni",
                staffRole = UserRole.DOCTOR,
                actionSummary = "Marked In town & In chamber / Consultation active"
            ),
            StatusAuditEntry(
                id = "aud_2",
                timestampDisplay = "09:20 AM",
                staffName = "Kavita Desai",
                staffRole = UserRole.RECEPTIONIST,
                actionSummary = "Verified UPI token ₹100 for DA-011201-002 in clinic account"
            )
        )
    )
    override val auditLogs: StateFlow<List<StatusAuditEntry>> = _auditLogs.asStateFlow()

    private val _savedRegisters = MutableStateFlow<List<SavedRegisterRecord>>(emptyList())
    override val savedRegisters: StateFlow<List<SavedRegisterRecord>> = _savedRegisters.asStateFlow()

    private val _appointments = MutableStateFlow(buildInitialDemoAppointments())
    override val appointments: StateFlow<List<Appointment>> = _appointments.asStateFlow()

    private fun buildInitialDemoAppointments(): List<Appointment> {
        val doctor = _doctors.value.first()
        val sessionLabel = _hospitals.value.first().activeSessionName
        val apt3StartMs = demoStartReferenceMs - 4 * 60_000L
        val activeTurnKey = "turn:apt_3:$apt3StartMs"
        val initial = listOf(
            Appointment(
                id = "apt_1",
                bookingRef = "DA-011201-001",
                hospitalId = pilotHospitalId,
                doctorId = pilotDoctorId,
                dateIso = todayIso,
                queueNumber = 1,
                patientName = "Basavaraj Patil",
                mobileNumber = "9845123401",
                phoneOwner = PhoneOwner.PATIENT_OWN,
                villagePlace = "Tikota",
                arrivalWindow = ArrivalWindow.MORNING_EARLY,
                estimatedConsultMinutes = 9 * 60,
                bookingType = BookingType.ONLINE_PATIENT,
                status = QueueStatus.COMPLETED,
                feeTotal = 300,
                tokenPaid = 100,
                balanceDue = 0,
                paymentMode = PaymentMode.CASH,
                paymentState = PaymentState.COLLECTED,
                notes = "Follow-up fever check",
                createdAtDisplay = "08:30 AM",
                sessionName = sessionLabel,
                sessionStartMinutes = doctor.sessionStartMinutes,
                sessionEndMinutes = doctor.sessionEndMinutes,
                issuedTimingDisplay = sessionLabel,
                consultStartedAtMs = demoStartReferenceMs - 35 * 60_000L,
                consultEndedAtMs = demoStartReferenceMs - 23 * 60_000L,
                actualConsultDurationSeconds = 720
            ),
            Appointment(
                id = "apt_2",
                bookingRef = "DA-011201-002",
                hospitalId = pilotHospitalId,
                doctorId = pilotDoctorId,
                dateIso = todayIso,
                queueNumber = 2,
                patientName = "Lakshmi Bai Korawar",
                mobileNumber = "9741088212",
                phoneOwner = PhoneOwner.FAMILY_MEMBER,
                villagePlace = "Bableshwar",
                arrivalWindow = ArrivalWindow.MORNING_EARLY,
                estimatedConsultMinutes = 9 * 60 + 15,
                bookingType = BookingType.ONLINE_PATIENT,
                status = QueueStatus.COMPLETED,
                feeTotal = 300,
                tokenPaid = 100,
                balanceDue = 0,
                paymentMode = PaymentMode.UPI,
                paymentState = PaymentState.VERIFIED,
                notes = "BP review (son's phone)",
                createdAtDisplay = "08:42 AM",
                sessionName = sessionLabel,
                sessionStartMinutes = doctor.sessionStartMinutes,
                sessionEndMinutes = doctor.sessionEndMinutes,
                issuedTimingDisplay = sessionLabel,
                consultStartedAtMs = demoStartReferenceMs - 22 * 60_000L,
                consultEndedAtMs = demoStartReferenceMs - 11 * 60_000L,
                actualConsultDurationSeconds = 660
            ),
            Appointment(
                id = "apt_3",
                bookingRef = "DA-011201-003",
                hospitalId = pilotHospitalId,
                doctorId = pilotDoctorId,
                dateIso = todayIso,
                queueNumber = 3,
                patientName = "Siddappa Nadagouda",
                mobileNumber = "9900231145",
                phoneOwner = PhoneOwner.PATIENT_OWN,
                villagePlace = "Vijayapura",
                arrivalWindow = ArrivalWindow.MORNING_EARLY,
                estimatedConsultMinutes = 9 * 60 + 45,
                bookingType = BookingType.WALK_IN,
                status = QueueStatus.IN_CONSULTATION,
                feeTotal = 300,
                tokenPaid = 300,
                balanceDue = 0,
                paymentMode = PaymentMode.CASH,
                paymentState = PaymentState.COLLECTED,
                notes = "Walk-in at counter",
                createdAtDisplay = "09:28 AM",
                sessionName = sessionLabel,
                sessionStartMinutes = doctor.sessionStartMinutes,
                sessionEndMinutes = doctor.sessionEndMinutes,
                issuedTimingDisplay = sessionLabel,
                consultStartedAtMs = apt3StartMs
            ),
            Appointment(
                id = "apt_4",
                bookingRef = "DA-011201-004",
                hospitalId = pilotHospitalId,
                doctorId = pilotDoctorId,
                dateIso = todayIso,
                queueNumber = 4,
                patientName = "Sunita Deshpande",
                mobileNumber = "9449110022",
                phoneOwner = PhoneOwner.PATIENT_OWN,
                villagePlace = "Vijayapura",
                arrivalWindow = ArrivalWindow.MORNING_EARLY,
                estimatedConsultMinutes = 9 * 60 + 57,
                bookingType = BookingType.ONLINE_PATIENT,
                status = QueueStatus.WAITING,
                feeTotal = 300,
                tokenPaid = 100,
                balanceDue = 200,
                paymentMode = PaymentMode.UPI,
                paymentState = PaymentState.BALANCE_DUE,
                notes = "Token paid via UPI; ₹200 due",
                createdAtDisplay = "08:55 AM",
                sessionName = sessionLabel,
                sessionStartMinutes = doctor.sessionStartMinutes,
                sessionEndMinutes = doctor.sessionEndMinutes,
                issuedTimingDisplay = sessionLabel,
                alertStatus = AlertDeliveryStatus.SENT,
                alertedTurnKey = activeTurnKey,
                lastAlertedAtDisplay = "09:41 AM"
            ),
            Appointment(
                id = "apt_5",
                bookingRef = "DA-011201-005",
                hospitalId = pilotHospitalId,
                doctorId = pilotDoctorId,
                dateIso = todayIso,
                queueNumber = 5,
                patientName = "Rameshwarappa Goudar",
                mobileNumber = "9741088212",
                phoneOwner = PhoneOwner.FAMILY_MEMBER,
                villagePlace = "Bableshwar",
                arrivalWindow = ArrivalWindow.MORNING_LATE,
                estimatedConsultMinutes = 10 * 60 + 30,
                bookingType = BookingType.RECEPTION_BOOKING,
                status = QueueStatus.WAITING,
                feeTotal = 300,
                tokenPaid = 0,
                balanceDue = 300,
                paymentMode = PaymentMode.UNPAID,
                paymentState = PaymentState.PENDING,
                notes = "Same family mobile as Q-2",
                createdAtDisplay = "09:34 AM",
                sessionName = sessionLabel,
                sessionStartMinutes = doctor.sessionStartMinutes,
                sessionEndMinutes = doctor.sessionEndMinutes,
                issuedTimingDisplay = sessionLabel,
                alertStatus = AlertDeliveryStatus.SENT,
                alertedTurnKey = activeTurnKey,
                lastAlertedAtDisplay = "09:41 AM"
            ),
            Appointment(
                id = "apt_6",
                bookingRef = "DA-011201-006",
                hospitalId = pilotHospitalId,
                doctorId = pilotDoctorId,
                dateIso = todayIso,
                queueNumber = 6,
                patientName = "Mahadevi Angadi",
                mobileNumber = "9611442290",
                phoneOwner = PhoneOwner.FAMILY_MEMBER,
                villagePlace = "Chadchan",
                arrivalWindow = ArrivalWindow.MORNING_LATE,
                estimatedConsultMinutes = 10 * 60 + 42,
                bookingType = BookingType.ONLINE_PATIENT,
                status = QueueStatus.WAITING,
                feeTotal = 300,
                tokenPaid = 0,
                balanceDue = 300,
                paymentMode = PaymentMode.UNPAID,
                paymentState = PaymentState.PENDING,
                notes = "",
                createdAtDisplay = "09:40 AM",
                sessionName = sessionLabel,
                sessionStartMinutes = doctor.sessionStartMinutes,
                sessionEndMinutes = doctor.sessionEndMinutes,
                issuedTimingDisplay = sessionLabel,
                alertStatus = AlertDeliveryStatus.SENT,
                alertedTurnKey = activeTurnKey,
                lastAlertedAtDisplay = "09:41 AM"
            ),
            Appointment(
                id = "apt_7",
                bookingRef = "DA-011201-007",
                hospitalId = pilotHospitalId,
                doctorId = pilotDoctorId,
                dateIso = todayIso,
                queueNumber = 7,
                patientName = "Mallikarjun Biradar",
                mobileNumber = "9880221199",
                phoneOwner = PhoneOwner.PATIENT_OWN,
                villagePlace = "Indi",
                arrivalWindow = ArrivalWindow.MORNING_LATE,
                estimatedConsultMinutes = 10 * 60 + 54,
                bookingType = BookingType.ONLINE_PATIENT,
                status = QueueStatus.WAITING,
                feeTotal = 300,
                tokenPaid = 0,
                balanceDue = 300,
                paymentMode = PaymentMode.UNPAID,
                paymentState = PaymentState.PENDING,
                notes = "",
                createdAtDisplay = "09:43 AM",
                sessionName = sessionLabel,
                sessionStartMinutes = doctor.sessionStartMinutes,
                sessionEndMinutes = doctor.sessionEndMinutes,
                issuedTimingDisplay = sessionLabel
            )
        )
        return QueueCalculator.recalculateEstimates(initial, doctor)
    }

    override fun selectHospital(hospitalId: String) {
        if (_hospitals.value.any { it.id == hospitalId }) {
            _activeHospitalId.value = hospitalId
        }
    }

    override fun createBooking(
        hospitalId: String,
        doctorId: String,
        dateIso: String,
        arrivalWindow: ArrivalWindow,
        patientName: String,
        mobileNumber: String,
        phoneOwner: PhoneOwner,
        villagePlace: String,
        bookingType: BookingType,
        payTokenNowViaUpi: Boolean,
        notes: String,
        staffOverride: Boolean
    ): Result<Appointment> {
        val hospital = _hospitals.value.firstOrNull { it.id == hospitalId }
            ?: return Result.failure(IllegalArgumentException("Hospital not found"))
        val doctor = _doctors.value.firstOrNull { it.id == doctorId }
            ?: return Result.failure(IllegalArgumentException("Doctor not found"))

        val issues = BookingValidator.validatePatientForm(patientName, mobileNumber, villagePlace)
        if (issues.isNotEmpty()) {
            return Result.failure(IllegalArgumentException(issues.first().name))
        }

        val bookingBlock = BookingValidator.checkBookingAllowed(
            doctor = doctor,
            hospital = hospital,
            dateIso = dateIso,
            isStaffOverride = staffOverride
        )
        if (bookingBlock != null) {
            return Result.failure(IllegalStateException(bookingBlock.name))
        }

        val sameHospitalDate = _appointments.value.filter {
            it.hospitalId == hospitalId && it.dateIso == dateIso
        }
        val queueNumber = QueueCalculator.nextQueueNumber(sameHospitalDate)
        val ref = BookingValidator.createBookingReference(hospitalId, queueNumber, dateIso)

        val tokenPaid = if (payTokenNowViaUpi) hospital.defaultTokenAdvance else 0
        val balanceDue = (hospital.consultationFee - tokenPaid).coerceAtLeast(0)
        val paymentMode = if (payTokenNowViaUpi) PaymentMode.UPI else PaymentMode.UNPAID
        val paymentState = if (payTokenNowViaUpi) PaymentState.PENDING else PaymentState.PENDING

        val newAppt = Appointment(
            id = "apt_${UUID.randomUUID().toString().take(8)}",
            bookingRef = ref,
            hospitalId = hospitalId,
            doctorId = doctorId,
            dateIso = dateIso,
            queueNumber = queueNumber,
            patientName = patientName.trim(),
            mobileNumber = mobileNumber.filter { it.isDigit() },
            phoneOwner = phoneOwner,
            villagePlace = villagePlace.trim(),
            arrivalWindow = arrivalWindow,
            estimatedConsultMinutes = doctor.sessionStartMinutes,
            bookingType = bookingType,
            status = QueueStatus.WAITING,
            feeTotal = hospital.consultationFee,
            tokenPaid = tokenPaid,
            balanceDue = balanceDue,
            paymentMode = paymentMode,
            paymentState = paymentState,
            notes = notes.trim(),
            createdAtDisplay = currentClockText(),
            sessionName = hospital.activeSessionName,
            sessionStartMinutes = doctor.sessionStartMinutes,
            sessionEndMinutes = doctor.sessionEndMinutes,
            issuedTimingDisplay = hospital.activeSessionName
        )

        val updatedList = _appointments.value + newAppt
        val recalculated = recalculateForDoctor(updatedList, doctor)
        _appointments.value = recalculated
        val finalAppt = recalculated.first { it.id == newAppt.id }
        return Result.success(finalAppt)
    }

    override suspend fun submitBookingAsync(
        hospitalId: String,
        doctorId: String,
        dateIso: String,
        arrivalWindow: ArrivalWindow,
        patientName: String,
        mobileNumber: String,
        phoneOwner: PhoneOwner,
        villagePlace: String,
        bookingType: BookingType,
        payTokenNowViaUpi: Boolean,
        bookingPaymentRupees: Int,
        notes: String,
        staffOverride: Boolean
    ): Result<Appointment> = createBooking(
        hospitalId, doctorId, dateIso, arrivalWindow, patientName, mobileNumber,
        phoneOwner, villagePlace, bookingType, payTokenNowViaUpi, notes, staffOverride
    )

    override suspend fun retryPendingBookingDrafts(): Int = 0

    override fun startConsultation(appointmentId: String): Result<Unit> {
        val target = _appointments.value.firstOrNull { it.id == appointmentId }
            ?: return Result.failure(IllegalArgumentException("Appointment not found"))
        val doctor = _doctors.value.firstOrNull { it.id == target.doctorId }
            ?: return Result.failure(IllegalArgumentException("Doctor not found"))

        val activeOther = _appointments.value.firstOrNull {
            it.hospitalId == target.hospitalId &&
                it.doctorId == target.doctorId &&
                it.dateIso == target.dateIso &&
                it.status == QueueStatus.IN_CONSULTATION &&
                it.id != appointmentId
        }
        if (activeOther != null) {
            return Result.failure(IllegalStateException("ACTIVE_CONSULTATION_EXISTS"))
        }

        if (target.status != QueueStatus.WAITING && target.status != QueueStatus.IN_CONSULTATION) {
            return Result.failure(IllegalStateException("INVALID_QUEUE_TRANSITION"))
        }

        val startedMs = if (target.status == QueueStatus.IN_CONSULTATION && target.consultStartedAtMs > 0L) {
            target.consultStartedAtMs
        } else {
            System.currentTimeMillis()
        }

        val updated = _appointments.value.map { appt ->
            if (appt.id == appointmentId) {
                appt.copy(
                    status = QueueStatus.IN_CONSULTATION,
                    consultStartedAtMs = startedMs,
                    consultEndedAtMs = 0L,
                    actualConsultDurationSeconds = 0,
                    alertStatus = if (appt.alertStatus == AlertDeliveryStatus.SENT) {
                        AlertDeliveryStatus.DELIVERED
                    } else {
                        appt.alertStatus
                    }
                )
            } else appt
        }
        _appointments.value = recalculateForDoctor(updated, doctor)
        dispatchAlertsForActiveTurn(
            hospitalId = target.hospitalId,
            doctorId = target.doctorId,
            dateIso = target.dateIso
        )
        return Result.success(Unit)
    }

    override fun completeConsultation(appointmentId: String): Result<Unit> {
        val target = _appointments.value.firstOrNull { it.id == appointmentId }
            ?: return Result.failure(IllegalArgumentException("Appointment not found"))
        val doctor = _doctors.value.firstOrNull { it.id == target.doctorId }
            ?: return Result.failure(IllegalArgumentException("Doctor not found"))

        val endedMs = System.currentTimeMillis()
        val startedMs = if (target.consultStartedAtMs > 0L) target.consultStartedAtMs else endedMs
        val durationSeconds = ((endedMs - startedMs) / 1000L).toInt().coerceAtLeast(
            if (target.consultStartedAtMs > 0L) 1 else 0
        )

        val updated = _appointments.value.map { appt ->
            if (appt.id == appointmentId) {
                appt.copy(
                    status = QueueStatus.COMPLETED,
                    consultStartedAtMs = startedMs,
                    consultEndedAtMs = endedMs,
                    actualConsultDurationSeconds = durationSeconds
                )
            } else appt
        }
        _appointments.value = recalculateForDoctor(updated, doctor)
        return Result.success(Unit)
    }

    override fun markAbsent(appointmentId: String) {
        val target = _appointments.value.firstOrNull { it.id == appointmentId } ?: return
        val doctor = _doctors.value.firstOrNull { it.id == target.doctorId } ?: return
        val updated = _appointments.value.map { appt ->
            if (appt.id == appointmentId) {
                appt.copy(status = QueueStatus.ABSENT, alertStatus = AlertDeliveryStatus.NONE)
            } else appt
        }
        _appointments.value = recalculateForDoctor(updated, doctor)
        dispatchAlertsForActiveTurn(target.hospitalId, target.doctorId, target.dateIso)
    }

    override fun markPatientReturnedPriority(appointmentId: String) {
        val target = _appointments.value.firstOrNull { it.id == appointmentId } ?: return
        if (target.status != QueueStatus.ABSENT) return
        val doctor = _doctors.value.firstOrNull { it.id == target.doctorId } ?: return
        val updated = _appointments.value.map { appt ->
            if (appt.id == appointmentId) appt.copy(status = QueueStatus.WAITING, isPriorityReturn = true, alertStatus = AlertDeliveryStatus.NONE) else appt
        }
        _appointments.value = recalculateForDoctor(updated, doctor)
        dispatchAlertsForActiveTurn(target.hospitalId, target.doctorId, target.dateIso)
    }

    override fun cancelAppointment(appointmentId: String) {
        val target = _appointments.value.firstOrNull { it.id == appointmentId } ?: return
        val doctor = _doctors.value.firstOrNull { it.id == target.doctorId } ?: return
        val updated = _appointments.value.map { appt ->
            if (appt.id == appointmentId) {
                appt.copy(status = QueueStatus.CANCELLED, alertStatus = AlertDeliveryStatus.NONE)
            } else appt
        }
        _appointments.value = recalculateForDoctor(updated, doctor)
        dispatchAlertsForActiveTurn(target.hospitalId, target.doctorId, target.dateIso)
    }

    override fun toggleEmergencyPriority(appointmentId: String) {
        val target = _appointments.value.firstOrNull { it.id == appointmentId } ?: return
        val doctor = _doctors.value.firstOrNull { it.id == target.doctorId } ?: return
        val updated = _appointments.value.map { appt ->
            if (appt.id == appointmentId) {
                val nowEmergency = !appt.isEmergencyPriority
                val nextNotes = if (nowEmergency && !appt.notes.contains("Emergency", ignoreCase = true)) {
                    listOfNotNull(appt.notes.ifBlank { null }, "Emergency priority").joinToString("; ")
                } else {
                    appt.notes
                }
                appt.copy(isEmergencyPriority = nowEmergency, notes = nextNotes)
            } else appt
        }
        _appointments.value = recalculateForDoctor(updated, doctor)
        dispatchAlertsForActiveTurn(target.hospitalId, target.doctorId, target.dateIso)
    }

    override fun updateAppointmentQueueAndTiming(
        appointmentId: String,
        newQueueNumber: Int?,
        newIssuedTiming: String,
        staffName: String,
        staffRole: UserRole
    ): Result<Unit> {
        val target = _appointments.value.firstOrNull { it.id == appointmentId }
            ?: return Result.failure(IllegalArgumentException("Appointment not found"))
        val doctor = _doctors.value.firstOrNull { it.id == target.doctorId }
            ?: return Result.failure(IllegalArgumentException("Doctor not found"))

        if (newQueueNumber != null && newQueueNumber <= 0) {
            return Result.failure(IllegalArgumentException("Queue number must be positive"))
        }

        val cleanTiming = newIssuedTiming.trim()
        val desiredQ = newQueueNumber ?: target.queueNumber
        val conflicting = if (desiredQ != target.queueNumber) {
            _appointments.value.firstOrNull {
                it.hospitalId == target.hospitalId &&
                    it.doctorId == target.doctorId &&
                    it.dateIso == target.dateIso &&
                    it.queueNumber == desiredQ &&
                    it.id != target.id
            }
        } else {
            null
        }

        val updated = _appointments.value.map { appt ->
            when (appt.id) {
                target.id -> appt.copy(
                    queueNumber = desiredQ,
                    issuedTimingDisplay = cleanTiming.ifBlank { appt.issuedTimingDisplay.ifBlank { appt.sessionName } }
                )
                conflicting?.id -> appt.copy(queueNumber = target.queueNumber)
                else -> appt
            }
        }
        _appointments.value = recalculateForDoctor(updated, doctor)
        dispatchAlertsForActiveTurn(target.hospitalId, target.doctorId, target.dateIso)
        addAuditLog(
            staffName = staffName,
            role = staffRole,
            summary = "Issued Q-$desiredQ timing '${cleanTiming.ifBlank { target.sessionName }}' for ${target.bookingRef}"
        )
        return Result.success(Unit)
    }

    override fun acknowledgePatientAlert(appointmentId: String, turnKey: String) {
        _appointments.value = _appointments.value.map { appt ->
            if (appt.id == appointmentId && (turnKey.isBlank() || appt.alertedTurnKey == turnKey || appt.alertedTurnKey.isBlank())) {
                appt.copy(alertStatus = AlertDeliveryStatus.DELIVERED)
            } else {
                appt
            }
        }
        val nextLogs = _queueAlertLogs.value.map { log ->
            if (log.appointmentId == appointmentId && (turnKey.isBlank() || log.turnKey == turnKey)) {
                log.copy(status = AlertDeliveryStatus.DELIVERED)
            } else {
                log
            }
        }
        _queueAlertLogs.value = nextLogs
        draftStore?.saveQueueAlertLogs(nextLogs)
    }

    override suspend fun ackPublicAlert(hospitalId: String, bookingRef: String, turnKey: String) {
        val target = _appointments.value.firstOrNull {
            it.hospitalId == hospitalId && it.bookingRef.equals(bookingRef, ignoreCase = true)
        } ?: return
        acknowledgePatientAlert(target.id, turnKey)
    }

    override suspend fun retryPendingAlerts(): Int = 0

    private fun dispatchAlertsForActiveTurn(hospitalId: String, doctorId: String, dateIso: String) {
        val scopeList = _appointments.value.filter {
            it.hospitalId == hospitalId && it.doctorId == doctorId && it.dateIso == dateIso
        }
        val activeConsult = scopeList.firstOrNull { it.status == QueueStatus.IN_CONSULTATION } ?: return
        val turnKey = QueueCalculator.computeAlertTurnKey(activeConsult)
        if (turnKey.isBlank()) return

        val nextThree = QueueCalculator.selectNextEligibleForAlert(scopeList, limit = 3)
        val newlyAlertedLogs = mutableListOf<QueueAlertLog>()
        val alertedIds = mutableSetOf<String>()
        val nowClock = currentClockText()
        val isOnlineNow = isOnline.value

        nextThree.forEach { candidate ->
            val dedupKey = "$turnKey::${candidate.id}"
            val alreadySent = dedupKey in dispatchedAlertKeys ||
                (candidate.alertedTurnKey == turnKey &&
                    (candidate.alertStatus == AlertDeliveryStatus.SENT ||
                        candidate.alertStatus == AlertDeliveryStatus.DELIVERED))
            if (!alreadySent) {
                dispatchedAlertKeys += dedupKey
                alertedIds += candidate.id
                val status = if (isOnlineNow) AlertDeliveryStatus.SENT else AlertDeliveryStatus.QUEUED_RETRY
                newlyAlertedLogs += QueueAlertLog(
                    id = "alr_${UUID.randomUUID().toString().take(8)}",
                    appointmentId = candidate.id,
                    bookingRef = candidate.bookingRef,
                    queueNumber = candidate.queueNumber,
                    patientName = candidate.patientName,
                    turnKey = turnKey,
                    messageText = QueueCalculator.KANNADA_QUEUE_ALERT_MESSAGE,
                    status = status,
                    createdAtDisplay = nowClock,
                    syncedToCloud = false
                )
            }
        }

        if (alertedIds.isNotEmpty()) {
            _appointments.value = _appointments.value.map { appt ->
                if (appt.id in alertedIds) {
                    appt.copy(
                        alertStatus = if (isOnlineNow) AlertDeliveryStatus.SENT else AlertDeliveryStatus.QUEUED_RETRY,
                        alertedTurnKey = turnKey,
                        lastAlertedAtDisplay = nowClock
                    )
                } else {
                    appt
                }
            }
            val combinedLogs = (newlyAlertedLogs + _queueAlertLogs.value).take(200)
            _queueAlertLogs.value = combinedLogs
            draftStore?.saveDispatchedAlertKeys(dispatchedAlertKeys)
            draftStore?.saveQueueAlertLogs(combinedLogs)
        }
    }

    override fun updateDoctorLocationStatus(
        doctorId: String,
        status: DoctorLocationStatus,
        staffName: String,
        staffRole: UserRole
    ) {
        _doctors.value = _doctors.value.map { doc ->
            if (doc.id == doctorId) doc.copy(locationStatus = status) else doc
        }
        addAuditLog(staffName, staffRole, "Updated location status to ${status.name}")
    }

    override fun updateDoctorChamberStatus(
        doctorId: String,
        status: ChamberStatus,
        delayMinutes: Int,
        staffName: String,
        staffRole: UserRole
    ) {
        var updatedDoc: Doctor? = null
        _doctors.value = _doctors.value.map { doc ->
            if (doc.id == doctorId) {
                val next = doc.copy(
                    chamberStatus = status,
                    delayMinutes = if (status == ChamberStatus.DELAYED) maxOf(15, delayMinutes) else 0,
                    breakActive = if (status == ChamberStatus.IN_CHAMBER_ACTIVE) false else doc.breakActive,
                    breakMinutes = if (status == ChamberStatus.IN_CHAMBER_ACTIVE) 0 else doc.breakMinutes
                )
                updatedDoc = next
                next
            } else doc
        }
        updatedDoc?.let { _appointments.value = recalculateForDoctor(_appointments.value, it) }
        addAuditLog(staffName, staffRole, "Chamber status -> ${status.name} (confirmed bookings preserved)")
    }

    override fun addBreak(doctorId: String, minutes: Int, staffName: String, staffRole: UserRole) {
        var updatedDoc: Doctor? = null
        _doctors.value = _doctors.value.map { doc ->
            if (doc.id == doctorId) {
                val next = doc.copy(
                    breakActive = true,
                    breakMinutes = doc.breakMinutes + minutes,
                    chamberStatus = ChamberStatus.PAUSED_NOT_IN_CHAMBER
                )
                updatedDoc = next
                next
            } else doc
        }
        updatedDoc?.let { _appointments.value = recalculateForDoctor(_appointments.value, it) }
        addAuditLog(staffName, staffRole, "Added ${minutes}m break; estimates recalculated")
    }

    override fun resumeEarly(doctorId: String, staffName: String, staffRole: UserRole) {
        var updatedDoc: Doctor? = null
        _doctors.value = _doctors.value.map { doc ->
            if (doc.id == doctorId) {
                val next = doc.copy(
                    breakActive = false,
                    breakMinutes = 0,
                    delayMinutes = 0,
                    chamberStatus = ChamberStatus.IN_CHAMBER_ACTIVE
                )
                updatedDoc = next
                next
            } else doc
        }
        updatedDoc?.let { _appointments.value = recalculateForDoctor(_appointments.value, it) }
        addAuditLog(staffName, staffRole, "Resumed consultations early")
    }

    override fun extendConsultationHours(
        doctorId: String,
        extraMinutes: Int,
        staffName: String,
        staffRole: UserRole
    ) {
        _doctors.value = _doctors.value.map { doc ->
            if (doc.id == doctorId) {
                doc.copy(
                    sessionEndMinutes = doc.sessionEndMinutes + extraMinutes,
                    extendedMinutes = doc.extendedMinutes + extraMinutes
                )
            } else doc
        }
        addAuditLog(staffName, staffRole, "Extended consultation hours by +${extraMinutes}m")
    }

    override fun setFutureLocationStatus(
        doctorId: String,
        dateIso: String,
        status: DoctorLocationStatus,
        note: String
    ) {
        _doctors.value = _doctors.value.map { doc ->
            if (doc.id == doctorId) {
                val filtered = doc.futureLocationOverrides.filterNot { it.dateIso == dateIso }
                doc.copy(
                    futureLocationOverrides = (filtered + FutureDateStatus(dateIso, status, note))
                        .sortedBy { it.dateIso }
                )
            } else doc
        }
    }

    override fun setScheduleVisibility(
        doctorId: String,
        startDateIso: String,
        endDateIso: String,
        scheduleVisible: Boolean,
        isHolidayOrLeave: Boolean,
        locationStatus: DoctorLocationStatus,
        blockedReason: String,
        staffName: String,
        staffRole: UserRole
    ) {
        val activeDate = _activeDateIso.value
        _doctors.value = _doctors.value.map { doc ->
            if (doc.id == doctorId) {
                val nextRanges = doc.visibilityRanges.filterNot {
                    it.startDateIso == startDateIso && it.endDateIso == endDateIso
                } + ScheduleVisibilityRange(
                    id = "rng_${UUID.randomUUID().toString().take(6)}",
                    doctorId = doctorId,
                    startDateIso = startDateIso,
                    endDateIso = endDateIso,
                    scheduleVisible = scheduleVisible,
                    isHolidayOrLeave = isHolidayOrLeave,
                    blockedReason = blockedReason,
                    locationStatus = locationStatus,
                    chamberStatus = doc.chamberStatus,
                    delayMinutes = doc.delayMinutes
                )
                val appliesToday = activeDate >= startDateIso && activeDate <= endDateIso
                doc.copy(
                    scheduleVisible = if (appliesToday) scheduleVisible else doc.scheduleVisible,
                    isHolidayOrLeave = if (appliesToday) isHolidayOrLeave else doc.isHolidayOrLeave,
                    locationStatus = if (appliesToday) locationStatus else doc.locationStatus,
                    blockedReason = if (appliesToday) blockedReason else doc.blockedReason,
                    visibilityRanges = nextRanges
                )
            } else doc
        }
        addAuditLog(staffName, staffRole, "Schedule $startDateIso..$endDateIso visible=$scheduleVisible leave=$isHolidayOrLeave")
    }

    override fun togglePublishDoctorPhone(doctorId: String, publish: Boolean) {
        _doctors.value = _doctors.value.map { doc ->
            if (doc.id == doctorId) doc.copy(publishContactToPatients = publish) else doc
        }
    }

    override fun submitUpiTransactionRef(appointmentId: String, transactionRef: String, staffName: String) {
        val ref = transactionRef.trim()
        _appointments.value = _appointments.value.map { appt ->
            if (appt.id == appointmentId) {
                appt.copy(
                    paymentMode = PaymentMode.UPI,
                    paymentState = PaymentState.PENDING,
                    transactionRef = ref
                )
            } else appt
        }
        addAuditLog(staffName, UserRole.RECEPTIONIST, "Recorded UPI ref '$ref' (remains PENDING until account verification)")
    }

    override fun updatePayment(
        appointmentId: String,
        mode: PaymentMode,
        state: PaymentState,
        tokenPaid: Int,
        balanceDue: Int,
        notes: String?,
        verifiedByStaff: String,
        transactionRef: String?
    ) {
        val verifiedClock = if (verifiedByStaff.isNotBlank()) currentClockText() else ""
        _appointments.value = _appointments.value.map { appt ->
            if (appt.id == appointmentId) {
                appt.copy(
                    paymentMode = mode,
                    paymentState = state,
                    tokenPaid = tokenPaid,
                    balanceDue = balanceDue,
                    notes = notes ?: appt.notes,
                    verifiedByStaff = verifiedByStaff.ifBlank { appt.verifiedByStaff },
                    verifiedAtDisplay = if (verifiedByStaff.isNotBlank()) verifiedClock else appt.verifiedAtDisplay,
                    transactionRef = transactionRef ?: appt.transactionRef
                )
            } else appt
        }
    }

    /**
     * Replace the in-memory demonstration directory with the authoritative public
     * directory returned by the configured backend. Demo queue and staff records
     * must never leak into a live clinic session.
     */
    fun replacePublicDirectory(hospitals: List<Hospital>, doctors: List<Doctor>) {
        _hospitals.value = hospitals
        _doctors.value = doctors
        if (_activeHospitalId.value !in hospitals.map { it.id }) {
            _activeHospitalId.value = hospitals.firstOrNull()?.id.orEmpty()
        }
        _appointments.value = emptyList()
        _staffMembers.value = emptyList()
        _auditLogs.value = emptyList()
        _savedRegisters.value = emptyList()
    }

    fun clearDemoDirectoryForLiveMode() {
        replacePublicDirectory(emptyList(), emptyList())
    }

    fun replaceStaffDashboardData(
        doctors: List<Doctor>,
        appointments: List<Appointment>,
        staffMembers: List<StaffMember>
    ) {
        _doctors.value = doctors
        _appointments.value = appointments
        _staffMembers.value = staffMembers
    }

    override fun updateHospitalConfig(hospital: Hospital) {
        val current = _hospitals.value
        _hospitals.value = if (current.any { it.id == hospital.id }) {
            current.map { if (it.id == hospital.id) hospital else it }
        } else {
            current + hospital
        }
        if (_activeHospitalId.value.isBlank()) _activeHospitalId.value = hospital.id
    }

    override suspend fun saveHospitalConfig(hospital: Hospital): Result<Unit> {
        updateHospitalConfig(hospital)
        return Result.success(Unit)
    }

    override fun updateDoctorProfile(doctor: Doctor) {
        val current = _doctors.value
        _doctors.value = if (current.any { it.id == doctor.id }) {
            current.map { if (it.id == doctor.id) doctor else it }
        } else {
            current + doctor
        }
    }

    override fun toggleStaffPermission(
        staffId: String,
        canUpdateStatus: Boolean?,
        canVerifyUpi: Boolean?,
        canCloseRegister: Boolean?
    ) {
        _staffMembers.value = _staffMembers.value.map { member ->
            if (member.id == staffId) {
                member.copy(
                    canUpdateDoctorStatus = canUpdateStatus ?: member.canUpdateDoctorStatus,
                    canVerifyUpi = canVerifyUpi ?: member.canVerifyUpi,
                    canCloseRegister = canCloseRegister ?: member.canCloseRegister
                )
            } else member
        }
    }

    override fun recordSavedRegister(
        hospital: Hospital,
        doctor: Doctor,
        closingTimeDisplay: String,
        filePath: String,
        summary: DailySummary
    ): SavedRegisterRecord {
        val record = SavedRegisterRecord(
            id = "reg_${UUID.randomUUID().toString().take(8)}",
            dateIso = _activeDateIso.value,
            hospitalName = hospital.name,
            branchPlace = hospital.branchPlace,
            doctorName = doctor.name,
            closingTimeDisplay = closingTimeDisplay,
            filePath = filePath,
            driveBackupPrepared = hospital.googleDriveConnected,
            summary = summary
        )
        _savedRegisters.value = listOf(record) + _savedRegisters.value
        return record
    }

    override fun startFreshTomorrow(newDateIso: String, staffName: String, registerFilePath: String?) {
        val hospitalId = _activeHospitalId.value
        val currentDate = _activeDateIso.value
        // Clear only active queue for the closed day & hospital; preserve hospitals, doctors, staff, config, and saved registers
        _appointments.value = _appointments.value.filterNot {
            it.hospitalId == hospitalId && it.dateIso == currentDate
        }
        _activeDateIso.value = newDateIso
        addAuditLog(staffName, UserRole.RECEPTIONIST, "Closed register for $currentDate and prepared fresh queue for $newDateIso")
    }

    override suspend fun checkBootstrapStatus(hospitalId: String) {}
    override suspend fun registerClinic(code: String, clinicName: String, branchPlace: String, contactNumber: String, username: String, fullName: String, password: String): Result<StaffSession> =
        Result.failure(UnsupportedOperationException("Clinic registration requires the live secure backend"))
    override suspend fun bootstrapAdmin(hospitalId: String, username: String, fullName: String, password: String, setupSecret: String): Result<StaffSession> =
        Result.failure(UnsupportedOperationException("Use Stage2ClinicRepository"))
    override suspend fun login(hospitalId: String, username: String, password: String): Result<StaffSession> =
        Result.failure(UnsupportedOperationException("Use Stage2ClinicRepository"))
    override suspend fun logout() { _staffSession.value = null }
    override suspend fun requestPasswordReset(username: String): Result<String> =
        Result.failure(UnsupportedOperationException("Use Stage2ClinicRepository"))
    override suspend fun confirmPasswordReset(hospitalId: String, username: String, resetCode: String, newPassword: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Use Stage2ClinicRepository"))
    override suspend fun createStaffAccount(
        username: String,
        fullName: String,
        role: UserRole,
        password: String,
        canUpdateDoctorStatus: Boolean,
        canVerifyUpi: Boolean,
        canCloseRegister: Boolean
    ): Result<StaffMember> {
        val created = StaffMember(
            id = "staff_${UUID.randomUUID().toString().take(8)}",
            hospitalId = _activeHospitalId.value,
            username = username.trim().lowercase(Locale.US),
            name = fullName.trim(),
            role = role,
            canUpdateDoctorStatus = canUpdateDoctorStatus,
            canVerifyUpi = canVerifyUpi,
            canCloseRegister = canCloseRegister,
            canManageStaff = role == UserRole.ADMIN,
            canManageDrive = role == UserRole.ADMIN
        )
        _staffMembers.value = _staffMembers.value + created
        return Result.success(created)
    }
    override suspend fun getDriveConnectInfo(): Result<DriveConnectInfo> =
        Result.success(DriveConnectInfo(false, null, listOf("DOCTOR_VISIT_API_BASE_URL", "GOOGLE_OAUTH_CLIENT_ID", "GOOGLE_OAUTH_CLIENT_SECRET")))
    override suspend fun retryPendingDriveUploads(): Int = 0
    override suspend fun disconnectDrive() {}
    override suspend fun refreshUsageMetrics() {
        _usageMetrics.value = CloudUsageMetrics(
            appointmentsCount = _appointments.value.size,
            activeQueueCount = _appointments.value.count { it.status == QueueStatus.WAITING || it.status == QueueStatus.IN_CONSULTATION },
            auditLogsCount = _auditLogs.value.size,
            savedRegistersCount = _savedRegisters.value.size
        )
    }
    override suspend fun refreshFromBackend() {}
    override suspend fun refreshLicenseStatus(): Result<ClinicLicenseStatus> =
        Result.failure(UnsupportedOperationException("Licence status is available only for registered clinics connected to the secure backend."))
    override suspend fun resolveStaffQr(payload: String): Result<Appointment> = Result.failure(IllegalStateException("Server QR verification is unavailable in demo mode."))
    override suspend fun confirmStaffQrArrival(payload: String): Result<String> = Result.failure(IllegalStateException("Server arrival confirmation is unavailable in demo mode."))

    private fun recalculateForDoctor(list: List<Appointment>, doctor: Doctor): List<Appointment> {
        val activeDate = _activeDateIso.value
        val matching = list.filter { it.hospitalId == doctor.hospitalId && it.dateIso == activeDate }
        val others = list.filterNot { it.hospitalId == doctor.hospitalId && it.dateIso == activeDate }
        val recalculated = QueueCalculator.recalculateEstimates(matching, doctor)
        return others + recalculated
    }

    private fun addAuditLog(staffName: String, role: UserRole, summary: String) {
        val entry = StatusAuditEntry(
            id = "aud_${UUID.randomUUID().toString().take(6)}",
            timestampDisplay = currentClockText(),
            staffName = staffName,
            staffRole = role,
            actionSummary = summary
        )
        _auditLogs.value = (listOf(entry) + _auditLogs.value).take(25)
    }

    private fun currentClockText(): String {
        return SimpleDateFormat("hh:mm a", Locale.US).format(Date())
    }
}
