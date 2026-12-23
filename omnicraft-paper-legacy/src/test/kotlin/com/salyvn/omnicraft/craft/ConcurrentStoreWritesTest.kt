package com.salyvn.omnicraft.craft

import com.salyvn.omnicraft.OmniCraftPlugin
import com.salyvn.omnicraft.config.ConfigService
import com.salyvn.omnicraft.core.AutoCraftStep
import com.salyvn.omnicraft.core.CraftBehavior
import com.salyvn.omnicraft.core.CraftItem
import com.salyvn.omnicraft.core.CraftLimits
import com.salyvn.omnicraft.core.CraftRecipe
import com.salyvn.omnicraft.core.CraftRequirements
import com.salyvn.omnicraft.core.CraftTime
import com.salyvn.omnicraft.core.ExtractionPolicy
import com.salyvn.omnicraft.core.ItemMode
import com.salyvn.omnicraft.core.RecipeKey
import com.salyvn.omnicraft.hook.HookService
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.junit.jupiter.api.io.TempDir
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import org.mockito.Mockito.withSettings
import java.io.File
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.logging.Level
import java.util.logging.Logger
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** On Folia, players craft on different region threads at the same time and all of them share these files. */
class ConcurrentStoreWritesTest {
    @TempDir
    lateinit var folder: File
    private lateinit var plugin: OmniCraftPlugin
    private lateinit var hooks: HookService
    private lateinit var players: List<Player>

    @BeforeTest
    fun setUp() {
        plugin = mock(OmniCraftPlugin::class.java, withSettings().stubOnly())
        `when`(plugin.dataFolder).thenReturn(folder)
        `when`(plugin.logger).thenReturn(Logger.getLogger("concurrent-stores").apply { level = Level.OFF })
        hooks = mock(HookService::class.java, withSettings().stubOnly())
        players = List(THREADS) { player() }
    }

    @Test
    fun `usage counters of all players are kept`() {
        val usage = UsageService(plugin).also { it.load() }
        val recipe = recipe(daily = ROUNDS)

        onEveryThread { player ->
            repeat(ROUNDS) { assertNotNull(usage.reserve(player, recipe, 1), "craft was refused") }
        }

        val reloaded = UsageService(plugin).also { it.load() }
        players.forEach { assertFalse(reloaded.allowed(it, recipe, 1), "count was lost") }
    }

    @Test
    fun `pending refunds of all players are kept`() {
        val refunds = PendingRefundService(plugin, hooks).also { it.load() }

        onEveryThread { player -> repeat(ROUNDS) { refunds.refundOrQueue(player, 1.0) } }

        val stored = stored("data/pending-refunds.yml")
        assertEquals(players.map { ROUNDS.toDouble() }, players.map { stored.getDouble("players.${it.uniqueId}") })
    }

    @Test
    fun `a pending refund is paid once when several threads retry it`() {
        val player = players.first()
        val refunds = PendingRefundService(plugin, hooks).also { it.load() }
        repeat(ROUNDS) {
            val deposits = AtomicInteger()
            `when`(hooks.deposit(player, 5.0)).thenReturn(false)
            refunds.refundOrQueue(player, 5.0)
            `when`(hooks.deposit(player, 5.0)).thenAnswer { deposits.incrementAndGet(); true }

            onEveryThread { refunds.retry(player) }

            assertEquals(1, deposits.get())
        }
    }

    @Test
    fun `pending experience of all players is kept`() {
        val experience = PendingAuraXpService(plugin, hooks).also { it.load() }

        onEveryThread { player -> repeat(ROUNDS) { experience.queue(player, "weapons:sword", "forging", 1.0) } }

        val stored = stored("data/pending-aura-xp.yml")
        assertEquals(THREADS * ROUNDS, stored.getConfigurationSection("entries")?.getKeys(false)?.size)
        assertEquals(emptySet(), stored.getConfigurationSection("delivery-in-progress")?.getKeys(false).orEmpty())
    }

    @Test
    fun `autocraft queues of all players are kept`() {
        val key = RecipeKey.of("weapons", "sword")
        val repository = AutoCraftQueueRepository(plugin)

        onEveryThread { player ->
            assertTrue(repository.createPaused(player.uniqueId, key, listOf(AutoCraftStep(key, ROUNDS))))
            for (remaining in ROUNDS - 1 downTo 1) {
                assertTrue(repository.markInFlight(player.uniqueId))
                assertTrue(repository.completeAttempt(player.uniqueId, listOf(AutoCraftStep(key, remaining))))
            }
        }

        val reloaded = AutoCraftQueueRepository(plugin)
        players.forEach { assertEquals(listOf(AutoCraftStep(key, 1)), reloaded.loadPaused(it.uniqueId)?.steps) }
    }

    @Test
    fun `favorites of all players are kept`() {
        val config = ConfigService(plugin)

        onEveryThread { player ->
            repeat(ROUNDS) { round -> config.saveFavorites(player.uniqueId.toString(), setOf("weapons:sword$round")) }
        }

        val last = setOf("weapons:sword${ROUNDS - 1}")
        players.forEach { assertEquals(last, config.loadFavorites(it.uniqueId.toString())) }
    }

    private fun onEveryThread(work: (Player) -> Unit) {
        val start = CyclicBarrier(THREADS)
        val pool = Executors.newFixedThreadPool(THREADS)
        try {
            pool.invokeAll(players.map { player -> Callable { start.await(); work(player) } }, 60, TimeUnit.SECONDS)
                .forEach { it.get() }
        } finally {
            pool.shutdownNow()
        }
    }

    private fun stored(path: String) = YamlConfiguration.loadConfiguration(File(folder, path))

    private fun player(): Player = mock(Player::class.java, withSettings().stubOnly()).also {
        val id = UUID.randomUUID()
        `when`(it.uniqueId).thenReturn(id)
    }

    private fun recipe(daily: Int) = CraftRecipe(
        id = "sword",
        categoryId = "weapons",
        displayName = "Sword",
        output = CraftItem(ItemMode.VANILLA, "IRON_SWORD", 1),
        ingredients = emptyList(),
        requirements = CraftRequirements(),
        craft = CraftBehavior(),
        craftTime = CraftTime(),
        extraction = ExtractionPolicy(),
        limits = CraftLimits(daily = daily)
    )

    private companion object {
        const val THREADS = 8
        const val ROUNDS = 10
    }
}
