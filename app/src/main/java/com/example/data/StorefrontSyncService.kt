package com.example.data

import com.example.model.InvoiceStatus
import com.example.model.PaymentMethod
import com.example.model.StorefrontLineItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ParsedExternalOrder(
    val externalOrderId: String,
    val customerName: String,
    val customerPhone: String,
    val customerEmail: String,
    val items: List<StorefrontLineItem>,
    val totalAmount: Double,
    val paymentStatus: InvoiceStatus,
    val paymentMethod: PaymentMethod
)

class StorefrontSyncService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
) {
    suspend fun fetchOrdersFromEndpoint(
        endpointUrl: String,
        apiKeyHeader: String
    ): Result<List<ParsedExternalOrder>> = withContext(Dispatchers.IO) {
        try {
            val trimmedUrl = endpointUrl.trim()
            require(trimmedUrl.startsWith("https://") || trimmedUrl.startsWith("http://")) {
                "Orders API URL must start with https:// or http://"
            }

            val reqBuilder = Request.Builder()
                .url(trimmedUrl)
                .header("Accept", "application/json")

            val key = apiKeyHeader.trim()
            if (key.isNotEmpty()) {
                val colonIdx = key.indexOf(':')
                when {
                    key.startsWith("Bearer ", ignoreCase = true) || key.startsWith("Basic ", ignoreCase = true) -> {
                        reqBuilder.header("Authorization", key)
                    }
                    colonIdx in 1..40 && !key.contains(" ") -> {
                        val headerName = key.substring(0, colonIdx).trim()
                        val headerVal = key.substring(colonIdx + 1).trim()
                        if (headerName.isNotEmpty() && headerVal.isNotEmpty()) {
                            reqBuilder.header(headerName, headerVal)
                        }
                    }
                    else -> {
                        reqBuilder.header("Authorization", "Bearer $key")
                        reqBuilder.header("X-API-Key", key)
                    }
                }
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Store API returned HTTP ${response.code}: ${response.message}")
                    )
                }
                if (bodyStr.isBlank()) {
                    return@withContext Result.success(emptyList())
                }
                Result.success(parseOrdersJson(bodyStr))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseOrdersJson(rawJson: String): List<ParsedExternalOrder> {
        val trimmed = rawJson.trim()
        if (trimmed.isBlank()) return emptyList()

        val array = when {
            trimmed.startsWith("[") -> JSONArray(trimmed)
            trimmed.startsWith("{") -> {
                val root = JSONObject(trimmed)
                when {
                    root.has("orders") && root.get("orders") is JSONArray -> root.getJSONArray("orders")
                    root.has("data") && root.get("data") is JSONArray -> root.getJSONArray("data")
                    root.has("items") && (root.has("externalOrderId") || root.has("orderId") || root.has("id") || root.has("order_number")) -> {
                        JSONArray().apply { put(root) }
                    }
                    root.has("line_items") -> JSONArray().apply { put(root) }
                    else -> throw IllegalArgumentException("JSON must be an order object or contain an 'orders' / 'data' array.")
                }
            }
            else -> throw IllegalArgumentException("Invalid JSON format. Expected { ... } or [ ... ].")
        }

        val parsed = mutableListOf<ParsedExternalOrder>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            parseSingleOrder(obj)?.let { parsed.add(it) }
        }
        return parsed
    }

    private fun parseSingleOrder(obj: JSONObject): ParsedExternalOrder? {
        val extId = firstNonBlank(
            obj.optString("externalOrderId"),
            obj.optString("orderId"),
            obj.optString("order_number"),
            obj.optString("name"),
            obj.optString("id")
        ).take(80)
        if (extId.isBlank()) return null

        val customerObj = obj.optJSONObject("customer") ?: obj.optJSONObject("billing")
        val custFirst = customerObj?.optString("first_name").orEmpty()
        val custLast = customerObj?.optString("last_name").orEmpty()
        val combinedName = listOf(custFirst, custLast).filter { it.isNotBlank() }.joinToString(" ")

        val customerName = firstNonBlank(
            obj.optString("customerName"),
            obj.optString("customer_name"),
            customerObj?.optString("name").orEmpty(),
            combinedName,
            "Online Customer"
        ).take(100)

        val customerPhone = firstNonBlank(
            obj.optString("customerPhone"),
            obj.optString("customer_phone"),
            obj.optString("phone"),
            customerObj?.optString("phone").orEmpty()
        ).take(40)

        val customerEmail = firstNonBlank(
            obj.optString("customerEmail"),
            obj.optString("customer_email"),
            obj.optString("email"),
            customerObj?.optString("email").orEmpty()
        ).take(120)

        val rawItems = obj.optJSONArray("items")
            ?: obj.optJSONArray("line_items")
            ?: obj.optJSONArray("products")
            ?: return null

        val items = mutableListOf<StorefrontLineItem>()
        for (j in 0 until rawItems.length()) {
            val itemObj = rawItems.optJSONObject(j) ?: continue
            val qty = itemObj.optLong("quantity", itemObj.optLong("qty", 1L)).coerceAtLeast(1L)
            val unitPrice = itemObj.optDouble(
                "unitPrice",
                itemObj.optDouble("price", 0.0)
            ).coerceAtLeast(0.0)
            val lineTotal = itemObj.optDouble("lineTotal", qty * unitPrice).let {
                if (it.isNaN() || it < 0.0) qty * unitPrice else it
            }
            val prodId = firstNonBlank(
                itemObj.optString("productId"),
                itemObj.optString("product_id")
            ).take(128)
            val sku = firstNonBlank(
                itemObj.optString("sku"),
                itemObj.optString("productSku")
            ).take(60)
            val prodName = firstNonBlank(
                itemObj.optString("productName"),
                itemObj.optString("product_name"),
                itemObj.optString("title"),
                itemObj.optString("name"),
                sku,
                prodId
            ).take(120)
            if (prodName.isBlank() && sku.isBlank() && prodId.isBlank()) continue

            items.add(
                StorefrontLineItem(
                    productId = prodId,
                    sku = sku,
                    productName = prodName,
                    quantity = qty,
                    unitPrice = unitPrice,
                    lineTotal = lineTotal
                )
            )
        }
        if (items.isEmpty()) return null

        val computedTotal = items.sumOf { it.lineTotal }
        val totalAmount = obj.optDouble("totalAmount", obj.optDouble("total_price", computedTotal)).let {
            if (it.isNaN() || it < 0.0) computedTotal else it
        }

        val rawPayStatus = firstNonBlank(
            obj.optString("paymentStatus"),
            obj.optString("payment_status"),
            obj.optString("financial_status"),
            "PAID"
        ).uppercase()
        val paymentStatus = if (rawPayStatus in setOf("PENDING", "UNPAID", "COD", "AUTHORIZED", "PARTIALLY_PAID")) {
            InvoiceStatus.PENDING
        } else {
            InvoiceStatus.PAID
        }

        val rawMethod = firstNonBlank(
            obj.optString("paymentMethod"),
            obj.optString("payment_method"),
            obj.optString("gateway"),
            "UPI"
        ).uppercase()
        val paymentMethod = when {
            rawMethod.contains("CARD") || rawMethod.contains("STRIPE") || rawMethod.contains("VISA") -> PaymentMethod.CARD
            rawMethod.contains("BANK") || rawMethod.contains("NETBANK") || rawMethod.contains("NEFT") -> PaymentMethod.BANK_TRANSFER
            rawMethod.contains("CASH") || rawMethod.contains("COD") -> PaymentMethod.CASH
            else -> PaymentMethod.UPI
        }

        return ParsedExternalOrder(
            externalOrderId = extId,
            customerName = customerName,
            customerPhone = customerPhone,
            customerEmail = customerEmail,
            items = items,
            totalAmount = totalAmount,
            paymentStatus = paymentStatus,
            paymentMethod = paymentMethod
        )
    }

    private fun firstNonBlank(vararg values: String): String =
        values.firstOrNull { it.isNotBlank() && it != "null" }?.trim().orEmpty()
}
