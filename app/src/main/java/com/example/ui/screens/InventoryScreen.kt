package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.Product
import com.example.model.StockStatus
import com.example.model.UiState
import com.example.ui.components.BadgeTone
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpSearchField
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.FilterChipRow
import com.example.ui.components.LoadingCenterPanel
import com.example.ui.components.MetricSummaryCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TourTargets
import com.example.ui.components.tourTarget
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberPending
import com.example.ui.theme.IndigoContainerLight
import com.example.ui.theme.IndigoExecutive
import com.example.util.ExportManager
import com.example.util.formatCurrency
import com.example.util.formatDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets

private enum class StockFilter(val label: String) {
    ALL("All"),
    IN_STOCK("In Stock"),
    LOW_STOCK("Low Stock"),
    OUT_OF_STOCK("Out of Stock")
}

private enum class StockSort(val label: String) {
    QTY_ASC("Qty Low-High"),
    QTY_DESC("Qty High-Low"),
    NAME_ASC("Name A-Z")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryScreen(
    productsState: UiState<List<Product>>,
    currencySymbol: String,
    onExportMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(StockFilter.ALL) }
    var sort by remember { mutableStateOf(StockSort.QTY_ASC) }
    var showSortMenu by remember { mutableStateOf(false) }
    var selectedProduct by remember { mutableStateOf<Product?>(null) }
    var isRefreshing by remember { mutableStateOf(false) }

    val products = (productsState as? UiState.Success)?.data.orEmpty()
    var pendingCsvContent by remember { mutableStateOf<String?>(null) }

    val saveCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        val content = pendingCsvContent
        if (uri != null && content != null) {
            try {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(content.toByteArray(StandardCharsets.UTF_8))
                }
                onExportMessage("Inventory CSV saved successfully")
            } catch (e: Exception) {
                onExportMessage("Failed to save CSV: ${e.localizedMessage}")
            }
        }
        pendingCsvContent = null
    }

    val filtered = remember(products, search, filter, sort) {
        products
            .filter { p ->
                val matchesStatus = when (filter) {
                    StockFilter.ALL -> true
                    StockFilter.IN_STOCK -> p.stockStatus == StockStatus.IN_STOCK
                    StockFilter.LOW_STOCK -> p.stockStatus == StockStatus.LOW_STOCK
                    StockFilter.OUT_OF_STOCK -> p.stockStatus == StockStatus.OUT_OF_STOCK
                }
                val matchesSearch = search.isBlank() ||
                    p.name.contains(search, true) ||
                    p.categoryName.contains(search, true) ||
                    p.sku.contains(search, true)
                matchesStatus && matchesSearch
            }
            .let { list ->
                when (sort) {
                    StockSort.QTY_ASC -> list.sortedBy { it.stockQty }
                    StockSort.QTY_DESC -> list.sortedByDescending { it.stockQty }
                    StockSort.NAME_ASC -> list.sortedBy { it.name.lowercase() }
                }
            }
    }

    val totalCostValuation = remember(products) { products.sumOf { it.stockValuationCost } }
    val alertCount = remember(products) { products.count { it.stockStatus != StockStatus.IN_STOCK } }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = {
            scope.launch {
                isRefreshing = true
                delay(450)
                isRefreshing = false
            }
        },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Valuation & Alerts Header
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tourTarget(TourTargets.INVENTORY_METRICS),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricSummaryCard(
                        title = "Stock Valuation",
                        value = formatCurrency(totalCostValuation, currencySymbol),
                        subtitle = "${products.sumOf { it.stockQty }} total units",
                        icon = Icons.Outlined.Inventory2,
                        accentColor = IndigoExecutive,
                        containerColor = IndigoContainerLight,
                        modifier = Modifier.weight(1f)
                    )
                    MetricSummaryCard(
                        title = "Stock Alerts",
                        value = alertCount.toString(),
                        subtitle = "${products.count { it.stockStatus == StockStatus.OUT_OF_STOCK }} out of stock",
                        icon = Icons.Outlined.WarningAmber,
                        accentColor = AmberPending,
                        containerColor = AmberContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Easy 1-Tap CSV Export Bar (Cross-platform Mac / Android compatible)
            item {
                ErpCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Export Inventory Data (CSV)", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Compatible with Excel, Apple Numbers & Google Sheets",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            enabled = products.isNotEmpty(),
                            onClick = {
                                val csv = ExportManager.buildInventoryCsv(products, currencySymbol)
                                pendingCsvContent = csv
                                saveCsvLauncher.launch("nexerp_inventory_${System.currentTimeMillis()}.csv")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_inventory_csv_button")
                        ) {
                            Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save CSV", maxLines = 1)
                        }
                        Button(
                            enabled = products.isNotEmpty(),
                            onClick = {
                                val csv = ExportManager.buildInventoryCsv(products, currencySymbol)
                                val (_, uri) = ExportManager.writeExportFile(
                                    context,
                                    "exports",
                                    "nexerp_inventory.csv",
                                    csv.toByteArray(StandardCharsets.UTF_8)
                                )
                                ExportManager.shareFileUri(context, uri, "text/csv", "Share Inventory CSV")
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_inventory_csv_button")
                        ) {
                            Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Share CSV", maxLines = 1)
                        }
                    }
                }
            }

            // Search & Sort
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ErpSearchField(
                        query = search,
                        onQueryChange = { search = it },
                        placeholder = "Search stock by product or category...",
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Outlined.Sort, contentDescription = "Sort inventory")
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            StockSort.entries.forEach { opt ->
                                DropdownMenuItem(
                                    text = { Text(opt.label) },
                                    onClick = {
                                        sort = opt
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
            }

            item {
                FilterChipRow(
                    options = StockFilter.entries.map { it to it.label },
                    selected = filter,
                    onSelect = { filter = it }
                )
            }

            when (productsState) {
                is UiState.Loading -> item { LoadingCenterPanel() }
                is UiState.Error -> item { ErrorStateBanner(productsState.message) }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Download,
                                title = "No Matching Inventory Items",
                                message = "Add products or adjust your stock status filter."
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { item ->
                            ErpCard(
                                onClick = { selectedProduct = item },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${item.categoryName} • Updated ${formatDateTime(item.lastStockUpdatedAt ?: item.updatedAt)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    StatusPill(
                                        text = item.stockStatus.label,
                                        tone = when (item.stockStatus) {
                                            StockStatus.IN_STOCK -> BadgeTone.SUCCESS
                                            StockStatus.LOW_STOCK -> BadgeTone.WARNING
                                            StockStatus.OUT_OF_STOCK -> BadgeTone.CRITICAL
                                        }
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Available: ${item.stockQty} ${item.unit} (Min: ${item.reorderLevel})",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "Val: ${formatCurrency(item.stockValuationCost, currencySymbol)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedProduct?.let { p ->
        AlertDialog(
            onDismissRequest = { selectedProduct = null },
            title = { Text(p.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Category: ${p.categoryName}")
                    Text("Available Stock: ${p.stockQty} ${p.unit}")
                    Text("Reorder Threshold: ${p.reorderLevel} ${p.unit}")
                    Text("Status: ${p.stockStatus.label}")
                    Text("Purchase Price: ${formatCurrency(p.purchasePrice, currencySymbol)}")
                    Text("Selling Price: ${formatCurrency(p.sellingPrice, currencySymbol)}")
                    Text("Cost Valuation: ${formatCurrency(p.stockValuationCost, currencySymbol)}")
                    Text("Retail Valuation: ${formatCurrency(p.stockValuationRetail, currencySymbol)}")
                    Text("Last Updated: ${formatDateTime(p.lastStockUpdatedAt ?: p.updatedAt ?: p.createdAt)}")
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Stock quantities adjust atomically via Sales & Purchases to guarantee zero negative inventory.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedProduct = null }) { Text("Close") }
            }
        )
    }
}
