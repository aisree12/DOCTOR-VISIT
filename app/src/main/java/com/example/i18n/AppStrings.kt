package com.example.i18n

import com.example.domain.model.AppLanguage
import com.example.domain.model.BookingType
import com.example.domain.model.ChamberStatus
import com.example.domain.model.DoctorLocationStatus
import com.example.domain.model.PaymentMode
import com.example.domain.model.PaymentState
import com.example.domain.model.PhoneOwner
import com.example.domain.model.QueueStatus
import com.example.domain.model.UserRole

data class Stage2Strings(
    val staffLoginTitle: String,
    val firstRunAdminClaimTitle: String,
    val firstRunAdminClaimBody: String,
    val claimAdminAccountBtn: String,
    val staffSignInBtn: String,
    val logoutBtn: String,
    val usernameLabel: String,
    val fullNameLabel: String,
    val passwordLabel: String,
    val newPasswordLabel: String,
    val resetCodeLabel: String,
    val forgotResetPasswordBtn: String,
    val confirmResetPasswordBtn: String,
    val generateResetCodeBtn: String,
    val signedInAsLabel: String,
    val accessRestrictedLabel: String,
    val networkOnlineLabel: String,
    val networkOfflineLabel: String,
    val pendingDraftsLabel: String,
    val retrySyncBtn: String,
    val offlineDraftSavedWarning: String,
    val errScheduleVisibilityOff: String,
    val errDoctorOnLeave: String,
    val scheduleVisibilityLabel: String,
    val scheduleVisibleOn: String,
    val scheduleVisibleOff: String,
    val markHolidayLeaveLabel: String,
    val applyVisibilityRangeBtn: String,
    val upiTransactionRefHint: String,
    val saveUpiRefBtn: String,
    val verifiedByLabel: String,
    val createStaffSection: String,
    val createStaffBtn: String,
    val retentionPolicyDaysField: String,
    val retryDriveBackupBtn: String,
    val pendingDriveBackupsLabel: String,
    val usageMonitorSection: String,
    val softCapacityNote: String,
    val awaitingOAuthNotice: String,
    val viewReceiptQrBtn: String,
    val managePaymentBtn: String,
    val grantReceptionAuthorityLabel: String,
    val clinicSettingsBtn: String,
    val payAtClinicDynamic: String,
    val payTokenUpiDynamic: String,
    val fullMobileLabel: String,
    val hospitalAssignedSessionNotice: String,
    val hospitalIssuedTimingLabel: String,
    val elapsedConsultTimerLabel: String,
    val timerNotStartedNotice: String,
    val errActiveConsultExists: String,
    val consultationHistoryTitle: String,
    val consultDurationLabel: String,
    val startedAtLabel: String,
    val endedAtLabel: String,
    val nextThreeAlertsTitle: String,
    val kannadaAlertMessageDisplay: String,
    val alertStatusQueued: String,
    val alertStatusSent: String,
    val alertStatusDelivered: String,
    val alertStatusNone: String,
    val voiceAlertsToggleLabel: String,
    val enableNotificationsBtn: String,
    val notificationDeniedBanner: String,
    val acknowledgeAlertBtn: String,
    val replayVoiceAlertBtn: String,
    val retryPendingAlertsBtn: String,
    val editQueueTimingBtn: String,
    val editQueueNumberField: String,
    val editIssuedTimingField: String,
    val saveQueueTimingBtn: String
)

data class AppStrings(
    val appTitle: String,
    val developerCredit: String,
    val chooseLanguageTitle: String,
    val chooseLanguageSubtitle: String,
    val continueLabel: String,
    val languageLabel: String,

    // Roles & Navigation
    val rolePatient: String,
    val roleDoctor: String,
    val roleReception: String,
    val roleAdmin: String,
    val switchRoleLabel: String,
    val backLabel: String,
    val closeLabel: String,
    val saveLabel: String,
    val cancelLabel: String,
    val confirmLabel: String,

    // Patient Home
    val patientHomeTagline: String,
    val findHospitalDoctor: String,
    val findHospitalSubtitle: String,
    val bookAppointment: String,
    val bookAppointmentSubtitle: String,
    val myBookingLiveQueue: String,
    val myBookingSubtitle: String,
    val scanHospitalQr: String,
    val scanHospitalQrSubtitle: String,
    val clinicContactTitle: String,
    val callClinicLabel: String,
    val openBookingLinkLabel: String,
    val pilotClinicBadge: String,

    // Doctor Statuses
    val locationStatusTitle: String,
    val locationInTown: String,
    val locationOutOfStation: String,
    val locationNotConfirmed: String,
    val chamberStatusTitle: String,
    val chamberInChamber: String,
    val chamberPaused: String,
    val chamberDelayed: String,
    val chamberNotConfirmed: String,
    val outOfStationBookingWarning: String,
    val pausedBookingWarning: String,
    val delayedNoticeBanner: String,

    // 5-Step Booking Wizard
    val bookingStepPrefix: String,
    val step1SelectHospital: String,
    val step2DoctorAvailability: String,
    val step3DateArrivalWindow: String,
    val step4PatientDetails: String,
    val step5ReviewConfirm: String,
    val consultationFeeLabel: String,
    val tokenAdvanceLabel: String,
    val selectDateLabel: String,
    val preferredArrivalWindowLabel: String,
    val hybridModelExplanation: String,
    val estimateDisclaimer: String,
    val patientFullNameLabel: String,
    val mobileNumberLabel: String,
    val villagePlaceLabel: String,
    val mobileBelongsToLabel: String,
    val phoneOwnerSelf: String,
    val phoneOwnerFamily: String,
    val familyMobileHint: String,
    val noOtpAccountNotice: String,
    val paymentOptionTitle: String,
    val payAtReceptionCash: String,
    val payTokenUpiQr: String,
    val upiDirectNotice: String,
    val reviewAndConfirmBtn: String,
    val nextStepBtn: String,
    val previousStepBtn: String,

    // Validation
    val errNameRequired: String,
    val errMobileInvalid: String,
    val errVillageRequired: String,
    val errBookingBlockedOutOfStation: String,
    val errBookingBlockedPaused: String,
    val errBookingBlockedChamberNotConfirmed: String,

    // Confirmation & Receipt
    val bookingConfirmedTitle: String,
    val bookingRefLabel: String,
    val queueNumberLabel: String,
    val arrivalWindowLabel: String,
    val estimatedConsultTimeLabel: String,
    val paymentInfoLabel: String,
    val qrVerificationNote: String,
    val printReceiptBtn: String,
    val shareReceiptBtn: String,
    val viewLiveQueueBtn: String,
    val backToHomeBtn: String,

    // Live Queue & Directory & QR Scanner
    val searchHospitalHint: String,
    val enterRefOrMobileHint: String,
    val searchBookingBtn: String,
    val noBookingsFound: String,
    val nowServingLabel: String,
    val yourQueueLabel: String,
    val patientsAheadLabel: String,
    val cameraPermissionTitle: String,
    val cameraPermissionBody: String,
    val grantCameraPermissionBtn: String,
    val manualQrCodeHint: String,
    val resolveQrBtn: String,
    val simulateClinicQrBtn: String,
    val invalidQrMessage: String,

    // Doctor Dashboard
    val doctorDashboardTitle: String,
    val currentPatientLabel: String,
    val nextPatientLabel: String,
    val noActiveConsultation: String,
    val waitingCountLabel: String,
    val completedCountLabel: String,
    val totalTodayLabel: String,
    val startConsultationBtn: String,
    val completeConsultationBtn: String,
    val pauseClinicBtn: String,
    val resumeClinicBtn: String,
    val resumeEarlyBtn: String,
    val addBreakBtn: String,
    val extendHoursBtn: String,
    val markEmergencyBtn: String,
    val emergencyBadge: String,
    val markAbsentBtn: String,
    val manageFutureDatesTitle: String,
    val publishDateStatusBtn: String,
    val doctorContactVisibleLabel: String,

    // Reception Dashboard
    val receptionCounterTitle: String,
    val registerWalkInBtn: String,
    val bookForPatientBtn: String,
    val verifyQrBtn: String,
    val dailySummaryBtn: String,
    val closeTodayRegisterBtn: String,
    val walkInSameQueueNote: String,
    val collectCashBtn: String,
    val verifyUpiBtn: String,
    val markBalanceDueBtn: String,
    val refundPaymentBtn: String,
    val upiVerificationChecklist: String,
    val staffAuditLogTitle: String,
    val authoriseOverrideLabel: String,

    // Payment & Status labels
    val bookingOnline: String,
    val bookingWalkIn: String,
    val bookingReception: String,
    val statusWaiting: String,
    val statusInConsult: String,
    val statusCompleted: String,
    val statusCancelled: String,
    val statusAbsent: String,
    val modeCash: String,
    val modeUpi: String,
    val modeOther: String,
    val modeUnpaid: String,
    val statePending: String,
    val stateVerified: String,
    val stateCollected: String,
    val stateBalanceDue: String,
    val stateRefunded: String,

    // Daily Summary & Closing Workflow
    val dailySummaryTitle: String,
    val totalBookingsLabel: String,
    val cancelledCountLabel: String,
    val absentCountLabel: String,
    val tokenCollectedLabel: String,
    val balanceCollectedLabel: String,
    val cashCollectionLabel: String,
    val upiCollectionLabel: String,
    val otherCollectionLabel: String,
    val totalCollectionLabel: String,
    val closingStep1Generate: String,
    val closingStep2SavedConfirm: String,
    val closingStep3PrintShare: String,
    val closingStep4DriveStatus: String,
    val closingStep5StartFreshAsk: String,
    val startFreshTomorrowBtn: String,
    val queueClearedMessage: String,
    val driveReadyMessage: String,
    val driveNotConfiguredMessage: String,

    // Admin Screen
    val adminTitle: String,
    val hospitalDetailsSection: String,
    val doctorProfileSection: String,
    val staffPermissionsSection: String,
    val upiConfigSection: String,
    val hospitalQrLinkSection: String,
    val googleDriveSection: String,
    val savedRegistersSection: String,
    val hospitalNameField: String,
    val branchPlaceField: String,
    val addressField: String,
    val contactPhoneField: String,
    val doctorNameField: String,
    val specialityField: String,
    val feeField: String,
    val tokenAdvanceField: String,
    val upiIdField: String,
    val upiRecipientField: String,
    val connectDriveBtn: String,
    val disconnectDriveBtn: String,
    val shareHospitalLinkBtn: String,
    val noSavedRegistersYet: String,
    val openPrintPdfBtn: String,
    val sharePdfBtn: String,

    // PDF Headings (always rendered cleanly)
    val pdfRegisterTitle: String,
    val pdfSessionLabel: String,
    val pdfClosingTimeLabel: String,
    val pdfColSerial: String,
    val pdfColQueue: String,
    val pdfColPatient: String,
    val pdfColMobile: String,
    val pdfColVillage: String,
    val pdfColType: String,
    val pdfColPayMode: String,
    val pdfColTokenPaid: String,
    val pdfColBalanceDue: String,
    val pdfColNotes: String,
    val pdfDoctorSignature: String,
    val pdfReceptionSignature: String,
    val pdfPagePrefix: String,
    val pdfPageOf: String,

    val stage2: Stage2Strings
) {
    val staffLoginTitle: String get() = stage2.staffLoginTitle
    val firstRunAdminClaimTitle: String get() = stage2.firstRunAdminClaimTitle
    val firstRunAdminClaimBody: String get() = stage2.firstRunAdminClaimBody
    val claimAdminAccountBtn: String get() = stage2.claimAdminAccountBtn
    val staffSignInBtn: String get() = stage2.staffSignInBtn
    val logoutBtn: String get() = stage2.logoutBtn
    val usernameLabel: String get() = stage2.usernameLabel
    val fullNameLabel: String get() = stage2.fullNameLabel
    val passwordLabel: String get() = stage2.passwordLabel
    val newPasswordLabel: String get() = stage2.newPasswordLabel
    val resetCodeLabel: String get() = stage2.resetCodeLabel
    val forgotResetPasswordBtn: String get() = stage2.forgotResetPasswordBtn
    val confirmResetPasswordBtn: String get() = stage2.confirmResetPasswordBtn
    val generateResetCodeBtn: String get() = stage2.generateResetCodeBtn
    val signedInAsLabel: String get() = stage2.signedInAsLabel
    val accessRestrictedLabel: String get() = stage2.accessRestrictedLabel
    val networkOnlineLabel: String get() = stage2.networkOnlineLabel
    val networkOfflineLabel: String get() = stage2.networkOfflineLabel
    val pendingDraftsLabel: String get() = stage2.pendingDraftsLabel
    val retrySyncBtn: String get() = stage2.retrySyncBtn
    val offlineDraftSavedWarning: String get() = stage2.offlineDraftSavedWarning
    val errScheduleVisibilityOff: String get() = stage2.errScheduleVisibilityOff
    val errDoctorOnLeave: String get() = stage2.errDoctorOnLeave
    val scheduleVisibilityLabel: String get() = stage2.scheduleVisibilityLabel
    val scheduleVisibleOn: String get() = stage2.scheduleVisibleOn
    val scheduleVisibleOff: String get() = stage2.scheduleVisibleOff
    val markHolidayLeaveLabel: String get() = stage2.markHolidayLeaveLabel
    val applyVisibilityRangeBtn: String get() = stage2.applyVisibilityRangeBtn
    val upiTransactionRefHint: String get() = stage2.upiTransactionRefHint
    val saveUpiRefBtn: String get() = stage2.saveUpiRefBtn
    val verifiedByLabel: String get() = stage2.verifiedByLabel
    val createStaffSection: String get() = stage2.createStaffSection
    val createStaffBtn: String get() = stage2.createStaffBtn
    val retentionPolicyDaysField: String get() = stage2.retentionPolicyDaysField
    val retryDriveBackupBtn: String get() = stage2.retryDriveBackupBtn
    val pendingDriveBackupsLabel: String get() = stage2.pendingDriveBackupsLabel
    val usageMonitorSection: String get() = stage2.usageMonitorSection
    val softCapacityNote: String get() = stage2.softCapacityNote
    val awaitingOAuthNotice: String get() = stage2.awaitingOAuthNotice
    val viewReceiptQrBtn: String get() = stage2.viewReceiptQrBtn
    val managePaymentBtn: String get() = stage2.managePaymentBtn
    val grantReceptionAuthorityLabel: String get() = stage2.grantReceptionAuthorityLabel
    val clinicSettingsBtn: String get() = stage2.clinicSettingsBtn
    val payAtClinicDynamic: String get() = stage2.payAtClinicDynamic
    val payTokenUpiDynamic: String get() = stage2.payTokenUpiDynamic
    val fullMobileLabel: String get() = stage2.fullMobileLabel
    val hospitalAssignedSessionNotice: String get() = stage2.hospitalAssignedSessionNotice
    val hospitalIssuedTimingLabel: String get() = stage2.hospitalIssuedTimingLabel
    val elapsedConsultTimerLabel: String get() = stage2.elapsedConsultTimerLabel
    val timerNotStartedNotice: String get() = stage2.timerNotStartedNotice
    val errActiveConsultExists: String get() = stage2.errActiveConsultExists
    val consultationHistoryTitle: String get() = stage2.consultationHistoryTitle
    val consultDurationLabel: String get() = stage2.consultDurationLabel
    val startedAtLabel: String get() = stage2.startedAtLabel
    val endedAtLabel: String get() = stage2.endedAtLabel
    val nextThreeAlertsTitle: String get() = stage2.nextThreeAlertsTitle
    val kannadaAlertMessageDisplay: String get() = stage2.kannadaAlertMessageDisplay
    val alertStatusQueued: String get() = stage2.alertStatusQueued
    val alertStatusSent: String get() = stage2.alertStatusSent
    val alertStatusDelivered: String get() = stage2.alertStatusDelivered
    val alertStatusNone: String get() = stage2.alertStatusNone
    val voiceAlertsToggleLabel: String get() = stage2.voiceAlertsToggleLabel
    val enableNotificationsBtn: String get() = stage2.enableNotificationsBtn
    val notificationDeniedBanner: String get() = stage2.notificationDeniedBanner
    val acknowledgeAlertBtn: String get() = stage2.acknowledgeAlertBtn
    val replayVoiceAlertBtn: String get() = stage2.replayVoiceAlertBtn
    val retryPendingAlertsBtn: String get() = stage2.retryPendingAlertsBtn
    val editQueueTimingBtn: String get() = stage2.editQueueTimingBtn
    val editQueueNumberField: String get() = stage2.editQueueNumberField
    val editIssuedTimingField: String get() = stage2.editIssuedTimingField
    val saveQueueTimingBtn: String get() = stage2.saveQueueTimingBtn

    fun alertStatusText(status: com.example.domain.model.AlertDeliveryStatus): String = when (status) {
        com.example.domain.model.AlertDeliveryStatus.QUEUED_RETRY -> alertStatusQueued
        com.example.domain.model.AlertDeliveryStatus.SENT -> alertStatusSent
        com.example.domain.model.AlertDeliveryStatus.DELIVERED -> alertStatusDelivered
        com.example.domain.model.AlertDeliveryStatus.NONE -> alertStatusNone
    }
    fun locationText(status: DoctorLocationStatus): String = when (status) {
        DoctorLocationStatus.IN_TOWN -> locationInTown
        DoctorLocationStatus.OUT_OF_STATION -> locationOutOfStation
        DoctorLocationStatus.NOT_CONFIRMED -> locationNotConfirmed
    }

    fun chamberText(status: ChamberStatus): String = when (status) {
        ChamberStatus.IN_CHAMBER_ACTIVE -> chamberInChamber
        ChamberStatus.PAUSED_NOT_IN_CHAMBER -> chamberPaused
        ChamberStatus.DELAYED -> chamberDelayed
        ChamberStatus.NOT_CONFIRMED -> chamberNotConfirmed
    }

    fun bookingTypeText(type: BookingType): String = when (type) {
        BookingType.ONLINE_PATIENT -> bookingOnline
        BookingType.WALK_IN -> bookingWalkIn
        BookingType.RECEPTION_BOOKING -> bookingReception
    }

    fun queueStatusText(status: QueueStatus): String = when (status) {
        QueueStatus.WAITING -> statusWaiting
        QueueStatus.PAUSED -> "Awaiting payment"
        QueueStatus.IN_CONSULTATION -> statusInConsult
        QueueStatus.COMPLETED -> statusCompleted
        QueueStatus.CANCELLED -> statusCancelled
        QueueStatus.ABSENT -> statusAbsent
    }

    fun paymentModeText(mode: PaymentMode): String = when (mode) {
        PaymentMode.CASH -> modeCash
        PaymentMode.UPI -> modeUpi
        PaymentMode.OTHER -> modeOther
        PaymentMode.UNPAID -> modeUnpaid
    }

    fun paymentStateText(state: PaymentState): String = when (state) {
        PaymentState.PENDING -> statePending
        PaymentState.VERIFIED -> stateVerified
        PaymentState.COLLECTED -> stateCollected
        PaymentState.BALANCE_DUE -> stateBalanceDue
        PaymentState.REFUNDED -> stateRefunded
    }

    fun phoneOwnerText(owner: PhoneOwner): String = when (owner) {
        PhoneOwner.PATIENT_OWN -> phoneOwnerSelf
        PhoneOwner.FAMILY_MEMBER -> phoneOwnerFamily
    }

    fun roleText(role: UserRole): String = when (role) {
        UserRole.PATIENT -> rolePatient
        UserRole.DOCTOR -> roleDoctor
        UserRole.RECEPTIONIST -> roleReception
        UserRole.ADMIN -> roleAdmin
    }
}

object StringsRepository {
    fun get(language: AppLanguage): AppStrings = when (language) {
        AppLanguage.ENGLISH -> StringsEn
        AppLanguage.KANNADA -> StringsKn
        AppLanguage.HINDI -> StringsHi
    }
}
