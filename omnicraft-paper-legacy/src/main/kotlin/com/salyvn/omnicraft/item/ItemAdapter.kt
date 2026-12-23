package com.salyvn.omnicraft.item

import com.salyvn.omnicraft.core.CraftItem
import com.salyvn.omnicraft.core.ItemMode
import com.salyvn.omnicraft.core.CraftQualityPolicy
import com.salyvn.omnicraft.core.InventoryEntry
import com.salyvn.omnicraft.core.ItemKey
import com.salyvn.omnicraft.core.ItemRisk
import com.salyvn.omnicraft.hook.HookService
import com.salyvn.omnicraft.util.Text
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.inventory.ItemStack
import org.bukkit.persistence.PersistentDataType

object ItemAdapter {
    var hooks: HookService? = null

    /** Replaced as a whole on every recipe reload; region threads read it while matching inventories. */
    @Volatile
    var templates = ExactItemTemplates()

    private val uidKey = NamespacedKey("omnicraft", "uid")
    private val qualityKey = NamespacedKey("omnicraft", "quality")

    fun key(stack: ItemStack): ItemKey {
        val mmo = hooks?.mmoKey(stack)
        if (mmo != null) {
            return ItemKey(ItemMode.MMOITEMS, stack.type.name, mmoType = mmo.first, mmoId = mmo.second)
        }
        val meta = stack.itemMeta
        val uid = meta?.persistentDataContainer?.get(uidKey, PersistentDataType.STRING) ?: templates.uidOf(stack)
        return ItemKey(ItemMode.VANILLA, stack.type.name, uid)
    }

    /**
     * The uid [key] reports for the item this output gives. Outputs without saved item data have no uid of
     * their own, but the item can still equal one that another recipe uses as an exact ingredient.
     */
    fun producedUid(output: CraftItem): String? {
        if (output.uid != null || output.mode != ItemMode.VANILLA) return output.uid
        val known = templates
        val material = Material.matchMaterial(output.material) ?: return null
        // Plans are made for every opened recipe menu, so only build items that can equal a known one.
        if (!known.covers(material)) return null
        return tryFromCraftItem(output, 1)?.let(known::uidOf)
    }

    fun inventoryEntries(contents: Array<ItemStack?>): List<InventoryEntry> {
        return contents.mapIndexedNotNull { slot, item ->
            if (item == null || item.type.isAir || item.amount <= 0) null
            else InventoryEntry(slot, key(item), item.amount, risk(item))
        }
    }

    fun fromCraftItem(item: CraftItem, amountOverride: Int? = null): ItemStack {
        return tryFromCraftItem(item, amountOverride) ?: missingItem(item, amountOverride)
    }

    fun tryFromCraftItem(item: CraftItem, amountOverride: Int? = null): ItemStack? {
        val amount = (amountOverride ?: item.amount).coerceAtLeast(1)
        if (item.mode == ItemMode.MMOITEMS) {
            return hooks?.mmoItem(item.mmoType, item.mmoId, amount)?.let { applyAdvancedEnchantments(it, item) }
        }
        item.data?.let { data ->
            val stack = ExactItemTemplates.decode(data) ?: return null
            stack.amount = amount
            // An exact item is recognised by comparison and stays free of our tag, so it stacks with the original.
            if (!item.isExact) item.uid?.let { tag(stack, it) }
            return applyAdvancedEnchantments(stack, item)
        }
        val material = Material.matchMaterial(item.material) ?: return null
        val stack = ItemStack(material, amount)
        val meta = stack.itemMeta
        if (meta != null) {
            item.name?.let { meta.displayName(Text.c(it)) }
            if (item.lore.isNotEmpty()) meta.lore(item.lore.map { Text.c(it) })
            item.uid?.let { meta.persistentDataContainer.set(uidKey, PersistentDataType.STRING, it) }
            stack.itemMeta = meta
        }
        return applyAdvancedEnchantments(stack, item)
    }

    fun fromStack(stack: ItemStack): CraftItem {
        val mmo = hooks?.mmoKey(stack)
        val meta = stack.itemMeta
        return if (mmo != null) {
            CraftItem(
                mode = ItemMode.MMOITEMS,
                material = stack.type.name,
                amount = stack.amount.coerceAtLeast(1),
                name = meta?.displayName()?.let { Text.plain(it) },
                lore = meta?.lore()?.map { Text.plain(it) } ?: emptyList(),
                mmoType = mmo.first,
                mmoId = mmo.second
            )
        } else {
            val template = ExactItemTemplates.withoutWear(stack)
            val data = if (ExactItemTemplates.isCustom(template)) ExactItemTemplates.encode(template) else null
            CraftItem(
                mode = ItemMode.VANILLA,
                material = stack.type.name,
                amount = stack.amount.coerceAtLeast(1),
                uid = meta?.persistentDataContainer?.get(uidKey, PersistentDataType.STRING)
                    ?: data?.let(ExactItemTemplates::newUid),
                name = meta?.displayName()?.let { Text.plain(it) },
                lore = meta?.lore()?.map { Text.plain(it) } ?: emptyList(),
                data = data
            )
        }
    }

    fun applyQuality(stack: ItemStack, quality: CraftQualityPolicy): ItemStack {
        val name = quality.name?.trim()?.takeIf { it.isNotEmpty() } ?: return stack
        return keepIdentity(key(stack), stack.clone().apply {
            editMeta { meta ->
                meta.persistentDataContainer.set(qualityKey, PersistentDataType.STRING, name)
                val lore = meta.lore()?.toMutableList() ?: mutableListOf()
                lore += Text.c("#ffd166* Quality: $name")
                lore += quality.lore.map(Text::c)
                meta.lore(lore)
            }
        })
    }

    /** A changed exact item no longer equals its template, so it carries the uid to stay usable as an ingredient. */
    fun keepIdentity(identity: ItemKey, changed: ItemStack): ItemStack {
        if (identity.isExact) identity.uid?.let { tag(changed, it) }
        return changed
    }

    private fun tag(stack: ItemStack, uid: String) {
        stack.editMeta { it.persistentDataContainer.set(uidKey, PersistentDataType.STRING, uid) }
    }

    private fun risk(item: ItemStack): ItemRisk {
        val enchantCount = item.enchantments.size + (hooks?.advancedEnchantments(item)?.size ?: 0)
        val lore = item.itemMeta?.lore()?.size ?: 0
        return ItemRisk(enchantCount = enchantCount, gemstoneCount = 0, upgradeLevel = if (lore > 0) 1 else 0)
    }

    private fun applyAdvancedEnchantments(stack: ItemStack, item: CraftItem): ItemStack {
        var result = stack
        for (enchant in item.advancedEnchantments) {
            result = hooks?.applyAdvancedEnchant(result, enchant.id, enchant.level) ?: result
        }
        return result
    }

    private fun missingItem(item: CraftItem, amountOverride: Int?): ItemStack {
        val stack = ItemStack(Material.BARRIER, (amountOverride ?: item.amount).coerceAtLeast(1).coerceAtMost(64))
        stack.editMeta {
            it.displayName(Text.c("#ff6961Missing item hook"))
            it.lore(listOf(
                Text.c("#d6f7ffMode: ${item.mode}"),
                Text.c("#d6f7ffType: ${item.mmoType ?: "-"}"),
                Text.c("#d6f7ffId: ${item.mmoId ?: item.material}")
            ))
        }
        return stack
    }
}
