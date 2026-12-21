package com.ledgekit.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale

internal object OrderVaultJsonParser {
    fun extractOrdersFromJson(
        platform: VaultPlatform,
        rawJson: String,
        sourceUrl: String = "",
        failedOut: MutableSet<String>? = null
    ): List<VaultOrder> {
        val results = mutableListOf<VaultOrder>()
        val trimmed = rawJson.trim()
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) return emptyList()

        val isDedicatedInstamartApi = sourceUrl.contains("instamart.in", ignoreCase = true) ||
            sourceUrl.contains("/api/instamart/", ignoreCase = true)
        val urlHintInstamart = isDedicatedInstamartApi ||
            sourceUrl.contains("instamart", ignoreCase = true) ||
            sourceUrl.contains("order_type=DASH", ignoreCase = true) ||
            sourceUrl.contains("order_type=INSTAMART", ignoreCase = true) ||
            sourceUrl.contains("/dash/", ignoreCase = true) ||
            sourceUrl.contains("ov=instamart", ignoreCase = true)

        runCatching {
            val root: Any = if (trimmed.startsWith("{")) JSONObject(trimmed) else JSONArray(trimmed)
            walkJson(platform, root, urlHintInstamart, isDedicatedInstamartApi, results, failedOut)
        }
        return OrderVaultStore.deduplicateOrders(results)
    }

    private fun walkJson(
        platform: VaultPlatform,
        node: Any?,
        urlHintInstamart: Boolean,
        isDedicatedInstamartApi: Boolean,
        out: MutableList<VaultOrder>,
        failedOut: MutableSet<String>?
    ) {
        when (node) {
            is JSONObject -> {
                when (val res = parseCandidateOrder(platform, node, urlHintInstamart, isDedicatedInstamartApi)) {
                    is CandidateParseResult.Accepted -> {
                        out.add(res.order)
                        // CRITICAL: Do NOT descend into children of an order object
                        return
                    }
                    is CandidateParseResult.Rejected -> {
                        if (res.canonicalId.isNotBlank()) failedOut?.add(res.canonicalId)
                        // CRITICAL: Stop here so nested payment/bill objects inside a failed order are NEVER extracted!
                        return
                    }
                    CandidateParseResult.NotAnOrder -> {
                        val keys = node.keys()
                        while (keys.hasNext()) {
                            val k = keys.next()
                            val v = node.opt(k)
                            if (v is JSONObject || v is JSONArray) {
                                walkJson(platform, v, urlHintInstamart, isDedicatedInstamartApi, out, failedOut)
                            }
                        }
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val v = node.opt(i)
                    if (v is JSONObject || v is JSONArray) {
                        walkJson(platform, v, urlHintInstamart, isDedicatedInstamartApi, out, failedOut)
                    }
                }
            }
        }
    }

    private fun extractDoubleField(obj: JSONObject?, key: String): Double {
        if (obj == null || !obj.has(key) || obj.isNull(key)) return -1.0
        val v = obj.opt(key)
        return when (v) {
            is Number -> v.toDouble()
            is String -> parseMoneyString(v)
            is JSONObject -> {
                val units = extractDoubleField(v, "units")
                if (units > 0.0) {
                    val nanos = extractDoubleField(v, "nanos").coerceAtLeast(0.0)
                    units + (nanos / 1_000_000_000.0)
                } else {
                    firstPositiveDouble(
                        extractDoubleField(v, "value"),
                        extractDoubleField(v, "amount"),
                        extractDoubleField(v, "total"),
                        extractDoubleField(v, "final_price")
                    ).takeIf { it > 0.0 } ?: -1.0
                }
            }
            else -> -1.0
        }
    }

    private fun extractNestedOrderAmount(obj: JSONObject): Double {
        // 1. Check payment_info_v2.payment_transactions[*].amount (Swiggy/Instamart v2 schema)
        val payV2 = obj.optJSONObject("payment_info_v2") ?: obj.optJSONObject("paymentInfoV2")
        val payTxns = payV2?.optJSONArray("payment_transactions")
            ?: obj.optJSONObject("payment_info")?.optJSONArray("payment_transactions")
            ?: obj.optJSONArray("payment_transactions")
        if (payTxns != null) {
            for (i in 0 until payTxns.length()) {
                val tx = payTxns.optJSONObject(i) ?: continue
                val txAmt = firstPositiveDouble(
                    extractDoubleField(tx, "amount"),
                    extractDoubleField(tx, "total"),
                    extractDoubleField(tx, "amount_paid")
                )
                if (txAmt > 0.0) return txAmt
            }
        }

        // 2. Check rendering_details array (Swiggy/Instamart bill rows)
        val renderArr = obj.optJSONArray("rendering_details")
            ?: obj.optJSONObject("bill_details")?.optJSONArray("rendering_details")
            ?: obj.optJSONObject("bill")?.optJSONArray("rendering_details")
        if (renderArr != null) {
            for (i in renderArr.length() - 1 downTo 0) {
                val row = renderArr.optJSONObject(i) ?: continue
                val k = "${row.optString("key")} ${row.optString("type")} ${row.optString("display_text")} ${row.optString("title")}".lowercase()
                if (k.contains("order_total") || k.contains("grand_total") || k.contains("net_total") ||
                    k.contains("bill_total") || k.contains("to_pay") || k.contains("paid") || k.contains("total")
                ) {
                    val v = firstPositiveDouble(
                        extractDoubleField(row, "value"),
                        extractDoubleField(row, "amount"),
                        parseMoneyString(row.optString("value")),
                        parseMoneyString(row.optString("display_value"))
                    )
                    if (v > 0.0) return v
                }
            }
        }

        // 3. Check order_details / order_jobs / meta nested objects
        val nestedCandidates = listOfNotNull(
            obj.optJSONObject("order_details"),
            obj.optJSONObject("orderDetails"),
            obj.optJSONObject("order_summary"),
            obj.optJSONObject("orderSummary"),
            obj.optJSONObject("meta"),
            obj.optJSONObject("meta_info"),
            obj.optJSONArray("order_jobs")?.optJSONObject(0)
        )
        val amountKeys = listOf(
            "order_total", "order_total_with_tip", "net_total", "grand_total", "grandTotal",
            "final_bill", "final_bill_amount", "total_bill", "total_bill_amount", "bill_total",
            "bill_amount", "to_pay", "payable_amount", "paid_amount", "amount_paid",
            "amount_collected", "total_amount", "totalAmount", "order_amount", "amount", "total"
        )
        for (nested in nestedCandidates) {
            for (k in amountKeys) {
                val v = extractDoubleField(nested, k)
                if (v > 0.0) return v
            }
        }

        // 4. Bounded deep scan (depth <= 4) for explicit total keys (skipping line-item arrays)
        fun deepFindAmount(node: Any?, depth: Int): Double {
            if (depth > 4 || node == null) return 0.0
            if (node is JSONObject) {
                for (k in listOf(
                    "order_total", "order_total_with_tip", "net_total", "grand_total", "grandTotal",
                    "final_bill", "final_bill_amount", "total_bill", "total_bill_amount", "bill_total",
                    "to_pay", "payable_amount", "paid_amount", "amount_paid", "amount_collected",
                    "total_amount", "totalAmount", "order_payment_amount"
                )) {
                    val v = extractDoubleField(node, k)
                    if (v > 0.0) return v
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val kl = k.lowercase()
                    if (kl.contains("item") || kl.contains("product") || kl.contains("sku") || kl.contains("dish") || kl.contains("coupon") || kl.contains("offer") || kl.contains("discount") || kl.contains("tip") || kl.contains("fee")) continue
                    val child = node.opt(k)
                    if (child is JSONObject || child is JSONArray) {
                        val found = deepFindAmount(child, depth + 1)
                        if (found > 0.0) return found
                    }
                }
            } else if (node is JSONArray) {
                for (i in 0 until minOf(node.length(), 10)) {
                    val found = deepFindAmount(node.opt(i), depth + 1)
                    if (found > 0.0) return found
                }
            }
            return 0.0
        }
        return deepFindAmount(obj, 0)
    }

    private fun parseCandidateOrder(
        platform: VaultPlatform,
        obj: JSONObject,
        urlHintInstamart: Boolean,
        isDedicatedInstamartApi: Boolean = false
    ): CandidateParseResult {
        if (platform == VaultPlatform.PLUXEE) {
            return parsePluxeeTransaction(obj)
        }
        val hasExplicitOrderKey = obj.has("order_id") || obj.has("orderId") ||
            obj.has("order_job_id") || obj.has("orderJobId") || obj.has("job_id") ||
            obj.has("dash_order_id") || obj.has("dashOrderId") ||
            obj.has("super_order_id") || obj.has("parent_order_id") ||
            obj.has("orderNumber") || obj.has("order_number") ||
            obj.has("orderCode") || obj.has("dom_order_id") || obj.has("hashId")
        val hasInstamartIdSignal = isDedicatedInstamartApi && obj.has("id") && (
            obj.has("order_status") || obj.has("orderStatus") || obj.has("status") || obj.has("delivery_status") ||
                obj.has("order_items") || obj.has("items") || obj.has("order_lines") || obj.has("products") ||
                obj.has("bill") || obj.has("bill_details") || obj.has("payment_info") || obj.has("payment_info_v2") ||
                obj.has("rendering_details") || obj.has("order_details") || obj.has("store_info") || obj.has("order_type")
            )
        val hasOrderPayloadSignals = hasInstamartIdSignal || ((
            obj.has("grandTotalAmount") || obj.has("grandTotal") || obj.has("grand_total") ||
                obj.has("order_total") || obj.has("net_total") ||
                obj.has("bill_total") || obj.has("total_amount") || obj.has("totalAmount") ||
                obj.has("paid_amount") || obj.has("to_pay") || obj.has("bill") || obj.has("payment_info_v2")
            ) && (
            obj.has("order_items") || obj.has("orderItems") || obj.has("items") || obj.has("cart_items") ||
                obj.has("line_items") || obj.has("order_lines") || obj.has("order_items_v2") || obj.has("item_list") || obj.has("products") ||
                obj.has("restaurant_name") || obj.has("restaurantName") || obj.has("store_name") || obj.has("storeName") ||
                obj.has("placedTime") || obj.has("placedAt") || obj.has("placed_at") ||
                obj.has("createdAt") || obj.has("created_at") || obj.has("orderDate") || obj.has("order_date") ||
                obj.has("order_time") || obj.has("orderTime") || obj.has("ordered_time_in_seconds")
            ))

        if (!hasExplicitOrderKey && !hasOrderPayloadSignals) return CandidateParseResult.NotAnOrder

        val id = firstNonBlank(
            obj.optString("order_id"),
            obj.optString("orderId"),
            obj.optString("order_job_id"),
            obj.optString("orderJobId"),
            obj.optString("job_id"),
            obj.optString("dash_order_id"),
            obj.optString("dashOrderId"),
            obj.optString("super_order_id"),
            obj.optString("parent_order_id"),
            obj.optString("orderNumber"),
            obj.optString("order_number"),
            obj.optString("orderCode"),
            obj.optString("dom_order_id"),
            obj.optString("hashId"),
            if (hasOrderPayloadSignals) firstNonBlank(obj.optString("cart_id"), obj.optString("id")) else ""
        )
        if (id.isBlank()) return CandidateParseResult.NotAnOrder

        val canonicalId = OrderVaultStore.canonicalOrderId("${platform.name}_$id")

        // Check cancelled / payment-failed status BEFORE amount check so ₹0 failed orders
        // are still recorded in failedOut and block child traversal!
        if (OrderVaultStatusClassifier.objectHasFailedOrCancelledStatus(obj)) {
            return CandidateParseResult.Rejected(canonicalId)
        }

        val status = firstNonBlank(
            obj.optString("order_status"),
            obj.optString("orderStatus"),
            obj.optString("order_delivery_status"),
            obj.optString("delivery_status"),
            obj.optString("deliveryStatus"),
            obj.optString("status_text"),
            obj.optString("statusText"),
            obj.optString("status"),
            obj.optJSONObject("status")?.optString("statusMessage"),
            obj.optJSONObject("status")?.optString("title"),
            obj.optJSONObject("status")?.optString("text"),
            obj.optJSONObject("deliveryDetails")?.optString("deliveryLabel"),
            obj.optJSONObject("delivery_details")?.optString("delivery_label"),
            "Delivered"
        )
        if (OrderVaultStatusClassifier.isStatusCancelledOrFailed(status)) {
            return CandidateParseResult.Rejected(canonicalId)
        }

        val paymentObj = obj.optJSONObject("payment_info")
            ?: obj.optJSONObject("paymentInfo")
            ?: obj.optJSONObject("payment_info_v2")
            ?: obj.optJSONObject("paymentInfoV2")
            ?: obj.optJSONObject("payment_details")
            ?: obj.optJSONObject("order_payment_details")
            ?: obj.optJSONObject("order_payment_info")
            ?: obj.optJSONObject("payment")
        val billObj = obj.optJSONObject("bill_details")
            ?: obj.optJSONObject("bill")
            ?: obj.optJSONObject("order_bill")
            ?: obj.optJSONObject("pricing_details")
            ?: obj.optJSONObject("fare_details")
        val amountCollectedObj = paymentObj?.optJSONObject("amount_collected")
            ?: obj.optJSONObject("amount_collected")
            ?: billObj?.optJSONObject("amount_collected")
        val amountCollectedUnits = if (amountCollectedObj != null) {
            val units = extractDoubleField(amountCollectedObj, "units")
            val nanos = extractDoubleField(amountCollectedObj, "nanos").coerceAtLeast(0.0)
            if (units > 0.0) units + (nanos / 1_000_000_000.0) else -1.0
        } else -1.0

        val currencyUnit = firstNonBlank(
            obj.optString("currencyUnit"),
            obj.optString("currency_unit"),
            paymentObj?.optString("currencyUnit"),
            billObj?.optString("currencyUnit")
        ).uppercase()
        val isZeptoApiOrder = platform == VaultPlatform.ZEPTO && !id.startsWith("DOM_", ignoreCase = true)
        val isExplicitPaise = currencyUnit == "PAISE"
        val isExplicitRupee = currencyUnit == "INR" || currencyUnit == "RUPEE" || currencyUnit == "RUPEES"

        val zeptoGrandRaw = extractDoubleField(obj, "grandTotalAmount")
        val zeptoAmt = if (zeptoGrandRaw > 0.0) {
            when {
                isExplicitPaise && zeptoGrandRaw % 1.0 == 0.0 -> zeptoGrandRaw / 100.0
                !isExplicitRupee && isZeptoApiOrder && zeptoGrandRaw >= 100.0 && zeptoGrandRaw % 1.0 == 0.0 -> zeptoGrandRaw / 100.0
                else -> zeptoGrandRaw
            }
        } else -1.0

        val rawAmount = firstPositiveDouble(
            extractDoubleField(obj, "order_total"),
            extractDoubleField(obj, "order_total_with_tip"),
            extractDoubleField(obj, "net_total"),
            extractDoubleField(obj, "grandTotal"),
            extractDoubleField(obj, "grand_total"),
            zeptoAmt,
            extractDoubleField(obj, "totalAmount"),
            extractDoubleField(obj, "total_amount"),
            extractDoubleField(obj, "payable_amount"),
            extractDoubleField(obj, "paidAmount"),
            extractDoubleField(obj, "finalAmount"),
            extractDoubleField(obj, "final_bill_amount"),
            extractDoubleField(obj, "total_bill_amount"),
            extractDoubleField(obj, "order_payment_amount"),
            extractDoubleField(obj, "bill_amount"),
            extractDoubleField(obj, "bill_total"),
            extractDoubleField(obj, "total_bill"),
            extractDoubleField(obj, "order_amount"),
            extractDoubleField(obj, "cart_total"),
            extractDoubleField(obj, "amount"),
            extractDoubleField(billObj, "grand_total"),
            extractDoubleField(billObj, "final_bill"),
            extractDoubleField(billObj, "total_bill"),
            extractDoubleField(billObj, "to_pay"),
            extractDoubleField(billObj, "total"),
            extractDoubleField(billObj, "net_total"),
            extractDoubleField(billObj, "payable_amount"),
            extractDoubleField(billObj, "amount_paid"),
            amountCollectedUnits,
            extractDoubleField(paymentObj, "total"),
            extractDoubleField(paymentObj, "order_total"),
            extractDoubleField(paymentObj, "amount_paid"),
            extractDoubleField(paymentObj, "amount_collected"),
            extractDoubleField(paymentObj, "amount"),
            extractDoubleField(obj, "to_pay"),
            extractDoubleField(obj, "amount_paid"),
            extractDoubleField(obj, "final_price"),
            parseMoneyString(obj.optString("totalCost")),
            parseMoneyString(obj.optString("displayTotal")),
            parseMoneyString(obj.optString("display_amount")),
            parseMoneyString(obj.optString("formatted_amount")),
            parseMoneyString(obj.optString("formatted_total"))
        )
        val nestedFallbackAmount = if (rawAmount > 0.0) rawAmount else extractNestedOrderAmount(obj)

        // Only scale non-grandTotalAmount fallback fields when currencyUnit is explicitly PAISE
        val amount = if (nestedFallbackAmount > 0.0 && isExplicitPaise && zeptoAmt <= 0.0 && nestedFallbackAmount % 1.0 == 0.0) {
            nestedFallbackAmount / 100.0
        } else nestedFallbackAmount

        if (amount <= 0.0) return CandidateParseResult.NotAnOrder

        // Accurate Instamart vs Swiggy Food classification
        val typeSignals = listOf(
            obj.optString("order_type"),
            obj.optString("orderType"),
            obj.optString("order_sub_type"),
            obj.optString("orderSubType"),
            obj.optString("business_line"),
            obj.optString("businessLine"),
            obj.optString("order_business_line"),
            obj.optString("vertical"),
            obj.optString("service_line"),
            obj.optString("serviceLine"),
            obj.optJSONArray("order_tags")?.toString().orEmpty(),
            obj.optJSONArray("tags")?.toString().orEmpty()
        ).joinToString(" ").lowercase()

        val restNameRaw = firstNonBlank(
            obj.optString("restaurant_name"),
            obj.optString("restaurantName"),
            obj.optJSONObject("resInfo")?.optString("name"),
            obj.optJSONObject("restaurant")?.optString("name")
        )
        val storeNameRaw = firstNonBlank(
            obj.optString("store_name"),
            obj.optString("storeName"),
            obj.optJSONObject("storeInfo")?.optString("name"),
            obj.optJSONObject("store_info")?.optString("name"),
            obj.optString("order_title"),
            obj.optString("orderTitle")
        )

        val hasNonNullStoreInfo = (obj.optJSONObject("store_info")?.length() ?: 0) > 0 ||
            (obj.optJSONObject("storeInfo")?.length() ?: 0) > 0
        val hasInstamartSignal = typeSignals.contains("instamart") ||
            Regex("\\bdash\\b").containsMatchIn(typeSignals) ||
            typeSignals.contains("grocery") ||
            typeSignals.contains("quick_commerce") ||
            restNameRaw.contains("instamart", ignoreCase = true) ||
            storeNameRaw.contains("instamart", ignoreCase = true) ||
            (!obj.isNull("order_job_id") && obj.optString("order_job_id").isNotBlank()) ||
            (!obj.isNull("dash_order_id") && obj.optString("dash_order_id").isNotBlank()) ||
            hasNonNullStoreInfo

        val hasExplicitFoodSignal = (
            (typeSignals.contains("regular") || typeSignals.contains("food")) &&
                !hasInstamartSignal
            ) || (
            !hasInstamartSignal &&
                restNameRaw.isNotBlank() &&
                !restNameRaw.contains("instamart", ignoreCase = true) &&
                storeNameRaw.isBlank()
            )

        val isSwiggyFamily = platform == VaultPlatform.SWIGGY || platform == VaultPlatform.INSTAMART
        val isInstamart = isSwiggyFamily && (
            isDedicatedInstamartApi ||
                hasInstamartSignal ||
                (urlHintInstamart && !hasExplicitFoodSignal) ||
                (platform == VaultPlatform.INSTAMART && !hasExplicitFoodSignal)
            )

        val platformLabel = when {
            isInstamart -> "Swiggy Instamart"
            platform == VaultPlatform.INSTAMART -> "Swiggy"
            else -> platform.label
        }

        val merchant = if (isInstamart) {
            firstNonBlank(storeNameRaw, restNameRaw, obj.optString("merchant_name"), "Swiggy Instamart")
        } else {
            firstNonBlank(restNameRaw, storeNameRaw, obj.optString("merchant_name"), platformLabel)
        }

        val deliveryObj = obj.optJSONObject("deliveryDetails") ?: obj.optJSONObject("delivery_details")
        val tsObj = obj.optJSONObject("timestamps") ?: obj.optJSONObject("order_details")

        val tsResult = parseTimestampDetailed(
            obj.opt("ordered_time_in_seconds"),
            obj.opt("delivered_time_in_seconds"),
            obj.opt("delivery_time_in_seconds"),
            obj.opt("order_time"),
            obj.opt("orderTime"),
            obj.opt("orderDateTime"),
            obj.opt("order_date_time"),
            obj.opt("order_creation_time"),
            obj.opt("order_placed_time"),
            obj.opt("order_created_at"),
            obj.opt("placedTime"),
            obj.opt("deliveredTime"),
            obj.opt("order_date"),
            obj.opt("order_date_str"),
            obj.opt("ordered_on"),
            obj.opt("created_at"),
            obj.opt("createdAt"),
            obj.opt("created_time"),
            obj.opt("orderDate"),
            obj.opt("placed_at"),
            obj.opt("placedAt"),
            obj.opt("pg_response_time"),
            obj.opt("display_date"),
            obj.opt("formatted_date"),
            obj.opt("date_text"),
            obj.opt("date"),
            obj.opt("timestamp"),
            obj.opt("updated_at"),
            deliveryObj?.opt("deliveryTime"),
            deliveryObj?.opt("deliveryMessage"),
            tsObj?.opt("ordered_time_in_seconds"),
            tsObj?.opt("created_at"),
            tsObj?.opt("order_time")
        )
        val hasValidDate = tsResult != null
        val hasTimeComponent = tsResult?.hasTime ?: true
        val dateMillis = tsResult?.millis ?: 0L

        val itemsList = mutableListOf<String>()
        val itemsArr = obj.optJSONArray("order_items")
            ?: obj.optJSONArray("orderItems")
            ?: obj.optJSONArray("order_items_v2")
            ?: obj.optJSONArray("order_lines")
            ?: obj.optJSONArray("ordered_items")
            ?: obj.optJSONArray("item_details")
            ?: obj.optJSONArray("items")
            ?: obj.optJSONArray("item_list")
            ?: obj.optJSONArray("cart_items")
            ?: obj.optJSONArray("line_items")
            ?: obj.optJSONArray("dishList")
            ?: obj.optJSONArray("products")
            ?: obj.optJSONArray("sku_list")
            ?: obj.optJSONArray("dash_items")
            ?: obj.optJSONObject("cart")?.optJSONArray("items")
            ?: obj.optJSONObject("order_details")?.optJSONArray("items")
            ?: obj.optJSONObject("order_details")?.optJSONArray("order_items")
            ?: obj.optJSONArray("order_jobs")?.optJSONObject(0)?.optJSONArray("items")
        if (itemsArr != null) {
            for (i in 0 until itemsArr.length()) {
                val rawEl = itemsArr.opt(i)
                if (rawEl is String && rawEl.isNotBlank()) {
                    itemsList.add(rawEl.trim())
                    continue
                }
                val itObj = rawEl as? JSONObject ?: continue
                val name = firstNonBlank(
                    itObj.optString("name"),
                    itObj.optString("display_name"),
                    itObj.optString("product_name"),
                    itObj.optString("dish_name"),
                    itObj.optString("menu_item_name"),
                    itObj.optString("itemName"),
                    itObj.optString("title"),
                    itObj.optString("item_name"),
                    itObj.optString("productName"),
                    itObj.optString("sku_name"),
                    itObj.optString("variant_name"),
                    itObj.optJSONObject("product")?.optString("name"),
                    itObj.optJSONObject("productVariant")?.optString("name"),
                    itObj.optJSONObject("product_variant")?.optString("name")
                )
                val qty = itObj.optInt("quantity", itObj.optInt("qty", itObj.optInt("count", 1))).coerceAtLeast(1)
                val itemPrice = firstPositiveDouble(
                    extractDoubleField(itObj, "final_price"),
                    extractDoubleField(itObj, "total"),
                    extractDoubleField(itObj, "price"),
                    extractDoubleField(itObj, "sellingPrice")
                )
                if (name.isNotBlank()) {
                    if (itemPrice > 0.0) {
                        val pStr = if (itemPrice % 1.0 == 0.0) itemPrice.toLong().toString() else String.format(Locale.US, "%.2f", itemPrice)
                        itemsList.add("$name x$qty (₹$pStr)")
                    } else {
                        itemsList.add("$name x$qty")
                    }
                }
            }
        }
        val itemsStr = if (itemsList.isNotEmpty()) {
            itemsList.joinToString(", ")
        } else {
            firstNonBlank(
                obj.optString("dishString"),
                obj.optString("items_summary"),
                obj.optString("item_names"),
                obj.optString("itemsText")
            )
        }

        if (OrderVaultStatusClassifier.isStatusCancelledOrFailed(itemsStr)) {
            return CandidateParseResult.Rejected(canonicalId)
        }

        val rawLocation = firstNonBlank(
            obj.optString("restaurant_city_name"),
            obj.optString("city_name"),
            obj.optString("cityName"),
            obj.optString("city"),
            obj.optJSONObject("delivery_address")?.optString("city"),
            obj.optJSONObject("delivery_address")?.optString("area"),
            obj.optJSONObject("delivery_address")?.optString("address"),
            obj.optJSONObject("resInfo")?.optJSONObject("locality")?.optString("cityName"),
            obj.optJSONObject("resInfo")?.optJSONObject("locality")?.optString("localityName"),
            obj.optJSONObject("restaurant")?.optString("city"),
            obj.optString("restaurant_area_name"),
            obj.optString("area_name"),
            obj.optString("locality")
        )
        val district = normalizeDistrict(rawLocation)

        return CandidateParseResult.Accepted(
            VaultOrder(
                id = canonicalId,
                platform = platformLabel,
                restaurant = merchant,
                amount = amount,
                dateMillis = dateMillis,
                itemsSummary = itemsStr,
                status = status,
                district = district,
                hasValidDate = hasValidDate,
                hasTimeComponent = hasTimeComponent
            )
        )
    }

    internal fun firstNonBlank(vararg values: String?): String {
        for (v in values) {
            if (!v.isNullOrBlank() && v != "null") return v.trim()
        }
        return ""
    }

    private fun firstPositiveDouble(vararg values: Double): Double {
        for (v in values) {
            if (!v.isNaN() && !v.isInfinite() && v > 0.0) return v
        }
        return 0.0
    }

    private fun parseMoneyString(s: String?): Double {
        if (s.isNullOrBlank()) return -1.0
        val cleaned = s.replace(Regex("[^0-9.]"), "")
        return cleaned.toDoubleOrNull() ?: -1.0
    }

    private fun normalizeDateString(raw: String): String {
        var s = raw.trim().replace(Regex("\\s+"), " ")
        // Strip leading phrases like "Ordered on ", "Delivered on ", "Placed on "
        s = s.replace(Regex("^(?:ordered|delivered|placed)\\s+(?:on|at)\\s+", RegexOption.IGNORE_CASE), "")
        // Strip leading weekday names like "Thu, " or "Monday, "
        s = s.replace(Regex("^(?:mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun)[a-z]*,?\\s+", RegexOption.IGNORE_CASE), "")
        // Strip ordinal suffixes: "12th Oct" -> "12 Oct"
        s = s.replace(Regex("\\b(\\d{1,2})(?:st|nd|rd|th)\\b", RegexOption.IGNORE_CASE), "$1")
        // Normalize Blinkit's "12 Oct'24" -> "12 Oct '24"
        s = s.replace(Regex("([A-Za-z])'(\\d{2})\\b"), "$1 '$2")
        // Normalize lowercase am/pm -> AM/PM
        s = s.replace(Regex("\\b(am|pm)\\b", RegexOption.IGNORE_CASE)) { it.value.uppercase(Locale.US) }
        return s.trim()
    }

    internal fun parseTimestampDetailed(vararg raw: Any?): ParsedTimestampResult? {
        for (v in raw) {
            if (v == null) continue
            when (v) {
                is Number -> {
                    val l = v.toLong()
                    if (l > 1_000_000_000_000L) return ParsedTimestampResult(l, true)
                    if (l > 1_000_000_000L) return ParsedTimestampResult(l * 1000L, true)
                }
                is String -> {
                    val original = v.trim()
                    if (original.isBlank() || original.equals("null", ignoreCase = true)) continue
                    if (Regex("^\\d{1,2}:\\d{2}(?::\\d{2})?\\s*(?:AM|PM|am|pm)?$").matches(original)) continue

                    // Numeric epoch string (including float seconds like "1705312345.0")
                    original.toDoubleOrNull()?.toLong()?.let { l ->
                        if (l > 1_000_000_000_000L) return ParsedTimestampResult(l, true)
                        if (l > 1_000_000_000L) return ParsedTimestampResult(l * 1000L, true)
                    }

                    val s = normalizeDateString(original)

                    // Handle "Today, 8:15 PM" / "Yesterday, 8:15 PM"
                    val relMatch = Regex("^(today|yesterday)(?:[,\\s]+(?:at\\s+)?(\\d{1,2}:\\d{2}\\s*(?:AM|PM)?))?$", RegexOption.IGNORE_CASE).find(s)
                    if (relMatch != null) {
                        val zone = ZoneId.systemDefault()
                        var baseDate = LocalDate.now(zone)
                        if (relMatch.groupValues[1].equals("yesterday", ignoreCase = true)) {
                            baseDate = baseDate.minusDays(1)
                        }
                        val timePart = relMatch.groupValues[2].trim()
                        if (timePart.isNotBlank()) {
                            val parsedTime = listOf("hh:mm a", "h:mm a", "HH:mm").firstNotNullOfOrNull { pat ->
                                runCatching {
                                    val dtf = DateTimeFormatterBuilder().parseCaseInsensitive().appendPattern(pat).toFormatter(Locale.US).withResolverStyle(ResolverStyle.STRICT)
                                    LocalTime.parse(timePart, dtf)
                                }.getOrNull()
                            }
                            if (parsedTime != null) {
                                val millis = baseDate.atTime(parsedTime.hour, parsedTime.minute)
                                    .atZone(zone)
                                    .toInstant()
                                    .toEpochMilli()
                                return ParsedTimestampResult(millis, true)
                            }
                        }
                        val millis = baseDate.atStartOfDay(zone).toInstant().toEpochMilli()
                        return ParsedTimestampResult(millis, false)
                    }

                    // Normalize fractional seconds on ISO strings (with or without TZ)
                    val cleanedIso = s
                        .replace(Regex("\\.\\d+(Z|[+-]\\d\\d:?\\d\\d)$"), "$1")
                        .replace(Regex("\\.\\d+$"), "")
                        .replace(Regex("([+-]\\d\\d)(\\d\\d)$"), "$1:$2")

                    val timedPatterns = listOf(
                        "yyyy-MM-dd HH:mm:ss",
                        "yyyy-MM-dd HH:mm",
                        "yyyy-MM-dd'T'HH:mm:ss'Z'",
                        "yyyy-MM-dd'T'HH:mm:ssXXX",
                        "yyyy-MM-dd'T'HH:mm:ss",
                        "MMMM dd, yyyy 'at' hh:mm a",
                        "MMMM d, yyyy 'at' h:mm a",
                        "MMM dd, yyyy 'at' hh:mm a",
                        "MMM d, yyyy 'at' h:mm a",
                        "MMMM dd, yyyy, hh:mm a",
                        "MMMM d, yyyy, h:mm a",
                        "MMM dd, yyyy, hh:mm a",
                        "MMM d, yyyy, h:mm a",
                        "MMM dd, yyyy hh:mm a",
                        "MMM d, yyyy h:mm a",
                        "dd MMM yyyy, hh:mm a",
                        "d MMM yyyy, h:mm a",
                        "dd MMM yyyy 'at' hh:mm a",
                        "d MMM yyyy 'at' h:mm a",
                        "dd MMM yyyy hh:mm a",
                        "d MMM yyyy h:mm a",
                        "dd MMM ''yy, hh:mm a",
                        "d MMM ''yy, h:mm a",
                        "dd MMM ''yy hh:mm a",
                        "dd/MM/yyyy HH:mm:ss",
                        "dd/MM/yyyy HH:mm",
                        "dd-MM-yyyy HH:mm:ss",
                        "dd-MM-yyyy HH:mm",
                        "MMM dd, yyyy, hh:mm a",
                        "MMM d, yyyy, h:mm a",
                        "MMM dd, yyyy hh:mm a",
                        "MMM d, yyyy h:mm a",
                        "MMM dd yyyy hh:mm a",
                        "MMM d yyyy h:mm a"
                    )
                    val zone = ZoneId.systemDefault()
                    for (pattern in timedPatterns) {
                        val candidate = if (pattern.contains("'T'")) cleanedIso else s
                        val parsedMillis = runCatching {
                            when {
                                pattern.endsWith("'Z'") -> Instant.parse(candidate).toEpochMilli()
                                pattern.endsWith("XXX") -> OffsetDateTime.parse(candidate).toInstant().toEpochMilli()
                                else -> {
                                    val dtf = DateTimeFormatterBuilder()
                                        .parseCaseInsensitive()
                                        .appendPattern(pattern.replace("yyyy", "uuuu"))
                                        .toFormatter(Locale.US)
                                        .withResolverStyle(ResolverStyle.SMART)
                                    LocalDateTime.parse(candidate, dtf).atZone(zone).toInstant().toEpochMilli()
                                }
                            }
                        }.getOrNull()
                        if (parsedMillis != null) return ParsedTimestampResult(parsedMillis, true)
                    }

                    val dateOnlyPatterns = listOf(
                        "yyyy-MM-dd", "dd MMM ''yy", "d MMM ''yy", "dd MMM yyyy", "d MMM yyyy",
                        "MMMM dd, yyyy", "MMMM d, yyyy", "MMM dd, yyyy", "MMM d, yyyy",
                        "MMM dd yyyy", "MMM d yyyy",
                        "dd/MM/yyyy", "dd-MM-yyyy"
                    )
                    for (pattern in dateOnlyPatterns) {
                        val parsedMillis = runCatching {
                            val dtf = DateTimeFormatterBuilder()
                                .parseCaseInsensitive()
                                .appendPattern(pattern.replace("yyyy", "uuuu"))
                                .toFormatter(Locale.US)
                                .withResolverStyle(ResolverStyle.SMART)
                            LocalDate.parse(s, dtf).atStartOfDay(zone).toInstant().toEpochMilli()
                        }.getOrNull()
                        if (parsedMillis != null) return ParsedTimestampResult(parsedMillis, false)
                    }

                    val currentYear = LocalDate.now(zone).year
                    val yearlessTimed = listOf(
                        "dd MMM, hh:mm a uuuu", "d MMM, h:mm a uuuu", "dd MMM hh:mm a uuuu",
                        "dd MMM 'at' hh:mm a uuuu", "MMM dd, hh:mm a uuuu", "MMM d, h:mm a uuuu"
                    )
                    for (pattern in yearlessTimed) {
                        val parsedLdt = runCatching {
                            val dtf = DateTimeFormatterBuilder()
                                .parseCaseInsensitive()
                                .appendPattern(pattern)
                                .toFormatter(Locale.US)
                                .withResolverStyle(ResolverStyle.SMART)
                            LocalDateTime.parse("$s $currentYear", dtf)
                        }.getOrNull()
                        if (parsedLdt != null) {
                            var ms = parsedLdt.atZone(zone).toInstant().toEpochMilli()
                            if (ms > System.currentTimeMillis() + 86_400_000L) {
                                ms = parsedLdt.minusYears(1).atZone(zone).toInstant().toEpochMilli()
                            }
                            return ParsedTimestampResult(ms, true)
                        }
                    }

                    val yearlessDateOnly = listOf("dd MMM uuuu", "MMM dd uuuu").firstNotNullOfOrNull { pat ->
                        runCatching {
                            val dtf = DateTimeFormatterBuilder()
                                .parseCaseInsensitive()
                                .appendPattern(pat)
                                .toFormatter(Locale.US)
                                .withResolverStyle(ResolverStyle.SMART)
                            LocalDate.parse("$s $currentYear", dtf)
                        }.getOrNull()
                    }
                    if (yearlessDateOnly != null) {
                        var ms = yearlessDateOnly.atStartOfDay(zone).toInstant().toEpochMilli()
                        if (ms > System.currentTimeMillis() + 86_400_000L) {
                            ms = yearlessDateOnly.minusYears(1).atStartOfDay(zone).toInstant().toEpochMilli()
                        }
                        return ParsedTimestampResult(ms, false)
                    }
                }
            }
        }
        return null
    }

    fun parseTimestampOrNull(vararg raw: Any?): Long? = parseTimestampDetailed(*raw)?.millis

    fun normalizeDistrict(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isBlank() || s.equals("null", ignoreCase = true)) return ""
        if (Regex("""^\d{1,2}:\d{2}\s*(?:am|pm)?$""", RegexOption.IGNORE_CASE).matches(s)) return ""
        val low = s.lowercase()
        val mapping = listOf(
            "chennai" to "Chennai",
            "ramapuram" to "Chennai",
            "porur" to "Chennai",
            "guindy" to "Chennai",
            "ashok nagar" to "Chennai",
            "tambaram" to "Chennai",
            "velachery" to "Chennai",
            "adyar" to "Chennai",
            "st. thomas mount" to "Chennai",
            "thomas mount" to "Chennai",
            "vadapalani" to "Chennai",
            "anna nagar" to "Chennai",
            "t nagar" to "Chennai",
            "pallavaram" to "Chennai",
            "chromepet" to "Chennai",
            "sholinganallur" to "Chennai",
            "perungudi" to "Chennai",
            "medavakkam" to "Chennai",
            "karur" to "Karur",
            "gandhigramam" to "Karur",
            "tiruchirappalli" to "Tiruchirappalli",
            "trichy" to "Tiruchirappalli",
            "thanjavur" to "Thanjavur",
            "kumbakonam" to "Thanjavur",
            "coimbatore" to "Coimbatore",
            "madurai" to "Madurai",
            "salem" to "Salem",
            "erode" to "Erode",
            "vellore" to "Vellore",
            "bengaluru" to "Bengaluru",
            "bangalore" to "Bengaluru",
            "puducherry" to "Puducherry",
            "pondicherry" to "Puducherry",
            "ooty" to "Nilgiris",
            "nilgiris" to "Nilgiris"
        )
        for ((k, v) in mapping) {
            if (low.contains(k)) return v
        }
        val part = if (s.contains(",")) s.substringAfterLast(",").trim() else s
        return part.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
    }

    fun inferDistrict(order: VaultOrder): String {
        val direct = normalizeDistrict(order.district)
        if (direct.isNotBlank()) return direct
        val fromText = normalizeDistrict("${order.restaurant} ${order.itemsSummary}")
        if (fromText.isNotBlank() && fromText != "${order.restaurant} ${order.itemsSummary}".trim()) {
            return fromText
        }
        return "Other / Unspecified"
    }

    fun parseDateFromFreeText(text: String?): Long? {
        if (text.isNullOrBlank()) return null
        val iso = Regex("\\b(20\\d{2}-\\d{2}-\\d{2}(?:[T ]\\d{2}:\\d{2}(?::\\d{2})?)?)\\b").find(text)
        if (iso != null) {
            parseTimestampOrNull(iso.groupValues[1])?.let { return it }
        }
        val m = Regex("\\b(\\d{1,2}(?:st|nd|rd|th)?\\s+(?:Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*(?:[,'\\s]+\\d{2,4})?(?:[,\\s]+(?:at\\s+)?\\d{1,2}:\\d{2}\\s*(?:AM|PM|am|pm)?)?)\\b", RegexOption.IGNORE_CASE).find(text)
        if (m != null) {
            parseTimestampOrNull(m.groupValues[1])?.let { return it }
        }
        val slash = Regex("\\b(\\d{1,2}/\\d{1,2}/20\\d{2})\\b").find(text)
        return if (slash != null) parseTimestampOrNull(slash.groupValues[1]) else null
    }

    private fun parsePluxeeTransaction(obj: JSONObject): CandidateParseResult {
        // Reject card/wallet/balance summary payloads (e.g. Meal Card balance ₹11,394.29)
        val hasExplicitTxnId = obj.has("transactionId") || obj.has("txnId") || obj.has("transaction_id") ||
            obj.has("referenceId") || obj.has("refId") || obj.has("paymentId") || obj.has("eventId") ||
            obj.has("rrn")
        val looksLikeBalanceCard = obj.has("availableBalance") || obj.has("currentBalance") ||
            obj.has("cardBalance") || obj.has("maskedCardNumber") || obj.has("cardNumber") ||
            obj.has("expiryDate") || obj.has("cardStatus") || obj.has("purseBalance")
        if (looksLikeBalanceCard && !hasExplicitTxnId) return CandidateParseResult.NotAnOrder

        val hasTxnId = hasExplicitTxnId || obj.has("id") || obj.has("order_id") || obj.has("dom_order_id")
        val hasAmt = obj.has("amount") || obj.has("transactionAmount") || obj.has("txnAmount") ||
            obj.has("debitAmount") || obj.has("billingAmount") || obj.has("settlementAmount") ||
            obj.has("amountInPaise")
        val hasDateField = obj.has("transactionDate") || obj.has("txnDate") || obj.has("transactionTime") ||
            obj.has("txnDateTime") || obj.has("transactionDateTime") || obj.has("eventTime") ||
            obj.has("timestamp") || obj.has("createdAt") || obj.has("createdDate") ||
            obj.has("createdTime") || obj.has("postingDate") || obj.has("valueDate") || obj.has("date")
        if (!hasTxnId || !hasAmt || !hasDateField) return CandidateParseResult.NotAnOrder

        val id = firstNonBlank(
            obj.optString("transactionId"),
            obj.optString("txnId"),
            obj.optString("transaction_id"),
            obj.optString("referenceId"),
            obj.optString("refId"),
            obj.optString("paymentId"),
            obj.optString("eventId"),
            obj.optString("rrn"),
            obj.optString("order_id"),
            obj.optString("dom_order_id"),
            obj.optString("id")
        )
        if (id.isBlank()) return CandidateParseResult.NotAnOrder

        val canonicalId = OrderVaultStore.canonicalOrderId("PLUXEE_$id")
        val txnType = firstNonBlank(
            obj.optString("transactionType"),
            obj.optString("txnType"),
            obj.optString("direction"),
            obj.optString("entryType"),
            obj.optString("type"),
            obj.optString("debitCredit")
        ).uppercase()
        if (txnType.contains("CREDIT") || txnType == "CR" || txnType.contains("RELOAD") || txnType.contains("TOPUP") || txnType.contains("REFUND")) {
            return CandidateParseResult.Rejected(canonicalId)
        }
        val status = firstNonBlank(obj.optString("status"), obj.optString("txnStatus"), obj.optString("state"), "Delivered")
        if (OrderVaultStatusClassifier.isStatusCancelledOrFailed(status) ||
            status.contains("DECLIN", ignoreCase = true) ||
            status.contains("REJECT", ignoreCase = true) ||
            status.contains("REVERS", ignoreCase = true)
        ) {
            return CandidateParseResult.Rejected(canonicalId)
        }

        val paiseAmt = extractDoubleField(obj, "amountInPaise")
        val amount = firstPositiveDouble(
            extractDoubleField(obj, "amount"),
            extractDoubleField(obj, "transactionAmount"),
            extractDoubleField(obj, "txnAmount"),
            extractDoubleField(obj, "debitAmount"),
            extractDoubleField(obj, "billingAmount"),
            extractDoubleField(obj, "settlementAmount"),
            if (paiseAmt > 0.0) paiseAmt / 100.0 else -1.0
        )
        if (amount <= 0.0) return CandidateParseResult.NotAnOrder

        val merchantObj = obj.optJSONObject("merchant")
            ?: obj.optJSONObject("merchantDetails")
            ?: obj.optJSONObject("payee")
            ?: obj.optJSONObject("counterparty")
        val merchant = firstNonBlank(
            obj.optString("merchantName"),
            merchantObj?.optString("name").orEmpty(),
            merchantObj?.optString("merchantName").orEmpty(),
            merchantObj?.optString("displayName").orEmpty(),
            merchantObj?.optString("title").orEmpty(),
            if (obj.opt("merchant") is String) obj.optString("merchant") else "",
            obj.optString("outletName"),
            obj.optString("title"),
            obj.optString("narration"),
            obj.optString("description"),
            obj.optString("remarks"),
            "Pluxee Spend"
        )
        val benefit = firstNonBlank(
            obj.optString("benefitName"),
            obj.optString("walletName"),
            obj.optString("cardType"),
            obj.optString("purseName"),
            "Meal Card"
        )
        if (id.startsWith("PLX_DOM_ND_")) return CandidateParseResult.NotAnOrder
        val rawDate = firstNonBlank(
            obj.optString("transactionDate"),
            obj.optString("txnDate"),
            obj.optString("transactionTime"),
            obj.optString("txnDateTime"),
            obj.optString("transactionDateTime"),
            obj.optString("eventTime"),
            obj.optString("timestamp"),
            obj.optString("createdAt"),
            obj.optString("createdDate"),
            obj.optString("createdTime"),
            obj.optString("postingDate"),
            obj.optString("valueDate"),
            obj.optString("date")
        )
        val parsedTs = parseTimestampDetailed(rawDate)
        if (parsedTs == null || parsedTs.millis <= 0L) return CandidateParseResult.NotAnOrder
        return CandidateParseResult.Accepted(
            VaultOrder(
                id = canonicalId,
                platform = VaultPlatform.PLUXEE.label,
                restaurant = merchant,
                amount = amount,
                dateMillis = parsedTs.millis,
                itemsSummary = "Pluxee $benefit",
                status = "Delivered",
                hasValidDate = true,
                hasTimeComponent = parsedTs.hasTimeComponent || rawDate.contains(":")
            )
        )
    }
}
