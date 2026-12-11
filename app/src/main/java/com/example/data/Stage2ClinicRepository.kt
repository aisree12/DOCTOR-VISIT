package com.example.data

import android.content.Context
import android.util.Base64
import com.example.BuildConfig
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
import com.example.domain.model.DriveBackupStatus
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class Stage2ClinicRepository(
    context: Context,
    private val apiClient: CloudflareApiClient = CloudflareApiClient(
        ClinicServerPreferences.selectedBaseUrl(context.applicationContext)
    ),
    private val networkMonitor: NetworkMonitor = NetworkMonitor(context.applicationContext),
    private val draftStore: OfflineDraftStore = OfflineDraftStore(
        context.applicationContext,
        ClinicServerPreferences.localPartitionKey(context.applicationContext)
    ),
    private val localRepo: DemoClinicRepository = DemoClinicRepository(draftStore)
) : ClinicRepository {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionVault = StaffSessionVault(context.applicationContext)

    override val hospitals: StateFlow<List<Hospital>> = localRepo.hospitals
    override val doctors: StateFlow<List<Doctor>> = localRepo.doctors
    override val activeHospitalId: StateFlow<String> = localRepo.activeHospitalId
    override val appointments: StateFlow<List<Appointment>> = localRepo.appointments
    override val staffMembers: StateFlow<List<StaffMember>> = localRepo.staffMembers
    override val auditLogs: StateFlow<List<StatusAuditEntry>> = localRepo.auditLogs
    override val savedRegisters: StateFlow<List<SavedRegisterRecord>> = localRepo.savedRegisters
    override val activeDateIso: StateFlow<String> = localRepo.activeDateIso
    private val _calendarPatientCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    override val calendarPatientCounts: StateFlow<Map<String, Int>> = _calendarPatientCounts.asStateFlow()

    override fun selectDate(dateIso: String) {
        if (!dateIso.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return
        localRepo.selectDate(dateIso)
        repoScope.launch { refreshFromBackend() }
    }

    override val isOnline: StateFlow<Boolean> = networkMonitor.isOnline
    override val backendConfigured: Boolean get() = apiClient.isConfigured

    private val _staffSession = MutableStateFlow<StaffSession?>(sessionVault.load())
    override val staffSession: StateFlow<StaffSession?> = _staffSession.asStateFlow()

    private val _adminClaimRequired = MutableStateFlow(true)
    override val adminClaimRequired: StateFlow<Boolean> = _adminClaimRequired.asStateFlow()

    private val _pendingBookingDrafts = MutableStateFlow(draftStore.loadPendingDrafts())
    override val pendingBookingDrafts: StateFlow<List<PendingBookingDraft>> = _pendingBookingDrafts.asStateFlow()

    private val _pendingDriveUploads = MutableStateFlow(draftStore.loadPendingDriveUploads())
    override val pendingDriveUploads: StateFlow<List<PendingDriveUpload>> = _pendingDriveUploads.asStateFlow()

    private val _usageMetrics = MutableStateFlow(CloudUsageMetrics())
    override val usageMetrics: StateFlow<CloudUsageMetrics> = _usageMetrics.asStateFlow()

    override val queueAlertLogs: StateFlow<List<QueueAlertLog>> = localRepo.queueAlertLogs

    init {
        _staffSession.value?.let { restored ->
            if (System.currentTimeMillis() >= restored.expiresAtMs) {
                _staffSession.value = null
                sessionVault.clear()
            } else {
                localRepo.selectHospital(restored.hospitalId)
            }
        }
        // Never show hard-coded demonstration clinics while a real backend is configured.
        if (apiClient.isConfigured) localRepo.clearDemoDirectoryForLiveMode()
        refreshLocalAdminClaimFlag(activeHospitalId.value)
        repoScope.launch {
            if (apiClient.isConfigured && isOnline.value) {
                refreshFromBackend()
                val hospitalId = activeHospitalId.value
                if (hospitalId.isNotBlank()) checkBootstrapStatus(hospitalId)
            } else if (!apiClient.isConfigured) {
                checkBootstrapStatus(activeHospitalId.value)
            }
        }
    }

    private fun activeSessionOrNull(): StaffSession? {
        val current = _staffSession.value ?: return null
        if (System.currentTimeMillis() > current.expiresAtMs) {
            _staffSession.value = null
            sessionVault.clear()
            return null
        }
        return current
    }

    private fun refreshLocalAdminClaimFlag(hospitalId: String) {
        val creds = draftStore.loadLocalStaffCredentials()
        _adminClaimRequired.value = creds.none { it.hospitalId == hospitalId }
    }

    override fun selectHospital(hospitalId: String) {
        val previous = activeHospitalId.value
        localRepo.selectHospital(hospitalId)
        if (previous != hospitalId) {
            // Do not carry a session from Hospital A into Hospital B
            val sess = _staffSession.value
            if (sess != null && sess.hospitalId != hospitalId) {
                _staffSession.value = null
                sessionVault.clear()
            }
            refreshLocalAdminClaimFlag(hospitalId)
            repoScope.launch { checkBootstrapStatus(hospitalId) }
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
        val hospital = hospitals.value.firstOrNull { it.id == hospitalId }
            ?: return Result.failure(IllegalArgumentException("Hospital not found"))
        val doctor = doctors.value.firstOrNull { it.id == doctorId }
            ?: return Result.failure(IllegalArgumentException("Doctor not found"))

        val issues = BookingValidator.validatePatientForm(patientName, mobileNumber, villagePlace)
        if (issues.isNotEmpty()) {
            return Result.failure(IllegalArgumentException(issues.first().name))
        }

        val block = BookingValidator.checkBookingAllowed(doctor, hospital, dateIso, staffOverride)
        if (block != null) {
            return Result.failure(IllegalStateException(block.name))
        }

        // Queue numbers must only come from the live server after payment is verified.
        // Do not let an offline/local fallback issue a patient-facing queue ticket.
        if (!isOnline.value || !apiClient.isConfigured) {
            if (bookingType == BookingType.ONLINE_PATIENT) {
                val draft = saveOfflineDraft(
                    hospitalId = hospitalId,
                    doctorId = doctorId,
                    dateIso = dateIso,
                    arrivalWindow = arrivalWindow,
                    patientName = patientName,
                    mobileNumber = mobileNumber,
                    phoneOwner = phoneOwner,
                    villagePlace = villagePlace,
                    payTokenNowViaUpi = payTokenNowViaUpi,
                    lastError = if (!isOnline.value) "Offline — saved locally, not confirmed" else "Live clinic server is not configured"
                )
                return Result.failure(OfflineDraftSavedException(draft))
            }
            return Result.failure(IllegalStateException("Connect to the clinic server before issuing a paid walk-in queue number."))
        }

        // This synchronous legacy entry point cannot wait for server-side payment
        // verification. Force callers onto submitBookingAsync, which obtains the
        // authoritative queue number only from the backend.
        return Result.failure(
            IllegalStateException("Please use the secure online booking flow to confirm payment and receive a queue number.")
        )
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
    ): Result<Appointment> {
        val hospital = hospitals.value.firstOrNull { it.id == hospitalId }
            ?: return Result.failure(IllegalArgumentException("Hospital not found"))
        val doctor = doctors.value.firstOrNull { it.id == doctorId }
            ?: return Result.failure(IllegalArgumentException("Doctor not found"))

        val issues = BookingValidator.validatePatientForm(patientName, mobileNumber, villagePlace)
        if (issues.isNotEmpty()) {
            return Result.failure(IllegalArgumentException(issues.first().name))
        }

        val block = BookingValidator.checkBookingAllowed(doctor, hospital, dateIso, staffOverride)
        if (block != null) {
            return Result.failure(IllegalStateException(block.name))
        }

        if (!isOnline.value) {
            if (bookingType == BookingType.ONLINE_PATIENT) {
                val draft = saveOfflineDraft(
                    hospitalId = hospitalId,
                    doctorId = doctorId,
                    dateIso = dateIso,
                    arrivalWindow = arrivalWindow,
                    patientName = patientName,
                    mobileNumber = mobileNumber,
                    phoneOwner = phoneOwner,
                    villagePlace = villagePlace,
                    payTokenNowViaUpi = payTokenNowViaUpi,
                    lastError = "Device offline"
                )
                return Result.failure(OfflineDraftSavedException(draft))
            }
            // Staff walk-ins must not receive a local queue number without server-side payment recording.
            return Result.failure(
                IllegalStateException("Internet connection is required to record full payment and issue a queue number.")
            )
        }

        if (apiClient.isConfigured) {
            val sess = activeSessionOrNull()
            val isStaffCall = bookingType != BookingType.ONLINE_PATIENT && sess != null
            val idempotencyKey = "bk_${UUID.randomUUID()}"
            val remoteResult = apiClient.createBooking(
                token = sess?.token,
                isStaffCall = isStaffCall,
                hospitalId = hospitalId,
                doctorId = doctorId,
                operatingDate = dateIso,
                arrivalWindow = arrivalWindow,
                patientName = patientName.trim(),
                mobileNumber = mobileNumber.filter(Char::isDigit),
                phoneOwner = phoneOwner,
                villagePlace = villagePlace.trim(),
                bookingType = bookingType,
                payTokenNowViaUpi = payTokenNowViaUpi,
                bookingPaymentRupees = bookingPaymentRupees,
                idempotencyKey = idempotencyKey,
                notes = notes.trim(),
                staffOverride = staffOverride
            )
            remoteResult.onSuccess { json ->
                val bookingObj = json.getJSONObject("booking")
                val appt = Appointment(
                    id = bookingObj.getString("id"),
                    bookingRef = bookingObj.getString("bookingRef"),
                    qrVerificationToken = bookingObj.optString("qrVerificationToken", bookingObj.getString("bookingRef")),
                    hospitalId = hospitalId,
                    doctorId = doctorId,
                    dateIso = bookingObj.optString("operatingDate", dateIso),
                    queueNumber = bookingObj.optInt("queueNumber", 0),
                    patientName = patientName.trim(),
                    mobileNumber = mobileNumber.filter(Char::isDigit),
                    phoneOwner = phoneOwner,
                    villagePlace = villagePlace.trim(),
                    arrivalWindow = arrivalWindow,
                    estimatedConsultMinutes = bookingObj.optInt("estimatedConsultMinutes", arrivalWindow.startMinutesFromMidnight),
                    bookingType = bookingType,
                    status = QueueStatus.valueOf(bookingObj.optString("status", "WAITING")),
                    feeTotal = bookingObj.optInt("feeRupees", hospital.consultationFee),
                    tokenPaid = bookingObj.optInt("tokenPaidRupees", 0),
                    balanceDue = bookingObj.optInt("balanceDueRupees", hospital.consultationFee),
                    paymentMode = PaymentMode.valueOf(bookingObj.optString("paymentMode", "UNPAID")),
                    paymentState = PaymentState.valueOf(bookingObj.optString("verificationState", "PENDING")),
                    notes = notes.trim(),
                    createdAtDisplay = currentClockText(),
                    sessionName = bookingObj.optString("sessionName", ""),
                    sessionStartMinutes = bookingObj.optInt("sessionStartMinutes", 0),
                    sessionEndMinutes = bookingObj.optInt("sessionEndMinutes", 0),
                    issuedTimingDisplay = bookingObj.optString("issuedTimingLabel", bookingObj.optString("sessionName", "")),
                    consultStartedAtMs = parseIsoMillis(bookingObj.optString("consultStartedAt", "")),
                    consultEndedAtMs = parseIsoMillis(bookingObj.optString("consultEndedAt", "")),
                    actualConsultDurationSeconds = bookingObj.optInt("actualDurationSeconds", 0),
                    alertStatus = enumOrDefault(bookingObj.optString("alertStatus"), AlertDeliveryStatus.NONE),
                    alertedTurnKey = bookingObj.optString("alertTurnKey", ""),
                    lastAlertedAtDisplay = bookingObj.optString("lastAlertedAt", "")
                )
                refreshFromBackend()
                return Result.success(appt)
            }.onFailure { err ->
                if (err is IOException && bookingType == BookingType.ONLINE_PATIENT) {
                    val draft = saveOfflineDraft(
                        hospitalId = hospitalId,
                        doctorId = doctorId,
                        dateIso = dateIso,
                        arrivalWindow = arrivalWindow,
                        patientName = patientName,
                        mobileNumber = mobileNumber,
                        phoneOwner = phoneOwner,
                        villagePlace = villagePlace,
                        payTokenNowViaUpi = payTokenNowViaUpi,
                        lastError = err.message ?: "Network timeout"
                    )
                    return Result.failure(OfflineDraftSavedException(draft))
                }
                return Result.failure(err)
            }
        }

        if (bookingType == BookingType.ONLINE_PATIENT) {
            val draft = saveOfflineDraft(
                hospitalId = hospitalId,
                doctorId = doctorId,
                dateIso = dateIso,
                arrivalWindow = arrivalWindow,
                patientName = patientName,
                mobileNumber = mobileNumber,
                phoneOwner = phoneOwner,
                villagePlace = villagePlace,
                payTokenNowViaUpi = payTokenNowViaUpi,
                lastError = "Live clinic server is not configured — booking is not confirmed"
            )
            return Result.failure(OfflineDraftSavedException(draft))
        }
        return Result.failure(IllegalStateException("Live clinic server is required to record payment and issue a queue number."))
    }

    private fun saveOfflineDraft(
        hospitalId: String,
        doctorId: String,
        dateIso: String,
        arrivalWindow: ArrivalWindow,
        patientName: String,
        mobileNumber: String,
        phoneOwner: PhoneOwner,
        villagePlace: String,
        payTokenNowViaUpi: Boolean,
        lastError: String
    ): PendingBookingDraft {
        val draft = PendingBookingDraft(
            id = "drf_${UUID.randomUUID().toString().take(8)}",
            hospitalId = hospitalId,
            doctorId = doctorId,
            dateIso = dateIso,
            arrivalWindow = arrivalWindow,
            patientName = patientName.trim(),
            mobileNumber = mobileNumber.filter(Char::isDigit),
            phoneOwner = phoneOwner,
            villagePlace = villagePlace.trim(),
            payTokenNowViaUpi = payTokenNowViaUpi,
            idempotencyKey = "bk_${UUID.randomUUID()}",
            createdAtDisplay = currentClockText(),
            lastError = lastError
        )
        val next = _pendingBookingDrafts.value + draft
        _pendingBookingDrafts.value = next
        draftStore.savePendingDrafts(next)
        return draft
    }

    override suspend fun claimPublicQueueNumber(
        hospitalId: String,
        bookingRef: String,
        qrVerificationToken: String
    ): Result<Int> {
        if (!isOnline.value || !apiClient.isConfigured) {
            return Result.failure(IllegalStateException("Connect to the internet to issue your queue number."))
        }
        return apiClient.claimPublicQueueNumber(hospitalId, bookingRef, qrVerificationToken).map { response ->
            refreshFromBackend()
            response.optInt("queueNumber", 0).takeIf { it > 0 }
                ?: throw IllegalStateException("The server did not return a queue number.")
        }
    }

    override suspend fun retryPendingBookingDrafts(): Int {
        networkMonitor.refresh()
        if (!isOnline.value) return 0
        val current = _pendingBookingDrafts.value
        if (current.isEmpty()) return 0

        val remaining = mutableListOf<PendingBookingDraft>()
        var syncedCount = 0

        for (draft in current) {
            val res = if (apiClient.isConfigured) {
                apiClient.createBooking(
                    token = activeSessionOrNull()?.token,
                    isStaffCall = false,
                    hospitalId = draft.hospitalId,
                    doctorId = draft.doctorId,
                    operatingDate = draft.dateIso,
                    arrivalWindow = draft.arrivalWindow,
                    patientName = draft.patientName,
                    mobileNumber = draft.mobileNumber,
                    phoneOwner = draft.phoneOwner,
                    villagePlace = draft.villagePlace,
                    bookingType = BookingType.ONLINE_PATIENT,
                    payTokenNowViaUpi = draft.payTokenNowViaUpi,
                    idempotencyKey = draft.idempotencyKey,
                    notes = "Synced from offline draft",
                    staffOverride = false
                ).map { Unit }
            } else {
                localRepo.createBooking(
                    hospitalId = draft.hospitalId,
                    doctorId = draft.doctorId,
                    dateIso = draft.dateIso,
                    arrivalWindow = draft.arrivalWindow,
                    patientName = draft.patientName,
                    mobileNumber = draft.mobileNumber,
                    phoneOwner = draft.phoneOwner,
                    villagePlace = draft.villagePlace,
                    bookingType = BookingType.ONLINE_PATIENT,
                    payTokenNowViaUpi = draft.payTokenNowViaUpi,
                    notes = "Synced from offline draft"
                ).map { Unit }
            }

            if (res.isSuccess) {
                syncedCount += 1
            } else {
                val msg = res.exceptionOrNull()?.message ?: "Sync failed"
                // Keep draft only on transient error; drop blocked/invalid drafts only after updating error
                remaining += draft.copy(lastError = msg)
            }
        }

        _pendingBookingDrafts.value = remaining
        draftStore.savePendingDrafts(remaining)
        if (syncedCount > 0 && apiClient.isConfigured) {
            refreshFromBackend()
        }
        return syncedCount
    }

    override fun startConsultation(appointmentId: String): Result<Unit> {
        val localResult = localRepo.startConsultation(appointmentId)
        if (localResult.isSuccess) {
            syncQueueAction(appointmentId, "START_CONSULTATION")
        }
        return localResult
    }

    override fun completeConsultation(appointmentId: String): Result<Unit> {
        val localResult = localRepo.completeConsultation(appointmentId)
        if (localResult.isSuccess) {
            syncQueueAction(appointmentId, "COMPLETE_CONSULTATION")
        }
        return localResult
    }

    override fun markAbsent(appointmentId: String) {
        localRepo.markAbsent(appointmentId)
        syncQueueAction(appointmentId, "MARK_ABSENT")
    }

    override fun markPatientReturnedPriority(appointmentId: String) {
        localRepo.markPatientReturnedPriority(appointmentId)
        syncQueueAction(appointmentId, "MARK_RETURNED_PRIORITY")
    }

    override fun cancelAppointment(appointmentId: String) {
        localRepo.cancelAppointment(appointmentId)
        syncQueueAction(appointmentId, "CANCEL")
    }

    override fun toggleEmergencyPriority(appointmentId: String) {
        localRepo.toggleEmergencyPriority(appointmentId)
        syncQueueAction(appointmentId, "TOGGLE_EMERGENCY")
    }

    override fun updateAppointmentQueueAndTiming(
        appointmentId: String,
        newQueueNumber: Int?,
        newIssuedTiming: String,
        staffName: String,
        staffRole: UserRole
    ): Result<Unit> {
        val res = localRepo.updateAppointmentQueueAndTiming(
            appointmentId = appointmentId,
            newQueueNumber = newQueueNumber,
            newIssuedTiming = newIssuedTiming,
            staffName = staffName,
            staffRole = staffRole
        )
        if (res.isSuccess) {
            val sess = activeSessionOrNull()
            if (sess != null && apiClient.isConfigured && isOnline.value) {
                repoScope.launch {
                    apiClient.updateQueueTiming(sess.token, appointmentId, newQueueNumber, newIssuedTiming)
                        .onSuccess { refreshFromBackend() }
                }
            }
        }
        return res
    }

    override fun acknowledgePatientAlert(appointmentId: String, turnKey: String) {
        localRepo.acknowledgePatientAlert(appointmentId, turnKey)
        val target = appointments.value.firstOrNull { it.id == appointmentId } ?: return
        if (apiClient.isConfigured && isOnline.value) {
            repoScope.launch {
                apiClient.ackPublicAlert(target.hospitalId, target.bookingRef, turnKey)
            }
        }
    }

    override suspend fun ackPublicAlert(hospitalId: String, bookingRef: String, turnKey: String) {
        localRepo.ackPublicAlert(hospitalId, bookingRef, turnKey)
        if (apiClient.isConfigured && isOnline.value) {
            apiClient.ackPublicAlert(hospitalId, bookingRef, turnKey)
        }
    }

    override suspend fun retryPendingAlerts(): Int {
        networkMonitor.refresh()
        if (!isOnline.value) return 0
        val pendingLogs = queueAlertLogs.value.filter { it.status == AlertDeliveryStatus.QUEUED_RETRY }
        if (pendingLogs.isEmpty()) return 0

        val sess = activeSessionOrNull()
        if (apiClient.isConfigured && sess != null) {
            val active = appointments.value.firstOrNull { it.status == QueueStatus.IN_CONSULTATION }
            if (active != null) {
                apiClient.performQueueAction(sess.token, active.id, "START_CONSULTATION")
                    .onSuccess { refreshFromBackend() }
            }
        }
        return pendingLogs.size
    }

    private fun syncQueueAction(appointmentId: String, action: String) {
        val sess = activeSessionOrNull() ?: return
        if (!apiClient.isConfigured || !isOnline.value) return
        repoScope.launch {
            apiClient.performQueueAction(sess.token, appointmentId, action)
                .onSuccess { refreshFromBackend() }
        }
    }

    override fun updateDoctorLocationStatus(
        doctorId: String,
        status: DoctorLocationStatus,
        staffName: String,
        staffRole: UserRole
    ) {
        localRepo.updateDoctorLocationStatus(doctorId, status, staffName, staffRole)
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value) {
            repoScope.launch {
                apiClient.updateDoctorStatus(
                    token = sess.token,
                    doctorId = doctorId,
                    operatingDate = activeDateIso.value,
                    locationStatus = status
                )
            }
        }
    }

    override fun updateDoctorChamberStatus(
        doctorId: String,
        status: ChamberStatus,
        delayMinutes: Int,
        staffName: String,
        staffRole: UserRole
    ) {
        localRepo.updateDoctorChamberStatus(doctorId, status, delayMinutes, staffName, staffRole)
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value) {
            repoScope.launch {
                apiClient.updateDoctorStatus(
                    token = sess.token,
                    doctorId = doctorId,
                    operatingDate = activeDateIso.value,
                    chamberStatus = status,
                    delayMinutes = if (status == ChamberStatus.DELAYED) maxOf(15, delayMinutes) else 0,
                    breakActive = if (status == ChamberStatus.IN_CHAMBER_ACTIVE) false else null
                )
            }
        }
    }

    override fun addBreak(doctorId: String, minutes: Int, staffName: String, staffRole: UserRole) {
        localRepo.addBreak(doctorId, minutes, staffName, staffRole)
        val doc = doctors.value.firstOrNull { it.id == doctorId }
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value && doc != null) {
            repoScope.launch {
                apiClient.updateDoctorStatus(
                    token = sess.token,
                    doctorId = doctorId,
                    operatingDate = activeDateIso.value,
                    chamberStatus = ChamberStatus.PAUSED_NOT_IN_CHAMBER,
                    breakActive = true,
                    breakMinutes = doc.breakMinutes
                )
            }
        }
    }

    override fun resumeEarly(doctorId: String, staffName: String, staffRole: UserRole) {
        localRepo.resumeEarly(doctorId, staffName, staffRole)
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value) {
            repoScope.launch {
                apiClient.updateDoctorStatus(
                    token = sess.token,
                    doctorId = doctorId,
                    operatingDate = activeDateIso.value,
                    chamberStatus = ChamberStatus.IN_CHAMBER_ACTIVE,
                    breakActive = false,
                    breakMinutes = 0,
                    delayMinutes = 0
                )
            }
        }
    }

    override fun extendConsultationHours(doctorId: String, extraMinutes: Int, staffName: String, staffRole: UserRole) {
        localRepo.extendConsultationHours(doctorId, extraMinutes, staffName, staffRole)
    }

    override fun setFutureLocationStatus(doctorId: String, dateIso: String, status: DoctorLocationStatus, note: String) {
        localRepo.setFutureLocationStatus(doctorId, dateIso, status, note)
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value) {
            repoScope.launch {
                apiClient.setScheduleVisibilityRange(
                    token = sess.token,
                    doctorId = doctorId,
                    startDate = dateIso,
                    endDate = dateIso,
                    scheduleVisible = true,
                    isHolidayOrLeave = status == DoctorLocationStatus.OUT_OF_STATION,
                    locationStatus = status,
                    blockedReason = note
                ).onSuccess {
                    apiClient.fetchStaffDashboard(sess.token, activeDateIso.value).onSuccess { dashboard ->
                        applyHospitalDashboardJson(dashboard)
                        applyStaffDashboardCollections(dashboard)
                    }
                }.onFailure {
                    refreshFromBackend()
                }
            }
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
        localRepo.setScheduleVisibility(
            doctorId = doctorId,
            startDateIso = startDateIso,
            endDateIso = endDateIso,
            scheduleVisible = scheduleVisible,
            isHolidayOrLeave = isHolidayOrLeave,
            locationStatus = locationStatus,
            blockedReason = blockedReason,
            staffName = staffName,
            staffRole = staffRole
        )
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value) {
            repoScope.launch {
                apiClient.setScheduleVisibilityRange(
                    token = sess.token,
                    doctorId = doctorId,
                    startDate = startDateIso,
                    endDate = endDateIso,
                    scheduleVisible = scheduleVisible,
                    isHolidayOrLeave = isHolidayOrLeave,
                    locationStatus = locationStatus,
                    blockedReason = blockedReason
                ).onSuccess {
                    apiClient.fetchStaffDashboard(sess.token, activeDateIso.value).onSuccess { dashboard ->
                        applyHospitalDashboardJson(dashboard)
                        applyStaffDashboardCollections(dashboard)
                    }
                }.onFailure {
                    refreshFromBackend()
                }
            }
        }
    }

    override fun togglePublishDoctorPhone(doctorId: String, publish: Boolean) {
        localRepo.togglePublishDoctorPhone(doctorId, publish)
        val doc = doctors.value.firstOrNull { it.id == doctorId } ?: return
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value && sess.role == UserRole.ADMIN) {
            repoScope.launch {
                apiClient.updateDoctorProfile(
                    token = sess.token,
                    doctorId = doc.id,
                    name = doc.name,
                    speciality = doc.speciality,
                    publishContactToPatients = publish,
                    avgConsultMinutes = doc.avgConsultMinutes
                )
            }
        }
    }

    override fun submitUpiTransactionRef(appointmentId: String, transactionRef: String, staffName: String) {
        localRepo.submitUpiTransactionRef(appointmentId, transactionRef, staffName)
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value) {
            repoScope.launch {
                apiClient.updatePayment(
                    token = sess.token,
                    appointmentId = appointmentId,
                    action = "SUBMIT_UPI_REF",
                    transactionRef = transactionRef.trim()
                )
            }
        }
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
        localRepo.updatePayment(appointmentId, mode, state, tokenPaid, balanceDue, notes, verifiedByStaff, transactionRef)
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value) {
            val action = when (state) {
                PaymentState.COLLECTED -> "COLLECT_CASH"
                PaymentState.VERIFIED -> "VERIFY_UPI"
                PaymentState.BALANCE_DUE -> "MARK_BALANCE_DUE"
                PaymentState.REFUNDED -> "REFUND"
                PaymentState.PENDING -> "SUBMIT_UPI_REF"
            }
            repoScope.launch {
                apiClient.updatePayment(
                    token = sess.token,
                    appointmentId = appointmentId,
                    action = action,
                    transactionRef = transactionRef.orEmpty(),
                    note = notes.orEmpty()
                ).onSuccess {
                    refreshFromBackend()
                }
            }
        }
    }

    override fun updateHospitalConfig(hospital: Hospital) {
        localRepo.updateHospitalConfig(hospital)
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value && sess.role == UserRole.ADMIN) {
            repoScope.launch {
                apiClient.updateHospitalSettings(
                    token = sess.token,
                    name = hospital.name,
                    branchPlace = hospital.branchPlace,
                    address = hospital.address,
                    contactNumber = hospital.contactNumber,
                    upiId = hospital.upiId,
                    upiRecipientName = hospital.upiRecipientName,
                    upiQrPayload = hospital.upiQrPayload,
                    consultationFeeRupees = hospital.consultationFee,
                    defaultTokenAdvanceRupees = hospital.defaultTokenAdvance,
                    minimumBookingPaymentRupees = hospital.minimumBookingPayment,
                    retentionPolicyDays = hospital.retentionPolicyDays
                ).onSuccess {
                    // Re-read the saved server record so APK and PWA use the same settings.
                    apiClient.fetchStaffDashboard(sess.token, activeDateIso.value).onSuccess { saved ->
                        applyHospitalDashboardJson(saved)
                    }
                }
            }
        }
    }

    override suspend fun saveHospitalConfig(hospital: Hospital): Result<Unit> {
        val session = activeSessionOrNull()
            ?: return Result.failure(IllegalStateException("Please sign in to the clinic administrator account again."))
        if (!apiClient.isConfigured) return Result.failure(IllegalStateException("Hospital server is not configured on this device."))
        if (!isOnline.value) return Result.failure(IllegalStateException("Internet connection is unavailable. Settings were not synced."))
        if (session.role != UserRole.ADMIN) return Result.failure(IllegalStateException("Only the clinic administrator can save hospital payment settings."))

        return apiClient.updateHospitalSettings(
            token = session.token,
            name = hospital.name,
            branchPlace = hospital.branchPlace,
            address = hospital.address,
            contactNumber = hospital.contactNumber,
            upiId = hospital.upiId,
            upiRecipientName = hospital.upiRecipientName,
            upiQrPayload = hospital.upiQrPayload,
            consultationFeeRupees = hospital.consultationFee,
            defaultTokenAdvanceRupees = hospital.defaultTokenAdvance,
            minimumBookingPaymentRupees = hospital.minimumBookingPayment,
            retentionPolicyDays = hospital.retentionPolicyDays
        ).fold(
            onSuccess = {
                apiClient.fetchStaffDashboard(session.token, activeDateIso.value).fold(
                    onSuccess = { saved ->
                        applyHospitalDashboardJson(saved)
                        val synced = hospitals.value.firstOrNull { it.id == hospital.id }
                        if (synced == null || synced.upiId != hospital.upiId ||
                            synced.upiRecipientName != hospital.upiRecipientName ||
                            synced.upiQrPayload != hospital.upiQrPayload ||
                            synced.minimumBookingPayment != hospital.minimumBookingPayment
                        ) Result.failure(IllegalStateException("Server accepted the update, but verification did not match. Please refresh and try again."))
                        else Result.success(Unit)
                    },
                    onFailure = { error -> Result.failure(IllegalStateException("Settings were sent, but the server could not confirm them: " + error.message, error)) }
                )
            },
            onFailure = { error -> Result.failure(error) }
        )
    }

    override fun updateDoctorProfile(doctor: Doctor) {
        localRepo.updateDoctorProfile(doctor)
        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value && sess.role == UserRole.ADMIN) {
            repoScope.launch {
                apiClient.updateDoctorProfile(
                    token = sess.token,
                    doctorId = doctor.id,
                    name = doctor.name,
                    speciality = doctor.speciality,
                    publishContactToPatients = doctor.publishContactToPatients,
                    avgConsultMinutes = doctor.avgConsultMinutes
                ).onSuccess {
                    apiClient.fetchStaffDashboard(sess.token, activeDateIso.value).onSuccess { dashboard ->
                        applyHospitalDashboardJson(dashboard)
                        applyStaffDashboardCollections(dashboard)
                    }
                }.onFailure {
                    refreshFromBackend()
                }
            }
        }
    }

    override fun toggleStaffPermission(
        staffId: String,
        canUpdateStatus: Boolean?,
        canVerifyUpi: Boolean?,
        canCloseRegister: Boolean?
    ) {
        localRepo.toggleStaffPermission(staffId, canUpdateStatus, canVerifyUpi, canCloseRegister)
        val updated = staffMembers.value.firstOrNull { it.id == staffId } ?: return

        val creds = draftStore.loadLocalStaffCredentials()
        if (creds.any { it.id == staffId }) {
            draftStore.saveLocalStaffCredentials(
                creds.map { cred ->
                    if (cred.id == staffId) {
                        cred.copy(
                            canUpdateDoctorStatus = updated.canUpdateDoctorStatus,
                            canVerifyUpi = updated.canVerifyUpi,
                            canCloseRegister = updated.canCloseRegister
                        )
                    } else cred
                }
            )
        }

        val currentSess = _staffSession.value
        if (currentSess != null && currentSess.staffId == staffId) {
            val isOwner = currentSess.role == UserRole.ADMIN || currentSess.role == UserRole.DOCTOR
            _staffSession.value = currentSess.copy(
                canUpdateDoctorStatus = updated.canUpdateDoctorStatus || isOwner,
                canVerifyUpi = updated.canVerifyUpi || isOwner,
                canCloseRegister = updated.canCloseRegister || isOwner
            )
            _staffSession.value?.let(sessionVault::save)
        }

        val sess = activeSessionOrNull() ?: return
        if (apiClient.isConfigured && isOnline.value && sess.role == UserRole.ADMIN) {
            repoScope.launch {
                apiClient.updateStaffPermissions(
                    token = sess.token,
                    staffUserId = updated.id,
                    canUpdateDoctorStatus = updated.canUpdateDoctorStatus,
                    canVerifyUpi = updated.canVerifyUpi,
                    canCloseRegister = updated.canCloseRegister
                )
            }
        }
    }

    override fun recordSavedRegister(
        hospital: Hospital,
        doctor: Doctor,
        closingTimeDisplay: String,
        filePath: String,
        summary: DailySummary
    ): SavedRegisterRecord {
        return localRepo.recordSavedRegister(hospital, doctor, closingTimeDisplay, filePath, summary)
    }

    override fun startFreshTomorrow(newDateIso: String, staffName: String, registerFilePath: String?) {
        val currentDate = activeDateIso.value
        val hospId = activeHospitalId.value
        val doc = doctors.value.firstOrNull { it.hospitalId == hospId } ?: doctors.value.firstOrNull()
        val lastReg = savedRegisters.value.firstOrNull()

        localRepo.startFreshTomorrow(newDateIso, staffName, registerFilePath)

        val pdfFile = registerFilePath?.let { File(it) } ?: lastReg?.let { File(it.filePath) }
        val sess = activeSessionOrNull()

        if (pdfFile != null && pdfFile.exists()) {
            if (apiClient.isConfigured && isOnline.value && sess != null && doc != null) {
                repoScope.launch {
                    val b64 = Base64.encodeToString(pdfFile.readBytes(), Base64.NO_WRAP)
                    val res = apiClient.closeDailyRegister(
                        token = sess.token,
                        doctorId = doc.id,
                        operatingDate = currentDate,
                        idempotencyKey = "$hospId:${doc.id}:$currentDate",
                        closingTimeDisplay = lastReg?.closingTimeDisplay ?: currentClockText(),
                        localPdfFilename = pdfFile.name,
                        pdfBase64 = b64
                    )
                    res.onSuccess { json ->
                        val status = json.optString("driveBackupStatus", "PENDING_RETRY")
                        if (status == "PENDING_RETRY") {
                            enqueuePendingDriveUpload(
                                registerId = json.optString("registerId", lastReg?.id.orEmpty()),
                                hospitalId = hospId,
                                operatingDate = currentDate,
                                localFilePath = pdfFile.absolutePath
                            )
                        }
                    }.onFailure {
                        enqueuePendingDriveUpload(
                            registerId = lastReg?.id.orEmpty(),
                            hospitalId = hospId,
                            operatingDate = currentDate,
                            localFilePath = pdfFile.absolutePath
                        )
                    }
                }
            } else {
                val hosp = hospitals.value.firstOrNull { it.id == hospId }
                if (hosp?.googleDriveConnected == true) {
                    enqueuePendingDriveUpload(
                        registerId = lastReg?.id.orEmpty(),
                        hospitalId = hospId,
                        operatingDate = currentDate,
                        localFilePath = pdfFile.absolutePath
                    )
                }
            }
        }
    }

    private fun enqueuePendingDriveUpload(
        registerId: String,
        hospitalId: String,
        operatingDate: String,
        localFilePath: String
    ) {
        val nextItem = PendingDriveUpload(
            registerId = registerId.ifBlank { "reg_$operatingDate" },
            hospitalId = hospitalId,
            operatingDate = operatingDate,
            localFilePath = localFilePath,
            lastAttemptDisplay = currentClockText()
        )
        val filtered = _pendingDriveUploads.value.filterNot { it.registerId == nextItem.registerId }
        val next = listOf(nextItem) + filtered
        _pendingDriveUploads.value = next
        draftStore.savePendingDriveUploads(next)
    }

    override suspend fun checkBootstrapStatus(hospitalId: String) {
        if (apiClient.isConfigured && isOnline.value) {
            apiClient.checkBootstrapStatus(hospitalId).onSuccess { required ->
                _adminClaimRequired.value = required
                return
            }
        }
        refreshLocalAdminClaimFlag(hospitalId)
    }

    override suspend fun registerClinic(
        code: String,
        clinicName: String,
        branchPlace: String,
        contactNumber: String,
        username: String,
        fullName: String,
        password: String
    ): Result<StaffSession> {
        if (!apiClient.isConfigured) {
            return Result.failure(IllegalStateException("Clinic registration requires the live secure connection. Please connect to the internet and try again."))
        }
        if (!isOnline.value) {
            return Result.failure(IllegalStateException("Internet connection is required to verify the invitation code."))
        }
        val cleanUser = username.trim().lowercase(Locale.US)
        val cleanName = fullName.trim()
        if (code.isBlank() || clinicName.trim().length < 2 || branchPlace.trim().length < 2 ||
            contactNumber.trim().length < 7 || cleanUser.length < 3 || cleanName.length < 2 || password.length < 8
        ) {
            return Result.failure(IllegalArgumentException("Complete all clinic and doctor details. Password must contain at least 8 characters."))
        }
        return apiClient.registerClinic(code, clinicName, branchPlace, contactNumber, cleanUser, cleanName, password).map { registration ->
            localRepo.updateHospitalConfig(registration.hospital)
            localRepo.selectHospital(registration.hospital.id)
            _staffSession.value = registration.session
            sessionVault.save(registration.session)
            _adminClaimRequired.value = false
            refreshFromBackend()
            registration.session
        }
    }

    override suspend fun bootstrapAdmin(
        hospitalId: String,
        username: String,
        fullName: String,
        password: String,
        setupSecret: String
    ): Result<StaffSession> {
        val cleanUser = username.trim().lowercase(Locale.US)
        val cleanName = fullName.trim()
        if (cleanUser.length < 3 || cleanName.length < 2 || password.length < 8) {
            return Result.failure(IllegalArgumentException("Provide username (>=3), full name, and password (>=8 chars)."))
        }

        if (apiClient.isConfigured && isOnline.value) {
            val res = apiClient.bootstrapAdmin(hospitalId, cleanUser, cleanName, password, setupSecret)
            res.onSuccess { session ->
                _staffSession.value = session
                sessionVault.save(session)
                _adminClaimRequired.value = false
                refreshFromBackend()
                return Result.success(session)
            }
            return res
        }

        // Offline / local pilot claim using PBKDF2-SHA256 with random salt (zero hardcoded passwords)
        val existing = draftStore.loadLocalStaffCredentials()
        if (existing.any { it.hospitalId == hospitalId }) {
            return Result.failure(IllegalStateException("Hospital administrator already claimed. Use Staff Sign-In."))
        }
        val (hashHex, saltHex) = OfflineDraftStore.hashPasswordPbkdf2(password)
        val staffId = "staff_${UUID.randomUUID().toString().take(8)}"
        val newCred = LocalStaffCredential(
            id = staffId,
            hospitalId = hospitalId,
            username = cleanUser,
            fullName = cleanName,
            role = UserRole.ADMIN,
            passwordHashHex = hashHex,
            saltHex = saltHex,
            canUpdateDoctorStatus = true,
            canVerifyUpi = true,
            canCloseRegister = true
        )
        draftStore.saveLocalStaffCredentials(existing + newCred)
        _adminClaimRequired.value = false

        val session = StaffSession(
            token = "local_${UUID.randomUUID()}",
            staffId = staffId,
            hospitalId = hospitalId,
            username = cleanUser,
            fullName = cleanName,
            role = UserRole.ADMIN,
            expiresAtMs = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000,
            canUpdateDoctorStatus = true,
            canVerifyUpi = true,
            canCloseRegister = true,
            canManageStaff = true,
            canManageDrive = true
        )
        _staffSession.value = session
        sessionVault.save(session)
        return Result.success(session)
    }

    override suspend fun login(hospitalId: String, username: String, password: String): Result<StaffSession> {
        val cleanUser = username.trim().lowercase(Locale.US)
        if (cleanUser.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Username and password are required."))
        }

        if (apiClient.isConfigured && isOnline.value) {
            val res = apiClient.login(hospitalId, cleanUser, password)
            res.onSuccess { session ->
                _staffSession.value = session
                sessionVault.save(session)
                refreshFromBackend()
                return Result.success(session)
            }
            return res
        }

        val creds = draftStore.loadLocalStaffCredentials()
        val match = creds.firstOrNull { it.hospitalId == hospitalId && it.username == cleanUser }
            ?: return Result.failure(IllegalArgumentException("Invalid username or password for this clinic."))
        if (!OfflineDraftStore.verifyPasswordPbkdf2(password, match.passwordHashHex, match.saltHex)) {
            return Result.failure(IllegalArgumentException("Invalid username or password for this clinic."))
        }

        val isOwner = match.role == UserRole.ADMIN || match.role == UserRole.DOCTOR
        val session = StaffSession(
            token = "local_${UUID.randomUUID()}",
            staffId = match.id,
            hospitalId = match.hospitalId,
            username = match.username,
            fullName = match.fullName,
            role = match.role,
            expiresAtMs = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000,
            canUpdateDoctorStatus = match.canUpdateDoctorStatus || isOwner,
            canVerifyUpi = match.canVerifyUpi || isOwner,
            canCloseRegister = match.canCloseRegister || isOwner,
            canManageStaff = isOwner,
            canManageDrive = isOwner
        )
        _staffSession.value = session
        sessionVault.save(session)
        return Result.success(session)
    }

    override suspend fun logout() {
        val sess = _staffSession.value
        if (sess != null && apiClient.isConfigured && isOnline.value && !sess.token.startsWith("local_")) {
            apiClient.logout(sess.token)
        }
        _staffSession.value = null
        sessionVault.clear()
    }

    override suspend fun requestPasswordReset(username: String): Result<String> {
        val sess = activeSessionOrNull()
            ?: return Result.failure(IllegalStateException("Administrator or Doctor sign-in required"))
        if (sess.role != UserRole.ADMIN && sess.role != UserRole.DOCTOR) {
            return Result.failure(IllegalStateException("Only Clinic Owner / Administrator can issue reset codes"))
        }
        val cleanUser = username.trim().lowercase(Locale.US)
        if (apiClient.isConfigured && isOnline.value) {
            return apiClient.requestPasswordReset(sess.token, cleanUser)
        }

        val creds = draftStore.loadLocalStaffCredentials()
        val target = creds.firstOrNull { it.hospitalId == sess.hospitalId && it.username == cleanUser }
            ?: return Result.failure(IllegalArgumentException("Staff account not found in this hospital"))

        val codeBytes = ByteArray(4).also { SecureRandom().nextBytes(it) }
        val resetCode = codeBytes.joinToString("") { "%02X".format(it) }
        val (codeHash, _) = OfflineDraftStore.hashPasswordPbkdf2(resetCode, target.saltHex)
        val expiresMs = System.currentTimeMillis() + 15 * 60 * 1000L

        draftStore.saveLocalStaffCredentials(
            creds.map {
                if (it.id == target.id) it.copy(resetCodeHashHex = codeHash, resetExpiresMs = expiresMs) else it
            }
        )
        return Result.success(resetCode)
    }

    override suspend fun confirmPasswordReset(
        hospitalId: String,
        username: String,
        resetCode: String,
        newPassword: String
    ): Result<Unit> {
        val cleanUser = username.trim().lowercase(Locale.US)
        val cleanCode = resetCode.trim().uppercase(Locale.US)
        if (cleanUser.isBlank() || cleanCode.isBlank() || newPassword.length < 8) {
            return Result.failure(IllegalArgumentException("Reset code and new password (>=8 chars) required"))
        }

        if (apiClient.isConfigured && isOnline.value) {
            return apiClient.confirmPasswordReset(hospitalId, cleanUser, cleanCode, newPassword)
        }

        val creds = draftStore.loadLocalStaffCredentials()
        val target = creds.firstOrNull { it.hospitalId == hospitalId && it.username == cleanUser }
            ?: return Result.failure(IllegalArgumentException("Staff account not found"))
        if (System.currentTimeMillis() > target.resetExpiresMs || target.resetCodeHashHex.isBlank()) {
            return Result.failure(IllegalArgumentException("Reset code expired"))
        }
        if (!OfflineDraftStore.verifyPasswordPbkdf2(cleanCode, target.resetCodeHashHex, target.saltHex)) {
            return Result.failure(IllegalArgumentException("Invalid reset code"))
        }

        val (newHash, newSalt) = OfflineDraftStore.hashPasswordPbkdf2(newPassword)
        draftStore.saveLocalStaffCredentials(
            creds.map {
                if (it.id == target.id) {
                    it.copy(
                        passwordHashHex = newHash,
                        saltHex = newSalt,
                        resetCodeHashHex = "",
                        resetExpiresMs = 0L
                    )
                } else it
            }
        )
        return Result.success(Unit)
    }

    override suspend fun createStaffAccount(
        username: String,
        fullName: String,
        role: UserRole,
        password: String,
        canUpdateDoctorStatus: Boolean,
        canVerifyUpi: Boolean,
        canCloseRegister: Boolean
    ): Result<StaffMember> {
        val sess = activeSessionOrNull()
            ?: return Result.failure(IllegalStateException("Administrator or Doctor sign-in required"))
        if (sess.role != UserRole.ADMIN && sess.role != UserRole.DOCTOR) {
            return Result.failure(IllegalStateException("Only Clinic Owner / Administrator can create staff accounts"))
        }
        val cleanUser = username.trim().lowercase(Locale.US)
        val cleanName = fullName.trim()
        if (cleanUser.length < 3 || cleanName.length < 2 || password.length < 8) {
            return Result.failure(IllegalArgumentException("Username (>=3), full name, and password (>=8 chars) required"))
        }

        if (apiClient.isConfigured && isOnline.value) {
            val res = apiClient.createStaffAccount(
                token = sess.token,
                username = cleanUser,
                fullName = cleanName,
                role = role,
                password = password,
                canUpdateDoctorStatus = canUpdateDoctorStatus,
                canVerifyUpi = canVerifyUpi,
                canCloseRegister = canCloseRegister
            )
            return res.map { json ->
                val member = StaffMember(
                    id = json.getString("staffId"),
                    hospitalId = sess.hospitalId,
                    username = cleanUser,
                    name = cleanName,
                    role = role,
                    canUpdateDoctorStatus = canUpdateDoctorStatus || role == UserRole.DOCTOR || role == UserRole.ADMIN,
                    canVerifyUpi = canVerifyUpi || role == UserRole.ADMIN,
                    canCloseRegister = canCloseRegister || role == UserRole.ADMIN,
                    canManageStaff = role == UserRole.ADMIN,
                    canManageDrive = role == UserRole.ADMIN
                )
                refreshFromBackend()
                member
            }
        }

        val creds = draftStore.loadLocalStaffCredentials()
        if (creds.any { it.hospitalId == sess.hospitalId && it.username == cleanUser }) {
            return Result.failure(IllegalStateException("Username already exists in this hospital"))
        }
        val (hashHex, saltHex) = OfflineDraftStore.hashPasswordPbkdf2(password)
        val created = localRepo.createStaffAccount(
            cleanUser, cleanName, role, password,
            canUpdateDoctorStatus, canVerifyUpi, canCloseRegister
        ).getOrThrow()

        val cred = LocalStaffCredential(
            id = created.id,
            hospitalId = sess.hospitalId,
            username = cleanUser,
            fullName = cleanName,
            role = role,
            passwordHashHex = hashHex,
            saltHex = saltHex,
            canUpdateDoctorStatus = canUpdateDoctorStatus,
            canVerifyUpi = canVerifyUpi,
            canCloseRegister = canCloseRegister
        )
        draftStore.saveLocalStaffCredentials(creds + cred)
        return Result.success(created)
    }

    override suspend fun getDriveConnectInfo(): Result<DriveConnectInfo> {
        val sess = activeSessionOrNull()
        if (!apiClient.isConfigured || !isOnline.value || sess == null) {
            return Result.success(
                DriveConnectInfo(
                    configured = false,
                    authUrl = null,
                    awaitingCredentials = listOf(
                        "DOCTOR_VISIT_API_BASE_URL",
                        "GOOGLE_OAUTH_CLIENT_ID",
                        "GOOGLE_OAUTH_CLIENT_SECRET"
                    )
                )
            )
        }
        return apiClient.getDriveConnectInfo(sess.token)
    }

    override suspend fun retryPendingDriveUploads(): Int {
        networkMonitor.refresh()
        val sess = activeSessionOrNull() ?: return 0
        if (!apiClient.isConfigured || !isOnline.value) return 0
        val pending = _pendingDriveUploads.value
        if (pending.isEmpty()) return 0

        val remaining = mutableListOf<PendingDriveUpload>()
        var uploaded = 0

        for (item in pending) {
            val file = File(item.localFilePath)
            if (!file.exists()) continue
            val b64 = Base64.encodeToString(file.readBytes(), Base64.NO_WRAP)
            val res = apiClient.retryDriveUpload(sess.token, item.registerId, b64)
            if (res.isSuccess) {
                uploaded += 1
            } else {
                remaining += item.copy(lastAttemptDisplay = currentClockText())
            }
        }
        _pendingDriveUploads.value = remaining
        draftStore.savePendingDriveUploads(remaining)
        return uploaded
    }

    override suspend fun disconnectDrive() {
        val sess = activeSessionOrNull()
        if (apiClient.isConfigured && isOnline.value && sess != null) {
            apiClient.disconnectDrive(sess.token)
        }
        val hosp = hospitals.value.firstOrNull { it.id == activeHospitalId.value } ?: return
        localRepo.updateHospitalConfig(hosp.copy(googleDriveConnected = false, googleDriveAccount = ""))
    }

    override suspend fun refreshUsageMetrics() {
        val sess = activeSessionOrNull()
        if (apiClient.isConfigured && isOnline.value && sess != null) {
            apiClient.fetchUsageMetrics(sess.token).onSuccess {
                _usageMetrics.value = it
                return
            }
        }
        localRepo.refreshUsageMetrics()
        _usageMetrics.value = localRepo.usageMetrics.value
    }

    override suspend fun resolveStaffQr(payload: String): Result<Appointment> {
        val session = activeSessionOrNull()
            ?: return Result.failure(IllegalStateException("Please sign in as clinic staff before scanning patient appointments."))
        if (session.role != UserRole.RECEPTIONIST && session.role != UserRole.ADMIN && session.role != UserRole.DOCTOR) {
            return Result.failure(IllegalStateException("Your account is not allowed to verify patient appointment QR codes."))
        }
        if (!apiClient.isConfigured || !isOnline.value) {
            return Result.failure(IllegalStateException("Connect to the hospital server to verify this appointment QR."))
        }
        val cleanPayload = payload.trim()
        val token = if (cleanPayload.startsWith("DOCTORAPPOINTMENTS:BOOKING:") || cleanPayload.startsWith("DOCTORVISIT:BOOKING:")) cleanPayload.substringAfterLast(':') else cleanPayload
        return apiClient.verifyStaffQr(session.token, token).fold(
            onSuccess = { verified ->
                if (!verified.optBoolean("valid", false)) {
                    Result.failure(IllegalArgumentException(verified.optString("error", "Appointment QR is not valid.")))
                } else {
                    val date = verified.optString("operatingDate", activeDateIso.value)
                    apiClient.fetchStaffDashboard(session.token, date).fold(
                        onSuccess = { dashboard ->
                            applyHospitalDashboardJson(dashboard)
                            applyStaffDashboardCollections(dashboard)
                            val id = verified.optString("appointmentId")
                            val bookingRef = verified.optString("bookingRef")
                            val appointment = appointments.value.firstOrNull { it.id == id || it.bookingRef.equals(bookingRef, true) }
                            if (appointment == null) Result.failure(IllegalStateException("The server verified this QR, but the full appointment record could not be loaded. Refresh the queue and scan again."))
                            else Result.success(appointment)
                        },
                        onFailure = { Result.failure(it) }
                    )
                }
            },
            onFailure = { Result.failure(it) }
        )
    }

    override suspend fun confirmStaffQrArrival(payload: String): Result<String> {
        val session = activeSessionOrNull()
            ?: return Result.failure(IllegalStateException("Please sign in as clinic staff before confirming arrival."))
        if (session.role != UserRole.RECEPTIONIST && session.role != UserRole.ADMIN && session.role != UserRole.DOCTOR) {
            return Result.failure(IllegalStateException("Your account is not allowed to confirm patient arrival."))
        }
        if (!apiClient.isConfigured || !isOnline.value) {
            return Result.failure(IllegalStateException("Connect to the hospital server before confirming arrival."))
        }
        val cleanPayload = payload.trim()
        val token = if (cleanPayload.startsWith("DOCTORAPPOINTMENTS:BOOKING:") || cleanPayload.startsWith("DOCTORVISIT:BOOKING:")) cleanPayload.substringAfterLast(':') else cleanPayload
        return apiClient.checkInStaffQr(session.token, token).map { response ->
            if (response.optBoolean("alreadyCheckedIn", false)) {
                "Already checked in — no duplicate queue entry. Queue number: Q-${response.optInt("queueNumber")}"
            } else {
                "Arrival confirmed. Existing queue number: Q-${response.optInt("queueNumber")}"
            }
        }
    }

    override suspend fun refreshFromBackend() {
        if (!apiClient.isConfigured || !isOnline.value) return
        val sess = activeSessionOrNull()
        if (sess != null) {
            apiClient.fetchStaffDashboard(sess.token, activeDateIso.value).onSuccess { json ->
                applyHospitalDashboardJson(json)
                applyStaffDashboardCollections(json)
                val countRows = json.optJSONArray("calendarCounts")
                val parsedCounts = mutableMapOf<String, Int>()
                if (countRows != null) for (i in 0 until countRows.length()) {
                    val row = countRows.optJSONObject(i) ?: continue
                    val date = row.optString("date")
                    if (date.isNotBlank()) parsedCounts[date] = row.optInt("total").coerceAtLeast(0)
                }
                _calendarPatientCounts.value = parsedCounts
            }
            if (sess.role == UserRole.ADMIN) {
                refreshUsageMetrics()
            }
        } else {
            apiClient.fetchPublicHospitals(activeDateIso.value).onSuccess { json ->
                applyPublicDirectoryJson(json)
            }
        }
    }

    private fun applyPublicDirectoryJson(json: JSONObject) {
        val hospitalArray = json.optJSONArray("hospitals") ?: return
        val doctorArray = json.optJSONArray("doctors") ?: return
        val parsedHospitals = mutableListOf<Hospital>()
        for (index in 0 until hospitalArray.length()) {
            val item = hospitalArray.optJSONObject(index) ?: continue
            val id = item.optString("id").trim()
            val name = item.optString("name").trim()
            if (id.isBlank() || name.isBlank()) continue
            parsedHospitals += Hospital(
                id = id,
                name = name,
                branchPlace = item.optString("branchPlace", ""),
                address = item.optString("address", ""),
                contactNumber = item.optString("contactNumber", ""),
                bookingLink = item.optString("bookingLink", ""),
                qrPayload = item.optString("qrPayload", ""),
                upiQrPayload = item.optString("upiQrPayload", ""),
                upiId = item.optString("upiId", ""),
                upiRecipientName = item.optString("upiRecipientName", ""),
                consultationFee = item.optInt("consultationFeeRupees", 300),
                defaultTokenAdvance = item.optInt("defaultTokenAdvanceRupees", 100),
                minimumBookingPayment = item.optInt("minimumBookingPaymentRupees", 100),
                activeSessionName = item.optString("activeSessionName", "")
            )
        }
        val rangesByDoctor = mutableMapOf<String, MutableList<ScheduleVisibilityRange>>()
        val rangeArray = json.optJSONArray("availabilityRanges")
        if (rangeArray != null) {
            for (index in 0 until rangeArray.length()) {
                val item = rangeArray.optJSONObject(index) ?: continue
                val doctorId = item.optString("doctorId").trim()
                val startDate = item.optString("operatingDate").trim()
                val endDate = item.optString("endDate", startDate).trim()
                if (doctorId.isBlank() || startDate.isBlank() || endDate.isBlank()) continue
                rangesByDoctor.getOrPut(doctorId) { mutableListOf() }.add(
                    ScheduleVisibilityRange(
                        id = "public_${doctorId}_${startDate}_${endDate}",
                        doctorId = doctorId,
                        startDateIso = startDate,
                        endDateIso = endDate,
                        scheduleVisible = item.optBoolean("scheduleVisible", true),
                        isHolidayOrLeave = item.optBoolean("isHolidayOrLeave", false),
                        blockedReason = item.optString("blockedReason", ""),
                        locationStatus = enumOrDefault(
                            item.optString("locationStatus"),
                            DoctorLocationStatus.NOT_CONFIRMED
                        ),
                        chamberStatus = enumOrDefault(
                            item.optString("chamberStatus"),
                            ChamberStatus.NOT_CONFIRMED
                        ),
                        delayMinutes = item.optInt("delayMinutes", 0).coerceAtLeast(0)
                    )
                )
            }
        }

        val parsedDoctors = mutableListOf<Doctor>()
        for (index in 0 until doctorArray.length()) {
            val item = doctorArray.optJSONObject(index) ?: continue
            val id = item.optString("id").trim()
            val hospitalId = item.optString("hospitalId").trim()
            val name = item.optString("name").trim()
            if (id.isBlank() || hospitalId.isBlank() || name.isBlank()) continue
            parsedDoctors += Doctor(
                id = id,
                hospitalId = hospitalId,
                name = name,
                speciality = item.optString("speciality", ""),
                qualification = item.optString("qualification", ""),
                registrationNumber = item.optString("registrationNumber", ""),
                publishedContactNumber = item.optString("publishedContactNumber", ""),
                publishContactToPatients = item.optBoolean("publishContactToPatients", false),
                locationStatus = enumOrDefault(item.optString("locationStatus"), DoctorLocationStatus.NOT_CONFIRMED),
                chamberStatus = enumOrDefault(item.optString("chamberStatus"), ChamberStatus.NOT_CONFIRMED),
                avgConsultMinutes = item.optInt("avgConsultMinutes", 12).coerceAtLeast(1),
                scheduleVisible = item.optBoolean("scheduleVisible", true),
                isHolidayOrLeave = item.optBoolean("isHolidayOrLeave", false),
                breakActive = item.optBoolean("breakActive", false),
                breakMinutes = item.optInt("breakMinutes", 0).coerceAtLeast(0),
                delayMinutes = item.optInt("delayMinutes", 0).coerceAtLeast(0),
                visibilityRanges = rangesByDoctor[id].orEmpty(),
                sundayWorking = item.optBoolean("sundayWorking", false),
                currentlyConsulting = item.optBoolean("currentlyConsulting", false)
            )
        }
        localRepo.replacePublicDirectory(parsedHospitals, parsedDoctors)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(value: String, fallback: T): T =
        runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)

    private fun applyHospitalDashboardJson(json: JSONObject) {
        val hospObj = json.optJSONObject("hospital")
        if (hospObj != null) {
            val driveConn = json.optJSONObject("driveConnection")
            val existing = hospitals.value.firstOrNull { it.id == hospObj.getString("id") }
            val updated = (existing ?: Hospital(
                id = hospObj.getString("id"),
                name = hospObj.getString("name"),
                branchPlace = hospObj.optString("branch_place", ""),
                address = hospObj.optString("address", ""),
                contactNumber = hospObj.optString("contact_number", ""),
                bookingLink = hospObj.optString("booking_link", ""),
                qrPayload = hospObj.optString("qr_payload", ""),
                upiId = hospObj.optString("upi_id", ""),
                upiRecipientName = hospObj.optString("upi_recipient_name", ""),
                consultationFee = (hospObj.optLong("consultation_fee_paise", 30000) / 100L).toInt(),
                defaultTokenAdvance = (hospObj.optLong("default_token_advance_paise", 10000) / 100L).toInt(),
                activeSessionName = hospObj.optString("active_session_name", "")
            )).copy(
                name = hospObj.optString("name", existing?.name.orEmpty()),
                branchPlace = hospObj.optString("branch_place", existing?.branchPlace.orEmpty()),
                address = hospObj.optString("address", existing?.address.orEmpty()),
                contactNumber = hospObj.optString("contact_number", existing?.contactNumber.orEmpty()),
                upiId = hospObj.optString("upi_id", existing?.upiId.orEmpty()),
                upiRecipientName = hospObj.optString("upi_recipient_name", existing?.upiRecipientName.orEmpty()),
                upiQrPayload = hospObj.optString("upi_qr_payload", existing?.upiQrPayload.orEmpty()),
                consultationFee = (hospObj.optLong("consultation_fee_paise", 30000) / 100L).toInt(),
                defaultTokenAdvance = (hospObj.optLong("default_token_advance_paise", 10000) / 100L).toInt(),
                minimumBookingPayment = (hospObj.optLong("minimum_booking_payment_paise", 10000) / 100L).toInt(),
                googleDriveConnected = driveConn != null && driveConn.optString("status") == "CONNECTED",
                googleDriveAccount = driveConn?.optString("google_email", "").orEmpty()
            )
            localRepo.updateHospitalConfig(updated)
        }
    }

    private fun applyStaffDashboardCollections(json: JSONObject) {
        val doctorRows = json.optJSONArray("doctors")
        val availabilityRows = json.optJSONArray("availability")
        val doctors = mutableListOf<Doctor>()
        if (doctorRows != null) {
            for (index in 0 until doctorRows.length()) {
                val row = doctorRows.optJSONObject(index) ?: continue
                val doctorId = row.optString("id").trim()
                val hospitalId = row.optString("hospital_id").trim()
                val doctorName = row.optString("name").trim()
                if (doctorId.isBlank() || hospitalId.isBlank() || doctorName.isBlank()) continue
                var availability: JSONObject? = null
                if (availabilityRows != null) {
                    for (aIndex in 0 until availabilityRows.length()) {
                        val candidate = availabilityRows.optJSONObject(aIndex) ?: continue
                        if (candidate.optString("doctor_id") == doctorId &&
                            candidate.optString("operating_date") <= activeDateIso.value &&
                            candidate.optString("end_date") >= activeDateIso.value
                        ) {
                            availability = candidate
                        }
                    }
                }
                val doctorRanges = mutableListOf<ScheduleVisibilityRange>()
                if (availabilityRows != null) {
                    for (aIndex in 0 until availabilityRows.length()) {
                        val candidate = availabilityRows.optJSONObject(aIndex) ?: continue
                        if (candidate.optString("doctor_id") != doctorId) continue
                        val startDate = candidate.optString("operating_date")
                        val endDate = candidate.optString("end_date", startDate)
                        if (startDate.isBlank() || endDate.isBlank()) continue
                        doctorRanges += ScheduleVisibilityRange(
                            id = candidate.optString("id", "${doctorId}_${startDate}_${endDate}"),
                            doctorId = doctorId,
                            startDateIso = startDate,
                            endDateIso = endDate,
                            scheduleVisible = candidate.optInt("schedule_visible", 1) == 1,
                            isHolidayOrLeave = candidate.optInt("is_holiday_or_leave", 0) == 1,
                            blockedReason = candidate.optString("blocked_reason", ""),
                            locationStatus = enumOrDefault(candidate.optString("location_status"), DoctorLocationStatus.NOT_CONFIRMED),
                            chamberStatus = enumOrDefault(candidate.optString("chamber_status"), ChamberStatus.NOT_CONFIRMED),
                            delayMinutes = candidate.optInt("delay_minutes", 0)
                        )
                    }
                }
                val futureOverrides = doctorRanges
                    .filter { it.startDateIso == it.endDateIso && it.startDateIso > activeDateIso.value }
                    .map { FutureDateStatus(it.startDateIso, it.locationStatus, it.blockedReason) }

                doctors += Doctor(
                    id = doctorId,
                    hospitalId = hospitalId,
                    name = doctorName,
                    speciality = row.optString("speciality", ""),
                    qualification = row.optString("qualification", ""),
                    registrationNumber = row.optString("registration_number", ""),
                    publishedContactNumber = if (row.optInt("publish_contact_to_patients", 0) == 1)
                        row.optString("published_contact_number", "") else "",
                    publishContactToPatients = row.optInt("publish_contact_to_patients", 0) == 1,
                    locationStatus = enumOrDefault(
                        availability?.optString("location_status").orEmpty(),
                        DoctorLocationStatus.NOT_CONFIRMED
                    ),
                    chamberStatus = enumOrDefault(
                        availability?.optString("chamber_status").orEmpty(),
                        ChamberStatus.NOT_CONFIRMED
                    ),
                    avgConsultMinutes = row.optInt("avg_consult_minutes", 12).coerceAtLeast(1),
                    scheduleVisible = availability?.optInt("schedule_visible", 1) != 0,
                    isHolidayOrLeave = availability?.optInt("is_holiday_or_leave", 0) == 1,
                    breakActive = availability?.optInt("break_active", 0) == 1,
                    breakMinutes = availability?.optInt("break_minutes", 0) ?: 0,
                    delayMinutes = availability?.optInt("delay_minutes", 0) ?: 0,
                    blockedReason = availability?.optString("blocked_reason").orEmpty(),
                    futureLocationOverrides = futureOverrides,
                    visibilityRanges = doctorRanges
                )
            }
        }

        val appointmentRows = json.optJSONArray("appointments")
        val appointments = mutableListOf<Appointment>()
        if (appointmentRows != null) {
            for (index in 0 until appointmentRows.length()) {
                val row = appointmentRows.optJSONObject(index) ?: continue
                val id = row.optString("id").trim()
                val hospitalId = row.optString("hospital_id", activeHospitalId.value).trim()
                val doctorId = row.optString("doctor_id", doctors.firstOrNull()?.id.orEmpty()).trim()
                if (id.isBlank() || hospitalId.isBlank() || doctorId.isBlank()) continue
                val sessionName = row.optString("session_name", "")
                appointments += Appointment(
                    id = id,
                    bookingRef = row.optString("booking_ref", id),
                    qrVerificationToken = row.optString("qr_verification_token", row.optString("booking_ref", id)),
                    hospitalId = hospitalId,
                    doctorId = doctorId,
                    dateIso = row.optString("operating_date", activeDateIso.value),
                    queueNumber = row.optInt("queue_number", 0).takeIf { it > 0 } ?: 0,
                    patientName = row.optString("full_name", ""),
                    mobileNumber = row.optString("mobile_number", ""),
                    phoneOwner = enumOrDefault(row.optString("phone_owner"), PhoneOwner.PATIENT_OWN),
                    villagePlace = row.optString("village_place", ""),
                    arrivalWindow = enumOrDefault(row.optString("arrival_window"), ArrivalWindow.MORNING_LATE),
                    estimatedConsultMinutes = row.optInt("estimated_consult_minutes", 0),
                    bookingType = enumOrDefault(row.optString("booking_type"), BookingType.ONLINE_PATIENT),
                    status = enumOrDefault(row.optString("status"), QueueStatus.WAITING),
                    isEmergencyPriority = row.optInt("is_emergency_priority", 0) == 1,
                    isPriorityReturn = row.optInt("is_priority_return", 0) == 1,
                    feeTotal = (row.optLong("fee_paise", 0L) / 100L).toInt(),
                    tokenPaid = (row.optLong("advance_paise", 0L) / 100L).toInt(),
                    balanceDue = (row.optLong("balance_due_paise", 0L) / 100L).toInt(),
                    paymentMode = enumOrDefault(row.optString("payment_mode"), PaymentMode.UNPAID),
                    paymentState = enumOrDefault(row.optString("verification_state"), PaymentState.PENDING),
                    transactionRef = row.optString("transaction_ref", ""),
                    notes = row.optString("notes", ""),
                    createdAtDisplay = row.optString("created_at", ""),
                    sessionName = sessionName,
                    sessionStartMinutes = row.optInt("session_start_minutes", 0),
                    sessionEndMinutes = row.optInt("session_end_minutes", 0),
                    issuedTimingDisplay = row.optString("issued_timing_label", sessionName),
                    consultStartedAtMs = parseIsoMillis(row.optString("consult_started_at", "")),
                    consultEndedAtMs = parseIsoMillis(row.optString("consult_ended_at", "")),
                    actualConsultDurationSeconds = row.optInt("actual_duration_seconds", 0),
                    alertStatus = enumOrDefault(row.optString("alert_status"), AlertDeliveryStatus.NONE),
                    alertedTurnKey = row.optString("alert_turn_key", ""),
                    lastAlertedAtDisplay = row.optString("last_alerted_at", "")
                )
            }
        }

        val staffRows = json.optJSONArray("staff")
        val staff = mutableListOf<StaffMember>()
        if (staffRows != null) {
            for (index in 0 until staffRows.length()) {
                val row = staffRows.optJSONObject(index) ?: continue
                val id = row.optString("id").trim()
                val hospitalId = activeHospitalId.value
                if (id.isBlank() || hospitalId.isBlank()) continue
                val role = enumOrDefault(row.optString("role_code"), UserRole.RECEPTIONIST)
                staff += StaffMember(
                    id = id,
                    hospitalId = hospitalId,
                    username = row.optString("username", ""),
                    name = row.optString("full_name", ""),
                    role = role,
                    canUpdateDoctorStatus = row.optInt("can_update_doctor_status", 0) == 1 || role == UserRole.ADMIN || role == UserRole.DOCTOR,
                    canVerifyUpi = row.optInt("can_verify_upi", 0) == 1 || role == UserRole.ADMIN,
                    canCloseRegister = row.optInt("can_close_register", 0) == 1 || role == UserRole.ADMIN,
                    canManageStaff = row.optInt("can_manage_staff", 0) == 1 || role == UserRole.ADMIN,
                    canManageDrive = row.optInt("can_manage_drive", 0) == 1 || role == UserRole.ADMIN,
                    active = row.optInt("active", 1) == 1
                )
            }
        }
        localRepo.replaceStaffDashboardData(doctors, appointments, staff)
    }

    private fun parseIsoMillis(iso: String): Long {
        if (iso.isBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                val parsed = fmt.parse(iso)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next format
            }
        }
        return 0L
    }

    private fun currentClockText(): String {
        return SimpleDateFormat("hh:mm a", Locale.US).format(Date())
    }
}
