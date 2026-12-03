package com.example.ui.reception

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.model.Appointment
import com.example.domain.model.PaymentState
import com.example.i18n.AppStrings
import com.example.ui.MainViewModel
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.WarningBanner
import com.example.ui.patient.QrScannerScreen
import com.example.ui.theme.DeepTeal

@Composable
fun ReceptionQrArrivalScreen(
    strings: AppStrings,
    pilotHospitalQrPayload: String,
    onResolveQr: (String, (MainViewModel.QrResolutionResult, String?) -> Unit) -> Unit,
    onConfirmArrival: (String, (Result<String>) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    var appointment by remember { mutableStateOf<Appointment?>(null) }
    var confirming by remember { mutableStateOf(false) }
    var resultMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val current = appointment
    if (current == null) {
        QrScannerScreen(
            strings = strings,
            pilotHospitalQrPayload = pilotHospitalQrPayload,
            onResolveQr = onResolveQr,
            onHospitalMatched = {
                errorMessage = "This is a clinic QR. Please scan the patient's appointment QR."
            },
            onBookingMatched = {
                appointment = it
                errorMessage = null
                resultMessage = null
            },
            onBack = onBack
        )
    } else {
        val paymentVerified = current.paymentState == PaymentState.VERIFIED ||
            current.paymentState == PaymentState.COLLECTED
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Verify patient appointment", style = MaterialTheme.typography.titleLarge, color = DeepTeal, fontWeight = FontWeight.Bold)
            ClinicSurfaceCard {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(current.patientName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Booking: ${current.bookingRef}")
                    Text("Mobile: ${current.mobileNumber}")
                    Text("Place: ${current.villagePlace}")
                    Text("Date: ${current.dateIso}")
                    Text("Queue number: Q-${current.queueNumber}", color = DeepTeal, fontWeight = FontWeight.Bold)
                    Text("Consultation fee: ₹${current.feeTotal}")
                    Text("Paid/collected: ₹${current.tokenPaid}")
                    Text("Balance due: ₹${current.balanceDue}")
                    Text("Payment status: ${current.paymentState}")
                }
            }
            if (!paymentVerified) {
                WarningBanner(
                    message = "Payment is not verified in the clinic system. Check the clinic's UPI/bank account or collect payment, then mark it verified before confirming arrival.",
                    isError = true
                )
            } else {
                WarningBanner(
                    message = "Payment is marked verified. Confirm that the amount is actually received in the clinic account before confirming arrival.",
                    isError = false
                )
            }
            resultMessage?.let { WarningBanner(message = it, isError = false) }
            errorMessage?.let { WarningBanner(message = it, isError = true) }
            Button(
                onClick = {
                    confirming = true
                    errorMessage = null
                    onConfirmArrival(current.qrVerificationToken.ifBlank { current.bookingRef }) { result ->
                        confirming = false
                        result.fold(
                            onSuccess = { resultMessage = it },
                            onFailure = { errorMessage = it.message ?: "Could not confirm arrival." }
                        )
                    }
                },
                enabled = paymentVerified && !confirming && resultMessage == null,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(if (confirming) "Confirming…" else "Confirm Arrival")
            }
            OutlinedButton(
                onClick = {
                    appointment = null
                    resultMessage = null
                    errorMessage = null
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Scan another appointment")
            }
            OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) {
                Text("Back to receptionist dashboard")
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                "The QR identifies the appointment; it is not independent proof that money reached the bank. Arrival confirmation does not create another queue entry.",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
