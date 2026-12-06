package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.Cancel
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.ReceiptLong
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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BusinessSettings
import com.example.model.Customer
import com.example.model.InvoiceStatus
import com.example.model.LineItem
import com.example.model.PaymentMethod
import com.example.model.Product
import com.example.model.SalesInvoice
import com.example.model.SalesPayment
import com.example.model.UiState
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpSearchField
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.FilterChipRow
import com.example.ui.components.LoadingCenterPanel
import com.example.ui.components.PdfInvoicePreviewDialog
import com.example.ui.components.StatusPill
import com.example.ui.components.TourTargets
import com.example.ui.components.tourTarget
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoseCritical
import com.example.util.ExportManager
import com.example.util.formatCurrency
import com.example.util.formatDate
import com.example.util.formatDateTime
import java.io.File

private enum class InvoiceFilter(val label: String) {
    ALL("All"),
    PAID("Paid"),
    PENDING("Pending"),
    CANCELLED("Cancelled")
}

@Composable
fun SalesScreen(
    invoicesState: UiState<List<SalesInvoice>>,
    paymentsState: UiState<List<SalesPayment>>,
    productsState: UiState<List<Product>>,
    customersState: UiState<List<Customer>>,
    settings: BusinessSettings,
    initialInvoiceId: String? = null,
    openNewSaleInitially: Boolean = false,
    onCreateQuickCustomer: (String, String, (Customer) -> Unit) -> Unit,
    onCreateSale: (Customer, List<LineItem>, Double, PaymentMethod, String, (String) -> Unit) -> Unit,
    onRecordPayment: (String, Double, PaymentMethod, String) -> Unit,
    onCancelInvoice: (SalesInvoice) -> Unit,
    onMessage: (String) -> Unit,
    isBusy: Boolean
) {
    val context = LocalContext.current
    val currency = settings.currencySymbol.ifBlank { "₹" }

    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(InvoiceFilter.ALL) }
    var showCreateSale by remember { mutableStateOf(openNewSaleInitially) }
    var selectedInvoice by remember { mutableStateOf<SalesInvoice?>(null) }
    var recordingPaymentFor by remember { mutableStateOf<SalesInvoice?>(null) }
    var cancellingInvoice by remember { mutableStateOf<SalesInvoice?>(null) }

    var pdfPreviewState by remember { mutableStateOf<Triple<SalesInvoice, Pair<File, android.net.Uri>, List<Bitmap>>?>(null) }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { destUri ->
        val file = pdfPreviewState?.second?.first
        if (destUri != null && file != null && file.exists()) {
            try {
                context.contentResolver.openOutputStream(destUri)?.use { out ->
                    file.inputStream().use { it.copyTo(out) }
                }
                onMessage("Invoice PDF saved to device")
            } catch (e: Exception) {
                onMessage("Failed to save PDF: ${e.localizedMessage}")
            }
        }
    }

    val invoices = (invoicesState as? UiState.Success)?.data.orEmpty()
    val allPayments = (paymentsState as? UiState.Success)?.data.orEmpty()
    val products = (productsState as? UiState.Success)?.data.orEmpty()
    val customers = (customersState as? UiState.Success)?.data.orEmpty()

    LaunchedEffect(initialInvoiceId, invoices) {
        if (!initialInvoiceId.isNullOrBlank()) {
            selectedInvoice = invoices.firstOrNull { it.id == initialInvoiceId }
        }
    }

    val filtered = remember(invoices, search, filter) {
        invoices
            .filter { inv ->
                val matchesFilter = when (filter) {
                    InvoiceFilter.ALL -> true
                    InvoiceFilter.PAID -> inv.resolvedStatus == InvoiceStatus.PAID
                    InvoiceFilter.PENDING -> inv.resolvedStatus == InvoiceStatus.PENDING
                    InvoiceFilter.CANCELLED -> inv.resolvedStatus == InvoiceStatus.CANCELLED
                }
                val matchesSearch = search.isBlank() ||
                    inv.invoiceNumber.contains(search, true) ||
                    inv.customerName.contains(search, true) ||
                    inv.customerPhone.contains(search, true)
                matchesFilter && matchesSearch
            }
            .sortedByDescending { it.invoiceDate?.seconds ?: it.createdAt?.seconds ?: 0L }
    }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateSale = true },
                icon = { Icon(Icons.Outlined.AddShoppingCart, contentDescription = null) },
                text = { Text("New Sale") },
                modifier = Modifier
                    .tourTarget(TourTargets.SALES_NEW_FAB)
                    .testTag("new_sale_fab")
            )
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
                    placeholder = "Search invoice #, customer, phone..."
                )
            }
            item {
                FilterChipRow(
                    options = InvoiceFilter.entries.map { it to it.label },
                    selected = filter,
                    onSelect = { filter = it }
                )
            }

            when (invoicesState) {
                is UiState.Loading -> item { LoadingCenterPanel() }
                is UiState.Error -> item { ErrorStateBanner(invoicesState.message) }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.ReceiptLong,
                                title = "No Sales Invoices",
                                message = "Create a new POS sale invoice to bill customers and update inventory atomically.",
                                actionLabel = "Create Sale",
                                onAction = { showCreateSale = true }
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { inv ->
                            ErpCard(
                                onClick = { selectedInvoice = inv },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("invoice_card_${inv.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(inv.invoiceNumber, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${inv.customerName}${if (inv.customerPhone.isNotBlank()) " • ${inv.customerPhone}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${formatDate(inv.invoiceDate ?: inv.createdAt)} • ${inv.resolvedPaymentMethod.label}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        text = inv.resolvedStatus.label,
                                        tone = when (inv.resolvedStatus) {
                                            InvoiceStatus.PAID -> BadgeTone.SUCCESS
                                            InvoiceStatus.PENDING -> BadgeTone.WARNING
                                            InvoiceStatus.CANCELLED -> BadgeTone.CRITICAL
                                        }
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text("Total: ${formatCurrency(inv.totalAmount, currency)}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                        Text("Paid: ${formatCurrency(inv.amountPaid, currency)}", style = MaterialTheme.typography.bodySmall, color = EmeraldSuccess)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Balance", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = formatCurrency(inv.remainingBalance, currency),
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (inv.remainingBalance > 0.01) RoseCritical else EmeraldSuccess
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSale) {
        CreateSaleDialog(
            customers = customers,
            products = products,
            currencySymbol = currency,
            isBusy = isBusy,
            onCreateQuickCustomer = onCreateQuickCustomer,
            onDismiss = { showCreateSale = false },
            onConfirmSale = { customer, items, paid, method, notes ->
                onCreateSale(customer, items, paid, method, notes) {
                    showCreateSale = false
                }
            }
        )
    }

    selectedInvoice?.let { current ->
        // Refresh from live list if updated
        val inv = invoices.firstOrNull { it.id == current.id } ?: current
        val invPayments = allPayments.filter { it.invoiceId == inv.id }
            .sortedByDescending { it.paidAt?.seconds ?: it.createdAt?.seconds ?: 0L }

        AlertDialog(
            onDismissRequest = { selectedInvoice = null },
            title = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(inv.invoiceNumber)
                    StatusPill(
                        text = inv.resolvedStatus.label,
                        tone = when (inv.resolvedStatus) {
                            InvoiceStatus.PAID -> BadgeTone.SUCCESS
                            InvoiceStatus.PENDING -> BadgeTone.WARNING
                            InvoiceStatus.CANCELLED -> BadgeTone.CRITICAL
                        }
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Customer: ${inv.customerName}", fontWeight = FontWeight.SemiBold)
                    if (inv.customerPhone.isNotBlank()) Text("Phone: ${inv.customerPhone}")
                    Text("Staff: ${inv.employeeName}")
                    Text("Date: ${formatDateTime(inv.invoiceDate ?: inv.createdAt)}")
                    Text("Method: ${inv.resolvedPaymentMethod.label}")

                    HorizontalDivider()
                    Text("Line Items", style = MaterialTheme.typography.titleSmall)
                    inv.items.forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "${item.productName} (${item.quantity} × ${formatCurrency(item.unitPrice, currency)})",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Text(formatCurrency(item.lineTotal, currency), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                        }
                    }

                    HorizontalDivider()
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Grand Total", fontWeight = FontWeight.Bold)
                        Text(formatCurrency(inv.totalAmount, currency), fontWeight = FontWeight.Bold)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Amount Paid")
                        Text(formatCurrency(inv.amountPaid, currency), color = EmeraldSuccess)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Balance Due")
                        Text(
                            formatCurrency(inv.remainingBalance, currency),
                            color = if (inv.remainingBalance > 0.01) RoseCritical else EmeraldSuccess,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (invPayments.isNotEmpty()) {
                        HorizontalDivider()
                        Text("Payment History", style = MaterialTheme.typography.titleSmall)
                        invPayments.forEach { pay ->
                            Text(
                                "${formatDateTime(pay.paidAt ?: pay.createdAt)} • ${pay.resolvedPaymentMethod.label} • ${formatCurrency(pay.amount, currency)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = {
                            val filePair = ExportManager.generateInvoicePdf(context, inv, settings, invPayments)
                            val bitmaps = ExportManager.renderPdfPages(filePair.first)
                            pdfPreviewState = Triple(inv, filePair, bitmaps)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("generate_pdf_button")
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Preview / Share / Print PDF")
                    }

                    if (inv.resolvedStatus == InvoiceStatus.PENDING) {
                        Button(
                            onClick = { recordingPaymentFor = inv },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Record Payment")
                        }
                    }

                    if (inv.resolvedStatus != InvoiceStatus.CANCELLED && settings.resolvedActiveRole.canManageInventory) {
                        TextButton(
                            onClick = { cancellingInvoice = inv },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Cancel, contentDescription = null, tint = RoseCritical, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Cancel Invoice & Restore Stock", color = RoseCritical)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedInvoice = null }) { Text("Close") }
            }
        )
    }

    recordingPaymentFor?.let { inv ->
        RecordPaymentDialog(
            title = "Payment for ${inv.invoiceNumber}",
            remainingBalance = inv.remainingBalance,
            currencySymbol = currency,
            onDismiss = { recordingPaymentFor = null },
            onSave = { amount, method, notes ->
                onRecordPayment(inv.id, amount, method, notes)
                recordingPaymentFor = null
            }
        )
    }

    cancellingInvoice?.let { inv ->
        ConfirmActionDialog(
            title = "Cancel Invoice ${inv.invoiceNumber}?",
            message = "This will mark the invoice as Cancelled and atomically restore sold stock back to inventory.",
            confirmLabel = "Cancel Invoice",
            isDestructive = true,
            onConfirm = {
                onCancelInvoice(inv)
                selectedInvoice = null
            },
            onDismiss = { cancellingInvoice = null }
        )
    }

    pdfPreviewState?.let { (inv, filePair, bitmaps) ->
        PdfInvoicePreviewDialog(
            title = "${inv.invoiceNumber}.pdf",
            pages = bitmaps,
            onSaveToDevice = { savePdfLauncher.launch("${inv.invoiceNumber}.pdf") },
            onShare = {
                ExportManager.shareFileUri(context, filePair.second, "application/pdf", "Share Invoice ${inv.invoiceNumber}")
            },
            onPrint = {
                ExportManager.printPdfFile(context, filePair.first, "NexERP_${inv.invoiceNumber}")
            },
            onDismiss = { pdfPreviewState = null }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateSaleDialog(
    customers: List<Customer>,
    products: List<Product>,
    currencySymbol: String,
    isBusy: Boolean,
    onCreateQuickCustomer: (String, String, (Customer) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onConfirmSale: (Customer, List<LineItem>, Double, PaymentMethod, String) -> Unit
) {
    val defaultCustomer = customers.firstOrNull { it.id == "cust_walkin" } ?: customers.firstOrNull()
    var selectedCustomer by remember(customers) { mutableStateOf(defaultCustomer) }
    var custExpanded by remember { mutableStateOf(false) }

    var showQuickCustomer by remember { mutableStateOf(false) }
    var quickName by remember { mutableStateOf("") }
    var quickPhone by remember { mutableStateOf("") }

    val availableProducts = remember(products) { products.filter { it.stockQty > 0 }.sortedBy { it.name } }
    var selectedProduct by remember(availableProducts) { mutableStateOf(availableProducts.firstOrNull()) }
    var prodExpanded by remember { mutableStateOf(false) }
    var qtyText by remember { mutableStateOf("1") }

    val cartItems = remember { mutableStateListOf<LineItem>() }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var payMode by remember { mutableStateOf("PAID_FULL") } // PAID_FULL, PARTIAL, PENDING
    var partialAmountText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val grandTotal = cartItems.sumOf { it.lineTotal }
    val amountToPay = when (payMode) {
        "PAID_FULL" -> grandTotal
        "PARTIAL" -> (partialAmountText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, grandTotal)
        else -> 0.0
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Sales Invoice") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                localError?.let { ErrorStateBanner(it) }

                // Customer Selector + Quick Add
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ExposedDropdownMenuBox(
                        expanded = custExpanded,
                        onExpandedChange = { custExpanded = it },
                        modifier = Modifier.weight(1f)
                    ) {
                        OutlinedTextField(
                            value = selectedCustomer?.name ?: "Walk-in Customer",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Customer") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = custExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(expanded = custExpanded, onDismissRequest = { custExpanded = false }) {
                            customers.forEach { c ->
                                DropdownMenuItem(
                                    text = { Text("${c.name}${if (c.phone.isNotBlank()) " (${c.phone})" else ""}") },
                                    onClick = {
                                        selectedCustomer = c
                                        custExpanded = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(onClick = { showQuickCustomer = !showQuickCustomer }) {
                        Icon(Icons.Outlined.Add, contentDescription = "Quick add customer")
                    }
                }

                if (showQuickCustomer) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(value = quickName, onValueChange = { quickName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = quickPhone, onValueChange = { quickPhone = it }, label = { Text("Phone") }, singleLine = true, modifier = Modifier.weight(1f))
                        TextButton(
                            enabled = quickName.isNotBlank(),
                            onClick = {
                                onCreateQuickCustomer(quickName.trim(), quickPhone.trim()) { created ->
                                    selectedCustomer = created
                                    quickName = ""
                                    quickPhone = ""
                                    showQuickCustomer = false
                                }
                            }
                        ) { Text("Add") }
                    }
                }

                HorizontalDivider()
                Text("Add Products", style = MaterialTheme.typography.titleSmall)

                if (availableProducts.isEmpty()) {
                    ErrorStateBanner("No in-stock products available to sell. Replenish inventory via Purchases or Products.")
                } else {
                    ExposedDropdownMenuBox(expanded = prodExpanded, onExpandedChange = { prodExpanded = it }) {
                        OutlinedTextField(
                            value = selectedProduct?.let { "${it.name} (Stock: ${it.stockQty} • ${formatCurrency(it.sellingPrice, currencySymbol)})" } ?: "Select Product",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Product") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = prodExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(expanded = prodExpanded, onDismissRequest = { prodExpanded = false }) {
                            availableProducts.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} — ${p.stockQty} ${p.unit} • ${formatCurrency(p.sellingPrice, currencySymbol)}") },
                                    onClick = {
                                        selectedProduct = p
                                        prodExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = qtyText,
                            onValueChange = { qtyText = it },
                            label = { Text("Qty") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val prod = selectedProduct ?: return@Button
                                val qty = qtyText.toLongOrNull() ?: 0L
                                if (qty <= 0L) {
                                    localError = "Quantity must be at least 1"
                                    return@Button
                                }
                                val existingIdx = cartItems.indexOfFirst { it.productId == prod.id }
                                val existingQty = if (existingIdx >= 0) cartItems[existingIdx].quantity else 0L
                                if (existingQty + qty > prod.stockQty) {
                                    localError = "Insufficient stock for ${prod.name}. Available: ${prod.stockQty}"
                                    return@Button
                                }
                                localError = null
                                val newQty = existingQty + qty
                                val line = LineItem(
                                    productId = prod.id,
                                    productName = prod.name,
                                    quantity = newQty,
                                    unitPrice = prod.sellingPrice,
                                    lineTotal = newQty * prod.sellingPrice
                                )
                                if (existingIdx >= 0) cartItems[existingIdx] = line else cartItems.add(line)
                                qtyText = "1"
                            }
                        ) {
                            Text("Add Item")
                        }
                    }
                }

                // Cart items
                if (cartItems.isNotEmpty()) {
                    HorizontalDivider()
                    cartItems.forEachIndexed { idx, line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(line.productName, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                                Text("${line.quantity} × ${formatCurrency(line.unitPrice, currencySymbol)} = ${formatCurrency(line.lineTotal, currencySymbol)}", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { cartItems.removeAt(idx) }) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Remove item", tint = RoseCritical)
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Payment", style = MaterialTheme.typography.titleSmall)
                FilterChipRow(
                    options = PaymentMethod.entries.map { it to it.label },
                    selected = paymentMethod,
                    onSelect = { paymentMethod = it }
                )
                FilterChipRow(
                    options = listOf(
                        "PAID_FULL" to "Paid Full",
                        "PARTIAL" to "Partial",
                        "PENDING" to "Pay Later"
                    ),
                    selected = payMode,
                    onSelect = { payMode = it }
                )

                if (payMode == "PARTIAL") {
                    OutlinedTextField(
                        value = partialAmountText,
                        onValueChange = { partialAmountText = it },
                        label = { Text("Amount Paid Now ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Invoice Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Grand Total: ${formatCurrency(grandTotal, currencySymbol)}  •  Paying Now: ${formatCurrency(amountToPay, currencySymbol)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !isBusy && cartItems.isNotEmpty() && selectedCustomer != null,
                onClick = {
                    val cust = selectedCustomer ?: Customer(id = "cust_walkin", name = "Walk-in Customer")
                    onConfirmSale(cust, cartItems.toList(), amountToPay, paymentMethod, notes.trim())
                },
                modifier = Modifier.testTag("confirm_create_sale_button")
            ) {
                Text("Confirm Sale")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun RecordPaymentDialog(
    title: String,
    remainingBalance: Double,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Double, PaymentMethod, String) -> Unit
) {
    var amountText by remember { mutableStateOf(remainingBalance.toString()) }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var notes by remember { mutableStateOf("") }
    val amount = amountText.toDoubleOrNull() ?: 0.0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Outstanding Balance: ${formatCurrency(remainingBalance, currencySymbol)}", fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Payment Amount ($currencySymbol)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                FilterChipRow(
                    options = PaymentMethod.entries.map { it to it.label },
                    selected = method,
                    onSelect = { method = it }
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Reference / Notes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = amount > 0.0,
                onClick = { onSave(amount, method, notes.trim()) }
            ) {
                Text("Record Payment")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
