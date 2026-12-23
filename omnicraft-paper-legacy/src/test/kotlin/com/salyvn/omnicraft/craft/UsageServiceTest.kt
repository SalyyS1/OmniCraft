package com.salyvn.omnicraft.craft

import com.salyvn.omnicraft.core.CraftBehavior
import com.salyvn.omnicraft.core.CraftItem
import com.salyvn.omnicraft.core.CraftLimits
import com.salyvn.omnicraft.core.CraftRecipe
import com.salyvn.omnicraft.core.CraftRequirements
import com.salyvn.omnicraft.core.CraftTime
import com.salyvn.omnicraft.core.ExtractionPolicy
import com.salyvn.omnicraft.core.ItemMode
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import java.util.logging.Logger
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class UsageServiceTest {
    @TempDir
    lateinit var folder: File
    private lateinit var plugin: JavaPlugin
    private val file get() = File(folder, "data/usage.yml")

    @BeforeTest
    fun setUp() {
        plugin = mock(JavaPlugin::class.java)
        `when`(plugin.dataFolder).thenReturn(folder)
        `when`(plugin.logger).thenReturn(Logger.getLogger("test"))
    }

    @Test
    fun `crafting a recipe without limits does not write usage data`() {
        val usage = service()

        val reservation = assertNotNull(usage.reserve(player(), recipe(), 5))
        usage.release(reservation)

        assertFalse(file.exists(), "usage.yml was written")
    }

    @Test
    fun `daily limit still applies after a restart`() {
        val player = player()
        val recipe = recipe(daily = 2)

        val usage = service()
        assertNotNull(usage.reserve(player, recipe, 1))
        assertNotNull(usage.reserve(player, recipe, 1))
        assertNull(usage.reserve(player, recipe, 1))
        assertNull(service().reserve(player, recipe, 1))
    }

    @Test
    fun `weekly limit still applies after a restart`() {
        val player = player()
        val recipe = recipe(weekly = 3)

        assertNotNull(service().reserve(player, recipe, 2))
        assertNull(service().reserve(player, recipe, 2))
        assertNotNull(service().reserve(player, recipe, 1))
    }

    @Test
    fun `released crafts can be used again after a restart`() {
        val player = player()
        val recipe = recipe(daily = 1)

        val usage = service()
        usage.release(assertNotNull(usage.reserve(player, recipe, 1)))

        assertNotNull(service().reserve(player, recipe, 1))
    }

    @Test
    fun `loading drops counters of past days and keeps the current ones`() {
        val player = player()
        val base = "players.${player.uniqueId}.weapons.sword"
        val today = "$base.daily.${LocalDate.now()}"
        seed(
            "$base.daily.2020-01-01" to 4,
            "$base.weekly.2020-1" to 4,
            today to 2,
            "players.${UUID.randomUUID()}.weapons.sword.daily.2020-01-01" to 1
        )

        val usage = service()

        assertNull(usage.reserve(player, recipe(daily = 2), 1), "today's count was lost")
        assertEquals(setOf(today), storedCounters())
        assertEquals(setOf(player.uniqueId.toString()), stored().getConfigurationSection("players")!!.getKeys(false))
    }

    @Test
    fun `counters of a finished day are dropped while the server keeps running`() {
        val clock = mock(Clock::class.java)
        `when`(clock.zone).thenReturn(ZoneOffset.UTC)
        `when`(clock.instant()).thenReturn(Instant.parse("2026-12-22T23:59:00Z"))
        val usage = UsageService(plugin, clock).also { it.load() }
        val player = player()
        val recipe = recipe(daily = 1, weekly = 2)
        assertNotNull(usage.reserve(player, recipe, 1))

        `when`(clock.instant()).thenReturn(Instant.parse("2026-12-23T00:01:00Z"))
        assertNotNull(usage.reserve(player, recipe, 1))

        val base = "players.${player.uniqueId}.weapons.sword"
        assertEquals(setOf("$base.daily.2026-12-23", "$base.weekly.2026-52"), storedCounters())
        `when`(clock.instant()).thenReturn(Instant.parse("2026-12-24T00:01:00Z"))
        assertNull(usage.reserve(player, recipe, 1), "the weekly count was lost")
    }

    @Test
    fun `ids that look like a period or contain dots keep their counters`() {
        val player = player()
        val recipes = listOf(
            recipe(daily = 1, category = "daily", id = "2020-01-01"),
            recipe(daily = 1, category = "weekly", id = "daily"),
            recipe(daily = 1, id = "sword.v2")
        )
        val usage = service()
        recipes.forEach { assertNotNull(usage.reserve(player, it, 1)) }

        val restarted = service()
        recipes.forEach { assertNull(restarted.reserve(player, it, 1), "count of ${it.id} was lost") }
    }

    private fun service() = UsageService(plugin).also { it.load() }

    private fun seed(vararg counters: Pair<String, Int>) {
        val yaml = YamlConfiguration()
        counters.forEach { (path, count) -> yaml.set(path, count) }
        yaml.save(file)
    }

    private fun stored() = YamlConfiguration.loadConfiguration(file)

    private fun storedCounters(): Set<String> = stored().let { yaml ->
        yaml.getKeys(true).filterNot(yaml::isConfigurationSection).toSet()
    }

    private fun player(): Player = mock(Player::class.java).also {
        val id = UUID.randomUUID()
        `when`(it.uniqueId).thenReturn(id)
    }

    private fun recipe(daily: Int = -1, weekly: Int = -1, id: String = "sword", category: String = "weapons") = CraftRecipe(
        id = id,
        categoryId = category,
        displayName = id,
        output = CraftItem(ItemMode.VANILLA, "IRON_SWORD", 1),
        ingredients = emptyList(),
        requirements = CraftRequirements(),
        craft = CraftBehavior(),
        craftTime = CraftTime(),
        extraction = ExtractionPolicy(),
        limits = CraftLimits(daily, weekly)
    )
}
