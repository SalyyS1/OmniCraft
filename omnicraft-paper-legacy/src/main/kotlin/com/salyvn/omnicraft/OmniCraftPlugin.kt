package com.salyvn.omnicraft

import com.salyvn.omnicraft.command.OmniCraftCommand
import com.salyvn.omnicraft.config.ConfigService
import com.salyvn.omnicraft.craft.AuditService
import com.salyvn.omnicraft.craft.AutoCraftQueueRepository
import com.salyvn.omnicraft.craft.CraftQueueService
import com.salyvn.omnicraft.craft.CraftService
import com.salyvn.omnicraft.craft.PendingAuraXpService
import com.salyvn.omnicraft.craft.PendingRefundService
import com.salyvn.omnicraft.craft.UsageService
import com.salyvn.omnicraft.gui.GuiListener
import com.salyvn.omnicraft.gui.MenuService
import com.salyvn.omnicraft.hook.HookService
import com.salyvn.omnicraft.hook.UpdateCheckerService
import com.salyvn.omnicraft.item.ItemAdapter
import org.bukkit.plugin.java.JavaPlugin

open class OmniCraftPlugin : JavaPlugin() {
    open val platformLine: String = "paper-legacy"

    lateinit var configService: ConfigService
        private set
    lateinit var craftService: CraftService
        private set
    lateinit var menuService: MenuService
        private set
    lateinit var hooks: HookService
        private set
    lateinit var usageService: UsageService
        private set
    lateinit var auditService: AuditService
        private set
    lateinit var pendingRefunds: PendingRefundService
        private set
    lateinit var pendingAuraXp: PendingAuraXpService
        private set
    lateinit var craftQueueService: CraftQueueService
        private set
    lateinit var craftQueueRepository: AutoCraftQueueRepository
        private set
    lateinit var updateChecker: UpdateCheckerService
        private set

    override fun onEnable() {
        saveDefaultConfig()
        saveDefaultResources()

        configService = ConfigService(this)
        configService.reload()
        hooks = HookService(this)
        ItemAdapter.hooks = hooks
        usageService = UsageService(this)
        usageService.load()
        auditService = AuditService(this)
        pendingRefunds = PendingRefundService(this, hooks)
        pendingRefunds.load()
        pendingAuraXp = PendingAuraXpService(this, hooks)
        pendingAuraXp.load()
        server.globalRegionScheduler.runAtFixedRate(this, { _ ->
            pendingRefunds.retryOnlinePlayers()
            pendingAuraXp.retryOnlinePlayers()
        }, 20L * 60, 20L * 60)
        craftService = CraftService(this, configService, hooks, usageService, auditService)
        craftQueueRepository = AutoCraftQueueRepository(this)
        val abandoned = craftQueueRepository.recoverInterruptedRuns()
        if (abandoned > 0) logger.warning("Quarantined $abandoned interrupted AutoCraft queue(s) after restart")
        craftQueueService = CraftQueueService(this, configService, craftService, craftQueueRepository)
        menuService = MenuService(this, configService, craftService, hooks)
        craftService.onJobUpdated = { playerId -> menuService.refreshQueueIfOpen(playerId) }

        updateChecker = UpdateCheckerService(this)
        updateChecker.checkAsync()

        val command = OmniCraftCommand(this, configService, menuService, craftService)
        listOf("omnicraft", "oc", "ocraft", "craft").forEach { name ->
            getCommand(name)?.setExecutor(command)
            getCommand(name)?.tabCompleter = command
        }

        server.pluginManager.registerEvents(GuiListener(this, menuService, craftService), this)
        logHookStatus()
        logger.info("OmniCraft v${pluginMeta.version} enabled on $platformLine")
    }

    override fun onDisable() {
        if (::craftQueueService.isInitialized) craftQueueService.shutdown()
        if (::craftService.isInitialized) craftService.shutdown()
        logger.info("OmniCraft disabled")
    }

    fun reloadAll() {
        cancelActiveCrafting("cancelled on reload")
        reloadConfig()
        configService.reload()
        if (::updateChecker.isInitialized) updateChecker.checkAsync()
    }

    fun cancelActiveCrafting(reason: String) {
        if (::craftQueueService.isInitialized) craftQueueService.cancelAll(reason)
        if (::craftService.isInitialized) craftService.cancelAll()
    }

    private fun saveDefaultResources() {
        val defaults = listOf(
            "messages.yml",
            "category/weapons/refined_steel_ingot.yml",
            "category/weapons/steel_sword.yml",
            "category/weapons/sunforged_greatsword.yml",
            "category/armor/tempered_plate.yml",
            "category/armor/aegis_chestplate.yml",
            "category/relics/ember_core.yml",
            "category/relics/phoenix_charm.yml"
        )
        for (resource in defaults) {
            if (!dataFolder.resolve(resource).exists()) {
                saveResource(resource, false)
            }
        }
    }

    private fun logHookStatus() {
        val hooks = listOf(
            "MMOItems", "MythicLib", "AdvancedEnchantments", "Vault",
            "PlaceholderAPI", "AuraSkills", "OmniGemStone", "OmniEnchants", "OmniTooltips",
            "OmniMinMax", "OmniDelta", "OmniSet", "OmniLore", "OmniModifier",
            "OmniPopupPickup", "OmniTotalStats"
        )
        val status = hooks.joinToString(", ") {
            "$it=${server.pluginManager.isPluginEnabled(it)}"
        }
        logger.info("Hooks: $status")
    }
}
