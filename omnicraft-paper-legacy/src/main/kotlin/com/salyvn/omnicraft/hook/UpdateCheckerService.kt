package com.salyvn.omnicraft.hook

import com.google.gson.JsonParser
import com.salyvn.omnicraft.OmniCraftPlugin
import com.salyvn.omnicraft.core.SemVer
import com.salyvn.omnicraft.util.Text
import org.bukkit.entity.Player
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicReference

class UpdateCheckerService(private val plugin: OmniCraftPlugin) {
    enum class CheckStatus { DISABLED, PENDING, UP_TO_DATE, UPDATE_AVAILABLE, FAILED }

    data class UpdateSnapshot(
        val currentVersion: String,
        val latestVersion: String?,
        val source: String,
        val downloadUrl: String,
        val status: CheckStatus
    )

    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build()

    private val latestSnapshot = AtomicReference(
        UpdateSnapshot(
            currentVersion = installedVersion(),
            latestVersion = null,
            source = "Modrinth",
            downloadUrl = modrinthUrl(DEFAULT_MODRINTH_ID),
            status = CheckStatus.PENDING
        )
    )

    fun snapshot(): UpdateSnapshot = latestSnapshot.get()

    fun checkAsync() {
        val current = installedVersion()
        val projectId = modrinthProjectId()
        val spigotId = spigotResourceId()
        val defaultUrl = modrinthUrl(projectId)

        if (!plugin.config.getBoolean("update-checker.enabled", true)) {
            latestSnapshot.set(UpdateSnapshot(current, null, "Modrinth", defaultUrl, CheckStatus.DISABLED))
            return
        }

        latestSnapshot.set(UpdateSnapshot(current, null, "Modrinth", defaultUrl, CheckStatus.PENDING))

        val modrinthFuture = if (projectId.isNotBlank()) {
            fetchModrinthLatest(projectId, current)
        } else {
            CompletableFuture.completedFuture(null)
        }

        val spigotFuture = if (spigotId > 0) {
            fetchSpigetLatest(spigotId, current)
        } else {
            CompletableFuture.completedFuture(null)
        }

        modrinthFuture.thenCombine(spigotFuture) { modrinthVer, spigotVer ->
            resolveResult(current, projectId, spigotId, modrinthVer, spigotVer)
        }.thenAccept { result ->
            latestSnapshot.set(result)
            if (result.status == CheckStatus.UPDATE_AVAILABLE && result.latestVersion != null) {
                plugin.logger.info(
                    "Update available on ${result.source}: ${result.latestVersion} (installed: ${result.currentVersion}). Download: ${result.downloadUrl}"
                )
            }
        }.exceptionally { ex ->
            latestSnapshot.set(UpdateSnapshot(current, null, "Modrinth", defaultUrl, CheckStatus.FAILED))
            plugin.logger.fine("Update check failed: ${ex.message}")
            null
        }
    }

    fun notifyAdminIfOutdated(player: Player) {
        if (!plugin.config.getBoolean("update-checker.enabled", true)) return
        if (!plugin.config.getBoolean("update-checker.notify-admins-on-join", true)) return
        if (!player.hasPermission("omnicraft.admin")) return
        val snap = latestSnapshot.get()
        if (snap.status != CheckStatus.UPDATE_AVAILABLE || snap.latestVersion == null) return
        val template = plugin.configService.message(
            "update.available",
            "#ffd166[OmniCraft] New version {latest} is available (installed: {current}). Download: {url}"
        )
        val rendered = template
            .replace("{latest}", snap.latestVersion)
            .replace("{current}", snap.currentVersion)
            .replace("{source}", snap.source)
            .replace("{url}", snap.downloadUrl)
        player.sendMessage(Text.c(rendered))
    }

    fun modrinthProjectId(): String {
        return plugin.config.getString("update-checker.modrinth-project-id", DEFAULT_MODRINTH_ID)
            ?.trim()
            .orEmpty()
    }

    fun spigotResourceId(): Int {
        return plugin.config.getInt("update-checker.spigot-resource-id", 0).coerceAtLeast(0)
    }

    fun modrinthUrl(projectId: String = modrinthProjectId().ifBlank { DEFAULT_MODRINTH_ID }): String {
        return "https://modrinth.com/plugin/$projectId"
    }

    private fun resolveResult(
        current: String,
        projectId: String,
        spigotId: Int,
        modrinthVersion: String?,
        spigotVersion: String?
    ): UpdateSnapshot {
        val candidates = mutableListOf<Triple<String, String, String>>()
        if (!modrinthVersion.isNullOrBlank()) {
            candidates += Triple(modrinthVersion, "Modrinth", modrinthUrl(projectId))
        }
        if (!spigotVersion.isNullOrBlank() && spigotId > 0) {
            candidates += Triple(spigotVersion, "SpigotMC", "https://www.spigotmc.org/resources/$spigotId/")
        }
        if (candidates.isEmpty()) {
            return UpdateSnapshot(current, null, "Modrinth", modrinthUrl(projectId.ifBlank { DEFAULT_MODRINTH_ID }), CheckStatus.FAILED)
        }
        val best = candidates.maxWithOrNull { a, b ->
            val left = SemVer.parse(a.first)
            val right = SemVer.parse(b.first)
            when {
                left != null && right != null -> left.compareTo(right)
                left != null -> 1
                right != null -> -1
                else -> 0
            }
        } ?: candidates.first()

        val status = if (SemVer.isNewer(best.first, current)) {
            CheckStatus.UPDATE_AVAILABLE
        } else {
            CheckStatus.UP_TO_DATE
        }
        return UpdateSnapshot(
            currentVersion = current,
            latestVersion = best.first,
            source = best.second,
            downloadUrl = best.third,
            status = status
        )
    }

    private fun fetchModrinthLatest(projectId: String, currentVersion: String): CompletableFuture<String?> {
        val uri = runCatching { URI.create("https://api.modrinth.com/v2/project/$projectId/version") }.getOrNull()
            ?: return CompletableFuture.completedFuture(null)
        val request = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofSeconds(5))
            .header("User-Agent", "OmniCraft/$currentVersion (Modrinth:$projectId)")
            .header("Accept", "application/json")
            .GET()
            .build()
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
            .thenApply { response ->
                if (response.statusCode() != 200) return@thenApply null
                parseModrinthVersion(response.body())
            }
            .exceptionally { null }
    }

    private fun fetchSpigetLatest(resourceId: Int, currentVersion: String): CompletableFuture<String?> {
        val uri = runCatching { URI.create("https://api.spiget.org/v2/resources/$resourceId/versions/latest") }.getOrNull()
            ?: return CompletableFuture.completedFuture(null)
        val request = HttpRequest.newBuilder(uri)
            .timeout(Duration.ofSeconds(5))
            .header("User-Agent", "OmniCraft/$currentVersion")
            .header("Accept", "application/json")
            .GET()
            .build()
        return client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
            .thenApply { response ->
                if (response.statusCode() != 200) return@thenApply null
                parseSpigetVersion(response.body())
            }
            .exceptionally { null }
    }

    private fun parseModrinthVersion(body: String): String? {
        return runCatching {
            val array = JsonParser.parseString(body).asJsonArray
            if (array.isEmpty) return@runCatching null
            var fallback: String? = null
            for (element in array) {
                val obj = element.asJsonObject
                val versionNumber = obj.get("version_number")?.takeIf { !it.isJsonNull }?.asString?.trim()
                    ?.takeIf { it.isNotEmpty() } ?: continue
                if (fallback == null) fallback = versionNumber
                val versionType = obj.get("version_type")?.takeIf { !it.isJsonNull }?.asString
                if (versionType.equals("release", ignoreCase = true)) {
                    return@runCatching versionNumber
                }
            }
            fallback
        }.getOrNull()
    }

    private fun parseSpigetVersion(body: String): String? {
        return runCatching {
            val obj = JsonParser.parseString(body).asJsonObject
            obj.get("name")?.takeIf { !it.isJsonNull }?.asString?.trim()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }

    private fun installedVersion(): String {
        return plugin.pluginMeta.version
    }

    companion object {
        const val DEFAULT_MODRINTH_ID = "rnYvADwE"
    }
}
