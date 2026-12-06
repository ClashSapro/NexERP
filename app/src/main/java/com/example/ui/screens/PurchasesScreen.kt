package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BusinessSettings
import com.example.model.Employee
import com.example.model.LineItem
import com.example.model.PaymentMethod
import com.example.model.Product
import com.example.model.Purchase
import com.example.model.PurchasePayment
import com.example.model.PurchasePaymentStatus
import com.example.model.PurchaseStatus
import com.example.model.Supplier
import com.example.model.UiState
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpSearchField
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.FilterChipRow
import com.example.ui.components.LoadingCenterPanel
import com.example.ui.components.StatusPill
import com.example.ui.components.TourTargets
import com.example.ui.components.tourTarget
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseCritical
import com.example.util.formatCurrency
import com.example.util.formatDate
import com.example.util.formatDateTime

private enum class PurchaseFilter(val label: String) {
    ALL("All"),
    PENDING("Pending"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled")
}

@Composable
fun PurchasesScreen(
    purchasesState: UiState<List<Purchase>>,
    purchasePaymentsState: UiState<List<PurchasePayment>>,
    suppliersState: UiState<List<Supplier>>,
    productsState: UiState<List<Product>>,
    employeesState: UiState<List<Employee>>,
    settings: BusinessSettings,
    initialPurchaseId: String? = null,
    onCreatePurchase: (Supplier, String, String, List<LineItem>, PurchaseStatus, Double, PaymentMethod, (String) -> Unit) -> Unit,
    onCompletePurchase: (Purchase) -> Unit,
    onRecordPayment: (String, Double, PaymentMethod, String) -> Unit,
    isBusy: Boolean
) {
    val currency = settings.currencySymbol.ifBlank { "₹" }
    val activeRole = settings.resolvedActiveRole

    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(PurchaseFilter.ALL) }
    var showCreatePo by remember { mutableStateOf(false) }
    var selectedPurchase by remember { mutableStateOf<Purchase?>(null) }
    var payingPurchase by remember { mutableStateOf<Purchase?>(null) }

    val purchases = (purchasesState as? UiState.Success)?.data.orEmpty()
    val allPayments = (purchasePaymentsState as? UiState.Success)?.data.orEmpty()
    val suppliers = (suppliersState as? UiState.Success)?.data.orEmpty()
    val products = (productsState as? UiState.Success)?.data.orEmpty()
    val employees = (employeesState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(initialPurchaseId, purchases) {
        if (!initialPurchaseId.isNullOrBlank()) {
            selectedPurchase = purchases.firstOrNull { it.id == initialPurchaseId }
        }
    }

    val filtered = remember(purchases, search, filter) {
        purchases
            .filter { po ->
                val matchesFilter = when (filter) {
                    PurchaseFilter.ALL -> true
                    PurchaseFilter.PENDING -> po.resolvedStatus == PurchaseStatus.PENDING
                    PurchaseFilter.COMPLETED -> po.resolvedStatus == PurchaseStatus.COMPLETED
                    PurchaseFilter.CANCELLED -> po.resolvedStatus == PurchaseStatus.CANCELLED
                }
                val matchesSearch = search.isBlank() ||
                    po.purchaseNumber.contains(search, true) ||
                    po.supplierName.contains(search, true) ||
                    po.employeeName.contains(search, true)
                matchesFilter && matchesSearch
            }
            .sortedByDescending { it.purchaseDate?.seconds ?: it.createdAt?.seconds ?: 0L }
    }

    Scaffold(
        floatingActionButton = {
            if (activeRole.canManagePurchases) {
                ExtendedFloatingActionButton(
                    onClick = { showCreatePo = true },
                    icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    text = { Text("New Purchase") },
                    modifier = Modifier
                        .tourTarget(TourTargets.PURCHASES_NEW_FAB)
                        .testTag("new_purchase_fab")
                )
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ErpSearchField(
                    query = search,
                    onQueryChange = { search = it },
                    placeholder = "Search PO #, supplier, staff...",
                    modifier = Modifier.tourTarget(TourTargets.PURCHASES_SEARCH)
                )
            }
            item {
                FilterChipRow(
                    options = PurchaseFilter.entries.map { it to it.label },
                    selected = filter,
                    onSelect = { filter = it }
                )
            }

            when (purchasesState) {
                is UiState.Loading -> item { LoadingCenterPanel() }
                is UiState.Error -> item { ErrorStateBanner(purchasesState.message) }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.LocalShipping,
                                title = "No Purchase Orders",
                                message = "Create a purchase order to procure stock from suppliers and update inventory upon receipt.",
                                actionLabel = if (activeRole.canManagePurchases) "Create Purchase" else null,
                                onAction = if (activeRole.canManagePurchases) { { showCreatePo = true } } else null
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { po ->
                            ErpCard(
                                onClick = { selectedPurchase = po },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(po.purchaseNumber, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${po.supplierName} • ${po.totalItemUnits} units",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatDate(po.purchaseDate ?: po.createdAt)} • By ${po.employeeName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        StatusPill(
                                            text = po.resolvedStatus.label,
                                            tone = when (po.resolvedStatus) {
                                                PurchaseStatus.COMPLETED -> BadgeTone.SUCCESS
                                                PurchaseStatus.PENDING -> BadgeTone.WARNING
                                                PurchaseStatus.CANCELLED -> BadgeTone.CRITICAL
                                            }
                                        )
                                        StatusPill(
                                            text = "Pay: ${po.resolvedPaymentStatus.label}",
                                            tone = when (po.resolvedPaymentStatus) {
                                                PurchasePaymentStatus.PAID -> BadgeTone.SUCCESS
                                                PurchasePaymentStatus.PARTIAL -> BadgeTone.INFO
                                                PurchasePaymentStatus.PENDING -> BadgeTone.WARNING
                                            }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Cost: ${formatCurrency(po.totalCost, currency)}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    Text("Paid: ${formatCurrency(po.amountPaid, currency)}", style = MaterialTheme.typography.bodySmall, color = EmeraldSuccess)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreatePo) {
        CreatePurchaseDialog(
            suppliers = suppliers,
            products = products,
            employees = employees,
            settings = settings,
            isBusy = isBusy,
            onDismiss = { showCreatePo = false },
            onConfirm = { supplier, empName, empId, items, status, paid, method ->
                onCreatePurchase(supplier, empName, empId, items, status, paid, method) {
                    showCreatePo = false
                }
            }
        )
    }

    selectedPurchase?.let { current ->
        val po = purchases.firstOrNull { it.id == current.id } ?: current
        val poPayments = allPayments.filter { it.purchaseId == po.id }
            .sortedByDescending { it.paidAt?.seconds ?: it.createdAt?.seconds ?: 0L }

        AlertDialog(
            onDismissRequest = { selectedPurchase = null },
            title = { Text(po.purchaseNumber) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Supplier: ${po.supplierName}", fontWeight = FontWeight.SemiBold)
                    Text("Receiving Staff: ${po.employeeName}")
                    Text("Status: ${po.resolvedStatus.label} (${if (po.stockReceived) "Stock Added" else "Awaiting Receipt"})")
                    Text("Date: ${formatDateTime(po.purchaseDate ?: po.createdAt)}")

                    HorizontalDivider()
                    Text("Items", style = MaterialTheme.typography.titleSmall)
                    po.items.forEach { item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${item.productName} (${item.quantity} × ${formatCurrency(item.unitPrice, currency)})", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            Text(formatCurrency(item.lineTotal, currency), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }

                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Cost", fontWeight = FontWeight.Bold)
                        Text(formatCurrency(po.totalCost, currency), fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Paid")
                        Text(formatCurrency(po.amountPaid, currency), color = EmeraldSuccess)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Balance Due")
                        Text(formatCurrency(po.remainingBalance, currency), color = if (po.remainingBalance > 0.01) RoseCritical else EmeraldSuccess)
                    }

                    if (poPayments.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Payment History", style = MaterialTheme.typography.titleSmall)
                        poPayments.forEach { pay ->
                            Text(
                                "${formatDateTime(pay.paidAt ?: pay.createdAt)} • ${pay.resolvedPaymentMethod.label} • ${formatCurrency(pay.amount, currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (activeRole.canManagePurchases && po.resolvedStatus == PurchaseStatus.PENDING && !po.stockReceived) {
                        Button(
                            onClick = { onCompletePurchase(po) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Mark Received & Add Stock")
                        }
                    }
                    if (activeRole.canManagePurchases && po.remainingBalance > 0.01 && po.resolvedStatus != PurchaseStatus.CANCELLED) {
                        Button(
                            onClick = { payingPurchase = po },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Record Supplier Payment")
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedPurchase = null }) { Text("Close") }
            }
        )
    }

    payingPurchase?.let { po ->
        RecordPaymentDialog(
            title = "Pay ${po.purchaseNumber}",
            remainingBalance = po.remainingBalance,
            currencySymbol = currency,
            onDismiss = { payingPurchase = null },
            onSave = { amount, method, notes ->
                onRecordPayment(po.id, amount, method, notes)
                payingPurchase = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreatePurchaseDialog(
    suppliers: List<Supplier>,
    products: List<Product>,
    employees: List<Employee>,
    settings: BusinessSettings,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Supplier, String, String, List<LineItem>, PurchaseStatus, Double, PaymentMethod) -> Unit
) {
    val currency = settings.currencySymbol.ifBlank { "₹" }
    var selectedSupplier by remember(suppliers) { mutableStateOf(suppliers.firstOrNull()) }
    var supExpanded by remember { mutableStateOf(false) }

    val defaultEmp = employees.firstOrNull { it.id == settings.activeEmployeeId } ?: employees.firstOrNull()
    var selectedEmp by remember(employees) { mutableStateOf(defaultEmp) }
    var empExpanded by remember { mutableStateOf(false) }

    var selectedProduct by remember(products) { mutableStateOf(products.firstOrNull()) }
    var prodExpanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("5") }
    var unitCostText by remember(selectedProduct) {
        mutableStateOf(selectedProduct?.purchasePrice?.toString() ?: "")
    }

    val cart = remember { mutableStateListOf<LineItem>() }
    var poStatus by remember { mutableStateOf(PurchaseStatus.COMPLETED) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.BANK_TRANSFER) }
    var amountPaidText by remember { mutableStateOf("") }

    val totalCost = cart.sumOf { it.lineTotal }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Purchase Order") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (suppliers.isEmpty() || products.isEmpty()) {
                    ErrorStateBanner("Add at least one Supplier and one Product first before creating a purchase order.")
                } else {
                    ExposedDropdownMenuBox(expanded = supExpanded, onExpandedChange = { supExpanded = it }) {
                        OutlinedTextField(
                            value = selectedSupplier?.name ?: "Select Supplier",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Supplier*") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = supExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(expanded = supExpanded, onDismissRequest = { supExpanded = false }) {
                            suppliers.forEach { s ->
                                DropdownMenuItem(
                                    text = { Text(s.name) },
                                    onClick = {
                                        selectedSupplier = s
                                        supExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    if (employees.isNotEmpty()) {
                        ExposedDropdownMenuBox(expanded = empExpanded, onExpandedChange = { empExpanded = it }) {
                            OutlinedTextField(
                                value = selectedEmp?.name ?: settings.activeEmployeeName,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Receiving Employee") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = empExpanded) },
                                modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            )
                            ExposedDropdownMenu(expanded = empExpanded, onDismissRequest = { empExpanded = false }) {
                                employees.forEach { emp ->
                                    DropdownMenuItem(
                                        text = { Text("${emp.name} (${emp.resolvedRole.label})") },
                                        onClick = {
                                            selectedEmp = emp
                                            empExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    ExposedDropdownMenuBox(expanded = prodExpanded, onExpandedChange = { prodExpanded = it }) {
                        OutlinedTextField(
                            value = selectedProduct?.name ?: "Select Product",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Product") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = prodExpanded) },
                            modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(expanded = prodExpanded, onDismissRequest = { prodExpanded = false }) {
                            products.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} (Current: ${p.stockQty})") },
                                    onClick = {
                                        selectedProduct = p
                                        unitCostText = p.purchasePrice.toString()
                                        prodExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unitCostText,
                            onValueChange = { unitCostText = it },
                            label = { Text("Unit Cost ($currency)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                        Button(
                            onClick = {
                                val p = selectedProduct ?: return@Button
                                val q = qtyText.toLongOrNull() ?: 0L
                                val cost = unitCostText.toDoubleOrNull() ?: p.purchasePrice
                                if (q > 0 && cost >= 0.0) {
                                    cart.add(LineItem(p.id, p.name, q, cost, q * cost))
                                }
                            }
                        ) { Text("Add") }
                    }

                    cart.forEachIndexed { idx, item ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("${item.productName}: ${item.quantity} × ${formatCurrency(item.unitPrice, currency)} = ${formatCurrency(item.lineTotal, currency)}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = { cart.removeAt(idx) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove item", tint = RoseCritical)
                            }
                        }
                    }

                    HorizontalDivider()
                    Text("Receipt Status (Stock only increases when Completed)", style = MaterialTheme.typography.bodySmall)
                    FilterChipRow(
                        options = listOf(
                            PurchaseStatus.COMPLETED to "Completed (Receive Stock)",
                            PurchaseStatus.PENDING to "Pending Order"
                        ),
                        selected = poStatus,
                        onSelect = { poStatus = it }
                    )

                    FilterChipRow(
                        options = PaymentMethod.entries.map { it to it.label },
                        selected = paymentMethod,
                        onSelect = { paymentMethod = it }
                    )

                    OutlinedTextField(
                        value = amountPaidText,
                        onValueChange = { amountPaidText = it },
                        label = { Text("Amount Paid ($currency) • Total: ${formatCurrency(totalCost, currency)}") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && selectedSupplier != null && cart.isNotEmpty(),
                onClick = {
                    val sup = selectedSupplier ?: return@Button
                    val paid = amountPaidText.toDoubleOrNull() ?: 0.0
                    onConfirm(
                        sup,
                        selectedEmp?.name ?: settings.activeEmployeeName,
                        selectedEmp?.id ?: settings.activeEmployeeId,
                        cart.toList(),
                        poStatus,
                        paid,
                        paymentMethod
                    )
                }
            ) { Text("Create PO") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
