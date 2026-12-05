package com.example.data

import com.example.domain.model.ArrivalWindow
import com.example.domain.model.BookingType
import com.example.domain.model.ChamberStatus
import com.example.domain.model.CloudUsageMetrics
import com.example.domain.model.Hospital
import com.example.domain.model.DoctorLocationStatus
import com.example.domain.model.PhoneOwner
import com.example.domain.model.StaffSession
import com.example.domain.model.UserRole
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ClinicRegistrationResult(val session: StaffSession, val hospital: Hospital)

data class ClinicLicenseStatus(
    val status: String,
    val startsAt: String?,
    val expiresAt: String?,
    val serverTime: String,
    val daysRemaining: Int
) {
    val isActive: Boolean get() = status == "PAID" || (status == "TRIAL" && daysRemaining > 0)
}

data class DriveConnectInfo(
    val configured: Boolean,
    val authUrl: String?,
    val awaitingCredentials: List<String>
)

class CloudflareApiClient(
    private val baseUrl: String
) {
    private val normalizedBaseUrl = baseUrl.trim().trimEnd('/')

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    val isConfigured: Boolean
        get() = normalizedBaseUrl.startsWith("https://") ||
            normalizedBaseUrl.startsWith("http://10.0.2.2") ||
            normalizedBaseUrl.startsWith("http://localhost")

    suspend fun checkBootstrapStatus(hospitalId: String): Result<Boolean> = getJson(
        "/api/auth/bootstrap-status?hospitalId=${enc(hospitalId)}"
    ).map { it.optBoolean("adminClaimRequired", false) }

    suspend fun bootstrapAdmin(
        hospitalId: String,
        username: String,
        fullName: String,
        password: String,
        setupSecret: String
    ): Result<StaffSession> {
        val body = JSONObject().apply {
            put("hospitalId", hospitalId)
            put("username", username)
            put("fullName", fullName)
            put("password", password)
        }
        return postJson("/api/auth/bootstrap-admin", body, setupSecret = setupSecret).map { parseSession(it) }
    }

    suspend fun registerClinic(
        code: String,
        clinicName: String,
        branchPlace: String,
        contactNumber: String,
        username: String,
        fullName: String,
        password: String
    ): Result<ClinicRegistrationResult> {
        val body = JSONObject().apply {
            put("code", code.trim().uppercase())
            put("clinicName", clinicName.trim())
            put("branchPlace", branchPlace.trim())
            put("contactNumber", contactNumber.trim())
            put("username", username.trim().lowercase())
            put("fullName", fullName.trim())
            put("password", password)
        }
        return postJson("/api/auth/register-clinic", body).map { json ->
            val session = parseSession(json)
            val clinic = json.getJSONObject("clinic")
            val hospital = Hospital(
                id = clinic.getString("id"),
                name = clinic.getString("name"),
                branchPlace = clinic.optString("branchPlace", ""),
                address = clinic.optString("branchPlace", ""),
                contactNumber = clinic.optString("contactNumber", ""),
                bookingLink = "",
                qrPayload = "",
                upiId = "",
                upiRecipientName = "",
                consultationFee = 0,
                defaultTokenAdvance = 0,
                activeSessionName = "Not configured"
            )
            ClinicRegistrationResult(session, hospital)
        }
    }

    /**
     * Reads the server-authoritative licence state for the signed-in clinic.
     * The app must never calculate or extend a trial using the device clock.
     */
    suspend fun fetchLicenseStatus(token: String): Result<ClinicLicenseStatus> =
        getJson("/api/license/status", token).map { json ->
            val license = json.optJSONObject("license") ?: json
            ClinicLicenseStatus(
                status = license.optString("status", "UNKNOWN"),
                startsAt = license.optString("trialStartedAt").takeIf { it.isNotBlank() && it != "null" },
                expiresAt = license.optString("expiresAt").takeIf { it.isNotBlank() && it != "null" },
                serverTime = license.optString("serverTime", ""),
                daysRemaining = license.optInt("daysRemaining", 0)
            )
        }

    suspend fun login(
        hospitalId: String,
        username: String,
        password: String
    ): Result<StaffSession> {
        val body = JSONObject().apply {
            put("hospitalId", hospitalId)
            put("username", username)
            put("password", password)
        }
        return postJson("/api/auth/login", body).map { parseSession(it) }
    }

    suspend fun logout(token: String): Result<Unit> =
        postJson("/api/auth/logout", JSONObject(), token).map { Unit }

    suspend fun requestPasswordReset(token: String, username: String): Result<String> =
        postJson("/api/auth/request-reset", JSONObject().apply { put("username", username) }, token)
            .map { it.getString("resetCode") }

    suspend fun confirmPasswordReset(
        hospitalId: String,
        username: String,
        resetCode: String,
        newPassword: String
    ): Result<Unit> {
        val body = JSONObject().apply {
            put("hospitalId", hospitalId)
            put("username", username)
            put("resetCode", resetCode)
            put("newPassword", newPassword)
        }
        return postJson("/api/auth/confirm-reset", body).map { Unit }
    }

    suspend fun fetchPublicHospitals(dateIso: String): Result<JSONObject> =
        getJson("/api/public/hospitals?date=${enc(dateIso)}")

    suspend fun createBooking(
        token: String?,
        isStaffCall: Boolean,
        hospitalId: String,
        doctorId: String,
        operatingDate: String,
        arrivalWindow: ArrivalWindow,
        patientName: String,
        mobileNumber: String,
        phoneOwner: PhoneOwner,
        villagePlace: String,
        bookingType: BookingType,
        payTokenNowViaUpi: Boolean,
        bookingPaymentRupees: Int = 0,
        idempotencyKey: String,
        notes: String,
        staffOverride: Boolean
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("hospitalId", hospitalId)
            put("doctorId", doctorId)
            put("operatingDate", operatingDate)
            put("arrivalWindow", arrivalWindow.name)
            put("patientName", patientName)
            put("mobileNumber", mobileNumber)
            put("phoneOwner", phoneOwner.name)
            put("villagePlace", villagePlace)
            put("bookingType", bookingType.name)
            put("payTokenNowViaUpi", payTokenNowViaUpi)
            put("bookingPaymentRupees", bookingPaymentRupees)
            put("idempotencyKey", idempotencyKey)
            put("notes", notes)
            put("staffOverride", staffOverride)
        }
        val path = if (isStaffCall) "/api/staff/bookings" else "/api/public/bookings"
        return postJson(path, body, token)
    }

    suspend fun fetchStaffDashboard(token: String, dateIso: String): Result<JSONObject> =
        getJson("/api/staff/dashboard?date=${enc(dateIso)}", token)

    suspend fun verifyStaffQr(token: String, qrToken: String): Result<JSONObject> =
        getJson("/api/staff/qr/verify?token=${enc(qrToken)}", token)

    suspend fun checkInStaffQr(token: String, qrToken: String): Result<JSONObject> =
        postJson("/api/staff/qr/check-in", JSONObject().put("token", qrToken), token)

    suspend fun performQueueAction(token: String, appointmentId: String, action: String): Result<JSONObject> =
        postJson("/api/staff/queue/${enc(appointmentId)}/status", JSONObject().apply { put("action", action) }, token)

    suspend fun updateQueueTiming(
        token: String,
        appointmentId: String,
        queueNumber: Int?,
        issuedTimingLabel: String
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            if (queueNumber != null) put("queueNumber", queueNumber)
            put("issuedTimingLabel", issuedTimingLabel)
        }
        return postJson("/api/staff/queue/${enc(appointmentId)}/timing", body, token)
    }

    suspend fun ackPublicAlert(
        hospitalId: String,
        bookingRef: String,
        turnKey: String
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("hospitalId", hospitalId)
            put("bookingRef", bookingRef)
            put("turnKey", turnKey)
        }
        return postJson("/api/public/alerts/ack", body)
    }

    suspend fun updateDoctorStatus(
        token: String,
        doctorId: String,
        operatingDate: String,
        locationStatus: DoctorLocationStatus? = null,
        chamberStatus: ChamberStatus? = null,
        breakActive: Boolean? = null,
        breakMinutes: Int? = null,
        delayMinutes: Int? = null,
        scheduleVisible: Boolean? = null
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("doctorId", doctorId)
            put("operatingDate", operatingDate)
            locationStatus?.let { put("locationStatus", it.name) }
            chamberStatus?.let { put("chamberStatus", it.name) }
            breakActive?.let { put("breakActive", it) }
            breakMinutes?.let { put("breakMinutes", it) }
            delayMinutes?.let { put("delayMinutes", it) }
            scheduleVisible?.let { put("scheduleVisible", it) }
        }
        return postJson("/api/staff/doctor/status", body, token)
    }

    suspend fun setScheduleVisibilityRange(
        token: String,
        doctorId: String,
        startDate: String,
        endDate: String,
        scheduleVisible: Boolean,
        isHolidayOrLeave: Boolean,
        locationStatus: DoctorLocationStatus,
        blockedReason: String
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("doctorId", doctorId)
            put("startDate", startDate)
            put("endDate", endDate)
            put("scheduleVisible", scheduleVisible)
            put("isHolidayOrLeave", isHolidayOrLeave)
            put("locationStatus", locationStatus.name)
            put("blockedReason", blockedReason)
        }
        return postJson("/api/staff/doctor/availability", body, token)
    }

    suspend fun updatePayment(
        token: String,
        appointmentId: String,
        action: String,
        transactionRef: String = "",
        note: String = ""
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("action", action)
            put("transactionRef", transactionRef)
            put("note", note)
        }
        return postJson("/api/staff/payments/${enc(appointmentId)}", body, token)
    }

    suspend fun closeDailyRegister(
        token: String,
        doctorId: String,
        operatingDate: String,
        idempotencyKey: String,
        closingTimeDisplay: String,
        localPdfFilename: String,
        pdfBase64: String?
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("doctorId", doctorId)
            put("operatingDate", operatingDate)
            put("idempotencyKey", idempotencyKey)
            put("closingTimeDisplay", closingTimeDisplay)
            put("localPdfFilename", localPdfFilename)
            if (pdfBase64 != null) put("pdfBase64", pdfBase64)
            put("confirmStartFresh", true)
        }
        return postJson("/api/staff/register/close", body, token)
    }

    suspend fun createStaffAccount(
        token: String,
        username: String,
        fullName: String,
        role: UserRole,
        password: String,
        canUpdateDoctorStatus: Boolean,
        canVerifyUpi: Boolean,
        canCloseRegister: Boolean
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("username", username)
            put("fullName", fullName)
            put("role", role.name)
            put("password", password)
            put("canUpdateDoctorStatus", canUpdateDoctorStatus)
            put("canVerifyUpi", canVerifyUpi)
            put("canCloseRegister", canCloseRegister)
        }
        return postJson("/api/admin/staff", body, token)
    }

    suspend fun getDriveConnectInfo(token: String): Result<DriveConnectInfo> =
        getJson("/api/admin/drive/connect-url", token).map { json ->
            val awaiting = mutableListOf<String>()
            val arr = json.optJSONArray("awaitingCredentials")
            if (arr != null) {
                for (i in 0 until arr.length()) awaiting += arr.getString(i)
            }
            DriveConnectInfo(
                configured = json.optBoolean("configured", false),
                authUrl = if (json.isNull("authUrl")) null else json.optString("authUrl"),
                awaitingCredentials = awaiting
            )
        }

    suspend fun retryDriveUpload(token: String, registerId: String, pdfBase64: String): Result<JSONObject> =
        postJson(
            "/api/admin/drive/upload-register",
            JSONObject().apply {
                put("registerId", registerId)
                put("pdfBase64", pdfBase64)
            },
            token
        )

    suspend fun disconnectDrive(token: String): Result<Unit> =
        postJson("/api/admin/drive/disconnect", JSONObject(), token).map { Unit }

    suspend fun fetchUsageMetrics(token: String): Result<CloudUsageMetrics> =
        getJson("/api/admin/usage", token).map { json ->
            CloudUsageMetrics(
                appointmentsCount = json.optInt("appointmentsCount", 0),
                activeQueueCount = json.optInt("activeQueueCount", 0),
                auditLogsCount = json.optInt("auditLogsCount", 0),
                savedRegistersCount = json.optInt("savedRegistersCount", 0),
                softThreshold = json.optInt("softThreshold", 400_000),
                approachingThreshold = json.optBoolean("approachingThreshold", false)
            )
        }

    suspend fun lookupPublicQueue(hospitalId: String, query: String, dateIso: String): Result<JSONObject> =
        getJson("/api/public/queue/lookup?hospitalId=${enc(hospitalId)}&query=${enc(query)}&date=${enc(dateIso)}")

    suspend fun updateStaffPermissions(
        token: String,
        staffUserId: String,
        canUpdateDoctorStatus: Boolean,
        canVerifyUpi: Boolean,
        canCloseRegister: Boolean
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("staffUserId", staffUserId)
            put("canUpdateDoctorStatus", canUpdateDoctorStatus)
            put("canVerifyUpi", canVerifyUpi)
            put("canCloseRegister", canCloseRegister)
        }
        return postJson("/api/admin/staff/permissions", body, token)
    }

    suspend fun updateHospitalSettings(
        token: String,
        name: String,
        branchPlace: String,
        address: String,
        contactNumber: String,
        upiId: String,
        upiRecipientName: String,
        upiQrPayload: String,
        consultationFeeRupees: Int,
        defaultTokenAdvanceRupees: Int,
        minimumBookingPaymentRupees: Int,
        retentionPolicyDays: Int
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("name", name)
            put("branchPlace", branchPlace)
            put("address", address)
            put("contactNumber", contactNumber)
            put("upiId", upiId)
            put("upiRecipientName", upiRecipientName)
            put("upiQrPayload", upiQrPayload)
            put("consultationFeeRupees", consultationFeeRupees)
            put("defaultTokenAdvanceRupees", defaultTokenAdvanceRupees)
            put("minimumBookingPaymentRupees", minimumBookingPaymentRupees)
            put("retentionPolicyDays", retentionPolicyDays)
        }
        return executeRequest("PUT", "/api/admin/hospital", body.toString(), token)
    }

    suspend fun updateDoctorProfile(
        token: String,
        doctorId: String,
        name: String,
        speciality: String,
        publishContactToPatients: Boolean,
        avgConsultMinutes: Int
    ): Result<JSONObject> {
        val body = JSONObject().apply {
            put("doctorId", doctorId)
            put("name", name)
            put("speciality", speciality)
            put("publishContactToPatients", publishContactToPatients)
            put("avgConsultMinutes", avgConsultMinutes)
        }
        return executeRequest("PUT", "/api/admin/doctor", body.toString(), token)
    }

    private suspend fun getJson(path: String, token: String? = null): Result<JSONObject> =
        executeRequest("GET", path, null, token)

    private suspend fun postJson(path: String, body: JSONObject, token: String? = null, setupSecret: String? = null): Result<JSONObject> =
        executeRequest("POST", path, body.toString(), token, setupSecret)

    private suspend fun executeRequest(
        method: String,
        path: String,
        jsonBody: String?,
        token: String?,
        setupSecret: String? = null
    ): Result<JSONObject> = withContext(Dispatchers.IO) {
        if (!isConfigured) {
            return@withContext Result.failure(IllegalStateException("BACKEND_URL_NOT_CONFIGURED"))
        }
        try {
            val builder = Request.Builder().url("$normalizedBaseUrl$path")
            if (!token.isNullOrBlank()) {
                builder.addHeader("Authorization", "Bearer $token")
            }
            if (!setupSecret.isNullOrBlank()) {
                builder.addHeader("X-Bootstrap-Secret", setupSecret)
            }
            if (method == "POST" || method == "PUT") {
                val reqBody = (jsonBody ?: "{}").toRequestBody("application/json; charset=utf-8".toMediaType())
                builder.method(method, reqBody)
            } else {
                builder.get()
            }
            client.newCall(builder.build()).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                val parsed = if (raw.isNotBlank()) JSONObject(raw) else JSONObject()
                if (response.isSuccessful) {
                    Result.success(parsed)
                } else {
                    val errMsg = parsed.optString("error", "HTTP ${response.code}")
                    Result.failure(IllegalStateException(errMsg))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseSession(json: JSONObject): StaffSession {
        val staff = json.getJSONObject("staff")
        val perms = staff.optJSONObject("permissions") ?: JSONObject()
        val role = UserRole.valueOf(staff.getString("role"))
        val isAdmin = role == UserRole.ADMIN
        return StaffSession(
            token = json.getString("token"),
            staffId = staff.getString("id"),
            hospitalId = staff.getString("hospitalId"),
            username = staff.getString("username"),
            fullName = staff.getString("fullName"),
            role = role,
            expiresAtMs = System.currentTimeMillis() + 12 * 60 * 60 * 1000L,
            canUpdateDoctorStatus = perms.optBoolean("canUpdateDoctorStatus", isAdmin || role == UserRole.DOCTOR),
            canVerifyUpi = perms.optBoolean("canVerifyUpi", isAdmin),
            canCloseRegister = perms.optBoolean("canCloseRegister", isAdmin),
            canManageStaff = perms.optBoolean("canManageStaff", isAdmin),
            canManageDrive = perms.optBoolean("canManageDrive", isAdmin)
        )
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")
}
