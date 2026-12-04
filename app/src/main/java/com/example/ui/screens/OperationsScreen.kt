package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.*
import com.example.domain.*
import com.example.localization.LocalAppStrings
import com.example.ui.components.IsoDatePickerField
import com.example.ui.components.ShinyStatCard
import com.example.ui.components.StatusPill
import com.example.ui.components.secondaryButtonBorder
import com.example.ui.components.secondaryButtonColors
import com.example.ui.theme.AppTheme
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.util.DateUtil
import com.example.util.MoneyUtil
import java.math.BigDecimal

private val EXPENSE_PRESET_CATEGORIES = listOf(
    "Utilities",
    "Rent",
    "Salaries",
    "Equipment",
    "Maintenance",
    "Marketing",
    "Other"
)

enum class FeeExpenseSubTab { FEE, EXPENSES, PLANS }

@Composable
fun FeeAndExpenseScreen(
    selectedTab: FeeExpenseSubTab,
    onSelectTab: (FeeExpenseSubTab) -> Unit,
    memberSummaries: List<MemberFinancialSummary>,
    memberships: List<MemberMembershipEntity>,
    feesMetrics: FeesDashboardMetrics,
    payments: List<MemberPaymentEntity>,
    expenses: List<ExpenseEntity>,
    plans: List<MembershipPlanEntity>,
    gymAccessState: GymAccessState,
    onNavigateSubscription: () -> Unit,
    onRecordPayment: (
        member: MemberEntity,
        membershipId: String?,
        amount: String,
        discountAmount: String,
        transactionType: String,
        paymentMethod: String,
        paymentDate: String,
        description: String,
        notes: String,
        submissionKey: String,
        startNewMonthCycleIfNeeded: Boolean,
        planForNewCycle: MembershipPlanEntity?,
        done: (Boolean) -> Unit
    ) -> Unit,
    onSaveExpense: (
        existingId: String?,
        category: String,
        amount: String,
        date: String,
        description: String,
        receiptNote: String
    ) -> Unit,
    onDeleteExpense: (ExpenseEntity) -> Unit,
    onSavePlan: (existingId: String?, name: String, durationDays: Int, fee: String, description: String) -> Unit,
    onOpenMemberProfile: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = c.surface) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                val subTabs = listOf(
                    FeeExpenseSubTab.FEE to strings.subTabFee,
                    FeeExpenseSubTab.EXPENSES to strings.subTabExpenses,
                    FeeExpenseSubTab.PLANS to strings.subTabPlans
                )
                subTabs.forEachIndexed { idx, (tab, label) ->
                    SegmentedButton(
                        selected = selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = subTabs.size),
                        modifier = Modifier.testTag("fee_expense_tab_${tab.name.lowercase()}")
                    ) {
                        Text(label, maxLines = 1)
                    }
                }
            }
        }
        HorizontalDivider(color = c.divider)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedTab) {
                FeeExpenseSubTab.FEE -> FeeScreen(
                    memberSummaries = memberSummaries,
                    memberships = memberships,
                    plans = plans,
                    feesMetrics = feesMetrics,
                    payments = payments,
                    gymAccessState = gymAccessState,
                    onNavigateSubscription = onNavigateSubscription,
                    onRecordPayment = onRecordPayment,
                    onOpenMemberProfile = onOpenMemberProfile
                )
                FeeExpenseSubTab.EXPENSES -> ExpensesScreen(
                    expenses = expenses,
                    onSaveExpense = onSaveExpense,
                    onDeleteExpense = onDeleteExpense
                )
                FeeExpenseSubTab.PLANS -> PlansScreen(
                    plans = plans,
                    onSavePlan = onSavePlan
                )
            }
        }
    }
}

@Composable
fun FeeScreen(
    memberSummaries: List<MemberFinancialSummary>,
    memberships: List<MemberMembershipEntity>,
    plans: List<MembershipPlanEntity> = emptyList(),
    feesMetrics: FeesDashboardMetrics,
    payments: List<MemberPaymentEntity>,
    gymAccessState: GymAccessState = GymAccessState(tier = GymAccessTier.PAID_ACTIVE),
    onNavigateSubscription: () -> Unit = {},
    onRecordPayment: (
        member: MemberEntity,
        membershipId: String?,
        amount: String,
        discountAmount: String,
        transactionType: String,
        paymentMethod: String,
        paymentDate: String,
        description: String,
        notes: String,
        submissionKey: String,
        startNewMonthCycleIfNeeded: Boolean,
        planForNewCycle: MembershipPlanEntity?,
        done: (Boolean) -> Unit
    ) -> Unit,
    onOpenMemberProfile: (String) -> Unit
) {
    var showPaymentDialog by remember { mutableStateOf(false) }
    var paymentMemberPreselect by remember { mutableStateOf<MemberEntity?>(null) }

    Box(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp)) {
        FeesTabContent(
            summaries = memberSummaries,
            feesMetrics = feesMetrics,
            payments = payments,
            gymAccessState = gymAccessState,
            onNavigateSubscription = onNavigateSubscription,
            onOpenRecordPayment = { m ->
                paymentMemberPreselect = m
                showPaymentDialog = true
            },
            onOpenMemberProfile = onOpenMemberProfile
        )
    }

    if (showPaymentDialog && memberSummaries.isNotEmpty()) {
        RecordPaymentDialog(
            summaries = memberSummaries,
            memberships = memberships,
            plans = plans,
            gymAccessState = gymAccessState,
            preselectedMemberId = paymentMemberPreselect?.id,
            onNavigateSubscription = onNavigateSubscription,
            onDismiss = { showPaymentDialog = false },
            onSubmit = onRecordPayment
        )
    }
}

@Composable
fun ExpensesScreen(
    expenses: List<ExpenseEntity>,
    onSaveExpense: (
        existingId: String?,
        category: String,
        amount: String,
        date: String,
        description: String,
        receiptNote: String
    ) -> Unit,
    onDeleteExpense: (ExpenseEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors

    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var editingExpense by remember { mutableStateOf<ExpenseEntity?>(null) }
    var showExpenseDialog by remember { mutableStateOf(false) }
    var deleteConfirmTarget by remember { mutableStateOf<ExpenseEntity?>(null) }

    val availableCategories = remember(expenses) {
        (EXPENSE_PRESET_CATEGORIES + expenses.map { it.category.trim() }.filter { it.isNotBlank() })
            .distinct()
    }

    val filteredExpenses = remember(expenses, selectedCategory) {
        if (selectedCategory == null) expenses
        else expenses.filter { it.category.equals(selectedCategory, ignoreCase = true) }
    }

    val totalExpenseAmount = remember(filteredExpenses) {
        var total = BigDecimal.ZERO
        filteredExpenses.forEach { total = total.add(MoneyUtil.parse(it.amount)) }
        MoneyUtil.toDbString(total)
    }

    val today = DateUtil.todayIso()
    val monthStart = DateUtil.startOfMonthIso(today)
    val thisMonthAmount = remember(expenses, monthStart, today) {
        var total = BigDecimal.ZERO
        expenses.filter { it.expenseDate in monthStart..today }.forEach { total = total.add(MoneyUtil.parse(it.amount)) }
        MoneyUtil.toDbString(total)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ShinyStatCard(
                title = strings.totalExpensesLabel,
                value = MoneyUtil.formatRs(totalExpenseAmount),
                icon = Icons.Filled.ReceiptLong,
                accentColor = c.error,
                isMonospaceValue = true,
                modifier = Modifier.weight(1f).testTag("expenses_total_card")
            )
            ShinyStatCard(
                title = strings.expensesReport,
                value = MoneyUtil.formatRs(thisMonthAmount),
                icon = Icons.Filled.CalendarMonth,
                accentColor = c.warning,
                isMonospaceValue = true,
                modifier = Modifier.weight(1f).testTag("expenses_month_card")
            )
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = {
                editingExpense = null
                showExpenseDialog = true
            },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_expense_button")
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(strings.addExpense)
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = selectedCategory == null,
                    onClick = { selectedCategory = null },
                    label = { Text(strings.categoryFilterAll) }
                )
            }
            items(availableCategories, key = { it }) { cat ->
                FilterChip(
                    selected = selectedCategory.equals(cat, ignoreCase = true),
                    onClick = { selectedCategory = if (selectedCategory.equals(cat, ignoreCase = true)) null else cat },
                    label = { Text(cat) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        if (filteredExpenses.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.noExpensesYet, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                items(filteredExpenses, key = { it.id }) { e ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.card,
                        shadowElevation = c.cardElevation,
                        border = BorderStroke(1.dp, c.border),
                        modifier = Modifier.testTag("expense_card_${e.id}")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                    StatusPill(e.category, c.primaryGlow, c.primaryContainer)
                                    Text(e.expenseDate, style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                                }
                                Text(
                                    MoneyUtil.formatRs(e.amount),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily, fontWeight = FontWeight.Bold),
                                    color = c.error
                                )
                            }
                            if (e.description.isNotBlank()) {
                                Text(e.description, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                            }
                            if (e.receiptNote.isNotBlank()) {
                                Text(e.receiptNote, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (e.syncStatus != "SYNCED") {
                                    StatusPill(e.syncStatus, c.info, c.infoContainer)
                                } else {
                                    Spacer(Modifier.width(1.dp))
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    IconButton(
                                        onClick = {
                                            editingExpense = e
                                            showExpenseDialog = true
                                        },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("edit_expense_${e.id}")
                                    ) {
                                        Icon(Icons.Filled.Edit, contentDescription = strings.editExpense, tint = c.primaryGlow)
                                    }
                                    IconButton(
                                        onClick = { deleteConfirmTarget = e },
                                        modifier = Modifier.minimumInteractiveComponentSize().testTag("delete_expense_${e.id}")
                                    ) {
                                        Icon(Icons.Filled.DeleteOutline, contentDescription = strings.deleteExpense, tint = c.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showExpenseDialog) {
        ExpenseFormDialog(
            existing = editingExpense,
            onDismiss = {
                showExpenseDialog = false
                editingExpense = null
            },
            onSave = { cat, amt, date, desc, receiptNote ->
                onSaveExpense(editingExpense?.id, cat, amt, date, desc, receiptNote)
                showExpenseDialog = false
                editingExpense = null
            }
        )
    }

    deleteConfirmTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            containerColor = c.elevatedCard,
            title = { Text(strings.deleteExpense, color = c.textPrimary) },
            text = { Text("${strings.deleteExpenseConfirm}\n(${target.category} • ${MoneyUtil.formatRs(target.amount)})", color = c.textSecondary) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteExpense(target)
                        deleteConfirmTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.error, contentColor = c.onPrimary),
                    modifier = Modifier.testTag("confirm_delete_expense_btn")
                ) { Text(strings.delete) }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTarget = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
fun PlansScreen(
    plans: List<MembershipPlanEntity>,
    onSavePlan: (existingId: String?, name: String, durationDays: Int, fee: String, description: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    var showPlanDialog by remember { mutableStateOf(false) }
    var editingPlan by remember { mutableStateOf<MembershipPlanEntity?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = { editingPlan = null; showPlanDialog = true },
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_plan_button")
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text(strings.addPlan)
        }
        Spacer(Modifier.height(10.dp))
        if (plans.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(strings.noPlansYet, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                items(plans, key = { it.id }) { plan ->
                    Surface(
                        onClick = { editingPlan = plan; showPlanDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        color = c.card,
                        shadowElevation = c.cardElevation,
                        border = BorderStroke(1.dp, c.border)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(plan.name, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                Text("${plan.durationDays} days", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                if (plan.description.isNotBlank()) {
                                    Text(plan.description, style = MaterialTheme.typography.bodySmall, color = c.textMuted)
                                }
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    MoneyUtil.formatRs(plan.fee),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFamily),
                                    color = c.primaryGlow
                                )
                                if (plan.syncStatus != "SYNCED") {
                                    StatusPill(plan.syncStatus, c.info, c.infoContainer)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPlanDialog) {
        PlanDialog(
            existing = editingPlan,
            onDismiss = { showPlanDialog = false },
            onSave = { name, days, fee, desc ->
                onSavePlan(editingPlan?.id, name, days, fee, desc)
                showPlanDialog = false
            }
        )
    }
}

@Composable
private fun PlanDialog(
    existing: MembershipPlanEntity?,
    onDismiss: () -> Unit,
    onSave: (String, Int, String, String) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var days by remember { mutableStateOf(existing?.durationDays?.toString() ?: "30") }
    var fee by remember { mutableStateOf(existing?.fee ?: "3000.00") }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.elevatedCard,
        title = { Text(if (existing == null) strings.addPlan else "${strings.edit}: ${existing.name}", color = c.textPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.planName) }, singleLine = true)
                OutlinedTextField(
                    value = days,
                    onValueChange = { days = it },
                    label = { Text(strings.durationDays) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
                OutlinedTextField(
                    value = fee,
                    onValueChange = { fee = it },
                    label = { Text(strings.planFee) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(strings.description) })
                if (error != null) Text(error!!, color = c.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val d = days.toIntOrNull()
                if (name.isBlank() || d == null || d <= 0 || !MoneyUtil.isValidNonNegative(fee)) {
                    error = strings.authErrorInvalid
                    return@Button
                }
                onSave(name, d, fee, desc)
            }) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
private fun ExpenseFormDialog(
    existing: ExpenseEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit
) {
    val strings = LocalAppStrings.current
    val c = AppTheme.colors
    var category by remember { mutableStateOf(existing?.category ?: EXPENSE_PRESET_CATEGORIES.first()) }
    var amount by remember { mutableStateOf(existing?.amount ?: "") }
    var date by remember { mutableStateOf(existing?.expenseDate ?: DateUtil.todayIso()) }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var receiptNote by remember { mutableStateOf(existing?.receiptNote ?: "") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.elevatedCard,
        title = { Text(if (existing == null) strings.addExpense else strings.editExpense, color = c.textPrimary) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(EXPENSE_PRESET_CATEGORIES) { preset ->
                        FilterChip(
                            selected = category.equals(preset, ignoreCase = true),
                            onClick = { category = preset },
                            label = { Text(preset) }
                        )
                    }
                }
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text(strings.expenseCategory) },
                    placeholder = { Text(strings.customCategoryHint) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_category_input")
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text(strings.feeAmount) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
                )
                IsoDatePickerField(label = strings.paymentDate, value = date, onDateSelected = { date = it })
                OutlinedTextField(
                    value = desc,
                    onValueChange = { desc = it },
                    label = { Text(strings.description) },
                    modifier = Modifier.fillMaxWidth().testTag("expense_desc_input")
                )
                OutlinedTextField(
                    value = receiptNote,
                    onValueChange = { receiptNote = it },
                    label = { Text(strings.notes) },
                    modifier = Modifier.fillMaxWidth()
                )
                if (err != null) Text(err!!, color = c.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (category.isBlank() || !MoneyUtil.isValidNonNegative(amount) || MoneyUtil.parse(amount) <= BigDecimal.ZERO) {
                        err = strings.authErrorInvalid
                        return@Button
                    }
                    onSave(category, amount, date, desc, receiptNote)
                },
                modifier = Modifier.testTag("save_expense_btn")
            ) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}
