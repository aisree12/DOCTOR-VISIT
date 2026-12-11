package com.example.ui.patient

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.logic.BookingValidator
import com.example.domain.logic.QueueCalculator
import com.example.domain.model.Appointment
import com.example.domain.model.Doctor
import com.example.domain.model.Hospital
import com.example.i18n.AppStrings
import com.example.pdf.DailyRegisterPdfGenerator
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.QrCodeCard
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedSage
import com.example.ui.theme.SageTint
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TealTint
import kotlinx.coroutines.delay

@Composable
fun BookingConfirmationScreen(
    strings: AppStrings,
    appointment: Appointment,
    hospital: Hospital,
    doctor: Doctor,
    onTrackLiveQueue: () -> Unit,
    onClaimPaymentCompleted: ((Result<Int>) -> Unit) -> Unit,
    onBackToHome: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    BackHandler(onBack = onBackToHome)

    var issuedQueueNumber by remember(appointment.id) { mutableIntStateOf(appointment.queueNumber) }
    var paymentWindowSeconds by remember(appointment.id) { mutableIntStateOf(180) }
    var claimBusy by remember { mutableStateOf(false) }
    var claimMessage by remember { mutableStateOf("") }
    LaunchedEffect(appointment.id, issuedQueueNumber) {
        while (paymentWindowSeconds > 0 && issuedQueueNumber <= 0) {
            delay(1000)
            paymentWindowSeconds -= 1
        }
    }
    val qrPayload = appointment.qrVerificationToken.ifBlank { appointment.bookingRef }
    val etaDisplay = "~${QueueCalculator.formatMinutesToClock(appointment.estimatedConsultMinutes)}"

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isCompactPhone = maxWidth < 400.dp
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        item {
            Column(
                modifier = Modifier.widthIn(max = 680.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    color = SageTint,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MutedSage.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = MutedSage,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = strings.bookingConfirmedTitle,
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepTeal
                            )
                            Text(
                                text = "${strings.bookingRefLabel}: ${appointment.bookingRef}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = DarkCharcoal,
                                modifier = Modifier.testTag("confirmed_booking_ref")
                            )
                        }
                    }
                }

                // Queue Highlight Card
                ClinicSurfaceCard(containerColor = TealTint) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            if (issuedQueueNumber > 0) {
                                Text(strings.queueNumberLabel, style = MaterialTheme.typography.labelMedium, color = SecondaryInk)
                                Text(
                                    text = "Q-$issuedQueueNumber",
                                    fontSize = 34.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepTeal,
                                    modifier = Modifier.testTag("confirmed_queue_number")
                                )
                            } else {
                                Text("Payment completion declaration pending", style = MaterialTheme.typography.labelMedium, color = SecondaryInk)
                                Text(
                                    text = "Your queue number will be given in 3min once payment over.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = DeepTeal,
                                    modifier = Modifier.testTag("booking_awaiting_payment")
                                )
                                Text(
                                    text = "Time remaining: ${paymentWindowSeconds / 60}:${(paymentWindowSeconds % 60).toString().padStart(2, '0')}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryInk
                                )
                                Button(
                                    enabled = !claimBusy && paymentWindowSeconds > 0,
                                    onClick = {
                                        claimBusy = true
                                        claimMessage = ""
                                        onClaimPaymentCompleted { result ->
                                            result.onSuccess {
                                                issuedQueueNumber = it
                                                claimMessage = "Queue number issued: Q-$it. Reception will verify payment in the clinic account."
                                            }.onFailure {
                                                claimMessage = it.message ?: "Unable to issue queue number. Please contact reception."
                                                claimBusy = false
                                            }
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                                ) { Text(if (claimBusy) "Issuing queue number…" else "Payment completed") }
                                if (claimMessage.isNotBlank()) {
                                    Text(claimMessage, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                }
                                if (paymentWindowSeconds == 0) {
                                    Text("The 3-minute window has ended. Please contact the receptionist.", style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(
                                text = strings.estimatedConsultTimeLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = SecondaryInk,
                                textAlign = TextAlign.End
                            )
                            Text(
                                text = etaDisplay,
                                style = MaterialTheme.typography.headlineSmall,
                                color = DeepTeal,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = strings.estimateDisclaimer,
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryInk
                    )
                }

                // Full Receipt Details
                ClinicSurfaceCard {
                    Text(hospital.name, style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                    Text(hospital.branchPlace, style = MaterialTheme.typography.bodySmall, color = SecondaryInk)
                    Text("${doctor.name} • ${doctor.speciality}", style = MaterialTheme.typography.bodyMedium, color = DarkCharcoal)
                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = SubtleDivider)
                    Spacer(modifier = Modifier.height(10.dp))

                    ReceiptRow(strings.patientFullNameLabel, appointment.patientName)
                    ReceiptRow(strings.mobileNumberLabel, appointment.mobileNumber)
                    ReceiptRow(strings.villagePlaceLabel, appointment.villagePlace)
                    val issuedTiming = appointment.issuedTimingDisplay
                        .ifBlank { appointment.sessionName.ifBlank { hospital.activeSessionName } }
                    ReceiptRow(strings.selectDateLabel, appointment.dateIso)
                    ReceiptRow(strings.hospitalIssuedTimingLabel, issuedTiming)
                    ReceiptRow(strings.consultationFeeLabel, "₹${appointment.feeTotal}")
                    ReceiptRow(
                        strings.paymentInfoLabel,
                        "${strings.paymentModeText(appointment.paymentMode)} (${strings.pdfColTokenPaid}: ₹${appointment.tokenPaid}, ${strings.pdfColBalanceDue}: ₹${appointment.balanceDue})"
                    )
                    ReceiptRow(strings.clinicContactTitle, hospital.contactNumber)
                }

                // Optional clinic payment details (UPI remains a direct clinic-to-patient transfer).
                if (hospital.upiId.isNotBlank() || hospital.upiQrPayload.isNotBlank()) {
                    ClinicSurfaceCard {
                        Text("Clinic UPI payment", style = MaterialTheme.typography.titleMedium, color = DeepTeal)
                        if (hospital.upiRecipientName.isNotBlank()) {
                            Text(hospital.upiRecipientName, style = MaterialTheme.typography.bodyMedium, color = DarkCharcoal)
                        }
                        if (hospital.upiId.isNotBlank()) {
                            Text("UPI ID: ${hospital.upiId}", style = MaterialTheme.typography.bodyMedium, color = DeepTeal, fontWeight = FontWeight.SemiBold)
                        }
                        if (hospital.upiQrPayload.isNotBlank()) {
                            val payAmount = appointment.tokenPaid.takeIf { it > 0 } ?: hospital.defaultTokenAdvance
                            val upiUri = BookingValidator.buildUpiPaymentUri(
                                hospital = hospital,
                                amountRupees = payAmount,
                                bookingRef = appointment.bookingRef
                            )
                            QrCodeCard(
                                payload = hospital.upiQrPayload,
                                caption = "Tap to open a UPI app, or scan from another device.",
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        runCatching {
                                            val paymentIntent = Intent(Intent.ACTION_VIEW, Uri.parse(upiUri))
                                            context.startActivity(Intent.createChooser(paymentIntent, "Choose UPI app"))
                                        }
                                    },
                                qrSizeDp = 160
                            )
                        }
                        Text(
                            "Keep your UPI payment confirmation. Reception will confirm the payment in the clinic account when you arrive.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryInk
                        )
                    }
                }

                // Booking Verification QR
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    QrCodeCard(
                        payload = qrPayload,
                        caption = strings.qrVerificationNote,
                        qrSizeDp = 170
                    )
                }

                // Print & Share Receipt Buttons (stack on narrow screens so localized labels never clip)
                if (isCompactPhone) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val file = DailyRegisterPdfGenerator.generateBookingReceiptPdf(
                                    context, hospital, doctor, appointment, strings
                                )
                                DailyRegisterPdfGenerator.printPdfFile(
                                    context,
                                    file,
                                    "DoctorAppointments_Receipt_${appointment.bookingRef}",
                                    landscape = false
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_print_receipt")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.printReceiptBtn)
                        }
                        OutlinedButton(
                            onClick = {
                                val file = DailyRegisterPdfGenerator.generateBookingReceiptPdf(
                                    context, hospital, doctor, appointment, strings
                                )
                                DailyRegisterPdfGenerator.sharePdfFile(
                                    context,
                                    file,
                                    "${strings.bookingConfirmedTitle} - ${appointment.bookingRef}"
                                )
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_share_receipt")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.shareReceiptBtn)
                        }
                        Button(
                            onClick = onTrackLiveQueue,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_track_live_queue"),
                            colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                        ) {
                            Text(strings.viewLiveQueueBtn)
                        }
                        Button(
                            onClick = onBackToHome,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_back_home_from_confirm"),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                        ) {
                            Text(strings.backToHomeBtn)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val file = DailyRegisterPdfGenerator.generateBookingReceiptPdf(
                                    context, hospital, doctor, appointment, strings
                                )
                                DailyRegisterPdfGenerator.printPdfFile(
                                    context,
                                    file,
                                    "DoctorAppointments_Receipt_${appointment.bookingRef}",
                                    landscape = false
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_print_receipt")
                        ) {
                            Icon(Icons.Filled.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.printReceiptBtn)
                        }
                        OutlinedButton(
                            onClick = {
                                val file = DailyRegisterPdfGenerator.generateBookingReceiptPdf(
                                    context, hospital, doctor, appointment, strings
                                )
                                DailyRegisterPdfGenerator.sharePdfFile(
                                    context,
                                    file,
                                    "${strings.bookingConfirmedTitle} - ${appointment.bookingRef}"
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_share_receipt")
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.shareReceiptBtn)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onTrackLiveQueue,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_track_live_queue"),
                            colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                        ) {
                            Text(strings.viewLiveQueueBtn)
                        }
                        Button(
                            onClick = onBackToHome,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("btn_back_home_from_confirm"),
                            colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                        ) {
                            Text(strings.backToHomeBtn)
                        }
                    }
                }
            }
        }
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryInk,
            modifier = Modifier.weight(0.45f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = DarkCharcoal,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.55f)
        )
    }
}
