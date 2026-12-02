package com.example.ui.components

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FlightTakeoff
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.example.domain.model.Appointment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.domain.logic.QrCodeGenerator
import com.example.domain.model.AppLanguage
import com.example.domain.model.ChamberStatus
import com.example.domain.model.DoctorLocationStatus
import com.example.i18n.AppStrings
import com.example.ui.theme.AmberTint
import com.example.ui.theme.BrassTint
import com.example.ui.theme.CoralTint
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.DelayAmber
import com.example.ui.theme.DevanagariFontFamily
import com.example.ui.theme.KannadaFontFamily
import com.example.ui.theme.LatinFontFamily
import com.example.ui.theme.MutedInk
import com.example.ui.theme.MutedSage
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RestrainedCoral
import com.example.ui.theme.SageTint
import com.example.ui.theme.SecondaryInk
import com.example.ui.theme.SoftBrass
import com.example.ui.theme.SubtleDivider
import com.example.ui.theme.TealTint
import com.example.ui.theme.WarmIvory

/**
 * Text-based DOCTOR APPOINTMENTS identity with a restrained medical doorway emblem,
 * designed to be cleanly replaceable with official supplied brand assets later.
 */
@Composable
fun DoctorVisitWordmark(
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(if (compact) 34.dp else 40.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(DeepTeal),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.LocalHospital,
                contentDescription = "DOCTOR APPOINTMENT emblem",
                tint = WarmIvory,
                modifier = Modifier.size(if (compact) 20.dp else 24.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(5.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(SoftBrass)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = "DOCTOR APPOINTMENT",
                style = if (compact) {
                    MaterialTheme.typography.titleMedium
                } else {
                    MaterialTheme.typography.titleLarge
                },
                fontWeight = FontWeight.Bold,
                color = DeepTeal,
                letterSpacing = 0.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!compact) {
                Text(
                    text = "SVANAM SOFTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = SecondaryInk,
                    letterSpacing = 1.sp
                )
            }
        }
    }
}

@Composable
fun DoctorVisitTopBar(
    strings: AppStrings,
    currentLanguage: AppLanguage,
    onLanguageClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingContent: @Composable (() -> Unit)? = null
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = PureWhite,
        tonalElevation = 0.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                DoctorVisitWordmark(
                    compact = true,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    trailingContent?.invoke()
                    Surface(
                        modifier = Modifier
                            .testTag("language_switcher_chip")
                            .clip(RoundedCornerShape(20.dp))
                            .clickable(onClick = onLanguageClick),
                        color = TealTint,
                        shape = RoundedCornerShape(20.dp),
                        border = BorderStroke(1.dp, SubtleDivider)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = strings.languageLabel,
                                tint = DeepTeal,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = currentLanguage.nativeName,
                                style = MaterialTheme.typography.labelMedium,
                                color = DeepTeal,
                                fontFamily = when (currentLanguage) {
                                    AppLanguage.KANNADA -> KannadaFontFamily
                                    AppLanguage.HINDI -> DevanagariFontFamily
                                    AppLanguage.ENGLISH -> LatinFontFamily
                                }
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = SubtleDivider)
        }
    }
}

/**
 * Mandatory lower-left developer credit displayed on EVERY application screen and page.
 */
@Composable
fun DeveloperCreditFooter(
    creditText: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = WarmIvory
    ) {
        Column {
            HorizontalDivider(thickness = 0.5.dp, color = SubtleDivider)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Text(
                    text = creditText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedInk,
                    modifier = Modifier.testTag("developer_credit_footer")
                )
            }
        }
    }
}

@Composable
fun ClinicSurfaceCard(
    modifier: Modifier = Modifier,
    containerColor: Color = PureWhite,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, SubtleDivider),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun StatusPillBadge(
    text: String,
    icon: ImageVector,
    backgroundColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    flashing: Boolean = false
) {
    val pulse = rememberInfiniteTransition(label = "doctorStatusPulse")
    val pulseAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.62f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "doctorStatusPulseAlpha"
    )
    Surface(
        modifier = if (flashing) modifier.graphicsLayer { alpha = pulseAlpha } else modifier,
        color = backgroundColor,
        shape = RoundedCornerShape(20.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private data class StatusAppearance(
    val background: Color,
    val foreground: Color,
    val icon: ImageVector,
    val flashing: Boolean
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DoctorStatusSummaryRow(
    locationStatus: DoctorLocationStatus,
    chamberStatus: ChamberStatus,
    strings: AppStrings,
    modifier: Modifier = Modifier
) {
    val locAppearance = when (locationStatus) {
        DoctorLocationStatus.IN_TOWN -> StatusAppearance(Color(0xFF14532D), PureWhite, Icons.Filled.CheckCircle, false)
        DoctorLocationStatus.OUT_OF_STATION -> StatusAppearance(Color(0xFF7F1D1D), PureWhite, Icons.Filled.FlightTakeoff, true)
        DoctorLocationStatus.NOT_CONFIRMED -> StatusAppearance(BrassTint, DarkCharcoal, Icons.Filled.HelpOutline, false)
    }
    val chAppearance = when (chamberStatus) {
        ChamberStatus.IN_CHAMBER_ACTIVE -> StatusAppearance(Color(0xFF14532D), PureWhite, Icons.Filled.CheckCircle, true)
        ChamberStatus.PAUSED_NOT_IN_CHAMBER -> StatusAppearance(CoralTint, RestrainedCoral, Icons.Filled.PauseCircle, false)
        ChamberStatus.DELAYED -> StatusAppearance(Color(0xFF9A3412), PureWhite, Icons.Filled.Schedule, true)
        ChamberStatus.NOT_CONFIRMED -> StatusAppearance(TealTint, SecondaryInk, Icons.Filled.HelpOutline, false)
    }

    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatusPillBadge(
            text = "${strings.locationStatusTitle}: ${strings.locationText(locationStatus)}",
            icon = locAppearance.icon,
            backgroundColor = locAppearance.background,
            contentColor = locAppearance.foreground,
            flashing = locAppearance.flashing
        )
        StatusPillBadge(
            text = "${strings.chamberStatusTitle}: ${strings.chamberText(chamberStatus)}",
            icon = chAppearance.icon,
            backgroundColor = chAppearance.background,
            contentColor = chAppearance.foreground,
            flashing = chAppearance.flashing
        )
    }
}

@Composable
fun QrCodeCard(
    payload: String,
    caption: String,
    modifier: Modifier = Modifier,
    qrSizeDp: Int = 180
) {
    val qrBitmap = remember(payload) {
        if (payload.startsWith("data:image/")) {
            runCatching {
                val encoded = payload.substringAfter(",", "")
                val bytes = Base64.decode(encoded, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        } else {
            QrCodeGenerator.generateQrImageBitmap(payload, 512)
        }
    }
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(PureWhite)
            .border(1.dp, SubtleDivider, RoundedCornerShape(16.dp))
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (qrBitmap != null) {
            Image(
                bitmap = qrBitmap,
                contentDescription = caption,
                modifier = Modifier.size(qrSizeDp.dp)
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = SecondaryInk
        )
    }
}

@Composable
fun WarningBanner(
    message: String,
    isError: Boolean = true,
    modifier: Modifier = Modifier
) {
    val bg = if (isError) CoralTint else AmberTint
    val fg = if (isError) RestrainedCoral else DelayAmber
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = bg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Filled.ErrorOutline,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = DarkCharcoal
            )
        }
    }
}

@Composable
fun LanguageSelectionDialog(
    currentLanguage: AppLanguage,
    strings: AppStrings,
    onSelectLanguage: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = PureWhite,
            border = BorderStroke(1.dp, SubtleDivider)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                DoctorVisitWordmark(compact = true)
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = strings.chooseLanguageTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    color = DeepTeal
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.chooseLanguageSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SecondaryInk
                )
                Spacer(modifier = Modifier.height(16.dp))

                AppLanguage.entries.forEach { lang ->
                    val isSelected = lang == currentLanguage
                    val fontFamily = when (lang) {
                        AppLanguage.KANNADA -> KannadaFontFamily
                        AppLanguage.HINDI -> DevanagariFontFamily
                        AppLanguage.ENGLISH -> LatinFontFamily
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .testTag("lang_option_${lang.code}")
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectLanguage(lang) },
                        color = if (isSelected) DeepTeal else WarmIvory,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, if (isSelected) DeepTeal else SubtleDivider)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = lang.nativeName,
                                fontFamily = fontFamily,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isSelected) PureWhite else DarkCharcoal
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = SoftBrass
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("language_continue_btn"),
                    colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                ) {
                    Text(strings.continueLabel)
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = strings.developerCredit,
                    style = MaterialTheme.typography.labelSmall,
                    color = MutedInk
                )
            }
        }
    }
}

@Composable
fun NetworkAndSyncBanner(
    isOnline: Boolean,
    pendingDraftCount: Int,
    strings: AppStrings,
    onRetrySync: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (isOnline && pendingDraftCount == 0) return

    val bg = if (!isOnline) CoralTint else AmberTint
    val fg = if (!isOnline) RestrainedCoral else DelayAmber

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        color = bg,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = if (isOnline) strings.networkOnlineLabel else strings.networkOfflineLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = fg
                    )
                    if (pendingDraftCount > 0) {
                        Text(
                            text = "${strings.pendingDraftsLabel}: $pendingDraftCount",
                            style = MaterialTheme.typography.bodySmall,
                            color = DarkCharcoal
                        )
                    }
                }
            }
            if (isOnline && pendingDraftCount > 0) {
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onRetrySync,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("retry_offline_drafts_btn")
                ) {
                    Text(strings.retrySyncBtn, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun QueueTimingEditDialog(
    strings: AppStrings,
    appointment: Appointment,
    defaultSessionTiming: String,
    onDismiss: () -> Unit,
    onSave: (newQueueNumber: Int?, newIssuedTiming: String) -> Unit
) {
    var queueInput by remember(appointment.id) { mutableStateOf(appointment.queueNumber.toString()) }
    var timingInput by remember(appointment.id) {
        mutableStateOf(
            appointment.issuedTimingDisplay.ifBlank {
                appointment.sessionName.ifBlank { defaultSessionTiming }
            }
        )
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = PureWhite,
            border = BorderStroke(1.dp, SubtleDivider)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.editQueueTimingBtn,
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepTeal
                )
                Text(
                    text = "${appointment.patientName} (${appointment.bookingRef})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = DarkCharcoal,
                    fontWeight = FontWeight.SemiBold
                )
                HorizontalDivider(color = SubtleDivider)
                OutlinedTextField(
                    value = queueInput,
                    onValueChange = { raw -> queueInput = raw.filter { it.isDigit() }.take(4) },
                    label = { Text(strings.editQueueNumberField) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_queue_number_input")
                )
                OutlinedTextField(
                    value = timingInput,
                    onValueChange = { timingInput = it },
                    label = { Text(strings.editIssuedTimingField) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("edit_issued_timing_input")
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.cancelLabel)
                    }
                    Button(
                        onClick = {
                            val parsedQueue = queueInput.trim().toIntOrNull()?.takeIf { it > 0 }
                            onSave(parsedQueue, timingInput.trim())
                            onDismiss()
                        },
                        enabled = timingInput.isNotBlank() || queueInput.toIntOrNull()?.let { it > 0 } == true,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("save_queue_timing_btn"),
                        colors = ButtonDefaults.buttonColors(containerColor = DeepTeal)
                    ) {
                        Text(strings.saveQueueTimingBtn)
                    }
                }
            }
        }
    }
}


