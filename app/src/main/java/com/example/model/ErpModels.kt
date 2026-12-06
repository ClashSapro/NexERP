package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class UserRole(val label: String) {
    ADMIN("Admin"),
    MANAGER("Manager"),
    SALES_ASSOCIATE("Sales Associate");

    val canManageSettings: Boolean get() = this == ADMIN
    val canManageEmployees: Boolean get() = this == ADMIN
    val canViewSalaries: Boolean get() = this == ADMIN
    val canDeleteEntities: Boolean get() = this == ADMIN
    val canManageProducts: Boolean get() = this == ADMIN || this == MANAGER
    val canManageInventory: Boolean get() = this == ADMIN || this == MANAGER
    val canManagePurchases: Boolean get() = this == ADMIN || this == MANAGER
    val canManageExpenses: Boolean get() = this == ADMIN || this == MANAGER
    val canManageSuppliers: Boolean get() = this == ADMIN || this == MANAGER
    val canManageCustomers: Boolean get() = true
    val canCreateSale: Boolean get() = true
    val canRecordPayment: Boolean get() = this == ADMIN || this == MANAGER || this == SALES_ASSOCIATE
    val canViewReports: Boolean get() = this == ADMIN || this == MANAGER
}

enum class PaymentMethod(val label: String) {
    CASH("Cash"),
    CARD("Card"),
    UPI("UPI"),
    BANK_TRANSFER("Bank Transfer")
}

enum class InvoiceStatus(val label: String) {
    PAID("Paid"),
    PENDING("Pending"),
    CANCELLED("Cancelled")
}

enum class PurchaseStatus(val label: String) {
    PENDING("Pending"),
    COMPLETED("Completed"),
    CANCELLED("Cancelled")
}

enum class PurchasePaymentStatus(val label: String) {
    PAID("Paid"),
    PARTIAL("Partial"),
    PENDING("Pending")
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class NotificationType(val label: String) {
    LOW_STOCK("Low Stock"),
    OUT_OF_STOCK("Out of Stock"),
    NEW_SALE("New Sale"),
    PENDING_PAYMENT("Pending Payment"),
    PURCHASE_COMPLETED("Purchase Completed"),
    SYSTEM("System")
}

enum class StockStatus(val label: String) {
    IN_STOCK("In Stock"),
    LOW_STOCK("Low Stock"),
    OUT_OF_STOCK("Out of Stock")
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, default: T): T {
    if (raw.isNullOrBlank()) return default
    return enumValues<T>().firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: default
}

enum class CompanyType(val label: String) {
    RETAIL("Retail Store"),
    WHOLESALE("Wholesale & Distribution"),
    HYBRID("Retail + Wholesale / Online"),
    STARTUP_NEW("New / Pre-Registration Venture")
}

enum class VerificationStatus(val label: String) {
    UNVERIFIED("Pending Verification"),
    VERIFIED("Verified Company"),
    NEW_VENTURE_ADVISORY("New Company (Advisory Mode)")
}

@Keep
@IgnoreExtraProperties
data class BusinessSettings(
    @DocumentId val id: String = "business",
    val userId: String = "",
    val businessName: String = "NexERP Retail & Wholesale",
    val businessAddress: String = "",
    val businessPhone: String = "",
    val businessEmail: String = "",
    val currencySymbol: String = "₹",
    val invoicePrefix: String = "INV-",
    val purchasePrefix: String = "PO-",
    val lowStockAlertsEnabled: Boolean = true,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val activeRole: String = UserRole.ADMIN.name,
    val activeEmployeeId: String = "",
    val activeEmployeeName: String = "Administrator",
    val companyType: String = CompanyType.RETAIL.name,
    val registrationNumber: String = "",
    val taxId: String = "",
    val websiteUrl: String = "",
    val verificationStatus: String = VerificationStatus.UNVERIFIED.name,
    val companySetupCompleted: Boolean = false,
    val onboardingCompleted: Boolean = false,
    val startupStage: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedThemeMode: ThemeMode get() = safeEnum(themeMode, ThemeMode.SYSTEM)
    val resolvedActiveRole: UserRole get() = safeEnum(activeRole, UserRole.ADMIN)
    val resolvedCompanyType: CompanyType get() = safeEnum(companyType, CompanyType.RETAIL)
    val resolvedVerificationStatus: VerificationStatus get() = safeEnum(verificationStatus, VerificationStatus.UNVERIFIED)
}

data class CompanyValidationReport(
    val isValidCompany: Boolean,
    val scorePercent: Int,
    val passedChecks: List<String>,
    val missingCriticalDetails: List<String>,
    val formatWarnings: List<String>
)

object CompanyValidator {
    private val GSTIN_REGEX = Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$")
    private val UDYAM_REGEX = Regex("^UDYAM-[A-Z]{2}-[0-9]{2}-[0-9]{7}$")
    private val CIN_REGEX = Regex("^[UL][0-9]{5}[A-Z]{2}[0-9]{4}[A-Z]{3}[0-9]{6}$")
    private val EIN_REGEX = Regex("^[0-9]{2}-[0-9]{7}$")
    private val PAN_REGEX = Regex("^[A-Z]{5}[0-9]{4}[A-Z]$")
    private val GENERIC_REG_REGEX = Regex("^[A-Z0-9\\-]{6,30}$")
    private val EMAIL_REGEX = Regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")

    fun validate(
        businessName: String,
        registrationNumber: String,
        taxId: String,
        phone: String,
        email: String,
        address: String
    ): CompanyValidationReport {
        val passed = mutableListOf<String>()
        val missing = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        val cleanName = businessName.trim()
        if (cleanName.length >= 3 && !cleanName.equals("NexERP Retail & Wholesale", ignoreCase = true)) {
            passed.add("Registered Business / Legal Name")
        } else {
            missing.add("Official Business / Legal Name")
        }

        val cleanReg = registrationNumber.trim().uppercase()
        if (cleanReg.isBlank()) {
            missing.add("Business Registration / GSTIN / EIN / Trade License Number")
        } else {
            val isStandardReg = GSTIN_REGEX.matches(cleanReg) ||
                UDYAM_REGEX.matches(cleanReg) ||
                CIN_REGEX.matches(cleanReg) ||
                EIN_REGEX.matches(cleanReg) ||
                (GENERIC_REG_REGEX.matches(cleanReg) && cleanReg.any { it.isDigit() })
            if (isStandardReg) {
                passed.add("Valid Business Registration / GSTIN Format")
            } else {
                warnings.add("Registration number '$cleanReg' does not match standard GSTIN, CIN, Udyam, or corporate ID format (min 6 alphanumeric chars with digits).")
            }
        }

        val cleanTax = taxId.trim().uppercase()
        if (cleanTax.isBlank()) {
            missing.add("Tax / PAN / VAT Identifier")
        } else {
            val validTax = PAN_REGEX.matches(cleanTax) || (cleanTax.length in 5..25 && cleanTax.any { it.isDigit() })
            if (validTax) {
                passed.add("Valid Tax / PAN Identifier")
            } else {
                warnings.add("Tax ID '$cleanTax' looks incomplete (e.g., PAN format ABCDE1234F or local Tax ID).")
            }
        }

        val digitsCount = phone.count { it.isDigit() }
        if (digitsCount >= 8) {
            passed.add("Business Contact Phone")
        } else {
            missing.add("Valid Business Phone Number (min 8 digits)")
        }

        if (EMAIL_REGEX.matches(email.trim())) {
            passed.add("Official Business Email")
        } else {
            missing.add("Official Business Email")
        }

        if (address.trim().length >= 8) {
            passed.add("Registered Business Address")
        } else {
            missing.add("Registered Business Address")
        }

        val totalChecks = 6
        val score = ((passed.size.toFloat() / totalChecks) * 100).toInt().coerceIn(0, 100)
        val valid = missing.isEmpty() && warnings.isEmpty()

        return CompanyValidationReport(
            isValidCompany = valid,
            scorePercent = score,
            passedChecks = passed,
            missingCriticalDetails = missing,
            formatWarnings = warnings
        )
    }
}

@Keep
@IgnoreExtraProperties
data class Category(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Product(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val sku: String = "",
    val categoryId: String = "",
    val categoryName: String = "",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val stockQty: Long = 0L,
    val reorderLevel: Long = 5L,
    val unit: String = "pcs",
    @ServerTimestamp val lastStockUpdatedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val stockStatus: StockStatus
        get() = when {
            stockQty <= 0L -> StockStatus.OUT_OF_STOCK
            stockQty <= reorderLevel -> StockStatus.LOW_STOCK
            else -> StockStatus.IN_STOCK
        }

    val profitPerUnit: Double get() = sellingPrice - purchasePrice

    val marginPercent: Double
        get() = if (sellingPrice > 0.0) ((sellingPrice - purchasePrice) / sellingPrice) * 100.0 else 0.0

    val stockValuationCost: Double get() = stockQty * purchasePrice
    val stockValuationRetail: Double get() = stockQty * sellingPrice
}

@Keep
@IgnoreExtraProperties
data class Customer(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val totalOrders: Long = 0L,
    val totalSpent: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Supplier(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val totalOrders: Long = 0L,
    val totalSupplied: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Employee(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val phone: String = "",
    val role: String = UserRole.SALES_ASSOCIATE.name,
    val salary: Double = 0.0,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedRole: UserRole get() = safeEnum(role, UserRole.SALES_ASSOCIATE)
}

@Keep
@IgnoreExtraProperties
data class LineItem(
    val productId: String = "",
    val productName: String = "",
    val quantity: Long = 1L,
    val unitPrice: Double = 0.0,
    val lineTotal: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class SalesInvoice(
    @DocumentId val id: String = "",
    val userId: String = "",
    val invoiceNumber: String = "",
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val items: List<LineItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val amountPaid: Double = 0.0,
    val paymentStatus: String = InvoiceStatus.PENDING.name,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val notes: String = "",
    @ServerTimestamp val invoiceDate: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedStatus: InvoiceStatus get() = safeEnum(paymentStatus, InvoiceStatus.PENDING)
    val resolvedPaymentMethod: PaymentMethod get() = safeEnum(paymentMethod, PaymentMethod.CASH)
    val remainingBalance: Double get() = (totalAmount - amountPaid).coerceAtLeast(0.0)
}

@Keep
@IgnoreExtraProperties
data class SalesPayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val invoiceId: String = "",
    val invoiceNumber: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val notes: String = "",
    @ServerTimestamp val paidAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val resolvedPaymentMethod: PaymentMethod get() = safeEnum(paymentMethod, PaymentMethod.CASH)
}

@Keep
@IgnoreExtraProperties
data class Purchase(
    @DocumentId val id: String = "",
    val userId: String = "",
    val purchaseNumber: String = "",
    val supplierId: String = "",
    val supplierName: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val items: List<LineItem> = emptyList(),
    val totalCost: Double = 0.0,
    val amountPaid: Double = 0.0,
    val status: String = PurchaseStatus.PENDING.name,
    val paymentStatus: String = PurchasePaymentStatus.PENDING.name,
    val paymentMethod: String = PaymentMethod.BANK_TRANSFER.name,
    val stockReceived: Boolean = false,
    @ServerTimestamp val purchaseDate: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedStatus: PurchaseStatus get() = safeEnum(status, PurchaseStatus.PENDING)
    val resolvedPaymentStatus: PurchasePaymentStatus get() = safeEnum(paymentStatus, PurchasePaymentStatus.PENDING)
    val resolvedPaymentMethod: PaymentMethod get() = safeEnum(paymentMethod, PaymentMethod.BANK_TRANSFER)
    val remainingBalance: Double get() = (totalCost - amountPaid).coerceAtLeast(0.0)
    val totalItemUnits: Long get() = items.sumOf { it.quantity }
}

@Keep
@IgnoreExtraProperties
data class PurchasePayment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val purchaseId: String = "",
    val purchaseNumber: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = PaymentMethod.BANK_TRANSFER.name,
    val notes: String = "",
    @ServerTimestamp val paidAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val resolvedPaymentMethod: PaymentMethod get() = safeEnum(paymentMethod, PaymentMethod.BANK_TRANSFER)
}

@Keep
@IgnoreExtraProperties
data class Expense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val category: String = "Other",
    val description: String = "",
    val amount: Double = 0.0,
    val paymentMethod: String = PaymentMethod.CASH.name,
    @ServerTimestamp val expenseDate: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedPaymentMethod: PaymentMethod get() = safeEnum(paymentMethod, PaymentMethod.CASH)
}

@Keep
@IgnoreExtraProperties
data class ErpNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = NotificationType.SYSTEM.name,
    val title: String = "",
    val message: String = "",
    val referenceId: String = "",
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val resolvedType: NotificationType get() = safeEnum(type, NotificationType.SYSTEM)
}

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val actorName: String = "",
    val actorRole: String = UserRole.ADMIN.name,
    val action: String = "",
    val entityType: String = "",
    val entityId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

enum class StorefrontPlatform(val label: String) {
    CUSTOM_REST("Custom Website / App REST API"),
    SHOPIFY("Shopify Storefront"),
    WOOCOMMERCE("WooCommerce Store"),
    FIRESTORE_WEBHOOK("Direct Cloud Webhook")
}

enum class OrderSyncStatus(val label: String) {
    PENDING("Pending Sync"),
    PROCESSED("Synced & Billed"),
    FAILED("Action Required")
}

@Keep
@IgnoreExtraProperties
data class StorefrontLineItem(
    val productId: String = "",
    val sku: String = "",
    val productName: String = "",
    val quantity: Long = 1L,
    val unitPrice: Double = 0.0,
    val lineTotal: Double = 0.0
)

@Keep
@IgnoreExtraProperties
data class StorefrontIntegration(
    @DocumentId val id: String = "",
    val userId: String = "",
    val storeName: String = "",
    val platform: String = StorefrontPlatform.CUSTOM_REST.name,
    val endpointUrl: String = "",
    val apiKeyHeader: String = "",
    val autoSyncEnabled: Boolean = true,
    val autoProcessOrders: Boolean = true,
    val ordersProcessedCount: Long = 0L,
    @ServerTimestamp val lastSyncedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedPlatform: StorefrontPlatform get() = safeEnum(platform, StorefrontPlatform.CUSTOM_REST)
}

@Keep
@IgnoreExtraProperties
data class StorefrontOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val externalOrderId: String = "",
    val integrationId: String = "",
    val storeName: String = "",
    val customerName: String = "",
    val customerPhone: String = "",
    val customerEmail: String = "",
    val items: List<StorefrontLineItem> = emptyList(),
    val totalAmount: Double = 0.0,
    val paymentStatus: String = InvoiceStatus.PAID.name,
    val paymentMethod: String = PaymentMethod.UPI.name,
    val syncStatus: String = OrderSyncStatus.PENDING.name,
    val errorMessage: String = "",
    val linkedInvoiceId: String = "",
    @ServerTimestamp val orderedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val resolvedSyncStatus: OrderSyncStatus get() = safeEnum(syncStatus, OrderSyncStatus.PENDING)
    val resolvedPaymentStatus: InvoiceStatus get() = safeEnum(paymentStatus, InvoiceStatus.PAID)
    val resolvedPaymentMethod: PaymentMethod get() = safeEnum(paymentMethod, PaymentMethod.UPI)
}

data class DashboardMetrics(
    val totalSalesPaid: Double = 0.0,
    val totalProcurementCost: Double = 0.0,
    val totalOperationalExpenses: Double = 0.0,
    val netCashProfit: Double = 0.0,
    val outstandingReceivables: Double = 0.0,
    val registeredCustomers: Int = 0,
    val totalProducts: Int = 0,
    val pendingInvoicesCount: Int = 0,
    val lowStockCount: Int = 0,
    val outOfStockCount: Int = 0,
    val totalEmployees: Int = 0,
    val inventoryCostValuation: Double = 0.0,
    val inventoryRetailValuation: Double = 0.0
)

val DEFAULT_EXPENSE_CATEGORIES = listOf(
    "Rent",
    "Electricity",
    "Internet",
    "Salaries",
    "Transportation",
    "Maintenance",
    "Utilities",
    "Other"
)
