package com.ledgekit.app.data

import org.junit.Assert.assertEquals
import org.junit.Test

class BusinessKhataAndInventoryTest {

    @Test
    fun computesReceivablesPayablesStockValueAndLowStockCorrectly() {
        val snap = BusinessKhataInventorySnapshot(
            khataEntries = listOf(
                KhataEntry(id = 1, partyName = "Karur Bakery", partyType = KhataPartyType.CUSTOMER, balancePaise = 250_000L, note = "50 kulfis"),
                KhataEntry(id = 2, partyName = "Milk Dairy Supplier", partyType = KhataPartyType.SUPPLIER, balancePaise = -120_000L, note = "Pending dairy bill")
            ),
            inventoryItems = listOf(
                InventoryItem(id = 1, name = "Malai Kulfi Box", unit = "boxes", quantity = 3, reorderLevel = 5, unitCostPaise = 25_000L, unitPricePaise = 40_000L),
                InventoryItem(id = 2, name = "Pista Kulfi Box", unit = "boxes", quantity = 12, reorderLevel = 5, unitCostPaise = 30_000L, unitPricePaise = 45_000L)
            )
        )

        assertEquals(250_000L, snap.totalReceivablesPaise)
        assertEquals(120_000L, snap.totalPayablesPaise)
        assertEquals(435_000L, snap.totalStockValuePaise)
        assertEquals(listOf("Malai Kulfi Box"), snap.lowStockItems.map { it.name })
    }
}
