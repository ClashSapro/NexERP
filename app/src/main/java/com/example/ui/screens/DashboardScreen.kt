package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.AddShoppingCart
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PendingActions
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.BusinessSettings
import com.example.model.DashboardMetrics
import com.example.model.InvoiceStatus
import com.example.model.Product
import com.example.model.SalesInvoice
import com.example.model.StockStatus
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErpCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.LoadingCenterPanel
import com.example.ui.components.MetricSummaryCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TourTargets
import com.example.ui.components.tourTarget
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPending
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoContainerLight
import com.example.ui.theme.IndigoExecutive
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyMidnight
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.RoseCritical
import com.example.util.formatCompactCurrency
import com.example.util.formatCurrency
import com.example.util.formatDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    metrics: DashboardMetrics,
    settings: BusinessSettings,
    productsState: UiState<List<Product>>,
    invoicesState: UiState<List<SalesInvoice>>,
    onNavigateToNewSale: () -> Unit,
    onNavigateToInvoice: (String) -> Unit,
    onNavigateToInventory: () -> Unit,
    onNavigateToReports: () -> Unit,
    onNavigateToStorefront: () -> Unit,
    onSeedSampleData: () -> Unit,
    isBusy: Boolean
) {
    val currency = settings.currencySymbol.ifBlank { "₹" }
    val products = (productsState as? UiState.Success)?.data.orEmpty()
    val invoices = (invoicesState as? UiState.Success)?.data.orEmpty()
    val alertProducts = remember(products) {
        products.filter { it.stockStatus != StockStatus.IN_STOCK }
            .sortedBy { it.stockQty }
    }
    val recentInvoices = remember(invoices) {
        invoices.sortedByDescending { it.invoiceDate?.seconds ?: it.createdAt?.seconds ?: 0L }
            .take(6)
    }

    var isRefreshing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            scope.launch {
                isRefreshing = true
                delay(500)
                isRefreshing = false
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .testTag("dashboard_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Executive Net Cash Banner
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tourTarget(TourTargets.DASHBOARD_BANNER)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.linearGradient(listOf(NavyMidnight, NavyDeep, IndigoExecutive))
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = settings.businessName.ifBlank { "NexERP Workspace" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Net Cash Profit (Cash Basis)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.72f)
                                )
                            }
                            StatusPill(
                                text = settings.resolvedActiveRole.label,
                                tone = BadgeTone.INFO
                            )
                        }

                        Text(
                            text = formatCurrency(metrics.netCashProfit, currency),
                            style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                        Text(
                            text = "Sales Collected − Purchase Payments − Expenses",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.75f)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onNavigateToNewSale,
                                modifier = Modifier
                                    .weight(1f)
                                    .tourTarget(TourTargets.DASHBOARD_NEW_SALE)
                                    .testTag("dashboard_new_sale_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Outlined.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("New POS Sale", maxLines = 1)
                            }
                            if (settings.resolvedActiveRole.canViewReports) {
                                OutlinedButton(
                                    onClick = onNavigateToReports,
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                        contentColor = Color.White
                                    )
                                ) {
                                    Icon(Icons.AutoMirrored.Outlined.TrendingUp, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Analytics", maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }

            // Website & Storefront Quick Connector
            item {
                ErpCard(
                    onClick = onNavigateToStorefront,
                    modifier = Modifier
                        .fillMaxWidth()
                        .tourTarget(TourTargets.DASHBOARD_STOREFRONT)
                        .testTag("dashboard_storefront_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Storefront,
                                contentDescription = null,
                                tint = IndigoExecutive,
                                modifier = Modifier.size(24.dp)
                            )
                            Column {
                                Text("Online Store & Website Sync", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Connect your website or app to auto-deduct stock & bill orders",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        TextButton(onClick = onNavigateToStorefront) {
                            Text("Open")
                        }
                    }
                }
            }

            // Starter Seed Prompt if business is completely empty
            if (productsState is UiState.Success && products.isEmpty() && invoices.isEmpty() && settings.resolvedActiveRole == UserRole.ADMIN) {
                item {
                    ErpCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Quick Start Your ERP Workspace", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Your cloud database is active and ready. Load a realistic starter dataset (products, categories, staff, customers, suppliers, invoices & expenses) or start adding your own records.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = onSeedSampleData,
                            enabled = !isBusy,
                            modifier = Modifier.testTag("seed_sample_data_button")
                        ) {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Load Sample Store Data")
                        }
                    }
                }
            }

            if (productsState is UiState.Error) {
                item { ErrorStateBanner(productsState.message) }
            }
            if (invoicesState is UiState.Error) {
                item { ErrorStateBanner(invoicesState.message) }
            }
            if (productsState is UiState.Loading) {
                item { LoadingCenterPanel() }
            }

            // 4 Core Financial Summary Cards (2x2 grid)
            item {
                Text("Financial Summary", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricSummaryCard(
                            title = "Sales Paid",
                            value = formatCompactCurrency(metrics.totalSalesPaid, currency),
                            subtitle = "Receivables: ${formatCompactCurrency(metrics.outstandingReceivables, currency)}",
                            icon = Icons.Outlined.Payments,
                            accentColor = EmeraldSuccess,
                            containerColor = EmeraldContainer,
                            modifier = Modifier.weight(1f)
                        )
                        MetricSummaryCard(
                            title = "Procurement",
                            value = formatCompactCurrency(metrics.totalProcurementCost, currency),
                            subtitle = "Purchase payments",
                            icon = Icons.Outlined.LocalShipping,
                            accentColor = IndigoExecutive,
                            containerColor = IndigoContainerLight,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MetricSummaryCard(
                            title = "Expenses",
                            value = formatCompactCurrency(metrics.totalOperationalExpenses, currency),
                            subtitle = "Operating overhead",
                            icon = Icons.Outlined.AccountBalanceWallet,
                            accentColor = AmberPending,
                            containerColor = AmberContainer,
                            modifier = Modifier.weight(1f)
                        )
                        MetricSummaryCard(
                            title = "Inventory Value",
                            value = formatCompactCurrency(metrics.inventoryCostValuation, currency),
                            subtitle = "Retail: ${formatCompactCurrency(metrics.inventoryRetailValuation, currency)}",
                            icon = Icons.Outlined.Inventory2,
                            accentColor = IndigoExecutive,
                            containerColor = IndigoContainerLight,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Operational Statistics Grid
            item {
                Text("Operational Snapshot", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                ErpCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatMiniItem(Icons.Outlined.People, metrics.registeredCustomers.toString(), "Customers", Modifier.weight(1f))
                        StatMiniItem(Icons.Outlined.Inventory2, metrics.totalProducts.toString(), "Products", Modifier.weight(1f))
                        StatMiniItem(Icons.Outlined.PendingActions, metrics.pendingInvoicesCount.toString(), "Pending Inv.", Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        StatMiniItem(
                            Icons.Outlined.WarningAmber,
                            (metrics.lowStockCount + metrics.outOfStockCount).toString(),
                            "Stock Alerts",
                            Modifier.weight(1f),
                            highlightColor = if (metrics.outOfStockCount > 0) RoseCritical else if (metrics.lowStockCount > 0) AmberPending else EmeraldSuccess
                        )
                        StatMiniItem(Icons.Outlined.Badge, metrics.totalEmployees.toString(), "Employees", Modifier.weight(1f))
                        StatMiniItem(Icons.Outlined.ReceiptLong, invoices.size.toString(), "Total Sales", Modifier.weight(1f))
                    }
                }
            }

            // Low-Stock & Out-of-Stock Alerts
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Stock Alerts (${alertProducts.size})", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = onNavigateToInventory) {
                        Text("View Inventory")
                    }
                }
            }

            if (alertProducts.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.Inventory2,
                        title = "All Stock Levels Healthy",
                        message = "No products are currently at or below their reorder threshold."
                    )
                }
            } else {
                items(alertProducts.take(5), key = { "alert_${it.id}" }) { product ->
                    val isZero = product.stockStatus == StockStatus.OUT_OF_STOCK
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isZero) RoseContainer.copy(alpha = 0.55f) else AmberContainer.copy(alpha = 0.55f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onNavigateToInventory)
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = product.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Stock: ${product.stockQty} ${product.unit} • Reorder at: ${product.reorderLevel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                text = product.stockStatus.label,
                                tone = if (isZero) BadgeTone.CRITICAL else BadgeTone.WARNING
                            )
                        }
                    }
                }
            }

            // Recent Sales Invoices
            item {
                Spacer(Modifier.height(4.dp))
                Text("Recent Sales", style = MaterialTheme.typography.titleMedium)
            }

            if (recentInvoices.isEmpty()) {
                item {
                    EmptyStatePanel(
                        icon = Icons.Outlined.ReceiptLong,
                        title = "No Sales Invoices Yet",
                        message = "Create your first POS invoice to track real-time cash flow and inventory.",
                        actionLabel = "Create Sale",
                        onAction = onNavigateToNewSale
                    )
                }
            } else {
                items(recentInvoices, key = { "recent_${it.id}" }) { inv ->
                    ErpCard(
                        onClick = { onNavigateToInvoice(inv.id) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("recent_invoice_${inv.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(inv.invoiceNumber, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${inv.customerName} • ${formatDate(inv.invoiceDate ?: inv.createdAt)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = formatCurrency(inv.totalAmount, currency),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Spacer(Modifier.height(4.dp))
                                StatusPill(
                                    text = inv.resolvedStatus.label,
                                    tone = when (inv.resolvedStatus) {
                                        InvoiceStatus.PAID -> BadgeTone.SUCCESS
                                        InvoiceStatus.PENDING -> BadgeTone.WARNING
                                        InvoiceStatus.CANCELLED -> BadgeTone.CRITICAL
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    highlightColor: Color? = null
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = highlightColor ?: MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = highlightColor ?: MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
