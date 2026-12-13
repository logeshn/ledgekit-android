package com.ledgekit.app.data

import org.json.JSONArray
import org.json.JSONObject

internal object OrderVaultStatusClassifier {
    private fun normalizeStatusText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        return raw
            .replace(Regex("([a-z0-9])([A-Z])"), "$1 $2")
            .replace(Regex("([A-Z]+)([A-Z][a-z])"), "$1 $2")
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
    }

    private val CANCELLED_OR_FAILED_REGEX = Regex(
        "\\b(?:(?:order|payment|txn|tx)?(?:cancel\\w*|fail\\w*|reject\\w*|refund\\w*|abort\\w*|declin\\w*)|unpaid|unsuccessful|incomplete|not delivered|undelivered|not placed|not completed|payment pending|awaiting payment|user dropped|dropped|expired|reversed|chargeback|timed out|timeout|abandoned|void|voided)\\b"
    )

    fun isStatusCancelledOrFailed(rawStatus: String?): Boolean {
        val st = normalizeStatusText(rawStatus)
        if (st.isBlank() || st == "null") return false
        return CANCELLED_OR_FAILED_REGEX.containsMatchIn(st)
    }

    private fun isPaymentStatusUnsuccessful(rawStatus: String?): Boolean {
        val st = normalizeStatusText(rawStatus)
        if (st.isBlank() || st == "null") return false
        if (isStatusCancelledOrFailed(st)) return true
        return st == "pending" ||
            st == "initiated" ||
            st == "created" ||
            st == "error" ||
            st == "new" ||
            st == "attempted" ||
            st == "processing" ||
            st == "not paid"
    }

    fun isOrderCancelledOrFailed(order: VaultOrder): Boolean {
        return isStatusCancelledOrFailed(order.status) || isStatusCancelledOrFailed(order.itemsSummary)
    }

    private val CANCEL_REASON_KEYS = listOf(
        "cancel_reason", "cancellation_reason", "cancellation_message",
        "cancelled_by", "canceled_by", "failure_reason", "fail_reason",
        "payment_failure_reason", "rejection_reason", "reject_reason"
    )

    private val NEGATIVE_BOOL_KEYS = listOf(
        "is_cancelled", "isCancelled", "is_canceled", "isCanceled",
        "is_failed", "isFailed", "is_payment_failed", "isPaymentFailed",
        "payment_failed", "is_refund_initiated", "refund_initiated",
        "is_refunded", "isRefunded", "isOrderCancelled", "order_cancelled"
    )

    private val PAYMENT_STATUS_KEYS = listOf(
        "payment_status", "paymentStatus", "payment_txn_status", "paymentTxnStatus",
        "pg_status", "pgStatus", "txn_status", "txnStatus", "payment_state", "paymentState"
    )

    private val NON_STATUS_KEY_HINTS = listOf(
        "item", "dish", "product", "menu", "name", "address", "instruction", "note",
        "image", "img", "url", "link", "review", "rating", "feedback", "coupon", "offer",
        "policy", "disclaimer", "faq", "help", "terms", "tooltip", "tnc", "banner",
        "promo", "description", "desc", "cancellable", "cancelable", "can_cancel",
        "support", "chat", "template", "config", "analytics", "experiment", "retry",
        "placeholder", "hint"
    )

    private val STATUS_KEY_HINTS = listOf(
        "status", "state", "payment", "delivery", "label", "message", "title",
        "subtitle", "text", "header", "badge", "pill", "reason", "cancel", "fail", "refund"
    )

    private val FAILED_PHRASE_REGEX = Regex(
        "\\b(payment\\s*(has\\s*)?(failed|failure|unsuccessful|declined|pending|aborted|expired|dropped|incomplete|cancel+ed|reversed)|" +
            "txn\\s*(failed|failure|aborted|declined|pending)|" +
            "transaction\\s*(failed|failure|declined|aborted|reversed)|" +
            "order\\s*(was\\s*|is\\s*|has\\s*been\\s*)?(cancel+ed|failed|rejected|aborted|declined|refunded|unsuccessful|incomplete)|" +
            "auto\\s*cancel+ed|user\\s*cancel+ed|user\\s*dropped|" +
            "cancel+ed|failed|failure|rejected|unsuccessful|not\\s*delivered|undelivered|aborted|declined|" +
            "refunded|refund\\s*initiated|payment\\s*pending|awaiting\\s*payment|chargeback|timed\\s*out)\\b",
        RegexOption.IGNORE_CASE
    )

    private fun isMeaningfulReason(raw: String?): Boolean {
        val s = raw?.trim().orEmpty()
        if (s.isBlank()) return false
        val low = s.lowercase()
        return low != "null" && low != "none" && low != "n/a" && low != "0" && low != "false" && low != "-"
    }

    internal fun objectHasFailedOrCancelledStatus(obj: JSONObject): Boolean {
        val statusObj = obj.optJSONObject("status")
        val stateObj = obj.optJSONObject("order_state") ?: obj.optJSONObject("state")
        val payObj = obj.optJSONObject("payment")
            ?: obj.optJSONObject("payment_details")
            ?: obj.optJSONObject("payment_info")
            ?: obj.optJSONObject("paymentInfo")
            ?: obj.optJSONObject("order_payment_details")
        val deliveryObj = obj.optJSONObject("deliveryDetails")
            ?: obj.optJSONObject("delivery_details")
            ?: obj.optJSONObject("delivery_info")

        val targets = listOfNotNull(obj, statusObj, stateObj, payObj, deliveryObj)

        // 1. Explicit boolean / numeric failure/cancellation flags
        for (target in targets) {
            for (flagKey in NEGATIVE_BOOL_KEYS) {
                val v = target.opt(flagKey)
                if (v is Boolean && v) return true
                if (v is Number && v.toInt() == 1) return true
                if (v is String && v.equals("true", ignoreCase = true)) return true
            }
            // 2. Explicit cancellation / failure reason strings
            for (reasonKey in CANCEL_REASON_KEYS) {
                if (isMeaningfulReason(target.optString(reasonKey))) return true
            }
            // 3. Explicit payment status keys (also rejects "pending", "initiated", "created", "error")
            for (payKey in PAYMENT_STATUS_KEYS) {
                val v = target.opt(payKey)
                if (v is String && isPaymentStatusUnsuccessful(v)) return true
            }
        }

        // 4. General status/state/label scan using ORIGINAL key casing (fixes camelCase opt() bug!)
        for (target in targets) {
            val keys = target.keys()
            while (keys.hasNext()) {
                val origKey = keys.next()
                val kl = origKey.lowercase()
                if (NON_STATUS_KEY_HINTS.any { kl.contains(it) }) continue
                if (STATUS_KEY_HINTS.any { kl.contains(it) }) {
                    val v = target.opt(origKey)
                    if (v is String) {
                        if (kl.contains("payment") && kl.contains("status") && isPaymentStatusUnsuccessful(v)) return true
                        if (isStatusCancelledOrFailed(v)) return true
                        val norm = normalizeStatusText(v)
                        if (kl == "order_status" || kl == "orderstatus" || kl == "status" || kl == "state") {
                            if (norm == "pending" || norm == "initiated" || norm == "created" || norm == "error") return true
                        }
                    }
                }
            }
        }

        // If top-level order/delivery status is explicitly Delivered/Completed (and steps 1-4 passed
        // with no payment failure or cancel reason), do not let nested item-level partial refunds
        // or doorstep delivery notes false-reject the whole order.
        val topStatus = normalizeStatusText(
            OrderVaultJsonParser.firstNonBlank(
                obj.optString("order_status"),
                obj.optString("orderStatus"),
                obj.optString("order_delivery_status"),
                obj.optString("delivery_status"),
                obj.optString("deliveryStatus"),
                obj.optString("status")
            )
        )
        if (topStatus == "delivered" || topStatus == "completed" || topStatus == "order delivered") {
            return false
        }

        // 5. Deep scan for nested Zomato/Swiggy/Blinkit/Zepto status labels
        return deepHasFailedSignal(obj, 0, parentKeyIsStatus = false)
    }

    private fun deepHasFailedSignal(node: Any?, depth: Int, parentKeyIsStatus: Boolean): Boolean {
        if (depth > 8) return false
        when (node) {
            is JSONObject -> {
                val keys = node.keys()
                while (keys.hasNext()) {
                    val origKey = keys.next()
                    val kl = origKey.lowercase()
                    val v = node.opt(origKey)
                    if (v is Boolean) {
                        if (v && (kl.contains("cancel") || kl.contains("fail") || kl.contains("reject") || kl.contains("refund")) &&
                            !kl.contains("cancellable") && !kl.contains("can_cancel") && !kl.contains("cancelable") &&
                            !kl.startsWith("is_cancel_") && !kl.startsWith("show") && !kl.startsWith("allow") &&
                            !kl.contains("policy")
                        ) return true
                        continue
                    }
                    if (NON_STATUS_KEY_HINTS.any { kl.contains(it) }) continue
                    val keyIsStatus = parentKeyIsStatus || STATUS_KEY_HINTS.any { kl.contains(it) }
                    when (v) {
                        is String -> {
                            if (keyIsStatus && v.length in 3..110) {
                                val norm = normalizeStatusText(v)
                                if (FAILED_PHRASE_REGEX.containsMatchIn(norm)) return true
                                if (kl.contains("payment") && kl.contains("status") && isPaymentStatusUnsuccessful(norm)) return true
                            }
                        }
                        is JSONObject, is JSONArray -> {
                            if (deepHasFailedSignal(v, depth + 1, keyIsStatus)) return true
                        }
                    }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    val v = node.opt(i)
                    when (v) {
                        is String -> {
                            if (parentKeyIsStatus && v.length in 3..110) {
                                val norm = normalizeStatusText(v)
                                if (FAILED_PHRASE_REGEX.containsMatchIn(norm)) return true
                            }
                        }
                        is JSONObject, is JSONArray -> {
                            if (deepHasFailedSignal(v, depth + 1, parentKeyIsStatus)) return true
                        }
                    }
                }
            }
        }
        return false
    }
}
