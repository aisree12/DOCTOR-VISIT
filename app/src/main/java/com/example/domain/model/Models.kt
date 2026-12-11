package com.example.domain.model

enum class AppLanguage(val code: String, val nativeName: String) {
    KANNADA("kn", "ಕನ್ನಡ"),
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी")
}

enum class UserRole {
    PATIENT,
    DOCTOR,
    RECEPTIONIST,
    ADMIN
}

enum class DoctorLocationStatus {
    IN_TOWN,
    OUT_OF_STATION,
    NOT_CONFIRMED
}

enum class ChamberStatus {
    IN_CHAMBER_ACTIVE,
    PAUSED_NOT_IN_CHAMBER,
    DELAYED,
    NOT_CONFIRMED
}

enum class ArrivalWindow(val rangeLabel: String, val startMinutesFromMidnight: Int) {
    MORNING_EARLY("09:00 AM - 10:30 AM", 9 * 60),
    MORNING_LATE("10:30 AM - 12:30 PM", 10 * 60 + 30),
    EVENING_EARLY("05:00 PM - 06:30 PM", 17 * 60),
    EVENING_LATE("06:30 PM - 08:00 PM", 18 * 60 + 30)
}

enum class PhoneOwner {
    PATIENT_OWN,
    FAMILY_MEMBER
}

enum class BookingType {
    ONLINE_PATIENT,
    WALK_IN,
    RECEPTION_BOOKING
}

enum class QueueStatus {
    WAITING,
    PAUSED,
    IN_CONSULTATION,
    COMPLETED,
    CANCELLED,
    ABSENT
}

enum class PaymentMode {
    CASH,
    UPI,
    OTHER,
    UNPAID
}

enum class PaymentState {
    PENDING,
    VERIFIED,
    COLLECTED,
    BALANCE_DUE,
    REFUNDED
}

enum class DriveBackupStatus {
    NOT_CONFIGURED,
    PENDING_RETRY,
    UPLOADED,
    FAILED
}

enum class AlertDeliveryStatus {
    NONE,
    QUEUED_RETRY,
    SENT,
    DELIVERED
}

data class QueueAlertLog(
    val id: String,
    val appointmentId: String,
    val bookingRef: String,
    val queueNumber: Int,
    val patientName: String,
    val turnKey: String,
    val messageText: String,
    val status: AlertDeliveryStatus,
    val createdAtDisplay: String,
    val syncedToCloud: Boolean = false
)

data class FutureDateStatus(
    val dateIso: String,
    val locationStatus: DoctorLocationStatus,
    val note: String = ""
)

data class ScheduleVisibilityRange(
    val id: String,
    val doctorId: String,
    val startDateIso: String,
    val endDateIso: String,
    val scheduleVisible: Boolean,
    val isHolidayOrLeave: Boolean = false,
    val blockedReason: String = "",
    val locationStatus: DoctorLocationStatus = DoctorLocationStatus.NOT_CONFIRMED,
    val chamberStatus: ChamberStatus = ChamberStatus.NOT_CONFIRMED,
    val delayMinutes: Int = 0
)

data class Hospital(
    val id: String,
    val name: String,
    val branchPlace: String,
    val address: String,
    val contactNumber: String,
    val bookingLink: String,
    val qrPayload: String,
    val upiId: String,
    val upiRecipientName: String,
    val consultationFee: Int,
    val defaultTokenAdvance: Int,
    val activeSessionName: String,
    val minimumBookingPayment: Int = 100,
    val upiQrPayload: String = "",
    val googleDriveConnected: Boolean = false,
    val googleDriveAccount: String = "",
    val hospitalArrangementForOutOfStation: Boolean = false,
    val otherPaymentEnabled: Boolean = false,
    val retentionPolicyDays: Int = 365
)

data class Doctor(
    val id: String,
    val hospitalId: String,
    val name: String,
    val speciality: String,
    val qualification: String,
    val registrationNumber: String,
    val publishedContactNumber: String,
    val publishContactToPatients: Boolean,
    val locationStatus: DoctorLocationStatus,
    val chamberStatus: ChamberStatus,
    val avgConsultMinutes: Int = 12,
    val sessionStartMinutes: Int = 9 * 60,
    val sessionEndMinutes: Int = 13 * 60,
    val extendedMinutes: Int = 0,
    val breakActive: Boolean = false,
    val breakMinutes: Int = 0,
    val delayMinutes: Int = 0,
    val scheduleVisible: Boolean = true,
    val isHolidayOrLeave: Boolean = false,
    val blockedReason: String = "",
    val futureLocationOverrides: List<FutureDateStatus> = emptyList(),
    val visibilityRanges: List<ScheduleVisibilityRange> = emptyList(),
    val sundayWorking: Boolean = false,
    val currentlyConsulting: Boolean = false
)

data class StaffMember(
    val id: String,
    val hospitalId: String,
    val username: String = "",
    val name: String,
    val role: UserRole,
    val canUpdateDoctorStatus: Boolean,
    val canVerifyUpi: Boolean,
    val canCloseRegister: Boolean,
    val canManageStaff: Boolean = false,
    val canManageDrive: Boolean = false,
    val active: Boolean = true
)

data class StaffSession(
    val token: String,
    val staffId: String,
    val hospitalId: String,
    val username: String,
    val fullName: String,
    val role: UserRole,
    val expiresAtMs: Long,
    val canUpdateDoctorStatus: Boolean,
    val canVerifyUpi: Boolean,
    val canCloseRegister: Boolean,
    val canManageStaff: Boolean,
    val canManageDrive: Boolean
)

data class Appointment(
    val id: String,
    val bookingRef: String,
    val qrVerificationToken: String = bookingRef,
    val hospitalId: String,
    val doctorId: String,
    val dateIso: String,
    val queueNumber: Int,
    val patientName: String,
    val mobileNumber: String,
    val phoneOwner: PhoneOwner,
    val villagePlace: String,
    val arrivalWindow: ArrivalWindow = ArrivalWindow.MORNING_EARLY,
    val estimatedConsultMinutes: Int,
    val bookingType: BookingType,
    val status: QueueStatus,
    val isEmergencyPriority: Boolean = false,
    val isPriorityReturn: Boolean = false,
    val feeTotal: Int,
    val tokenPaid: Int,
    val balanceDue: Int,
    val paymentMode: PaymentMode,
    val paymentState: PaymentState,
    val transactionRef: String = "",
    val verifiedByStaff: String = "",
    val verifiedAtDisplay: String = "",
    val notes: String = "",
    val createdAtDisplay: String = "",
    val sessionName: String = "",
    val sessionStartMinutes: Int = 0,
    val sessionEndMinutes: Int = 0,
    val issuedTimingDisplay: String = "",
    val consultStartedAtMs: Long = 0L,
    val consultEndedAtMs: Long = 0L,
    val actualConsultDurationSeconds: Int = 0,
    val alertStatus: AlertDeliveryStatus = AlertDeliveryStatus.NONE,
    val alertedTurnKey: String = "",
    val lastAlertedAtDisplay: String = ""
)

data class PendingBookingDraft(
    val id: String,
    val hospitalId: String,
    val doctorId: String,
    val dateIso: String,
    val arrivalWindow: ArrivalWindow,
    val patientName: String,
    val mobileNumber: String,
    val phoneOwner: PhoneOwner,
    val villagePlace: String,
    val payTokenNowViaUpi: Boolean,
    val idempotencyKey: String,
    val createdAtDisplay: String,
    val lastError: String = ""
)

data class PendingDriveUpload(
    val registerId: String,
    val hospitalId: String,
    val operatingDate: String,
    val localFilePath: String,
    val lastAttemptDisplay: String
)

data class StatusAuditEntry(
    val id: String,
    val timestampDisplay: String,
    val staffName: String,
    val staffRole: UserRole,
    val actionSummary: String
)

data class DailySummary(
    val totalBookings: Int,
    val completed: Int,
    val waitingInQueue: Int,
    val cancelled: Int,
    val absent: Int,
    val tokenAdvanceCollected: Int,
    val balanceCollected: Int,
    val cashCollection: Int,
    val upiCollection: Int,
    val otherCollection: Int,
    val totalCollection: Int
)

data class SavedRegisterRecord(
    val id: String,
    val dateIso: String,
    val hospitalName: String,
    val branchPlace: String,
    val doctorName: String,
    val closingTimeDisplay: String,
    val filePath: String,
    val driveBackupPrepared: Boolean,
    val driveBackupStatus: DriveBackupStatus = if (driveBackupPrepared) DriveBackupStatus.UPLOADED else DriveBackupStatus.NOT_CONFIGURED,
    val driveFolderPath: String = "",
    val summary: DailySummary
)

data class CloudUsageMetrics(
    val appointmentsCount: Int = 0,
    val activeQueueCount: Int = 0,
    val auditLogsCount: Int = 0,
    val savedRegistersCount: Int = 0,
    val softThreshold: Int = 400_000,
    val approachingThreshold: Boolean = false
)
