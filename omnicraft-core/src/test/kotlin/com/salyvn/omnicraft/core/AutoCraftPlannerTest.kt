package com.salyvn.omnicraft.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class AutoCraftPlannerTest {
    @Test fun `rejects recursive recipe cycles`() {
        val a = CraftRecipe("a", "x", "a", CraftItem(ItemMode.VANILLA, "STONE", 1), listOf(CraftIngredient("b", CraftItem(ItemMode.VANILLA, "DIRT", 1), 1)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(), RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true")))
        val b = a.copy(id = "b", output = CraftItem(ItemMode.VANILLA, "DIRT", 1), ingredients = listOf(CraftIngredient("a", CraftItem(ItemMode.VANILLA, "STONE", 1), 1)))
        assertIs<AutoCraftPlanResult.Failure>(AutoCraftPlanner().plan(a, listOf(a, b)))
    }

    @Test fun `uses inventory before crafting enabled intermediate`() {
        val ingot = CraftItem(ItemMode.VANILLA, "IRON_INGOT", 1)
        val plate = CraftItem(ItemMode.VANILLA, "IRON_BLOCK", 1)
        val target = CraftRecipe("sword", "weapons", "Sword", CraftItem(ItemMode.VANILLA, "IRON_SWORD", 1), listOf(CraftIngredient("plate", plate, 2)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits())
        val intermediate = CraftRecipe("plate", "parts", "Plate", plate, listOf(CraftIngredient("ingot", ingot, 3)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(), RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true", "auto-craft.priority" to "10")))
        val inventory = listOf(InventoryEntry(0, ItemKey(ItemMode.VANILLA, "IRON_BLOCK"), 1), InventoryEntry(1, ItemKey(ItemMode.VANILLA, "IRON_INGOT"), 3))

        val result = AutoCraftPlanner().plan(target, 1, listOf(target, intermediate), inventory)

        val success = assertIs<AutoCraftPlanResult.Success>(result)
        assertEquals(listOf(AutoCraftStep(RecipeKey.of(intermediate), 1), AutoCraftStep(RecipeKey.of(target), 1)), success.steps)
    }

    @Test fun `fails when a missing ingredient has no enabled source`() {
        val target = CraftRecipe("target", "x", "Target", CraftItem(ItemMode.VANILLA, "STONE", 1), listOf(CraftIngredient("missing", CraftItem(ItemMode.VANILLA, "DIAMOND", 1), 1)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits())
        val result = AutoCraftPlanner().plan(target, 1, listOf(target), emptyList())
        assertEquals(AutoCraftPlanResult.Failure("missing-source:ItemKey(mode=VANILLA, material=DIAMOND, uid=null, mmoType=null, mmoId=null)"), result)
    }

    @Test fun `chooses highest priority source deterministically`() {
        val gem = CraftItem(ItemMode.VANILLA, "EMERALD", 1)
        val dust = CraftItem(ItemMode.VANILLA, "COAL", 1)
        val target = CraftRecipe("target", "x", "Target", CraftItem(ItemMode.VANILLA, "STONE", 1), listOf(CraftIngredient("gem", gem, 1)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits())
        val low = CraftRecipe("low", "x", "Low", gem, listOf(CraftIngredient("dust", dust, 1)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(), RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true", "auto-craft.priority" to "1")))
        val high = low.copy(id = "high", options = RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true", "auto-craft.priority" to "5")))

        val result = assertIs<AutoCraftPlanResult.Success>(AutoCraftPlanner().plan(
            target,
            1,
            listOf(target, low, high),
            listOf(InventoryEntry(0, ItemKey(ItemMode.VANILLA, "COAL"), 1))
        ))

        assertEquals(RecipeKey.of(high), result.steps.first().recipeKey)
    }

    @Test fun `preserves repeated source ordering when a later use gains a new prerequisite`() {
        val raw = CraftItem(ItemMode.VANILLA, "COBBLESTONE", 1)
        val intermediate = CraftItem(ItemMode.VANILLA, "STONE", 1)
        val target = CraftRecipe("target", "x", "Target", CraftItem(ItemMode.VANILLA, "DIAMOND", 1), listOf(
            CraftIngredient("first", intermediate, 1), CraftIngredient("second", intermediate, 1)
        ), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits())
        val source = CraftRecipe("source", "x", "Source", intermediate, listOf(CraftIngredient("raw", raw, 1)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(), RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true")))
        val sand = CraftItem(ItemMode.VANILLA, "SAND", 1)
        val rawSource = CraftRecipe("raw-source", "x", "Raw source", raw, listOf(CraftIngredient("sand", sand, 1)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(), RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true")))
        val inventory = listOf(
            InventoryEntry(0, ItemKey(ItemMode.VANILLA, "COBBLESTONE"), 1),
            InventoryEntry(1, ItemKey(ItemMode.VANILLA, "SAND"), 1)
        )

        val result = assertIs<AutoCraftPlanResult.Success>(AutoCraftPlanner().plan(target, 1, listOf(target, source, rawSource), inventory))

        assertEquals(listOf(RecipeKey.of(source), RecipeKey.of(rawSource), RecipeKey.of(source), RecipeKey.of(target)), result.steps.map { it.recipeKey })
    }

    @Test fun `requires a catalyst while planning the target`() {
        val catalyst = CraftItem(ItemMode.VANILLA, "BLAZE_POWDER", 1)
        val target = CraftRecipe(
            "target", "x", "Target", CraftItem(ItemMode.VANILLA, "STONE", 1),
            listOf(CraftIngredient("base", CraftItem(ItemMode.VANILLA, "COBBLESTONE", 1), 1)),
            CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(),
            catalyst = CraftCatalyst(catalyst, 1)
        )
        val inventory = listOf(InventoryEntry(0, ItemKey(ItemMode.VANILLA, "COBBLESTONE"), 1))

        val result = AutoCraftPlanner().plan(target, 1, listOf(target), inventory)

        assertIs<AutoCraftPlanResult.Failure>(result)
    }

    @Test fun `rejects invalid enabled source output deterministically`() {
        val gem = CraftItem(ItemMode.VANILLA, "EMERALD", 1)
        val target = CraftRecipe("target", "x", "Target", CraftItem(ItemMode.VANILLA, "STONE", 1), listOf(CraftIngredient("gem", gem, 1)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits())
        val invalidSource = CraftRecipe(
            "source", "x", "Source", gem.copy(amount = 0), listOf(CraftIngredient("ore", CraftItem(ItemMode.VANILLA, "COAL", 1), 1)),
            CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(),
            RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true"))
        )

        assertEquals(
            AutoCraftPlanResult.Failure("invalid-output:x:source"),
            AutoCraftPlanner().plan(target, 1, listOf(target, invalidSource), emptyList())
        )
    }

    @Test fun `rejects non-positive enabled source ingredients deterministically`() {
        val gem = CraftItem(ItemMode.VANILLA, "EMERALD", 1)
        val target = CraftRecipe("target", "x", "Target", CraftItem(ItemMode.VANILLA, "STONE", 1), listOf(CraftIngredient("gem", gem, 1)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits())
        val invalidSource = CraftRecipe(
            "source", "x", "Source", gem, listOf(CraftIngredient("ore", CraftItem(ItemMode.VANILLA, "COAL", 1), 0)),
            CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(),
            RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true"))
        )

        assertEquals(
            AutoCraftPlanResult.Failure("invalid-ingredient:x:source:ore"),
            AutoCraftPlanner().plan(target, 1, listOf(target, invalidSource), emptyList())
        )
    }

    @Test fun `exact items count for their own ingredient and as their material`() {
        val paper = CraftItem(ItemMode.VANILLA, "PAPER", 1)
        val scale = paper.copy(uid = "exact:abc")
        fun needs(item: CraftItem) = CraftRecipe("target", "x", "Target", CraftItem(ItemMode.VANILLA, "STONE", 1), listOf(CraftIngredient("in", item, 1)), CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits())
        val source = needs(CraftItem(ItemMode.VANILLA, "COAL", 1)).copy(id = "source", output = scale, options = RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true")))
        val held = listOf(InventoryEntry(0, ItemKey(ItemMode.VANILLA, "PAPER", "exact:abc"), 1))
        val coal = listOf(InventoryEntry(0, ItemKey(ItemMode.VANILLA, "COAL"), 1))

        for (item in listOf(paper, scale)) {
            assertIs<AutoCraftPlanResult.Success>(AutoCraftPlanner().plan(needs(item), 1, emptyList(), held))
            val sourced = assertIs<AutoCraftPlanResult.Success>(AutoCraftPlanner().plan(needs(item), 1, listOf(source), coal))
            assertEquals(RecipeKey.of(source), sourced.steps.first().recipeKey)
        }
        val plain = listOf(InventoryEntry(0, ItemKey(ItemMode.VANILLA, "PAPER"), 1))
        assertIs<AutoCraftPlanResult.Failure>(AutoCraftPlanner().plan(needs(scale), 1, emptyList(), plain))
    }
}
