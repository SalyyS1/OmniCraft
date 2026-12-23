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

    @Test fun `held MMOItems count whatever material the recipe was saved with`() {
        val target = recipe("target", sword, steel("STONE"))

        assertEquals(listOf("x:target"), steps(target, emptyList(), heldSteel("IRON_INGOT", 1)))
    }

    @Test fun `MMOItem source serves an ingredient saved with another material`() {
        val target = recipe("target", sword, steel("STONE"))
        val source = recipe("source", steel("IRON_INGOT"), coal)

        assertEquals(listOf("x:source", "x:target"), steps(target, listOf(source), heldCoal))
    }

    @Test fun `held uid items count whatever material the recipe was saved with`() {
        val target = recipe("target", sword, CraftItem(ItemMode.VANILLA, "STONE", 1, uid = "relic"))

        assertEquals(listOf("x:target"), steps(target, emptyList(), InventoryEntry(0, ItemKey(ItemMode.VANILLA, "PAPER", "relic"), 1)))
    }

    @Test fun `held MMOItems are spent once across ingredients saved with different materials`() {
        val target = recipe("target", sword, steel("STONE"), steel("IRON_INGOT"))

        assertIs<AutoCraftPlanResult.Failure>(AutoCraftPlanner().plan(target, 1, emptyList(), listOf(heldSteel("IRON_INGOT", 1))))
        assertEquals(listOf("x:target"), steps(target, emptyList(), heldSteel("IRON_INGOT", 2)))
    }

    @Test fun `source surplus covers a later ingredient it also matches`() {
        val source = recipe("source", steel("GOLD_INGOT").copy(amount = 2), coal)
        val target = recipe("target", sword, steel("STONE"), steel("IRON_INGOT"))
        assertEquals(listOf("x:source", "x:target"), steps(target, listOf(source), heldCoal))

        val paper = CraftItem(ItemMode.VANILLA, "PAPER", 1)
        val scale = paper.copy(uid = "exact:abc")
        val exactSource = recipe("source", scale.copy(amount = 2), coal)
        assertEquals(listOf("x:source", "x:target"), steps(recipe("target", sword, paper, scale), listOf(exactSource), heldCoal))
    }

    @Test fun `surplus is booked under the item a source really produces`() {
        val named = CraftItem(ItemMode.VANILLA, "PAPER", 2, name = "Scale")
        val scale = CraftItem(ItemMode.VANILLA, "PAPER", 1, uid = "exact:abc")
        val source = recipe("source", named, coal)
        val target = recipe("target", sword, scale, scale)
        val planner = AutoCraftPlanner(producedUid = { if (it.name == "Scale") "exact:abc" else it.uid })

        val plan = assertIs<AutoCraftPlanResult.Success>(planner.plan(target, 1, listOf(source), listOf(heldCoal)))
        assertEquals(listOf(AutoCraftStep(RecipeKey.of(source), 1), AutoCraftStep(RecipeKey.of(target), 1)), plan.steps)
    }

    @Test fun `a source keeps its priority when its item is an exact ingredient elsewhere`() {
        val paper = CraftItem(ItemMode.VANILLA, "PAPER", 1)
        val plain = recipe("a_plain", paper, coal)
        val named = recipe("b_named", paper.copy(name = "Scale"), coal)
            .copy(options = RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true", "auto-craft.priority" to "10")))
        val planner = AutoCraftPlanner(producedUid = { if (it.name == "Scale") "exact:abc" else it.uid })

        val plan = assertIs<AutoCraftPlanResult.Success>(planner.plan(recipe("target", sword, paper), 1, listOf(plain, named), listOf(heldCoal)))
        assertEquals("x:b_named", plan.orderedRecipes.first().toString())
    }

    @Test fun `a different MMOItem of the same material stays missing`() {
        val target = recipe("target", sword, steel("STONE"))
        val other = InventoryEntry(0, ItemKey(ItemMode.MMOITEMS, "STONE", mmoType = "MATERIAL", mmoId = "TIN_INGOT"), 64)

        assertEquals(
            AutoCraftPlanResult.Failure("missing-source:ItemKey(mode=MMOITEMS, material=STONE, uid=null, mmoType=MATERIAL, mmoId=STEEL_INGOT)"),
            AutoCraftPlanner().plan(target, 1, emptyList(), listOf(other))
        )
    }

    private val sword = CraftItem(ItemMode.VANILLA, "IRON_SWORD", 1)
    private val coal = CraftItem(ItemMode.VANILLA, "COAL", 1)
    private val heldCoal = InventoryEntry(0, ItemKey(ItemMode.VANILLA, "COAL"), 1)

    private fun steel(material: String) = CraftItem(ItemMode.MMOITEMS, material, 1, mmoType = "MATERIAL", mmoId = "STEEL_INGOT")

    private fun heldSteel(material: String, amount: Int) =
        InventoryEntry(0, ItemKey(ItemMode.MMOITEMS, material, mmoType = "MATERIAL", mmoId = "STEEL_INGOT"), amount)

    private fun recipe(id: String, output: CraftItem, vararg inputs: CraftItem) = CraftRecipe(
        id, "x", id, output, inputs.mapIndexed { index, item -> CraftIngredient("in$index", item, 1) },
        CraftRequirements(), CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(),
        RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to "true"))
    )

    private fun steps(target: CraftRecipe, sources: List<CraftRecipe>, held: InventoryEntry): List<String> =
        assertIs<AutoCraftPlanResult.Success>(AutoCraftPlanner().plan(target, 1, sources, listOf(held))).orderedRecipes.map { it.toString() }
}
