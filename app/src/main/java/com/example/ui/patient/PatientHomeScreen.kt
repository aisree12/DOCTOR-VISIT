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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.material3.HorizontalDivider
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
import com.example.ui.theme.BrassTint
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedSage
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SageTint
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TealTint

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PatientHomeScreen(
    strings: AppStrings,
    hospital: Hospital?,
    doctor: Doctor?,
    hospitalCount: Int = 1,
    onFindHospital: () -> Unit,
    onBookAppointment: () -> Unit,
    onMyBookingLiveQueue: () -> Unit,
    onScanQr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 640.dp
        val isCompactPhone = maxWidth < 400.dp

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 780.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Immediate Clinic & Doctor Summary Card (front & centre)
                    if (hospital != null) {
                        ClinicSurfaceCard(containerColor = PureWhite) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.img_doctor_avatar),
                                    contentDescription = doctor?.name ?: hospital.name,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape),
                                    contentScale = ContentScale.Crop
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = hospital.name,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = DeepTeal
                                    )
                                    if (doctor != null) {
                                        Text(
                                            text = doctor.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = DarkCharcoal,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${doctor.qualification} • ${doctor.speciality}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = SecondaryInk
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.LocationOn,
                                    contentDescription = null,
                                    tint = SecondaryInk,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "${hospital.branchPlace} • ${hospital.activeSessionName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryInk,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = strings.consultationFeeLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SecondaryInk
                                )
                                Surface(color = TealTint, shape = RoundedCornerShape(10.dp)) {
                                    Text(
                                        text = "₹${hospital.consultationFee}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepTeal,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            if (doctor != null) {
                                Spacer(modifier = Modifier.height(10.dp))
                                DoctorStatusSummaryRow(
                                    locationStatus = doctor.locationStatus,
                                    chamberStatus = doctor.chamberStatus,
                                    strings = strings
                                )
                            }
                        }
                    }

                    // Primary 2 Patient Actions (unmistakable & spacious)
                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            PatientActionTile(
                                title = strings.bookAppointment,
                                subtitle = strings.bookAppointmentSubtitle,
                                icon = Icons.Filled.CalendarMonth,
                                accentColor = PureWhite,
                                tintColor = MutedSage,
                                emphasized = true,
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
                                emphasized = false,
                                testTag = "btn_my_booking_queue",
                                onClick = onMyBookingLiveQueue,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    } else {
                        PatientActionTile(
                            title = strings.bookAppointment,
                            subtitle = strings.bookAppointmentSubtitle,
                            icon = Icons.Filled.CalendarMonth,
                            accentColor = PureWhite,
                            tintColor = MutedSage,
                            emphasized = true,
                            testTag = "btn_book_appointment",
                            onClick = onBookAppointment
                        )
                        PatientActionTile(
                            title = strings.myBookingLiveQueue,
                            subtitle = strings.myBookingSubtitle,
                            icon = Icons.Filled.ConfirmationNumber,
                            accentColor = DeepTeal,
                            tintColor = TealTint,
                            emphasized = false,
                            testTag = "btn_my_booking_queue",
                            onClick = onMyBookingLiveQueue
                        )
                    }

                    // Quick Clinic Actions (Scan QR, Call, Share Link, plus Directory if applicable)
                    ClinicSurfaceCard {
                        Text(
                            text = strings.patientHomeTagline,
                            style = MaterialTheme.typography.titleSmall,
                            color = DeepTeal
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (hospital != null) {
                            if (isCompactPhone) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = {
                                            val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                                                data = Uri.parse("tel:${hospital.contactNumber}")
                                            }
                                            context.startActivity(dialIntent)
                                        },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_call_clinic"),
                                        colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                                    ) {
                                        Icon(Icons.Filled.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("${strings.callClinicLabel}: ${hospital.contactNumber}")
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
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_share_booking_link"),
                                        border = BorderStroke(1.dp, DeepTeal)
                                    ) {
                                        Icon(Icons.Filled.Share, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(strings.openBookingLinkLabel, color = DeepTeal)
                                    }
                                }
                            } else {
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
                                            .defaultMinSize(minHeight = 48.dp)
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
                                            .defaultMinSize(minHeight = 48.dp)
                                            .testTag("btn_share_booking_link"),
                                        border = BorderStroke(1.dp, DeepTeal)
                                    ) {
                                        Icon(Icons.Filled.Share, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.openBookingLinkLabel, color = DeepTeal)
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            HorizontalDivider(color = SubtleDivider)
                            Spacer(modifier = Modifier.height(10.dp))
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = onScanQr,
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("btn_scan_qr")
                            ) {
                                Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.scanHospitalQr, color = DeepTeal)
                            }
                            if (hospitalCount > 1) {
                                OutlinedButton(
                                    onClick = onFindHospital,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("btn_find_hospital")
                                ) {
                                    Icon(Icons.Filled.Search, contentDescription = null, tint = DeepTeal, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.findHospitalDoctor, color = DeepTeal)
                                }
                            }
                        }
                    }

                    // Calm Clinic Illustration Banner at bottom (decorative polish without burying actions)
                    ClinicSurfaceCard(containerColor = PureWhite) {
                        Image(
                            painter = painterResource(id = R.drawable.img_clinic_hero),
                            contentDescription = hospital?.name ?: "Clinic illustration",
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isWide) 150.dp else 110.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop
                        )
                        if (hospital != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = hospital.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = SecondaryInk
                            )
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
    emphasized: Boolean,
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
        color = if (emphasized) DeepTeal else PureWhite,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, if (emphasized) DeepTeal else SubtleDivider)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = if (emphasized) MutedSage else tintColor,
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
                    color = if (emphasized) PureWhite else DeepTeal
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (emphasized) PureWhite.copy(alpha = 0.85f) else SecondaryInk
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = if (emphasized) PureWhite else SecondaryInk,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
