package com.example.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ErpRepository
import com.example.data.ErpTransactionRepository
import com.example.data.StorefrontSyncService
import com.example.model.AuditLog
import com.example.model.BusinessSettings
import com.example.model.Category
import com.example.model.Customer
import com.example.model.DashboardMetrics
import com.example.model.Employee
import com.example.model.ErpNotification
import com.example.model.Expense
import com.example.model.InvoiceStatus
import com.example.model.LineItem
import com.example.model.OrderSyncStatus
import com.example.model.PaymentMethod
import com.example.model.Product
import com.example.model.Purchase
import com.example.model.PurchasePayment
import com.example.model.PurchaseStatus
import com.example.model.SalesInvoice
import com.example.model.SalesPayment
import com.example.model.StockStatus
import com.example.model.StorefrontIntegration
import com.example.model.StorefrontOrder
import com.example.model.Supplier
import com.example.model.UiState
import com.example.model.UserRole
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

class ErpViewModel(
    private val repository: ErpRepository,
    private val txRepository: ErpTransactionRepository,
    private val currentUserId: String,
    private val userDisplayName: String,
    private val userEmail: String,
    private val storefrontSyncService: StorefrontSyncService = StorefrontSyncService()
) : ViewModel() {

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private fun <T> Flow<T>.toUiStateFlow(tag: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $tag", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Failed to load $tag"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading
            )

    val settingsState: StateFlow<UiState<BusinessSettings>> =
        repository.observeBusinessSettings(currentUserId).toUiStateFlow("settings")

    val categoriesState: StateFlow<UiState<List<Category>>> =
        repository.observeCategories(currentUserId).toUiStateFlow("categories")

    val productsState: StateFlow<UiState<List<Product>>> =
        repository.observeProducts(currentUserId).toUiStateFlow("products")

    val customersState: StateFlow<UiState<List<Customer>>> =
        repository.observeCustomers(currentUserId).toUiStateFlow("customers")

    val suppliersState: StateFlow<UiState<List<Supplier>>> =
        repository.observeSuppliers(currentUserId).toUiStateFlow("suppliers")

    val employeesState: StateFlow<UiState<List<Employee>>> =
        repository.observeEmployees(currentUserId).toUiStateFlow("employees")

    val invoicesState: StateFlow<UiState<List<SalesInvoice>>> =
        repository.observeInvoices(currentUserId).toUiStateFlow("sales_invoices")

    val salesPaymentsState: StateFlow<UiState<List<SalesPayment>>> =
        repository.observeSalesPayments(currentUserId).toUiStateFlow("sales_payments")

    val purchasesState: StateFlow<UiState<List<Purchase>>> =
        repository.observePurchases(currentUserId).toUiStateFlow("purchases")

    val purchasePaymentsState: StateFlow<UiState<List<PurchasePayment>>> =
        repository.observePurchasePayments(currentUserId).toUiStateFlow("purchase_payments")

    val expensesState: StateFlow<UiState<List<Expense>>> =
        repository.observeExpenses(currentUserId).toUiStateFlow("expenses")

    val notificationsState: StateFlow<UiState<List<ErpNotification>>> =
        repository.observeNotifications(currentUserId).toUiStateFlow("notifications")

    val auditLogsState: StateFlow<UiState<List<AuditLog>>> =
        repository.observeAuditLogs(currentUserId).toUiStateFlow("audit_logs")

    val storefrontIntegrationsState: StateFlow<UiState<List<StorefrontIntegration>>> =
        repository.observeStorefrontIntegrations(currentUserId).toUiStateFlow("storefront_integrations")

    val storefrontOrdersState: StateFlow<UiState<List<StorefrontOrder>>> =
        repository.observeStorefrontOrders(currentUserId).toUiStateFlow("storefront_orders")

    private val _isSyncingStorefront = MutableStateFlow(false)
    val isSyncingStorefront: StateFlow<Boolean> = _isSyncingStorefront.asStateFlow()

    private val autoProcessMutex = Mutex()
    private val attemptedAutoOrderIds = mutableSetOf<String>()

    val settings: BusinessSettings
        get() = (settingsState.value as? UiState.Success)?.data ?: BusinessSettings(userId = currentUserId)

    val activeRole: UserRole
        get() = settings.resolvedActiveRole

    val dashboardMetrics: StateFlow<DashboardMetrics> = combine(
        invoicesState,
        purchasesState,
        expensesState,
        productsState,
        customersState,
        employeesState
    ) { states ->
        val invoices = (states[0] as? UiState.Success<List<SalesInvoice>>)?.data.orEmpty()
        val purchases = (states[1] as? UiState.Success<List<Purchase>>)?.data.orEmpty()
        val expenses = (states[2] as? UiState.Success<List<Expense>>)?.data.orEmpty()
        val products = (states[3] as? UiState.Success<List<Product>>)?.data.orEmpty()
        val customers = (states[4] as? UiState.Success<List<Customer>>)?.data.orEmpty()
        val employees = (states[5] as? UiState.Success<List<Employee>>)?.data.orEmpty()

        val activeInvoices = invoices.filter { it.resolvedStatus != InvoiceStatus.CANCELLED }
        val activePurchases = purchases.filter { it.resolvedStatus != PurchaseStatus.CANCELLED }

        val salesPaid = activeInvoices.sumOf { it.amountPaid }
        val procurementPaid = activePurchases.sumOf { it.amountPaid }
        val expensesTotal = expenses.sumOf { it.amount }
        val netCash = salesPaid - procurementPaid - expensesTotal
        val outstanding = activeInvoices.filter { it.resolvedStatus == InvoiceStatus.PENDING }
            .sumOf { it.remainingBalance }

        DashboardMetrics(
            totalSalesPaid = salesPaid,
            totalProcurementCost = procurementPaid,
            totalOperationalExpenses = expensesTotal,
            netCashProfit = netCash,
            outstandingReceivables = outstanding,
            registeredCustomers = customers.size,
            totalProducts = products.size,
            pendingInvoicesCount = activeInvoices.count { it.resolvedStatus == InvoiceStatus.PENDING },
            lowStockCount = products.count { it.stockStatus == StockStatus.LOW_STOCK },
            outOfStockCount = products.count { it.stockStatus == StockStatus.OUT_OF_STOCK },
            totalEmployees = employees.size,
            inventoryCostValuation = products.sumOf { it.stockValuationCost },
            inventoryRetailValuation = products.sumOf { it.stockValuationRetail }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = DashboardMetrics()
    )

    init {
        viewModelScope.launch {
            repository.ensureTenantInitialized(userDisplayName, userEmail)
        }

        // Automatically process incoming PENDING website/app orders into Invoices & Stock updates
        viewModelScope.launch {
            combine(
                storefrontOrdersState,
                productsState,
                storefrontIntegrationsState
            ) { ordersUi, productsUi, integrationsUi ->
                Triple(ordersUi, productsUi, integrationsUi)
            }.collect { (ordersUi, productsUi, integrationsUi) ->
                val orders = (ordersUi as? UiState.Success)?.data ?: return@collect
                val products = (productsUi as? UiState.Success)?.data ?: return@collect
                val integrations = (integrationsUi as? UiState.Success)?.data.orEmpty()
                val integrationMap = integrations.associateBy { it.id }

                val pendingToProcess = orders.filter { order ->
                    order.resolvedSyncStatus == OrderSyncStatus.PENDING &&
                        (order.integrationId.isBlank() || (integrationMap[order.integrationId]?.autoProcessOrders != false))
                }
                if (pendingToProcess.isEmpty()) return@collect

                autoProcessMutex.withLock {
                    for (order in pendingToProcess) {
                        if (!attemptedAutoOrderIds.add(order.id)) continue
                        val res = txRepository.processStorefrontOrder(
                            order = order,
                            allProducts = products,
                            actorName = settings.activeEmployeeName.ifBlank { userDisplayName },
                            actorRole = activeRole
                        )
                        res.onSuccess { outcome ->
                            if (outcome.processed) {
                                _messages.tryEmit("Online order ${order.externalOrderId} synced & stock updated")
                            } else if (outcome.errorMessage.isNotBlank()) {
                                _messages.tryEmit("Order ${order.externalOrderId} needs attention: ${outcome.errorMessage}")
                            }
                        }.onFailure {
                            attemptedAutoOrderIds.remove(order.id)
                        }
                    }
                }
            }
        }

        // Background REST polling loop for connected external website/app endpoints
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                val integrations = (storefrontIntegrationsState.value as? UiState.Success)?.data.orEmpty()
                val autoPolling = integrations.filter { it.autoSyncEnabled && it.endpointUrl.isNotBlank() }
                for (store in autoPolling) {
                    syncIntegrationQuietly(store)
                }
            }
        }
    }

    private fun runMutation(
        allowed: Boolean = true,
        deniedMessage: String = "Permission denied for role ${activeRole.label}",
        successMessage: String? = null,
        block: suspend () -> Result<Any?>
    ) {
        if (!allowed) {
            _messages.tryEmit(deniedMessage)
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            try {
                val res = block()
                res.onSuccess {
                    if (!successMessage.isNullOrBlank()) _messages.emit(successMessage)
                }.onFailure { err ->
                    _messages.emit(err.localizedMessage ?: "Operation failed")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun seedSampleData() = runMutation(
        allowed = activeRole == UserRole.ADMIN,
        successMessage = "Sample ERP catalog & transactions synced to cloud"
    ) {
        repository.seedSampleBusinessData()
    }

    fun saveSettings(updated: BusinessSettings) = runMutation(
        allowed = activeRole.canManageSettings,
        successMessage = "Business settings saved"
    ) {
        repository.saveBusinessSettings(updated)
    }

    fun saveCompanyVerificationProfile(
        updated: BusinessSettings,
        successMsg: String
    ) = runMutation(
        successMessage = successMsg
    ) {
        repository.saveBusinessSettings(updated.copy(companySetupCompleted = true))
    }

    fun completeAppWalkthrough() = runMutation(
        successMessage = "Welcome to NexERP! You can reopen the feature guide anytime from Settings."
    ) {
        repository.updateOnboardingFlags(onboardingCompleted = true)
    }

    fun updateThemeMode(themeMode: String) = runMutation {
        repository.saveBusinessSettings(settings.copy(themeMode = themeMode))
    }

    fun switchRole(role: UserRole, employeeId: String = "", employeeName: String = role.label) = runMutation(
        successMessage = "Switched active role to ${role.label}"
    ) {
        repository.switchActiveOperator(role, employeeId, employeeName)
    }

    fun createCategory(name: String, description: String) = runMutation(
        allowed = activeRole.canManageProducts,
        successMessage = "Category '$name' created"
    ) {
        repository.createCategory(name, description)
    }

    fun deleteCategory(categoryId: String) = runMutation(
        allowed = activeRole.canDeleteEntities,
        successMessage = "Category deleted"
    ) {
        repository.deleteCategory(categoryId)
    }

    fun saveProduct(product: Product) = runMutation(
        allowed = activeRole.canManageProducts,
        successMessage = if (product.id.isBlank()) "Product & inventory record created" else "Product updated"
    ) {
        repository.upsertProduct(product)
    }

    fun deleteProduct(productId: String) = runMutation(
        allowed = activeRole.canDeleteEntities,
        successMessage = "Product deleted"
    ) {
        repository.deleteProduct(productId)
    }

    fun saveCustomer(customer: Customer) = runMutation(
        allowed = activeRole.canManageCustomers,
        successMessage = if (customer.id.isBlank()) "Customer added" else "Customer updated"
    ) {
        repository.upsertCustomer(customer)
    }

    fun createQuickCustomer(name: String, phone: String, onCreated: (Customer) -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                repository.createQuickCustomer(name, phone)
                    .onSuccess {
                        _messages.emit("Customer '${it.name}' created")
                        onCreated(it)
                    }
                    .onFailure { _messages.emit(it.localizedMessage ?: "Failed to create customer") }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun deleteCustomer(customerId: String) = runMutation(
        allowed = activeRole.canDeleteEntities,
        successMessage = "Customer deleted"
    ) {
        repository.deleteCustomer(customerId)
    }

    fun saveSupplier(supplier: Supplier) = runMutation(
        allowed = activeRole.canManageSuppliers,
        successMessage = if (supplier.id.isBlank()) "Supplier added" else "Supplier updated"
    ) {
        repository.upsertSupplier(supplier)
    }

    fun deleteSupplier(supplierId: String) = runMutation(
        allowed = activeRole.canDeleteEntities,
        successMessage = "Supplier deleted"
    ) {
        repository.deleteSupplier(supplierId)
    }

    fun saveEmployee(employee: Employee) = runMutation(
        allowed = activeRole.canManageEmployees,
        successMessage = if (employee.id.isBlank()) "Employee added" else "Employee updated"
    ) {
        repository.upsertEmployee(employee)
    }

    fun deleteEmployee(employeeId: String) = runMutation(
        allowed = activeRole.canManageEmployees,
        successMessage = "Employee removed"
    ) {
        repository.deleteEmployee(employeeId)
    }

    fun saveExpense(expense: Expense) = runMutation(
        allowed = activeRole.canManageExpenses,
        successMessage = if (expense.id.isBlank()) "Expense recorded" else "Expense updated"
    ) {
        repository.upsertExpense(expense)
    }

    fun deleteExpense(expenseId: String) = runMutation(
        allowed = activeRole.canDeleteEntities,
        successMessage = "Expense deleted"
    ) {
        repository.deleteExpense(expenseId)
    }

    fun createSaleInvoice(
        customer: Customer,
        items: List<LineItem>,
        amountPaid: Double,
        paymentMethod: PaymentMethod,
        notes: String,
        onSuccess: (String) -> Unit
    ) {
        if (!activeRole.canCreateSale) {
            _messages.tryEmit("Permission denied")
            return
        }
        val currentInvoices = (invoicesState.value as? UiState.Success)?.data.orEmpty()
        val nextNum = 1001 + currentInvoices.size
        val invoiceNumber = "${settings.invoicePrefix.ifBlank { "INV-" }}$nextNum"
        val idempotencyKey = "inv_${UUID.randomUUID().toString().replace("-", "").take(14)}"

        viewModelScope.launch {
            _isBusy.value = true
            try {
                txRepository.createSaleInvoice(
                    idempotencyKey = idempotencyKey,
                    invoiceNumber = invoiceNumber,
                    customerId = customer.id,
                    customerName = customer.name,
                    customerPhone = customer.phone,
                    employeeId = settings.activeEmployeeId,
                    employeeName = settings.activeEmployeeName.ifBlank { userDisplayName.ifBlank { "Staff" } },
                    actorRole = activeRole,
                    items = items,
                    amountPaid = amountPaid,
                    paymentMethod = paymentMethod,
                    notes = notes
                ).onSuccess { id ->
                    _messages.emit("Invoice $invoiceNumber created & stock updated")
                    onSuccess(id)
                }.onFailure { err ->
                    _messages.emit(err.localizedMessage ?: "Failed to create sale invoice")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun recordSalePayment(
        invoiceId: String,
        amount: Double,
        paymentMethod: PaymentMethod,
        notes: String
    ) = runMutation(
        allowed = activeRole.canRecordPayment,
        successMessage = "Payment recorded"
    ) {
        val key = "spay_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        txRepository.recordSalePayment(
            paymentIdempotencyKey = key,
            invoiceId = invoiceId,
            amount = amount,
            paymentMethod = paymentMethod,
            notes = notes,
            actorName = settings.activeEmployeeName.ifBlank { userDisplayName },
            actorRole = activeRole
        )
    }

    fun cancelSaleInvoice(invoice: SalesInvoice) = runMutation(
        allowed = activeRole.canManageInventory,
        successMessage = "Invoice ${invoice.invoiceNumber} cancelled & stock restored"
    ) {
        txRepository.cancelSaleInvoice(
            invoiceId = invoice.id,
            items = invoice.items,
            actorName = settings.activeEmployeeName.ifBlank { userDisplayName },
            actorRole = activeRole
        )
    }

    fun createPurchaseOrder(
        supplier: Supplier,
        employeeName: String,
        employeeId: String,
        items: List<LineItem>,
        status: PurchaseStatus,
        amountPaid: Double,
        paymentMethod: PaymentMethod,
        onSuccess: (String) -> Unit
    ) {
        if (!activeRole.canManagePurchases) {
            _messages.tryEmit("Permission denied for ${activeRole.label}")
            return
        }
        val currentPurchases = (purchasesState.value as? UiState.Success)?.data.orEmpty()
        val nextNum = 2001 + currentPurchases.size
        val poNumber = "${settings.purchasePrefix.ifBlank { "PO-" }}$nextNum"
        val idempotencyKey = "po_${UUID.randomUUID().toString().replace("-", "").take(14)}"

        viewModelScope.launch {
            _isBusy.value = true
            try {
                txRepository.createPurchaseOrder(
                    idempotencyKey = idempotencyKey,
                    purchaseNumber = poNumber,
                    supplierId = supplier.id,
                    supplierName = supplier.name,
                    employeeId = employeeId,
                    employeeName = employeeName.ifBlank { settings.activeEmployeeName },
                    actorRole = activeRole,
                    items = items,
                    status = status,
                    amountPaid = amountPaid,
                    paymentMethod = paymentMethod
                ).onSuccess { id ->
                    _messages.emit("Purchase $poNumber created (${status.label})")
                    onSuccess(id)
                }.onFailure { err ->
                    _messages.emit(err.localizedMessage ?: "Failed to create purchase")
                }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun completePurchaseOrder(purchase: Purchase) = runMutation(
        allowed = activeRole.canManagePurchases,
        successMessage = "Purchase ${purchase.purchaseNumber} completed & stock replenished"
    ) {
        txRepository.completePurchaseOrder(
            purchaseId = purchase.id,
            items = purchase.items,
            actorName = settings.activeEmployeeName.ifBlank { userDisplayName },
            actorRole = activeRole
        )
    }

    fun recordPurchasePayment(
        purchaseId: String,
        amount: Double,
        paymentMethod: PaymentMethod,
        notes: String
    ) = runMutation(
        allowed = activeRole.canManagePurchases,
        successMessage = "Purchase payment recorded"
    ) {
        val key = "ppay_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        txRepository.recordPurchasePayment(
            paymentIdempotencyKey = key,
            purchaseId = purchaseId,
            amount = amount,
            paymentMethod = paymentMethod,
            notes = notes,
            actorName = settings.activeEmployeeName.ifBlank { userDisplayName },
            actorRole = activeRole
        )
    }

    fun markNotificationRead(id: String) {
        viewModelScope.launch { repository.markNotificationRead(id) }
    }

    fun markAllNotificationsRead(ids: List<String>) = runMutation(
        successMessage = "All notifications marked read"
    ) {
        repository.markAllNotificationsRead(ids)
    }

    fun saveStorefrontIntegration(integration: StorefrontIntegration) = runMutation(
        allowed = activeRole.canManageSettings || activeRole.canManageProducts,
        successMessage = if (integration.id.isBlank()) "Storefront connected" else "Storefront updated"
    ) {
        repository.upsertStorefrontIntegration(integration)
    }

    fun deleteStorefrontIntegration(integrationId: String) = runMutation(
        allowed = activeRole.canDeleteEntities || activeRole.canManageSettings,
        successMessage = "Storefront connection removed"
    ) {
        repository.deleteStorefrontIntegration(integrationId)
    }

    fun syncStorefrontNow(integration: StorefrontIntegration) {
        if (integration.endpointUrl.isBlank()) {
            _messages.tryEmit("Direct Cloud Webhook stores receive pushed orders automatically via Firestore.")
            return
        }
        viewModelScope.launch {
            _isSyncingStorefront.value = true
            try {
                val fetchResult = storefrontSyncService.fetchOrdersFromEndpoint(
                    endpointUrl = integration.endpointUrl,
                    apiKeyHeader = integration.apiKeyHeader
                )
                fetchResult.onSuccess { parsed ->
                    val enqueueResult = repository.enqueueExternalOrders(
                        integrationId = integration.id,
                        storeName = integration.storeName,
                        orders = parsed
                    )
                    repository.touchIntegrationSynced(integration.id)
                    enqueueResult.onSuccess { added ->
                        val msg = if (added > 0) {
                            "Fetched $added new order(s) from ${integration.storeName} — updating inventory"
                        } else {
                            "Checked ${integration.storeName}: no new un-synced orders"
                        }
                        _messages.emit(msg)
                    }.onFailure { err ->
                        _messages.emit(err.localizedMessage ?: "Failed to queue storefront orders")
                    }
                }.onFailure { err ->
                    _messages.emit("Sync failed for ${integration.storeName}: ${err.localizedMessage}")
                }
            } finally {
                _isSyncingStorefront.value = false
            }
        }
    }

    fun retryStorefrontOrder(order: StorefrontOrder) {
        viewModelScope.launch {
            _isBusy.value = true
            try {
                autoProcessMutex.withLock {
                    attemptedAutoOrderIds.remove(order.id)
                }
                repository.resetFailedOrderToPending(order.id)
                    .onSuccess { _messages.emit("Retrying order ${order.externalOrderId}...") }
                    .onFailure { _messages.emit(it.localizedMessage ?: "Retry failed") }
            } finally {
                _isBusy.value = false
            }
        }
    }

    fun submitWebhookOrderJson(rawJson: String, integration: StorefrontIntegration?) {
        viewModelScope.launch {
            _isSyncingStorefront.value = true
            try {
                val parsed = storefrontSyncService.parseOrdersJson(rawJson)
                if (parsed.isEmpty()) {
                    _messages.emit("No valid orders found in JSON payload.")
                    return@launch
                }
                val storeName = integration?.storeName?.ifBlank { "Online Store" } ?: "Website Webhook"
                val intId = integration?.id.orEmpty()
                repository.enqueueExternalOrders(intId, storeName, parsed)
                    .onSuccess { count ->
                        if (count > 0) {
                            _messages.emit("Queued $count website order(s) — auto-updating stock & billing")
                        } else {
                            _messages.emit("Order ID already exists in synced history.")
                        }
                    }
                    .onFailure { err ->
                        _messages.emit(err.localizedMessage ?: "Failed to push order")
                    }
            } catch (e: Exception) {
                _messages.emit("Invalid JSON payload: ${e.localizedMessage}")
            } finally {
                _isSyncingStorefront.value = false
            }
        }
    }

    private suspend fun syncIntegrationQuietly(integration: StorefrontIntegration) {
        storefrontSyncService.fetchOrdersFromEndpoint(integration.endpointUrl, integration.apiKeyHeader)
            .onSuccess { parsed ->
                if (parsed.isNotEmpty()) {
                    repository.enqueueExternalOrders(integration.id, integration.storeName, parsed)
                }
                repository.touchIntegrationSynced(integration.id)
            }
    }

    fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private companion object {
        const val TAG = "ErpViewModel"
        const val STOP_TIMEOUT_MS = 5000L
    }
}
