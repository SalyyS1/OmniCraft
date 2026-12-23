package com.salyvn.omnicraft.config

import be.seeseemelk.mockbukkit.MockBukkit
import com.salyvn.omnicraft.OmniCraftPlugin
import com.salyvn.omnicraft.core.AutoCraftPlanResult
import com.salyvn.omnicraft.core.CraftBehavior
import com.salyvn.omnicraft.core.CraftCalculator
import com.salyvn.omnicraft.core.CraftIngredient
import com.salyvn.omnicraft.core.CraftItem
import com.salyvn.omnicraft.core.CraftLimits
import com.salyvn.omnicraft.core.CraftQualityPolicy
import com.salyvn.omnicraft.core.CraftRecipe
import com.salyvn.omnicraft.core.CraftRequirements
import com.salyvn.omnicraft.core.CraftTime
import com.salyvn.omnicraft.core.ExtractionPolicy
import com.salyvn.omnicraft.core.ItemMode
import com.salyvn.omnicraft.core.RecipeOptions
import com.salyvn.omnicraft.item.ItemAdapter
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.format.NamedTextColor
import org.bukkit.Material
import org.bukkit.configuration.ConfigurationSection
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.enchantments.Enchantment
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.Damageable
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File
import java.util.logging.Logger
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Items placed from the cursor go through the recipe file and must come back as the same item. */
class EditorItemIdentityTest {
    @TempDir
    lateinit var folder: File
    private lateinit var config: ConfigService

    @BeforeTest
    fun setUp() {
        MockBukkit.mock()
        val settings = YamlConfiguration()
        settings.set("main-menu.categories", listOf(mapOf("id" to "relics")))
        val plugin = mock(OmniCraftPlugin::class.java)
        `when`(plugin.dataFolder).thenReturn(folder)
        `when`(plugin.config).thenReturn(settings)
        `when`(plugin.logger).thenReturn(Logger.getLogger("test"))
        config = ConfigService(plugin)
        config.reload()
    }

    @AfterTest
    fun tearDown() {
        MockBukkit.unmock()
    }

    @Test
    fun `custom ingredient is not satisfied by plain items of the same material`() {
        val recipe = save("scale_charm", ingredient = placed(dragonScale()))

        assertEquals(0, craftable(recipe, ItemStack(Material.PAPER, 64)))
        assertEquals(3, craftable(recipe, dragonScale().apply { amount = 3 }))
    }

    @Test
    fun `custom output keeps enchantments model data and colours`() {
        val sword = ItemStack(Material.DIAMOND_SWORD)
        sword.editMeta {
            it.displayName(Component.text("Dragon Slayer", NamedTextColor.RED))
            it.lore(listOf(Component.text("Forged in fire", NamedTextColor.GOLD)))
            it.setCustomModelData(1042)
            it.addEnchant(Enchantment.FIRE_ASPECT, 5, true)
        }
        val recipe = save("dragon_slayer", output = ItemAdapter.fromStack(sword))

        val crafted = ItemAdapter.tryFromCraftItem(recipe.output)
        assertTrue(sword.isSimilar(crafted), "crafted $crafted")
    }

    @Test
    fun `recipes that accept a whole material keep accepting a custom item used elsewhere`() {
        save("loose", ingredient = CraftItem(ItemMode.VANILLA, "PAPER", 1))
        save("exact", ingredient = placed(dragonScale()))

        assertEquals(2, craftable(config.recipe("relics", "loose")!!, ItemStack(Material.PAPER), dragonScale()))
        assertEquals(1, craftable(config.recipe("relics", "exact")!!, ItemStack(Material.PAPER), dragonScale()))
    }

    @Test
    fun `plain and merely worn items stay plain`() {
        val worn = ItemStack(Material.IRON_PICKAXE).apply { editMeta(Damageable::class.java) { it.damage = 40 } }
        for (item in listOf(placed(ItemStack(Material.IRON_PICKAXE)), placed(worn))) {
            assertNull(item.uid)
            assertNull(item.data)
        }
    }

    @Test
    fun `wear does not change what a custom tool is`() {
        fun pick(wear: Int) = ItemStack(Material.IRON_PICKAXE).apply {
            editMeta(Damageable::class.java) {
                it.setCustomModelData(3)
                it.damage = wear
            }
        }
        val recipe = save("pick", ingredient = placed(pick(40)))

        assertEquals(1, craftable(recipe, pick(0)))
        assertEquals(1, craftable(recipe, pick(90)))
        assertEquals(0, craftable(recipe, ItemStack(Material.IRON_PICKAXE)))
    }

    @Test
    fun `equal items saved under different ids are one item`() {
        val item = placed(dragonScale())
        save("first", ingredient = item)
        save("second", ingredient = item.copy(uid = "exact:from-an-older-server"))

        assertEquals(1, craftable(config.recipe("relics", "first")!!, dragonScale()))
        assertEquals(1, craftable(config.recipe("relics", "second")!!, dragonScale()))
    }

    @Test
    fun `an item tagged by OmniCraft keeps its uid and its appearance`() {
        val steel = ItemAdapter.tryFromCraftItem(CraftItem(ItemMode.VANILLA, "IRON_INGOT", 1, uid = "steel", name = "#ff0000Steel"))!!
        steel.editMeta { it.addEnchant(Enchantment.FIRE_ASPECT, 1, true) }
        val recipe = save("steel", output = ItemAdapter.fromStack(steel))

        assertEquals("steel", recipe.output.uid)
        assertTrue(steel.isSimilar(ItemAdapter.tryFromCraftItem(recipe.output)))
    }

    @Test
    fun `a quality roll of a custom output still works as its ingredient`() {
        save("source", output = placed(dragonScale()))
        val recipe = save("target", ingredient = placed(dragonScale()))
        val masterwork = ItemAdapter.applyQuality(dragonScale(), CraftQualityPolicy("Masterwork", 100.0))

        assertEquals(1, craftable(recipe, masterwork))
    }

    @Test
    fun `unreadable item data is reported and never falls back to the material`() {
        save("broken", ingredient = placed(dragonScale()))
        editSavedIngredient("broken") { it.set("data", "not an item") }

        assertEquals(0, craftable(config.recipe("relics", "broken")!!, ItemStack(Material.PAPER), dragonScale()))
        assertTrue(config.validate().any { "unreadable saved item data" in it })
    }

    @Test
    fun `removing uid and data by hand makes an ingredient accept the whole material`() {
        save("scale", ingredient = placed(dragonScale()))
        editSavedIngredient("scale") {
            it.set("uid", null)
            it.set("data", null)
        }

        assertEquals(2, craftable(config.recipe("relics", "scale")!!, ItemStack(Material.PAPER), dragonScale()))
        assertTrue(config.validate().none { "item data" in it })
    }

    @Test
    fun `AutoCraft uses a source saved without item data for the item it produces`() {
        val steel = save("steel", CraftItem(ItemMode.VANILLA, "COAL", 1), namedIngot("Steel"), autoCraft = true)
        val crafted = ItemAdapter.tryFromCraftItem(steel.output)!!
        val blade = save("blade", ingredient = placed(crafted))

        assertEquals(1, craftable(blade, crafted))
        assertEquals(listOf("relics:steel", "relics:blade"), planned(blade, ItemStack(Material.COAL)))
        assertEquals(listOf("relics:blade"), planned(blade, crafted))

        val source = config.recipe("relics", "steel")!!
        assertNull(source.output.uid, "planning must not change what is saved or given to players")
        assertTrue(crafted.isSimilar(ItemAdapter.tryFromCraftItem(source.output)))
    }

    @Test
    fun `AutoCraft does not use a source that produces another item of the same material`() {
        save("bronze", CraftItem(ItemMode.VANILLA, "COAL", 1), namedIngot("Bronze"), autoCraft = true)
        save("iron", CraftItem(ItemMode.VANILLA, "COAL", 1), CraftItem(ItemMode.VANILLA, "IRON_INGOT", 1), autoCraft = true)
        val blade = save("blade", ingredient = placed(ItemAdapter.tryFromCraftItem(namedIngot("Steel"))!!))

        assertIs<AutoCraftPlanResult.Failure>(config.planAutoCraft(blade, 1, arrayOf(ItemStack(Material.COAL))))
    }

    /** An output as recipes stored it before they kept the full item. */
    private fun namedIngot(name: String) = CraftItem(ItemMode.VANILLA, "IRON_INGOT", 1, name = "#ff0000$name")

    private fun planned(recipe: CraftRecipe, vararg inventory: ItemStack?): List<String> {
        val plan = config.planAutoCraft(recipe, 1, arrayOf(*inventory))
        return assertIs<AutoCraftPlanResult.Success>(plan, "$plan").orderedRecipes.map { it.toString() }
    }

    private fun editSavedIngredient(id: String, edit: (ConfigurationSection) -> Unit) {
        val file = File(folder, "category/relics/$id.yml")
        val yaml = YamlConfiguration.loadConfiguration(file)
        edit(yaml.getConfigurationSection("ingredients.ingredient_1.item")!!)
        yaml.save(file)
        config.reload()
    }

    private fun dragonScale() = ItemStack(Material.PAPER).apply {
        editMeta {
            it.displayName(Component.text("Dragon Scale", NamedTextColor.RED))
            it.setCustomModelData(7)
        }
    }

    /** The conversion the editor applies to an ingredient on the cursor. */
    private fun placed(stack: ItemStack): CraftItem = ItemAdapter.fromStack(stack).copy(amount = 1)

    private fun save(
        id: String,
        ingredient: CraftItem = CraftItem(ItemMode.VANILLA, "STICK", 1),
        output: CraftItem = CraftItem(ItemMode.VANILLA, "EMERALD", 1),
        autoCraft: Boolean = false
    ): CraftRecipe {
        config.saveRecipe(
            CraftRecipe(
                id, "relics", id, output, listOf(CraftIngredient("ingredient_1", ingredient, 1)), CraftRequirements(),
                CraftBehavior(), CraftTime(), ExtractionPolicy(), CraftLimits(),
                RecipeOptions(sourceHints = mapOf("auto-craft.enabled" to autoCraft.toString()))
            )
        )
        return config.recipe("relics", id)!!
    }

    private fun craftable(recipe: CraftRecipe, vararg inventory: ItemStack?): Int =
        CraftCalculator().check(recipe, ItemAdapter.inventoryEntries(arrayOf(*inventory)), true, 0, 0.0, emptyList()).craftableAmount
}
