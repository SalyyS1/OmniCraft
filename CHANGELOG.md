# Changelog

All notable changes to OmniCraft are documented here.

## [Unreleased]

### Fixed

- Menu protection now works on Paper 1.20.4 and 1.20.6. Clicks, drags and drops failed with an `IncompatibleClassChangeError` before they were cancelled, so players could take the preview items out of the menus.
- Custom items placed from the cursor in the recipe editor keep their full data. Outputs no longer lose enchantments, model data, colours and other plugins' data, and a custom ingredient no longer accepts every item of the same material. Recipes saved earlier behave as before, and AutoCraft still uses them as the source of a custom ingredient when they produce that item; place the item again to save it exactly. `/oc validate` reports saved items that cannot be read.
- AutoCraft and its plan preview now recognise MMOItems and uid items by their identity, like a normal craft does. Before, an ingredient picked in the MMOItems browser was reported as missing while the player held it, or was crafted again.
- `data/usage.yml` no longer grows forever. Crafts of recipes without a daily or weekly limit are not written to it any more, and counters of past days and weeks are removed on start and when the day changes. Counts for the current day and week are kept. If you add a limit to a recipe that had none, it counts crafts from that moment.
- On Folia, players crafting at the same time in different regions can no longer damage or overwrite each other's usage limits, pending refunds, pending AuraSkills XP, AutoCraft queues or favorites.

## [1.0.0] - 2026-12-08

### Added

- Added live Crafting Queue GUI (`/oc queue`) showing active timed jobs with ASCII progress bars, remaining seconds, active AutoCraft steps, 1-click claim for completed timed crafts, and safe right-click cancellation.
- Added configurable ActionBar progress ticker for active timed crafts (`queue.actionbar-progress`, `queue.manual-claim`, `queue.progress-bar-length`).
- Added unified Recipe Filter toggle cycling `ALL` -> `CRAFTABLE NOW` -> `FAVORITES`, plus missing ingredient counts and craftable quantities directly in recipe lore.
- Added global `/oc search <keyword>` live filtered GUI matching recipe display names, IDs, categories, output items, and ingredients (while retaining `/oc search <category> <keyword>`).
- Added in-GUI 1-click AutoCraft Plan Preview (preview slot in recipe view and Shift+Right-Click on recipes/output) running `AutoCraftPlanner` without consuming resources.
- Added `/oc autocraft-plan <category:recipe> [amount]` to preview recursive AutoCraft steps from chat without creating a queue.
- Added non-blocking async `UpdateCheckerService` querying Modrinth API v2 (`rnYvADwE`) and optional Spiget API v2, notifying admins on join, and wiring into `/oc version`.
- Added default showcase categories (`weapons`, `armor`, `relics`) with 7 starter recipes including multi-step AutoCraft chains (`refined_steel_ingot` -> `steel_sword` -> `sunforged_greatsword`, `refined_steel_ingot` -> `tempered_plate` -> `aegis_chestplate`, `ember_core` -> `phoenix_charm`).
- Added Gradle publishing integration (`com.modrinth.minotaur` and `me.modmuss50.mod-publish-plugin`), GitHub Actions release and Modrinth description sync workflows, and MIT `LICENSE`.
- Added unit tests for `SemVer` parsing/comparison, `ProgressBar` rendering, output-capacity reservation, AutoCraft planning, and player lock cleanup.

### Changed

- Bumped plugin release version to `1.0.0` across `build.gradle.kts`, `omnicraft-paper-legacy`, and `omnicraft-paper-26`.
- Category permissions use the configured category node when present; blank or absent category permissions fall back to `omnicraft.use`.
- Craft transactions and AutoCraft nodes revalidate base, category, and AutoCraft permissions before committing work.
- Player GUI filters, favorites, delete mode, click throttles, active craft jobs, and unclaimed ready entries are cleared safely on logout.
- Paper 26 metadata declares AutoCraft permissions and soft dependencies consistently with the legacy module.
- Removed the unused `anti-dupe.lock-timeout-ms` configuration option.

### Fixed

- Output-capacity checks no longer reserve critical, byproduct, or quality stacks when their configured chance is zero.
- Category and recipe file operations stay strictly inside the configured data directories.
- Recipe archive imports reject unsafe archive paths and zip entries.
- Stale GUI interactions are rejected after permission changes.
