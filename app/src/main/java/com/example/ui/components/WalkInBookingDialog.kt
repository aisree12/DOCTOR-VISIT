package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.domain.logic.BookingValidator
import com.example.domain.model.Appointment
import com.example.domain.model.ArrivalWindow
import com.example.domain.model.BookingType
import com.example.domain.model.PhoneOwner
import com.example.i18n.AppStrings
import com.example.ui.theme.DarkCharcoal
import com.example.ui.theme.DeepTeal
import com.example.ui.theme.MutedSage
import com.example.ui.theme.PureWhite

@Composable
fun WalkInOrCounterBookingDialog(
    strings: AppStrings,
    bookingType: BookingType,
    onDismiss: () -> Unit,
    onSubmit: (
        name: String,
        mobile: String,
        village: String,
        owner: PhoneOwner,
        window: ArrivalWindow,
        override: Boolean,
        onResult: (Result<Appointment>) -> Unit
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var village by remember { mutableStateOf("") }
    var owner by remember { mutableStateOf(PhoneOwner.PATIENT_OWN) }
    val window by remember { mutableStateOf(ArrivalWindow.MORNING_LATE) }
    var overrideBlock by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = PureWhite) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (bookingType == BookingType.WALK_IN) strings.registerWalkInBtn else strings.bookForPatientBtn,
                    style = MaterialTheme.typography.titleLarge,
                    color = DeepTeal
                )
                if (bookingType == BookingType.WALK_IN) {
                    Text(strings.walkInSameQueueNote, style = MaterialTheme.typography.bodySmall, color = MutedSage)
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text(strings.patientFullNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rec_modal_name")
                )
                OutlinedTextField(
                    value = mobile,
                    onValueChange = { if (it.count(Char::isDigit) <= 10) { mobile = it; errorText = null } },
                    label = { Text(strings.mobileNumberLabel) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rec_modal_mobile")
                )
                OutlinedTextField(
                    value = village,
                    onValueChange = { village = it; errorText = null },
                    label = { Text(strings.villagePlaceLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("rec_modal_village")
                )
                Text(
                    text = strings.mobileBelongsToLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = DeepTeal
                )
                PhoneOwner.entries.forEach { o ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { owner = o }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = owner == o, onClick = { owner = o })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = strings.phoneOwnerText(o),
                            style = MaterialTheme.typography.bodyMedium,
                            color = DarkCharcoal,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text(
                    text = "Reception bookings can be registered even when a weekday session is full or has ended. Use the override below only for an authorised clinic-closure or doctor-leave exception.",
                    style = MaterialTheme.typography.bodySmall,
                    color = DeepTeal
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { overrideBlock = !overrideBlock },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = overrideBlock, onCheckedChange = { overrideBlock = it })
                    Text(
                        text = strings.authoriseOverrideLabel,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (errorText != null) {
                    WarningBanner(message = errorText!!, isError = true)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text(strings.cancelLabel)
                    }
                    Button(
                        onClick = {
                            val issues = BookingValidator.validatePatientForm(name, mobile, village)
                            if (issues.isNotEmpty()) {
                                errorText = when (issues.first()) {
                                    BookingValidator.ValidationIssue.NAME_REQUIRED -> strings.errNameRequired
                                    BookingValidator.ValidationIssue.MOBILE_INVALID -> strings.errMobileInvalid
                                    else -> strings.errVillageRequired
                                }
                            } else if (!isSubmitting) {
                                isSubmitting = true
                                errorText = null
                                onSubmit(name, mobile, village, owner, window, overrideBlock) { result ->
                                    isSubmitting = false
                                    result.onSuccess { onDismiss() }
                                        .onFailure { errorText = it.message ?: "Unable to register patient. Please try again." }
                                }
                            }
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("rec_modal_submit"),
                        colors = ButtonDefaults.buttonColors(containerColor = MutedSage)
                    ) {
                        Text(if (isSubmitting) "Saving…" else strings.confirmLabel)
                    }
                }
            }
        }
    }
}
