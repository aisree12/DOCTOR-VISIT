package com.example.data

import android.content.Context
import com.example.domain.model.AlertDeliveryStatus
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.PendingBookingDraft
import com.example.domain.model.PendingDriveUpload
import com.example.domain.model.PhoneOwner
import com.example.domain.model.QueueAlertLog
import com.example.domain.model.UserRole
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class LocalStaffCredential(
    val id: String,
    val hospitalId: String,
    val username: String,
    val fullName: String,
    val role: UserRole,
    val passwordHashHex: String,
    val saltHex: String,
    val resetCodeHashHex: String = "",
    val resetExpiresMs: Long = 0L,
    val canUpdateDoctorStatus: Boolean,
    val canVerifyUpi: Boolean,
    val canCloseRegister: Boolean
)

class OfflineDraftStore(
    private val context: Context,
    partitionKey: String = "legacy"
) {

    private val storageDirectory: File = if (partitionKey == "legacy") {
        context.filesDir
    } else {
        File(context.filesDir, "clinic_servers/$partitionKey").apply { mkdirs() }
    }

    private val draftsFile: File get() = File(storageDirectory, "pending_booking_drafts.json")
    private val driveQueueFile: File get() = File(storageDirectory, "pending_drive_uploads.json")
    private val localStaffFile: File get() = File(storageDirectory, "local_staff_credentials.json")
    private val alertLogsFile: File get() = File(storageDirectory, "queue_alert_logs.json")
    private val dispatchedAlertKeysFile: File get() = File(storageDirectory, "dispatched_alert_keys.json")

    fun loadPendingDrafts(): List<PendingBookingDraft> {
        if (!draftsFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(draftsFile.readText())
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                PendingBookingDraft(
                    id = obj.getString("id"),
                    hospitalId = obj.getString("hospitalId"),
                    doctorId = obj.getString("doctorId"),
                    dateIso = obj.getString("dateIso"),
                    arrivalWindow = ArrivalWindow.valueOf(obj.getString("arrivalWindow")),
                    patientName = obj.getString("patientName"),
                    mobileNumber = obj.getString("mobileNumber"),
                    phoneOwner = PhoneOwner.valueOf(obj.getString("phoneOwner")),
                    villagePlace = obj.getString("villagePlace"),
                    payTokenNowViaUpi = obj.optBoolean("payTokenNowViaUpi", false),
                    idempotencyKey = obj.getString("idempotencyKey"),
                    createdAtDisplay = obj.optString("createdAtDisplay", ""),
                    lastError = obj.optString("lastError", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePendingDrafts(drafts: List<PendingBookingDraft>) {
        val arr = JSONArray()
        drafts.forEach { d ->
            arr.put(
                JSONObject().apply {
                    put("id", d.id)
                    put("hospitalId", d.hospitalId)
                    put("doctorId", d.doctorId)
                    put("dateIso", d.dateIso)
                    put("arrivalWindow", d.arrivalWindow.name)
                    put("patientName", d.patientName)
                    put("mobileNumber", d.mobileNumber)
                    put("phoneOwner", d.phoneOwner.name)
                    put("villagePlace", d.villagePlace)
                    put("payTokenNowViaUpi", d.payTokenNowViaUpi)
                    put("idempotencyKey", d.idempotencyKey)
                    put("createdAtDisplay", d.createdAtDisplay)
                    put("lastError", d.lastError)
                }
            )
        }
        draftsFile.writeText(arr.toString())
    }

    fun loadPendingDriveUploads(): List<PendingDriveUpload> {
        if (!driveQueueFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(driveQueueFile.readText())
            (0 until arr.length()).map { idx ->
                val obj = arr.getJSONObject(idx)
                PendingDriveUpload(
                    registerId = obj.getString("registerId"),
                    hospitalId = obj.getString("hospitalId"),
                    operatingDate = obj.getString("operatingDate"),
                    localFilePath = obj.getString("localFilePath"),
                    lastAttemptDisplay = obj.optString("lastAttemptDisplay", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun savePendingDriveUploads(items: List<PendingDriveUpload>) {
        val arr = JSONArray()
        items.forEach { u ->
            arr.put(
                JSONObject().apply {
                    put("registerId", u.registerId)
                    put("hospitalId", u.hospitalId)
                    put("operatingDate", u.operatingDate)
                    put("localFilePath", u.localFilePath)
                    put("lastAttemptDisplay", u.lastAttemptDisplay)
                }
            )
        }
        driveQueueFile.writeText(arr.toString())
    }

    fun loadLocalStaffCredentials(): List<LocalStaffCredential> {
        if (!localStaffFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(localStaffFile.readText())
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                LocalStaffCredential(
                    id = o.getString("id"),
                    hospitalId = o.getString("hospitalId"),
                    username = o.getString("username"),
                    fullName = o.getString("fullName"),
                    role = UserRole.valueOf(o.getString("role")),
                    passwordHashHex = o.getString("passwordHashHex"),
                    saltHex = o.getString("saltHex"),
                    resetCodeHashHex = o.optString("resetCodeHashHex", ""),
                    resetExpiresMs = o.optLong("resetExpiresMs", 0L),
                    canUpdateDoctorStatus = o.optBoolean("canUpdateDoctorStatus", false),
                    canVerifyUpi = o.optBoolean("canVerifyUpi", false),
                    canCloseRegister = o.optBoolean("canCloseRegister", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveLocalStaffCredentials(items: List<LocalStaffCredential>) {
        val arr = JSONArray()
        items.forEach { c ->
            arr.put(
                JSONObject().apply {
                    put("id", c.id)
                    put("hospitalId", c.hospitalId)
                    put("username", c.username)
                    put("fullName", c.fullName)
                    put("role", c.role.name)
                    put("passwordHashHex", c.passwordHashHex)
                    put("saltHex", c.saltHex)
                    put("resetCodeHashHex", c.resetCodeHashHex)
                    put("resetExpiresMs", c.resetExpiresMs)
                    put("canUpdateDoctorStatus", c.canUpdateDoctorStatus)
                    put("canVerifyUpi", c.canVerifyUpi)
                    put("canCloseRegister", c.canCloseRegister)
                }
            )
        }
        localStaffFile.writeText(arr.toString())
    }

    fun loadDispatchedAlertKeys(): Set<String> {
        if (!dispatchedAlertKeysFile.exists()) return emptySet()
        return try {
            val arr = JSONArray(dispatchedAlertKeysFile.readText())
            (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }.toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun saveDispatchedAlertKeys(keys: Set<String>) {
        val arr = JSONArray()
        keys.toList().takeLast(500).forEach { arr.put(it) }
        dispatchedAlertKeysFile.writeText(arr.toString())
    }

    fun loadQueueAlertLogs(): List<QueueAlertLog> {
        if (!alertLogsFile.exists()) return emptyList()
        return try {
            val arr = JSONArray(alertLogsFile.readText())
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                QueueAlertLog(
                    id = o.getString("id"),
                    appointmentId = o.getString("appointmentId"),
                    bookingRef = o.getString("bookingRef"),
                    queueNumber = o.optInt("queueNumber", 0),
                    patientName = o.optString("patientName", ""),
                    turnKey = o.optString("turnKey", ""),
                    messageText = o.optString("messageText", ""),
                    status = runCatching { AlertDeliveryStatus.valueOf(o.optString("status", "SENT")) }
                        .getOrDefault(AlertDeliveryStatus.SENT),
                    createdAtDisplay = o.optString("createdAtDisplay", ""),
                    syncedToCloud = o.optBoolean("syncedToCloud", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveQueueAlertLogs(items: List<QueueAlertLog>) {
        val arr = JSONArray()
        items.take(200).forEach { log ->
            arr.put(
                JSONObject().apply {
                    put("id", log.id)
                    put("appointmentId", log.appointmentId)
                    put("bookingRef", log.bookingRef)
                    put("queueNumber", log.queueNumber)
                    put("patientName", log.patientName)
                    put("turnKey", log.turnKey)
                    put("messageText", log.messageText)
                    put("status", log.status.name)
                    put("createdAtDisplay", log.createdAtDisplay)
                    put("syncedToCloud", log.syncedToCloud)
                }
            )
        }
        alertLogsFile.writeText(arr.toString())
    }

    companion object {
        fun hashPasswordPbkdf2(password: String, existingSaltHex: String? = null): Pair<String, String> {
            val saltBytes = if (existingSaltHex != null) {
                existingSaltHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
            } else {
                ByteArray(16).also { SecureRandom().nextBytes(it) }
            }
            val spec = PBEKeySpec(password.toCharArray(), saltBytes, 65536, 256)
            val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            val hashBytes = factory.generateSecret(spec).encoded
            return hashBytes.toHex() to saltBytes.toHex()
        }

        fun verifyPasswordPbkdf2(password: String, expectedHashHex: String, saltHex: String): Boolean {
            if (password.isBlank() || expectedHashHex.isBlank() || saltHex.isBlank()) return false
            val (computed, _) = hashPasswordPbkdf2(password, saltHex)
            if (computed.length != expectedHashHex.length) return false
            var diff = 0
            for (i in computed.indices) {
                diff = diff or (computed[i].code xor expectedHashHex[i].code)
            }
            return diff == 0
        }

        private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
    }
}
