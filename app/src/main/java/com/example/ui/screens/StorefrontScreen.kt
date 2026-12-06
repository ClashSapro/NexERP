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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddLink
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Http
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.OrderSyncStatus
import com.example.model.Product
import com.example.model.StorefrontIntegration
import com.example.model.StorefrontOrder
import com.example.model.StorefrontPlatform
import com.example.model.UiState
import com.example.model.UserRole
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErpCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.FilterChipRow
import com.example.ui.components.LoadingCenterPanel
import com.example.ui.components.StatusPill
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.IndigoContainerLight
import com.example.ui.theme.IndigoExecutive
import com.example.ui.theme.RoseCritical
import com.example.util.formatCurrency
import com.example.util.formatDateTime

private enum class StoreOrderFilter(val label: String) {
    ALL("All"),
    PROCESSED("Synced"),
    PENDING("Pending"),
    FAILED("Attention")
}

@Composable
fun StorefrontScreen(
    currentUserId: String,
    currencySymbol: String,
    activeRole: UserRole,
    integrationsState: UiState<List<StorefrontIntegration>>,
    ordersState: UiState<List<StorefrontOrder>>,
    productsState: UiState<List<Product>>,
    isSyncing: Boolean,
    onSaveIntegration: (StorefrontIntegration) -> Unit,
    onDeleteIntegration: (String) -> Unit,
    onSyncStoreNow: (StorefrontIntegration) -> Unit,
    onRetryOrder: (StorefrontOrder) -> Unit,
    onSubmitOrderJson: (String, StorefrontIntegration?) -> Unit,
    onOpenLinkedInvoice: (String) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val databaseId = remember(context) { context.getString(R.string.firestore_database_id) }

    val integrations = (integrationsState as? UiState.Success)?.data.orEmpty()
        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
    val orders = (ordersState as? UiState.Success)?.data.orEmpty()
        .sortedByDescending { it.orderedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
    val products = (productsState as? UiState.Success)?.data.orEmpty()

    var filter by remember { mutableStateOf(StoreOrderFilter.ALL) }
    var editingIntegration by remember { mutableStateOf<StorefrontIntegration?>(null) }
    var showEditDialog by remember { mutableStateOf(false) }
    var deletingIntegration by remember { mutableStateOf<StorefrontIntegration?>(null) }
    var showDevKit by remember { mutableStateOf(false) }
    var showWebhookPushDialog by remember { mutableStateOf(false) }

    val filteredOrders = remember(orders, filter) {
        when (filter) {
            StoreOrderFilter.ALL -> orders
            StoreOrderFilter.PROCESSED -> orders.filter { it.resolvedSyncStatus == OrderSyncStatus.PROCESSED }
            StoreOrderFilter.PENDING -> orders.filter { it.resolvedSyncStatus == OrderSyncStatus.PENDING }
            StoreOrderFilter.FAILED -> orders.filter { it.resolvedSyncStatus == OrderSyncStatus.FAILED }
        }
    }

    val syncedCount = orders.count { it.resolvedSyncStatus == OrderSyncStatus.PROCESSED }
    val attentionCount = orders.count { it.resolvedSyncStatus == OrderSyncStatus.FAILED }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("storefront_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Overview & Quick Actions
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Website & App Storefront Sync", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Connect your e-commerce website or companion mobile app. Incoming orders automatically deduct inventory and generate sales invoices.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = IndigoContainerLight,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text("${integrations.size}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = IndigoExecutive)
                            Text("Connected Stores", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EmeraldContainer,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text("$syncedCount", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = EmeraldSuccess)
                            Text("Synced Orders", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text(
                                "$attentionCount",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (attentionCount > 0) RoseCritical else MaterialTheme.colorScheme.onSurface
                            )
                            Text("Needs Action", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (activeRole.canManageSettings || activeRole.canManageProducts) {
                        Button(
                            onClick = {
                                editingIntegration = null
                                showEditDialog = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("connect_storefront_button")
                        ) {
                            Icon(Icons.Outlined.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Connect Store", maxLines = 1)
                        }
                    }
                    OutlinedButton(
                        onClick = { showWebhookPushDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("push_order_json_button")
                    ) {
                        Icon(Icons.Outlined.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Push Order JSON", maxLines = 1)
                    }
                }
            }
        }

        // Developer Connection Kit
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.Http, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text("Website & App Integration Guide", style = MaterialTheme.typography.titleSmall)
                    }
                    TextButton(onClick = { showDevKit = !showDevKit }) {
                        Text(if (showDevKit) "Hide" else "Show Setup")
                    }
                }
                if (showDevKit) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Option 1 — Direct Real-Time Cloud Sync (Instant):",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "Write purchases from your website/app backend directly to Firestore collection:\nusers/$currentUserId/storefront_orders\nDatabase ID: $databaseId",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString("users/$currentUserId/storefront_orders"))
                            onMessage("Copied Firestore collection path")
                        }
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Firestore Path")
                    }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Option 2 — REST API Polling:",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "Point Connect Store to your website's GET orders JSON endpoint (e.g., https://yourshop.com/api/orders). Items match NexERP inventory automatically by productId, SKU, or exact product name.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Connected Storefronts List
        item {
            Text("Connected Websites & Apps", style = MaterialTheme.typography.titleMedium)
        }

        when (integrationsState) {
            is UiState.Loading -> item { LoadingCenterPanel() }
            is UiState.Error -> item { ErrorStateBanner(integrationsState.message) }
            is UiState.Success -> {
                if (integrations.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Storefront,
                            title = "No Storefront Connected",
                            message = "Connect your website REST API or enable Direct Cloud Webhook to automatically turn online purchases into invoices and update inventory.",
                            actionLabel = if (activeRole.canManageSettings || activeRole.canManageProducts) "Connect Store" else null,
                            onAction = {
                                editingIntegration = null
                                showEditDialog = true
                            }
                        )
                    }
                } else {
                    items(integrations, key = { it.id }) { store ->
                        ErpCard(modifier = Modifier.fillMaxWidth().testTag("store_card_${store.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(store.storeName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = store.resolvedPlatform.label,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    if (store.endpointUrl.isNotBlank()) {
                                        Text(
                                            text = store.endpointUrl,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                StatusPill(
                                    text = if (store.autoProcessOrders) "Auto-Deduct ON" else "Manual Review",
                                    tone = if (store.autoProcessOrders) BadgeTone.SUCCESS else BadgeTone.WARNING
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Orders synced: ${store.ordersProcessedCount} • Last sync: ${formatDateTime(store.lastSyncedAt)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { onSyncStoreNow(store) },
                                    enabled = !isSyncing
                                ) {
                                    Icon(Icons.Outlined.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sync Now")
                                }
                                Row {
                                    if (activeRole.canManageSettings || activeRole.canManageProducts) {
                                        IconButton(onClick = {
                                            editingIntegration = store
                                            showEditDialog = true
                                        }) {
                                            Icon(Icons.Outlined.Edit, contentDescription = "Edit Store")
                                        }
                                    }
                                    if (activeRole.canDeleteEntities || activeRole.canManageSettings) {
                                        IconButton(onClick = { deletingIntegration = store }) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Disconnect Store", tint = RoseCritical)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Synced External Orders Feed
        item {
            Spacer(Modifier.height(4.dp))
            Text("Incoming Website & App Orders (${orders.size})", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            FilterChipRow(
                options = StoreOrderFilter.entries.map { it to it.label },
                selected = filter,
                onSelect = { filter = it }
            )
        }

        when (ordersState) {
            is UiState.Loading -> item { LoadingCenterPanel() }
            is UiState.Error -> item { ErrorStateBanner(ordersState.message) }
            is UiState.Success -> {
                if (filteredOrders.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Sync,
                            title = "No Synced Orders Yet",
                            message = "When a customer completes a purchase on your connected website or app, it appears here and updates your stock automatically."
                        )
                    }
                } else {
                    items(filteredOrders, key = { it.id }) { order ->
                        ErpCard(
                            onClick = if (order.linkedInvoiceId.isNotBlank()) {
                                { onOpenLinkedInvoice(order.linkedInvoiceId) }
                            } else {
                                null
                            },
                            modifier = Modifier.fillMaxWidth().testTag("store_order_${order.id}")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${order.externalOrderId} • ${order.customerName}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "${order.storeName} • ${order.items.sumOf { it.quantity }} unit(s) • ${formatDateTime(order.orderedAt ?: order.createdAt)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = formatCurrency(order.totalAmount, currencySymbol),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    StatusPill(
                                        text = order.resolvedSyncStatus.label,
                                        tone = when (order.resolvedSyncStatus) {
                                            OrderSyncStatus.PROCESSED -> BadgeTone.SUCCESS
                                            OrderSyncStatus.PENDING -> BadgeTone.WARNING
                                            OrderSyncStatus.FAILED -> BadgeTone.CRITICAL
                                        }
                                    )
                                }
                            }
                            if (order.errorMessage.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = order.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = RoseCritical
                                )
                            }
                            if (order.resolvedSyncStatus == OrderSyncStatus.FAILED) {
                                Spacer(Modifier.height(6.dp))
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    OutlinedButton(onClick = { onRetryOrder(order) }) {
                                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Retry Stock Sync")
                                    }
                                }
                            } else if (order.linkedInvoiceId.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Tap to open auto-generated invoice",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        StorefrontIntegrationDialog(
            initial = editingIntegration,
            onDismiss = { showEditDialog = false },
            onSave = {
                onSaveIntegration(it)
                showEditDialog = false
            }
        )
    }

    if (showWebhookPushDialog) {
        val sampleProduct = products.firstOrNull()
        val defaultJson = remember(sampleProduct) {
            val orderNum = "WEB-${(1000..9999).random()}"
            val sku = sampleProduct?.sku?.ifBlank { sampleProduct.name } ?: "NX-101"
            val prodName = sampleProduct?.name ?: "2D Wireless Barcode Scanner"
            val price = sampleProduct?.sellingPrice ?: 2499.0
            """
            {
              "externalOrderId": "$orderNum",
              "customerName": "Online Buyer",
              "customerPhone": "+91 98000 12345",
              "paymentStatus": "PAID",
              "paymentMethod": "UPI",
              "items": [
                {
                  "sku": "$sku",
                  "productName": "$prodName",
                  "quantity": 1,
                  "unitPrice": $price
                }
              ]
            }
            """.trimIndent()
        }
        PushWebhookOrderDialog(
            defaultJson = defaultJson,
            integrations = integrations,
            onDismiss = { showWebhookPushDialog = false },
            onSubmit = { json, selectedStore ->
                onSubmitOrderJson(json, selectedStore)
                showWebhookPushDialog = false
            }
        )
    }

    deletingIntegration?.let { store ->
        ConfirmActionDialog(
            title = "Disconnect ${store.storeName}?",
            message = "Existing invoices already synced from this storefront will remain untouched.",
            confirmLabel = "Disconnect",
            isDestructive = true,
            onConfirm = {
                onDeleteIntegration(store.id)
                deletingIntegration = null
            },
            onDismiss = { deletingIntegration = null }
        )
    }
}

@Composable
private fun StorefrontIntegrationDialog(
    initial: StorefrontIntegration?,
    onDismiss: () -> Unit,
    onSave: (StorefrontIntegration) -> Unit
) {
    var storeName by remember { mutableStateOf(initial?.storeName.orEmpty()) }
    var platform by remember { mutableStateOf(initial?.resolvedPlatform ?: StorefrontPlatform.CUSTOM_REST) }
    var endpointUrl by remember { mutableStateOf(initial?.endpointUrl.orEmpty()) }
    var apiKeyHeader by remember { mutableStateOf(initial?.apiKeyHeader.orEmpty()) }
    var autoSyncEnabled by remember { mutableStateOf(initial?.autoSyncEnabled ?: true) }
    var autoProcessOrders by remember { mutableStateOf(initial?.autoProcessOrders ?: true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Connect Website / App" else "Edit Storefront") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = storeName,
                    onValueChange = { storeName = it },
                    label = { Text("Storefront / App Name *") },
                    placeholder = { Text("e.g., MyBrand Online Shop") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Platform Type", style = MaterialTheme.typography.labelLarge)
                FilterChipRow(
                    options = StorefrontPlatform.entries.map { it to it.name.replace("_", " ") },
                    selected = platform,
                    onSelect = { platform = it }
                )
                if (platform != StorefrontPlatform.FIRESTORE_WEBHOOK) {
                    OutlinedTextField(
                        value = endpointUrl,
                        onValueChange = { endpointUrl = it },
                        label = { Text("Orders JSON API URL") },
                        placeholder = { Text("https://api.mystore.com/orders") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiKeyHeader,
                        onValueChange = { apiKeyHeader = it },
                        label = { Text("API Key / Bearer Token (Optional)") },
                        placeholder = { Text("Bearer token or X-API-Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                HorizontalDivider()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Background Auto-Poll (30s)", style = MaterialTheme.typography.bodyMedium)
                        Text("Fetch new API orders automatically", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = autoSyncEnabled, onCheckedChange = { autoSyncEnabled = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-Update Inventory & Billing", style = MaterialTheme.typography.bodyMedium)
                        Text("Deduct stock & create invoices immediately", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = autoProcessOrders, onCheckedChange = { autoProcessOrders = it })
                }
            }
        },
        confirmButton = {
            Button(
                enabled = storeName.isNotBlank(),
                onClick = {
                    onSave(
                        (initial ?: StorefrontIntegration()).copy(
                            storeName = storeName.trim(),
                            platform = platform.name,
                            endpointUrl = if (platform == StorefrontPlatform.FIRESTORE_WEBHOOK) "" else endpointUrl.trim(),
                            apiKeyHeader = if (platform == StorefrontPlatform.FIRESTORE_WEBHOOK) "" else apiKeyHeader.trim(),
                            autoSyncEnabled = autoSyncEnabled,
                            autoProcessOrders = autoProcessOrders
                        )
                    )
                }
            ) {
                Text("Save Connection")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun PushWebhookOrderDialog(
    defaultJson: String,
    integrations: List<StorefrontIntegration>,
    onDismiss: () -> Unit,
    onSubmit: (String, StorefrontIntegration?) -> Unit
) {
    var rawJson by remember { mutableStateOf(defaultJson) }
    var selectedStore by remember { mutableStateOf(integrations.firstOrNull()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Push Website / App Order JSON") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Paste an order JSON payload from your website or app webhook. NexERP will match SKUs, deduct stock atomically, and create the invoice.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (integrations.isNotEmpty()) {
                    FilterChipRow(
                        options = integrations.map { it to it.storeName },
                        selected = selectedStore ?: integrations.first(),
                        onSelect = { selectedStore = it }
                    )
                }
                OutlinedTextField(
                    value = rawJson,
                    onValueChange = { rawJson = it },
                    label = { Text("Order JSON Payload") },
                    minLines = 8,
                    maxLines = 14,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                enabled = rawJson.isNotBlank(),
                onClick = { onSubmit(rawJson, selectedStore) }
            ) {
                Text("Sync Order Now")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
