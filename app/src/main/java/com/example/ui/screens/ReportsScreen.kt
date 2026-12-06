package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.BusinessSettings
import com.example.model.Expense
import com.example.model.InvoiceStatus
import com.example.model.Product
import com.example.model.Purchase
import com.example.model.PurchaseStatus
import com.example.model.SalesInvoice
import com.example.model.StockStatus
import com.example.model.UiState
import com.example.ui.components.ErpCard
import com.example.ui.components.FilterChipRow
import com.example.ui.theme.AmberPending
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoExecutive
import com.example.ui.theme.RoseCritical
import com.example.util.ExportManager
import com.example.util.formatCurrency
import java.nio.charset.StandardCharsets

private enum class ReportRange(val label: String, val days: Long?) {
    ALL("All Time", null),
    DAILY("Today", 1L),
    WEEKLY("7 Days", 7L),
    MONTHLY("30 Days", 30L),
    YEARLY("365 Days", 365L)
}

@Composable
fun ReportsScreen(
    invoicesState: UiState<List<SalesInvoice>>,
    purchasesState: UiState<List<Purchase>>,
    expensesState: UiState<List<Expense>>,
    productsState: UiState<List<Product>>,
    settings: BusinessSettings,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val currency = settings.currencySymbol.ifBlank { "₹" }
    var range by remember { mutableStateOf(ReportRange.ALL) }
    var pendingCsv by remember { mutableStateOf<String?>(null) }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingCsv
        if (uri != null && content != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(StandardCharsets.UTF_8)) }
                onMessage("Report CSV saved successfully")
            } catch (e: Exception) {
                onMessage("Failed to save CSV: ${e.localizedMessage}")
            }
        }
        pendingCsv = null
    }

    val nowMs = System.currentTimeMillis()
    fun inRange(ms: Long?): Boolean {
        val d = range.days ?: return true
        val t = ms ?: nowMs
        return (nowMs - t) <= d * 86_400_000L
    }

    val invoices = ((invoicesState as? UiState.Success)?.data.orEmpty())
        .filter { it.resolvedStatus != InvoiceStatus.CANCELLED && inRange((it.invoiceDate ?: it.createdAt)?.toDate()?.time) }
    val purchases = ((purchasesState as? UiState.Success)?.data.orEmpty())
        .filter { it.resolvedStatus != PurchaseStatus.CANCELLED && inRange((it.purchaseDate ?: it.createdAt)?.toDate()?.time) }
    val expenses = ((expensesState as? UiState.Success)?.data.orEmpty())
        .filter { inRange((it.expenseDate ?: it.createdAt)?.toDate()?.time) }
    val products = (productsState as? UiState.Success)?.data.orEmpty()

    val salesBilled = invoices.sumOf { it.totalAmount }
    val salesCollected = invoices.sumOf { it.amountPaid }
    val outstandingReceivables = (salesBilled - salesCollected).coerceAtLeast(0.0)
    val paidInvoicesCount = invoices.count { it.resolvedStatus == InvoiceStatus.PAID }
    val pendingInvoicesCount = invoices.count { it.resolvedStatus == InvoiceStatus.PENDING }

    val totalPurchases = purchases.sumOf { it.totalCost }
    val purchasePayments = purchases.sumOf { it.amountPaid }
    val totalExpenses = expenses.sumOf { it.amount }
    val netCashFlow = salesCollected - purchasePayments - totalExpenses

    val expenseByCategory = expenses.groupBy { it.category }.mapValues { (_, list) -> list.sumOf { it.amount } }
    val expenseByMethod = expenses.groupBy { it.resolvedPaymentMethod.label }.mapValues { (_, list) -> list.sumOf { it.amount } }
    val supplierTotals = purchases.groupBy { it.supplierName }.mapValues { (_, list) -> list.sumOf { it.totalCost } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            FilterChipRow(
                options = ReportRange.entries.map { it to it.label },
                selected = range,
                onSelect = { range = it }
            )
        }

        // Export Actions
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Export Financial & Inventory Reports", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Export complete CSV files compatible with Excel, Mac Numbers, and Google Sheets.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val csv = ExportManager.buildFinancialReportCsv(invoices, purchases, expenses, products, currency)
                            pendingCsv = csv
                            saveCsvLauncher.launch("nexerp_financial_report.csv")
                        },
                        modifier = Modifier.weight(1f).testTag("save_report_csv")
                    ) {
                        Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Save CSV", maxLines = 1)
                    }
                    Button(
                        onClick = {
                            val csv = ExportManager.buildFinancialReportCsv(invoices, purchases, expenses, products, currency)
                            val (_, uri) = ExportManager.writeExportFile(context, "exports", "nexerp_financial_report.csv", csv.toByteArray(StandardCharsets.UTF_8))
                            ExportManager.shareFileUri(context, uri, "text/csv", "Share NexERP Financial Report")
                        },
                        modifier = Modifier.weight(1f).testTag("share_report_csv")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share CSV", maxLines = 1)
                    }
                }
            }
        }

        // Cash Flow Visual Chart
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Cash Flow Comparison (${range.label})", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Cash-basis calculation (Sales Collected − Purchase Payments − Expenses), distinct from accrual accounting profit.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                CashFlowBarChart(
                    salesCollected = salesCollected,
                    purchasePayments = purchasePayments,
                    expenses = totalExpenses,
                    netCashFlow = netCashFlow
                )
                Spacer(Modifier.height(12.dp))
                ReportRow("Sales Cash Collected", formatCurrency(salesCollected, currency), EmeraldSuccess)
                ReportRow("Purchase Payments Out", formatCurrency(purchasePayments, currency), IndigoExecutive)
                ReportRow("Operational Expenses", formatCurrency(totalExpenses, currency), AmberPending)
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                ReportRow(
                    "Net Cash Flow",
                    formatCurrency(netCashFlow, currency),
                    if (netCashFlow >= 0) EmeraldSuccess else RoseCritical,
                    bold = true
                )
            }
        }

        // Sales Report
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Sales Report", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReportRow("Total Sales Billed", formatCurrency(salesBilled, currency))
                ReportRow("Cash Collected", formatCurrency(salesCollected, currency), EmeraldSuccess)
                ReportRow("Outstanding Receivables", formatCurrency(outstandingReceivables, currency), if (outstandingReceivables > 0) RoseCritical else EmeraldSuccess)
                ReportRow("Paid Invoices", paidInvoicesCount.toString())
                ReportRow("Pending Invoices", pendingInvoicesCount.toString())
            }
        }

        // Purchase Report
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Procurement & Supplier Report", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReportRow("Total Purchase Orders", formatCurrency(totalPurchases, currency))
                ReportRow("Payments Disbursed", formatCurrency(purchasePayments, currency))
                if (supplierTotals.isNotEmpty()) {
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text("Supplier Breakdown", style = MaterialTheme.typography.titleSmall)
                    supplierTotals.entries.sortedByDescending { it.value }.forEach { (sup, amt) ->
                        ReportRow(sup, formatCurrency(amt, currency))
                    }
                }
            }
        }

        // Expense Report
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Expense Breakdown", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (expenseByCategory.isEmpty()) {
                    Text("No expenses recorded in this period.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("By Category", style = MaterialTheme.typography.titleSmall)
                    expenseByCategory.entries.sortedByDescending { it.value }.forEach { (cat, amt) ->
                        ReportRow(cat, formatCurrency(amt, currency))
                    }
                    HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    Text("By Payment Method", style = MaterialTheme.typography.titleSmall)
                    expenseByMethod.entries.sortedByDescending { it.value }.forEach { (m, amt) ->
                        ReportRow(m, formatCurrency(amt, currency))
                    }
                }
            }
        }

        // Inventory Report
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Inventory Valuation Report", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ReportRow("Total SKU Count", products.size.toString())
                ReportRow("Total Units in Stock", products.sumOf { it.stockQty }.toString())
                ReportRow("Low Stock SKUs", products.count { it.stockStatus == StockStatus.LOW_STOCK }.toString(), AmberPending)
                ReportRow("Out of Stock SKUs", products.count { it.stockStatus == StockStatus.OUT_OF_STOCK }.toString(), RoseCritical)
                ReportRow("Cost Valuation", formatCurrency(products.sumOf { it.stockValuationCost }, currency))
                ReportRow("Retail Valuation", formatCurrency(products.sumOf { it.stockValuationRetail }, currency), EmeraldSuccess)
            }
        }
    }
}

@Composable
private fun ReportRow(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold),
            color = valueColor
        )
    }
}

@Composable
private fun CashFlowBarChart(
    salesCollected: Double,
    purchasePayments: Double,
    expenses: Double,
    netCashFlow: Double
) {
    val bars = listOf(
        salesCollected to EmeraldSuccess,
        purchasePayments to IndigoExecutive,
        expenses to AmberPending,
        kotlin.math.abs(netCashFlow) to if (netCashFlow >= 0) Color(0xFF0EA5E9) else RoseCritical
    )
    val maxVal = (bars.maxOfOrNull { it.first } ?: 1.0).coerceAtLeast(1.0)

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(110.dp)
    ) {
        val count = bars.size
        val slotWidth = size.width / count
        val barWidth = slotWidth * 0.48f
        val baselineY = size.height - 8f

        bars.forEachIndexed { idx, (value, color) ->
            val ratio = (value / maxVal).toFloat().coerceIn(0.05f, 1f)
            val barHeight = (baselineY - 10f) * ratio
            val x = idx * slotWidth + (slotWidth - barWidth) / 2f
            drawRoundRect(
                color = color,
                topLeft = Offset(x, baselineY - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(12f, 12f)
            )
        }
    }
}
