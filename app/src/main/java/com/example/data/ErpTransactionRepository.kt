package com.example.data

import com.example.model.InvoiceStatus
import com.example.model.LineItem
import com.example.model.NotificationType
import com.example.model.OrderSyncStatus
import com.example.model.PaymentMethod
import com.example.model.Product
import com.example.model.PurchasePaymentStatus
import com.example.model.PurchaseStatus
import com.example.model.StorefrontOrder
import com.example.model.UserRole
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class StorefrontProcessResult(
    val processed: Boolean,
    val invoiceId: String = "",
    val errorMessage: String = ""
)

class ErpTransactionRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid ?: throw IllegalStateException("User must be signed in with Google.")

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    suspend fun createSaleInvoice(
        idempotencyKey: String,
        invoiceNumber: String,
        customerId: String,
        customerName: String,
        customerPhone: String,
        employeeId: String,
        employeeName: String,
        actorRole: UserRole,
        items: List<LineItem>,
        amountPaid: Double,
        paymentMethod: PaymentMethod,
        notes: String
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/sales_invoices/$idempotencyKey"
        return try {
            require(items.isNotEmpty() && items.size <= 50) { "Invoice must contain 1 to 50 items" }
            require(amountPaid >= 0.0) { "Amount paid cannot be negative" }

            val totalAmount = items.sumOf { it.lineTotal }
            val effectivePaid = amountPaid.coerceAtMost(totalAmount)
            val status = if (effectivePaid >= totalAmount - 0.01) InvoiceStatus.PAID else InvoiceStatus.PENDING

            val root = userRoot(uid)
            val invoiceRef = root.collection("sales_invoices").document(idempotencyKey)
            val customerRef = root.collection("customers").document(customerId)

            db.runTransaction { tx ->
                // 1. ALL READS FIRST (Firestore transaction invariant)
                val existingInv = tx.get(invoiceRef)
                if (existingInv.exists()) {
                    // Idempotent replay: return cleanly without double-deducting inventory
                    return@runTransaction
                }

                val customerSnap = tx.get(customerRef)
                val productSnaps = items.map { item ->
                    val prodRef = root.collection("products").document(item.productId)
                    item to (prodRef to tx.get(prodRef))
                }

                // 2. VALIDATE STOCK (Never allow negative inventory)
                val newStocks = mutableListOf<Triple<com.google.firebase.firestore.DocumentReference, Long, Pair<String, Long>>>()
                for ((item, pair) in productSnaps) {
                    val (prodRef, snap) = pair
                    if (!snap.exists()) {
                        throw InsufficientStockException("Product '${item.productName}' no longer exists.")
                    }
                    val currentStock = snap.getLong("stockQty") ?: 0L
                    val reorderLevel = snap.getLong("reorderLevel") ?: 0L
                    if (currentStock < item.quantity) {
                        throw InsufficientStockException(
                            "Insufficient stock for '${item.productName}': available $currentStock, requested ${item.quantity}."
                        )
                    }
                    val updatedStock = currentStock - item.quantity
                    newStocks.add(Triple(prodRef, updatedStock, item.productName to reorderLevel))
                }

                // 3. ALL WRITES AFTER READS
                for ((prodRef, updatedStock, meta) in newStocks) {
                    val (prodName, reorderLevel) = meta
                    tx.update(
                        prodRef,
                        mapOf(
                            "stockQty" to updatedStock,
                            "lastStockUpdatedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (updatedStock == 0L) {
                        val notifRef = root.collection("notifications").document("notif_${UUID.randomUUID().toString().replace("-", "").take(12)}")
                        tx.set(
                            notifRef,
                            mapOf(
                                "userId" to uid,
                                "type" to NotificationType.OUT_OF_STOCK.name,
                                "title" to "Out of Stock: $prodName".take(120),
                                "message" to "$prodName reached 0 units after sale $invoiceNumber.".take(400),
                                "referenceId" to prodRef.id,
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else if (updatedStock <= reorderLevel) {
                        val notifRef = root.collection("notifications").document("notif_${UUID.randomUUID().toString().replace("-", "").take(12)}")
                        tx.set(
                            notifRef,
                            mapOf(
                                "userId" to uid,
                                "type" to NotificationType.LOW_STOCK.name,
                                "title" to "Low Stock: $prodName".take(120),
                                "message" to "$prodName has $updatedStock units left (reorder level: $reorderLevel).".take(400),
                                "referenceId" to prodRef.id,
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (customerSnap.exists()) {
                    val prevOrders = customerSnap.getLong("totalOrders") ?: 0L
                    val prevSpent = (customerSnap.get("totalSpent") as? Number)?.toDouble() ?: 0.0
                    tx.update(
                        customerRef,
                        mapOf(
                            "totalOrders" to (prevOrders + 1L),
                            "totalSpent" to (prevSpent + totalAmount),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val itemMaps = items.map {
                    mapOf(
                        "productId" to it.productId,
                        "productName" to it.productName.take(120),
                        "quantity" to it.quantity,
                        "unitPrice" to it.unitPrice,
                        "lineTotal" to it.lineTotal
                    )
                }

                tx.set(
                    invoiceRef,
                    mapOf(
                        "userId" to uid,
                        "invoiceNumber" to invoiceNumber.take(50),
                        "customerId" to customerId,
                        "customerName" to customerName.take(100),
                        "customerPhone" to customerPhone.take(40),
                        "employeeId" to employeeId.take(128),
                        "employeeName" to employeeName.ifBlank { "Staff" }.take(100),
                        "items" to itemMaps,
                        "totalAmount" to totalAmount,
                        "amountPaid" to effectivePaid,
                        "paymentStatus" to status.name,
                        "paymentMethod" to paymentMethod.name,
                        "notes" to notes.take(400),
                        "invoiceDate" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (effectivePaid > 0.0) {
                    val payRef = root.collection("sales_payments").document("pay_$idempotencyKey")
                    tx.set(
                        payRef,
                        mapOf(
                            "userId" to uid,
                            "invoiceId" to idempotencyKey,
                            "invoiceNumber" to invoiceNumber.take(50),
                            "amount" to effectivePaid,
                            "paymentMethod" to paymentMethod.name,
                            "notes" to "Initial invoice payment",
                            "paidAt" to FieldValue.serverTimestamp(),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val saleNotifRef = root.collection("notifications").document("notif_sale_$idempotencyKey")
                tx.set(
                    saleNotifRef,
                    mapOf(
                        "userId" to uid,
                        "type" to if (status == InvoiceStatus.PAID) NotificationType.NEW_SALE.name else NotificationType.PENDING_PAYMENT.name,
                        "title" to "${if (status == InvoiceStatus.PAID) "New Sale" else "Pending Invoice"}: $invoiceNumber".take(120),
                        "message" to "Customer: $customerName • Total: ₹${"%.2f".format(totalAmount)} (${status.label})".take(400),
                        "referenceId" to idempotencyKey,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditRef = root.collection("audit_logs").document("log_$idempotencyKey")
                tx.set(
                    auditRef,
                    mapOf(
                        "userId" to uid,
                        "actorName" to employeeName.ifBlank { "Staff" }.take(100),
                        "actorRole" to actorRole.name,
                        "action" to "CREATE_SALE_INVOICE",
                        "entityType" to "sales_invoice",
                        "entityId" to idempotencyKey,
                        "summary" to "Created $invoiceNumber for $customerName (₹${"%.2f".format(totalAmount)})".take(400),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(idempotencyKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordSalePayment(
        paymentIdempotencyKey: String,
        invoiceId: String,
        amount: Double,
        paymentMethod: PaymentMethod,
        notes: String,
        actorName: String,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/sales_invoices/$invoiceId"
        return try {
            require(amount > 0.0) { "Payment amount must be greater than zero" }
            val root = userRoot(uid)
            val invRef = root.collection("sales_invoices").document(invoiceId)
            val payRef = root.collection("sales_payments").document(paymentIdempotencyKey)

            db.runTransaction { tx ->
                val paySnap = tx.get(payRef)
                if (paySnap.exists()) return@runTransaction

                val invSnap = tx.get(invRef)
                require(invSnap.exists()) { "Invoice not found" }
                val currentStatus = invSnap.getString("paymentStatus") ?: InvoiceStatus.PENDING.name
                require(currentStatus != InvoiceStatus.CANCELLED.name) { "Cannot pay a cancelled invoice" }
                require(currentStatus == InvoiceStatus.PENDING.name) { "Invoice is already paid" }

                val totalAmount = (invSnap.get("totalAmount") as? Number)?.toDouble() ?: 0.0
                val currentPaid = (invSnap.get("amountPaid") as? Number)?.toDouble() ?: 0.0
                val invoiceNumber = invSnap.getString("invoiceNumber") ?: invoiceId
                val updatedPaid = (currentPaid + amount).coerceAtMost(totalAmount)
                val newStatus = if (updatedPaid >= totalAmount - 0.01) InvoiceStatus.PAID.name else InvoiceStatus.PENDING.name

                tx.update(
                    invRef,
                    mapOf(
                        "amountPaid" to updatedPaid,
                        "paymentStatus" to newStatus,
                        "paymentMethod" to paymentMethod.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    payRef,
                    mapOf(
                        "userId" to uid,
                        "invoiceId" to invoiceId,
                        "invoiceNumber" to invoiceNumber,
                        "amount" to amount,
                        "paymentMethod" to paymentMethod.name,
                        "notes" to notes.take(300),
                        "paidAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditRef = root.collection("audit_logs").document("log_$paymentIdempotencyKey")
                tx.set(
                    auditRef,
                    mapOf(
                        "userId" to uid,
                        "actorName" to actorName.ifBlank { "Staff" }.take(100),
                        "actorRole" to actorRole.name,
                        "action" to "RECORD_SALE_PAYMENT",
                        "entityType" to "sales_invoice",
                        "entityId" to invoiceId,
                        "summary" to "Recorded ₹${"%.2f".format(amount)} on $invoiceNumber ($newStatus)".take(400),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelSaleInvoice(
        invoiceId: String,
        items: List<LineItem>,
        actorName: String,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/sales_invoices/$invoiceId"
        return try {
            val root = userRoot(uid)
            val invRef = root.collection("sales_invoices").document(invoiceId)

            db.runTransaction { tx ->
                val invSnap = tx.get(invRef)
                require(invSnap.exists()) { "Invoice not found" }
                val status = invSnap.getString("paymentStatus") ?: InvoiceStatus.PENDING.name
                require(status != InvoiceStatus.CANCELLED.name) { "Invoice is already cancelled" }
                val invoiceNumber = invSnap.getString("invoiceNumber") ?: invoiceId

                val prodSnaps = items.map { item ->
                    val ref = root.collection("products").document(item.productId)
                    item to (ref to tx.get(ref))
                }

                for ((item, pair) in prodSnaps) {
                    val (ref, snap) = pair
                    if (snap.exists()) {
                        val currentStock = snap.getLong("stockQty") ?: 0L
                        tx.update(
                            ref,
                            mapOf(
                                "stockQty" to (currentStock + item.quantity),
                                "lastStockUpdatedAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                tx.update(
                    invRef,
                    mapOf(
                        "paymentStatus" to InvoiceStatus.CANCELLED.name,
                        "notes" to "Cancelled & stock restored",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditRef = root.collection("audit_logs").document("log_cancel_${UUID.randomUUID().toString().replace("-", "").take(10)}")
                tx.set(
                    auditRef,
                    mapOf(
                        "userId" to uid,
                        "actorName" to actorName.ifBlank { "Staff" }.take(100),
                        "actorRole" to actorRole.name,
                        "action" to "CANCEL_INVOICE",
                        "entityType" to "sales_invoice",
                        "entityId" to invoiceId,
                        "summary" to "Cancelled $invoiceNumber and restored stock".take(400),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun createPurchaseOrder(
        idempotencyKey: String,
        purchaseNumber: String,
        supplierId: String,
        supplierName: String,
        employeeId: String,
        employeeName: String,
        actorRole: UserRole,
        items: List<LineItem>,
        status: PurchaseStatus,
        amountPaid: Double,
        paymentMethod: PaymentMethod
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/purchases/$idempotencyKey"
        return try {
            require(items.isNotEmpty() && items.size <= 50) { "Purchase must include 1 to 50 items" }
            require(amountPaid >= 0.0) { "Amount paid cannot be negative" }
            val totalCost = items.sumOf { it.lineTotal }
            val effectivePaid = amountPaid.coerceAtMost(totalCost)
            val payStatus = when {
                effectivePaid >= totalCost - 0.01 -> PurchasePaymentStatus.PAID
                effectivePaid > 0.0 -> PurchasePaymentStatus.PARTIAL
                else -> PurchasePaymentStatus.PENDING
            }
            val receiveStockNow = (status == PurchaseStatus.COMPLETED)

            val root = userRoot(uid)
            val purchaseRef = root.collection("purchases").document(idempotencyKey)
            val supplierRef = root.collection("suppliers").document(supplierId)

            db.runTransaction { tx ->
                val existingPo = tx.get(purchaseRef)
                if (existingPo.exists()) return@runTransaction

                val supplierSnap = tx.get(supplierRef)
                val prodSnaps = if (receiveStockNow) {
                    items.map { item ->
                        val ref = root.collection("products").document(item.productId)
                        item to (ref to tx.get(ref))
                    }
                } else {
                    emptyList()
                }

                if (receiveStockNow) {
                    for ((item, pair) in prodSnaps) {
                        val (ref, snap) = pair
                        if (snap.exists()) {
                            val currentQty = snap.getLong("stockQty") ?: 0L
                            tx.update(
                                ref,
                                mapOf(
                                    "stockQty" to (currentQty + item.quantity),
                                    "purchasePrice" to item.unitPrice,
                                    "lastStockUpdatedAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                if (supplierSnap.exists()) {
                    val prevOrders = supplierSnap.getLong("totalOrders") ?: 0L
                    val prevSupplied = (supplierSnap.get("totalSupplied") as? Number)?.toDouble() ?: 0.0
                    tx.update(
                        supplierRef,
                        mapOf(
                            "totalOrders" to (prevOrders + 1L),
                            "totalSupplied" to (prevSupplied + totalCost),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val itemMaps = items.map {
                    mapOf(
                        "productId" to it.productId,
                        "productName" to it.productName.take(120),
                        "quantity" to it.quantity,
                        "unitPrice" to it.unitPrice,
                        "lineTotal" to it.lineTotal
                    )
                }

                tx.set(
                    purchaseRef,
                    mapOf(
                        "userId" to uid,
                        "purchaseNumber" to purchaseNumber.take(50),
                        "supplierId" to supplierId,
                        "supplierName" to supplierName.take(100),
                        "employeeId" to employeeId.take(128),
                        "employeeName" to employeeName.ifBlank { "Staff" }.take(100),
                        "items" to itemMaps,
                        "totalCost" to totalCost,
                        "amountPaid" to effectivePaid,
                        "status" to status.name,
                        "paymentStatus" to payStatus.name,
                        "paymentMethod" to paymentMethod.name,
                        "stockReceived" to receiveStockNow,
                        "purchaseDate" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (effectivePaid > 0.0) {
                    val payRef = root.collection("purchase_payments").document("ppay_$idempotencyKey")
                    tx.set(
                        payRef,
                        mapOf(
                            "userId" to uid,
                            "purchaseId" to idempotencyKey,
                            "purchaseNumber" to purchaseNumber.take(50),
                            "amount" to effectivePaid,
                            "paymentMethod" to paymentMethod.name,
                            "notes" to "Initial purchase payment",
                            "paidAt" to FieldValue.serverTimestamp(),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (receiveStockNow) {
                    val notifRef = root.collection("notifications").document("notif_po_$idempotencyKey")
                    tx.set(
                        notifRef,
                        mapOf(
                            "userId" to uid,
                            "type" to NotificationType.PURCHASE_COMPLETED.name,
                            "title" to "Stock Received: $purchaseNumber".take(120),
                            "message" to "Inventory replenished from $supplierName (₹${"%.2f".format(totalCost)}).".take(400),
                            "referenceId" to idempotencyKey,
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val auditRef = root.collection("audit_logs").document("log_po_$idempotencyKey")
                tx.set(
                    auditRef,
                    mapOf(
                        "userId" to uid,
                        "actorName" to employeeName.ifBlank { "Staff" }.take(100),
                        "actorRole" to actorRole.name,
                        "action" to "CREATE_PURCHASE",
                        "entityType" to "purchase",
                        "entityId" to idempotencyKey,
                        "summary" to "Created $purchaseNumber from $supplierName (${status.label})".take(400),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(idempotencyKey)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun completePurchaseOrder(
        purchaseId: String,
        items: List<LineItem>,
        actorName: String,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/purchases/$purchaseId"
        return try {
            val root = userRoot(uid)
            val poRef = root.collection("purchases").document(purchaseId)

            db.runTransaction { tx ->
                val poSnap = tx.get(poRef)
                require(poSnap.exists()) { "Purchase order not found" }
                val alreadyReceived = poSnap.getBoolean("stockReceived") ?: false
                val currentStatus = poSnap.getString("status") ?: PurchaseStatus.PENDING.name
                require(currentStatus == PurchaseStatus.PENDING.name && !alreadyReceived) {
                    "Purchase order already completed or cancelled"
                }
                val poNumber = poSnap.getString("purchaseNumber") ?: purchaseId
                val supplierName = poSnap.getString("supplierName") ?: "Supplier"

                val prodSnaps = items.map { item ->
                    val ref = root.collection("products").document(item.productId)
                    item to (ref to tx.get(ref))
                }

                for ((item, pair) in prodSnaps) {
                    val (ref, snap) = pair
                    if (snap.exists()) {
                        val currentQty = snap.getLong("stockQty") ?: 0L
                        tx.update(
                            ref,
                            mapOf(
                                "stockQty" to (currentQty + item.quantity),
                                "purchasePrice" to item.unitPrice,
                                "lastStockUpdatedAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                tx.update(
                    poRef,
                    mapOf(
                        "status" to PurchaseStatus.COMPLETED.name,
                        "stockReceived" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val notifRef = root.collection("notifications").document("notif_complete_$purchaseId")
                tx.set(
                    notifRef,
                    mapOf(
                        "userId" to uid,
                        "type" to NotificationType.PURCHASE_COMPLETED.name,
                        "title" to "Purchase Completed: $poNumber".take(120),
                        "message" to "Received stock from $supplierName into inventory.".take(400),
                        "referenceId" to purchaseId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditRef = root.collection("audit_logs").document("log_complete_$purchaseId")
                tx.set(
                    auditRef,
                    mapOf(
                        "userId" to uid,
                        "actorName" to actorName.ifBlank { "Staff" }.take(100),
                        "actorRole" to actorRole.name,
                        "action" to "COMPLETE_PURCHASE",
                        "entityType" to "purchase",
                        "entityId" to purchaseId,
                        "summary" to "Received stock for $poNumber from $supplierName".take(400),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordPurchasePayment(
        paymentIdempotencyKey: String,
        purchaseId: String,
        amount: Double,
        paymentMethod: PaymentMethod,
        notes: String,
        actorName: String,
        actorRole: UserRole
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/purchases/$purchaseId"
        return try {
            require(amount > 0.0) { "Payment amount must be greater than zero" }
            val root = userRoot(uid)
            val poRef = root.collection("purchases").document(purchaseId)
            val payRef = root.collection("purchase_payments").document(paymentIdempotencyKey)

            db.runTransaction { tx ->
                if (tx.get(payRef).exists()) return@runTransaction
                val poSnap = tx.get(poRef)
                require(poSnap.exists()) { "Purchase order not found" }
                val status = poSnap.getString("status") ?: PurchaseStatus.PENDING.name
                require(status != PurchaseStatus.CANCELLED.name) { "Cannot pay a cancelled purchase order" }

                val totalCost = (poSnap.get("totalCost") as? Number)?.toDouble() ?: 0.0
                val currentPaid = (poSnap.get("amountPaid") as? Number)?.toDouble() ?: 0.0
                val poNumber = poSnap.getString("purchaseNumber") ?: purchaseId
                val updatedPaid = (currentPaid + amount).coerceAtMost(totalCost)
                val newPayStatus = when {
                    updatedPaid >= totalCost - 0.01 -> PurchasePaymentStatus.PAID.name
                    updatedPaid > 0.0 -> PurchasePaymentStatus.PARTIAL.name
                    else -> PurchasePaymentStatus.PENDING.name
                }

                tx.update(
                    poRef,
                    mapOf(
                        "amountPaid" to updatedPaid,
                        "paymentStatus" to newPayStatus,
                        "paymentMethod" to paymentMethod.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    payRef,
                    mapOf(
                        "userId" to uid,
                        "purchaseId" to purchaseId,
                        "purchaseNumber" to poNumber,
                        "amount" to amount,
                        "paymentMethod" to paymentMethod.name,
                        "notes" to notes.take(300),
                        "paidAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                val auditRef = root.collection("audit_logs").document("log_$paymentIdempotencyKey")
                tx.set(
                    auditRef,
                    mapOf(
                        "userId" to uid,
                        "actorName" to actorName.ifBlank { "Staff" }.take(100),
                        "actorRole" to actorRole.name,
                        "action" to "RECORD_PURCHASE_PAYMENT",
                        "entityType" to "purchase",
                        "entityId" to purchaseId,
                        "summary" to "Paid ₹${"%.2f".format(amount)} toward $poNumber ($newPayStatus)".take(400),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun processStorefrontOrder(
        order: StorefrontOrder,
        allProducts: List<Product>,
        actorName: String,
        actorRole: UserRole
    ): Result<StorefrontProcessResult> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/storefront_orders/${order.id}"
        return try {
            val root = userRoot(uid)
            val orderRef = root.collection("storefront_orders").document(order.id)
            val invId = "inv_web_${order.id}".take(128)
            val invRef = root.collection("sales_invoices").document(invId)

            val customerKeyRaw = order.customerPhone.ifBlank {
                order.customerEmail.ifBlank { order.customerName }
            }
            val safeCustomerKey = customerKeyRaw.lowercase()
                .replace(Regex("[^a-z0-9]+"), "_")
                .trim('_')
                .take(80)
            val customerId = if (safeCustomerKey.isBlank()) "cust_walkin" else "cust_web_$safeCustomerKey"
            val customerRef = root.collection("customers").document(customerId)
            val integrationRef = if (order.integrationId.isNotBlank()) {
                root.collection("storefront_integrations").document(order.integrationId)
            } else {
                null
            }

            // Match storefront items to catalog products by productId, SKU, or Name
            val matchedPairs = order.items.take(50).map { extItem ->
                val matched = allProducts.firstOrNull { p ->
                    (extItem.productId.isNotBlank() && p.id == extItem.productId) ||
                        (extItem.sku.isNotBlank() && p.sku.equals(extItem.sku, ignoreCase = true)) ||
                        (extItem.productName.isNotBlank() && p.name.equals(extItem.productName, ignoreCase = true))
                }
                extItem to matched
            }

            val result = db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val orderSnap = tx.get(orderRef)
                if (!orderSnap.exists()) {
                    return@runTransaction StorefrontProcessResult(false, errorMessage = "Order no longer exists")
                }
                val currentSync = orderSnap.getString("syncStatus") ?: OrderSyncStatus.PENDING.name
                if (currentSync == OrderSyncStatus.PROCESSED.name) {
                    return@runTransaction StorefrontProcessResult(
                        processed = true,
                        invoiceId = orderSnap.getString("linkedInvoiceId").orEmpty()
                    )
                }

                val invSnap = tx.get(invRef)
                val customerSnap = tx.get(customerRef)
                val integrationSnap = integrationRef?.let { tx.get(it) }

                val distinctMatchedIds = matchedPairs.mapNotNull { it.second?.id }.distinct()
                val productSnaps = distinctMatchedIds.associateWith { prodId ->
                    val ref = root.collection("products").document(prodId)
                    ref to tx.get(ref)
                }

                if (invSnap.exists()) {
                    tx.update(
                        orderRef,
                        mapOf(
                            "syncStatus" to OrderSyncStatus.PROCESSED.name,
                            "errorMessage" to "",
                            "linkedInvoiceId" to invId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    return@runTransaction StorefrontProcessResult(processed = true, invoiceId = invId)
                }

                // 2. VALIDATE ITEMS & STOCK
                val missing = matchedPairs.firstOrNull { it.second == null }?.first
                if (missing != null) {
                    val label = missing.productName.ifBlank { missing.sku.ifBlank { missing.productId } }
                    val reason = "Product '$label' (SKU: ${missing.sku.ifBlank { "N/A" }}) not found in NexERP catalog."
                    tx.update(
                        orderRef,
                        mapOf(
                            "syncStatus" to OrderSyncStatus.FAILED.name,
                            "errorMessage" to reason.take(400),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val notifRef = root.collection("notifications").document("notif_webfail_${order.id}".take(120))
                    tx.set(
                        notifRef,
                        mapOf(
                            "userId" to uid,
                            "type" to NotificationType.SYSTEM.name,
                            "title" to "Store Sync Attention: ${order.externalOrderId}".take(120),
                            "message" to reason.take(400),
                            "referenceId" to order.id,
                            "read" to false,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    return@runTransaction StorefrontProcessResult(false, errorMessage = reason)
                }

                if (matchedPairs.isEmpty()) {
                    val reason = "Online order ${order.externalOrderId} has no items."
                    tx.update(
                        orderRef,
                        mapOf(
                            "syncStatus" to OrderSyncStatus.FAILED.name,
                            "errorMessage" to reason.take(400),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    return@runTransaction StorefrontProcessResult(false, errorMessage = reason)
                }

                val qtyByProduct = mutableMapOf<String, Long>()
                val resolvedLines = mutableListOf<LineItem>()
                for ((extItem, product) in matchedPairs) {
                    val prod = product!!
                    val qty = extItem.quantity.coerceAtLeast(1L)
                    qtyByProduct[prod.id] = (qtyByProduct[prod.id] ?: 0L) + qty
                    val effectivePrice = if (extItem.unitPrice > 0.0) extItem.unitPrice else prod.sellingPrice
                    resolvedLines.add(
                        LineItem(
                            productId = prod.id,
                            productName = prod.name,
                            quantity = qty,
                            unitPrice = effectivePrice,
                            lineTotal = qty * effectivePrice
                        )
                    )
                }

                val stockUpdates = mutableListOf<Triple<com.google.firebase.firestore.DocumentReference, Long, Pair<String, Long>>>()
                for ((prodId, neededQty) in qtyByProduct) {
                    val pair = productSnaps[prodId]!!
                    val prodRef = pair.first
                    val snap = pair.second
                    if (!snap.exists()) {
                        val reason = "Product '$prodId' was removed from inventory."
                        tx.update(
                            orderRef,
                            mapOf(
                                "syncStatus" to OrderSyncStatus.FAILED.name,
                                "errorMessage" to reason.take(400),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        return@runTransaction StorefrontProcessResult(false, errorMessage = reason)
                    }
                    val currentStock = snap.getLong("stockQty") ?: 0L
                    val reorderLevel = snap.getLong("reorderLevel") ?: 0L
                    val prodName = snap.getString("name") ?: prodId
                    if (currentStock < neededQty) {
                        val reason = "Insufficient stock for '$prodName': $currentStock left, online order requested $neededQty."
                        tx.update(
                            orderRef,
                            mapOf(
                                "syncStatus" to OrderSyncStatus.FAILED.name,
                                "errorMessage" to reason.take(400),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val notifRef = root.collection("notifications").document("notif_webfail_${order.id}".take(120))
                        tx.set(
                            notifRef,
                            mapOf(
                                "userId" to uid,
                                "type" to NotificationType.SYSTEM.name,
                                "title" to "Online Order Stock Shortage: ${order.externalOrderId}".take(120),
                                "message" to reason.take(400),
                                "referenceId" to order.id,
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                        return@runTransaction StorefrontProcessResult(false, errorMessage = reason)
                    }
                    stockUpdates.add(Triple(prodRef, currentStock - neededQty, prodName to reorderLevel))
                }

                // 3. ALL WRITES AFTER READS
                val invoiceNumber = "WEB-${order.externalOrderId}".take(50)
                val effectiveTotal = if (order.totalAmount > 0.0) order.totalAmount else resolvedLines.sumOf { it.lineTotal }
                val payStatus = if (order.resolvedPaymentStatus == InvoiceStatus.PENDING) InvoiceStatus.PENDING else InvoiceStatus.PAID
                val effectivePaid = if (payStatus == InvoiceStatus.PAID) effectiveTotal else 0.0
                val payMethod = order.resolvedPaymentMethod

                for ((prodRef, updatedStock, meta) in stockUpdates) {
                    val (prodName, reorderLevel) = meta
                    tx.update(
                        prodRef,
                        mapOf(
                            "stockQty" to updatedStock,
                            "lastStockUpdatedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    if (updatedStock == 0L) {
                        val notifRef = root.collection("notifications").document("notif_${UUID.randomUUID().toString().replace("-", "").take(12)}")
                        tx.set(
                            notifRef,
                            mapOf(
                                "userId" to uid,
                                "type" to NotificationType.OUT_OF_STOCK.name,
                                "title" to "Out of Stock: $prodName".take(120),
                                "message" to "$prodName reached 0 units after online order ${order.externalOrderId}.".take(400),
                                "referenceId" to prodRef.id,
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else if (updatedStock <= reorderLevel) {
                        val notifRef = root.collection("notifications").document("notif_${UUID.randomUUID().toString().replace("-", "").take(12)}")
                        tx.set(
                            notifRef,
                            mapOf(
                                "userId" to uid,
                                "type" to NotificationType.LOW_STOCK.name,
                                "title" to "Low Stock: $prodName".take(120),
                                "message" to "$prodName has $updatedStock units left after online order ${order.externalOrderId}.".take(400),
                                "referenceId" to prodRef.id,
                                "read" to false,
                                "createdAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                if (customerSnap.exists()) {
                    val prevOrders = customerSnap.getLong("totalOrders") ?: 0L
                    val prevSpent = (customerSnap.get("totalSpent") as? Number)?.toDouble() ?: 0.0
                    tx.update(
                        customerRef,
                        mapOf(
                            "totalOrders" to (prevOrders + 1L),
                            "totalSpent" to (prevSpent + effectiveTotal),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        customerRef,
                        mapOf(
                            "userId" to uid,
                            "name" to order.customerName.ifBlank { "Online Customer" }.take(100),
                            "phone" to order.customerPhone.take(40),
                            "email" to order.customerEmail.take(120),
                            "address" to "Synced via ${order.storeName}".take(300),
                            "totalOrders" to 1L,
                            "totalSpent" to effectiveTotal,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val itemMaps = resolvedLines.map {
                    mapOf(
                        "productId" to it.productId,
                        "productName" to it.productName.take(120),
                        "quantity" to it.quantity,
                        "unitPrice" to it.unitPrice,
                        "lineTotal" to it.lineTotal
                    )
                }

                tx.set(
                    invRef,
                    mapOf(
                        "userId" to uid,
                        "invoiceNumber" to invoiceNumber,
                        "customerId" to customerId,
                        "customerName" to order.customerName.ifBlank { "Online Customer" }.take(100),
                        "customerPhone" to order.customerPhone.take(40),
                        "employeeId" to "",
                        "employeeName" to "${order.storeName} (Auto-Sync)".take(100),
                        "items" to itemMaps,
                        "totalAmount" to effectiveTotal,
                        "amountPaid" to effectivePaid,
                        "paymentStatus" to payStatus.name,
                        "paymentMethod" to payMethod.name,
                        "notes" to "Auto-synced from ${order.storeName} (Order #${order.externalOrderId})".take(400),
                        "invoiceDate" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (effectivePaid > 0.0) {
                    val payRef = root.collection("sales_payments").document("pay_$invId".take(128))
                    tx.set(
                        payRef,
                        mapOf(
                            "userId" to uid,
                            "invoiceId" to invId,
                            "invoiceNumber" to invoiceNumber,
                            "amount" to effectivePaid,
                            "paymentMethod" to payMethod.name,
                            "notes" to "Auto-captured from ${order.storeName}".take(300),
                            "paidAt" to FieldValue.serverTimestamp(),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val saleNotifRef = root.collection("notifications").document("notif_sale_$invId".take(128))
                tx.set(
                    saleNotifRef,
                    mapOf(
                        "userId" to uid,
                        "type" to if (payStatus == InvoiceStatus.PAID) NotificationType.NEW_SALE.name else NotificationType.PENDING_PAYMENT.name,
                        "title" to "Online Order Synced: ${order.externalOrderId}".take(120),
                        "message" to "${order.storeName} • ${order.customerName} • ₹${"%.2f".format(effectiveTotal)} (${payStatus.label})".take(400),
                        "referenceId" to invId,
                        "read" to false,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    orderRef,
                    mapOf(
                        "syncStatus" to OrderSyncStatus.PROCESSED.name,
                        "errorMessage" to "",
                        "linkedInvoiceId" to invId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (integrationSnap != null && integrationSnap.exists()) {
                    val prevCount = integrationSnap.getLong("ordersProcessedCount") ?: 0L
                    tx.update(
                        integrationRef,
                        mapOf(
                            "ordersProcessedCount" to (prevCount + 1L),
                            "lastSyncedAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                val auditRef = root.collection("audit_logs").document("log_$invId".take(128))
                tx.set(
                    auditRef,
                    mapOf(
                        "userId" to uid,
                        "actorName" to actorName.ifBlank { order.storeName }.take(100),
                        "actorRole" to actorRole.name,
                        "action" to "AUTO_SYNC_WEBSITE_ORDER",
                        "entityType" to "sales_invoice",
                        "entityId" to invId,
                        "summary" to "Synced online order ${order.externalOrderId} from ${order.storeName} (₹${"%.2f".format(effectiveTotal)})".take(400),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                StorefrontProcessResult(processed = true, invoiceId = invId)
            }.await()

            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
