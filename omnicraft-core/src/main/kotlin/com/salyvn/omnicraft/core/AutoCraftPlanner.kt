package com.salyvn.omnicraft.core

import kotlin.math.ceil

data class AutoCraftPolicy(
    val maxDepth: Int = 8,
    val maxNodes: Int = 64,
    val maxCraftsPerNode: Int = 512
)

data class AutoCraftStep(val recipeKey: RecipeKey, val crafts: Int)

sealed interface AutoCraftPlanResult {
    data class Success(val steps: List<AutoCraftStep>) : AutoCraftPlanResult {
        val orderedRecipes: List<RecipeKey> get() = steps.map { it.recipeKey }
    }
    data class Failure(val reason: String) : AutoCraftPlanResult
}

/**
 * Creates a deterministic, inventory-first recipe plan. The returned steps are
 * prerequisites followed by the target; the caller must revalidate every step
 * against live Bukkit state before it commits a transaction.
 *
 * [producedUid] is the uid a player's inventory reports for a crafted output. It can differ from the saved
 * one: an output saved without a uid may produce an item another recipe asks for as an exact item.
 */
class AutoCraftPlanner(
    private val matcher: CraftMatcher = CraftMatcher(),
    private val producedUid: (CraftItem) -> String? = { it.uid }
) {
    private class Source(val recipe: CraftRecipe, val produces: ItemKey)

    fun plan(
        target: CraftRecipe,
        targetCrafts: Int,
        recipes: List<CraftRecipe>,
        inventory: List<InventoryEntry>,
        policy: AutoCraftPolicy = AutoCraftPolicy()
    ): AutoCraftPlanResult {
        if (targetCrafts !in 1..policy.maxCraftsPerNode) return AutoCraftPlanResult.Failure("target-limit")
        val targetKey = runCatching { RecipeKey.of(target) }.getOrNull()
            ?: return AutoCraftPlanResult.Failure("invalid-target-key")
        validationFailure(target, targetKey)?.let { return AutoCraftPlanResult.Failure(it) }
        val enabled = recipes.filter { it.options.enabled && it.options.sourceHints["auto-craft.enabled"]?.equals("true", true) == true }
        val sources = enabled.map { Source(it, matcher.keyOf(it.output).copy(uid = producedUid(it.output))) }
        val stock = inventory.groupBy { it.key }.mapValuesTo(mutableMapOf()) { (_, entries) -> entries.sumOf { it.amount.coerceAtLeast(0) }.toLong() }
        val steps = mutableListOf<AutoCraftStep>()
        val visiting = mutableSetOf<RecipeKey>()

        fun addStep(recipe: CraftRecipe, crafts: Int): String? {
            if (crafts !in 1..policy.maxCraftsPerNode) return "node-craft-limit"
            val key = RecipeKey.of(recipe)
            // Do not coalesce non-adjacent nodes: a later use of the same recipe can depend on
            // an intermediate source planned after its earlier use.
            steps += AutoCraftStep(key, crafts)
            return if (steps.size > policy.maxNodes) "node-limit" else null
        }

        fun ensure(required: CraftItem, amount: Long, depth: Int): String? {
            if (amount <= 0) return null
            var missing = amount
            // A key also holds the material, which says nothing about an MMOItem or uid item: compare the way a real craft does.
            // Same order as a real craft: an exact item only stands in for its material when nothing else is left.
            for (key in stock.keys.filter { matcher.matches(required, it) }.sortedBy { it.isExact }) {
                val used = minOf(stock[key] ?: 0L, missing)
                stock[key] = (stock[key] ?: 0L) - used
                missing -= used
            }
            if (missing == 0L) return null
            val chosen = sources.filter { matcher.matches(required, it.produces) }
                // By the saved output, so that using its item elsewhere does not override a source's priority.
                .sortedWith(compareBy<Source> { it.recipe.output.isExact }
                    .thenByDescending { it.recipe.options.sourceHints["auto-craft.priority"]?.toIntOrNull() ?: 0 }
                    .thenBy { canonicalKey(it.recipe) })
                .firstOrNull()
                ?: return "missing-source:${matcher.keyOf(required)}"
            val source = chosen.recipe
            val sourceKey = runCatching { RecipeKey.of(source) }.getOrNull()
                ?: return "invalid-source-key:${canonicalKey(source)}"
            validationFailure(source, sourceKey)?.let { return it }
            if (depth >= policy.maxDepth) return "depth-limit"
            if (!visiting.add(sourceKey)) return "cycle:$sourceKey"
            val outputAmount = source.output.amount
            val crafts = ceil(missing.toDouble() / outputAmount.toDouble()).toLong()
            if (crafts !in 1..policy.maxCraftsPerNode.toLong()) return "node-craft-limit"
            for (ingredient in source.consumedInputs()) {
                val requiredAmount = ingredient.requiredAmount.toLong() * crafts
                ensure(ingredient.item, requiredAmount, depth + 1)?.let { return it }
            }
            visiting.remove(sourceKey)
            addStep(source, crafts.toInt())?.let { return it }
            val produced = outputAmount.toLong() * crafts
            stock.merge(chosen.produces, produced - missing, Long::plus)
            return null
        }

        if (!visiting.add(targetKey)) return AutoCraftPlanResult.Failure("cycle:$targetKey")
        for (ingredient in target.consumedInputs()) {
            ensure(ingredient.item, ingredient.requiredAmount.toLong() * targetCrafts, 0)?.let { return AutoCraftPlanResult.Failure(it) }
        }
        visiting.remove(targetKey)
        addStep(target, targetCrafts)?.let { return AutoCraftPlanResult.Failure(it) }
        return AutoCraftPlanResult.Success(steps)
    }

    /** Compatibility overload for callers that only need dependency validation. */
    fun plan(target: CraftRecipe, recipes: List<CraftRecipe>, policy: AutoCraftPolicy = AutoCraftPolicy()): AutoCraftPlanResult =
        plan(target, 1, recipes, emptyList(), policy)

    private fun validationFailure(recipe: CraftRecipe, key: RecipeKey): String? {
        if (recipe.output.amount <= 0) return "invalid-output:$key"
        if (recipe.consumedInputs().isEmpty()) return "invalid-inputs:$key"
        recipe.consumedInputs().firstOrNull { it.requiredAmount <= 0 }?.let {
            return "invalid-ingredient:$key:${it.id}"
        }
        return null
    }

    private fun canonicalKey(recipe: CraftRecipe): String =
        "${recipe.categoryId.trim().lowercase()}:${recipe.id.trim().lowercase()}"
}
