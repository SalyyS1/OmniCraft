package com.salyvn.omnicraft.core

class CraftMatcher {
    fun keyOf(item: CraftItem): ItemKey {
        return ItemKey(
            mode = item.mode,
            material = item.material.uppercase(),
            uid = item.uid,
            mmoType = item.mmoType?.uppercase(),
            mmoId = item.mmoId?.uppercase()
        )
    }

    fun matches(required: CraftItem, actual: InventoryEntry): Boolean = matches(required, actual.key)

    fun matches(required: CraftItem, actual: ItemKey): Boolean {
        val expected = keyOf(required)
        if (expected.uid != null) return expected.uid == actual.uid
        // Saving an exact item in one recipe must not take it away from recipes that accept the whole material.
        if (actual.uid != null && !actual.isExact) return false
        if (expected.mode == ItemMode.MMOITEMS) {
            return actual.mode == ItemMode.MMOITEMS &&
                expected.mmoType == actual.mmoType &&
                expected.mmoId == actual.mmoId
        }
        return actual.mode == ItemMode.VANILLA && expected.material == actual.material
    }
}
