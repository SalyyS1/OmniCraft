package com.salyvn.omnicraft.craft

import com.salyvn.omnicraft.core.CraftRecipe
import com.salyvn.omnicraft.core.UsagePeriods
import com.salyvn.omnicraft.config.AtomicYamlFile
import org.bukkit.configuration.file.YamlConfiguration
import org.bukkit.entity.Player
import org.bukkit.plugin.java.JavaPlugin
import java.io.File
import java.time.Clock
import java.time.LocalDate

/** Counts crafts of limited recipes. Synchronized because Folia crafts on several region threads at once. */
class UsageService(private val plugin: JavaPlugin, private val clock: Clock = Clock.systemDefaultZone()) {
    private val file = File(plugin.dataFolder, "data/usage.yml")
    private var yaml = YamlConfiguration()
    private var prunedOn: LocalDate? = null

    @Synchronized
    fun load() {
        file.parentFile.mkdirs()
        yaml = YamlConfiguration.loadConfiguration(file)
        if (prune(LocalDate.now(clock))) save()
    }

    @Synchronized
    fun allowed(player: Player, recipe: CraftRecipe, amount: Int): Boolean {
        val today = LocalDate.now(clock)
        return allowed(player, recipe, amount, dailyBucket(today), weeklyBucket(today))
    }

    private fun allowed(player: Player, recipe: CraftRecipe, amount: Int, dailyBucket: String, weeklyBucket: String): Boolean {
        val daily = recipe.limits.daily
        val weekly = recipe.limits.weekly
        if (daily >= 0 && count(player, recipe, dailyBucket) + amount > daily) return false
        if (weekly >= 0 && count(player, recipe, weeklyBucket) + amount > weekly) return false
        return true
    }

    /** [counted] is false for a recipe without limits: nothing was stored, so there is nothing to release. */
    data class Reservation(
        val playerId: String,
        val categoryId: String,
        val recipeId: String,
        val dailyBucket: String,
        val weeklyBucket: String,
        val amount: Int,
        val counted: Boolean = true
    )

    @Synchronized
    fun reserve(player: Player, recipe: CraftRecipe, amount: Int): Reservation? {
        val today = LocalDate.now(clock)
        val dailyBucket = dailyBucket(today)
        val weeklyBucket = weeklyBucket(today)
        if (amount <= 0 || !allowed(player, recipe, amount, dailyBucket, weeklyBucket)) return null
        val limited = recipe.limits.daily >= 0 || recipe.limits.weekly >= 0
        val reservation = Reservation(player.uniqueId.toString(), recipe.categoryId, recipe.id, dailyBucket, weeklyBucket, amount, limited)
        if (!limited) return reservation

        if (prunedOn != today) prune(today)
        add(reservation, amount)
        if (save()) return reservation
        add(reservation, -amount)
        return null
    }

    @Synchronized
    fun release(reservation: Reservation) {
        if (!reservation.counted) return
        add(reservation, -reservation.amount)
        save()
    }

    /** Drops the counters of past days and weeks, which would otherwise pile up forever. */
    private fun prune(today: LocalDate): Boolean {
        prunedOn = today
        val expired = yaml.getKeys(true).filter { path ->
            val bucket = path.substringBeforeLast('.', "")
            UsagePeriods.isExpired(bucket.substringAfterLast('.'), path.substringAfterLast('.'), today) &&
                !yaml.isConfigurationSection(path)
        }
        for (path in expired) {
            yaml.set(path, null)
            var parent = path.substringBeforeLast('.', "")
            while (yaml.getConfigurationSection(parent)?.getKeys(false)?.isEmpty() == true) {
                yaml.set(parent, null)
                parent = parent.substringBeforeLast('.', "")
                if (parent.isEmpty()) break
            }
        }
        return expired.isNotEmpty()
    }

    private fun save(): Boolean = runCatching { AtomicYamlFile.save(file, yaml) }
        .onFailure { plugin.logger.severe("Unable to save craft usage: ${it.message}") }
        .isSuccess

    private fun count(player: Player, recipe: CraftRecipe, bucket: String): Int {
        return yaml.getInt("players.${player.uniqueId}.${recipe.categoryId}.${recipe.id}.$bucket", 0)
    }

    private fun add(reservation: Reservation, amount: Int) {
        val base = "players.${reservation.playerId}.${reservation.categoryId}.${reservation.recipeId}"
        yaml.set("$base.${reservation.dailyBucket}", yaml.getInt("$base.${reservation.dailyBucket}", 0) + amount)
        yaml.set("$base.${reservation.weeklyBucket}", yaml.getInt("$base.${reservation.weeklyBucket}", 0) + amount)
    }

    private fun dailyBucket(date: LocalDate) = "${UsagePeriods.DAILY}.${UsagePeriods.day(date)}"

    private fun weeklyBucket(date: LocalDate) = "${UsagePeriods.WEEKLY}.${UsagePeriods.week(date)}"
}
