package com.salyvn.omnicraft.item

import com.salyvn.omnicraft.core.CraftItem
import org.bukkit.Material
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import java.security.MessageDigest
import java.util.Base64

/**
 * Custom items saved in recipes, used to recognise the same items in player inventories.
 * Filled while recipes load and only read once it is published through [ItemAdapter.templates].
 */
class ExactItemTemplates {
    private class Template(val uid: String, val item: ItemStack)

    private val byMaterial = mutableMapOf<Material, MutableList<Template>>()

    /**
     * Returns the uid the item is known by. Saved bytes differ between server versions, so an item saved
     * again after an upgrade gets the uid of the equal item registered first instead of a second identity.
     */
    fun register(uid: String, item: ItemStack): String {
        uidOf(item)?.let { return it }
        byMaterial.getOrPut(item.type) { mutableListOf() } += Template(uid, withoutWear(item))
        return uid
    }

    fun covers(material: Material): Boolean = material in byMaterial

    fun uidOf(stack: ItemStack): String? {
        val candidates = byMaterial[stack.type] ?: return null
        if (!stack.hasItemMeta()) return null
        val item = withoutWear(stack)
        return candidates.firstOrNull { it.item.isSimilar(item) }?.uid
    }

    companion object {
        /** Durability loss is not identity, except on unbreakable items where packs use it to pick a model. */
        fun withoutWear(stack: ItemStack): ItemStack {
            val meta = stack.itemMeta
            if (meta !is Damageable || !meta.hasDamage() || meta.isUnbreakable) return stack
            meta.damage = 0
            return stack.clone().apply { itemMeta = meta }
        }

        fun isCustom(stack: ItemStack): Boolean = stack.itemMeta != ItemStack(stack.type).itemMeta

        fun encode(stack: ItemStack): String =
            Base64.getEncoder().encodeToString(stack.clone().apply { amount = 1 }.serializeAsBytes())

        /** Null when the data is damaged or was written by a newer server version. */
        fun decode(data: String): ItemStack? = runCatching {
            ItemStack.deserializeBytes(Base64.getDecoder().decode(data))
        }.getOrNull()?.takeUnless { it.type.isAir }

        fun newUid(data: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(data.toByteArray())
            return CraftItem.EXACT_UID_PREFIX + digest.take(8).joinToString("") { "%02x".format(it) }
        }
    }
}
