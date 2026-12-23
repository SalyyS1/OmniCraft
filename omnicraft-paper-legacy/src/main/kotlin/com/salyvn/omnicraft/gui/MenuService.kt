package com.salyvn.omnicraft.gui

import com.salyvn.omnicraft.OmniCraftPlugin
import com.salyvn.omnicraft.config.ConfigService
import com.salyvn.omnicraft.core.AutoCraftPlanResult
import com.salyvn.omnicraft.core.AutoCraftPlanner
import com.salyvn.omnicraft.core.CraftBehavior
import com.salyvn.omnicraft.core.CraftIngredient
import com.salyvn.omnicraft.core.CraftItem
import com.salyvn.omnicraft.core.CraftLimits
import com.salyvn.omnicraft.core.CraftRecipe
import com.salyvn.omnicraft.core.CraftRequirements
import com.salyvn.omnicraft.core.CraftTime
import com.salyvn.omnicraft.core.ExtractionMode
import com.salyvn.omnicraft.core.ExtractionPolicy
import com.salyvn.omnicraft.core.ItemMode
import com.salyvn.omnicraft.core.ProgressBar
import com.salyvn.omnicraft.core.RecipeOptions
import com.salyvn.omnicraft.craft.CraftService
import com.salyvn.omnicraft.hook.HookService
import com.salyvn.omnicraft.item.ItemAdapter
import com.salyvn.omnicraft.util.Text
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.ItemStack
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class RecipeFilterMode {
    ALL,
    CRAFTABLE_NOW,
    FAVORITES;

    fun next(): RecipeFilterMode = when (this) {
        ALL -> CRAFTABLE_NOW
        CRAFTABLE_NOW -> FAVORITES
        FAVORITES -> ALL
    }
}

class MenuService(
    private val plugin: OmniCraftPlugin,
    private val config: ConfigService,
    private val craftService: CraftService,
    private val hooks: HookService
) {
    private val favorites = ConcurrentHashMap<UUID, MutableSet<String>>()
    private val filterModes = ConcurrentHashMap<UUID, RecipeFilterMode>()
    private val deleteMode: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

    fun cleanup(playerId: UUID) {
        favorites.remove(playerId)
        filterModes.remove(playerId)
        deleteMode.remove(playerId)
    }

    fun filterMode(playerId: UUID): RecipeFilterMode = filterModes[playerId] ?: RecipeFilterMode.ALL

    fun cycleFilterMode(player: Player): RecipeFilterMode {
        val next = filterMode(player.uniqueId).next()
        filterModes[player.uniqueId] = next
        return next
    }

    companion object {
        val INGREDIENT_SLOTS = listOf(
            10, 11, 12, 13,
            19, 20, 21, 22,
            28, 29, 30, 31,
            37, 38, 39, 40
        )
        const val OUTPUT_SLOT = 25
        const val ACTION_NEW_RECIPE = "new_recipe"
        const val ACTION_SET_OUTPUT = "set_output"
        const val ACTION_SET_INGREDIENT = "set_ingredient"
        val ADMIN_RECIPE_SLOTS = listOf(
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34,
            37, 38, 39, 40, 41, 42, 43
        )
        val BROWSER_ITEM_SLOTS = (10..16) + (19..25) + (28..34) + (37..43)
        val QUEUE_CONTENT_SLOTS = listOf(
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28, 29, 30, 31, 32, 33, 34
        )
    }

    fun openMain(player: Player) {
        if (!player.hasPermission("omnicraft.use")) {
            player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
            return
        }
        val holder = OmniHolder(GuiType.MAIN)
        val inv = Bukkit.createInventory(holder, 54, Text.c(config.message("gui.main-title", "#7cf5ffOmniCraft")))
        holder.attach(inv)
        fill(inv)
        for (category in config.categories) {
            val openLine = config.message("lore.open-category", "#d6f7ff> Click to open.")
            val permLine = config.message("lore.permission", "#8ea3b0- Permission: {permission}")
                .replace("{permission}", category.permission)
            val countLine = config.message("lore.category-recipes", "#8ea3b0- Recipes: {count}")
                .replace("{count}", category.recipes.count { !it.options.hidden }.toString())
            val item = named(
                Material.matchMaterial(category.icon) ?: Material.CRAFTING_TABLE,
                "#7cf5ff${category.title}",
                listOf(openLine, countLine, permLine)
            )
            inv.setItem(category.slot.coerceIn(0, 53), item)
        }
        inv.setItem(49, queueShortcutIcon(player))
        player.openInventory(inv)
    }

    fun openCategory(player: Player, categoryId: String) {
        val category = config.category(categoryId)
        if (category == null) {
            player.sendMessage(Text.c(config.message("errors.category-not-found", "#ff6961Category not found.")))
            return
        }
        if (!player.hasPermission("omnicraft.use") || !config.hasCategoryPermission(player, category)) {
            player.sendMessage(Text.c(config.message("errors.no-category-permission", "#ff6961You cannot open this category.")))
            return
        }

        val holder = OmniHolder(GuiType.CATEGORY, category.id)
        val title = config.message("gui.category-title", "#7cf5ff{category}")
            .replace("{category}", category.title)
        val inv = Bukkit.createInventory(holder, 54, Text.c(title))
        holder.attach(inv)
        fill(inv)
        val recipes = visibleRecipes(player, category.recipes)
        if (recipes.isEmpty()) {
            inv.setItem(22, named(
                Material.BARRIER,
                config.message("gui.no-matching-recipes", "#ff6961No recipes match this filter"),
                listOf(config.message("lore.filter-reset-hint", "#8ea3b0Click the filter button to cycle filters."))
            ))
        } else {
            recipes.forEachIndexed { index, recipe ->
                val slot = 10 + index + (index / 7) * 2
                if (slot < 45) inv.setItem(slot, recipeIcon(player, recipe))
            }
        }
        inv.setItem(45, filterButtonIcon(player))
        inv.setItem(46, named(
            Material.NAME_TAG,
            config.message("gui.search", "#7cf5ffSearch"),
            listOf(config.message("lore.search-hint", "#8ea3b0Use /oc search <keyword> to search all recipes."))
        ))
        inv.setItem(47, queueShortcutIcon(player))
        inv.setItem(49, named(
            Material.ARROW,
            config.message("gui.back", "#d6f7ffBack"),
            listOf(config.message("lore.back-main", "#8ea3b0Return to main menu."))
        ))
        player.openInventory(inv)
    }

    fun openSearch(player: Player, query: String, categoryId: String? = null) {
        if (!player.hasPermission("omnicraft.use")) {
            player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
            return
        }
        if (categoryId != null) {
            val category = config.category(categoryId)
            if (category == null) {
                player.sendMessage(Text.c(config.message("errors.category-not-found", "#ff6961Category not found.")))
                return
            }
            if (!config.hasCategoryPermission(player, category)) {
                player.sendMessage(Text.c(config.message("errors.no-category-permission", "#ff6961You cannot open this category.")))
                return
            }
        }
        val holder = OmniHolder(GuiType.SEARCH, categoryId = categoryId, searchQuery = query)
        val title = config.message("gui.search-title", "#7cf5ffSearch: {query}")
            .replace("{query}", query)
        val inv = Bukkit.createInventory(holder, 54, Text.c(title))
        holder.attach(inv)
        fill(inv)
        val matches = searchMatches(player, query, categoryId)
        if (matches.isEmpty()) {
            inv.setItem(22, named(
                Material.BARRIER,
                config.message("gui.no-search-results", "#ff6961No recipes found"),
                listOf(config.message("lore.search-empty-hint", "#8ea3b0Try another keyword or cycle the filter."))
            ))
        } else {
            matches.forEachIndexed { index, recipe ->
                val slot = 10 + index + (index / 7) * 2
                if (slot < 45) inv.setItem(slot, recipeIcon(player, recipe, showCategory = categoryId == null))
            }
        }
        inv.setItem(45, filterButtonIcon(player))
        inv.setItem(47, queueShortcutIcon(player))
        inv.setItem(49, named(
            Material.ARROW,
            config.message("gui.back", "#d6f7ffBack"),
            listOf(
                if (categoryId != null) config.message("lore.back-category", "#8ea3b0Return to category.")
                else config.message("lore.back-main", "#8ea3b0Return to main menu.")
            )
        ))
        player.openInventory(inv)
    }

    fun search(player: Player, categoryId: String, query: String) {
        openSearch(player, query, categoryId)
    }

    fun openQueue(player: Player) {
        if (!player.hasPermission("omnicraft.use")) {
            player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
            return
        }
        val slotTargets = mutableMapOf<Int, QueueSlotTarget>()
        val activeTimed = craftService.activeJob(player.uniqueId)
        val activeAuto = plugin.craftQueueService.status(player.uniqueId)
        val readyList = craftService.readyJobs(player.uniqueId)
        val items = mutableListOf<Pair<ItemStack, QueueSlotTarget>>()

        if (activeTimed != null) {
            val recipe = config.recipe(activeTimed.recipeKey.categoryId, activeTimed.recipeKey.recipeId)
            val remaining = craftService.remainingSeconds(player.uniqueId)
            val total = activeTimed.durationSeconds.coerceAtLeast(1)
            val elapsed = (total - remaining).coerceIn(0, total)
            val barLength = plugin.config.getInt("queue.progress-bar-length", 10).coerceIn(4, 30)
            val bar = ProgressBar.render(elapsed, total, barLength)
            val percent = ProgressBar.percent(elapsed, total)
            val baseItem = recipe?.let { ItemAdapter.fromCraftItem(it.output) } ?: ItemStack(Material.CLOCK)
            baseItem.amount = activeTimed.requestedAmount.coerceIn(1, baseItem.maxStackSize.coerceAtLeast(1))
            baseItem.editMeta { meta ->
                val title = config.message("queue.active-item-title", "#7cf5ff[ACTIVE] {item} x{amount}")
                    .replace("{item}", recipe?.displayName ?: activeTimed.recipeKey.toString())
                    .replace("{amount}", activeTimed.requestedAmount.toString())
                meta.displayName(Text.c(title))
                val lore = mutableListOf<String>()
                lore += config.message("queue.progress-line", "#d6f7ffProgress: {bar} {percent}%")
                    .replace("{bar}", bar)
                    .replace("{percent}", percent.toString())
                lore += config.message("queue.remaining-line", "#8ea3b0Remaining: {seconds}s / {total}s")
                    .replace("{seconds}", remaining.toString())
                    .replace("{total}", total.toString())
                lore += config.message("queue.cancel-hint", "#ff6961> Right click: cancel craft")
                meta.lore(lore.map(Text::c))
            }
            items += baseItem to QueueSlotTarget.ActiveTimedJob
        }

        if (activeAuto != null) {
            val targetRecipe = config.recipe(activeAuto.target.categoryId, activeAuto.target.recipeId)
            val steps = plugin.craftQueueService.activeSteps(player.uniqueId)
            val icon = targetRecipe?.let { ItemAdapter.fromCraftItem(it.output) } ?: ItemStack(Material.HOPPER)
            icon.editMeta { meta ->
                val title = config.message("queue.autocraft-item-title", "#ffd166[AUTOCRAFT] {item}")
                    .replace("{item}", targetRecipe?.displayName ?: activeAuto.target.toString())
                meta.displayName(Text.c(title))
                val lore = mutableListOf<String>()
                lore += config.message("queue.autocraft-pending", "#d6f7ffPending steps: {count}")
                    .replace("{count}", activeAuto.pendingCrafts.toString())
                steps.take(5).forEachIndexed { idx, step ->
                    lore += "#8ea3b0${idx + 1}. ${step.recipeKey} x${step.crafts}"
                }
                if (steps.size > 5) {
                    lore += "#8ea3b0...and ${steps.size - 5} more step(s)"
                }
                lore += config.message("queue.autocraft-cancel-hint", "#ff6961> Right click: cancel AutoCraft")
                meta.lore(lore.map(Text::c))
            }
            items += icon to QueueSlotTarget.ActiveAutoCraft
        }

        for (ready in readyList) {
            val recipe = config.recipe(ready.recipeKey.categoryId, ready.recipeKey.recipeId)
            val icon = recipe?.let { ItemAdapter.fromCraftItem(it.output) } ?: ItemStack(Material.CHEST)
            icon.amount = ready.amount.coerceIn(1, icon.maxStackSize.coerceAtLeast(1))
            icon.editMeta { meta ->
                val title = config.message("queue.ready-item-title", "#71f79f[READY] {item} x{amount}")
                    .replace("{item}", recipe?.displayName ?: ready.recipeKey.toString())
                    .replace("{amount}", ready.amount.toString())
                meta.displayName(Text.c(title))
                val lore = listOf(
                    config.message("queue.claim-hint", "#71f79f> Left click: claim crafted item"),
                    config.message("queue.dismiss-hint", "#ff6961> Right click: cancel and remove")
                )
                meta.lore(lore.map(Text::c))
            }
            items += icon to QueueSlotTarget.ReadyJob(ready.jobId)
        }

        items.take(QUEUE_CONTENT_SLOTS.size).forEachIndexed { idx, (_, target) ->
            slotTargets[QUEUE_CONTENT_SLOTS[idx]] = target
        }

        val holder = OmniHolder(GuiType.QUEUE, queueSlots = slotTargets)
        val inv = Bukkit.createInventory(
            holder,
            54,
            Text.c(config.message("gui.queue-title", "#7cf5ffCrafting Queue"))
        )
        holder.attach(inv)
        fill(inv)

        if (items.isEmpty()) {
            inv.setItem(22, named(
                Material.CLOCK,
                config.message("queue.empty-title", "#8ea3b0No active crafting jobs"),
                listOf(
                    config.message("queue.empty-line-1", "#d6f7ffTimed recipes and AutoCraft runs appear here."),
                    config.message("queue.empty-line-2", "#8ea3b0Open a category to start crafting.")
                )
            ))
        } else {
            items.take(QUEUE_CONTENT_SLOTS.size).forEachIndexed { idx, (stack, _) ->
                inv.setItem(QUEUE_CONTENT_SLOTS[idx], stack)
            }
        }

        inv.setItem(49, named(
            Material.ARROW,
            config.message("gui.back", "#d6f7ffBack"),
            listOf(config.message("lore.back-main", "#8ea3b0Return to main menu."))
        ))
        player.openInventory(inv)
    }

    fun refreshQueueIfOpen(playerId: UUID) {
        val player = Bukkit.getPlayer(playerId) ?: return
        if (!player.isOnline) return
        player.scheduler.run(plugin, { _ ->
            if (!player.isOnline) return@run
            val holder = InventoryViewCompat.topInventory(player).holder as? OmniHolder ?: return@run
            if (holder.type == GuiType.QUEUE) {
                openQueue(player)
            }
        }, null)
    }

    fun openRecipe(player: Player, recipe: CraftRecipe) {
        val category = config.category(recipe.categoryId)
        if (category == null || !player.hasPermission("omnicraft.use") || !config.hasCategoryPermission(player, category)) {
            player.sendMessage(Text.c(config.message("errors.no-category-permission", "#ff6961You cannot open this category.")))
            return
        }
        val holder = OmniHolder(GuiType.RECIPE, recipe.categoryId, recipe.id)
        val title = config.message("gui.recipe-title", "#7cf5ff{recipe}")
            .replace("{recipe}", recipe.displayName)
        val inv = Bukkit.createInventory(holder, 54, Text.c(title))
        holder.attach(inv)
        fill(inv)

        val check = craftService.check(player, recipe)
        recipe.ingredients.take(INGREDIENT_SLOTS.size).forEachIndexed { index, ingredient ->
            val item = ItemAdapter.fromCraftItem(ingredient.item)
            item.amount = ingredient.requiredAmount.coerceAtLeast(1)
            item.editMeta {
                val lore = it.lore()?.toMutableList() ?: mutableListOf()
                val have = ingredient.requiredAmount - (check.missing[ingredient.id] ?: 0)
                val color = if (have >= ingredient.requiredAmount) "#71f79f" else "#ff6961"
                val line = config.message("gui.requirement-line", "{color}- Required: {current}/{required}")
                    .replace("{color}", color)
                    .replace("{current}", have.toString())
                    .replace("{required}", ingredient.requiredAmount.toString())
                lore += Text.c(line)
                it.lore(lore)
            }
            inv.setItem(INGREDIENT_SLOTS[index], item)
        }

        inv.setItem(OUTPUT_SLOT, productIcon(player, recipe))
        inv.setItem(43, warningIcon(recipe))
        inv.setItem(45, named(Material.CRAFTING_TABLE, config.message("gui.craft-controls", "#7cf5ffCraft From Output"), listOf(
            config.message("lore.craft-click-output", "#d6f7ff> Click the product preview."),
            config.message("lore.output-left-craft", "#d6f7ff> Left click: craft x{amount}").replace("{amount}", recipe.craft.leftAmount.toString()),
            config.message("lore.output-right-craft", "#d6f7ff> Right click: craft x{amount}").replace("{amount}", recipe.craft.rightAmount.toString()),
            config.message("lore.output-shift-craft", "#d6f7ff> Shift left: craft max"),
            config.message("lore.output-shift-right-preview", "#ffd166> Shift right: preview AutoCraft plan")
        )))
        inv.setItem(46, autoCraftPreviewIcon(player, recipe))
        inv.setItem(47, named(Material.HOPPER, config.message("gui.autocraft-button", "#7cf5ffAutoCraft"), listOf(
            config.message("lore.autocraft-left", "#d6f7ff- Left: queue x{amount}").replace("{amount}", recipe.craft.leftAmount.toString()),
            config.message("lore.autocraft-right", "#d6f7ff- Right: queue x{amount}").replace("{amount}", recipe.craft.rightAmount.toString()),
            config.message("lore.autocraft-shift", "#d6f7ff- Shift left: queue up to the server cap"),
            config.message("lore.autocraft-shift-right", "#ffd166- Shift right: preview recursive plan"),
            config.message("lore.autocraft-hint", "#8ea3b0> Uses inventory first, then enabled intermediate recipes.")
        )))
        inv.setItem(48, named(Material.CHEST, config.message("gui.missing-materials", "#7cf5ffMissing Materials"), missingLore(check.missing, recipe)))
        inv.setItem(49, named(Material.ARROW, config.message("gui.back", "#d6f7ffBack"), listOf(config.message("lore.back-category", "#8ea3b0Return to category."))))
        inv.setItem(50, queueShortcutIcon(player))
        player.openInventory(inv)
    }

    fun previewAutoCraftPlan(player: Player, recipe: CraftRecipe, amount: Int = 1) {
        if (!plugin.config.getBoolean("features.auto-craft", false)) {
            player.sendMessage(Text.c(config.message("autocraft.disabled", "#ff6961AutoCraft is disabled.")))
            return
        }
        if (!player.hasPermission("omnicraft.use") || !player.hasPermission("omnicraft.auto-craft")) {
            player.sendMessage(Text.c(config.message("errors.no-permission", "#ff6961No permission.")))
            return
        }
        if (!recipe.options.enabled) {
            player.sendMessage(Text.c(config.message("autocraft.unavailable", "#ff6961AutoCraft plan unavailable: {reason}").replace("{reason}", "target-disabled")))
            return
        }
        val category = config.category(recipe.categoryId)
        if (category == null || !config.hasCategoryPermission(player, category)) {
            player.sendMessage(Text.c(config.message("errors.no-category-permission", "#ff6961You cannot open this category.")))
            return
        }
        val maxTarget = plugin.config.getInt("auto-craft.max-target-crafts", 64).coerceAtLeast(1)
        if (amount !in 1..maxTarget) {
            player.sendMessage(Text.c("#ff6961Amount must be between 1 and $maxTarget."))
            return
        }
        val recipes = config.categories.flatMap { it.recipes }
        val plan = AutoCraftPlanner().plan(recipe, amount, recipes, ItemAdapter.inventoryEntries(player.inventory.storageContents))
        when (plan) {
            is AutoCraftPlanResult.Failure -> {
                player.sendMessage(Text.c(
                    config.message("autocraft.unavailable", "#ff6961AutoCraft plan unavailable: {reason}")
                        .replace("{reason}", formatPlanFailure(plan.reason))
                ))
            }
            is AutoCraftPlanResult.Success -> {
                val header = config.message(
                    "autocraft.plan-header",
                    "#7cf5ffAutoCraft plan for {recipe} x{amount} ({steps} step(s)):"
                )
                    .replace("{recipe}", "${recipe.categoryId}:${recipe.id}")
                    .replace("{amount}", amount.toString())
                    .replace("{steps}", plan.steps.size.toString())
                player.sendMessage(Text.c(header))
                plan.steps.take(24).forEachIndexed { index, step ->
                    val stepLine = config.message("autocraft.plan-step", "#d6f7ff{index}. {recipe} x{amount}")
                        .replace("{index}", (index + 1).toString())
                        .replace("{recipe}", step.recipeKey.toString())
                        .replace("{amount}", step.crafts.toString())
                    player.sendMessage(Text.c(stepLine))
                }
                if (plan.steps.size > 24) {
                    player.sendMessage(Text.c("#8ea3b0...and ${plan.steps.size - 24} more step(s)."))
                }
            }
        }
    }

    fun openSettings(player: Player) {
        val holder = OmniHolder(GuiType.SETTINGS)
        val inv = Bukkit.createInventory(holder, 27, Text.c(config.message("gui.settings-title", "#7cf5ffOmniCraft Settings")))
        holder.attach(inv)
        fill(inv)
        inv.setItem(10, named(Material.CLOCK, "#7cf5ffCraft Time: ${state("craft-time.enabled")}", listOf("#d6f7ffClick to toggle global countdown.")))
        inv.setItem(12, named(Material.SHIELD, "#7cf5ffBlock Creative: ${state("anti-dupe.block-creative")}", listOf("#d6f7ffClick to toggle creative/spectator craft block.")))
        inv.setItem(14, named(Material.ENCHANTED_BOOK, "#7cf5ffStrict AE Hook: ${state("advanced-enchantments.missing-hook-disables-ae-recipes")}", listOf("#d6f7ffClick to fail AE recipes when hook is missing.")))
        inv.setItem(16, named(Material.CHEST, "#7cf5ffRecipes", listOf("#d6f7ffUse /oc browse to edit recipes.")))
        inv.setItem(22, named(Material.ARROW, config.message("gui.back", "#d6f7ffBack"), listOf(config.message("lore.back-main", "#8ea3b0Return to main menu."))))
        player.openInventory(inv)
    }

    fun openBrowse(player: Player) {
        val holder = OmniHolder(GuiType.BROWSE)
        val inv = Bukkit.createInventory(holder, 54, Text.c(config.message("gui.browse-title", "#7cf5ffRecipe Browser")))
        holder.attach(inv)
        fill(inv)
        config.categories.forEachIndexed { index, category ->
            val slot = 10 + index + (index / 7) * 2
            if (slot < 45) inv.setItem(slot, named(Material.CHEST, "#7cf5ff${category.title}", listOf("#d6f7ffClick to browse/edit.")))
        }
        inv.setItem(49, named(Material.ARROW, config.message("gui.back", "#d6f7ffBack"), listOf(config.message("lore.back-main", "#8ea3b0Return to main menu."))))
        inv.setItem(53, named(Material.BARRIER, "#ff6961Delete Mode: ${if (deleteMode.contains(player.uniqueId)) "ON" else "OFF"}", listOf("#8ea3b0Click to toggle recipe delete mode.")))
        player.openInventory(inv)
    }

    fun openAdminCategory(player: Player, categoryId: String) {
        val category = config.category(categoryId) ?: return
        val holder = OmniHolder(GuiType.ADMIN_CATEGORY, category.id)
        val inv = Bukkit.createInventory(holder, 54, Text.c("#7cf5ffEdit ${category.title}"))
        holder.attach(inv)
        fill(inv)
        category.recipes.take(ADMIN_RECIPE_SLOTS.size).forEachIndexed { index, recipe ->
            inv.setItem(ADMIN_RECIPE_SLOTS[index], recipeIcon(player, recipe))
        }
        if (category.recipes.size < ADMIN_RECIPE_SLOTS.size) {
            inv.setItem(ADMIN_RECIPE_SLOTS[category.recipes.size], createRecipeIcon())
        }
        inv.setItem(49, named(Material.ARROW, config.message("gui.back", "#d6f7ffBack"), listOf("#8ea3b0Return to browser.")))
        inv.setItem(53, named(Material.BARRIER, "#ff6961Delete Mode: ${if (deleteMode.contains(player.uniqueId)) "ON" else "OFF"}", listOf("#8ea3b0When ON, click a recipe to delete it.")))
        player.openInventory(inv)
    }

    fun openEditor(player: Player, recipe: CraftRecipe) {
        val holder = OmniHolder(GuiType.EDITOR, recipe.categoryId, recipe.id)
        val title = config.message("gui.editor-title", "#7cf5ffEdit {recipe}")
            .replace("{recipe}", recipe.displayName)
        val inv = Bukkit.createInventory(holder, 54, Text.c(title))
        holder.attach(inv)
        fill(inv)
        recipe.ingredients.take(INGREDIENT_SLOTS.size).forEachIndexed { index, ingredient ->
            val item = ItemAdapter.fromCraftItem(ingredient.item)
            item.amount = ingredient.requiredAmount.coerceAtLeast(1)
            inv.setItem(INGREDIENT_SLOTS[index], item)
        }
        INGREDIENT_SLOTS.drop(recipe.ingredients.size).forEach { slot ->
            inv.setItem(slot, named(Material.LIME_STAINED_GLASS_PANE, config.message("gui.add-ingredient", "#71f79fAdd Ingredient"), listOf(
                config.message("lore.add-ingredient-click", "#d6f7ff> Click to browse items."),
                config.message("lore.add-ingredient-cursor", "#8ea3b0> Or hold an item on cursor and click.")
            )))
        }
        inv.setItem(OUTPUT_SLOT, ItemAdapter.fromCraftItem(recipe.output))
        inv.setItem(24, named(Material.COMPARATOR, config.message("gui.amount-controls", "#ffd166Amount Controls"), listOf(
            "#d6f7ff- Left click: +1",
            "#d6f7ff- Right click: -1",
            "#d6f7ff- Shift left: +16",
            "#d6f7ff- Shift right: remove",
            "#8ea3b0> Cursor item: replace/add"
        )))
        inv.setItem(45, named(if (recipe.options.enabled) Material.LIME_DYE else Material.GRAY_DYE, "#7cf5ffEnabled: ${recipe.options.enabled}", listOf("#d6f7ffClick to toggle.")))
        inv.setItem(46, named(Material.ENCHANTED_BOOK, "#7cf5ffAE Extract: ${recipe.extraction.enchant}", listOf("#d6f7ffClick to cycle KEEP/DESTROY/EXTRACT.")))
        inv.setItem(47, named(Material.CLOCK, "#7cf5ffCraft Time: ${recipe.craftTime.enabled}", listOf("#d6f7ffClick to toggle recipe countdown.")))
        inv.setItem(49, named(Material.ARROW, config.message("gui.back", "#d6f7ffBack"), listOf("#8ea3b0Return to admin category.")))
        inv.setItem(53, named(Material.BARRIER, "#ff6961Delete Recipe", listOf("#8ea3b0Sneak click to delete.")))
        player.openInventory(inv)
    }

    fun cycleCategoryFilter(player: Player, categoryId: String) {
        cycleFilterMode(player)
        openCategory(player, categoryId)
    }

    fun cycleSearchFilter(player: Player, query: String, categoryId: String?) {
        cycleFilterMode(player)
        openSearch(player, query, categoryId)
    }

    fun saveOutputFromCursor(player: Player, recipe: CraftRecipe, stack: ItemStack) {
        val saved = recipe.copy(output = ItemAdapter.fromStack(stack))
        config.saveRecipe(saved)
        openEditor(player, saved)
    }

    fun saveIngredientFromCursor(player: Player, recipe: CraftRecipe, slot: Int, stack: ItemStack) {
        val index = INGREDIENT_SLOTS.indexOf(slot)
        if (index < 0) return
        val ingredients = recipe.ingredients.toMutableList()
        val ingredient = CraftIngredient(
            id = ingredients.getOrNull(index)?.id ?: "ingredient_${index + 1}",
            item = ItemAdapter.fromStack(stack).copy(amount = 1),
            requiredAmount = stack.amount.coerceAtLeast(1)
        )
        if (index < ingredients.size) ingredients[index] = ingredient else ingredients += ingredient
        val saved = recipe.copy(ingredients = ingredients)
        config.saveRecipe(saved)
        openEditor(player, saved)
    }

    fun setIngredientFromItem(player: Player, recipe: CraftRecipe, slot: Int, item: CraftItem) {
        val index = INGREDIENT_SLOTS.indexOf(slot)
        if (index < 0) return
        val ingredients = recipe.ingredients.toMutableList()
        val ingredient = CraftIngredient(
            id = ingredients.getOrNull(index)?.id ?: "ingredient_${index + 1}",
            item = item.copy(amount = 1),
            requiredAmount = ingredients.getOrNull(index)?.requiredAmount ?: item.amount.coerceAtLeast(1)
        )
        if (index < ingredients.size) ingredients[index] = ingredient else ingredients += ingredient
        val saved = recipe.copy(ingredients = ingredients)
        config.saveRecipe(saved)
        openEditor(player, saved)
    }

    fun adjustIngredient(player: Player, recipe: CraftRecipe, slot: Int, delta: Int) {
        val index = INGREDIENT_SLOTS.indexOf(slot)
        val current = recipe.ingredients.getOrNull(index) ?: return
        val ingredients = recipe.ingredients.toMutableList()
        val next = (current.requiredAmount + delta).coerceAtLeast(1)
        ingredients[index] = current.copy(requiredAmount = next)
        val saved = recipe.copy(ingredients = ingredients)
        config.saveRecipe(saved)
        openEditor(player, saved)
    }

    fun removeIngredient(player: Player, recipe: CraftRecipe, slot: Int) {
        val index = INGREDIENT_SLOTS.indexOf(slot)
        if (index < 0 || index >= recipe.ingredients.size) return
        val ingredients = recipe.ingredients.toMutableList()
        ingredients.removeAt(index)
        val saved = recipe.copy(ingredients = ingredients.mapIndexed { i, ingredient -> ingredient.copy(id = "ingredient_${i + 1}") })
        config.saveRecipe(saved)
        openEditor(player, saved)
    }

    fun toggleRecipeEnabled(player: Player, recipe: CraftRecipe) {
        val saved = recipe.copy(options = recipe.options.copy(enabled = !recipe.options.enabled))
        config.saveRecipe(saved)
        openEditor(player, saved)
    }

    fun cycleEnchantExtraction(player: Player, recipe: CraftRecipe) {
        val next = when (recipe.extraction.enchant) {
            ExtractionMode.KEEP -> ExtractionMode.DESTROY
            ExtractionMode.DESTROY -> ExtractionMode.EXTRACT
            ExtractionMode.EXTRACT -> ExtractionMode.KEEP
        }
        val saved = recipe.copy(extraction = recipe.extraction.copy(enchant = next))
        config.saveRecipe(saved)
        openEditor(player, saved)
    }

    fun toggleRecipeCraftTime(player: Player, recipe: CraftRecipe) {
        val saved = recipe.copy(craftTime = recipe.craftTime.copy(enabled = !recipe.craftTime.enabled))
        config.saveRecipe(saved)
        openEditor(player, saved)
    }

    fun deleteRecipe(player: Player, recipe: CraftRecipe) {
        config.deleteRecipe(recipe.categoryId, recipe.id)
        openAdminCategory(player, recipe.categoryId)
    }

    fun toggleDeleteMode(player: Player, categoryId: String?) {
        if (!deleteMode.add(player.uniqueId)) deleteMode.remove(player.uniqueId)
        if (categoryId == null) openBrowse(player) else openAdminCategory(player, categoryId)
    }

    fun isDeleteMode(player: Player): Boolean = deleteMode.contains(player.uniqueId)

    fun createRecipeFromCursor(player: Player, categoryId: String, stack: ItemStack) {
        createRecipeFromItem(player, categoryId, ItemAdapter.fromStack(stack))
    }

    fun createRecipeFromItem(player: Player, categoryId: String, output: CraftItem) {
        val category = config.category(categoryId) ?: return
        val id = uniqueRecipeId(category.id, output)
        val saved = CraftRecipe(
            id = id,
            categoryId = category.id,
            displayName = output.name ?: output.mmoId ?: output.material,
            output = output.copy(amount = output.amount.coerceAtLeast(1)),
            ingredients = emptyList(),
            requirements = CraftRequirements(),
            craft = CraftBehavior(),
            craftTime = CraftTime(),
            extraction = ExtractionPolicy(),
            limits = CraftLimits(),
            options = RecipeOptions(enabled = false)
        )
        config.saveRecipe(saved)
        player.sendMessage(Text.c(
            config.message("success.recipe-created", "#71f79fCreated recipe {id}. Add ingredients, then enable it.")
                .replace("{id}", saved.id)
        ))
        openEditor(player, saved)
    }

    fun openItemModeBrowser(player: Player, categoryId: String, recipeId: String?, action: String, editorSlot: Int = -1) {
        val holder = OmniHolder(GuiType.ITEM_MODE, categoryId, recipeId, action = action, editorSlot = editorSlot)
        val inv = Bukkit.createInventory(holder, 27, Text.c(config.message("gui.item-source-title", "#7cf5ffSelect Item Source")))
        holder.attach(inv)
        fill(inv)
        inv.setItem(11, named(Material.GRASS_BLOCK, "#71f79fVanilla Items", listOf("#d6f7ffBrowse Minecraft materials.")))
        inv.setItem(15, named(Material.DIAMOND_SWORD, "#7cf5ffMMOItems", listOf(
            if (hooks.enabled("MMOItems")) "#d6f7ffBrowse MMOItems types." else "#ff6961MMOItems is not enabled."
        )))
        inv.setItem(22, named(Material.ARROW, config.message("gui.back", "#d6f7ffBack"), listOf("#8ea3b0Return to editor.")))
        player.openInventory(inv)
    }

    fun openVanillaBrowser(player: Player, categoryId: String, recipeId: String?, action: String, editorSlot: Int, page: Int) {
        val materials = vanillaMaterials()
        val holder = OmniHolder(GuiType.VANILLA_BROWSER, categoryId, recipeId, action = action, editorSlot = editorSlot, page = page.coerceAtLeast(0))
        val inv = Bukkit.createInventory(holder, 54, Text.c(config.message("gui.vanilla-browser-title", "#7cf5ffVanilla Items")))
        holder.attach(inv)
        fill(inv)
        pageItems(materials, page).forEachIndexed { index, material ->
            inv.setItem(BROWSER_ITEM_SLOTS[index], named(material, "#d6f7ff${material.name}", listOf("#8ea3b0Click to select.")))
        }
        browserNav(inv, page, materials.size)
        player.openInventory(inv)
    }

    fun openMmoTypeBrowser(player: Player, categoryId: String, recipeId: String?, action: String, editorSlot: Int, page: Int) {
        val types = hooks.mmoTypes()
        val holder = OmniHolder(GuiType.MMO_TYPE_BROWSER, categoryId, recipeId, action = action, editorSlot = editorSlot, page = page.coerceAtLeast(0))
        val inv = Bukkit.createInventory(holder, 54, Text.c(config.message("gui.mmo-type-browser-title", "#7cf5ffMMOItems Types")))
        holder.attach(inv)
        fill(inv)
        if (types.isEmpty()) {
            inv.setItem(22, named(Material.BARRIER, "#ff6961No MMOItems types", listOf("#8ea3b0Install MMOItems or reload its items.")))
        } else {
            pageItems(types, page).forEachIndexed { index, type ->
                inv.setItem(BROWSER_ITEM_SLOTS[index], named(Material.CHEST, "#7cf5ff$type", listOf("#d6f7ffClick to browse items.")))
            }
        }
        browserNav(inv, page, types.size)
        player.openInventory(inv)
    }

    fun openMmoItemBrowser(player: Player, categoryId: String, recipeId: String?, action: String, editorSlot: Int, type: String, page: Int) {
        val ids = hooks.mmoItemIds(type)
        val holder = OmniHolder(GuiType.MMO_ITEM_BROWSER, categoryId, recipeId, action = action, editorSlot = editorSlot, page = page.coerceAtLeast(0), itemType = type)
        val title = config.message("gui.mmo-item-browser-title", "#7cf5ff{type} Items").replace("{type}", type)
        val inv = Bukkit.createInventory(holder, 54, Text.c(title))
        holder.attach(inv)
        fill(inv)
        if (ids.isEmpty()) {
            inv.setItem(22, named(Material.BARRIER, "#ff6961No items in $type", listOf("#8ea3b0Create items in MMOItems first.")))
        } else {
            pageItems(ids, page).forEachIndexed { index, id ->
                val preview = hooks.mmoItem(type, id, 1) ?: named(Material.BOOK, "#d6f7ff$id", listOf("#8ea3b0Click to select."))
                inv.setItem(BROWSER_ITEM_SLOTS[index], preview)
            }
        }
        browserNav(inv, page, ids.size)
        player.openInventory(inv)
    }

    fun applyBrowserSelection(player: Player, holder: OmniHolder, item: CraftItem) {
        when (holder.action) {
            ACTION_NEW_RECIPE -> createRecipeFromItem(player, holder.categoryId ?: return, item)
            ACTION_SET_OUTPUT -> {
                val recipe = config.recipe(holder.categoryId ?: return, holder.recipeId ?: return) ?: return
                val saved = recipe.copy(output = item, displayName = item.name ?: item.mmoId ?: item.material)
                config.saveRecipe(saved)
                openEditor(player, saved)
            }
            ACTION_SET_INGREDIENT -> {
                val recipe = config.recipe(holder.categoryId ?: return, holder.recipeId ?: return) ?: return
                setIngredientFromItem(player, recipe, holder.editorSlot, item)
            }
        }
    }

    fun selectVanilla(player: Player, holder: OmniHolder, slot: Int) {
        val index = BROWSER_ITEM_SLOTS.indexOf(slot)
        if (index < 0) return
        val material = pageItems(vanillaMaterials(), holder.page).getOrNull(index) ?: return
        applyBrowserSelection(player, holder, CraftItem(ItemMode.VANILLA, material.name, 1))
    }

    fun selectMmoType(player: Player, holder: OmniHolder, slot: Int) {
        val index = BROWSER_ITEM_SLOTS.indexOf(slot)
        if (index < 0) return
        val type = pageItems(hooks.mmoTypes(), holder.page).getOrNull(index) ?: return
        openMmoItemBrowser(player, holder.categoryId ?: return, holder.recipeId, holder.action ?: return, holder.editorSlot, type, 0)
    }

    fun selectMmoItem(player: Player, holder: OmniHolder, slot: Int) {
        val type = holder.itemType ?: return
        val index = BROWSER_ITEM_SLOTS.indexOf(slot)
        if (index < 0) return
        val id = pageItems(hooks.mmoItemIds(type), holder.page).getOrNull(index) ?: return
        applyBrowserSelection(player, holder, CraftItem(ItemMode.MMOITEMS, Material.STONE.name, 1, mmoType = type, mmoId = id))
    }

    fun toggleFavorite(player: Player, recipe: CraftRecipe) {
        val key = "${recipe.categoryId}:${recipe.id}"
        val set = favoriteSet(player)
        if (!set.add(key)) set.remove(key)
        config.saveFavorites(player.uniqueId.toString(), set)
        val msg = config.message("success.favorite-updated", "#ffd166Favorite updated: {item}")
            .replace("{item}", recipe.displayName)
        player.sendMessage(Text.c(msg))
    }

    fun visibleRecipeAt(player: Player, recipes: List<CraftRecipe>, index: Int): CraftRecipe? {
        if (index < 0) return null
        return visibleRecipes(player, recipes).getOrNull(index)
    }

    fun searchRecipeAt(player: Player, query: String, categoryId: String?, index: Int): CraftRecipe? {
        if (index < 0) return null
        return searchMatches(player, query, categoryId).getOrNull(index)
    }

    private fun filterButtonIcon(player: Player): ItemStack {
        val mode = filterMode(player.uniqueId)
        val label = when (mode) {
            RecipeFilterMode.ALL -> config.message("gui.filter-all", "ALL")
            RecipeFilterMode.CRAFTABLE_NOW -> config.message("gui.filter-craftable", "CRAFTABLE NOW")
            RecipeFilterMode.FAVORITES -> config.message("gui.filter-favorites", "FAVORITES")
        }
        val material = when (mode) {
            RecipeFilterMode.ALL -> Material.COMPASS
            RecipeFilterMode.CRAFTABLE_NOW -> Material.LIME_DYE
            RecipeFilterMode.FAVORITES -> Material.NETHER_STAR
        }
        val title = config.message("gui.filter-button", "#7cf5ffFilter: {mode}")
            .replace("{mode}", label)
        return named(material, title, listOf(
            config.message("lore.filter-cycle", "#d6f7ff> Click to cycle: ALL -> CRAFTABLE NOW -> FAVORITES"),
            config.message("lore.filter-favorite-tip", "#8ea3b0- Right click any recipe to toggle favorite.")
        ))
    }

    private fun queueShortcutIcon(player: Player): ItemStack {
        val activeCount = (if (craftService.activeJob(player.uniqueId) != null) 1 else 0) +
            (if (plugin.craftQueueService.isActive(player.uniqueId)) 1 else 0)
        val readyCount = craftService.readyJobs(player.uniqueId).size
        val title = config.message("gui.queue-button", "#7cf5ffCrafting Queue ({ready} ready)")
            .replace("{ready}", readyCount.toString())
            .replace("{active}", activeCount.toString())
        return named(Material.CLOCK, title, listOf(
            config.message("lore.queue-active", "#d6f7ff- Active jobs: {active}").replace("{active}", activeCount.toString()),
            config.message("lore.queue-ready", "#71f79f- Ready to claim: {ready}").replace("{ready}", readyCount.toString()),
            config.message("lore.queue-open", "#8ea3b0> Click or run /oc queue to inspect.")
        ))
    }

    private fun autoCraftPreviewIcon(player: Player, recipe: CraftRecipe): ItemStack {
        val title = config.message("gui.autocraft-preview", "#ffd166AutoCraft Plan Preview")
        if (!plugin.config.getBoolean("features.auto-craft", false)) {
            return named(Material.BOOK, title, listOf("#ff6961AutoCraft is disabled."))
        }
        val recipes = config.categories.flatMap { it.recipes }
        val plan = AutoCraftPlanner().plan(recipe, 1, recipes, ItemAdapter.inventoryEntries(player.inventory.storageContents))
        val lore = mutableListOf<String>()
        when (plan) {
            is AutoCraftPlanResult.Success -> {
                lore += config.message("lore.autocraft-plan-ready", "#71f79f[OK] {steps} step(s) for x1:")
                    .replace("{steps}", plan.steps.size.toString())
                plan.steps.take(6).forEachIndexed { idx, step ->
                    lore += "#d6f7ff${idx + 1}. ${step.recipeKey} x${step.crafts}"
                }
                if (plan.steps.size > 6) {
                    lore += "#8ea3b0...and ${plan.steps.size - 6} more step(s)"
                }
            }
            is AutoCraftPlanResult.Failure -> {
                lore += config.message("lore.autocraft-plan-missing", "#ff6961[X] {reason}")
                    .replace("{reason}", formatPlanFailure(plan.reason))
            }
        }
        lore += config.message("lore.autocraft-preview-click", "#8ea3b0> Click to print full plan in chat.")
        return named(Material.WRITABLE_BOOK, title, lore)
    }

    private fun recipeIcon(player: Player, recipe: CraftRecipe, showCategory: Boolean = false): ItemStack {
        val item = ItemAdapter.fromCraftItem(recipe.output)
        val check = craftService.check(player, recipe)
        val isFav = favoriteSet(player).contains("${recipe.categoryId}:${recipe.id}")
        item.editMeta {
            val lore = it.lore()?.toMutableList() ?: mutableListOf()
            if (showCategory) {
                lore += Text.c(
                    config.message("lore.recipe-category", "#8ea3b0- Category: {category}")
                        .replace("{category}", recipe.categoryId)
                )
            }
            if (isFav) {
                lore += Text.c(config.message("lore.favorite-badge", "#ffd166* Favorite"))
            }
            if (check.allowed) {
                lore += Text.c(
                    config.message("lore.craftable-count", "#71f79f[OK] Craftable (x{amount} available)")
                        .replace("{amount}", check.craftableAmount.toString())
                )
            } else {
                val missingCount = check.missing.size
                if (missingCount > 0) {
                    lore += Text.c(
                        config.message("lore.missing-count", "#ff6961[X] Missing {count} ingredient(s)")
                            .replace("{count}", missingCount.toString())
                    )
                    check.missing.entries.take(2).forEach { (id, amount) ->
                        lore += Text.c(
                            config.message("lore.missing-material", "#ff6961[X] {id}: missing {amount}")
                                .replace("{id}", id)
                                .replace("{amount}", amount.toString())
                        )
                    }
                    if (missingCount > 2) {
                        lore += Text.c("#8ea3b0...and ${missingCount - 2} more missing")
                    }
                } else {
                    lore += Text.c(config.message("lore.not-craftable", "#ff6961[X] Missing requirements"))
                }
            }
            if (recipe.craftTime.enabled && recipe.craftTime.seconds > 0) {
                lore += Text.c(
                    config.message("lore.craft-time", "#7cf5ff- Craft time: {seconds}s")
                        .replace("{seconds}", recipe.craftTime.seconds.toString())
                )
            }
            lore += Text.c(config.message("lore.recipe-left-open", "#d6f7ff> Left click: open"))
            lore += Text.c(config.message("lore.recipe-right-favorite", "#ffd166* Right click: favorite"))
            if (plugin.config.getBoolean("features.auto-craft", false)) {
                lore += Text.c(config.message("lore.recipe-shift-right-plan", "#8ea3b0> Shift+Right: preview AutoCraft plan"))
            }
            it.lore(lore)
        }
        return item
    }

    private fun productIcon(player: Player, recipe: CraftRecipe): ItemStack {
        val item = ItemAdapter.fromCraftItem(recipe.output)
        val check = craftService.check(player, recipe)
        item.editMeta {
            val lore = it.lore()?.toMutableList() ?: mutableListOf()
            lore += Text.c(
                if (check.missing.isEmpty()) config.message("requirements.material-ok", "#71f79f[OK] Materials ready")
                else config.message("requirements.material-missing", "#ff6961[X] Missing materials")
            )
            if (check.permissionDenied) lore += Text.c("#ff6961- Permission: denied")
            if (check.levelMissing > 0) lore += Text.c("#ff6961- Level: need ${check.levelMissing} more")
            if (check.moneyMissing > 0.0) lore += Text.c("#ff6961- Money: need ${check.moneyMissing}")
            check.conditionDenied.forEach { condition -> lore += Text.c("#ff6961- Requirement: $condition") }
            recipe.catalyst?.let { lore += Text.c("#ffd166- Catalyst: ${it.amount}x ${it.item.mmoId ?: it.item.material}") }
            recipe.station.material?.let { lore += Text.c("#7cf5ff- Station: $it (r${recipe.station.radius})") }
            if (recipe.craftTime.enabled && recipe.craftTime.seconds > 0) {
                lore += Text.c("#7cf5ff- Craft time: ${recipe.craftTime.seconds}s")
            }
            if (recipe.outcome.criticalChance > 0.0) lore += Text.c("#ffd166- Critical: ${recipe.outcome.criticalChance}% (+${recipe.outcome.criticalBonusCrafts} craft)")
            recipe.outcome.byproduct?.let { lore += Text.c("#d6f7ff- Byproduct: ${recipe.outcome.byproductChance}% ${it.mmoId ?: it.material}") }
            recipe.outcome.quality.name?.takeIf { recipe.outcome.quality.chance > 0.0 }?.let {
                lore += Text.c("#ffd166- Quality: ${recipe.outcome.quality.chance}% $it")
            }
            lore += Text.c(
                config.message("requirements.available-crafts", "#8ea3b0- Available crafts: {amount}")
                    .replace("{amount}", check.craftableAmount.toString())
            )
            lore += Text.c(
                config.message("lore.output-left-craft", "#d6f7ff> Left click: craft x{amount}")
                    .replace("{amount}", recipe.craft.leftAmount.toString())
            )
            lore += Text.c(
                config.message("lore.output-right-craft", "#d6f7ff> Right click: craft x{amount}")
                    .replace("{amount}", recipe.craft.rightAmount.toString())
            )
            lore += Text.c(config.message("lore.output-shift-craft", "#d6f7ff> Shift left: craft max"))
            if (plugin.config.getBoolean("features.auto-craft", false)) {
                lore += Text.c(config.message("lore.output-shift-right-preview", "#ffd166> Shift right: preview AutoCraft plan"))
            }
            it.lore(lore)
        }
        return item
    }

    private fun warningIcon(recipe: CraftRecipe): ItemStack {
        return named(Material.BELL, config.message("gui.risk-warning", "#ffd166[!] Risk Warning"), listOf(
            config.message("risk.enchant", "#d6f7ff- Enchant: {mode}").replace("{mode}", recipe.extraction.enchant.toString()),
            config.message("risk.gemstone", "#d6f7ff- Gemstone: {mode}").replace("{mode}", recipe.extraction.gemstone.toString()),
            config.message("risk.level", "#d6f7ff- Level: {mode}").replace("{mode}", recipe.extraction.level.toString()),
            "#7cf5ff- Station: ${recipe.station.material ?: "none"}",
            "#ffd166- Catalyst: ${recipe.catalyst?.item?.mmoId ?: recipe.catalyst?.item?.material ?: "none"}",
            config.message("risk.priority", "#8ea3b0> Items with fewer risks are consumed first.")
        ))
    }

    private fun missingLore(missing: Map<String, Int>, recipe: CraftRecipe): List<String> {
        if (missing.isEmpty()) return listOf(config.message("lore.all-materials-ready", "#71f79f[OK] All materials ready."))
        return missing.flatMap {
            val lines = mutableListOf(
                config.message("lore.missing-material", "#ff6961[X] {id}: missing {amount}")
                    .replace("{id}", it.key)
                    .replace("{amount}", it.value.toString())
            )
            recipe.options.sourceHints[it.key]?.takeIf { hint -> hint.isNotBlank() }?.let { hint ->
                lines += config.message("lore.source-hint", "#8ea3b0> {hint}").replace("{hint}", hint)
            }
            lines
        }
    }

    private fun visibleRecipes(player: Player, recipes: List<CraftRecipe>): List<CraftRecipe> {
        val favoriteKeys = favoriteSet(player)
        val mode = filterMode(player.uniqueId)
        return recipes
            .filterNot { it.options.hidden }
            .filter { recipe ->
                when (mode) {
                    RecipeFilterMode.ALL -> true
                    RecipeFilterMode.CRAFTABLE_NOW -> craftService.check(player, recipe).allowed
                    RecipeFilterMode.FAVORITES -> favoriteKeys.contains("${recipe.categoryId}:${recipe.id}")
                }
            }
    }

    private fun searchMatches(player: Player, query: String, categoryId: String?): List<CraftRecipe> {
        val normalized = query.trim()
        val sourceCategories = if (categoryId != null) {
            listOfNotNull(config.category(categoryId)).filter { config.hasCategoryPermission(player, it) }
        } else {
            config.categories.filter { config.hasCategoryPermission(player, it) }
        }
        val titleById = sourceCategories.associate { it.id to it.title }
        val pool = sourceCategories.flatMap { it.recipes }
        return visibleRecipes(player, pool).filter { recipe ->
            val categoryTitle = titleById[recipe.categoryId].orEmpty()
            recipe.displayName.contains(normalized, true) ||
                recipe.id.contains(normalized, true) ||
                recipe.categoryId.contains(normalized, true) ||
                categoryTitle.contains(normalized, true) ||
                recipe.output.material.contains(normalized, true) ||
                recipe.output.name?.contains(normalized, true) == true ||
                recipe.output.mmoType?.contains(normalized, true) == true ||
                recipe.output.mmoId?.contains(normalized, true) == true ||
                recipe.ingredients.any { ingredient ->
                    ingredient.id.contains(normalized, true) ||
                        ingredient.item.material.contains(normalized, true) ||
                        ingredient.item.name?.contains(normalized, true) == true ||
                        ingredient.item.mmoType?.contains(normalized, true) == true ||
                        ingredient.item.mmoId?.contains(normalized, true) == true
                }
        }
    }

    private fun formatPlanFailure(reason: String): String {
        if (!reason.startsWith("missing-source:")) return reason
        val raw = reason.removePrefix("missing-source:")
        val uidMatch = Regex("""uid=([^,)]+)""").find(raw)?.groupValues?.get(1)?.takeIf { it != "null" }
        val mmoMatch = Regex("""mmoId=([^,)]+)""").find(raw)?.groupValues?.get(1)?.takeIf { it != "null" }
        val matMatch = Regex("""material=([^,)]+)""").find(raw)?.groupValues?.get(1)
        val itemLabel = mmoMatch ?: uidMatch ?: matMatch ?: raw
        return "missing raw material $itemLabel"
    }

    private fun favoriteSet(player: Player): MutableSet<String> {
        return favorites.getOrPut(player.uniqueId) { config.loadFavorites(player.uniqueId.toString()) }
    }

    private fun state(path: String): String = if (config.pluginConfigBoolean(path)) "ON" else "OFF"

    private fun createRecipeIcon(): ItemStack {
        return named(Material.LIME_STAINED_GLASS_PANE, config.message("gui.create-recipe", "#71f79f+ Create Recipe"), listOf(
            config.message("lore.create-recipe-click", "#d6f7ff> Click to browse an output item."),
            config.message("lore.create-recipe-cursor", "#8ea3b0> Or hold an item and click this slot.")
        ))
    }

    private fun uniqueRecipeId(categoryId: String, item: CraftItem): String {
        val base = (item.mmoId ?: item.name ?: item.material)
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9_]+"), "_")
            .trim('_')
            .ifBlank { "recipe" }
        var candidate = base
        var index = 2
        while (config.recipe(categoryId, candidate) != null) {
            candidate = "${base}_$index"
            index++
        }
        return candidate
    }

    private fun vanillaMaterials(): List<Material> {
        return Material.entries.filter { it.isItem && !it.isAir }.sortedBy { it.name }
    }

    private fun <T> pageItems(values: List<T>, page: Int): List<T> {
        val from = (page.coerceAtLeast(0) * BROWSER_ITEM_SLOTS.size).coerceAtMost(values.size)
        val to = (from + BROWSER_ITEM_SLOTS.size).coerceAtMost(values.size)
        return values.subList(from, to)
    }

    private fun browserNav(inv: Inventory, page: Int, total: Int) {
        inv.setItem(45, named(Material.ARROW, config.message("gui.previous", "#d6f7ffPrevious"), listOf("#8ea3b0Page ${page + 1}")))
        inv.setItem(49, named(Material.BARRIER, config.message("gui.back", "#ff6961Back"), listOf("#8ea3b0Return to source selection.")))
        inv.setItem(53, named(Material.ARROW, config.message("gui.next", "#d6f7ffNext"), listOf("#8ea3b0$total entries")))
    }

    private fun fill(inv: Inventory) {
        val pane = named(Material.GRAY_STAINED_GLASS_PANE, " ", emptyList())
        for (i in 0 until inv.size) inv.setItem(i, pane)
    }

    private fun named(material: Material, name: String, lore: List<String>): ItemStack {
        val item = ItemStack(material)
        item.editMeta {
            it.displayName(Text.c(name))
            it.lore(lore.map { line -> Text.c(line) })
        }
        return item
    }
}
