package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.BusinessSettings
import com.example.model.DEFAULT_EXPENSE_CATEGORIES
import com.example.model.Expense
import com.example.model.PaymentMethod
import com.example.model.UiState
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpSearchField
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.FilterChipRow
import com.example.ui.components.LoadingCenterPanel
import com.example.ui.components.MetricSummaryCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPending
import com.example.util.formatCurrency
import com.example.util.formatDate
import com.example.util.formatDateTime

private enum class ExpenseDateFilter(val label: String, val days: Long?) {
    ALL("All Time", null),
    TODAY("Today", 1L),
    WEEK("7 Days", 7L),
    MONTH("30 Days", 30L)
}

@Composable
fun ExpensesScreen(
    expensesState: UiState<List<Expense>>,
    settings: BusinessSettings,
    onSaveExpense: (Expense) -> Unit,
    onDeleteExpense: (String) -> Unit
) {
    val currency = settings.currencySymbol.ifBlank { "₹" }
    val activeRole = settings.resolvedActiveRole

    var search by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("ALL") }
    var selectedMethod by remember { mutableStateOf<PaymentMethod?>(null) }
    var dateFilter by remember { mutableStateOf(ExpenseDateFilter.ALL) }

    var editing by remember { mutableStateOf<Expense?>(null) }
    var detail by remember { mutableStateOf<Expense?>(null) }
    var deleting by remember { mutableStateOf<Expense?>(null) }

    val expenses = (expensesState as? UiState.Success)?.data.orEmpty()
    val nowMs = System.currentTimeMillis()

    val filtered = remember(expenses, search, selectedCategory, selectedMethod, dateFilter) {
        expenses
            .filter { exp ->
                val catOk = selectedCategory == "ALL" || exp.category.equals(selectedCategory, true)
                val methodOk = selectedMethod == null || exp.resolvedPaymentMethod == selectedMethod
                val dateMs = (exp.expenseDate ?: exp.createdAt)?.toDate()?.time ?: nowMs
                val dateOk = dateFilter.days == null || (nowMs - dateMs) <= dateFilter.days!! * 86_400_000L
                val searchOk = search.isBlank() ||
                    exp.description.contains(search, true) ||
                    exp.category.contains(search, true) ||
                    exp.employeeName.contains(search, true)
                catOk && methodOk && dateOk && searchOk
            }
            .sortedByDescending { (it.expenseDate ?: it.createdAt)?.seconds ?: 0L }
    }

    val filteredTotal = remember(filtered) { filtered.sumOf { it.amount } }

    Scaffold(
        floatingActionButton = {
            if (activeRole.canManageExpenses) {
                FloatingActionButton(onClick = {
                    editing = Expense(
                        employeeId = settings.activeEmployeeId,
                        employeeName = settings.activeEmployeeName
                    )
                }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Record Expense")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                MetricSummaryCard(
                    title = "Filtered Operational Expenses",
                    value = formatCurrency(filteredTotal, currency),
                    subtitle = "${filtered.size} recorded entries",
                    icon = Icons.Outlined.AccountBalanceWallet,
                    accentColor = AmberPending,
                    containerColor = AmberContainer,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                ErpSearchField(query = search, onQueryChange = { search = it }, placeholder = "Search expenses by description, category...")
            }
            item {
                FilterChipRow(
                    options = ExpenseDateFilter.entries.map { it to it.label },
                    selected = dateFilter,
                    onSelect = { dateFilter = it }
                )
            }
            item {
                val cats = listOf("ALL" to "All Categories") + DEFAULT_EXPENSE_CATEGORIES.map { it to it }
                FilterChipRow(
                    options = cats,
                    selected = selectedCategory,
                    onSelect = { selectedCategory = it }
                )
            }
            item {
                val methods = listOf<Pair<PaymentMethod?, String>>(null to "All Methods") + PaymentMethod.entries.map { it to it.label }
                FilterChipRow(
                    options = methods,
                    selected = selectedMethod,
                    onSelect = { selectedMethod = it }
                )
            }

            when (expensesState) {
                is UiState.Loading -> item { LoadingCenterPanel() }
                is UiState.Error -> item { ErrorStateBanner(expensesState.message) }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.AccountBalanceWallet,
                                title = "No Expenses Found",
                                message = "Record rent, utilities, salaries, or logistics expenses to reflect accurate net cash flow.",
                                actionLabel = if (activeRole.canManageExpenses) "Record Expense" else null,
                                onAction = if (activeRole.canManageExpenses) {
                                    {
                                        editing = Expense(
                                            employeeId = settings.activeEmployeeId,
                                            employeeName = settings.activeEmployeeName
                                        )
                                    }
                                } else null
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { exp ->
                            ErpCard(onClick = { detail = exp }, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                    Column(Modifier.weight(1f)) {
                                        Text(exp.description, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "${exp.category} • ${formatDate(exp.expenseDate ?: exp.createdAt)} • ${exp.employeeName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(formatCurrency(exp.amount, currency), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                        StatusPill(text = exp.resolvedPaymentMethod.label, tone = BadgeTone.NEUTRAL)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    detail?.let { exp ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(exp.category) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Description: ${exp.description}")
                    Text("Amount: ${formatCurrency(exp.amount, currency)}", fontWeight = FontWeight.Bold)
                    Text("Payment Method: ${exp.resolvedPaymentMethod.label}")
                    Text("Recorded By: ${exp.employeeName}")
                    Text("Date: ${formatDateTime(exp.expenseDate ?: exp.createdAt)}")
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeRole.canDeleteEntities) {
                        TextButton(onClick = { deleting = exp; detail = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    if (activeRole.canManageExpenses) {
                        Button(onClick = { editing = exp; detail = null }) {
                            Icon(Icons.Outlined.Edit, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Edit")
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text("Close") } }
        )
    }

    editing?.let { exp ->
        ExpenseFormDialog(
            initial = exp,
            currencySymbol = currency,
            onDismiss = { editing = null },
            onSave = {
                onSaveExpense(it)
                editing = null
            }
        )
    }

    deleting?.let { exp ->
        ConfirmActionDialog(
            title = "Delete Expense?",
            message = "Remove '${exp.description}' (${formatCurrency(exp.amount, currency)})?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = { onDeleteExpense(exp.id) },
            onDismiss = { deleting = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpenseFormDialog(
    initial: Expense,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Expense) -> Unit
) {
    var category by remember { mutableStateOf(initial.category.ifBlank { DEFAULT_EXPENSE_CATEGORIES.first() }) }
    var catExpanded by remember { mutableStateOf(false) }
    var description by remember { mutableStateOf(initial.description) }
    var amountText by remember { mutableStateOf(if (initial.amount > 0) initial.amount.toString() else "") }
    var method by remember { mutableStateOf(initial.resolvedPaymentMethod) }

    val amountVal = amountText.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "Record Expense" else "Edit Expense") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category*") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable)
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        DEFAULT_EXPENSE_CATEGORIES.forEach { c ->
                            DropdownMenuItem(
                                text = { Text(c) },
                                onClick = {
                                    category = c
                                    catExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description*") }, maxLines = 2)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount ($currencySymbol)*") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
                FilterChipRow(
                    options = PaymentMethod.entries.map { it to it.label },
                    selected = method,
                    onSelect = { method = it }
                )
            }
        },
        confirmButton = {
            Button(
                enabled = category.isNotBlank() && description.isNotBlank() && amountVal > 0.0,
                onClick = {
                    onSave(
                        initial.copy(
                            category = category.trim(),
                            description = description.trim(),
                            amount = amountVal,
                            paymentMethod = method.name
                        )
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
