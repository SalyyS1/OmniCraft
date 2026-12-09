package com.salyvn.omnicraft.core

import java.util.Random

data class CraftOutcome(
    val seed: Long,
    val outputCrafts: Int,
    val criticalCrafts: Int,
    val byproducts: Int,
    val qualityCrafts: Int
)

/** Resolves random RPG outcomes from an auditable seed without touching Bukkit state. */
class CraftOutcomeResolver {
    fun resolve(recipe: CraftRecipe, crafts: Int, seed: Long): CraftOutcome {
        require(crafts > 0) { "crafts must be positive" }
        val policy = recipe.outcome
        val random = Random(seed)
        val criticalChance = effectiveChance(policy.criticalChance)
        val byproductChance = effectiveChance(policy.byproductChance)
        val qualityChance = if (policy.quality.name.isNullOrBlank()) 0.0 else effectiveChance(policy.quality.chance)
        val bonus = policy.criticalBonusCrafts.coerceIn(0, 64)
        var criticals = 0
        var byproducts = 0
        var qualityCrafts = 0
        repeat(crafts) {
            if (random.nextDouble() * 100.0 < criticalChance) criticals++
            if (random.nextDouble() * 100.0 < qualityChance) qualityCrafts++
            if (policy.byproduct != null && random.nextDouble() * 100.0 < byproductChance) byproducts++
        }
        val outputCrafts = Math.addExact(crafts, Math.multiplyExact(criticals, bonus))
        return CraftOutcome(seed, outputCrafts, criticals, byproducts, qualityCrafts)
    }

    fun maximum(recipe: CraftRecipe, crafts: Int): CraftOutcome {
        require(crafts > 0) { "crafts must be positive" }
        val policy = recipe.outcome
        val criticalChance = effectiveChance(policy.criticalChance)
        val byproductChance = effectiveChance(policy.byproductChance)
        val qualityChance = if (policy.quality.name.isNullOrBlank()) 0.0 else effectiveChance(policy.quality.chance)
        val criticals = if (criticalChance > 0.0) crafts else 0
        val byproducts = if (policy.byproduct != null && byproductChance > 0.0) crafts else 0
        val qualityCrafts = if (qualityChance > 0.0) crafts else 0
        val bonus = policy.criticalBonusCrafts.coerceIn(0, 64)
        return CraftOutcome(
            0L,
            Math.addExact(crafts, Math.multiplyExact(criticals, bonus)),
            criticals,
            byproducts,
            qualityCrafts
        )
    }

    private fun effectiveChance(chance: Double): Double {
        return if (chance.isFinite()) chance.coerceIn(0.0, 100.0) else 0.0
    }
}
