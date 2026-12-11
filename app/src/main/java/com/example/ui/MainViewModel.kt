package com.example.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClinicRepository
import com.example.data.DriveConnectInfo
import com.example.data.LanguagePreferences
import com.example.data.Stage2ClinicRepository
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.AlertDeliveryStatus
import com.example.domain.model.AppLanguage
import com.example.domain.model.Appointment
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.BookingType
import com.example.domain.model.ChamberStatus
import com.example.domain.model.CloudUsageMetrics
import com.example.domain.model.DailySummary
import com.example.domain.model.Doctor
import com.example.domain.model.DoctorLocationStatus
import com.example.domain.model.Hospital
import com.example.domain.model.PaymentMode
import com.example.domain.model.PaymentState
import com.example.domain.model.PendingBookingDraft
import com.example.domain.model.PendingDriveUpload
import com.example.domain.model.PhoneOwner
import com.example.domain.model.QueueAlertLog
import com.example.domain.model.SavedRegisterRecord
import com.example.domain.model.StaffMember
import com.example.domain.model.StaffSession
import com.example.domain.model.StatusAuditEntry
import com.example.domain.model.UserRole
import com.example.i18n.AppStrings
import com.example.i18n.StringsRepository
import com.example.notifications.AlertPlaybackResult
import com.example.notifications.VoiceAnnouncementManager
import com.example.pdf.DailyRegisterPdfGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ClosingDialogState(
    val isOpen: Boolean = false,
    val generatedFile: File? = null,
    val savedRecord: SavedRegisterRecord? = null,
    val isCompletedAndReset: Boolean = false
)

data class DoctorVisitUiState(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val hasChosenLanguage: Boolean = true,
    val showLanguagePicker: Boolean = false,
    val strings: AppStrings = StringsRepository.get(AppLanguage.ENGLISH),
    val activeRole: UserRole = UserRole.PATIENT,
    val activeDateIso: String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()),
    val hospitals: List<Hospital> = emptyList(),
    val doctors: List<Doctor> = emptyList(),
    val activeHospital: Hospital? = null,
    val activeDoctor: Doctor? = null,
    val activeAppointments: List<Appointment> = emptyList(),
    val calendarPatientCounts: Map<String, Int> = emptyMap(),
    val dailySummary: DailySummary = QueueCalculator.computeDailySummary(emptyList()),
    val staffMembers: List<StaffMember> = emptyList(),
    val auditLogs: List<StatusAuditEntry> = emptyList(),
    val savedRegisters: List<SavedRegisterRecord> = emptyList(),
    val latestConfirmedAppointment: Appointment? = null,
    val closingDialogState: ClosingDialogState = ClosingDialogState(),
    val bannerMessage: String? = null,
    // Stage 2 fields
    val isOnline: Boolean = true,
    val backendConfigured: Boolean = false,
    val staffSession: StaffSession? = null,
    val adminClaimRequired: Boolean = false,
    val pendingBookingDrafts: List<PendingBookingDraft> = emptyList(),
    val pendingDriveUploads: List<PendingDriveUpload> = emptyList(),
    val usageMetrics: CloudUsageMetrics = CloudUsageMetrics(),
    val authBusy: Boolean = false,
    val authError: String? = null,
    val issuedResetCode: String? = null,
    val driveConnectInfo: DriveConnectInfo? = null,
    val voiceAlertsEnabled: Boolean = true,
    val queueAlertLogs: List<QueueAlertLog> = emptyList()
)

class MainViewModel(
    application: Application,
    private val repository: ClinicRepository = Stage2ClinicRepository(application),
    private val languagePrefs: LanguagePreferences = LanguagePreferences(application)
) : AndroidViewModel(application) {

    constructor(application: Application) : this(
        application = application,
        repository = Stage2ClinicRepository(application),
        languagePrefs = LanguagePreferences(application)
    )

    private val voiceManager = VoiceAnnouncementManager(application)
    private val locallyAnnouncedAlertKeys = mutableSetOf<String>()

    private val _activeRole = MutableStateFlow(UserRole.PATIENT)
    private val _showLanguagePicker = MutableStateFlow(false)
    private val _latestConfirmedAppointment = MutableStateFlow<Appointment?>(null)
    private val _closingDialogState = MutableStateFlow(ClosingDialogState())
    private val _bannerMessage = MutableStateFlow<String?>(null)
    private val _authBusy = MutableStateFlow(false)
    private val _authError = MutableStateFlow<String?>(null)
    private val _issuedResetCode = MutableStateFlow<String?>(null)
    private val _driveConnectInfo = MutableStateFlow<DriveConnectInfo?>(null)

    private val _baseUi = combine(
        combine(
            languagePrefs.selectedLanguage,
            languagePrefs.hasChosenLanguage,
            _showLanguagePicker,
            _activeRole,
            repository.activeDateIso
        ) { lang, chosen, showPicker, role, dateIso ->
            BasePrefs(lang, chosen, showPicker, role, dateIso, emptyMap())
        },
        repository.calendarPatientCounts
    ) { base, counts ->
        base.copy(calendarCounts = counts)
    }

    private val _clinicData = combine(
        repository.hospitals,
        repository.doctors,
        repository.activeHospitalId,
        repository.appointments,
        repository.staffMembers
    ) { hospitals, doctors, activeId, appointments, staff ->
        ClinicData(hospitals, doctors, activeId, appointments, staff)
    }

    private val _auxData = combine(
        repository.auditLogs,
        repository.savedRegisters,
        _latestConfirmedAppointment,
        _closingDialogState,
        _bannerMessage
    ) { logs, registers, latestBooking, closingState, banner ->
        AuxData(logs, registers, latestBooking, closingState, banner)
    }

    private val _cloudSyncData = combine(
        repository.isOnline,
        repository.staffSession,
        repository.adminClaimRequired,
        repository.pendingBookingDrafts,
        repository.pendingDriveUploads
    ) { online, session, claimReq, drafts, driveQueue ->
        CloudSyncData(online, session, claimReq, drafts, driveQueue)
    }

    private val _authUiData = combine(
        repository.usageMetrics,
        _authBusy,
        _authError,
        _issuedResetCode,
        _driveConnectInfo
    ) { usage, busy, err, resetCode, driveInfo ->
        AuthUiData(usage, busy, err, resetCode, driveInfo)
    }

    private val _alertUiData = combine(
        languagePrefs.voiceAlertsEnabled,
        repository.queueAlertLogs
    ) { voiceEnabled, alertLogs ->
        AlertUiData(voiceEnabled, alertLogs)
    }

    private val _combinedCore = combine(
        _baseUi,
        _clinicData,
        _auxData,
        _cloudSyncData,
        _authUiData
    ) { base, clinic, aux, sync, authUi ->
        CombinedCore(base, clinic, aux, sync, authUi)
    }

    val uiState: StateFlow<DoctorVisitUiState> = combine(
        _combinedCore,
        _alertUiData
    ) { core, alertUi ->
        val base = core.base
        val clinic = core.clinic
        val aux = core.aux
        val sync = core.sync
        val authUi = core.authUi
        val activeHospital = clinic.hospitals.firstOrNull { it.id == clinic.activeHospitalId }
            ?: clinic.hospitals.firstOrNull()
        val activeDoctor = clinic.doctors.firstOrNull { it.hospitalId == activeHospital?.id }
            ?: clinic.doctors.firstOrNull()
        val filteredAppointments = clinic.appointments
            .filter { it.hospitalId == activeHospital?.id && it.dateIso == base.dateIso }
            .sortedWith(compareBy<Appointment> { it.queueNumber })
        val summary = QueueCalculator.computeDailySummary(filteredAppointments)

        val validSession = sync.session?.takeIf { System.currentTimeMillis() < it.expiresAtMs }

        DoctorVisitUiState(
            language = base.lang,
            hasChosenLanguage = base.chosen,
            showLanguagePicker = base.showPicker || !base.chosen,
            strings = StringsRepository.get(base.lang),
            activeRole = base.role,
            activeDateIso = base.dateIso,
            calendarPatientCounts = base.calendarCounts,
            hospitals = clinic.hospitals,
            doctors = clinic.doctors,
            activeHospital = activeHospital,
            activeDoctor = activeDoctor,
            activeAppointments = filteredAppointments,
            dailySummary = summary,
            staffMembers = clinic.staff.filter { it.hospitalId == activeHospital?.id },
            auditLogs = aux.logs,
            savedRegisters = aux.registers,
            latestConfirmedAppointment = aux.latestBooking,
            closingDialogState = aux.closingState,
            bannerMessage = aux.banner,
            isOnline = sync.online,
            backendConfigured = repository.backendConfigured,
            staffSession = validSession,
            adminClaimRequired = sync.claimReq,
            pendingBookingDrafts = sync.drafts,
            pendingDriveUploads = sync.driveQueue,
            usageMetrics = authUi.usage,
            authBusy = authUi.busy,
            authError = authUi.err,
            issuedResetCode = authUi.resetCode,
            driveConnectInfo = authUi.driveInfo,
            voiceAlertsEnabled = alertUi.voiceEnabled,
            queueAlertLogs = alertUi.alertLogs
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DoctorVisitUiState()
    )

    override fun onCleared() {
        voiceManager.shutdown()
        super.onCleared()
    }

    fun selectDoctorCalendarDate(dateIso: String) { repository.selectDate(dateIso) }

    fun setVoiceAlertsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            languagePrefs.setVoiceAlertsEnabled(enabled)
        }
    }

    fun triggerAlertForAppointment(
        appointment: Appointment,
        forceReplay: Boolean = false
    ): AlertPlaybackResult? {
        val turnKey = appointment.alertedTurnKey.ifBlank { "manual:${appointment.id}" }
        val dedupKey = "${appointment.id}::$turnKey"
        val isEligibleAlert = appointment.alertStatus == AlertDeliveryStatus.SENT ||
            appointment.alertStatus == AlertDeliveryStatus.QUEUED_RETRY ||
            appointment.alertStatus == AlertDeliveryStatus.DELIVERED
        if (!forceReplay) {
            if (appointment.alertStatus != AlertDeliveryStatus.SENT &&
                appointment.alertStatus != AlertDeliveryStatus.QUEUED_RETRY
            ) {
                return null
            }
            if (dedupKey in locallyAnnouncedAlertKeys) {
                return null
            }
        } else if (!isEligibleAlert) {
            // Allow explicit test playback by patient even before their turn arrives
        }
        locallyAnnouncedAlertKeys += dedupKey
        val result = voiceManager.announceQueueAlert(
            queueNumber = appointment.queueNumber,
            patientName = appointment.patientName,
            bookingRef = appointment.bookingRef,
            voiceEnabled = uiState.value.voiceAlertsEnabled
        )
        if (!forceReplay && appointment.alertedTurnKey.isNotBlank()) {
            acknowledgeAlert(appointment.id, appointment.alertedTurnKey)
        }
        return result
    }

    fun acknowledgeAlert(appointmentId: String, turnKey: String) {
        repository.acknowledgePatientAlert(appointmentId, turnKey)
    }

    fun retryPendingAlerts() {
        viewModelScope.launch {
            val count = repository.retryPendingAlerts()
            if (count > 0) {
                _bannerMessage.value = "${uiState.value.strings.retryPendingAlertsBtn}: $count ✓"
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            languagePrefs.setLanguage(language, markSelected = true)
            _showLanguagePicker.value = false
        }
    }

    fun openLanguagePicker() {
        _showLanguagePicker.value = true
    }

    fun closeLanguagePicker() {
        viewModelScope.launch {
            languagePrefs.setLanguage(uiState.value.language, markSelected = true)
            _showLanguagePicker.value = false
        }
    }

    fun setActiveRole(role: UserRole) {
        _activeRole.value = role
        _authError.value = null
        if (role != UserRole.PATIENT) {
            val hospId = uiState.value.activeHospital?.id ?: return
            viewModelScope.launch {
                repository.checkBootstrapStatus(hospId)
                if (role == UserRole.ADMIN) {
                    repository.refreshUsageMetrics()
                }
            }
        }
    }

    fun selectHospital(hospitalId: String) {
        repository.selectHospital(hospitalId)
        _authError.value = null
        _issuedResetCode.value = null
    }

    fun clearBannerMessage() {
        _bannerMessage.value = null
    }

    // Staff Authentication & Lifecycle
    fun registerClinic(
        code: String,
        clinicName: String,
        branchPlace: String,
        contactNumber: String,
        username: String,
        fullName: String,
        password: String
    ) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            repository.registerClinic(code, clinicName, branchPlace, contactNumber, username, fullName, password)
                .onFailure { _authError.value = it.message }
            _authBusy.value = false
        }
    }

    fun bootstrapAdmin(username: String, fullName: String, password: String, setupSecret: String) {
        val hospitalId = uiState.value.activeHospital?.id ?: return
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            repository.bootstrapAdmin(hospitalId, username, fullName, password, setupSecret)
                .onFailure { _authError.value = it.message }
            _authBusy.value = false
        }
    }

    fun loginStaff(username: String, password: String) {
        val hospitalId = uiState.value.activeHospital?.id ?: return
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            repository.login(hospitalId, username, password)
                .onFailure { _authError.value = it.message }
            _authBusy.value = false
        }
    }

    fun logoutStaff() {
        viewModelScope.launch {
            repository.logout()
            _issuedResetCode.value = null
            _authError.value = null
        }
    }

    fun requestPasswordReset(username: String) {
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            repository.requestPasswordReset(username)
                .onSuccess { code -> _issuedResetCode.value = code }
                .onFailure { _authError.value = it.message }
            _authBusy.value = false
        }
    }

    fun confirmPasswordReset(username: String, resetCode: String, newPassword: String, onSuccess: () -> Unit) {
        val hospitalId = uiState.value.activeHospital?.id ?: return
        viewModelScope.launch {
            _authBusy.value = true
            _authError.value = null
            repository.confirmPasswordReset(hospitalId, username, resetCode, newPassword)
                .onSuccess {
                    _bannerMessage.value = uiState.value.strings.confirmResetPasswordBtn + " ✓"
                    onSuccess()
                }
                .onFailure { _authError.value = it.message }
            _authBusy.value = false
        }
    }

    fun createStaffAccount(
        username: String,
        fullName: String,
        role: UserRole,
        password: String,
        canUpdateDoctorStatus: Boolean,
        canVerifyUpi: Boolean,
        canCloseRegister: Boolean,
        onResult: (Result<StaffMember>) -> Unit
    ) {
        viewModelScope.launch {
            val res = repository.createStaffAccount(
                username = username,
                fullName = fullName,
                role = role,
                password = password,
                canUpdateDoctorStatus = canUpdateDoctorStatus,
                canVerifyUpi = canVerifyUpi,
                canCloseRegister = canCloseRegister
            )
            onResult(res)
        }
    }

    fun submitBookingAsync(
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
        bookingPaymentRupees: Int = 0,
        notes: String = "",
        staffOverride: Boolean = false,
        onResult: (Result<Appointment>) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.submitBookingAsync(
                hospitalId = hospitalId,
                doctorId = doctorId,
                dateIso = dateIso,
                arrivalWindow = arrivalWindow,
                patientName = patientName,
                mobileNumber = mobileNumber,
                phoneOwner = phoneOwner,
                villagePlace = villagePlace,
                bookingType = bookingType,
                payTokenNowViaUpi = payTokenNowViaUpi,
                bookingPaymentRupees = bookingPaymentRupees,
                notes = notes,
                staffOverride = staffOverride
            )
            result.onSuccess { appt ->
                _latestConfirmedAppointment.value = appt
            }
            onResult(result)
        }
    }

    fun claimPublicQueueNumber(
        hospitalId: String,
        bookingRef: String,
        qrVerificationToken: String,
        onResult: (Result<Int>) -> Unit
    ) {
        viewModelScope.launch {
            val result = repository.claimPublicQueueNumber(hospitalId, bookingRef, qrVerificationToken)
            result.onSuccess { queueNumber ->
                _latestConfirmedAppointment.value = _latestConfirmedAppointment.value?.copy(
                    queueNumber = queueNumber,
                    status = com.example.domain.model.QueueStatus.WAITING
                )
            }
            onResult(result)
        }
    }

    fun createBooking(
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
        notes: String = "",
        staffOverride: Boolean = false
    ): Result<Appointment> {
        val result = repository.createBooking(
            hospitalId = hospitalId,
            doctorId = doctorId,
            dateIso = dateIso,
            arrivalWindow = arrivalWindow,
            patientName = patientName,
            mobileNumber = mobileNumber,
            phoneOwner = phoneOwner,
            villagePlace = villagePlace,
            bookingType = bookingType,
            payTokenNowViaUpi = payTokenNowViaUpi,
            notes = notes,
            staffOverride = staffOverride
        )
        result.onSuccess { appt ->
            _latestConfirmedAppointment.value = appt
        }
        return result
    }

    fun retryPendingBookingDrafts() {
        viewModelScope.launch {
            val synced = repository.retryPendingBookingDrafts()
            if (synced > 0) {
                _bannerMessage.value = "$synced ${uiState.value.strings.bookingConfirmedTitle}"
            }
        }
    }

    fun selectAppointmentForReceipt(appointment: Appointment) {
        _latestConfirmedAppointment.value = appointment
    }

    fun refreshLiveQueue() {
        viewModelScope.launch {
            runCatching { repository.refreshFromBackend() }
        }
    }

    fun findBookingsByQuery(query: String): List<Appointment> {
        val clean = query.trim().lowercase(Locale.US)
        if (clean.isBlank()) return emptyList()
        val digits = clean.filter { it.isDigit() }
        return uiState.value.activeAppointments.filter { appt ->
            appt.bookingRef.lowercase(Locale.US).contains(clean) ||
                (digits.length >= 4 && appt.mobileNumber.contains(digits)) ||
                appt.patientName.lowercase(Locale.US).contains(clean)
        }
    }

    fun resolveQrPayloadAsync(payload: String, onResult: (QrResolutionResult, String?) -> Unit) {
        val local = resolveQrPayload(payload)
        if (local is QrResolutionResult.HospitalFound || !repository.backendConfigured) {
            onResult(local, null)
            return
        }
        viewModelScope.launch {
            repository.resolveStaffQr(payload).fold(
                onSuccess = { onResult(QrResolutionResult.BookingFound(it), null) },
                onFailure = { error ->
                    onResult(QrResolutionResult.Invalid, error.message ?: "Could not verify this appointment QR.")
                }
            )
        }
    }

    fun confirmStaffQrArrivalAsync(payload: String, onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            val result = repository.confirmStaffQrArrival(payload)
            result.onSuccess {
                refreshLiveQueue()
            }
            onResult(result)
        }
    }

    fun resolveQrPayload(payload: String): QrResolutionResult {
        val trimmed = payload.trim()
        if (trimmed.isBlank()) return QrResolutionResult.Invalid
        val tokenMatch = uiState.value.activeAppointments.firstOrNull {
            it.qrVerificationToken.equals(trimmed, ignoreCase = true)
        }
        if (tokenMatch != null) return QrResolutionResult.BookingFound(tokenMatch)
        if (trimmed.startsWith("DOCTORAPPOINTMENTS:BOOKING:") || trimmed.startsWith("DOCTORVISIT:BOOKING:")) {
            val parts = trimmed.split(":")
            val ref = parts.getOrNull(2).orEmpty()
            val match = uiState.value.activeAppointments.firstOrNull {
                it.bookingRef.equals(ref, ignoreCase = true)
            }
            return if (match != null) QrResolutionResult.BookingFound(match) else QrResolutionResult.Invalid
        }
        if (trimmed.startsWith("DOCTORAPPOINTMENTS:HOSPITAL:") || trimmed.startsWith("DOCTORVISIT:HOSPITAL:")) {
            val parts = trimmed.split(":")
            val hospId = parts.getOrNull(2).orEmpty()
            val hosp = uiState.value.hospitals.firstOrNull { it.id == hospId }
            return if (hosp != null) {
                selectHospital(hosp.id)
                QrResolutionResult.HospitalFound(hosp)
            } else QrResolutionResult.Invalid
        }
        val hospitalByLink = uiState.value.hospitals.firstOrNull {
            it.bookingLink.equals(trimmed, ignoreCase = true) || trimmed.contains(it.id, ignoreCase = true)
        }
        if (hospitalByLink != null) {
            selectHospital(hospitalByLink.id)
            return QrResolutionResult.HospitalFound(hospitalByLink)
        }
        val bookingByRef = uiState.value.activeAppointments.firstOrNull {
            it.bookingRef.equals(trimmed, ignoreCase = true)
        }
        if (bookingByRef != null) {
            return QrResolutionResult.BookingFound(bookingByRef)
        }
        return QrResolutionResult.Invalid
    }

    // Doctor & Receptionist Queue Actions
    fun startConsultation(appointmentId: String): Result<Unit> {
        val res = repository.startConsultation(appointmentId)
        res.onFailure { err ->
            _bannerMessage.value = if (err.message == "ACTIVE_CONSULTATION_EXISTS") {
                uiState.value.strings.errActiveConsultExists
            } else {
                err.message ?: uiState.value.strings.errActiveConsultExists
            }
        }
        return res
    }

    fun completeConsultation(appointmentId: String): Result<Unit> =
        repository.completeConsultation(appointmentId)

    fun markAbsent(appointmentId: String) = repository.markAbsent(appointmentId)
    fun markPatientReturnedPriority(appointmentId: String) = repository.markPatientReturnedPriority(appointmentId)
    fun cancelAppointment(appointmentId: String) = repository.cancelAppointment(appointmentId)
    fun toggleEmergencyPriority(appointmentId: String) = repository.toggleEmergencyPriority(appointmentId)

    fun updateAppointmentQueueAndTiming(
        appointmentId: String,
        newQueueNumber: Int?,
        newIssuedTiming: String,
        byRole: UserRole
    ): Result<Unit> {
        val res = repository.updateAppointmentQueueAndTiming(
            appointmentId = appointmentId,
            newQueueNumber = newQueueNumber,
            newIssuedTiming = newIssuedTiming,
            staffName = currentActorName(byRole),
            staffRole = byRole
        )
        res.onSuccess {
            _bannerMessage.value = "${uiState.value.strings.saveQueueTimingBtn} ✓"
        }.onFailure { err ->
            _bannerMessage.value = err.message
        }
        return res
    }

    private fun currentActorName(byRole: UserRole): String {
        val sess = uiState.value.staffSession
        if (sess != null) return sess.fullName
        return if (byRole == UserRole.DOCTOR) {
            uiState.value.activeDoctor?.name ?: "Doctor"
        } else {
            uiState.value.staffMembers.firstOrNull { it.active }?.name ?: "Staff"
        }
    }

    private fun hasClinicPermission(
        permissionSelector: (StaffMember) -> Boolean,
        sessionSelector: (StaffSession) -> Boolean
    ): Boolean {
        val sess = repository.staffSession.value?.takeIf { System.currentTimeMillis() < it.expiresAtMs }
            ?: return true
        if (sess.role == UserRole.ADMIN || sess.role == UserRole.DOCTOR) return true
        val liveStaff = repository.staffMembers.value.firstOrNull { it.id == sess.staffId }
        return if (liveStaff != null) permissionSelector(liveStaff) else sessionSelector(sess)
    }

    fun updateDoctorLocationStatus(status: DoctorLocationStatus, byRole: UserRole) {
        if (!hasClinicPermission({ it.canUpdateDoctorStatus }, { it.canUpdateDoctorStatus })) {
            _bannerMessage.value = uiState.value.strings.accessRestrictedLabel
            return
        }
        val doc = uiState.value.activeDoctor ?: return
        repository.updateDoctorLocationStatus(doc.id, status, currentActorName(byRole), byRole)
    }

    fun updateDoctorChamberStatus(status: ChamberStatus, delayMinutes: Int = 0, byRole: UserRole) {
        if (!hasClinicPermission({ it.canUpdateDoctorStatus }, { it.canUpdateDoctorStatus })) {
            _bannerMessage.value = uiState.value.strings.accessRestrictedLabel
            return
        }
        val doc = uiState.value.activeDoctor ?: return
        repository.updateDoctorChamberStatus(doc.id, status, delayMinutes, currentActorName(byRole), byRole)
    }

    fun addBreak(minutes: Int, byRole: UserRole) {
        val doc = uiState.value.activeDoctor ?: return
        repository.addBreak(doc.id, minutes, currentActorName(byRole), byRole)
    }

    fun resumeEarly(byRole: UserRole) {
        val doc = uiState.value.activeDoctor ?: return
        repository.resumeEarly(doc.id, currentActorName(byRole), byRole)
    }

    fun extendHours(extraMinutes: Int, byRole: UserRole) {
        val doc = uiState.value.activeDoctor ?: return
        repository.extendConsultationHours(doc.id, extraMinutes, currentActorName(byRole), byRole)
    }

    fun setFutureLocationStatus(dateIso: String, status: DoctorLocationStatus, note: String) {
        val doc = uiState.value.activeDoctor ?: return
        repository.setFutureLocationStatus(doc.id, dateIso, status, note)
    }

    fun setScheduleVisibility(
        startDateIso: String,
        endDateIso: String,
        scheduleVisible: Boolean,
        isHolidayOrLeave: Boolean,
        locationStatus: DoctorLocationStatus,
        blockedReason: String,
        byRole: UserRole
    ) {
        val doc = uiState.value.activeDoctor ?: return
        repository.setScheduleVisibility(
            doctorId = doc.id,
            startDateIso = startDateIso,
            endDateIso = endDateIso,
            scheduleVisible = scheduleVisible,
            isHolidayOrLeave = isHolidayOrLeave,
            locationStatus = locationStatus,
            blockedReason = blockedReason,
            staffName = currentActorName(byRole),
            staffRole = byRole
        )
    }

    fun togglePublishDoctorPhone(publish: Boolean) {
        val doc = uiState.value.activeDoctor ?: return
        repository.togglePublishDoctorPhone(doc.id, publish)
    }

    // Reception Payments
    fun collectCashFull(appointment: Appointment) {
        repository.updatePayment(
            appointmentId = appointment.id,
            mode = PaymentMode.CASH,
            state = PaymentState.COLLECTED,
            tokenPaid = appointment.tokenPaid,
            balanceDue = 0,
            verifiedByStaff = currentActorName(UserRole.RECEPTIONIST)
        )
    }

    fun submitUpiTransactionRef(appointment: Appointment, transactionRef: String) {
        repository.submitUpiTransactionRef(
            appointmentId = appointment.id,
            transactionRef = transactionRef,
            staffName = currentActorName(UserRole.RECEPTIONIST)
        )
    }

    fun verifyUpiPayment(appointment: Appointment) {
        if (!hasClinicPermission({ it.canVerifyUpi }, { it.canVerifyUpi })) {
            _bannerMessage.value = uiState.value.strings.accessRestrictedLabel
            return
        }
        repository.updatePayment(
            appointmentId = appointment.id,
            mode = PaymentMode.UPI,
            state = PaymentState.VERIFIED,
            tokenPaid = if (appointment.tokenPaid > 0) appointment.tokenPaid else appointment.feeTotal,
            balanceDue = 0,
            verifiedByStaff = currentActorName(UserRole.RECEPTIONIST)
        )
    }

    fun markBalanceDue(appointment: Appointment) {
        val token = appointment.tokenPaid
        val due = (appointment.feeTotal - token).coerceAtLeast(0)
        repository.updatePayment(
            appointmentId = appointment.id,
            mode = if (token > 0) appointment.paymentMode else PaymentMode.UNPAID,
            state = PaymentState.BALANCE_DUE,
            tokenPaid = token,
            balanceDue = due
        )
    }

    fun refundPayment(appointment: Appointment) {
        repository.updatePayment(
            appointmentId = appointment.id,
            mode = appointment.paymentMode,
            state = PaymentState.REFUNDED,
            tokenPaid = 0,
            balanceDue = 0,
            notes = listOfNotNull(appointment.notes.ifBlank { null }, "Refunded at reception").joinToString("; ")
        )
    }

    // Admin Updates & Cloud Drive
    fun updateHospitalConfig(hospital: Hospital) = repository.updateHospitalConfig(hospital)

    fun saveHospitalConfig(hospital: Hospital, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch { onResult(repository.saveHospitalConfig(hospital)) }
    }
    fun updateDoctorProfile(doctor: Doctor) = repository.updateDoctorProfile(doctor)
    fun toggleStaffPermission(
        staffId: String,
        canUpdateStatus: Boolean? = null,
        canVerifyUpi: Boolean? = null,
        canCloseRegister: Boolean? = null
    ) = repository.toggleStaffPermission(staffId, canUpdateStatus, canVerifyUpi, canCloseRegister)

    fun grantReceptionFullAuthority(staffId: String, granted: Boolean) {
        repository.toggleStaffPermission(
            staffId = staffId,
            canUpdateStatus = granted,
            canVerifyUpi = granted,
            canCloseRegister = granted
        )
    }

    fun loadDriveConnectInfo(onInfo: (DriveConnectInfo) -> Unit) {
        viewModelScope.launch {
            repository.getDriveConnectInfo().onSuccess { info ->
                _driveConnectInfo.value = info
                onInfo(info)
            }
        }
    }

    fun disconnectDrive() {
        viewModelScope.launch {
            repository.disconnectDrive()
            _driveConnectInfo.value = null
        }
    }

    fun retryPendingDriveUploads() {
        viewModelScope.launch {
            val count = repository.retryPendingDriveUploads()
            if (count > 0) {
                _bannerMessage.value = "$count Drive PDF backup(s) uploaded"
            }
        }
    }

    fun refreshUsageMetrics() {
        viewModelScope.launch {
            repository.refreshUsageMetrics()
        }
    }

    // Daily Closing Workflow
    fun initiateCloseTodayRegister(context: Context, receptionistName: String) {
        if (!hasClinicPermission({ it.canCloseRegister }, { it.canCloseRegister })) {
            _bannerMessage.value = uiState.value.strings.accessRestrictedLabel
            return
        }
        val state = uiState.value
        val hospital = state.activeHospital ?: return
        val doctor = state.activeDoctor ?: return
        val actor = state.staffSession?.fullName ?: receptionistName
        val closingTime = SimpleDateFormat("hh:mm a", Locale.US).format(Date())

        val pdfFile = DailyRegisterPdfGenerator.generateDailyRegisterPdf(
            context = context,
            hospital = hospital,
            doctor = doctor,
            dateIso = state.activeDateIso,
            closingTimeDisplay = closingTime,
            receptionistName = actor,
            appointments = state.activeAppointments,
            summary = state.dailySummary,
            strings = state.strings
        )

        val savedRecord = repository.recordSavedRegister(
            hospital = hospital,
            doctor = doctor,
            closingTimeDisplay = closingTime,
            filePath = pdfFile.absolutePath,
            summary = state.dailySummary
        )

        _closingDialogState.value = ClosingDialogState(
            isOpen = true,
            generatedFile = pdfFile,
            savedRecord = savedRecord,
            isCompletedAndReset = false
        )
    }

    fun confirmStartFreshTomorrow(receptionistName: String) {
        val currentClosing = _closingDialogState.value
        val pdfFile = currentClosing.generatedFile
        if (pdfFile == null || !pdfFile.exists()) return
        val actor = uiState.value.staffSession?.fullName ?: receptionistName
        val nextDate = incrementIsoDate(uiState.value.activeDateIso)
        repository.startFreshTomorrow(nextDate, actor, pdfFile.absolutePath)
        _closingDialogState.value = currentClosing.copy(isCompletedAndReset = true)
        _bannerMessage.value = uiState.value.strings.queueClearedMessage
    }

    fun dismissClosingDialog() {
        _closingDialogState.value = ClosingDialogState()
    }

    private fun incrementIsoDate(dateIso: String): String {
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val parsed = sdf.parse(dateIso) ?: return "2026-12-02"
            val cal = Calendar.getInstance().apply {
                time = parsed
                add(Calendar.DAY_OF_MONTH, 1)
            }
            sdf.format(cal.time)
        } catch (_: Exception) {
            "2026-12-02"
        }
    }

    private data class BasePrefs(
        val lang: AppLanguage,
        val chosen: Boolean,
        val showPicker: Boolean,
        val role: UserRole,
        val dateIso: String,
        val calendarCounts: Map<String, Int>
    )

    private data class ClinicData(
        val hospitals: List<Hospital>,
        val doctors: List<Doctor>,
        val activeHospitalId: String,
        val appointments: List<Appointment>,
        val staff: List<StaffMember>
    )

    private data class AuxData(
        val logs: List<StatusAuditEntry>,
        val registers: List<SavedRegisterRecord>,
        val latestBooking: Appointment?,
        val closingState: ClosingDialogState,
        val banner: String?
    )

    private data class CloudSyncData(
        val online: Boolean,
        val session: StaffSession?,
        val claimReq: Boolean,
        val drafts: List<PendingBookingDraft>,
        val driveQueue: List<PendingDriveUpload>
    )

    private data class AuthUiData(
        val usage: CloudUsageMetrics,
        val busy: Boolean,
        val err: String?,
        val resetCode: String?,
        val driveInfo: DriveConnectInfo?
    )

    private data class AlertUiData(
        val voiceEnabled: Boolean,
        val alertLogs: List<QueueAlertLog>
    )

    private data class CombinedCore(
        val base: BasePrefs,
        val clinic: ClinicData,
        val aux: AuxData,
        val sync: CloudSyncData,
        val authUi: AuthUiData
    )

    sealed class QrResolutionResult {
        data class HospitalFound(val hospital: Hospital) : QrResolutionResult()
        data class BookingFound(val appointment: Appointment) : QrResolutionResult()
        data object Invalid : QrResolutionResult()
    }
}
