package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.MemberEntity
import com.example.data.local.MembershipPlanEntity
import com.example.localization.LocalAppStrings
import com.example.ui.components.*
import com.example.ui.theme.AppTheme
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import java.math.BigDecimal

@Composable
fun MemberFormDialog(
    existing: MemberEntity?,
    plans: List<MembershipPlanEntity>,
    onCheckDuplicatePhone: suspend (String, String) -> MemberEntity?,
    onDismiss: () -> Unit,
    onSubmit: (
        fullName: String,
        phone: String,
        email: String,
        gender: String,
        joinDate: String,
        emergencyContact: String,
        notes: String,
        plan: MembershipPlanEntity?,
        startDate: String?,
        expiryDate: String?,
        feeAmount: String,
        discountAmount: String,
        admissionFee: String,
        admissionFeeReceived: Boolean,
        initialPaymentAmount: String,
        paymentMethod: String,
        paymentNotes: String,
        photoUri: Uri?,
        existingPhotoUri: String,
        allowDuplicateOverride: Boolean,
        status: String,
        isArchived: Boolean,
        done: (Boolean) -> Unit
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    val sem = semanticColors()

    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var email by remember { mutableStateOf(existing?.email ?: "") }
    var gender by remember { mutableStateOf(existing?.gender ?: "") }
    var joinDate by remember { mutableStateOf(existing?.joinDate ?: DateUtil.todayIso()) }
    var emergency by remember { mutableStateOf(existing?.emergencyContact ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var selectedPlan by remember {
        mutableStateOf(plans.firstOrNull { it.id == existing?.planId } ?: plans.firstOrNull())
    }
    var startDate by remember { mutableStateOf(existing?.membershipStartDate ?: DateUtil.todayIso()) }
    var expiryDate by remember {
        mutableStateOf(
            existing?.membershipExpiryDate ?: DateUtil.addDaysToIso(
                DateUtil.todayIso(),
                selectedPlan?.durationDays ?: 30
            )
        )
    }
    var feeAmount by remember { mutableStateOf(existing?.feeAmount ?: selectedPlan?.fee ?: "3000.00") }
    var discountAmount by remember { mutableStateOf(existing?.discountAmount ?: "0.00") }
    var admissionFee by remember { mutableStateOf(existing?.admissionFee ?: "0.00") }
    var admissionFeeReceived by remember { mutableStateOf(existing?.admissionFeeReceived ?: false) }
    var initialPaymentAmount by remember { mutableStateOf("0.00") }
    var paymentMethod by remember { mutableStateOf("cash") }
    var paymentNotes by remember { mutableStateOf("") }

    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var existingPhotoUri by remember { mutableStateOf(existing?.photoUri ?: "") }

    var isArchived by remember { mutableStateOf(existing?.isArchived ?: false) }
    var duplicateMatch by remember { mutableStateOf<MemberEntity?>(null) }
    var allowFamilyOverride by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isSubmitting by remember { mutableStateOf(false) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) pickedPhotoUri = uri }
    )

    LaunchedEffect(phone) {
        duplicateMatch = onCheckDuplicatePhone(phone, existing?.id ?: "")
    }

    val feeBd = MoneyUtil.parse(feeAmount)
    val discBd = MoneyUtil.parse(discountAmount)
    val netPlanBd = feeBd.subtract(discBd).coerceAtLeast(BigDecimal.ZERO)
    val admissionBd = MoneyUtil.parse(admissionFee)
    val initPayBd = MoneyUtil.parse(initialPaymentAmount)
    val unpaidAdmission = if (!admissionFeeReceived) admissionBd else BigDecimal.ZERO
    val previewBalance = netPlanBd.add(unpaidAdmission).subtract(initPayBd).coerceAtLeast(BigDecimal.ZERO)
    val daysLeftPreview = DateUtil.daysBetweenTodayAnd(expiryDate)
    val previewPayLabel = when {
        previewBalance <= BigDecimal.ZERO -> strings.paidLabel to (sem.paid to sem.paidContainer)
        daysLeftPreview != null && daysLeftPreview < 0 -> strings.overdueLabel to (sem.overdue to sem.overdueContainer)
        else -> strings.pendingLabel to (sem.pending to sem.pendingContainer)
    }

    AlertDialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        containerColor = c.elevatedCard,
        title = {
            Text(
                text = if (existing == null) strings.addMember else strings.editMember,
                fontWeight = FontWeight.Bold,
                color = c.textPrimary
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Profile photo row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (pickedPhotoUri != null) {
                        Surface(
                            modifier = Modifier.size(56.dp),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, c.border)
                        ) {
                            AsyncImage(
                                model = pickedPhotoUri,
                                contentDescription = strings.profilePhoto,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        }
                    } else {
                        MemberAvatar(
                            fullName = fullName.ifBlank { "New" },
                            photoUri = existingPhotoUri,
                            size = 56.dp
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(strings.profilePhoto, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    photoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                colors = secondaryButtonColors(),
                                border = secondaryButtonBorder(),
                                modifier = Modifier.testTag("choose_member_photo_btn")
                            ) {
                                Icon(Icons.Filled.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(strings.choosePhoto, maxLines = 1)
                            }
                            if (pickedPhotoUri != null || existingPhotoUri.isNotBlank()) {
                                TextButton(onClick = {
                                    pickedPhotoUri = null
                                    existingPhotoUri = ""
                                }) {
                                    Text(strings.removePhoto, color = c.error)
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("${strings.fullName} *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("member_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("${strings.phoneNumber} *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("member_phone_input")
                )

                if (duplicateMatch != null) {
                    val exactNameDup = duplicateMatch!!.fullName.trim().equals(fullName.trim(), ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.warningContainer,
                        border = BorderStroke(1.dp, c.warning)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                "${strings.duplicatePhoneWarning} (${duplicateMatch!!.fullName})",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.warning
                            )
                            if (!exactNameDup) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = allowFamilyOverride,
                                        onCheckedChange = { allowFamilyOverride = it }
                                    )
                                    Text(strings.familyMemberOverride, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                                }
                            }
                        }
                    }
                }

                if (plans.isNotEmpty()) {
                    Text(strings.membershipPlan, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(plans, key = { it.id }) { plan ->
                            FilterChip(
                                selected = selectedPlan?.id == plan.id,
                                onClick = {
                                    selectedPlan = plan
                                    feeAmount = plan.fee
                                    expiryDate = DateUtil.addDaysToIso(startDate, plan.durationDays)
                                },
                                label = { Text("${plan.name} (${MoneyUtil.formatRs(plan.fee)})") }
                            )
                        }
                    }
                }

                IsoDatePickerField(
                    label = strings.joinDate,
                    value = joinDate,
                    onDateSelected = { joinDate = it },
                    modifier = Modifier.fillMaxWidth(),
                    fieldTestTag = "member_join_date_input"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IsoDatePickerField(
                        label = strings.startDate,
                        value = startDate,
                        onDateSelected = { newStart ->
                            startDate = newStart
                            selectedPlan?.let { p ->
                                expiryDate = DateUtil.addDaysToIso(newStart, p.durationDays)
                            }
                        },
                        modifier = Modifier.weight(1f),
                        fieldTestTag = "member_start_date_input"
                    )
                    IsoDatePickerField(
                        label = strings.expiryDate,
                        value = expiryDate,
                        onDateSelected = { expiryDate = it },
                        modifier = Modifier.weight(1f),
                        fieldTestTag = "member_expiry_date_input"
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = feeAmount,
                        onValueChange = { feeAmount = it },
                        label = { Text(strings.feeAmount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("member_fee_input")
                    )
                    OutlinedTextField(
                        value = discountAmount,
                        onValueChange = { discountAmount = it },
                        label = { Text(strings.discountAmount) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("member_discount_input")
                    )
                }

                if (existing == null) {
                    OutlinedTextField(
                        value = admissionFee,
                        onValueChange = { admissionFee = it },
                        label = { Text(strings.admissionFee) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("member_admission_fee_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(strings.admissionFeeReceived, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                        Switch(
                            checked = admissionFeeReceived,
                            onCheckedChange = { admissionFeeReceived = it },
                            modifier = Modifier.testTag("member_admission_received_switch")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = initialPaymentAmount,
                            onValueChange = { initialPaymentAmount = it },
                            label = { Text(strings.initialPayment) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("member_initial_payment_input")
                        )
                        FilledTonalButton(
                            onClick = {
                                initialPaymentAmount = MoneyUtil.toDbString(netPlanBd)
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text(strings.payFullDue, maxLines = 1)
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(strings.paymentStatus, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                                Text(
                                    "${strings.remainingBalance}: ${MoneyUtil.formatRs(MoneyUtil.toDbString(previewBalance))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textPrimary
                                )
                            }
                            StatusPill(previewPayLabel.first, previewPayLabel.second.first, previewPayLabel.second.second)
                        }
                    }

                    Text(strings.paymentMethod, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val methods = listOf(
                            "cash" to strings.cash,
                            "bank_transfer" to strings.bankTransfer,
                            "card" to strings.card,
                            "other" to strings.otherMethod
                        )
                        items(methods) { (key, label) ->
                            FilterChip(
                                selected = paymentMethod == key,
                                onClick = { paymentMethod = key },
                                label = { Text(label) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = paymentNotes,
                        onValueChange = { paymentNotes = it },
                        label = { Text("${strings.notes} (${strings.tabPayments})") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = email,
                    onValueChange = { email = it },
                    label = { Text(strings.email) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = gender,
                    onValueChange = { gender = it },
                    label = { Text(strings.gender) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = emergency,
                    onValueChange = { emergency = it },
                    label = { Text(strings.emergencyContact) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.notes) },
                    modifier = Modifier.fillMaxWidth()
                )

                if (existing != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = isArchived, onCheckedChange = { isArchived = it })
                        Spacer(Modifier.width(8.dp))
                        Text(if (isArchived) strings.filterArchived else strings.archiveMember, color = c.textPrimary)
                    }
                }

                if (validationError != null) {
                    Text(validationError!!, color = c.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSubmitting,
                onClick = {
                    val cleanName = fullName.trim()
                    val cleanPhone = phone.trim()
                    if (cleanName.length < 2 || DateUtil.normalizePhone(cleanPhone).length < 7) {
                        validationError = strings.authErrorInvalid
                        return@Button
                    }
                    if (duplicateMatch != null) {
                        val sameName = duplicateMatch!!.fullName.trim().equals(cleanName, ignoreCase = true)
                        if (sameName || !allowFamilyOverride) {
                            validationError = strings.duplicatePhoneWarning
                            return@Button
                        }
                    }
                    if (!MoneyUtil.isValidNonNegative(feeAmount) ||
                        !MoneyUtil.isValidNonNegative(discountAmount) ||
                        !MoneyUtil.isValidNonNegative(admissionFee) ||
                        !MoneyUtil.isValidNonNegative(initialPaymentAmount)
                    ) {
                        validationError = strings.authErrorInvalid
                        return@Button
                    }
                    if (expiryDate < startDate) {
                        validationError = strings.authErrorInvalid
                        return@Button
                    }
                    validationError = null
                    isSubmitting = true
                    val daysLeft = DateUtil.daysBetweenTodayAnd(expiryDate)
                    val computedStatus = when {
                        existing?.status.equals("left", ignoreCase = true) -> "left"
                        daysLeft != null && daysLeft < 0 -> "expired"
                        else -> "active"
                    }
                    onSubmit(
                        cleanName, cleanPhone, email, gender, joinDate, emergency, notes,
                        selectedPlan, startDate, expiryDate, feeAmount, discountAmount,
                        admissionFee, admissionFeeReceived, initialPaymentAmount, paymentMethod, paymentNotes,
                        pickedPhotoUri, existingPhotoUri, allowFamilyOverride, computedStatus, isArchived
                    ) { success ->
                        isSubmitting = false
                        if (success) onDismiss()
                    }
                },
                modifier = Modifier.testTag("save_member_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = c.onPrimary)
                } else {
                    Text(strings.save)
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !isSubmitting, onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
