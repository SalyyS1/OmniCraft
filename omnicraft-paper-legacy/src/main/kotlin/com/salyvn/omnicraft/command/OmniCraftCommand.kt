package com.salyvn.omnicraft.command

import com.salyvn.omnicraft.OmniCraftPlugin
import com.salyvn.omnicraft.config.ConfigService
import com.salyvn.omnicraft.config.RecipeArchiveService
import com.salyvn.omnicraft.craft.CraftService
import com.salyvn.omnicraft.gui.MenuService
import com.salyvn.omnicraft.hook.UpdateCheckerService
import com.salyvn.omnicraft.util.Text
import org.bukkit.command.Command
import org.bukkit.command.CommandExecutor
import org.bukkit.command.CommandSender
import org.bukkit.command.TabCompleter
import org.bukkit.entity.Player

class OmniCraftCommand(
    private val plugin: OmniCraftPlugin,
    private val config: ConfigService,
    private val menus: MenuService,
    private val craft: CraftService
) : CommandExecutor, TabCompleter {
    private val archive = RecipeArchiveService(plugin)

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        val player = sender as? Player
        if (args.isEmpty()) {
            if (player == null) return true
            if (!player.hasPermission("omnicraft.use")) {
                player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                return true
            }
            menus.openMain(player)
            return true
        }

        when (args[0].lowercase()) {
            "open" -> {
                if (player == null) return true
                val category = args.getOrNull(1)
                if (category == null) {
                    player.sendMessage(Text.c(config.message("usage.open", "#ff6961Usage: /$label open <category>")))
                    return true
                }
                menus.openCategory(player, category)
            }
            "queue" -> {
                if (player == null) return true
                if (!player.hasPermission("omnicraft.use")) {
                    player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                menus.openQueue(player)
            }
            "version" -> {
                if (player != null && !player.hasPermission("omnicraft.use") && !player.hasPermission("omnicraft.admin")) {
                    sender.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                sendVersionInfo(sender)
            }
            "settings" -> {
                if (player == null) return true
                if (!player.hasPermission("omnicraft.settings")) {
                    player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                menus.openSettings(player)
            }
            "browse" -> {
                if (player == null) return true
                if (!player.hasPermission("omnicraft.admin")) {
                    player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                menus.openBrowse(player)
            }
            "search" -> {
                if (player == null) return true
                if (!player.hasPermission("omnicraft.use")) {
                    player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                if (args.size < 2) {
                    player.sendMessage(Text.c(config.message("usage.search", "#ff6961Usage: /$label search <keyword>")))
                    return true
                }
                val maybeCategory = config.category(args[1])
                if (maybeCategory != null && args.size >= 3) {
                    val query = args.drop(2).joinToString(" ").trim()
                    if (query.isBlank()) {
                        player.sendMessage(Text.c(config.message("usage.search", "#ff6961Usage: /$label search <keyword>")))
                        return true
                    }
                    menus.openSearch(player, query, maybeCategory.id)
                } else {
                    val query = args.drop(1).joinToString(" ").trim()
                    if (query.isBlank()) {
                        player.sendMessage(Text.c(config.message("usage.search", "#ff6961Usage: /$label search <keyword>")))
                        return true
                    }
                    menus.openSearch(player, query, null)
                }
            }
            "autocraft" -> {
                if (player == null) return true
                val recipe = config.recipe(args.getOrNull(1) ?: "")
                val amount = args.getOrNull(2)?.toIntOrNull() ?: 1
                if (recipe == null) {
                    player.sendMessage(Text.c("#ff6961Usage: /$label autocraft <recipe> [amount]"))
                    return true
                }
                val failure = plugin.craftQueueService.start(player, recipe, amount)
                if (failure != null) player.sendMessage(Text.c("#ff6961AutoCraft unavailable: $failure"))
            }
            "autocraft-plan" -> {
                if (player == null) return true
                val recipe = config.recipe(args.getOrNull(1) ?: "")
                val amount = args.getOrNull(2)?.toIntOrNull() ?: 1
                if (recipe == null) {
                    player.sendMessage(Text.c("#ff6961Usage: /$label autocraft-plan <recipe> [amount]"))
                    return true
                }
                menus.previewAutoCraftPlan(player, recipe, amount)
            }
            "autocraft-cancel" -> {
                if (player == null) return true
                if (!player.hasPermission("omnicraft.auto-craft")) {
                    player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                plugin.craftQueueService.cancel(player.uniqueId)
            }
            "autocraft-status" -> {
                if (player == null) return true
                if (!player.hasPermission("omnicraft.auto-craft")) {
                    player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                val status = plugin.craftQueueService.status(player.uniqueId)
                if (status == null) player.sendMessage(Text.c("#8ea3b0No active AutoCraft queue."))
                else player.sendMessage(Text.c("#7cf5ffAutoCraft ${status.target}: ${status.pendingCrafts} node craft(s) pending${if (status.committing) " (committing)" else ""}."))
            }
            "autocraft-resume" -> {
                if (player == null) return true
                val failure = plugin.craftQueueService.resume(player)
                if (failure == null) player.sendMessage(Text.c("#71f79fAutoCraft queue resumed."))
                else player.sendMessage(Text.c("#ff6961AutoCraft unavailable: $failure"))
            }
            "reload" -> {
                if (!sender.hasPermission("omnicraft.reload")) {
                    sender.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                plugin.reloadAll()
                sender.sendMessage(Text.c(config.message("success.reload", "#71f79fOmniCraft reloaded.")))
            }
            "debug" -> {
                if (player == null) return true
                if (!player.hasPermission("omnicraft.debug")) {
                    player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                val recipe = config.recipe(args.getOrNull(2) ?: args.getOrNull(1) ?: "")
                if (recipe == null) {
                    player.sendMessage(Text.c("#ff6961Recipe not found."))
                    return true
                }
                val check = craft.check(player, recipe)
                player.sendMessage(Text.c("#7cf5ffRecipe ${recipe.categoryId}:${recipe.id} craftable=${check.craftableAmount} missing=${check.missing}"))
            }
            "validate" -> {
                if (!sender.hasPermission("omnicraft.validate")) {
                    sender.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                val issues = config.validate()
                if (issues.isEmpty()) {
                    sender.sendMessage(Text.c(config.message("success.validate-clean", "#71f79fOmniCraft config looks clean.")))
                } else {
                    sender.sendMessage(Text.c("#ff6961OmniCraft found ${issues.size} config issue(s):"))
                    issues.take(10).forEach { sender.sendMessage(Text.c("#ffd166- $it")) }
                }
            }
            "export" -> {
                if (!sender.hasPermission("omnicraft.admin")) {
                    sender.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                val category = args.getOrNull(1)
                if (category == null || config.category(category) == null) {
                    sender.sendMessage(Text.c("#ff6961Usage: /$label export <category>"))
                    return true
                }
                val file = runCatching { archive.exportCategory(category) }.getOrElse {
                    sender.sendMessage(Text.c("#ff6961Export failed: invalid category path."))
                    return true
                }
                sender.sendMessage(Text.c("#71f79fExported $category to ${file.name}."))
            }
            "import" -> {
                if (!sender.hasPermission("omnicraft.admin")) {
                    sender.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
                    return true
                }
                val category = args.getOrNull(1)
                val fileName = args.getOrNull(2)
                if (category == null || fileName == null || config.category(category) == null) {
                    sender.sendMessage(Text.c("#ff6961Usage: /$label import <category> <file.zip>"))
                    return true
                }
                val file = archive.resolveExport(fileName)
                if (file == null) {
                    sender.sendMessage(Text.c("#ff6961Archive not found in exports folder."))
                    return true
                }
                val importError = runCatching { archive.importCategory(category, file) }.exceptionOrNull()
                if (importError != null) {
                    sender.sendMessage(Text.c("#ff6961Import failed: archive path or contents are invalid."))
                    return true
                }
                plugin.reloadAll()
                sender.sendMessage(Text.c("#71f79fImported $category from ${file.name}."))
            }
            else -> if (player != null) menus.openMain(player)
        }
        return true
    }

    override fun onTabComplete(sender: CommandSender, command: Command, alias: String, args: Array<out String>): List<String> {
        return when (args.size) {
            1 -> listOf(
                "open", "queue", "search", "version", "settings", "browse",
                "autocraft", "autocraft-plan", "autocraft-cancel", "autocraft-status", "autocraft-resume",
                "reload", "debug", "validate", "export", "import"
            ).filter { it.startsWith(args[0], true) }
            2 -> if (args[0].equals("autocraft", true) || args[0].equals("autocraft-plan", true)) {
                config.categories.flatMap { category -> category.recipes.map { "${category.id}:${it.id}" } }.filter { it.startsWith(args[1], true) }
            } else if (args[0].equals("open", true) || args[0].equals("export", true) || args[0].equals("import", true)) {
                config.categories.map { it.id }.filter { it.startsWith(args[1], true) }
            } else if (args[0].equals("search", true)) {
                (config.categories.map { it.id } + config.categories.flatMap { it.recipes.map { r -> r.id } })
                    .distinct()
                    .filter { it.startsWith(args[1], true) }
            } else emptyList()
            else -> emptyList()
        }
    }

    private fun sendVersionInfo(sender: CommandSender) {
        val snap = plugin.updateChecker.snapshot()
        val header = config.message("update.version-header", "#7cf5ffOmniCraft v{version} ({platform})")
            .replace("{version}", snap.currentVersion)
            .replace("{platform}", plugin.platformLine)
        sender.sendMessage(Text.c(header))
        val statusLine = when (snap.status) {
            UpdateCheckerService.CheckStatus.UP_TO_DATE -> config.message(
                "update.version-latest",
                "#71f79fStatus: Up to date (latest: {latest} via {source})"
            )
                .replace("{latest}", snap.latestVersion ?: snap.currentVersion)
                .replace("{source}", snap.source)
            UpdateCheckerService.CheckStatus.UPDATE_AVAILABLE -> config.message(
                "update.version-outdated",
                "#ffd166Status: Update available -> {latest} (installed: {current})"
            )
                .replace("{latest}", snap.latestVersion ?: "unknown")
                .replace("{current}", snap.currentVersion)
            UpdateCheckerService.CheckStatus.DISABLED -> config.message(
                "update.version-pending",
                "#8ea3b0Update check: {status}"
            ).replace("{status}", "disabled")
            UpdateCheckerService.CheckStatus.PENDING -> config.message(
                "update.version-pending",
                "#8ea3b0Update check: {status}"
            ).replace("{status}", "in progress")
            UpdateCheckerService.CheckStatus.FAILED -> config.message(
                "update.version-pending",
                "#8ea3b0Update check: {status}"
            ).replace("{status}", "unavailable")
        }
        sender.sendMessage(Text.c(statusLine))
        val urlLine = config.message("update.version-url", "#d6f7ffModrinth: {url}")
            .replace("{url}", plugin.updateChecker.modrinthUrl())
        sender.sendMessage(Text.c(urlLine))
    }
}
