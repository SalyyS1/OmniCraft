package com.salyvn.omnicraft.hook

import org.bukkit.Bukkit
import org.bukkit.command.CommandSender
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack
import org.bukkit.plugin.java.JavaPlugin

class HookService(private val plugin: JavaPlugin) {
    fun mmoItem(type: String?, id: String?, amount: Int): ItemStack? {
        if (!enabled("MMOItems") || type.isNullOrBlank() || id.isNullOrBlank()) return null
        return runCatching {
            val clazz = Class.forName("net.Indyuce.mmoitems.MMOItems")
            val pluginInstance = clazz.getField("plugin").get(null)
            val item = pluginInstance.javaClass.getMethod("getItem", String::class.java, String::class.java)
                .invoke(pluginInstance, type, id) as? ItemStack
            item?.also { it.amount = amount.coerceAtLeast(1) }
        }.getOrNull()
    }

    fun mmoKey(stack: ItemStack): Pair<String, String>? {
        if (!enabled("MMOItems")) return null
        return runCatching {
            val clazz = Class.forName("net.Indyuce.mmoitems.MMOItems")
            val type = clazz.getMethod("getTypeName", ItemStack::class.java).invoke(null, stack) as? String
            val id = clazz.getMethod("getID", ItemStack::class.java).invoke(null, stack) as? String
            if (type.isNullOrBlank() || id.isNullOrBlank()) null else type.uppercase() to id.uppercase()
        }.getOrNull()
    }

    fun mmoTypes(): List<String> {
        if (!enabled("MMOItems")) return emptyList()
        return runCatching {
            val pluginInstance = mmoPlugin() ?: return@runCatching emptyList()
            val types = pluginInstance.javaClass.getMethod("getTypes").invoke(pluginInstance)
            val names = types.javaClass.getMethod("getAllTypeNames").invoke(types) as? Iterable<*>
            names?.mapNotNull { it?.toString() }
                ?.filter { mmoItemIds(it).isNotEmpty() }
                ?.sorted()
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun mmoItemIds(type: String): List<String> {
        if (!enabled("MMOItems")) return emptyList()
        return runCatching {
            val pluginInstance = mmoPlugin() ?: return@runCatching emptyList()
            val types = pluginInstance.javaClass.getMethod("getTypes").invoke(pluginInstance)
            val typeObject = types.javaClass.getMethod("get", String::class.java).invoke(types, type) ?: return@runCatching emptyList()
            val templates = pluginInstance.javaClass.getMethod("getTemplates").invoke(pluginInstance)
            val names = templates.javaClass.methods.firstOrNull { it.name == "getTemplateNames" && it.parameterTypes.size == 1 }
                ?.invoke(templates, typeObject) as? Iterable<*>
            names?.mapNotNull { it?.toString() }?.sorted() ?: emptyList()
        }.getOrDefault(emptyList())
    }

    fun applyAdvancedEnchant(stack: ItemStack, enchantId: String, level: Int): ItemStack {
        if (!enabled("AdvancedEnchantments")) return stack
        return runCatching {
            val clazz = Class.forName("net.advancedplugins.ae.api.AEAPI")
            clazz.getMethod("applyEnchant", String::class.java, Int::class.javaPrimitiveType, ItemStack::class.java)
                .invoke(null, enchantId, level, stack) as? ItemStack ?: stack
        }.getOrDefault(stack)
    }

    fun advancedEnchantments(stack: ItemStack): Map<String, Int> {
        if (!enabled("AdvancedEnchantments")) return emptyMap()
        return runCatching {
            val clazz = Class.forName("net.advancedplugins.ae.api.AEAPI")
            val methods = listOf("getEnchantments", "getEnchantmentsOnItem", "getEnchantmentsFromItem")
            for (methodName in methods) {
                val method = clazz.methods.firstOrNull { it.name == methodName && it.parameterTypes.contentEquals(arrayOf(ItemStack::class.java)) }
                val result = method?.invoke(null, stack) ?: continue
                val parsed = parseEnchantResult(result)
                if (parsed.isNotEmpty()) return@runCatching parsed
            }
            emptyMap()
        }.getOrDefault(emptyMap())
    }

    fun giveAdvancedEnchantBook(player: Player, enchantId: String, level: Int, successRate: Double, destroyRate: Double): Boolean {
        if (!enabled("AdvancedEnchantments")) return false
        val safeEnchant = enchantId.trim().replace(Regex("[^a-zA-Z0-9_-]"), "")
        val safePlayer = player.name.replace(Regex("[^a-zA-Z0-9_.]"), "")
        if (safeEnchant.isEmpty() || safePlayer.isEmpty()) return false
        val command = "ae givebook $safePlayer $safeEnchant ${level.coerceAtLeast(1)} 1 ${successRate.coerceIn(0.0, 100.0)} ${destroyRate.coerceIn(0.0, 100.0)}"
        return runCatching {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender() as CommandSender, command)
        }.getOrDefault(false)
    }

    fun balance(player: Player): Double {
        val economy = economyProvider() ?: return 0.0
        return runCatching { economy.javaClass.getMethod("getBalance", org.bukkit.OfflinePlayer::class.java).invoke(economy, player) as Double }
            .getOrDefault(0.0)
    }

    fun withdraw(player: Player, amount: Double): Boolean = withdrawResult(player, amount)

    fun withdrawResult(player: Player, amount: Double): Boolean {
        if (amount <= 0.0) return true
        val economy = economyProvider() ?: return false
        return runCatching {
            val response = economy.javaClass.getMethod("withdrawPlayer", org.bukkit.OfflinePlayer::class.java, Double::class.javaPrimitiveType)
                .invoke(economy, player, amount)
            response.javaClass.getMethod("transactionSuccess").invoke(response) as Boolean
        }.getOrDefault(false)
    }

    fun deposit(player: Player, amount: Double): Boolean {
        if (amount <= 0.0) return true
        val economy = economyProvider() ?: return false
        return runCatching {
            val response = economy.javaClass.getMethod("depositPlayer", org.bukkit.OfflinePlayer::class.java, Double::class.javaPrimitiveType)
                .invoke(economy, player, amount)
            response.javaClass.getMethod("transactionSuccess").invoke(response) as Boolean
        }.getOrDefault(false)
    }

    fun deniedConditions(player: Player, conditions: List<String>): List<String> {
        if (conditions.isEmpty()) return emptyList()
        return conditions.filterNot { evaluateCondition(player, it) }
    }

    fun resolvePlaceholders(player: Player, value: String): String {
        if (!enabled("PlaceholderAPI")) return value
        return runCatching {
            Class.forName("me.clip.placeholderapi.PlaceholderAPI")
                .getMethod("setPlaceholders", Player::class.java, String::class.java)
                .invoke(null, player, value) as String
        }.getOrDefault(value)
    }

    fun enabled(name: String): Boolean {
        return Bukkit.getPluginManager().isPluginEnabled(name)
    }

    fun auraSkillsLevel(player: Player, skillId: String): Int? {
        if (!enabled("AuraSkills")) return null
        return runCatching {
            val apiClass = Class.forName("dev.aurelium.auraskills.api.AuraSkillsApi")
            val api = apiClass.getMethod("get").invoke(null)
            val user = api.javaClass.methods.first { it.name == "getUser" && it.parameterCount == 1 }.invoke(api, player.uniqueId)
            val skill = auraSkill(skillId) ?: return@runCatching null
            (user.javaClass.methods.first { it.name == "getSkillLevel" && it.parameterCount == 1 }.invoke(user, skill) as Number).toInt()
        }.getOrNull()
    }

    fun addAuraSkillsXp(player: Player, skillId: String, amount: Double): Boolean {
        if (amount <= 0.0 || !amount.isFinite() || !enabled("AuraSkills")) return false
        return runCatching {
            val apiClass = Class.forName("dev.aurelium.auraskills.api.AuraSkillsApi")
            val api = apiClass.getMethod("get").invoke(null)
            val user = api.javaClass.methods.first { it.name == "getUser" && it.parameterCount == 1 }.invoke(api, player.uniqueId)
            val skill = auraSkill(skillId) ?: return@runCatching false
            user.javaClass.methods.first { it.name == "addSkillXp" && it.parameterCount == 2 }.invoke(user, skill, amount)
            true
        }.getOrDefault(false)
    }

    private fun mmoPlugin(): Any? {
        val clazz = Class.forName("net.Indyuce.mmoitems.MMOItems")
        return clazz.getField("plugin").get(null)
    }

    private fun auraSkill(skillId: String): Any? {
        val requested = skillId.trim().uppercase()
        return Class.forName("dev.aurelium.auraskills.api.skill.Skills").enumConstants
            ?.filterIsInstance<Enum<*>>()
            ?.firstOrNull { it.name == requested }
    }

    private fun parseEnchantResult(result: Any): Map<String, Int> {
        if (result is Map<*, *>) {
            return result.mapNotNull { (key, value) ->
                val id = key?.toString() ?: return@mapNotNull null
                val level = when (value) {
                    is Number -> value.toInt()
                    else -> value?.toString()?.toIntOrNull() ?: 1
                }
                id to level
            }.toMap()
        }
        if (result is Iterable<*>) {
            return result.mapNotNull { value ->
                val text = value?.toString() ?: return@mapNotNull null
                val parts = text.split(":", " ", limit = 2)
                val id = parts.firstOrNull()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                id to (parts.getOrNull(1)?.toIntOrNull() ?: 1)
            }.toMap()
        }
        return emptyMap()
    }

    private fun economyProvider(): Any? {
        if (!enabled("Vault")) return null
        return runCatching {
            val economyClass = Class.forName("net.milkbowl.vault.economy.Economy")
            plugin.server.servicesManager.getRegistration(economyClass)?.provider
        }.getOrNull()
    }

    private fun evaluateCondition(player: Player, raw: String): Boolean {
        val parsed = resolvePlaceholders(player, raw)
        val trimmed = parsed.trim()
        if (trimmed.equals("true", true) || trimmed.equals("yes", true) || trimmed == "1") return true
        if (trimmed.equals("false", true) || trimmed.equals("no", true) || trimmed == "0") return false
        val match = Regex("""^(.+?)\s*(>=|<=|==|>|<|!=)\s*(.+)$""").matchEntire(trimmed) ?: return false
        val left = match.groupValues[1].trim()
        val op = match.groupValues[2]
        val right = match.groupValues[3].trim()
        val leftNumber = left.toDoubleOrNull()
        val rightNumber = right.toDoubleOrNull()
        if (leftNumber != null && rightNumber != null) {
            return when (op) {
                ">=" -> leftNumber >= rightNumber
                "<=" -> leftNumber <= rightNumber
                ">" -> leftNumber > rightNumber
                "<" -> leftNumber < rightNumber
                "==" -> leftNumber == rightNumber
                "!=" -> leftNumber != rightNumber
                else -> false
            }
        }
        return when (op) {
            "==" -> left.equals(right, true)
            "!=" -> !left.equals(right, true)
            else -> false
        }
    }
}
