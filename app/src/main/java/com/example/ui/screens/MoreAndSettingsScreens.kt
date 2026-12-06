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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Factory
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AuditLog
import com.example.model.BusinessSettings
import com.example.model.ErpNotification
import com.example.model.NotificationType
import com.example.model.ThemeMode
import com.example.model.UiState
import com.example.model.UserRole
import com.example.model.VerificationStatus
import com.example.ui.components.BadgeTone
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErpCard
import com.example.ui.components.ErrorStateBanner
import com.example.ui.components.FilterChipRow
import com.example.ui.components.LocalTourController
import com.example.ui.components.LoadingCenterPanel
import com.example.ui.components.StatusPill
import com.example.ui.components.TourTargets
import com.example.ui.components.tourTarget
import com.example.ui.theme.RoseCritical
import com.example.util.formatDateTime

@Composable
fun MoreHubScreen(
    activeRole: UserRole,
    unreadNotifications: Int,
    onNavigateProducts: () -> Unit,
    onNavigateCustomers: () -> Unit,
    onNavigateSuppliers: () -> Unit,
    onNavigateEmployees: () -> Unit,
    onNavigateExpenses: () -> Unit,
    onNavigateReports: () -> Unit,
    onNavigateStorefront: () -> Unit,
    onNavigateNotifications: () -> Unit,
    onNavigateSettings: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .tourTarget(TourTargets.MORE_MODULES_LIST),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Business Modules", style = MaterialTheme.typography.titleMedium)
        }
        item {
            MoreMenuItem(Icons.Outlined.Storefront, "Online Store & Website Sync", "Connect website/app & auto-update stock on sales", onNavigateStorefront, "more_storefront")
        }
        item {
            MoreMenuItem(Icons.Outlined.Category, "Products & Categories", "Catalog, pricing, margins & reorder rules", onNavigateProducts, "more_products")
        }
        item {
            MoreMenuItem(Icons.Outlined.People, "Customers", "Directory, spending totals & order history", onNavigateCustomers, "more_customers")
        }
        if (activeRole.canManageSuppliers) {
            item {
                MoreMenuItem(Icons.Outlined.Factory, "Suppliers", "Vendor directory & procurement history", onNavigateSuppliers, "more_suppliers")
            }
        }
        item {
            MoreMenuItem(Icons.Outlined.Badge, "Employees & Roles", "Team roster, roles & permissions", onNavigateEmployees, "more_employees")
        }
        if (activeRole.canManageExpenses) {
            item {
                MoreMenuItem(Icons.Outlined.AccountBalanceWallet, "Expenses", "Rent, utilities, salaries & overheads", onNavigateExpenses, "more_expenses")
            }
        }
        if (activeRole.canViewReports) {
            item {
                MoreMenuItem(Icons.AutoMirrored.Outlined.TrendingUp, "Financial Reports & CSV", "Cash flow, sales, inventory valuation & CSV exports", onNavigateReports, "more_reports")
            }
        }
        item {
            MoreMenuItem(
                Icons.Outlined.Notifications,
                "Notifications & Alerts",
                if (unreadNotifications > 0) "$unreadNotifications unread operational alerts" else "All alerts reviewed",
                onNavigateNotifications,
                "more_notifications"
            )
        }
        item {
            MoreMenuItem(Icons.Outlined.Settings, "Settings & Audit Log", "Business profile, ₹ currency, dark mode, RBAC & logout", onNavigateSettings, "more_settings")
        }
    }
}

@Composable
private fun MoreMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    tag: String
) {
    ErpCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag(tag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun NotificationsScreen(
    notificationsState: UiState<List<ErpNotification>>,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: (List<String>) -> Unit
) {
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
        .sortedByDescending { it.createdAt?.seconds ?: 0L }
    val unreadIds = notifications.filter { !it.read }.map { it.id }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (unreadIds.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { onMarkAllRead(unreadIds) }) {
                        Icon(Icons.Outlined.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Mark all read (${unreadIds.size})")
                    }
                }
            }
        }
        when (notificationsState) {
            is UiState.Loading -> item { LoadingCenterPanel() }
            is UiState.Error -> item { ErrorStateBanner(notificationsState.message) }
            is UiState.Success -> {
                if (notifications.isEmpty()) {
                    item {
                        EmptyStatePanel(
                            icon = Icons.Outlined.Notifications,
                            title = "No Alerts Yet",
                            message = "Low stock, out of stock, new sales, and completed purchases will appear here."
                        )
                    }
                } else {
                    items(notifications, key = { it.id }) { n ->
                        ErpCard(
                            onClick = { if (!n.read) onMarkRead(n.id) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = n.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (!n.read) FontWeight.Bold else FontWeight.Medium
                                        )
                                    )
                                    Spacer(Modifier.height(2.dp))
                                    Text(n.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.height(4.dp))
                                    Text(formatDateTime(n.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(
                                    text = if (!n.read) "New" else n.resolvedType.label,
                                    tone = when (n.resolvedType) {
                                        NotificationType.OUT_OF_STOCK -> BadgeTone.CRITICAL
                                        NotificationType.LOW_STOCK, NotificationType.PENDING_PAYMENT -> BadgeTone.WARNING
                                        NotificationType.NEW_SALE, NotificationType.PURCHASE_COMPLETED -> BadgeTone.SUCCESS
                                        NotificationType.SYSTEM -> BadgeTone.INFO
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
fun SettingsScreen(
    settings: BusinessSettings,
    userEmail: String,
    userName: String,
    auditLogsState: UiState<List<AuditLog>>,
    onSaveSettings: (BusinessSettings) -> Unit,
    onSwitchRole: (UserRole) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onSeedSampleData: () -> Unit,
    onOpenFeatureHelp: () -> Unit,
    onReplayWalkthrough: () -> Unit,
    onOpenCompanyVerification: () -> Unit,
    onOpenStartupAdvisor: () -> Unit,
    onSignOut: () -> Unit
) {
    var businessName by remember(settings.businessName) { mutableStateOf(settings.businessName) }
    var businessAddress by remember(settings.businessAddress) { mutableStateOf(settings.businessAddress) }
    var businessPhone by remember(settings.businessPhone) { mutableStateOf(settings.businessPhone) }
    var businessEmail by remember(settings.businessEmail) { mutableStateOf(settings.businessEmail) }
    var currencySymbol by remember(settings.currencySymbol) { mutableStateOf(settings.currencySymbol.ifBlank { "₹" }) }
    var invoicePrefix by remember(settings.invoicePrefix) { mutableStateOf(settings.invoicePrefix.ifBlank { "INV-" }) }
    var purchasePrefix by remember(settings.purchasePrefix) { mutableStateOf(settings.purchasePrefix.ifBlank { "PO-" }) }
    var lowStockAlerts by remember(settings.lowStockAlertsEnabled) { mutableStateOf(settings.lowStockAlertsEnabled) }

    var showSignOutConfirm by remember { mutableStateOf(false) }
    val auditLogs = (auditLogsState as? UiState.Success)?.data.orEmpty()
        .sortedByDescending { it.createdAt?.seconds ?: 0L }
        .take(12)

    val listState = rememberLazyListState()
    val tourController = LocalTourController.current
    LaunchedEffect(tourController?.isActive, tourController?.currentStepIndex) {
        if (tourController?.isActive == true && tourController.currentStep.targetId == TourTargets.SETTINGS_HELP_CARD) {
            listState.animateScrollToItem(1)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // User Profile & Active Role
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Signed-in Account", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(userName.ifBlank { "NexERP User" }, style = MaterialTheme.typography.titleSmall)
                Text(userEmail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Text("Active Operator Role", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                FilterChipRow(
                    options = UserRole.entries.map { it to it.label },
                    selected = settings.resolvedActiveRole,
                    onSelect = onSwitchRole
                )
            }
        }

        // Feature Guide, Walkthrough & Company Verification
        item {
            ErpCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .tourTarget(TourTargets.SETTINGS_HELP_CARD)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Help Guide & Company Status", style = MaterialTheme.typography.titleMedium)
                    StatusPill(
                        text = settings.resolvedVerificationStatus.label,
                        tone = when (settings.resolvedVerificationStatus) {
                            VerificationStatus.VERIFIED -> BadgeTone.SUCCESS
                            VerificationStatus.NEW_VENTURE_ADVISORY -> BadgeTone.INFO
                            VerificationStatus.UNVERIFIED -> BadgeTone.WARNING
                        }
                    )
                }
                if (settings.registrationNumber.isNotBlank() || settings.taxId.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Reg/GSTIN: ${settings.registrationNumber.ifBlank { "—" }} • Tax ID: ${settings.taxId.ifBlank { "—" }}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onOpenFeatureHelp,
                    modifier = Modifier.fillMaxWidth().testTag("settings_feature_help_button")
                ) {
                    Icon(Icons.Outlined.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Feature Help & How-To Guide")
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onReplayWalkthrough,
                        modifier = Modifier.weight(1f).testTag("settings_replay_tour_button")
                    ) {
                        Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("App Tour", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenStartupAdvisor,
                        modifier = Modifier.weight(1f).testTag("settings_startup_advice_button")
                    ) {
                        Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Expert Advice", maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenCompanyVerification,
                    modifier = Modifier.fillMaxWidth().testTag("settings_verify_company_button")
                ) {
                    Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Verify / Update Company Registration")
                }
            }
        }

        // Theme Selection
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Appearance", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                FilterChipRow(
                    options = ThemeMode.entries.map { it to it.label },
                    selected = settings.resolvedThemeMode,
                    onSelect = onThemeChange
                )
            }
        }

        // Business & Invoice Settings
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Business Profile & Invoice Config", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = businessName, onValueChange = { businessName = it }, label = { Text("Business Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = businessAddress, onValueChange = { businessAddress = it }, label = { Text("Business Address") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = businessPhone, onValueChange = { businessPhone = it }, label = { Text("Business Phone") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = businessEmail, onValueChange = { businessEmail = it }, label = { Text("Business Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = currencySymbol, onValueChange = { currencySymbol = it }, label = { Text("Currency") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = invoicePrefix, onValueChange = { invoicePrefix = it }, label = { Text("Invoice Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = purchasePrefix, onValueChange = { purchasePrefix = it }, label = { Text("PO Prefix") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Low-Stock Alerts")
                        Switch(checked = lowStockAlerts, onCheckedChange = { lowStockAlerts = it })
                    }
                    Button(
                        enabled = settings.resolvedActiveRole.canManageSettings && businessName.isNotBlank(),
                        onClick = {
                            onSaveSettings(
                                settings.copy(
                                    businessName = businessName.trim(),
                                    businessAddress = businessAddress.trim(),
                                    businessPhone = businessPhone.trim(),
                                    businessEmail = businessEmail.trim(),
                                    currencySymbol = currencySymbol.trim().ifBlank { "₹" },
                                    invoicePrefix = invoicePrefix.trim().ifBlank { "INV-" },
                                    purchasePrefix = purchasePrefix.trim().ifBlank { "PO-" },
                                    lowStockAlertsEnabled = lowStockAlerts
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_settings_button")
                    ) {
                        Text(if (settings.resolvedActiveRole.canManageSettings) "Save Business Settings" else "Settings Locked (Admin Only)")
                    }
                }
            }
        }

        // Seed Data & Sign Out
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Text("Workspace Tools & Security", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                if (settings.resolvedActiveRole == UserRole.ADMIN) {
                    OutlinedButton(
                        onClick = onSeedSampleData,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Seed / Restore Sample Store Data")
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Button(
                    onClick = { showSignOutConfirm = true },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseCritical),
                    modifier = Modifier.fillMaxWidth().testTag("logout_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Sign Out")
                }
            }
        }

        // Financial Audit Log
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Outlined.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text("Financial Audit Trail", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(8.dp))
                if (auditLogs.isEmpty()) {
                    Text("No financial operations audited yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    auditLogs.forEachIndexed { idx, log ->
                        if (idx > 0) HorizontalDivider(Modifier.padding(vertical = 6.dp))
                        Text("${log.action} • ${log.actorName} (${log.actorRole})", style = MaterialTheme.typography.labelLarge)
                        Text(log.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(formatDateTime(log.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }

    if (showSignOutConfirm) {
        ConfirmActionDialog(
            title = "Sign Out of NexERP?",
            message = "Your synced data stays safely stored in the cloud across all logged-in devices.",
            confirmLabel = "Sign Out",
            isDestructive = true,
            onConfirm = onSignOut,
            onDismiss = { showSignOutConfirm = false }
        )
    }
}
