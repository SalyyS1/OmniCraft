package com.salyvn.omnicraft.gui

import com.salyvn.omnicraft.OmniCraftPlugin
import com.salyvn.omnicraft.craft.CraftService
import org.bukkit.Material
import org.bukkit.entity.HumanEntity
import org.bukkit.entity.Item
import org.bukkit.entity.Player
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryAction
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.event.inventory.InventoryType
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.InventoryView
import org.bukkit.inventory.ItemStack
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.verifyNoInteractions
import org.mockito.Mockito.`when`
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Runs the menu listener on the 1.20.4 API, where InventoryView is an abstract class. The plugin is compiled
 * against a newer API where it is an interface, so a direct call on it does not link on these servers.
 */
class MenuProtectionOnOldestServerTest {
    private val menus = mock(MenuService::class.java)
    private val listener = GuiListener(mock(OmniCraftPlugin::class.java), menus, mock(CraftService::class.java))
    private val player = mock(Player::class.java).also {
        `when`(it.hasPermission("omnicraft.use")).thenReturn(true)
        `when`(it.hasPermission("omnicraft.admin")).thenReturn(true)
    }
    private val playerInventory = inventory(36, player)

    @Test
    fun `these tests run where InventoryView is a class`() {
        assertFalse(InventoryView::class.java.isInterface)
    }

    @Test
    fun `menu clicks are cancelled and still handled`() {
        val event = click(menuView(GuiType.MAIN), 49, ClickType.LEFT)
        listener.onClick(event)
        assertTrue(event.isCancelled)
        verify(menus).openQueue(player)
    }

    @Test
    fun `every click type on a menu icon is cancelled`() {
        for (type in ClickType.entries) {
            val event = click(menuView(GuiType.ITEM_MODE), 0, type)
            listener.onClick(event)
            assertTrue(event.isCancelled, "$type was not cancelled")
        }
    }

    @Test
    fun `own inventory stays usable only beside the recipe editor`() {
        val besideEditor = click(menuView(GuiType.EDITOR), 60, ClickType.LEFT)
        listener.onClick(besideEditor)
        assertFalse(besideEditor.isCancelled)

        val shiftBesideEditor = click(menuView(GuiType.EDITOR), 60, ClickType.SHIFT_LEFT)
        listener.onClick(shiftBesideEditor)
        assertTrue(shiftBesideEditor.isCancelled)

        val besidePlayerMenu = click(menuView(GuiType.MAIN), 60, ClickType.LEFT)
        listener.onClick(besidePlayerMenu)
        assertTrue(besidePlayerMenu.isCancelled)
    }

    @Test
    fun `drags over a menu are cancelled`() {
        val stack = mock(ItemStack::class.java)
        `when`(stack.type).thenReturn(Material.STONE)
        `when`(stack.clone()).thenReturn(stack)
        val event = InventoryDragEvent(menuView(GuiType.MAIN), null, stack, false, mapOf(3 to stack))
        listener.onDrag(event)
        assertTrue(event.isCancelled)
    }

    @Test
    fun `dropping items is cancelled only while a menu is open`() {
        val inMenu = drop(menuView(GuiType.MAIN))
        listener.onDrop(inMenu)
        assertTrue(inMenu.isCancelled)

        val inChest = drop(chestView())
        listener.onDrop(inChest)
        assertFalse(inChest.isCancelled)
    }

    @Test
    fun `clicks in other inventories are left alone`() {
        val event = click(chestView(), 3, ClickType.LEFT)
        listener.onClick(event)
        assertFalse(event.isCancelled)
        verifyNoInteractions(menus)
    }

    private fun drop(open: InventoryView): PlayerDropItemEvent {
        `when`(player.openInventory).thenReturn(open)
        return PlayerDropItemEvent(player, mock(Item::class.java))
    }

    private fun click(view: InventoryView, rawSlot: Int, type: ClickType) =
        InventoryClickEvent(view, InventoryType.SlotType.CONTAINER, rawSlot, type, InventoryAction.PICKUP_ALL)

    private fun menuView(type: GuiType): InventoryView = view(inventory(54, OmniHolder(type)))

    private fun chestView(): InventoryView = view(inventory(27, mock(InventoryHolder::class.java)))

    private fun inventory(size: Int, holder: InventoryHolder): Inventory {
        val inventory = mock(Inventory::class.java)
        `when`(inventory.size).thenReturn(size)
        `when`(inventory.holder).thenReturn(holder)
        return inventory
    }

    private fun view(top: Inventory): InventoryView = object : InventoryView() {
        override fun getTopInventory(): Inventory = top
        override fun getBottomInventory(): Inventory = playerInventory
        override fun getPlayer(): HumanEntity = this@MenuProtectionOnOldestServerTest.player
        override fun getType(): InventoryType = InventoryType.CHEST
        override fun getTitle(): String = ""
        override fun getOriginalTitle(): String = ""
        override fun setTitle(title: String) = Unit
    }
}
