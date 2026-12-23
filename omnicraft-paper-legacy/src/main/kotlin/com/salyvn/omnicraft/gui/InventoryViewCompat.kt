package com.salyvn.omnicraft.gui

import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryView

/**
 * InventoryView is an abstract class up to 1.20.6 and an interface from 1.21 on. A direct call on it only links
 * on the kind it was compiled against and throws IncompatibleClassChangeError on the other, so look the method up
 * at runtime. Inside inventory events use `event.inventory`, which is the same top inventory.
 */
internal object InventoryViewCompat {
    private val getTopInventory = InventoryView::class.java.getMethod("getTopInventory")

    fun topInventory(player: Player): Inventory = getTopInventory.invoke(player.openInventory) as Inventory
}
