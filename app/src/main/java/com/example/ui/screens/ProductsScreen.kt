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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FloatingActionButton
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
import androidx.compose.runtime.getValue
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
import com.example.model.Category
import com.example.model.Product
import com.example.model.StockStatus
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpSearchField
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.FilterChipRow
import com.example.ui.components.LoadingCenterPanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldSuccess
import com.example.util.formatCurrency
import java.util.Locale

private enum class ProductSort(val label: String) {
    NAME_ASC("Name A-Z"),
    PRICE_LOW("Price Low-High"),
    PRICE_HIGH("Price High-Low")
}

@Composable
fun ProductsScreen(
    productsState: UiState<List<Product>>,
    categoriesState: UiState<List<Category>>,
    currencySymbol: String,
    activeRole: UserRole,
    onSaveProduct: (Product) -> Unit,
    onDeleteProduct: (String) -> Unit,
    onCreateCategory: (String, String) -> Unit,
    onDeleteCategory: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf("ALL") }
    var sortOption by remember { mutableStateOf(ProductSort.NAME_ASC) }
    var showSortMenu by remember { mutableStateOf(false) }

    var editingProduct by remember { mutableStateOf<Product?>(null) }
    var detailProduct by remember { mutableStateOf<Product?>(null) }
    var deletingProduct by remember { mutableStateOf<Product?>(null) }
    var showCategoryManager by remember { mutableStateOf(false) }

    val categories = (categoriesState as? UiState.Success)?.data.orEmpty()
    val products = (productsState as? UiState.Success)?.data.orEmpty()

    val filteredProducts = remember(products, search, selectedCategoryId, sortOption) {
        products
            .filter { p ->
                (selectedCategoryId == "ALL" || p.categoryId == selectedCategoryId) &&
                    (search.isBlank() || p.name.contains(search, true) || p.sku.contains(search, true) || p.categoryName.contains(search, true))
            }
            .let { list ->
                when (sortOption) {
                    ProductSort.NAME_ASC -> list.sortedBy { it.name.lowercase() }
                    ProductSort.PRICE_LOW -> list.sortedBy { it.sellingPrice }
                    ProductSort.PRICE_HIGH -> list.sortedByDescending { it.sellingPrice }
                }
            }
    }

    Scaffold(
        floatingActionButton = {
            if (activeRole.canManageProducts) {
                FloatingActionButton(
                    onClick = { editingProduct = Product() },
                    modifier = Modifier.testTag("add_product_fab")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add Product")
                }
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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ErpSearchField(
                        query = search,
                        onQueryChange = { search = it },
                        placeholder = "Search products, SKU, category...",
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Outlined.Sort, contentDescription = "Sort products")
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            ProductSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text(sort.label) },
                                    onClick = {
                                        sortOption = sort
                                        showSortMenu = false
                                    }
                                )
                            }
                        }
                    }
                    if (activeRole.canManageProducts) {
                        OutlinedButton(onClick = { showCategoryManager = true }) {
                            Icon(Icons.Outlined.Category, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Categories")
                        }
                    }
                }
            }

            item {
                val filterChips = listOf("ALL" to "All (${products.size})") +
                    categories.map { it.id to it.name }
                FilterChipRow(
                    options = filterChips,
                    selected = selectedCategoryId,
                    onSelect = { selectedCategoryId = it }
                )
            }

            when (productsState) {
                is UiState.Loading -> item { LoadingCenterPanel() }
                is UiState.Error -> item { ErrorStateBanner(productsState.message) }
                is UiState.Success -> {
                    if (filteredProducts.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Inventory2,
                                title = "No Products Found",
                                message = if (categories.isEmpty()) "Create a category first, then add products to your catalog." else "Add a product or adjust your search filter.",
                                actionLabel = if (activeRole.canManageProducts) "Add Product" else null,
                                onAction = if (activeRole.canManageProducts) { { editingProduct = Product() } } else null
                            )
                        }
                    } else {
                        items(filteredProducts, key = { it.id }) { product ->
                            ErpCard(
                                onClick = { detailProduct = product },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("product_card_${product.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(product.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "${product.categoryName}${if (product.sku.isNotBlank()) " • ${product.sku}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        text = "${product.stockQty} ${product.unit}",
                                        tone = when (product.stockStatus) {
                                            StockStatus.IN_STOCK -> BadgeTone.SUCCESS
                                            StockStatus.LOW_STOCK -> BadgeTone.WARNING
                                            StockStatus.OUT_OF_STOCK -> BadgeTone.CRITICAL
                                        }
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text("Buy: ${formatCurrency(product.purchasePrice, currencySymbol)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("Sell: ${formatCurrency(product.sellingPrice, currencySymbol)}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = "Margin ${String.format(Locale.US, "%.1f", product.marginPercent)}%",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = EmeraldSuccess
                                        )
                                        Text(
                                            text = "Reorder ≤ ${product.reorderLevel}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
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

    detailProduct?.let { product ->
        AlertDialog(
            onDismissRequest = { detailProduct = null },
            title = { Text(product.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Category: ${product.categoryName}")
                    if (product.sku.isNotBlank()) Text("SKU: ${product.sku}")
                    Text("Purchase Price: ${formatCurrency(product.purchasePrice, currencySymbol)}")
                    Text("Selling Price: ${formatCurrency(product.sellingPrice, currencySymbol)}")
                    Text("Profit / Unit: ${formatCurrency(product.profitPerUnit, currencySymbol)} (${String.format(Locale.US, "%.1f", product.marginPercent)}%)")
                    Text("Available Stock: ${product.stockQty} ${product.unit} (${product.stockStatus.label})")
                    Text("Reorder Threshold: ${product.reorderLevel} ${product.unit}")
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeRole.canDeleteEntities) {
                        TextButton(onClick = {
                            deletingProduct = product
                            detailProduct = null
                        }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    if (activeRole.canManageProducts) {
                        Button(onClick = {
                            editingProduct = product
                            detailProduct = null
                        }) {
                            Icon(Icons.Outlined.Edit, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Edit")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { detailProduct = null }) { Text("Close") }
            }
        )
    }

    editingProduct?.let { product ->
        ProductFormDialog(
            initial = product,
            categories = categories,
            currencySymbol = currencySymbol,
            onDismiss = { editingProduct = null },
            onSave = {
                onSaveProduct(it)
                editingProduct = null
            }
        )
    }

    deletingProduct?.let { product ->
        ConfirmActionDialog(
            title = "Delete Product?",
            message = "Remove '${product.name}' from the product catalog and inventory?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = { onDeleteProduct(product.id) },
            onDismiss = { deletingProduct = null }
        )
    }

    if (showCategoryManager) {
        CategoryManagerDialog(
            categories = categories,
            canDelete = activeRole.canDeleteEntities,
            onCreate = onCreateCategory,
            onDelete = onDeleteCategory,
            onDismiss = { showCategoryManager = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductFormDialog(
    initial: Product,
    categories: List<Category>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var sku by remember { mutableStateOf(initial.sku) }
    var unit by remember { mutableStateOf(initial.unit.ifBlank { "pcs" }) }
    var purchasePrice by remember { mutableStateOf(if (initial.purchasePrice > 0) initial.purchasePrice.toString() else "") }
    var sellingPrice by remember { mutableStateOf(if (initial.sellingPrice > 0) initial.sellingPrice.toString() else "") }
    var stockQty by remember { mutableStateOf(initial.stockQty.toString()) }
    var reorderLevel by remember { mutableStateOf(initial.reorderLevel.toString()) }

    val defaultCat = categories.firstOrNull { it.id == initial.categoryId } ?: categories.firstOrNull()
    var selectedCategory by remember { mutableStateOf(defaultCat) }
    var catExpanded by remember { mutableStateOf(false) }

    val buyVal = purchasePrice.toDoubleOrNull() ?: 0.0
    val sellVal = sellingPrice.toDoubleOrNull() ?: 0.0
    val stockVal = stockQty.toLongOrNull() ?: -1L
    val reorderVal = reorderLevel.toLongOrNull() ?: -1L
    val canSave = name.isNotBlank() && selectedCategory != null && buyVal >= 0 && sellVal >= 0 && stockVal >= 0 && reorderVal >= 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.id.isBlank()) "New Product" else "Edit Product") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Product Name*") }, singleLine = true)
                OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text("SKU / Code") }, singleLine = true)

                if (categories.isEmpty()) {
                    ErrorStateBanner("Create at least one category first before saving a product.")
                } else {
                    ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                        OutlinedTextField(
                            value = selectedCategory?.name ?: "Select Category",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category*") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = catExpanded) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                        )
                        ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                            categories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat.name) },
                                    onClick = {
                                        selectedCategory = cat
                                        catExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = purchasePrice,
                        onValueChange = { purchasePrice = it },
                        label = { Text("Purchase ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellingPrice,
                        onValueChange = { sellingPrice = it },
                        label = { Text("Selling ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stockQty,
                        onValueChange = { stockQty = it },
                        label = { Text(if (initial.id.isBlank()) "Initial Stock" else "Stock Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = reorderLevel,
                        onValueChange = { reorderLevel = it },
                        label = { Text("Reorder Level") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(value = unit, onValueChange = { unit = it }, label = { Text("Unit (e.g. pcs, kg, box)") }, singleLine = true)

                if (sellVal > 0) {
                    val margin = ((sellVal - buyVal) / sellVal) * 100.0
                    Text(
                        text = "Estimated Margin: ${String.format(Locale.US, "%.1f", margin)}% (${formatCurrency(sellVal - buyVal, currencySymbol)} / unit)",
                        style = MaterialTheme.typography.bodySmall,
                        color = EmeraldSuccess
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = canSave,
                onClick = {
                    val cat = selectedCategory ?: return@Button
                    onSave(
                        initial.copy(
                            name = name.trim(),
                            sku = sku.trim(),
                            categoryId = cat.id,
                            categoryName = cat.name,
                            purchasePrice = buyVal,
                            sellingPrice = sellVal,
                            stockQty = stockVal,
                            reorderLevel = reorderVal,
                            unit = unit.trim().ifBlank { "pcs" }
                        )
                    )
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun CategoryManagerDialog(
    categories: List<Category>,
    canDelete: Boolean,
    onCreate: (String, String) -> Unit,
    onDelete: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Product Categories") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("New Category Name") }, singleLine = true)
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (optional)") }, singleLine = true)
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onCreate(name.trim(), desc.trim())
                        name = ""
                        desc = ""
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Add Category")
                }
                HorizontalDivider()
                if (categories.isEmpty()) {
                    Text("No categories created yet.", style = MaterialTheme.typography.bodySmall)
                } else {
                    categories.forEach { cat ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.name, style = MaterialTheme.typography.titleSmall)
                                if (cat.description.isNotBlank()) {
                                    Text(cat.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (canDelete) {
                                IconButton(onClick = { onDelete(cat.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Delete category", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
