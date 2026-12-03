package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.ClinicServerAddress
import com.example.data.ClinicServerPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun ClinicServerSetupScreen(
    onConnected: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var address by remember {
        mutableStateOf(BuildConfig.DOCTOR_VISIT_API_BASE_URL.trim().trimEnd('/'))
    }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    Surface(color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text("DOCTOR APPOINTMENT", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(12.dp))
            Text(
                "Connect this phone to your hospital's private server. " +
                    "The doctor and receptionist devices for the same hospital must use the same address."
            )
            Spacer(Modifier.height(20.dp))
            OutlinedTextField(
                value = address,
                onValueChange = { address = it; message = null },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Hospital server address") },
                placeholder = { Text("https://your-clinic.workers.dev") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Use the HTTPS Worker address supplied by the hospital administrator. " +
                    "Each hospital must use its own Cloudflare Worker and database.",
                style = MaterialTheme.typography.bodySmall
            )
            if (message != null) {
                Spacer(Modifier.height(12.dp))
                Text(message!!, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    val normalized = ClinicServerAddress.normalize(address)
                    if (normalized.isFailure) {
                        message = normalized.exceptionOrNull()?.message ?: "Invalid server address."
                        return@Button
                    }
                    busy = true
                    message = null
                    scope.launch {
                        val result = withContext(Dispatchers.IO) {
                            runCatching {
                                val connection = (URL("${normalized.getOrThrow()}/api/health")
                                    .openConnection() as HttpURLConnection).apply {
                                    requestMethod = "GET"
                                    connectTimeout = 10000
                                    readTimeout = 10000
                                }
                                try {
                                    check(connection.responseCode in 200..299) {
                                        "The hospital server did not respond successfully."
                                    }
                                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                                    val health = JSONObject(body)
                                    check(health.optBoolean("ok", false)) {
                                        "This address is not a DOCTOR APPOINTMENT server."
                                    }
                                    check(health.optBoolean("singleHospitalMode", false)) {
                                        "This server is shared or not configured for one hospital. Each hospital must use its own dedicated Worker and database."
                                    }
                                    check(health.optBoolean("securityConfigurationReady", false)) {
                                        "The hospital server security setup is incomplete. Ask its administrator to finish setup."
                                    }
                                    check(health.optBoolean("bootstrapSetupReady", false)) {
                                        "The hospital server invitation setup is incomplete. Ask its administrator to finish setup."
                                    }
                                    val directoryConnection = (URL("${normalized.getOrThrow()}/api/public/hospitals")
                                        .openConnection() as HttpURLConnection).apply {
                                        requestMethod = "GET"
                                        connectTimeout = 10000
                                        readTimeout = 10000
                                    }
                                    try {
                                        check(directoryConnection.responseCode in 200..299) {
                                            "The hospital database is not ready. Ask its administrator to apply the database setup."
                                        }
                                        val directoryBody = directoryConnection.inputStream.bufferedReader().use { it.readText() }
                                        check(JSONObject(directoryBody).optJSONArray("hospitals") != null) {
                                            "The hospital database setup is incomplete."
                                        }
                                    } finally {
                                        directoryConnection.disconnect()
                                    }
                                    normalized.getOrThrow()
                                } finally {
                                    connection.disconnect()
                                }
                            }
                        }
                        busy = false
                        result.onSuccess { url ->
                            ClinicServerPreferences.save(context, url)
                            onConnected()
                        }.onFailure {
                            message = it.message ?: "Could not connect. Check the address and internet connection."
                        }
                    }
                },
                enabled = !busy && address.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (busy) CircularProgressIndicator()
                else Text("Verify and connect")
            }
        }
    }
}
