package com.ledgekit.app.data

/**
 * Converts between the public [VaultOrder] model (still uses Double
 * amount for backward compatibility with call sites) and the
 * Room-persisted [VaultOrderEntity] (amount in paise, canonical ID).
 */
fun VaultOrder.toEntity(capturedAt: Long = System.currentTimeMillis()): VaultOrderEntity {
    val canonId = OrderVaultStore.canonicalOrderId(id)
    return VaultOrderEntity(
        canonicalId = canonId.ifBlank { "raw_${id}_${dateMillis}" },
        rawId = id,
        platform = platform,
        restaurant = restaurant,
        amountPaise = Money.toPaise(amount),
        dateMillis = dateMillis,
        itemsSummary = itemsSummary,
        status = status,
        district = district,
        hasValidDate = hasValidDate,
        hasTimeComponent = hasTimeComponent,
        capturedAtMillis = capturedAt
    )
}

fun VaultOrderEntity.toVaultOrder(): VaultOrder = VaultOrder(
    id = canonicalId,
    platform = platform,
    restaurant = restaurant,
    amount = Money.fromPaise(amountPaise),
    dateMillis = dateMillis,
    itemsSummary = itemsSummary,
    status = status,
    district = district,
    hasValidDate = hasValidDate,
    hasTimeComponent = hasTimeComponent
)
