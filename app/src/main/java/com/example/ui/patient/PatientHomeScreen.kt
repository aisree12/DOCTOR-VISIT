package com.example.ui.patient

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.Doctor
import com.example.domain.model.Hospital
import com.example.i18n.AppStrings
import com.example.pdf.DailyRegisterPdfGenerator
import com.example.ui.components.ClinicSurfaceCard
import com.example.ui.components.DoctorStatusSummaryRow
import com.example.ui.components.DoctorVisitWordmark
import com.example.ui.theme.BrassTint
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedSage
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SageTint
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TealTint

@Composable
fun PatientHomeScreen(
    strings: AppStrings,
    hospital: Hospital?,
    doctor: Doctor?,
    onFindHospital: () -> Unit,
    onBookAppointment: () -> Unit,
    onMyBookingLiveQueue: () -> Unit,
    onScanQr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 640.dp
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 780.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Calm editorial clinic banner
                    ClinicSurfaceCard(containerColor = PureWhite) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            DoctorVisitWordmark()
                            Surface(
                                color = BrassTint,
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Text(
                                    text = strings.pilotClinicBadge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = DarkCharcoal,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Image(
                            painter = painterResource(id = R.drawable.img_clinic_hero),
                            contentDescription = hospital?.name ?: "Clinic illustration",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isWide) 180.dp else 140.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = strings.patientHomeTagline,
                            style = MaterialTheme.typography.titleMedium,
                            color = DeepTeal
                        )
                    }

                    // 4 clear patient actions (2x2 on tablet/desktop, 1-col on phone)
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PatientActionTile(
                                title = strings.bookAppointment,
                                subtitle = strings.bookAppointmentSubtitle,
                                icon = Icons.Filled.CalendarMonth,
                                accentColor = MutedSage,
                                tintColor = SageTint,
                                testTag = "btn_book_appointment",
                                onClick = onBookAppointment,
                                modifier = Modifier.weight(1f)
                            )
                            PatientActionTile(
                                title = strings.myBookingLiveQueue,
                                subtitle = strings.myBookingSubtitle,
                                icon = Icons.Filled.ConfirmationNumber,
                                accentColor = DeepTeal,
                                tintColor = TealTint,
                                testTag = "btn_my_booking_queue",
                                onClick = onMyBookingLiveQueue,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PatientActionTile(
                                title = strings.findHospitalDoctor,
                                subtitle = strings.findHospitalSubtitle,
                                icon = Icons.Filled.Search,
                                accentColor = DeepTeal,
                                tintColor = TealTint,
                                testTag = "btn_find_hospital",
                                onClick = onFindHospital,
                                modifier = Modifier.weight(1f)
                            )
                            PatientActionTile(
                                title = strings.scanHospitalQr,
                                subtitle = strings.scanHospitalQrSubtitle,
                                icon = Icons.Filled.QrCodeScanner,
                                accentColor = DeepTeal,
                                tintColor = BrassTint,
                                testTag = "btn_scan_qr",
                                onClick = onScanQr,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        PatientActionTile(
                            title = strings.bookAppointment,
                            subtitle = strings.bookAppointmentSubtitle,
                            icon = Icons.Filled.CalendarMonth,
                            accentColor = MutedSage,
                            tintColor = SageTint,
                            testTag = "btn_book_appointment",
                            onClick = onBookAppointment
                        )
                        PatientActionTile(
                            title = strings.myBookingLiveQueue,
                            subtitle = strings.myBookingSubtitle,
                            icon = Icons.Filled.ConfirmationNumber,
                            accentColor = DeepTeal,
                            tintColor = TealTint,
                            testTag = "btn_my_booking_queue",
                            onClick = onMyBookingLiveQueue
                        )
                        PatientActionTile(
                            title = strings.findHospitalDoctor,
                            subtitle = strings.findHospitalSubtitle,
                            icon = Icons.Filled.Search,
                            accentColor = DeepTeal,
                            tintColor = TealTint,
                            testTag = "btn_find_hospital",
                            onClick = onFindHospital
                        )
                        PatientActionTile(
                            title = strings.scanHospitalQr,
                            subtitle = strings.scanHospitalQrSubtitle,
                            icon = Icons.Filled.QrCodeScanner,
                            accentColor = DeepTeal,
                            tintColor = BrassTint,
                            testTag = "btn_scan_qr",
                            onClick = onScanQr
                        )
                    }

                    // Simple Hospital Contact & Live Status Card
                    if (hospital != null) {
                        ClinicSurfaceCard {
                            Text(
                                text = strings.clinicContactTitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = SecondaryInk
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = hospital.name,
                                style = MaterialTheme.typography.titleLarge,
                                color = DeepTeal
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = SecondaryInk,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = hospital.address,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SecondaryInk
                                )
                            }
                            if (doctor != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "${doctor.name} • ${doctor.speciality}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = DarkCharcoal
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                DoctorStatusSummaryRow(
                                    locationStatus = doctor.locationStatus,
                                    chamberStatus = doctor.chamberStatus,
                                    strings = strings
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                                            data = Uri.parse("tel:${hospital.contactNumber}")
                                        }
                                        context.startActivity(dialIntent)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("btn_call_clinic"),
                                    colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.callClinicLabel)
                                }
                                OutlinedButton(
                                    onClick = {
                                        DailyRegisterPdfGenerator.sharePlainText(
                                            context = context,
                                            text = "${hospital.name}\n${hospital.bookingLink}",
                                            title = strings.openBookingLinkLabel
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("btn_share_booking_link"),
                                    border = BorderStroke(1.dp, DeepTeal)
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.openBookingLinkLabel, color = DeepTeal, maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PatientActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    tintColor: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        color = PureWhite,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, SubtleDivider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = tintColor,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(50.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = DeepTeal
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryInk
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = SecondaryInk,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
