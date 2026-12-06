package com.example

import com.example.data.DemoClinicRepository
import com.example.data.OfflineDraftStore
import com.example.domain.logic.BookingValidator
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.AlertDeliveryStatus
import com.example.domain.model.AppLanguage
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.BookingType
import com.example.domain.model.ChamberStatus
import com.example.domain.model.DailySummary
import com.example.domain.model.DoctorLocationStatus
import com.example.domain.model.PaymentMode
import com.example.domain.model.PaymentState
import com.example.domain.model.PhoneOwner
import com.example.domain.model.QueueStatus
import com.example.domain.model.UserRole
import com.example.i18n.StringsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DoctorVisitLogicTest {

    @Test
    fun `trial reminders are scheduled at the exact server-side threshold not one day late`() {
        val now = 1_000_000L
        val expiry = now + 90L * 24L * 60L * 60L * 1000L
        val dayMs = 24L * 60L * 60L * 1000L

        assertEquals(75L * dayMs, com.example.ui.TrialReminderScheduler.reminderDelayMs(expiry, now, 15, 90))
        assertEquals(83L * dayMs, com.example.ui.TrialReminderScheduler.reminderDelayMs(expiry, now, 7, 90))
        assertEquals(87L * dayMs, com.example.ui.TrialReminderScheduler.reminderDelayMs(expiry, now, 3, 90))
        assertEquals(0L, com.example.ui.TrialReminderScheduler.reminderDelayMs(expiry, now, 15, 15))
        assertEquals(0L, com.example.ui.TrialReminderScheduler.reminderDelayMs(expiry, now, 15, 14))
    }


    @Test
    fun `walk-in joins same sequential queue and emergency priority shifts estimates`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        val initialCount = repo.appointments.value.size
        val result = repo.createBooking(
            hospitalId = "hosp_vijayapura_01",
            doctorId = "doc_kulkarni_01",
            dateIso = repo.activeDateIso.value,
            arrivalWindow = ArrivalWindow.MORNING_LATE,
            patientName = "Mallamma Biradar",
            mobileNumber = "9880123456",
            phoneOwner = PhoneOwner.FAMILY_MEMBER,
            villagePlace = "Indi",
            bookingType = BookingType.WALK_IN,
            payTokenNowViaUpi = false
        )
        assertTrue(result.isSuccess)
        val walkIn = result.getOrThrow()
        assertEquals(initialCount + 1, walkIn.queueNumber)
        assertEquals(BookingType.WALK_IN, walkIn.bookingType)

        val beforeEta = walkIn.estimatedConsultMinutes
        repo.toggleEmergencyPriority(walkIn.id)
        val afterEmergency = repo.appointments.value.first { it.id == walkIn.id }
        assertTrue(afterEmergency.isEmergencyPriority)
        assertTrue(afterEmergency.estimatedConsultMinutes <= beforeEta)
    }

    @Test
    fun `out of station blocks online booking unless staff override enabled`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        repo.updateDoctorLocationStatus(
            "doc_kulkarni_01",
            DoctorLocationStatus.OUT_OF_STATION,
            "Dr. Kulkarni",
            UserRole.DOCTOR
        )
        val blocked = repo.createBooking(
            hospitalId = "hosp_vijayapura_01",
            doctorId = "doc_kulkarni_01",
            dateIso = repo.activeDateIso.value,
            arrivalWindow = ArrivalWindow.MORNING_LATE,
            patientName = "Shiva Kumar",
            mobileNumber = "9845001122",
            phoneOwner = PhoneOwner.PATIENT_OWN,
            villagePlace = "Tikota",
            bookingType = BookingType.ONLINE_PATIENT,
            payTokenNowViaUpi = false,
            staffOverride = false
        )
        assertTrue(blocked.isFailure)
        assertEquals(
            BookingValidator.ValidationIssue.DOCTOR_OUT_OF_STATION.name,
            blocked.exceptionOrNull()?.message
        )

        val allowedByReception = repo.createBooking(
            hospitalId = "hosp_vijayapura_01",
            doctorId = "doc_kulkarni_01",
            dateIso = repo.activeDateIso.value,
            arrivalWindow = ArrivalWindow.MORNING_LATE,
            patientName = "Shiva Kumar",
            mobileNumber = "9845001122",
            phoneOwner = PhoneOwner.PATIENT_OWN,
            villagePlace = "Tikota",
            bookingType = BookingType.RECEPTION_BOOKING,
            payTokenNowViaUpi = false,
            staffOverride = true
        )
        assertTrue(allowedByReception.isSuccess)
    }

    @Test
    fun `pausing chamber preserves confirmed bookings and does not block patient booking`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        val beforeSize = repo.appointments.value.size
        repo.updateDoctorChamberStatus(
            "doc_kulkarni_01",
            ChamberStatus.PAUSED_NOT_IN_CHAMBER,
            0,
            "Kavita Desai",
            UserRole.RECEPTIONIST
        )
        assertEquals(beforeSize, repo.appointments.value.size)

        val attempt = repo.createBooking(
            hospitalId = "hosp_vijayapura_01",
            doctorId = "doc_kulkarni_01",
            dateIso = "2026-12-08",
            arrivalWindow = ArrivalWindow.EVENING_EARLY,
            patientName = "Annappa Gowda",
            mobileNumber = "9911223344",
            phoneOwner = PhoneOwner.PATIENT_OWN,
            villagePlace = "Vijayapura",
            bookingType = BookingType.ONLINE_PATIENT,
            payTokenNowViaUpi = false
        )
        assertTrue(attempt.isSuccess)
        assertTrue(repo.auditLogs.value.any { it.staffName == "Kavita Desai" })
    }

    @Test
    fun `family members can share same mobile number without OTP or email`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        val first = repo.createBooking(
            hospitalId = "hosp_vijayapura_01",
            doctorId = "doc_kulkarni_01",
            dateIso = repo.activeDateIso.value,
            arrivalWindow = ArrivalWindow.EVENING_EARLY,
            patientName = "Gangavva Patil",
            mobileNumber = "9741088212",
            phoneOwner = PhoneOwner.FAMILY_MEMBER,
            villagePlace = "Bableshwar",
            bookingType = BookingType.ONLINE_PATIENT,
            payTokenNowViaUpi = true
        )
        assertTrue(first.isSuccess)
        val sameFamilyMatches = repo.appointments.value.filter { it.mobileNumber == "9741088212" }
        assertTrue(sameFamilyMatches.size >= 3)
    }

    @Test
    fun `daily summary and start fresh tomorrow preserve clinic config and saved registers`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        val hospital = repo.hospitals.value.first()
        val doctor = repo.doctors.value.first()
        val appts = repo.appointments.value.filter { it.hospitalId == hospital.id }
        val summary: DailySummary = QueueCalculator.computeDailySummary(appts)

        assertTrue(summary.totalBookings >= 6)
        assertTrue(summary.cashCollection > 0)
        assertTrue(summary.upiCollection > 0)

        repo.recordSavedRegister(
            hospital = hospital,
            doctor = doctor,
            closingTimeDisplay = "01:15 PM",
            filePath = "/tmp/register.pdf",
            summary = summary
        )
        val previousDate = repo.activeDateIso.value
        val nextDate = java.time.LocalDate.parse(previousDate).plusDays(1).toString()
        repo.startFreshTomorrow(nextDate, "Kavita Desai")

        assertEquals(nextDate, repo.activeDateIso.value)
        assertTrue(repo.appointments.value.none { it.dateIso == previousDate && it.hospitalId == hospital.id })
        assertFalse(repo.hospitals.value.isEmpty())
        assertFalse(repo.doctors.value.isEmpty())
        assertFalse(repo.staffMembers.value.isEmpty())
        assertEquals(1, repo.savedRegisters.value.size)
    }

    @Test
    fun `all three languages preserve mandatory svanamsofts credit and stage 2 labels`() {
        AppLanguage.entries.forEach { lang ->
            val s = StringsRepository.get(lang)
            assertEquals("Developed by www.svanamsofts.com - Vijayapura", s.developerCredit)
            assertTrue(s.bookAppointment.isNotBlank())
            assertTrue(s.closeTodayRegisterBtn.isNotBlank())
            assertTrue(s.pdfRegisterTitle.isNotBlank())
            assertTrue(s.staffLoginTitle.isNotBlank())
            assertTrue(s.offlineDraftSavedWarning.isNotBlank())
            assertTrue(s.scheduleVisibilityLabel.isNotBlank())
            assertTrue(s.awaitingOAuthNotice.isNotBlank())
            assertTrue(s.viewReceiptQrBtn.isNotBlank())
            assertTrue(s.managePaymentBtn.isNotBlank())
            assertTrue(s.grantReceptionAuthorityLabel.isNotBlank())
            assertTrue(s.clinicSettingsBtn.isNotBlank())
            assertTrue(s.fullMobileLabel.isNotBlank())
            val cashText = String.format(java.util.Locale.US, s.payAtClinicDynamic, 350)
            val upiText = String.format(java.util.Locale.US, s.payTokenUpiDynamic, 100, 250)
            assertTrue(cashText.contains("350"))
            assertTrue(upiText.contains("100"))
            assertTrue(upiText.contains("250"))
        }
    }

    @Test
    fun `booking qr payload contains safe reference only and no sensitive medical text`() {
        val payload = BookingValidator.buildBookingQrPayload("DA-011201-009", "hosp_vijayapura_01")
        assertTrue(payload.startsWith("DOCTORAPPOINTMENTS:BOOKING:"))
        assertFalse(payload.contains("diagnosis", ignoreCase = true))
        assertFalse(payload.contains("9845", ignoreCase = true))
    }

    @Test
    fun `pbkdf2 password hashing verifies matching password and rejects wrong password or salt`() {
        val (hashHex, saltHex) = OfflineDraftStore.hashPasswordPbkdf2("ClinicSecure#2026")
        assertEquals(64, hashHex.length)
        assertEquals(32, saltHex.length)
        assertTrue(OfflineDraftStore.verifyPasswordPbkdf2("ClinicSecure#2026", hashHex, saltHex))
        assertFalse(OfflineDraftStore.verifyPasswordPbkdf2("WrongPassword", hashHex, saltHex))
        assertFalse(OfflineDraftStore.verifyPasswordPbkdf2("", hashHex, saltHex))

        val (otherHash, otherSalt) = OfflineDraftStore.hashPasswordPbkdf2("ClinicSecure#2026")
        assertNotEquals(saltHex, otherSalt)
        assertNotEquals(hashHex, otherHash)
        assertFalse(OfflineDraftStore.verifyPasswordPbkdf2("ClinicSecure#2026", hashHex, otherSalt))
    }

    @Test
    fun `schedule visibility off and holiday leave ranges block online patient bookings cleanly`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        repo.setScheduleVisibility(
            doctorId = "doc_kulkarni_01",
            startDateIso = repo.activeDateIso.value,
            endDateIso = repo.activeDateIso.value,
            scheduleVisible = false,
            isHolidayOrLeave = false,
            locationStatus = DoctorLocationStatus.IN_TOWN,
            blockedReason = "Schedule hidden by doctor",
            staffName = "Dr. Kulkarni",
            staffRole = UserRole.DOCTOR
        )
        val hiddenAttempt = repo.createBooking(
            hospitalId = "hosp_vijayapura_01",
            doctorId = "doc_kulkarni_01",
            dateIso = repo.activeDateIso.value,
            arrivalWindow = ArrivalWindow.MORNING_EARLY,
            patientName = "Sanganbasava Patil",
            mobileNumber = "9845112233",
            phoneOwner = PhoneOwner.PATIENT_OWN,
            villagePlace = "Vijayapura",
            bookingType = BookingType.ONLINE_PATIENT,
            payTokenNowViaUpi = false
        )
        assertTrue(hiddenAttempt.isFailure)
        assertEquals(
            BookingValidator.ValidationIssue.SCHEDULE_VISIBILITY_OFF.name,
            hiddenAttempt.exceptionOrNull()?.message
        )

        repo.setScheduleVisibility(
            doctorId = "doc_kulkarni_01",
            startDateIso = repo.activeDateIso.value,
            endDateIso = repo.activeDateIso.value,
            scheduleVisible = true,
            isHolidayOrLeave = true,
            locationStatus = DoctorLocationStatus.IN_TOWN,
            blockedReason = "Clinic holiday",
            staffName = "Dr. Kulkarni",
            staffRole = UserRole.DOCTOR
        )
        val leaveAttempt = repo.createBooking(
            hospitalId = "hosp_vijayapura_01",
            doctorId = "doc_kulkarni_01",
            dateIso = repo.activeDateIso.value,
            arrivalWindow = ArrivalWindow.MORNING_EARLY,
            patientName = "Sanganbasava Patil",
            mobileNumber = "9845112233",
            phoneOwner = PhoneOwner.PATIENT_OWN,
            villagePlace = "Vijayapura",
            bookingType = BookingType.ONLINE_PATIENT,
            payTokenNowViaUpi = false
        )
        assertTrue(leaveAttempt.isFailure)
        assertEquals(
            BookingValidator.ValidationIssue.DOCTOR_ON_LEAVE.name,
            leaveAttempt.exceptionOrNull()?.message
        )
    }

    @Test
    fun `submitting upi transaction ref keeps payment pending until staff verifies bank receipt`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        val target = repo.appointments.value.first { it.id == "apt_5" }
        assertEquals(PaymentState.PENDING, target.paymentState)

        repo.submitUpiTransactionRef(
            appointmentId = target.id,
            transactionRef = "UTR419900881234",
            staffName = "Kavita Desai"
        )
        val afterRef = repo.appointments.value.first { it.id == target.id }
        assertEquals(PaymentMode.UPI, afterRef.paymentMode)
        assertEquals("UTR419900881234", afterRef.transactionRef)
        assertEquals(PaymentState.PENDING, afterRef.paymentState)
        assertEquals("", afterRef.verifiedByStaff)

        repo.updatePayment(
            appointmentId = target.id,
            mode = PaymentMode.UPI,
            state = PaymentState.VERIFIED,
            tokenPaid = 300,
            balanceDue = 0,
            notes = "Verified in clinic SBI UPI app",
            verifiedByStaff = "Kavita Desai",
            transactionRef = "UTR419900881234"
        )
        val afterVerify = repo.appointments.value.first { it.id == target.id }
        assertEquals(PaymentState.VERIFIED, afterVerify.paymentState)
        assertEquals("Kavita Desai", afterVerify.verifiedByStaff)
        assertTrue(afterVerify.verifiedAtDisplay.isNotBlank())
    }

    @Test
    fun `doctor can grant and revoke receptionist full clinic authority cleanly`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        val receptionist = repo.staffMembers.value.first { it.role == UserRole.RECEPTIONIST }
        repo.toggleStaffPermission(receptionist.id, true, true, true)
        val granted = repo.staffMembers.value.first { it.id == receptionist.id }
        assertTrue(granted.canUpdateDoctorStatus)
        assertTrue(granted.canVerifyUpi)
        assertTrue(granted.canCloseRegister)

        repo.toggleStaffPermission(receptionist.id, false, false, false)
        val revoked = repo.staffMembers.value.first { it.id == receptionist.id }
        assertFalse(revoked.canUpdateDoctorStatus)
        assertFalse(revoked.canVerifyUpi)
        assertFalse(revoked.canCloseRegister)
    }

    @Test
    fun `three-step patient booking validates form and generates exact upi payment uri`() {
        val blankIssues = BookingValidator.validatePatientForm("", "9845", "")
        assertTrue(blankIssues.contains(BookingValidator.ValidationIssue.NAME_REQUIRED))
        assertTrue(blankIssues.contains(BookingValidator.ValidationIssue.MOBILE_INVALID))
        assertTrue(blankIssues.contains(BookingValidator.ValidationIssue.VILLAGE_REQUIRED))

        val validIssues = BookingValidator.validatePatientForm("Basavaraj Patil", "9845012345", "Indi")
        assertTrue(validIssues.isEmpty())

        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        val hospital = repo.hospitals.value.first()
        val uri = BookingValidator.buildUpiPaymentUri(hospital, hospital.defaultTokenAdvance, "DA-011201-010")
        assertTrue(uri.startsWith("upi://pay?"))
        assertTrue(uri.contains("pa=${hospital.upiId}"))
        assertTrue(uri.contains("am=${hospital.defaultTokenAdvance}"))
        assertTrue(uri.contains("cu=INR"))
    }

    @Test
    fun `consultation timer starts only on startConsultation and blocks simultaneous active consultations`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        // New booking starts with timer unstarted (0L)
        val created = repo.createBooking(
            hospitalId = "hosp_vijayapura_01",
            doctorId = "doc_kulkarni_01",
            dateIso = repo.activeDateIso.value,
            arrivalWindow = ArrivalWindow.MORNING_LATE,
            patientName = "Timer Verify Patient",
            mobileNumber = "9845990011",
            phoneOwner = PhoneOwner.PATIENT_OWN,
            villagePlace = "Sindagi",
            bookingType = BookingType.ONLINE_PATIENT,
            payTokenNowViaUpi = false
        ).getOrThrow()
        assertEquals(0L, created.consultStartedAtMs)
        assertEquals(0L, created.consultEndedAtMs)
        assertEquals(0, created.actualConsultDurationSeconds)

        // Seeded apt_3 is currently IN_CONSULTATION; starting another must fail
        val secondAttempt = repo.startConsultation(created.id)
        assertTrue(secondAttempt.isFailure)
        assertEquals("ACTIVE_CONSULTATION_EXISTS", secondAttempt.exceptionOrNull()?.message)

        // Complete active consultation apt_3 first, then start apt_4
        val activeBefore = repo.appointments.value.first { it.status == QueueStatus.IN_CONSULTATION }
        assertTrue(repo.completeConsultation(activeBefore.id).isSuccess)
        val completed = repo.appointments.value.first { it.id == activeBefore.id }
        assertEquals(QueueStatus.COMPLETED, completed.status)
        assertTrue(completed.consultEndedAtMs >= completed.consultStartedAtMs)
        assertTrue(completed.actualConsultDurationSeconds >= 0)

        val nextWaiting = repo.appointments.value.first { it.status == QueueStatus.WAITING }
        assertTrue(repo.startConsultation(nextWaiting.id).isSuccess)
        val started = repo.appointments.value.first { it.id == nextWaiting.id }
        assertEquals(QueueStatus.IN_CONSULTATION, started.status)
        assertTrue(started.consultStartedAtMs > 0L)
    }

    @Test
    fun `next three waiting patients receive exact kannada alert once per turn and re-evaluate on absent`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        val activeConsult = repo.appointments.value.first { it.status == QueueStatus.IN_CONSULTATION }
        assertTrue(repo.completeConsultation(activeConsult.id).isSuccess)
        assertTrue(
            repo.createBooking(
                hospitalId = "hosp_vijayapura_01",
                doctorId = "doc_kulkarni_01",
                dateIso = repo.activeDateIso.value,
                arrivalWindow = ArrivalWindow.MORNING_LATE,
                patientName = "Reserve Waiting Patient",
                mobileNumber = "9845009988",
                phoneOwner = PhoneOwner.PATIENT_OWN,
                villagePlace = "Indi",
                bookingType = BookingType.ONLINE_PATIENT,
                payTokenNowViaUpi = false
            ).isSuccess
        )

        val waitingOrdered = QueueCalculator.selectNextEligibleForAlert(repo.appointments.value, 10)
        assertTrue(waitingOrdered.size >= 5)
        val firstToStart = waitingOrdered[0]
        val expectedNext3 = waitingOrdered.drop(1).take(3)
        val fourthReserve = waitingOrdered[4]

        assertTrue(repo.startConsultation(firstToStart.id).isSuccess)
        val afterStart = repo.appointments.value
        expectedNext3.forEach { target ->
            val updated = afterStart.first { it.id == target.id }
            assertEquals(AlertDeliveryStatus.SENT, updated.alertStatus)
        }
        val reserveBefore = afterStart.first { it.id == fourthReserve.id }
        assertNotEquals(AlertDeliveryStatus.SENT, reserveBefore.alertStatus)

        // Exact Kannada text must appear in alert logs
        val logsCountBefore = repo.queueAlertLogs.value.size
        assertTrue(repo.queueAlertLogs.value.any {
            it.messageText == QueueCalculator.KANNADA_QUEUE_ALERT_MESSAGE &&
                it.appointmentId == expectedNext3.first().id
        })

        // Marking an alerted patient ABSENT shifts the 3rd alerted slot to reserve patient
        repo.markAbsent(expectedNext3.last().id)
        val reserveAfter = repo.appointments.value.first { it.id == fourthReserve.id }
        assertEquals(AlertDeliveryStatus.SENT, reserveAfter.alertStatus)
        assertTrue(repo.queueAlertLogs.value.size == logsCountBefore + 1)
    }

    @Test
    fun `staff can update patient queue number and hospital-issued appointment timing cleanly`() {
        val repo = DemoClinicRepository(initialDateIso = "2026-12-07")
        val waiting = QueueCalculator.selectNextEligibleForAlert(repo.appointments.value, 5)
        assertTrue(waiting.size >= 2)
        val first = waiting[0]
        val second = waiting[1]
        val origFirstQ = first.queueNumber
        val origSecondQ = second.queueNumber

        val res = repo.updateAppointmentQueueAndTiming(
            appointmentId = second.id,
            newQueueNumber = origFirstQ,
            newIssuedTiming = "11:15 AM - Hospital Priority Slot",
            staffName = "Kavita Desai",
            staffRole = UserRole.RECEPTIONIST
        )
        assertTrue(res.isSuccess)
        val updatedSecond = repo.appointments.value.first { it.id == second.id }
        val updatedFirst = repo.appointments.value.first { it.id == first.id }
        assertEquals(origFirstQ, updatedSecond.queueNumber)
        assertEquals(origSecondQ, updatedFirst.queueNumber)
        assertEquals("11:15 AM - Hospital Priority Slot", updatedSecond.issuedTimingDisplay)
    }

    @Test
    fun `all three languages use DOCTOR APPOINTMENTS branding and exact kannada alert message`() {
        AppLanguage.entries.forEach { lang ->
            val s = StringsRepository.get(lang)
            assertEquals("DOCTOR APPOINTMENT", s.appTitle)
            assertTrue(s.kannadaAlertMessageDisplay.contains("ನಿಮ್ಮ ಸರದಿ ಬರಲಿದೆ, ಸಿದ್ಧರಾಗಿ ಇರಿ. ದಯವಿಟ್ಟು ವೈದ್ಯರ ಕೊಠಡಿಯ ಹತ್ತಿರ ಕಾಯಿರಿ."))
            assertTrue(s.hospitalIssuedTimingLabel.isNotBlank())
            assertTrue(s.errActiveConsultExists.isNotBlank())
        }
    }
}

