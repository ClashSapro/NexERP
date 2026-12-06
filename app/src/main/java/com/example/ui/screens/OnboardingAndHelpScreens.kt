package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.HelpOutline
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.LocalShipping
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.ErpCard
import com.example.ui.components.ErpSearchField
import com.example.ui.components.FilterChipRow
import com.example.ui.theme.IndigoContainerLight
import com.example.ui.theme.IndigoExecutive

enum class HelpCategory(val label: String) {
    ALL("All Features"),
    SALES("Sales & POS"),
    INVENTORY("Inventory & Catalog"),
    PURCHASES("Procurement"),
    ONLINE_SYNC("Website Sync"),
    ADMIN("Accounts & Admin")
}

data class FeatureGuideModule(
    val id: String,
    val title: String,
    val whereToFind: String,
    val category: HelpCategory,
    val icon: ImageVector,
    val overview: String,
    val howItWorks: List<String>,
    val proTip: String
)

val NEXERP_FEATURE_GUIDES = listOf(
    FeatureGuideModule(
        id = "dashboard",
        title = "Executive Dashboard & Live Cash Flow",
        whereToFind = "Bottom Nav -> Dashboard",
        category = HelpCategory.ADMIN,
        icon = Icons.Outlined.Dashboard,
        overview = "Your real-time command center calculating Net Cash Profit, Sales Collected, Receivables, Procurement spend, Operating Expenses, and Inventory Valuation.",
        howItWorks = listOf(
            "Net Cash Profit = Total Sales Collected − Purchase Payments − Operating Expenses.",
            "Tap 'New POS Sale' directly from the top banner to bill a customer immediately.",
            "Low-Stock and Out-of-Stock banners alert you before fast-moving items run dry—tap any alert to jump to Inventory.",
            "Pull down anytime to refresh metrics; new workspaces can also load a sample dataset from the Quick Start card."
        ),
        proTip = "Only Admin & Manager roles see full Analytics shortcuts; Sales Associates see operational KPIs."
    ),
    FeatureGuideModule(
        id = "sales",
        title = "POS Sales, Payments & PDF Invoices",
        whereToFind = "Bottom Nav -> Sales",
        category = HelpCategory.SALES,
        icon = Icons.Outlined.ReceiptLong,
        overview = "Create customer invoices with atomic stock deduction, split/partial payments, and instant PDF receipts ready to print or share.",
        howItWorks = listOf(
            "Tap '+' (New Sale), pick an existing customer (or tap Quick Add Customer), and add products with quantities.",
            "NexERP verifies live stock inside a cloud transaction—it blocks overselling so inventory never goes negative.",
            "Choose Cash, Card, UPI, or Bank Transfer and enter full or partial Amount Paid. Unpaid balances stay 'Pending'.",
            "Open any invoice to record subsequent payments, generate/save/share a PDF receipt, or Cancel to restore stock back into inventory."
        ),
        proTip = "Paid invoices auto-create a matching entry in the Sales Payment Ledger and Financial Audit Log."
    ),
    FeatureGuideModule(
        id = "inventory",
        title = "Inventory Control & Stock Alerts",
        whereToFind = "Bottom Nav -> Inventory (and More -> Products & Categories)",
        category = HelpCategory.INVENTORY,
        icon = Icons.Outlined.Inventory2,
        overview = "Monitor live unit quantities, cost vs. retail stock valuation, reorder alerts, and export inventory sheets to CSV.",
        howItWorks = listOf(
            "Add categories and products (with SKU, Purchase Price, Selling Price, Stock Qty, and Reorder Level) under More -> Products.",
            "Each item automatically shows a status badge: In Stock (green), Low Stock (amber when <= reorder level), or Out of Stock (red).",
            "Use the search bar and status chips on the Inventory screen to isolate items needing replenishment.",
            "Tap 'Export CSV' to save or share an up-to-date inventory spreadsheet."
        ),
        proTip = "Consistent SKUs let both POS staff and your connected website match products accurately."
    ),
    FeatureGuideModule(
        id = "purchases",
        title = "Supplier Purchase Orders & Stock Receipt",
        whereToFind = "Bottom Nav -> Purchases",
        category = HelpCategory.PURCHASES,
        icon = Icons.Outlined.LocalShipping,
        overview = "Procure inventory from suppliers, track partial vendor payments, and atomically add received stock into your catalog.",
        howItWorks = listOf(
            "First add vendors under More -> Suppliers, then create a Purchase Order (PO) in Purchases.",
            "Choose 'Pending' if stock is still in transit, or 'Completed' if goods arrived immediately.",
            "When a Pending shipment arrives later, open the PO and tap 'Receive Stock & Complete'—NexERP increments product stock and updates purchase cost automatically.",
            "Record full or partial supplier payments anytime until the PO is settled."
        ),
        proTip = "Supplier totals (Total Orders & Total Supplied) update automatically with every Purchase Order."
    ),
    FeatureGuideModule(
        id = "storefront",
        title = "Online Store, Website & App Sync",
        whereToFind = "Dashboard Card or More -> Online Store & Website Sync",
        category = HelpCategory.ONLINE_SYNC,
        icon = Icons.Outlined.Storefront,
        overview = "Connect your company e-commerce website or companion app so online customer orders automatically update NexERP stock and billing.",
        howItWorks = listOf(
            "Tap 'Connect Store' to register your website's Orders JSON API URL (with optional API Key/Bearer Token) or use Direct Cloud Webhook.",
            "Enable Background Auto-Poll & Auto-Update Inventory & Billing so incoming purchases match SKUs/product names, deduct stock atomically, and create 'WEB-' invoices.",
            "Tap 'Push Order JSON' anytime to test a live webhook order payload immediately.",
            "If an online order lacks enough stock or has an unknown SKU, it moves to 'Attention' with a clear message and a 'Retry Stock Sync' button once restocked."
        ),
        proTip = "Tap 'Show Setup' inside Developer Connection Guide to copy your exact Firestore path for real-time push sync."
    ),
    FeatureGuideModule(
        id = "directory",
        title = "Customers, Suppliers & Team Roles (RBAC)",
        whereToFind = "More -> Customers / Suppliers / Employees & Roles",
        category = HelpCategory.ADMIN,
        icon = Icons.Outlined.People,
        overview = "Manage business relationships and enforce role-based access control across Admin, Manager, and Sales Associate staff.",
        howItWorks = listOf(
            "Customers & Suppliers automatically track order counts and lifetime spend/supply metrics; tap any profile to view linked invoices or POs.",
            "Under Employees & Roles, Admins can add team members and assign Admin, Manager, or Sales Associate roles.",
            "Sales Associates can view sales and bill customers; Managers also handle Inventory, Purchases, Suppliers & Expenses; Admins control Settings, Salaries & Deletions.",
            "Test or switch the active operator role anytime in Settings -> Active Operator Role."
        ),
        proTip = "Keep sensitive salary edits and destructive deletions restricted to Admin accounts."
    ),
    FeatureGuideModule(
        id = "expenses_reports",
        title = "Expenses, Financial Reports & Verification",
        whereToFind = "More -> Expenses / Financial Reports / Settings",
        category = HelpCategory.ADMIN,
        icon = Icons.AutoMirrored.Outlined.TrendingUp,
        overview = "Track business overheads, export financial CSV reports, verify company compliance details, and access this Feature Guide anytime.",
        howItWorks = listOf(
            "Record rent, utilities, transport, salaries, or maintenance under More -> Expenses.",
            "Open More -> Financial Reports & CSV to inspect cash-flow breakdowns, top products, and export Sales/Expenses/Inventory CSVs.",
            "Use Settings -> Company Verification & Startup Advice to verify GSTIN/Tax IDs or view new-company guidance.",
            "Use Settings -> Feature Help & User Guide whenever you need a refresher on any module."
        ),
        proTip = "Every sensitive invoice, payment, and purchase action is permanently logged in Settings -> Financial Audit Trail."
    )
)

@Composable
fun FeatureHelpScreen(
    onReplayWalkthrough: () -> Unit,
    onOpenVerification: () -> Unit,
    onOpenAdvisor: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(HelpCategory.ALL) }
    val expandedMap = remember { mutableStateMapOf<String, Boolean>("dashboard" to true, "sales" to true) }

    val filteredGuides = remember(query, selectedCategory) {
        val q = query.trim().lowercase()
        NEXERP_FEATURE_GUIDES.filter { g ->
            val catOk = selectedCategory == HelpCategory.ALL || g.category == selectedCategory
            val qOk = q.isBlank() ||
                g.title.lowercase().contains(q) ||
                g.overview.lowercase().contains(q) ||
                g.whereToFind.lowercase().contains(q) ||
                g.howItWorks.any { it.lowercase().contains(q) }
            catOk && qOk
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("feature_help_list"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ErpCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Outlined.HelpOutline, contentDescription = null, tint = IndigoExecutive, modifier = Modifier.size(26.dp))
                    Column(Modifier.weight(1f)) {
                        Text("NexERP Feature Help & User Manual", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Forgot how a feature works? Search any module below or replay the full interactive app walkthrough.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = onReplayWalkthrough,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("replay_walkthrough_button")
                    ) {
                        Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Replay Tour", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenAdvisor,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Outlined.Lightbulb, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Startup Advice", maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onOpenVerification,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Check / Update Company Verification")
                }
            }
        }

        item {
            ErpSearchField(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search help (e.g., invoice, stock, website, CSV, role)..."
            )
            Spacer(Modifier.height(8.dp))
            FilterChipRow(
                options = HelpCategory.entries.map { it to it.label },
                selected = selectedCategory,
                onSelect = { selectedCategory = it }
            )
        }

        if (filteredGuides.isEmpty()) {
            item {
                EmptyStatePanel(
                    icon = Icons.Outlined.HelpOutline,
                    title = "No Matching Guide",
                    message = "Try searching another keyword like 'invoice', 'inventory', 'purchase', or 'website'."
                )
            }
        } else {
            items(filteredGuides, key = { it.id }) { guide ->
                val isExpanded = expandedMap[guide.id] ?: false
                ErpCard(
                    onClick = { expandedMap[guide.id] = !isExpanded },
                    modifier = Modifier.fillMaxWidth().testTag("help_card_${guide.id}")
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
                            Icon(guide.icon, contentDescription = null, tint = IndigoExecutive, modifier = Modifier.size(22.dp))
                            Column {
                                Text(guide.title, style = MaterialTheme.typography.titleSmall)
                                Text(guide.whereToFind, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Icon(
                            imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                            contentDescription = if (isExpanded) "Collapse" else "Expand"
                        )
                    }

                    AnimatedVisibility(visible = isExpanded) {
                        Column(modifier = Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(guide.overview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            HorizontalDivider()
                            guide.howItWorks.forEachIndexed { idx, step ->
                                Text("${idx + 1}. $step", style = MaterialTheme.typography.bodySmall)
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = IndigoContainerLight.copy(alpha = 0.6f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Tip: ${guide.proTip}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = IndigoExecutive,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
