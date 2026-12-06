package com.example.data

import android.content.Context
import com.example.R
import com.example.model.AuditLog
import com.example.model.BusinessSettings
import com.example.model.Category
import com.example.model.CompanyType
import com.example.model.Customer
import com.example.model.Employee
import com.example.model.ErpNotification
import com.example.model.Expense
import com.example.model.InvoiceStatus
import com.example.model.NotificationType
import com.example.model.OrderSyncStatus
import com.example.model.PaymentMethod
import com.example.model.Product
import com.example.model.Purchase
import com.example.model.PurchasePayment
import com.example.model.PurchasePaymentStatus
import com.example.model.PurchaseStatus
import com.example.model.SalesInvoice
import com.example.model.SalesPayment
import com.example.model.StorefrontIntegration
import com.example.model.StorefrontOrder
import com.example.model.Supplier
import com.example.model.ThemeMode
import com.example.model.UserRole
import com.example.model.VerificationStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class ErpRepository(
    val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing NexERP.")
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    private inline fun <reified T> observeCollection(
        uid: String,
        collectionName: String
    ): Flow<List<T>> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            throw IllegalStateException("Unauthenticated session for $collectionName")
        }
        val path = "users/$uid/$collectionName"
        emitAll(
            userRoot(uid).collection(collectionName)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(T::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeBusinessSettings(uid: String): Flow<BusinessSettings> = flow {
        val currentUid = auth.currentUser?.uid
        if (currentUid.isNullOrBlank() || currentUid != uid) {
            throw IllegalStateException("Unauthenticated session for settings")
        }
        val path = "users/$uid/settings/business"
        emitAll(
            userRoot(uid).collection("settings").document("business")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(BusinessSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: BusinessSettings(userId = uid)
                    } else {
                        BusinessSettings(userId = uid)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeCategories(uid: String): Flow<List<Category>> = observeCollection(uid, "categories")
    fun observeProducts(uid: String): Flow<List<Product>> = observeCollection(uid, "products")
    fun observeCustomers(uid: String): Flow<List<Customer>> = observeCollection(uid, "customers")
    fun observeSuppliers(uid: String): Flow<List<Supplier>> = observeCollection(uid, "suppliers")
    fun observeEmployees(uid: String): Flow<List<Employee>> = observeCollection(uid, "employees")
    fun observeInvoices(uid: String): Flow<List<SalesInvoice>> = observeCollection(uid, "sales_invoices")
    fun observeSalesPayments(uid: String): Flow<List<SalesPayment>> = observeCollection(uid, "sales_payments")
    fun observePurchases(uid: String): Flow<List<Purchase>> = observeCollection(uid, "purchases")
    fun observePurchasePayments(uid: String): Flow<List<PurchasePayment>> = observeCollection(uid, "purchase_payments")
    fun observeExpenses(uid: String): Flow<List<Expense>> = observeCollection(uid, "expenses")
    fun observeNotifications(uid: String): Flow<List<ErpNotification>> = observeCollection(uid, "notifications")
    fun observeAuditLogs(uid: String): Flow<List<AuditLog>> = observeCollection(uid, "audit_logs")
    fun observeStorefrontIntegrations(uid: String): Flow<List<StorefrontIntegration>> =
        observeCollection(uid, "storefront_integrations")
    fun observeStorefrontOrders(uid: String): Flow<List<StorefrontOrder>> =
        observeCollection(uid, "storefront_orders")

    suspend fun ensureTenantInitialized(displayName: String, email: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val settingsPath = "users/$uid/settings/business"
        return try {
            val settingsRef = userRoot(uid).collection("settings").document("business")
            val snap = settingsRef.get().await()
            if (!snap.exists()) {
                val safeName = displayName.ifBlank { "Administrator" }.take(100)
                val safeEmail = email.ifBlank { "admin@erp.com" }.take(120)
                val adminEmployeeId = "emp_admin_owner"
                val batch = db.batch()
                batch.set(
                    settingsRef,
                    mapOf(
                        "userId" to uid,
                        "businessName" to "NexERP Retail & Wholesale",
                        "businessAddress" to "",
                        "businessPhone" to "",
                        "businessEmail" to safeEmail,
                        "currencySymbol" to "₹",
                        "invoicePrefix" to "INV-",
                        "purchasePrefix" to "PO-",
                        "lowStockAlertsEnabled" to true,
                        "themeMode" to ThemeMode.SYSTEM.name,
                        "activeRole" to UserRole.ADMIN.name,
                        "activeEmployeeId" to adminEmployeeId,
                        "activeEmployeeName" to safeName,
                        "companyType" to CompanyType.RETAIL.name,
                        "registrationNumber" to "",
                        "taxId" to "",
                        "websiteUrl" to "",
                        "verificationStatus" to VerificationStatus.UNVERIFIED.name,
                        "companySetupCompleted" to false,
                        "onboardingCompleted" to false,
                        "startupStage" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val empRef = userRoot(uid).collection("employees").document(adminEmployeeId)
                batch.set(
                    empRef,
                    mapOf(
                        "userId" to uid,
                        "name" to safeName,
                        "email" to safeEmail,
                        "phone" to "+91 98765 43210",
                        "role" to UserRole.ADMIN.name,
                        "salary" to 75000.0,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                val walkInRef = userRoot(uid).collection("customers").document("cust_walkin")
                batch.set(
                    walkInRef,
                    mapOf(
                        "userId" to uid,
                        "name" to "Walk-in Customer",
                        "phone" to "",
                        "email" to "",
                        "address" to "Counter Sale",
                        "totalOrders" to 0L,
                        "totalSpent" to 0.0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, settingsPath)
            Result.failure(e)
        }
    }

    suspend fun saveBusinessSettings(settings: BusinessSettings): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/settings/business"
        return try {
            require(settings.businessName.isNotBlank()) { "Business name is required" }
            val ref = userRoot(uid).collection("settings").document("business")
            val snap = ref.get().await()
            val payload = mapOf(
                "userId" to uid,
                "businessName" to settings.businessName.trim().take(120),
                "businessAddress" to settings.businessAddress.trim().take(300),
                "businessPhone" to settings.businessPhone.trim().take(40),
                "businessEmail" to settings.businessEmail.trim().take(120),
                "currencySymbol" to settings.currencySymbol.trim().ifBlank { "₹" }.take(8),
                "invoicePrefix" to settings.invoicePrefix.trim().ifBlank { "INV-" }.take(16),
                "purchasePrefix" to settings.purchasePrefix.trim().ifBlank { "PO-" }.take(16),
                "lowStockAlertsEnabled" to settings.lowStockAlertsEnabled,
                "themeMode" to settings.resolvedThemeMode.name,
                "activeRole" to settings.resolvedActiveRole.name,
                "activeEmployeeId" to settings.activeEmployeeId.take(128),
                "activeEmployeeName" to settings.activeEmployeeName.ifBlank { "Administrator" }.take(100),
                "companyType" to settings.resolvedCompanyType.name,
                "registrationNumber" to settings.registrationNumber.trim().take(60),
                "taxId" to settings.taxId.trim().take(60),
                "websiteUrl" to settings.websiteUrl.trim().take(200),
                "verificationStatus" to settings.resolvedVerificationStatus.name,
                "companySetupCompleted" to settings.companySetupCompleted,
                "onboardingCompleted" to settings.onboardingCompleted,
                "startupStage" to settings.startupStage,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (snap.exists()) {
                ref.update(payload).await()
            } else {
                ref.set(payload + ("createdAt" to FieldValue.serverTimestamp())).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateOnboardingFlags(
        companySetupCompleted: Boolean? = null,
        onboardingCompleted: Boolean? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/settings/business"
        return try {
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (companySetupCompleted != null) updates["companySetupCompleted"] = companySetupCompleted
            if (onboardingCompleted != null) updates["onboardingCompleted"] = onboardingCompleted
            userRoot(uid).collection("settings").document("business").update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun switchActiveOperator(role: UserRole, employeeId: String, employeeName: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/settings/business"
        return try {
            userRoot(uid).collection("settings").document("business").update(
                mapOf(
                    "activeRole" to role.name,
                    "activeEmployeeId" to employeeId.take(128),
                    "activeEmployeeName" to employeeName.ifBlank { role.label }.take(100),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createCategory(name: String, description: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docId = "cat_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "users/$uid/categories/$docId"
        return try {
            require(name.isNotBlank()) { "Category name cannot be empty" }
            userRoot(uid).collection("categories").document(docId).set(
                mapOf(
                    "userId" to uid,
                    "name" to name.trim().take(80),
                    "description" to description.trim().take(250),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(categoryId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/categories/$categoryId"
        return try {
            require(categoryId.isNotBlank())
            userRoot(uid).collection("categories").document(categoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertProduct(product: Product): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val isNew = product.id.isBlank()
        val docId = if (isNew) "prod_${UUID.randomUUID().toString().replace("-", "").take(12)}" else product.id
        val path = "users/$uid/products/$docId"
        return try {
            require(product.name.isNotBlank()) { "Product name is required" }
            require(product.categoryId.isNotBlank() && product.categoryName.isNotBlank()) { "Category is required" }
            require(product.purchasePrice >= 0 && product.sellingPrice >= 0) { "Prices cannot be negative" }
            require(product.stockQty >= 0 && product.reorderLevel >= 0) { "Stock and reorder level cannot be negative" }

            val docRef = userRoot(uid).collection("products").document(docId)
            val baseFields = mapOf(
                "name" to product.name.trim().take(120),
                "sku" to product.sku.trim().take(60),
                "categoryId" to product.categoryId,
                "categoryName" to product.categoryName.trim().take(80),
                "purchasePrice" to product.purchasePrice,
                "sellingPrice" to product.sellingPrice,
                "stockQty" to product.stockQty,
                "reorderLevel" to product.reorderLevel,
                "unit" to product.unit.trim().ifBlank { "pcs" }.take(30),
                "lastStockUpdatedAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                docRef.set(
                    baseFields + mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.update(baseFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteProduct(productId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/products/$productId"
        return try {
            require(productId.isNotBlank())
            userRoot(uid).collection("products").document(productId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertCustomer(customer: Customer): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val isNew = customer.id.isBlank()
        val docId = if (isNew) "cust_${UUID.randomUUID().toString().replace("-", "").take(12)}" else customer.id
        val path = "users/$uid/customers/$docId"
        return try {
            require(customer.name.isNotBlank()) { "Customer name is required" }
            val ref = userRoot(uid).collection("customers").document(docId)
            val fields = mapOf(
                "name" to customer.name.trim().take(100),
                "phone" to customer.phone.trim().take(40),
                "email" to customer.email.trim().take(120),
                "address" to customer.address.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                ref.set(
                    fields + mapOf(
                        "userId" to uid,
                        "totalOrders" to 0L,
                        "totalSpent" to 0.0,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createQuickCustomer(name: String, phone: String): Result<Customer> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docId = "cust_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "users/$uid/customers/$docId"
        return try {
            require(name.isNotBlank()) { "Customer name is required" }
            val trimmedName = name.trim().take(100)
            val trimmedPhone = phone.trim().take(40)
            userRoot(uid).collection("customers").document(docId).set(
                mapOf(
                    "userId" to uid,
                    "name" to trimmedName,
                    "phone" to trimmedPhone,
                    "email" to "",
                    "address" to "",
                    "totalOrders" to 0L,
                    "totalSpent" to 0.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Customer(id = docId, userId = uid, name = trimmedName, phone = trimmedPhone))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomer(customerId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/customers/$customerId"
        return try {
            userRoot(uid).collection("customers").document(customerId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertSupplier(supplier: Supplier): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val isNew = supplier.id.isBlank()
        val docId = if (isNew) "sup_${UUID.randomUUID().toString().replace("-", "").take(12)}" else supplier.id
        val path = "users/$uid/suppliers/$docId"
        return try {
            require(supplier.name.isNotBlank()) { "Supplier name is required" }
            val ref = userRoot(uid).collection("suppliers").document(docId)
            val fields = mapOf(
                "name" to supplier.name.trim().take(100),
                "phone" to supplier.phone.trim().take(40),
                "email" to supplier.email.trim().take(120),
                "address" to supplier.address.trim().take(300),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                ref.set(
                    fields + mapOf(
                        "userId" to uid,
                        "totalOrders" to 0L,
                        "totalSupplied" to 0.0,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSupplier(supplierId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/suppliers/$supplierId"
        return try {
            userRoot(uid).collection("suppliers").document(supplierId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertEmployee(employee: Employee): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val isNew = employee.id.isBlank()
        val docId = if (isNew) "emp_${UUID.randomUUID().toString().replace("-", "").take(12)}" else employee.id
        val path = "users/$uid/employees/$docId"
        return try {
            require(employee.name.isNotBlank() && employee.email.length >= 3) { "Valid name and email required" }
            require(employee.salary >= 0) { "Salary cannot be negative" }
            val ref = userRoot(uid).collection("employees").document(docId)
            val fields = mapOf(
                "name" to employee.name.trim().take(100),
                "email" to employee.email.trim().take(120),
                "phone" to employee.phone.trim().take(40),
                "role" to employee.resolvedRole.name,
                "salary" to employee.salary,
                "active" to employee.active,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                ref.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                ref.update(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteEmployee(employeeId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/employees/$employeeId"
        return try {
            userRoot(uid).collection("employees").document(employeeId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertExpense(expense: Expense): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val isNew = expense.id.isBlank()
        val docId = if (isNew) "exp_${UUID.randomUUID().toString().replace("-", "").take(12)}" else expense.id
        val path = "users/$uid/expenses/$docId"
        return try {
            require(expense.category.isNotBlank() && expense.description.isNotBlank()) { "Category and description required" }
            require(expense.amount > 0) { "Expense amount must be greater than zero" }
            val ref = userRoot(uid).collection("expenses").document(docId)
            val fields = mapOf(
                "employeeId" to expense.employeeId.take(128),
                "employeeName" to expense.employeeName.ifBlank { "Administrator" }.take(100),
                "category" to expense.category.trim().take(60),
                "description" to expense.description.trim().take(300),
                "amount" to expense.amount,
                "paymentMethod" to expense.resolvedPaymentMethod.name,
                "expenseDate" to (expense.expenseDate ?: FieldValue.serverTimestamp()),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                ref.set(fields + mapOf("userId" to uid, "createdAt" to FieldValue.serverTimestamp())).await()
            } else {
                ref.update(fields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteExpense(expenseId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/expenses/$expenseId"
        return try {
            userRoot(uid).collection("expenses").document(expenseId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/notifications/$notificationId"
        return try {
            userRoot(uid).collection("notifications").document(notificationId).update("read", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markAllNotificationsRead(ids: List<String>): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/notifications"
        return try {
            if (ids.isEmpty()) return Result.success(Unit)
            val batch = db.batch()
            ids.take(100).forEach { id ->
                batch.update(userRoot(uid).collection("notifications").document(id), "read", true)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun upsertStorefrontIntegration(integration: StorefrontIntegration): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val isNew = integration.id.isBlank()
        val docId = if (isNew) "store_${UUID.randomUUID().toString().replace("-", "").take(12)}" else integration.id
        val path = "users/$uid/storefront_integrations/$docId"
        return try {
            require(integration.storeName.isNotBlank()) { "Store name is required" }
            val ref = userRoot(uid).collection("storefront_integrations").document(docId)
            val fields = mapOf(
                "storeName" to integration.storeName.trim().take(100),
                "platform" to integration.resolvedPlatform.name,
                "endpointUrl" to integration.endpointUrl.trim().take(400),
                "apiKeyHeader" to integration.apiKeyHeader.trim().take(256),
                "autoSyncEnabled" to integration.autoSyncEnabled,
                "autoProcessOrders" to integration.autoProcessOrders,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isNew) {
                ref.set(
                    fields + mapOf(
                        "userId" to uid,
                        "ordersProcessedCount" to 0L,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(fields).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isNew) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStorefrontIntegration(integrationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/storefront_integrations/$integrationId"
        return try {
            userRoot(uid).collection("storefront_integrations").document(integrationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun touchIntegrationSynced(integrationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/storefront_integrations/$integrationId"
        return try {
            userRoot(uid).collection("storefront_integrations").document(integrationId).update(
                mapOf(
                    "lastSyncedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun enqueueExternalOrders(
        integrationId: String,
        storeName: String,
        orders: List<ParsedExternalOrder>
    ): Result<Int> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/storefront_orders"
        if (orders.isEmpty()) return Result.success(0)
        return try {
            val root = userRoot(uid)
            val batchList = orders.take(25)
            val insertedCount = db.runTransaction { tx ->
                val checks = batchList.map { order ->
                    val safeExt = order.externalOrderId
                        .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                        .trim('_')
                        .take(80)
                        .ifBlank { UUID.randomUUID().toString().replace("-", "").take(10) }
                    val docId = "ord_$safeExt".take(120)
                    val ref = root.collection("storefront_orders").document(docId)
                    Triple(order, ref, tx.get(ref))
                }

                var added = 0
                for ((order, ref, snap) in checks) {
                    if (snap.exists()) continue
                    val itemMaps = order.items.take(50).map { item ->
                        mapOf(
                            "productId" to item.productId.take(128),
                            "sku" to item.sku.take(60),
                            "productName" to item.productName.take(120),
                            "quantity" to item.quantity.coerceAtLeast(1L),
                            "unitPrice" to item.unitPrice.coerceAtLeast(0.0),
                            "lineTotal" to item.lineTotal.coerceAtLeast(0.0)
                        )
                    }
                    if (itemMaps.isEmpty()) continue
                    tx.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "externalOrderId" to order.externalOrderId.take(80),
                            "integrationId" to integrationId.take(128),
                            "storeName" to storeName.ifBlank { "Online Store" }.take(100),
                            "customerName" to order.customerName.ifBlank { "Online Customer" }.take(100),
                            "customerPhone" to order.customerPhone.take(40),
                            "customerEmail" to order.customerEmail.take(120),
                            "items" to itemMaps,
                            "totalAmount" to order.totalAmount.coerceAtLeast(0.0),
                            "paymentStatus" to if (order.paymentStatus == InvoiceStatus.PENDING) "PENDING" else "PAID",
                            "paymentMethod" to order.paymentMethod.name,
                            "syncStatus" to OrderSyncStatus.PENDING.name,
                            "errorMessage" to "",
                            "linkedInvoiceId" to "",
                            "orderedAt" to FieldValue.serverTimestamp(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    added++
                }
                added
            }.await()
            Result.success(insertedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun resetFailedOrderToPending(orderId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/storefront_orders/$orderId"
        return try {
            userRoot(uid).collection("storefront_orders").document(orderId).update(
                mapOf(
                    "syncStatus" to OrderSyncStatus.PENDING.name,
                    "errorMessage" to "",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun seedSampleBusinessData(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/products"
        return try {
            val batch = db.batch()
            val root = userRoot(uid)

            val catElec = "cat_electronics"
            val catOffice = "cat_office"
            val catAcc = "cat_accessories"

            listOf(
                Triple(catElec, "Electronics", "POS terminals, printers, and barcode scanners"),
                Triple(catOffice, "Office Supplies", "Thermal paper rolls, labels, and stationery"),
                Triple(catAcc, "Accessories", "Cables, stands, and power adapters")
            ).forEach { (id, name, desc) ->
                batch.set(
                    root.collection("categories").document(id),
                    mapOf(
                        "userId" to uid,
                        "name" to name,
                        "description" to desc,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            data class SeedProd(
                val id: String, val sku: String, val name: String, val catId: String, val catName: String,
                val buy: Double, val sell: Double, val qty: Long, val reorder: Long, val unit: String
            )

            val seedProducts = listOf(
                SeedProd("prod_scanner_01", "NX-101", "2D Wireless Barcode Scanner", catElec, "Electronics", 1650.0, 2499.0, 18, 5, "pcs"),
                SeedProd("prod_printer_02", "NX-102", "80mm Thermal Receipt Printer", catElec, "Electronics", 3400.0, 4850.0, 4, 5, "pcs"),
                SeedProd("prod_drawer_03", "NX-103", "Heavy-Duty RJ11 Cash Drawer", catElec, "Electronics", 2100.0, 3150.0, 9, 4, "pcs"),
                SeedProd("prod_rolls_04", "NX-201", "Thermal Paper Rolls (Pack of 10)", catOffice, "Office Supplies", 320.0, 520.0, 42, 10, "packs"),
                SeedProd("prod_labels_05", "NX-202", "Adhesive Barcode Labels (1000ct)", catOffice, "Office Supplies", 240.0, 420.0, 0, 8, "rolls"),
                SeedProd("prod_stand_06", "NX-301", "Aluminum Swivel Tablet POS Stand", catAcc, "Accessories", 880.0, 1450.0, 14, 4, "pcs")
            )
            seedProducts.forEach { p ->
                batch.set(
                    root.collection("products").document(p.id),
                    mapOf(
                        "userId" to uid,
                        "name" to p.name,
                        "sku" to p.sku,
                        "categoryId" to p.catId,
                        "categoryName" to p.catName,
                        "purchasePrice" to p.buy,
                        "sellingPrice" to p.sell,
                        "stockQty" to p.qty,
                        "reorderLevel" to p.reorder,
                        "unit" to p.unit,
                        "lastStockUpdatedAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            // Seed demo employees (Admin, Manager, Sales Associate)
            batch.set(
                root.collection("employees").document("emp_rohan"),
                mapOf(
                    "userId" to uid,
                    "name" to "Rohan Sharma",
                    "email" to "rohan@erp.com",
                    "phone" to "+91 98201 11223",
                    "role" to UserRole.MANAGER.name,
                    "salary" to 48000.0,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                root.collection("employees").document("emp_priya"),
                mapOf(
                    "userId" to uid,
                    "name" to "Priya Nair",
                    "email" to "priya@erp.com",
                    "phone" to "+91 98201 44556",
                    "role" to UserRole.SALES_ASSOCIATE.name,
                    "salary" to 32000.0,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Customers
            batch.set(
                root.collection("customers").document("cust_metro"),
                mapOf(
                    "userId" to uid,
                    "name" to "Metro Fresh Mart",
                    "phone" to "+91 98450 22334",
                    "email" to "accounts@metrofresh.in",
                    "address" to "Indiranagar 100ft Rd, Bengaluru",
                    "totalOrders" to 1L,
                    "totalSpent" to 9698.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                root.collection("customers").document("cust_zenith"),
                mapOf(
                    "userId" to uid,
                    "name" to "Zenith Pharmacy",
                    "phone" to "+91 99001 77889",
                    "email" to "procurement@zenithpharma.in",
                    "address" to "Koregaon Park, Pune",
                    "totalOrders" to 1L,
                    "totalSpent" to 7349.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Suppliers
            batch.set(
                root.collection("suppliers").document("sup_apex"),
                mapOf(
                    "userId" to uid,
                    "name" to "Apex Hardware Distributors",
                    "phone" to "+91 98111 55443",
                    "email" to "orders@apexdist.in",
                    "address" to "Lamington Road, Mumbai",
                    "totalOrders" to 1L,
                    "totalSupplied" to 28500.0,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Sample Paid & Pending Invoices
            batch.set(
                root.collection("sales_invoices").document("inv_seed_1001"),
                mapOf(
                    "userId" to uid,
                    "invoiceNumber" to "INV-1001",
                    "customerId" to "cust_metro",
                    "customerName" to "Metro Fresh Mart",
                    "customerPhone" to "+91 98450 22334",
                    "employeeId" to "emp_priya",
                    "employeeName" to "Priya Nair",
                    "items" to listOf(
                        mapOf("productId" to "prod_scanner_01", "productName" to "2D Wireless Barcode Scanner", "quantity" to 2L, "unitPrice" to 2499.0, "lineTotal" to 4998.0),
                        mapOf("productId" to "prod_printer_02", "productName" to "80mm Thermal Receipt Printer", "quantity" to 1L, "unitPrice" to 4850.0, "lineTotal" to 4850.0)
                    ),
                    "totalAmount" to 9848.0,
                    "amountPaid" to 9848.0,
                    "paymentStatus" to InvoiceStatus.PAID.name,
                    "paymentMethod" to PaymentMethod.UPI.name,
                    "notes" to "Delivered with 1-year warranty",
                    "invoiceDate" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                root.collection("sales_payments").document("pay_seed_1001"),
                mapOf(
                    "userId" to uid,
                    "invoiceId" to "inv_seed_1001",
                    "invoiceNumber" to "INV-1001",
                    "amount" to 9848.0,
                    "paymentMethod" to PaymentMethod.UPI.name,
                    "notes" to "Full UPI settlement",
                    "paidAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                root.collection("sales_invoices").document("inv_seed_1002"),
                mapOf(
                    "userId" to uid,
                    "invoiceNumber" to "INV-1002",
                    "customerId" to "cust_zenith",
                    "customerName" to "Zenith Pharmacy",
                    "customerPhone" to "+91 99001 77889",
                    "employeeId" to "emp_rohan",
                    "employeeName" to "Rohan Sharma",
                    "items" to listOf(
                        mapOf("productId" to "prod_drawer_03", "productName" to "Heavy-Duty RJ11 Cash Drawer", "quantity" to 2L, "unitPrice" to 3150.0, "lineTotal" to 6300.0),
                        mapOf("productId" to "prod_rolls_04", "productName" to "Thermal Paper Rolls (Pack of 10)", "quantity" to 2L, "unitPrice" to 520.0, "lineTotal" to 1040.0)
                    ),
                    "totalAmount" to 7340.0,
                    "amountPaid" to 3500.0,
                    "paymentStatus" to InvoiceStatus.PENDING.name,
                    "paymentMethod" to PaymentMethod.BANK_TRANSFER.name,
                    "notes" to "Balance due within 7 days",
                    "invoiceDate" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                root.collection("sales_payments").document("pay_seed_1002"),
                mapOf(
                    "userId" to uid,
                    "invoiceId" to "inv_seed_1002",
                    "invoiceNumber" to "INV-1002",
                    "amount" to 3500.0,
                    "paymentMethod" to PaymentMethod.BANK_TRANSFER.name,
                    "notes" to "Advance deposit",
                    "paidAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            // Sample Purchase Order
            batch.set(
                root.collection("purchases").document("po_seed_2001"),
                mapOf(
                    "userId" to uid,
                    "purchaseNumber" to "PO-2001",
                    "supplierId" to "sup_apex",
                    "supplierName" to "Apex Hardware Distributors",
                    "employeeId" to "emp_rohan",
                    "employeeName" to "Rohan Sharma",
                    "items" to listOf(
                        mapOf("productId" to "prod_scanner_01", "productName" to "2D Wireless Barcode Scanner", "quantity" to 10L, "unitPrice" to 1650.0, "lineTotal" to 16500.0),
                        mapOf("productId" to "prod_printer_02", "productName" to "80mm Thermal Receipt Printer", "quantity" to 3L, "unitPrice" to 3400.0, "lineTotal" to 10200.0)
                    ),
                    "totalCost" to 26700.0,
                    "amountPaid" to 26700.0,
                    "status" to PurchaseStatus.COMPLETED.name,
                    "paymentStatus" to PurchasePaymentStatus.PAID.name,
                    "paymentMethod" to PaymentMethod.BANK_TRANSFER.name,
                    "stockReceived" to true,
                    "purchaseDate" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Sample Expenses
            batch.set(
                root.collection("expenses").document("exp_seed_1"),
                mapOf(
                    "userId" to uid,
                    "employeeId" to "emp_admin_owner",
                    "employeeName" to "Administrator",
                    "category" to "Rent",
                    "description" to "Monthly Warehouse & Office Lease",
                    "amount" to 12000.0,
                    "paymentMethod" to PaymentMethod.BANK_TRANSFER.name,
                    "expenseDate" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                root.collection("expenses").document("exp_seed_2"),
                mapOf(
                    "userId" to uid,
                    "employeeId" to "emp_rohan",
                    "employeeName" to "Rohan Sharma",
                    "category" to "Utilities",
                    "description" to "Electricity & Fiber Internet",
                    "amount" to 2450.0,
                    "paymentMethod" to PaymentMethod.UPI.name,
                    "expenseDate" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            // Stock Alerts
            batch.set(
                root.collection("notifications").document("notif_seed_oos"),
                mapOf(
                    "userId" to uid,
                    "type" to NotificationType.OUT_OF_STOCK.name,
                    "title" to "Out of Stock: Adhesive Barcode Labels",
                    "message" to "Current stock is 0 rolls (reorder level 8). Create a purchase order.",
                    "referenceId" to "prod_labels_05",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                root.collection("notifications").document("notif_seed_low"),
                mapOf(
                    "userId" to uid,
                    "type" to NotificationType.LOW_STOCK.name,
                    "title" to "Low Stock: 80mm Thermal Receipt Printer",
                    "message" to "Only 4 pcs left in inventory (reorder threshold: 5).",
                    "referenceId" to "prod_printer_02",
                    "read" to false,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
