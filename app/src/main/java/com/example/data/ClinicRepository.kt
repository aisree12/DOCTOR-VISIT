package com.example.data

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
import kotlinx.coroutines.flow.StateFlow

class OfflineDraftSavedException(val draft: PendingBookingDraft) :
    IllegalStateException("OFFLINE_DRAFT_SAVED:${draft.id}")

interface ClinicRepository {
    val hospitals: StateFlow<List<Hospital>>
    val doctors: StateFlow<List<Doctor>>
    val activeHospitalId: StateFlow<String>
    val appointments: StateFlow<List<Appointment>>
    val staffMembers: StateFlow<List<StaffMember>>
    val auditLogs: StateFlow<List<StatusAuditEntry>>
    val savedRegisters: StateFlow<List<SavedRegisterRecord>>
    val activeDateIso: StateFlow<String>
    val calendarPatientCounts: StateFlow<Map<String, Int>>

    // Stage 2 StateFlows
    val isOnline: StateFlow<Boolean>
    val backendConfigured: Boolean
    val staffSession: StateFlow<StaffSession?>
    val adminClaimRequired: StateFlow<Boolean>
    val pendingBookingDrafts: StateFlow<List<PendingBookingDraft>>
    val pendingDriveUploads: StateFlow<List<PendingDriveUpload>>
    val usageMetrics: StateFlow<CloudUsageMetrics>
    val queueAlertLogs: StateFlow<List<QueueAlertLog>>

    fun selectHospital(hospitalId: String)
    fun selectDate(dateIso: String)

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
    ): Result<Appointment>

    suspend fun submitBookingAsync(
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
        staffOverride: Boolean = false
    ): Result<Appointment>

    suspend fun claimPublicQueueNumber(hospitalId: String, bookingRef: String, qrVerificationToken: String): Result<Int>

    suspend fun retryPendingBookingDrafts(): Int

    fun startConsultation(appointmentId: String): Result<Unit>
    fun completeConsultation(appointmentId: String): Result<Unit>
    fun markAbsent(appointmentId: String)
    fun markPatientReturnedPriority(appointmentId: String)
    fun cancelAppointment(appointmentId: String)
    fun toggleEmergencyPriority(appointmentId: String)
    fun updateAppointmentQueueAndTiming(
        appointmentId: String,
        newQueueNumber: Int?,
        newIssuedTiming: String,
        staffName: String,
        staffRole: UserRole
    ): Result<Unit>
    fun acknowledgePatientAlert(appointmentId: String, turnKey: String)
    suspend fun ackPublicAlert(hospitalId: String, bookingRef: String, turnKey: String)
    suspend fun retryPendingAlerts(): Int

    fun updateDoctorLocationStatus(
        doctorId: String,
        status: DoctorLocationStatus,
        staffName: String,
        staffRole: UserRole
    )

    fun updateDoctorChamberStatus(
        doctorId: String,
        status: ChamberStatus,
        delayMinutes: Int = 0,
        staffName: String,
        staffRole: UserRole
    )

    fun addBreak(doctorId: String, minutes: Int, staffName: String, staffRole: UserRole)
    fun resumeEarly(doctorId: String, staffName: String, staffRole: UserRole)
    fun extendConsultationHours(doctorId: String, extraMinutes: Int, staffName: String, staffRole: UserRole)
    fun setFutureLocationStatus(doctorId: String, dateIso: String, status: DoctorLocationStatus, note: String)
    fun setScheduleVisibility(
        doctorId: String,
        startDateIso: String,
        endDateIso: String,
        scheduleVisible: Boolean,
        isHolidayOrLeave: Boolean,
        locationStatus: DoctorLocationStatus,
        blockedReason: String,
        staffName: String,
        staffRole: UserRole
    )
    fun togglePublishDoctorPhone(doctorId: String, publish: Boolean)

    fun submitUpiTransactionRef(appointmentId: String, transactionRef: String, staffName: String)

    fun updatePayment(
        appointmentId: String,
        mode: PaymentMode,
        state: PaymentState,
        tokenPaid: Int,
        balanceDue: Int,
        notes: String? = null,
        verifiedByStaff: String = "",
        transactionRef: String? = null
    )

    fun updateHospitalConfig(hospital: Hospital)
    suspend fun saveHospitalConfig(hospital: Hospital): Result<Unit>
    fun updateDoctorProfile(doctor: Doctor)
    fun toggleStaffPermission(
        staffId: String,
        canUpdateStatus: Boolean? = null,
        canVerifyUpi: Boolean? = null,
        canCloseRegister: Boolean? = null
    )

    fun recordSavedRegister(
        hospital: Hospital,
        doctor: Doctor,
        closingTimeDisplay: String,
        filePath: String,
        summary: DailySummary
    ): SavedRegisterRecord

    fun startFreshTomorrow(newDateIso: String, staffName: String, registerFilePath: String? = null)

    // Stage 2 Auth, Admin & Cloud Operations
    suspend fun checkBootstrapStatus(hospitalId: String)
    suspend fun registerClinic(code: String, clinicName: String, branchPlace: String, contactNumber: String, username: String, fullName: String, password: String): Result<StaffSession>
    suspend fun bootstrapAdmin(hospitalId: String, username: String, fullName: String, password: String, setupSecret: String): Result<StaffSession>
    suspend fun login(hospitalId: String, username: String, password: String): Result<StaffSession>
    suspend fun logout()
    suspend fun requestPasswordReset(username: String): Result<String>
    suspend fun confirmPasswordReset(hospitalId: String, username: String, resetCode: String, newPassword: String): Result<Unit>
    suspend fun createStaffAccount(
        username: String,
        fullName: String,
        role: UserRole,
        password: String,
        canUpdateDoctorStatus: Boolean,
        canVerifyUpi: Boolean,
        canCloseRegister: Boolean
    ): Result<StaffMember>
    suspend fun getDriveConnectInfo(): Result<DriveConnectInfo>
    suspend fun retryPendingDriveUploads(): Int
    suspend fun disconnectDrive()
    suspend fun refreshUsageMetrics()
    suspend fun refreshFromBackend()
    suspend fun resolveStaffQr(payload: String): Result<Appointment>
    suspend fun confirmStaffQrArrival(payload: String): Result<String>
}

