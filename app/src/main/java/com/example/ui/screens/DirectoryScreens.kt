package com.example.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Factory
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.Customer
import com.example.model.Employee
import com.example.model.Purchase
import com.example.model.SalesInvoice
import com.example.model.Supplier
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
import com.example.util.formatCurrency
import com.example.util.formatDate

@Composable
fun CustomersScreen(
    customersState: UiState<List<Customer>>,
    invoicesState: UiState<List<SalesInvoice>>,
    currencySymbol: String,
    activeRole: UserRole,
    onSaveCustomer: (Customer) -> Unit,
    onDeleteCustomer: (String) -> Unit,
    onOpenInvoice: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Customer?>(null) }
    var detail by remember { mutableStateOf<Customer?>(null) }
    var deleting by remember { mutableStateOf<Customer?>(null) }

    val customers = (customersState as? UiState.Success)?.data.orEmpty()
    val invoices = (invoicesState as? UiState.Success)?.data.orEmpty()

    val filtered = remember(customers, search) {
        customers.filter { c ->
            search.isBlank() || c.name.contains(search, true) || c.phone.contains(search, true) || c.email.contains(search, true)
        }.sortedBy { it.name.lowercase() }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { editing = Customer() },
                modifier = Modifier.testTag("add_customer_fab")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = "Add Customer")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ErpSearchField(query = search, onQueryChange = { search = it }, placeholder = "Search customers by name, phone, email...")
            }
            when (customersState) {
                is UiState.Loading -> item { LoadingCenterPanel() }
                is UiState.Error -> item { ErrorStateBanner(customersState.message) }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.People,
                                title = "No Customers",
                                message = "Add customers to track order history and total spending.",
                                actionLabel = "Add Customer",
                                onAction = { editing = Customer() }
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { cust ->
                            val custInvoices = invoices.filter { it.customerId == cust.id }
                            ErpCard(onClick = { detail = cust }, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(cust.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            listOf(cust.phone, cust.email).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "No contact details" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(formatCurrency(custInvoices.sumOf { it.totalAmount }.takeIf { it > 0 } ?: cust.totalSpent, currencySymbol), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                        Text("${custInvoices.size.coerceAtLeast(cust.totalOrders.toInt())} orders", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    detail?.let { cust ->
        val custInvoices = invoices.filter { it.customerId == cust.id }
            .sortedByDescending { it.invoiceDate?.seconds ?: it.createdAt?.seconds ?: 0L }
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(cust.name) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (cust.phone.isNotBlank()) Text("Phone: ${cust.phone}")
                    if (cust.email.isNotBlank()) Text("Email: ${cust.email}")
                    if (cust.address.isNotBlank()) Text("Address: ${cust.address}")
                    Text("Total Orders: ${custInvoices.size}")
                    Text("Total Spending: ${formatCurrency(custInvoices.sumOf { it.totalAmount }, currencySymbol)}", fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    Text("Invoice History", style = MaterialTheme.typography.titleSmall)
                    if (custInvoices.isEmpty()) {
                        Text("No invoices recorded yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        custInvoices.forEach { inv ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        detail = null
                                        onOpenInvoice(inv.id)
                                    }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${inv.invoiceNumber} • ${formatDate(inv.invoiceDate ?: inv.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text(formatCurrency(inv.totalAmount, currencySymbol), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeRole.canDeleteEntities && cust.id != "cust_walkin") {
                        TextButton(onClick = { deleting = cust; detail = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    Button(onClick = { editing = cust; detail = null }) { Text("Edit") }
                }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text("Close") } }
        )
    }

    editing?.let { cust ->
        PartyFormDialog(
            title = if (cust.id.isBlank()) "New Customer" else "Edit Customer",
            nameInit = cust.name,
            phoneInit = cust.phone,
            emailInit = cust.email,
            addressInit = cust.address,
            onDismiss = { editing = null },
            onSave = { n, p, e, a ->
                onSaveCustomer(cust.copy(name = n, phone = p, email = e, address = a))
                editing = null
            }
        )
    }

    deleting?.let { cust ->
        ConfirmActionDialog(
            title = "Delete Customer?",
            message = "Remove '${cust.name}' from customers?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = { onDeleteCustomer(cust.id) },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
fun SuppliersScreen(
    suppliersState: UiState<List<Supplier>>,
    purchasesState: UiState<List<Purchase>>,
    currencySymbol: String,
    activeRole: UserRole,
    onSaveSupplier: (Supplier) -> Unit,
    onDeleteSupplier: (String) -> Unit,
    onOpenPurchase: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Supplier?>(null) }
    var detail by remember { mutableStateOf<Supplier?>(null) }
    var deleting by remember { mutableStateOf<Supplier?>(null) }

    val suppliers = (suppliersState as? UiState.Success)?.data.orEmpty()
    val purchases = (purchasesState as? UiState.Success)?.data.orEmpty()
    val filtered = remember(suppliers, search) {
        suppliers.filter { s ->
            search.isBlank() || s.name.contains(search, true) || s.phone.contains(search, true) || s.email.contains(search, true)
        }.sortedBy { it.name.lowercase() }
    }

    Scaffold(
        floatingActionButton = {
            if (activeRole.canManageSuppliers) {
                FloatingActionButton(onClick = { editing = Supplier() }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add Supplier")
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
                ErpSearchField(query = search, onQueryChange = { search = it }, placeholder = "Search suppliers...")
            }
            when (suppliersState) {
                is UiState.Loading -> item { LoadingCenterPanel() }
                is UiState.Error -> item { ErrorStateBanner(suppliersState.message) }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Factory,
                                title = "No Suppliers",
                                message = "Add suppliers to track procurement orders and supplied inventory value.",
                                actionLabel = if (activeRole.canManageSuppliers) "Add Supplier" else null,
                                onAction = if (activeRole.canManageSuppliers) { { editing = Supplier() } } else null
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { sup ->
                            val supPos = purchases.filter { it.supplierId == sup.id }
                            ErpCard(onClick = { detail = sup }, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Column(Modifier.weight(1f)) {
                                        Text(sup.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            listOf(sup.phone, sup.email).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "No contact details" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(formatCurrency(supPos.sumOf { it.totalCost }.takeIf { it > 0 } ?: sup.totalSupplied, currencySymbol), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                                        Text("${supPos.size.coerceAtLeast(sup.totalOrders.toInt())} POs", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    detail?.let { sup ->
        val supPos = purchases.filter { it.supplierId == sup.id }
            .sortedByDescending { it.purchaseDate?.seconds ?: it.createdAt?.seconds ?: 0L }
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(sup.name) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (sup.phone.isNotBlank()) Text("Phone: ${sup.phone}")
                    if (sup.email.isNotBlank()) Text("Email: ${sup.email}")
                    if (sup.address.isNotBlank()) Text("Address: ${sup.address}")
                    Text("Total Purchase Orders: ${supPos.size}")
                    Text("Total Supplied Value: ${formatCurrency(supPos.sumOf { it.totalCost }, currencySymbol)}", fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    Text("Purchase Order History", style = MaterialTheme.typography.titleSmall)
                    if (supPos.isEmpty()) {
                        Text("No purchase orders yet.", style = MaterialTheme.typography.bodySmall)
                    } else {
                        supPos.forEach { po ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        detail = null
                                        onOpenPurchase(po.id)
                                    }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${po.purchaseNumber} • ${formatDate(po.purchaseDate ?: po.createdAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                Text(formatCurrency(po.totalCost, currencySymbol), style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activeRole.canDeleteEntities) {
                        TextButton(onClick = { deleting = sup; detail = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                    if (activeRole.canManageSuppliers) {
                        Button(onClick = { editing = sup; detail = null }) { Text("Edit") }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { detail = null }) { Text("Close") } }
        )
    }

    editing?.let { sup ->
        PartyFormDialog(
            title = if (sup.id.isBlank()) "New Supplier" else "Edit Supplier",
            nameInit = sup.name,
            phoneInit = sup.phone,
            emailInit = sup.email,
            addressInit = sup.address,
            onDismiss = { editing = null },
            onSave = { n, p, e, a ->
                onSaveSupplier(sup.copy(name = n, phone = p, email = e, address = a))
                editing = null
            }
        )
    }

    deleting?.let { sup ->
        ConfirmActionDialog(
            title = "Delete Supplier?",
            message = "Remove '${sup.name}' from suppliers?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = { onDeleteSupplier(sup.id) },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
fun EmployeesScreen(
    employeesState: UiState<List<Employee>>,
    currencySymbol: String,
    activeRole: UserRole,
    onSaveEmployee: (Employee) -> Unit,
    onDeleteEmployee: (String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<Employee?>(null) }
    var detail by remember { mutableStateOf<Employee?>(null) }
    var deleting by remember { mutableStateOf<Employee?>(null) }

    val employees = (employeesState as? UiState.Success)?.data.orEmpty()
    val filtered = remember(employees, search) {
        employees.filter { e ->
            search.isBlank() || e.name.contains(search, true) || e.email.contains(search, true) || e.resolvedRole.label.contains(search, true)
        }.sortedBy { it.name.lowercase() }
    }

    Scaffold(
        floatingActionButton = {
            if (activeRole.canManageEmployees) {
                FloatingActionButton(onClick = { editing = Employee() }) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add Employee")
                }
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!activeRole.canViewSalaries) {
                item {
                    ErpCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Salary & role management is restricted to Admin accounts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            item {
                ErpSearchField(query = search, onQueryChange = { search = it }, placeholder = "Search employees by name, email, role...")
            }
            when (employeesState) {
                is UiState.Loading -> item { LoadingCenterPanel() }
                is UiState.Error -> item { ErrorStateBanner(employeesState.message) }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        item {
                            EmptyStatePanel(
                                icon = Icons.Outlined.Badge,
                                title = "No Employees",
                                message = "Add staff members and assign Admin, Manager, or Sales Associate roles."
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { emp ->
                            ErpCard(onClick = { detail = emp }, modifier = Modifier.fillMaxWidth()) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(emp.name, style = MaterialTheme.typography.titleMedium)
                                        Text(emp.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        if (activeRole.canViewSalaries) {
                                            Text(
                                                "Salary: ${formatCurrency(emp.salary, currencySymbol)} / mo",
                                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                    }
                                    StatusPill(
                                        text = emp.resolvedRole.label,
                                        tone = when (emp.resolvedRole) {
                                            UserRole.ADMIN -> BadgeTone.INFO
                                            UserRole.MANAGER -> BadgeTone.SUCCESS
                                            UserRole.SALES_ASSOCIATE -> BadgeTone.NEUTRAL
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

    detail?.let { emp ->
        AlertDialog(
            onDismissRequest = { detail = null },
            title = { Text(emp.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Email: ${emp.email}")
                    if (emp.phone.isNotBlank()) Text("Phone: ${emp.phone}")
                    Text("Role: ${emp.resolvedRole.label}")
                    Text("Status: ${if (emp.active) "Active" else "Inactive"}")
                    if (activeRole.canViewSalaries) {
                        Text("Monthly Salary: ${formatCurrency(emp.salary, currencySymbol)}", fontWeight = FontWeight.Bold)
                    } else {
                        Text("Salary: Restricted (Admin Only)", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    HorizontalDivider()
                    Text("Role Permissions", style = MaterialTheme.typography.titleSmall)
                    val perms = when (emp.resolvedRole) {
                        UserRole.ADMIN -> "Full access: Dashboard, Sales, Purchases, Inventory, Expenses, Employees, Salaries, Deletions, Settings"
                        UserRole.MANAGER -> "Operations access: Sales, Purchases, Inventory, Expenses, Reports"
                        UserRole.SALES_ASSOCIATE -> "POS access: View sales, create sales invoices & customer records"
                    }
                    Text(perms, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                if (activeRole.canManageEmployees) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (emp.id != "emp_admin_owner") {
                            TextButton(onClick = { deleting = emp; detail = null }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                        }
                        Button(onClick = { editing = emp; detail = null }) {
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

    editing?.let { emp ->
        var name by remember { mutableStateOf(emp.name) }
        var email by remember { mutableStateOf(emp.email) }
        var phone by remember { mutableStateOf(emp.phone) }
        var salary by remember { mutableStateOf(if (emp.salary > 0) emp.salary.toString() else "25000") }
        var role by remember { mutableStateOf(emp.resolvedRole) }
        var active by remember { mutableStateOf(emp.active) }

        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (emp.id.isBlank()) "Add Employee" else "Edit Employee") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name*") }, singleLine = true)
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email*") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true)
                    OutlinedTextField(
                        value = salary,
                        onValueChange = { salary = it },
                        label = { Text("Monthly Salary ($currencySymbol)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    Text("Role", style = MaterialTheme.typography.titleSmall)
                    FilterChipRow(
                        options = UserRole.entries.map { it to it.label },
                        selected = role,
                        onSelect = { role = it }
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Active Staff Member")
                        Switch(checked = active, onCheckedChange = { active = it })
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank() && email.contains("@"),
                    onClick = {
                        onSaveEmployee(
                            emp.copy(
                                name = name.trim(),
                                email = email.trim(),
                                phone = phone.trim(),
                                role = role.name,
                                salary = salary.toDoubleOrNull() ?: 0.0,
                                active = active
                            )
                        )
                        editing = null
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
        )
    }

    deleting?.let { emp ->
        ConfirmActionDialog(
            title = "Remove Employee?",
            message = "Remove '${emp.name}' from staff directory?",
            confirmLabel = "Remove",
            isDestructive = true,
            onConfirm = { onDeleteEmployee(emp.id) },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun PartyFormDialog(
    title: String,
    nameInit: String,
    phoneInit: String,
    emailInit: String,
    addressInit: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf(nameInit) }
    var phone by remember { mutableStateOf(phoneInit) }
    var email by remember { mutableStateOf(emailInit) }
    var address by remember { mutableStateOf(addressInit) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Name*") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone") }, singleLine = true)
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true)
                OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Address") }, maxLines = 2)
            }
        },
        confirmButton = {
            Button(
                enabled = name.isNotBlank(),
                onClick = { onSave(name.trim(), phone.trim(), email.trim(), address.trim()) }
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
