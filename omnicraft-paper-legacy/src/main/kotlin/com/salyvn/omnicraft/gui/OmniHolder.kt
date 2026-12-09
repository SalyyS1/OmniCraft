package com.salyvn.omnicraft.gui

import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import java.util.UUID

class OmniHolder(
    val type: GuiType,
    val categoryId: String? = null,
    val recipeId: String? = null,
    val searchQuery: String? = null,
    val action: String? = null,
    val editorSlot: Int = -1,
    val page: Int = 0,
    val itemType: String? = null,
    val queueSlots: Map<Int, QueueSlotTarget> = emptyMap()
) : InventoryHolder {
    private var inventory: Inventory? = null
    override fun getInventory(): Inventory = inventory ?: error("Inventory is not attached")
    fun attach(value: Inventory) {
        inventory = value
    }
}

sealed interface QueueSlotTarget {
    data object ActiveTimedJob : QueueSlotTarget
    data object ActiveAutoCraft : QueueSlotTarget
    data class ReadyJob(val jobId: UUID) : QueueSlotTarget
}

enum class GuiType {
    MAIN,
    CATEGORY,
    SEARCH,
    RECIPE,
    QUEUE,
    SETTINGS,
    BROWSE,
    ADMIN_CATEGORY,
    EDITOR,
    ITEM_MODE,
    VANILLA_BROWSER,
    MMO_TYPE_BROWSER,
    MMO_ITEM_BROWSER
}
