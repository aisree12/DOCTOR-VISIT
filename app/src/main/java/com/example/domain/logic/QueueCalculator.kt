package com.example.domain.logic

import com.example.domain.model.Appointment
import com.example.domain.model.BookingType
import com.example.domain.model.ChamberStatus
import com.example.domain.model.DailySummary
import com.example.domain.model.Doctor
import com.example.domain.model.DoctorLocationStatus
import com.example.domain.model.Hospital
import com.example.domain.model.PaymentMode
import com.example.domain.model.PaymentState
import com.example.domain.model.QueueStatus
import java.util.Locale
import java.util.Calendar
import java.util.TimeZone

object QueueCalculator {

    const val KANNADA_QUEUE_ALERT_MESSAGE =
        "ನಿಮ್ಮ ಸರದಿ ಬರಲಿದೆ, ಸಿದ್ಧರಾಗಿ ಇರಿ. ದಯವಿಟ್ಟು ವೈದ್ಯರ ಕೊಠಡಿಯ ಹತ್ತಿರ ಕಾಯಿರಿ."

    fun nextQueueNumber(appointmentsForDate: List<Appointment>): Int {
        return (appointmentsForDate.maxOfOrNull { it.queueNumber } ?: 0) + 1
    }

    /**
     * Selects up to [limit] eligible WAITING patients in queue order (emergency priority first,
     * then queue number ascending). Excludes IN_CONSULTATION, COMPLETED, ABSENT, and CANCELLED.
     */
    fun selectNextEligibleForAlert(
        appointments: List<Appointment>,
        limit: Int = 3
    ): List<Appointment> {
        return appointments
            .filter { it.status == QueueStatus.WAITING }
            .sortedWith(
                compareByDescending<Appointment> { it.isPriorityReturn }
                    .thenByDescending { it.isEmergencyPriority }
                    .thenBy { it.queueNumber }
            )
            .take(limit.coerceAtLeast(0))
    }

    fun computeAlertTurnKey(activeConsult: Appointment?): String {
        if (activeConsult == null) return ""
        return "turn:${activeConsult.id}:${activeConsult.consultStartedAtMs}"
    }

    fun formatDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(0)
        val hours = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }

    /**
     * Recalculates estimated consultation times (minutes from midnight) for active queue entries.
     * Hospital/doctor session schedule and live queue position govern estimated timing.
     */
    fun recalculateEstimates(
        appointments: List<Appointment>,
        doctor: Doctor,
        currentClockMinutes: Int = 9 * 60 + 45
    ): List<Appointment> {
        val activeInConsult = appointments.firstOrNull { it.status == QueueStatus.IN_CONSULTATION }
        val waitingList = selectNextEligibleForAlert(appointments, appointments.size)

        val baseStart = maxOf(
            doctor.sessionStartMinutes + doctor.delayMinutes,
            currentClockMinutes
        ) + (if (doctor.breakActive) doctor.breakMinutes else 0) +
            (if (doctor.chamberStatus == ChamberStatus.PAUSED_NOT_IN_CHAMBER) 20 else 0)

        val estimateById = mutableMapOf<String, Int>()
        var cursorMinutes = if (activeInConsult != null) {
            estimateById[activeInConsult.id] = currentClockMinutes
            currentClockMinutes + doctor.avgConsultMinutes
        } else {
            baseStart
        }

        waitingList.forEach { appt ->
            val sessionBase = if (appt.sessionStartMinutes > 0) appt.sessionStartMinutes else doctor.sessionStartMinutes
            val eta = maxOf(cursorMinutes, sessionBase + doctor.delayMinutes)
            estimateById[appt.id] = eta
            cursorMinutes = eta + doctor.avgConsultMinutes
        }

        return appointments.map { appt ->
            val updatedEta = estimateById[appt.id]
            if (updatedEta != null) {
                appt.copy(estimatedConsultMinutes = updatedEta)
            } else {
                appt
            }
        }
    }

    fun formatMinutesToClock(minutesFromMidnight: Int): String {
        val normalized = ((minutesFromMidnight % (24 * 60)) + (24 * 60)) % (24 * 60)
        val hour24 = normalized / 60
        val minute = normalized % 60
        val amPm = if (hour24 >= 12) "PM" else "AM"
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        return String.format(Locale.US, "%02d:%02d %s", hour12, minute, amPm)
    }

    fun computeDailySummary(appointments: List<Appointment>): DailySummary {
        val total = appointments.size
        val completed = appointments.count { it.status == QueueStatus.COMPLETED }
        val waiting = appointments.count {
            it.status == QueueStatus.WAITING || it.status == QueueStatus.IN_CONSULTATION
        }
        val cancelled = appointments.count { it.status == QueueStatus.CANCELLED }
        val absent = appointments.count { it.status == QueueStatus.ABSENT }

        val validPayments = appointments.filter { it.paymentState != PaymentState.REFUNDED }
        val tokenCollected = validPayments.sumOf { it.tokenPaid }
        val balanceCollected = validPayments
            .filter { it.paymentState == PaymentState.COLLECTED || it.paymentState == PaymentState.VERIFIED }
            .sumOf { appt ->
                if (appt.balanceDue == 0 && appt.feeTotal > appt.tokenPaid) {
                    appt.feeTotal - appt.tokenPaid
                } else {
                    0
                }
            }
        val cashCollection = validPayments
            .filter { it.paymentMode == PaymentMode.CASH }
            .sumOf { collectedAmount(it) }
        val upiCollection = validPayments
            .filter { it.paymentMode == PaymentMode.UPI }
            .sumOf { collectedAmount(it) }
        val otherCollection = validPayments
            .filter { it.paymentMode == PaymentMode.OTHER }
            .sumOf { collectedAmount(it) }

        return DailySummary(
            totalBookings = total,
            completed = completed,
            waitingInQueue = waiting,
            cancelled = cancelled,
            absent = absent,
            tokenAdvanceCollected = tokenCollected,
            balanceCollected = balanceCollected,
            cashCollection = cashCollection,
            upiCollection = upiCollection,
            otherCollection = otherCollection,
            totalCollection = cashCollection + upiCollection + otherCollection
        )
    }

    private fun collectedAmount(appt: Appointment): Int {
        return when (appt.paymentState) {
            PaymentState.COLLECTED, PaymentState.VERIFIED -> appt.feeTotal - appt.balanceDue
            PaymentState.BALANCE_DUE, PaymentState.PENDING -> appt.tokenPaid
            PaymentState.REFUNDED -> 0
        }
    }
}

object BookingValidator {

    enum class ValidationIssue {
        NAME_REQUIRED,
        MOBILE_INVALID,
        VILLAGE_REQUIRED,
        DOCTOR_OUT_OF_STATION,
        CHAMBER_PAUSED,
        CHAMBER_NOT_CONFIRMED,
        SCHEDULE_VISIBILITY_OFF,
        DOCTOR_ON_LEAVE,
        CLINIC_CLOSED
    }

    fun validatePatientForm(
        fullName: String,
        mobile: String,
        village: String
    ): List<ValidationIssue> {
        val issues = mutableListOf<ValidationIssue>()
        if (fullName.trim().length < 2) issues += ValidationIssue.NAME_REQUIRED
        val digits = mobile.filter { it.isDigit() }
        if (digits.length != 10) issues += ValidationIssue.MOBILE_INVALID
        if (village.trim().length < 2) issues += ValidationIssue.VILLAGE_REQUIRED
        return issues
    }

    fun checkBookingAllowed(
        doctor: Doctor,
        hospital: Hospital,
        dateIso: String,
        isStaffOverride: Boolean = false
    ): ValidationIssue? {
        val matchingRange = doctor.visibilityRanges.firstOrNull {
            dateIso >= it.startDateIso && dateIso <= it.endDateIso
        }
        val isSunday = runCatching {
            val parts = dateIso.split("-").map { it.toInt() }
            if (parts.size != 3) false else {
                Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                    set(parts[0], parts[1] - 1, parts[2], 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
            }
        }.getOrDefault(false)
        val sundayDateOverride = matchingRange != null &&
            matchingRange.scheduleVisible &&
            !matchingRange.isHolidayOrLeave &&
            (matchingRange.locationStatus != DoctorLocationStatus.OUT_OF_STATION ||
                matchingRange.blockedReason.contains("Receptionist marked Sunday as working", ignoreCase = true))

        if (isSunday && !doctor.sundayWorking && !sundayDateOverride && !isStaffOverride) {
            return ValidationIssue.CLINIC_CLOSED
        }
        if (matchingRange?.blockedReason?.contains("Clinic closed by receptionist", ignoreCase = true) == true &&
            !isStaffOverride
        ) {
            return ValidationIssue.CLINIC_CLOSED
        }
        if (matchingRange == null && !doctor.scheduleVisible && !isStaffOverride) {
            return ValidationIssue.SCHEDULE_VISIBILITY_OFF
        }
        if (matchingRange == null && doctor.isHolidayOrLeave && !isStaffOverride) {
            return ValidationIssue.DOCTOR_ON_LEAVE
        }
        if (matchingRange != null && !matchingRange.scheduleVisible && !isStaffOverride) {
            return ValidationIssue.SCHEDULE_VISIBILITY_OFF
        }
        if (matchingRange != null && matchingRange.isHolidayOrLeave && !isStaffOverride) {
            return ValidationIssue.DOCTOR_ON_LEAVE
        }

        val dateLocation = matchingRange?.locationStatus
            ?: doctor.futureLocationOverrides.firstOrNull { it.dateIso == dateIso }?.locationStatus
            ?: doctor.locationStatus
        if (dateLocation == DoctorLocationStatus.OUT_OF_STATION && !isStaffOverride) {
            return ValidationIssue.DOCTOR_OUT_OF_STATION
        }

        val dateChamberStatus = matchingRange?.chamberStatus ?: doctor.chamberStatus
        if (dateChamberStatus == ChamberStatus.NOT_CONFIRMED && !isStaffOverride) {
            return ValidationIssue.CHAMBER_NOT_CONFIRMED
        }
        if (dateChamberStatus == ChamberStatus.PAUSED_NOT_IN_CHAMBER && !isStaffOverride) {
            return ValidationIssue.CHAMBER_PAUSED
        }

        return null
    }

    fun createBookingReference(hospitalId: String, queueNumber: Int, dateIso: String): String {
        val dayToken = dateIso.replace("-", "").takeLast(4)
        val hospCode = hospitalId.takeLast(2).uppercase(Locale.US)
        return "DA-$hospCode$dayToken-${String.format(Locale.US, "%03d", queueNumber)}"
    }

    fun buildBookingQrPayload(bookingRef: String, hospitalId: String): String {
        // Contains safe reference only — no medical or sensitive personal information
        return "DOCTORAPPOINTMENTS:BOOKING:$bookingRef:$hospitalId"
    }

    fun buildUpiPaymentUri(hospital: Hospital, amountRupees: Int, bookingRef: String): String {
        val encodedName = hospital.upiRecipientName.replace(" ", "%20")
        return "upi://pay?pa=${hospital.upiId}&pn=$encodedName&am=$amountRupees&cu=INR&tn=DoctorAppointments-$bookingRef"
    }
}
