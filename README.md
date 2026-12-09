# OmniCraft

OmniCraft is a Paper and Folia crafting station plugin for RPG and survival servers by SalyVn. It provides category-based Chest GUIs, multi-step recursive AutoCraft, live timed crafting queues with ActionBar progress, server-side anti-dupe transactions, MMOItems and AdvancedEnchantments hooks, Vault economy checks, PlaceholderAPI conditions, and an in-game admin recipe editor.

## Downloads and Compatibility

Pre-built release JARs are published on [Modrinth](https://modrinth.com/plugin/rnYvADwE) and stored in `dist/`:

| JAR | Server Line | Java Runtime |
| --- | --- | --- |
| `dist/OmniCraft-legacy.jar` | Paper / Purpur / Folia 1.20.4 to 1.21.11 | Java 21 |
| `dist/OmniCraft-26.jar` | Paper 26.1.x | Java 25 |

## Installation

1. Drop the matching JAR into your server `plugins/` directory.
2. Start the server once to generate `config.yml`, `messages.yml`, and starter recipes under `plugins/OmniCraft/category/`.
3. Customize categories, recipes, messages, and queue settings in YAML or via `/oc browse`.
4. Run `/oc validate` and `/oc reload` to apply changes without restarting.

Optional soft dependencies: MMOItems, MythicLib, AdvancedEnchantments, Vault, PlaceholderAPI, AuraSkills, OmniGemStone, OmniEnchants, OmniTooltips, OmniMinMax, OmniDelta, OmniSet, OmniLore, OmniModifier, OmniPopupPickup, OmniTotalStats.

## Commands

| Command | Permission | Description |
| --- | --- | --- |
| `/omnicraft`, `/oc`, `/ocraft`, `/craft` | `omnicraft.use` | Open the main crafting menu |
| `/oc open <category>` | Category permission or `omnicraft.use` | Open a specific crafting category |
| `/oc queue` | `omnicraft.use` | Open the live Crafting Queue GUI for active and ready timed crafts |
| `/oc search <keyword>` | `omnicraft.use` | Search permitted categories by recipe name, ID, category, or ingredient |
| `/oc search <category> <keyword>` | `omnicraft.use` | Search recipes inside one specific category |
| `/oc version` | `omnicraft.use` | Show installed version, platform line, and Modrinth update status |
| `/oc autocraft <category:recipe> [amount]` | `omnicraft.auto-craft` | Queue an online-only recursive AutoCraft run |
| `/oc autocraft-plan <category:recipe> [amount]` | `omnicraft.auto-craft` | Preview recursive AutoCraft steps without consuming items |
| `/oc autocraft-status` | `omnicraft.auto-craft` | Inspect the active AutoCraft run |
| `/oc autocraft-resume` | `omnicraft.auto-craft` | Resume a paused AutoCraft run after restart |
| `/oc autocraft-cancel` | `omnicraft.auto-craft` | Cancel the active AutoCraft run |
| `/oc browse` | `omnicraft.admin` | Open the in-game admin recipe browser and editor |
| `/oc settings` | `omnicraft.settings` | Open the global plugin settings GUI |
| `/oc reload` | `omnicraft.reload` | Reload configs, messages, and recipes |
| `/oc validate` | `omnicraft.validate` | Validate loaded categories, recipes, and hooks |
| `/oc debug recipe <id>` | `omnicraft.debug` | Dry-run requirement and ingredient checks for a recipe |
| `/oc export <category>` | `omnicraft.admin` | Export a category directory to a zip archive |
| `/oc import <category> <file.zip>` | `omnicraft.admin` | Import a validated category archive |

## Key Features

- **Category and Search Menus**: Clean Chest GUIs with live Recipe Filter cycling (`ALL` -> `CRAFTABLE NOW` -> `FAVORITES`), missing ingredient counts in lore, source hints, and global `/oc search <keyword>`.
- **Live Crafting Queue and ActionBar Ticker**: Timed recipes stream live ASCII progress bars to the player ActionBar (`queue.actionbar-progress: true`) and appear inside `/oc queue` with remaining seconds, 1-click claim for completed jobs (`queue.manual-claim: true`), and safe right-click cancellation.
- **Recursive AutoCraft and 1-Click Plan Preview**: Inventory-first recursive crafting with deterministic source priority, cycle/depth caps, per-node revalidation, and 1-click preview inside the recipe GUI (preview button or Shift+Right-Click) without consuming items.
- **Starter Crafting Chains Included**: Ships with 3 default categories (`weapons`, `armor`, `relics`) and 7 ready-to-use recipes demonstrating multi-step AutoCraft (`refined_steel_ingot` -> `steel_sword` -> `sunforged_greatsword`, `refined_steel_ingot` -> `tempered_plate` -> `aegis_chestplate`, and `ember_core` -> `phoenix_charm`).
- **In-Game Admin Recipe Editor**: Create, edit, toggle, and delete recipes directly in-game with cursor placement, Vanilla and MMOItems item browsers, amount controls, craft-time toggles, and atomic YAML saves.
- **Anti-Dupe Transaction Safety**: Server-side locks, click throttling, TPS guardrails, full inventory rollback on failure, creative/spectator blocking, and GUI click hardening.
- **RPG Ecosystem Hooks**: Native MMOItems matching/output, AdvancedEnchantments `KEEP` / `DESTROY` / `EXTRACT` policies, Vault money checks, PlaceholderAPI conditions, AuraSkills level gates and XP rewards, Fast Craft permission/placeholder multipliers, critical crafts, byproducts, and quality rolls.
- **Async Update Checker**: Non-blocking startup check against Modrinth API v2 (`rnYvADwE`) and optional Spiget API v2, with configurable admin join notices and `/oc version`.

## Configuration Highlights

```yaml
update-checker:
  enabled: true
  modrinth-project-id: "rnYvADwE"
  spigot-resource-id: 0
  notify-admins-on-join: true

queue:
  actionbar-progress: true
  manual-claim: true
  progress-bar-length: 10
  max-ready-jobs: 14
```

Category permissions use the `permission` field in `config.yml`. Leaving a category or recipe `permission` blank defaults to `omnicraft.use`.

## Building from Source

Requires Java 21 (for `omnicraft-core` and `omnicraft-paper-legacy`) and Java 25 (for `omnicraft-paper-26`):

```bash
./gradlew test assemble --no-daemon -Dorg.gradle.jvmargs="-Xmx1024m -XX:MaxMetaspaceSize=384m"
```

## Project Layout

| Path | Purpose |
| --- | --- |
| `omnicraft-core` | Pure Kotlin recipe models, matchers, locks, AutoCraft planner, SemVer, and calculators |
| `omnicraft-paper-legacy` | Paper 1.20.4 to 1.21.11 plugin implementation and default resources |
| `omnicraft-paper-26` | Paper 26.1.x plugin entrypoint module |
| `dist` | Built release JARs |
| `docs` | Static documentation site |

## License

MIT License. See [LICENSE](LICENSE).
