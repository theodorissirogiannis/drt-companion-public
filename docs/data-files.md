# DRT Companion: file formats

Covers: `src/main/java/com/drtheory/companion/core/io/`, `src/test/java/com/drtheory/companion/` · Checked against: 3.2.3

This is the one document of the formats of every file the mod writes. `FileInventoryTest` checks the table below against the
code: every class that writes a file and every file name written in the source must be listed here, and every number in the
Current column must be the one in the code. Capture rows are at `schema` **10** (`ModInfo.SCHEMA`). The per-file details of the debug, wiki, event and run files are in [data-files-rows.md](data-files-rows.md) and those of the map files in [data-files-map.md](data-files-map.md); versions, migrations, wipes and the capture row envelope are in [data-versions.md](data-versions.md).

## Where the files are

- `<.minecraft>/config/drtcompanion.json`: the settings. `<.minecraft>/config/drt-map-pack.zip`: a map pack (only read, by the maptools dev jar only). `<.minecraft>/config/drtcompanion/sounds/`: the player's own `.ogg` / `.wav` effects, see Custom sounds (only read).
- `<.minecraft>/drt-companion/` (the data folder; was `drt-telemetry/`, moved by `Rebrand`) has **one folder per module** since 3.2.0: `core/` (base files: `wipes.json`, `session.jsonl`, `migrations.json`, `diag/` ...), `capture/` (`runs.jsonl`, `runs/<runId>/`, `outside-runs/<day>/`), `map/` (`waypoints.json`, `observations/<world>/`, `live/<world>/`, `captures/` (legacy, unused), `export/`), `debug/<session>/`, `chat/<day>.jsonl` (the chat history, a top-level folder of its own), `hud/` (`tierlock.json`, `headhunter.json`, `state/` files of the parts folded into it), `augment/`, `orbing/`, `shopping/`, `protection/`, `qol/` (`deaths.json`), `dry/`, `statistics/`, `combat/`. A module keeps game data in its own `state/` and archived wipe lists in `archive/<wipe>/`. `upgrade.json` stays in the data root.
- The code asks `DataDirs.of(<module>)` (and `ModuleContext.dataDir()`) for a folder; `DataLayout` is the one table of which file lives where. The step `drtcompanion:core/data-layout` moved every older file once and left `MOVED-TO-3.2.0.txt` in the data root and each emptied old folder. The step `drtcompanion:core/chat-folder` moves `chat/` back out of the 3.2.0 test jars' `hud/chat/` (a day in both places is merged). Step `drtcompanion:core/hud-fold` moves the interim layout's refinery, event and channel folders into `hud/` and turns off the settings a switched-off module gated. Step `drtcompanion:core/capture-rename` moves `run/` to `capture/` (both holding files: left alone and logged, `capture/` is read), renames the config section `run` to `capture` (the `run` value wins) and every key or value naming `drtcompanion:run`; step `drtcompanion:core/qol-fold` (R6, Death became part of QoL) moves `death/` into `qol/` and carries the Death switch over. Step `core/slot-glow` (R10) copies two config keys to `qol.slotGlow` and `hud.chatChannelTag`. Step `drtcompanion:core/settings-refinery` copies `ui.refineryHud/refineryOres/refineryChat` to section `refinery`.
- The Owner column below is that module; Where is the place inside its folder (`folder` is the folder itself).

### Identity keys

There is one shared data folder for all Minecraft accounts and all servers (Q21): nothing is keyed by account.

- **Per-character keys** (`dry.json`, `finds.json`, `statistics.json`, `tierlock.json`, `headhunter.json`, `deaths.json`, the trinkets' `accountHash`) are `Identity.characterKey`: the account hash, plus a `-test` suffix on the test shards (NA-TEST, EU-TEST), which have their own characters. Main, subscriber and lobby keep the plain hash, so old files need no migration.
- **`server`** (every capture row) is the address the player typed in the server list (`ServerData.ip`, as typed, with a port only
  if the player typed one); `singleplayer` in a local world, `offline` before the client exists, `unknown` when there is none. No
  account key is stored.
- **`player`** (every capture row) is the in-game name of the account at that moment; `playerUuid` is written once, in the
  `session_start` row of `session.jsonl`. Per-account views can be built from these two later.
- **`session`** is a new UUID per world join, `seq` counts rows within it, `run` is the id of the active farming run
  (`run-yyyyMMdd-HHmmss`) or null.
- **World** keys are folder names (`andalucia`, `avalon-city`, `dungeon-<slug>`, `conquest-<slug>`, `village-<slug>`). They are frozen: a world
  folder is never renamed. The dungeon's (or the guild village's) own name is kept next to the folder in `name.txt`.
- **Markers** are keyed by their place; a point of interest by its `id`; a run by its `runId`.

## Files the mod writes

Writer and Reader are classes (simple names) in `com.drtheory.companion`. Version field: `version` is a top-level key written
first; `version + format` also writes the legacy `format` (see [data-versions.md](data-versions.md)); `schema` is the per-row field of a capture row;
`migrations.json` means the file is an array or an entry-keyed map and its version is recorded in `migrations.json`; `— (D3.4)` and
`— (D3.5)` mean the version is added by that step of the refactor plan, today the file has none.

<!-- inventory:start -->
| File | Owner | Where | Writer | Reader | Version field | Current | Notes |
|---|---|---|---|---|---|---|---|
| `drtcompanion.json` | — | `config/` | CompanionConfig | CompanionConfig | version | 5 | settings only since 3.1.3; the game data moved to `state/`, see Config and Game data |
| `drtcompanion-settings-<date>.json` | — | `config/` | CompanionConfig | CompanionConfig | version | 5 | Modules tab, Export settings: a copy of `drtcompanion.json` to share (`-2`, `-3` when the name is taken); Import reads any such file |
| `drtcompanion-settings-import.json` | — | `config/` | — | SettingsShare | — | — | put there by the player; read by Import when the system has no file dialog |
| `drtcompanion.json.before-import` | — | `config/` | CompanionConfig | CompanionConfig | version | 5 | the settings the last import replaced (one copy); Restore previous swaps it with the current settings |
| `drtelemetry.json` | — | `config/` (old name) | Rebrand | Rebrand | — | — | moved to `drtcompanion.json` once, only if that does not exist |
| `trinkets.json` | core | `state/` | StateFile | StateFile | version | 1 | game data: the worn trinket per kind; see Game data |
| `trinket-buffs.json` | core | `state/` | StateFile | StateFile | version | 1 | game data: each trinket's buff line, by name |
| `fish-buffs.json` | core | `state/` | StateFile | StateFile | version | 1 | game data: each fish's stats, by name and by name with its seconds |
| `joined-events.json` | hud | `state/` | StateFile | StateFile | version | 1 | game data: the rifts and gateways you joined, with the time each was joined |
| `cooldowns.json` | core | `state/` | StateFile | StateFile | version | 1 | game data: learned cooldown lengths, the potion count, the ability and jump key labels DR showed |
| `crossbows.json` | core | `state/` | StateFile | StateFile | version | 1 | game data: the bolts each crossbow holds, learned |
| `hearth.json` | core | `state/` | StateFile | StateFile | version | 1 | game data: when the Hearthstone's charges were spent |
| `player.json` | core | `state/` | StateFile | StateFile | version | 1 | game data: your alignment, the one-way hash of the account the trinkets belong to, and your skill tree per character |
| `augment-costs.json` | augment | `state/` | StateFile | StateFile | version | 1 | game data: the roll price DR showed, per tier and mythic level |
| `orbing.json` | orbing | `state/` | StateFile | StateFile | version | 1 | game data: the Enchanter's Reforge and Divinity minimums, the orbing planner's learned rolls and prices |
| `named-elites.json` | map | `state/` | StateFile | StateFile | version | 1 | game data: the named elites and their tiers (`elites`: "Name:tier") |
| `refinery.json` | hud | `state/` | StateFile | StateFile | version | 1 | game data: the orb refinements at the guild village refinery, yours and other players' (who, when they end, the last full time seen) and the ore stored there |
| `chat-channel.json` | hud | `state/` | StateFile | StateFile | version | 1 | game data: the chat channel typed messages go to by default (shown as a tag in the chat input) and the one before it |
| `migrations.json` | core | folder, other module folders, `observations/`, `observations/<world>/` | FolderVersions | FolderVersions | version | 2 | `files`: versions of the array and map files below (data folder); `steps`: the one-off fixes that ran, see [data-versions.md](data-versions.md) |
| `MOVED-TO-3.2.0.txt` | core | data root, `state/`, `runs/`, `outside-runs/`, `archive/` | DataLayoutStep | — | — | — | the note the 3.2.0 move leaves where files were moved from |
| `upgrade.json` | core | data root | UpgradeLog | UpgradeLog | version | 1 | the 3.2.0 upgrade: `steps` (step id to the time it ran), `backup` (the folder of this run's copy), `state` (`pending` or `done`) and `completed` (`"3.2.0"`, written after a launch that ran every step, showed the title screen and stopped cleanly); see Upgrade to 3.2.0 in [data-files-rows.md](data-files-rows.md) |
| `wipes.json` | core | folder | Wipes | Wipes, WipeMove | version | 1 | the wipes the player entered; see [data-versions.md](data-versions.md) |
| `archive-move.json` | core | folder | WipeMove | WipeMove | version | 1 | journal of an archive or restore in progress; deleted when it ends |
| `waypoints.json` | map | folder | WaypointBook | WaypointBook | migrations.json | 2 | top-level array; `keep` marks a permanent waypoint, `hidden` a hidden one |
| `wiki-elites.json` | core | folder | WorldCatalog | WorldCatalog | migrations.json | 1 | map: elite name to points; no longer recorded, emptied once by 3.1.2 |
| `deleted_runs.json` | capture | folder, `archive/<wipe>/` | RunStore, WipeMove | RunStore | migrations.json | 1 | map: run id to deletion time |
| `run_names.json` | capture | folder, `archive/<wipe>/` | RunStore, WipeMove | RunStore | migrations.json | 1 | map: run id to name |
| `shops_seen.json` | shopping | folder, `archive/<wipe>/` | ShopLog, ShopCleanUp, WipeMove | ShopLog | migrations.json | 1 | map: item key to last-seen time |
| `nbt_keys.json` | core | folder | KeyCensus | — | version | 1 | research: NBT key census, no reader |
| `session.jsonl` | core | folder | Session | — | schema | 10 | one `session_start` row per world join |
| `runs.jsonl` | capture | folder, `archive/<wipe>/` | RunTracker, WipeMove | RunStore | schema | 10 | one `run_summary` row per run |
| `run_current.json` | capture | folder | RunTracker | RunTracker | schema | 10 | the running run as a capture row, recovered after a crash |
| `items.jsonl` | capture | `runs/<id>/`, `outside-runs/<day>/` | Session | RunStore | schema | 10 | per-run capture |
| `snapshots.jsonl` | capture | `runs/<id>/`, `outside-runs/<day>/` | Session | RunStore | schema | 10 | per-run capture; items by reference (`ih` / `ref`, 3.1.3) |
| `kills.jsonl` | capture | `runs/<id>/`, `outside-runs/<day>/` | Session | RunStore | schema | 10 | per-run capture |
| `events.jsonl` | capture | `runs/<id>/`, `outside-runs/<day>/` | Session | RunStore | schema | 10 | per-run capture |
| `chat.jsonl` | capture | `runs/<id>/`, `outside-runs/<day>/` | Session | RunStore | schema | 10 | per-run capture |
| `dungeons.jsonl` | capture | `runs/<id>/`, `outside-runs/<day>/` | Session | RunStore | schema | 10 | per-run capture |
| `drops.jsonl` | capture | `runs/<id>/`, `outside-runs/<day>/` | Session | RunStore | schema | 10 | per-run capture |
| `session.json` | debug | `<session>/` | DebugSessions | DebugSessions | version | 1 | metadata of a debug session |
| `entities.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug module stream |
| `containers.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug module stream; items by reference (`ih` / `ref`) and `container_same` rows (3.1.3) |
| `hud.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug module stream |
| `actionbar.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug module stream |
| `particles.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug module stream |
| `channels.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug module stream |
| `perf.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug module stream |
| `dialogs.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug module stream |
| `displays.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug entities stream: display poses and boss nameplates ([details](data-files-rows.md#debug-sessions-2026-11-30)) |
| `player.jsonl` | debug | `<session>/` | DebugLogger | — | schema | 10 | Debug entities stream: own effects, dungeon keys and modifiers ([details](data-files-rows.md#debug-sessions-2026-11-30)) |
| `augments.jsonl` | augment | folder, `archive/<wipe>/` | AugmentLog, WipeMove | AugmentLog | `v` per row | 1 | player log, rows edited in place; Clean up removes rows by age or all (`JsonlPrune`) |
| `orbing.jsonl` | orbing | folder, `archive/<wipe>/` | OrbLog, WipeMove | OrbLog | `v` per row | 2 | player log, rows edited in place; Clean up removes rows by age or all (`JsonlPrune`) |
| `upgrades.jsonl` | capture | folder, `archive/<wipe>/` | UpgradeLog, WipeMove | UpgradeLog | `v` per row | 2 | player log, appended only; one row per enchant scroll or Orb of Chaos seen on an item (v2 adds `snbt` item snapshots; v1 rows are read as they are); `capture.trackUpgrades` switches it off |
| `profile.jsonl` | capture | folder | ProfileLog | ProfileLog | `v` per row | 1 | player log, appended only; one row per Profile menu page reading that differs from the last row of the same character and page: stat lines with their sources, skill nodes, trinket names (no guild name, no join date, [details](data-files-rows.md#profile-log)); written only with "Save runs to disk"; the Run browser's Clean up has "Empty the profile log" |
| `finds.json` | capture | folder | FindStore | FindStore | version | 1 | the last Item, Gem and Key Find breakdown read from the Profile menu per character, plus the armor slots and trinkets it names, see [data-files-rows.md](data-files-rows.md#find-anchor); state, written whatever "Save runs to disk" says (like `dry.json`) |
| `shops.jsonl` | shopping | folder, `archive/<wipe>/` | ShopLog, ShopCleanUp, WipeMove | ShopLog | `v` per row | 1 | player log, rows deleted in place; Clean up removes the items last seen before a cut-off, or all (their rows and `shops_seen.json` entries) |
| `shop_trades.jsonl` | shopping | folder, `archive/<wipe>/` | ShopTrades, WipeMove | ShopTrades | `v` per row | 1 | player log: what you bought in player shops and sold; Clean up removes rows by age or all (`JsonlPrune`) |
| `shop_places.json` | shopping | folder | ShopPlaceStore | ShopPlaceStore | version | 1 | where each shop is and what it is called |
| `shops_ignored.json` | shopping | folder | ShopIgnoreStore | ShopIgnoreStore | version | 1 |  |
| `shop_flags.json` | shopping | folder | ShopFlagStore | ShopFlagStore | version | 1 |  |
| `shop_markers.json` | shopping | folder | ShopMarkerStore | ShopMarkerStore | version + `v` per marker | 2 | markers of older builds are dropped, see [data-versions.md](data-versions.md) |
| `keys.json` | dungeon | folder | KeyStore | KeyStore | version | 1 | Dungeon (Beta): named keys, [details](data-files-rows.md#dungeon-keys) |
| `storage.json` | dungeon | folder | StorageStore | StorageStore | version | 1 | Dungeon: modifiers seen in storage, [details](data-files-rows.md#dungeon-keys) |
| `protected.json` | protection | folder | ProtectionStore | ProtectionStore | version | 1 |  |
| `tierlock.json` | hud | folder | TierLockStore | TierLockStore | version | 1 | what `/tierlock` told, per character, see Tierlock and chat history in [data-files-rows.md](data-files-rows.md) |
| `headhunter.json` | hud | folder | HeadhunterStore | HeadhunterStore | version | 1 | the last known Headhunter coins per character and guild tag, see Headhunter coins in [data-files-rows.md](data-files-rows.md) |
| `deaths.json` | qol | folder | DeathCounter | DeathCounter | version | 1 | how often each character died, for the "every tenth death" message, see Death messages in [data-files-rows.md](data-files-rows.md) |
| `dry.json` | dry | folder | DryStore, DryLive | DryStore | version | 1 | the Dry tab's counters per character: kills since the last drop, see Dry counters in [data-files-rows.md](data-files-rows.md) |
| `statistics.json` | statistics | folder | StatsStore | StatsStore | version | 1 | the Statistics module's own counts per character and drop table, see Statistics counts in [data-files-rows.md](data-files-rows.md#statistics-counts) |
| `export-<date>[-test].json` | statistics | `statistics/` | StatsExport | — | version | 1 | the counts the player saves with "Export my statistics" to send in (counts only, no character key, name or id), see Statistics export in [data-files-rows.md](data-files-rows.md#statistics-export) |
| `<day>.jsonl` | chat | folder | ChatHistory | ChatHistory | `v` per row | 1 | the main chat and the guild, party and messages sections of one local day, see Tierlock and chat history in [data-files-rows.md](data-files-rows.md) |
| `<launch>.jsonl` | core | `diag/` | DiagFile | — | version | 1 | diagnostics of one game launch (modular F2), see data-files-rows.md |
| `running.lock` | core | `diag/` | RunningLock | RunningLock | none | — | exists while the game runs; one left behind means the last launch did not stop cleanly (modular F3), see data-files-rows.md |
| `safe-mode.txt` | core | `diag/` | SafeMode | SafeMode | none | — | the one-launch flag of "Restart in safe mode": read and deleted at the next start (modular D4), see data-files-rows.md |
| `crash-streak.txt` | core | `diag/` | CrashStreak | CrashStreak | none | — | one number: launches in a row that ended in a crash; 2 offers safe mode (modular D4), see data-files-rows.md |
| `bisect.json` | core | `diag/` | BisectFile | BisectFile | none | — | the module search under way, so it survives restarts between its steps; deleted by Stop (modular D4), see data-files-rows.md |
| `report-<stamp>.zip` | core | `diag/reports/` | BugReport | — | none | — | the local bug report the player saves from Diagnostics (modular D2); the newest 5 are kept; nothing is uploaded, see data-files-rows.md |
| `summary.txt` | core | in the report zip | BugReport | — | none | — | versions, jar shape, module states, open issues, top failure groups of a bug report (scrubbed) |
| `config.json` | core | in the report zip | BugReport | — | none | — | the config with names, addresses and the server in its text values scrubbed |
| `debug-tail.txt` | core | in the report zip | BugReport | — | none | — | the last lines of the newest debug session, only when the Debug module is in the jar |
| `chat.txt` | core | in the report zip | BugReport | — | none | — | recent chat, only when "Include chat" is ticked in the preview (scrubbed) |
| `combat.jsonl` | combat | folder | CombatStore | CombatStore | `v` per row | 1 | Beta: PvE total per play session, boss fights and PvP fights, see Combat records |
| `chests.json` | map | `observations/<world>/` | ChestStore | ChestStore | version + format | 2 |  |
| `ponds.json` | map | `observations/<world>/` | PondStore | PondStore | version | 1 |  |
| `ores.json` | map | `observations/<world>/` | OreStore | OreStore | version + format | 5 | formats below 4 are dropped, see [data-versions.md](data-versions.md) |
| `spawns.json` | map | `observations/<world>/` | SpawnStore, SpawnCleanup | SpawnStore | version | 2 | loot slime areas are not recorded; the 3.1.2 clean-up removes the saved ones, see [data-versions.md](data-versions.md) |
| `elites.json` | map | `observations/<world>/` | EliteSpawns, SpawnCleanup | — | version | 2 | no longer written with points: the 3.1.2 clean-up empties it, see [data-versions.md](data-versions.md) |
| `npcs.json` | map | `observations/<world>/` | NpcStore | NpcStore | version | 2 |  |
| `pois.json` | map | `observations/<dungeon>/` | PoiStore | PoiStore | version | 2 | dungeon maps only |
| `beacons.json` | map | `observations/<conquest>/` | BeaconStore | BeaconStore | version | 1 | conquest maps only |
| `buildings.json` | map | `observations/<village>/` | VillageBuildingStore | VillageBuildingStore | version | 1 | guild village maps only; never exported |
| `regions-painted.json` | map | `observations/<world>/` | RegionPaintStore | RegionPaintStore | version + format | 2 |  |
| `regions-dev.json` | map | `observations/<world>/` | RegionDevStore | RegionDevStore | version + format | 2 | painted format plus the dev lists |
| `routes.json` | map | `observations/<world>/` | RouteStore | RouteStore | version | 1 | the routes drawn on the fullscreen map (3.1.2); never in a map pack or a capture |
| `regions-dev-ranges.json` | map | `observations/<world>/` | RegionRangeFeed | — | version | 1 | read by `scripts/map/bake_region_ranges.py`, not by the mod |
| `vault_keys.json` | map | `observations/<world>/` | VaultKeyObserver | VaultKeyStats | version + format | 1 | summary, rebuilt from the jsonl |
| `vault_keys.jsonl` | map | `observations/<world>/` | VaultKeyObserver | VaultKeyFiles | `v` per row | 1 | append-only player log |
| `regions.jsonl` | map | `observations/<world>/` | RegionLog, RegionRows | RegionGrid | schema | 10 | `RegionRows.purge` is the one edit |
| `spawns.jsonl` | map | `observations/<world>/` | SpawnObserver | — | schema | 10 |  |
| `fish.jsonl` | map | `observations/<world>/` | PondObserver | — | schema | 10 |  |
| `name.txt` | map | `observations/<dungeon>/` | DungeonWorlds | DungeonWorlds | — | — | the dungeon's real name (a village's guild name), one line |
| `regions-purged-2.done` | map | `observations/<world>/` | RegionRows | RegionRows | — | — | marker: the purge ran with rule set 2 |
| `hotzone_cleanup.done` | map | `observations/<world>/` | SpawnObserver, HotZoneCleanup | SpawnObserver | — | — | marker: the hot-zone cleanup ran |
| `vault_keys.replay.done` | map | `observations/` | ObsSteps | ObsSteps | — | — | marker: the vault-key replay is retired (old logs are no longer replayed); written once so an older jar does not replay |
| `scanned.bin` | map | `live/<world>/` | ScanStore | ScanStore | magic number | — | binary, gzip |
| `r.<rx>.<rz>.png` | map | `live/<world>/<layer>/` | TileStore | TileStore | — | — | binary, 512 x 512 RGBA |
| `drt-map-pack-<date>.zip` | maptools | `export/` | MapPackExporter | PackStore | pack.json | 1 | what Export writes |
| `samples.jsonl` | orbtools | `orbtools/` | SampleLog | SampleLog | `v` per row | — | maintainer tool: one row per orb a Sample run used, appended only |
| `rolls.jsonl` | droprates | `droprates/` | RollLog | RollLog | `version` per row | — | maintainer tool: one row per counted redraw of the drop-rate sampler and one per skipped one, appended only |
| `summary.json` | droprates | `droprates/` | RollLog | RollLog | `version` | — | maintainer tool: the counts per tier summed over the sampler's runs, rewritten when a run ends |
| `drt-map-pack.zip` | — | `config/` | — | PackStore | pack.json | 1 | the pack a maptools dev jar reads; the player jar ignores it |
| `<name>.ogg`, `<name>.wav` | — | `config/drtcompanion/sounds/` | — | ProcSounds | — | — | the player's own effect sounds (Settings, Effects); read-only, never written by the mod; see Custom sounds |
| `pack.json` | — | inside a pack | MapPackExporter | PackMeta | version + format | 1 |  |
| `pack-import.json` | map | folder | PackImport | PackImport | version | 1 | the map pack last imported (its version and creation time) |
<!-- inventory:end -->

## Conventions

- **Readable JSON (3.1.3).** Every `.json` the mod writes is indented with two spaces, one key per line; the readers parse the text and do not care. A `.jsonl` file is one record per line. Two kinds of
  `.json` are laid out differently on purpose: the big row lists `ores.json` and `npcs.json` are indented at the top level with **one compact line per row** (fully indented, `ores.json` would double in size: 553 KB to 1.1 MB for
  the owner's Andalucia file; with rows on a line it grows by 0.5 %), and `run_current.json` and the debug `session.json` stay compact: older jars read them as text (`run_current.json` is a capture row they copy into `runs.jsonl`;
  `session.json` is matched by a pattern for `"endedAt":<n>`), so indenting them would break a rollback.
- **Atomic write.** A file the mod rewrites is written to `<name>.atomic-<n>.tmp` in the same folder and moved over the old one, so a
  crash leaves the old file or the new one. A temp file older than a day is removed the next time the folder is written to.
- **`<name>.bad-<epoch ms>`.** A file that exists but cannot be read or parsed is moved here and logged once, before anything writes
  there; the mod then starts with the empty value (the config is not saved after a parse failure).
- **`<name>.bak`.** The old copy of a file the mod rewrites in another shape: reclassified chests, rejected rows (`chests.json`,
  `npcs.json`), the `regions.jsonl` purge. Replaced each time.
- **`<name>.pre-3.1.2.bak`.** The file as it was before the 3.1.2 spawn clean-up changed it (`spawns.json`, `elites.json`, `wiki-elites.json`),
  kept **once** and never replaced; the clean-up changes nothing when the copy cannot be made.
- **`<name>.pre-3.1.2-events.bak`.** `spawns.json` as it was before the second 3.1.2 spawn clean-up (the rift and gateway spawns), kept **once**, never replaced. **`<name>.pre-3.1.2-events2.bak`** is the same for generation 2 of that clean-up (also the Rift Minions and Titans, the Infernal Imps and Witches, and the pack mobs beside them), kept once as well; the generation 1 copy stays.
- **`<name>.v<N>.bak`.** The file as it was in version `N`, kept **once** by the first load of a file that is older than the
  current version or has no `version` yet. An existing `.v<N>.bak` is never replaced. Nothing is discarded silently: a
  migration that drops rows says so in the log and the old file is the backup.
- **A file from a newer jar** (`version` above what this jar writes) is read as far as it can be, kept once as `<name>.v<N>.bak`
  with `N` its own version, and **not written** for the rest of the session (logged once): writing it would put the lower version
  over keys this jar does not know. Edits meanwhile stay in memory. For `drtcompanion.json` the player is also told once per session (a toast and one chat line).
- **`*.done` markers.** `regions-purged-2.done`, `hotzone_cleanup.done` (in a world's observation folder) and `vault_keys.replay.done`
  (in `map/observations/`) record that a one-off fix ran; an older jar checks only them, so they are kept and still written (a count).
- **Binary files.** `scanned.bin` (gzip: int magic `0x44525453`, int count, then per chunk a `long` packed chunk and a `long`
  mask; no version, the magic is the check) and the tile PNGs (`r.<rx>.<rz>.png`, 512 x 512 RGBA, 1 px per block, alpha 0 =
  unseen). Written through the same atomic write.
- **Map pack contents** are read through the same versions as the live files, in memory, each by its own `version` (a zip without `pack.json` is accepted). A pack is never rewritten.

## Size of the data folder and smaller logs

The size limits (D3.7, Q20) and the smaller logs of 3.1.3 batch F are in [data-files-rows.md](data-files-rows.md#size-of-the-data-folder-d37-q20).

## Custom sounds

`config/drtcompanion/sounds/` is a folder the player makes and fills with `.ogg` (Ogg Vorbis, mono or stereo) or `.wav` files (PCM, A-law or mu-law, 8 to 24 bit, mono or stereo). Each of the four effect sounds (Item Find, Gem Find, Key Find, Loot Buff) has a setting holding a file name (`effects.soundFileItemFind`, `soundFileGemFind`, `soundFileKeyFind`, `soundFileLootBuff`; empty = the bundled sound), chosen in Settings, Effects, by clicking the row (right-click goes back). The format is read from the file's first bytes, not its name. A missing, misnamed or broken file plays the bundled sound and logs one warning per file name. The volume is the game's Master slider times its Players slider. The folder is never written by the mod, so a wipe or a clean-up leaves it alone.

## Config

`config/drtcompanion.json` is one object of sections (`capture`, `ui`, `effects`, `runs`, `modules`, `map`, `augment`, `orbing`, `shopping`,
`protection`, `hud_layout`, `hud_layout_custom`, `hud_offsets`, `namedElites`, ...) holding the typed settings of `Settings` (a missing key gets its default). `version` is the first key (a file without one is version 0: the load steps it to 1 and keeps the old file once as
`drtcompanion.json.v0.bak`). Step 0 to 1: the old `map["markers.ov_pending"]` switch, when off and the leaf unset, also sets
`map["markers.chests.pending"]` (the old key stays). Step 1 to 2: the minimap anchor; step 2 to 3: the HUD offsets (both below); step 3 to 4: the Procs tab became Effects, so every `procs.*` value is copied to `effects.*` (a value already under `effects` wins) and `procs` is removed. A fresh
config is written at version 4; one with a higher `version` is read, kept as `drtcompanion.json.v<N>.bak` and not written this session.
**Module switches (3.2.0).** `modules."drtcompanion:<id>": {"enabled": …}`, a missing entry is the default (on, Debug off). Step `drtcompanion:core/modules-map` converted the old booleans (`chats` to `drtcompanion:hud/chat_feed`, the rest to `drtcompanion:<same>`; a non-boolean dropped; `capture.debugLogging` on without a Debug switch turned Debug on). No reader for the old keys; 3.2.1 drops the step.
`Rebrand` runs before the load. Only the player's choices are written to it since 3.1.3: what the mod learns or observes is in the `state/` folders of the modules
(next section). Left in the file as the last older jar wrote them, and no longer written: `namedElites`, `trinkets`, `trinketBuffs`, `fishBuffs`,
`joinedEvents`, `cooldowns`, `crossbowMagazine`, `hearth`, `player`, `augment["cost.*"]`, `orbing["reforgeMin"/"divinityMin"]` (the load never deletes a key, so an
older jar still finds them). Also left alone: `orbing["reforgePrice"/"divinityPrice"]` (no code reads them), `augment["rollCost"]` (the fallback price, read only).
Settings that look like state and stay: `ui.changelogSeen` (last version whose Changelog opened by itself), `ui.welcomeSeen` (last version whose Welcome page was shown or skipped; the menu key opens the Runs tab once both match the running version), the one-off markers `ui.keysNumpad`, `ui.keysCompanion`, `ui.keysHearth2` and `hud_offsets["<id>.settle"]` / `["minimap.legacyAnchor"]`, and `profXpMax` is gone (the load removes the section; a 3.0.0 jar learns it again).

## Game data (3.1.3)

`drt-companion/<module>/state/<name>.json` (`core`, `hud`, `augment`, `orbing`, `map`) holds what the mod learned or observed, one file per kind, each `{"version": 1, ...}` with the keys directly in the object
(`StateFile`; reading never writes; a change writes the file at once; a file of a newer version is read and never written, as everywhere). Until 3.1.2 these were sections of the config.

| File | Keys | Was in the config |
|---|---|---|
| `trinkets.json` | `amulet`, `ring`, `gloves`, `lure`, `relic`: the worn trinket, empty when none | `trinkets` |
| `trinket-buffs.json` | trinket name to its buff line | `trinketBuffs` |
| `fish-buffs.json` | `<fish>` and `<fish>\|<seconds>` to the stats last seen | `fishBuffs` |
| `joined-events.json` | `<kind>\|<near>` to the time in ms you joined a rift or gateway, empty once left | `joinedEvents` |
| `cooldowns.json` | learned lengths in ms by name (`potion_health`, `dash`; the framed ability / artifact slot per item sprite, `ability@<sprite>`, with `name@<sprite>` the name chat gave it; without a sprite id, per what started the cycle, `ability@Divine Protection`, `artifact@Smite`; the plain `ability` / `artifact` keys are the fallback for a cycle with no length of its own), `potionMax`, `bolts`, `abilityKey` / `jumpKey` (the labels DR's HUD showed) | `cooldowns` |
| `crossbows.json` | `byName`: "crossbow name=bolts;..." | `crossbowMagazine` |
| `hearth.json` | `spent`: comma-separated times (ms) of the Hearthstone uses that are still recharging | `hearth` |
| `player.json` | `alignment`; `accountHash` (8 bytes of a SHA-256 of the account UUID in hex, never the UUID: a new hash clears `trinkets.json` once, a missing one changes nothing); `skilltree.<character>.<Tree>.<node>` = `level|max|current` and `skilltree.<character>` = the class tree (the skill tree as last read, per class tree, [hud-abilities.md](modules/hud-abilities.md)) | `player` |
| `augment-costs.json` | `<tier>.<mythic>` to the roll price DR showed for that kind of item; `helper.augment` `{cur, items}`: the Augment page's target sets (`t`, `m`, `active`) of the items last in the smith, by dupe id, 20 at most (`AugmentHelperState`) | `augment["cost.<tier>.<mythic>"]` |
| `orbing.json` | `reforgeMin`, `divinityMin`: the minimum percent the guild Enchanter sold you (also the two Settings > Orbing rows); the orbing planner's `planner.rolls.<KIND>` / `planner.seen.<KIND>.<type>` (watched Alteration rolls that refine the type weights), `planner.imprint.<tier>.<RARITY>` (imprint price per click, from the Enchanter page or the player) and `planner.price.<what>.<tier>` (the player's own orb / ore prices; `PlannerState`); the helper pages' remembered setup (`HelperStore`, `PlannerSession`, `AutoImprint`): `helper.page` `{type, set, limit}`, `helper.rules.<dupe>\|<TYPE>` (target sets of one item on Reforge or Divinity; `helper.ruleKeys` lists them, 40 at most), `helper.queue` (the marked items `[{d, n}]`), `helper.planner` `{on, imprint, affixes, mode, kind, wanted}` and `helper.imprint` `{target, cap}` | `orbing["reforgeMin"/"divinityMin"]` |
| `named-elites.json` | `elites`: "Name:tier" strings, the built-in list when the file is new | `namedElites` |
| `refinery.json` | new in 3.1.3, not in the config. Per orb kind `divinity.` / `reforge.`: `who` (the refiner's name, whoever uses the slot; empty in files of before 3.1.3 batch R, read as your own), `phase` ("running" / "ready", empty when nothing is refining), `end` (ms epoch, empty when only the start is known), `exact` (1 when the end came from the screen), `full` (ms, the last "Refinement Time" the idle item showed; 0 is "Instant"). `cycle`: seconds of one smelting cycle ("Ore processing speed: N+"). Per ore `ore.<Name>.`: `n`, `max`, `at` (ms of the last snapshot), `series` (the snapshots since the last deposit / withdrawal / click: "n0\|cycleMs\|m:first:last,..."), `end` (ms, the estimated time the stored ore is smelted), `exact`. `bakery.restockAt`: ms epoch of the bakery restock, empty when none | none |
| `chat-channel.json` | new in 3.1.3, not in the config. `current` and `previous`: "LOCAL", "GLOBAL", "GUILD" or "PARTY"; absent means local. Written when DR's system lines change the channel ("You are now talking in GLOBAL chat.", "Messages will now be sent to party chat by default.", "Guild chat: true" and their way back) | none |

**What `joinedEvents` and `crossbowMagazine` are (3.1.3 C2).** `joined-events.json`: a rift tear or an infernal gateway you joined, as `"Rift Tear|Ember Pass"` to the
time you joined; the Objectives card, its timer and its waypoint use it, so they survive a relog or a game restart for 90 minutes (`WorldEvents`); a value of `""` means
you left or it closed. `crossbows.json`: how many bolts each crossbow holds, learned by name the first time the HUD sees it charged (an Arbalest holds 3, a Light
Crossbow 1), so the bolt counter is right before you shoot (`CrossbowHud`).

**Migration (once, at the first launch of 3.1.3).** `CompanionConfig.load` opens the state folder (`GameState.open`). When `migrations.json` has no step `state-from-config`: the config
is first kept as `drtcompanion.json.pre-3.1.3.bak` (once, never replaced; with no backup nothing is copied and the next launch tries again), then each section above is
copied into its state file, only into a file that does not exist yet (step 1), and those keys are then removed from the config (step 2; the whole sections, and only `augment.cost.*`, `orbing.reforgeMin` and `orbing.divinityMin` of the shared ones; every other setting stays). The steps are recorded in `migrations.json` (`steps`: `state-from-config` 2), so a state file you delete is not filled from
the config again, and a config that was moved by the first 3.1.3 builds (step 1) is cleaned once, after its backup exists. A config that could not be read is kept aside and copies nothing (the step is not recorded). **Rollback:** an older jar finds the game data only in the backup `drtcompanion.json.pre-3.1.3.bak` (copy it back over the config; what 3.1.3 learned afterwards is only in `state/`). Before the folder is known (tests), the files live in memory and are written when it is bound.

**Minimap anchor (version 2).** Up to 3.0.0 the minimap's default spot sat below the run stats panel when that panel reached into its column,
and `hud_offsets` `minimap.x` / `minimap.y` are relative to it; from version 2 the default is the fixed top-right corner
(`MiniMapLayout.anchor`). The old spot depends on the panel's size on screen, so the step only leaves `hud_offsets["minimap.legacyAnchor"] = 1`.
On its first frames the minimap adds the old spot's distance (`MiniMapLayout.legacyShiftY`) to `minimap.y` and sets the marker to 0, in one
write (after 3 s without the panel the offset stays and the marker is cleared). Rollback: the 3.0.0 jar keeps both (`RollbackTest`) but adds its own
stats-panel push, so the minimap sits lower again.

**HUD offsets (version 3).** The timed buffs are their own element `buffs` (the step copies the frame's offset and scale to `buffs.*`). Every element is kept on screen when it draws; the screen size is not in the file, so the step
only leaves `hud_offsets["<id>.settle"] = 1` for each element with a non-zero offset, and its first draw (`UiLayout.settle`, which the UI host's `HudLayoutStore` writes) adds the shift that
brings it inside to `<id>.x/.y` and clears the marker ([modules/hud.md](modules/hud.md)). Rollback: 3.0.0 keeps the new keys (`RollbackTest`).

`hud_layout_custom` (the "Custom" HUD layout) is one boolean per switch, keyed `SECTION` or `SECTION.cell` (the first dot splits a cell id).
`hud_layout` (the switches in use) has the same keys and `ui.hudPreset` names the active preset; each is a `Setting` of the run module (`DashboardSettings`, `feature/capture/dashboard`). The stored shape is unchanged and the config's `version` covers it. The fixed HUD presets are Java code (`DashboardPresets`).

## Files without a section below

Formats of the files that the sections further down do not describe (all object files start with `version`):

- `migrations.json`: see [data-versions.md](data-versions.md). `waypoints.json`: `[{name, tier, x, y?, z, world?, kind?, keep?, hidden?}]`; `kind` is `"death"` on the last death's waypoint (map.md); `keep: true` marks a permanent waypoint, `hidden: true` a hidden one (map.md).
- With the setting "Save runs to disk" (`capture.saveToDisk`, on by default) off, capture writes none of the files of its folder: the per-run and day logs, `runs.jsonl`, `run_current.json`, `upgrades.jsonl`, `profile.jsonl` and the automatic `run_names.json` entries (`finds.json` is state the Item, Gem and Key Find tracking needs for the next session, so it is still written) (the map's observation files follow it too). Files already there stay.
- `deleted_runs.json`: `{"<runId>": <deleted at ms>}`. `run_names.json`: `{"<runId>": "<name>"}`. `runs.jsonl` stays append-only; deleted ids are hidden by `deleted_runs.json`.
- `run_current.json`: one compact capture row, `event: run_summary`, `endReason: in_progress`, rewritten while a run is active; at
  the next launch it is appended to `runs.jsonl` as `unclean_shutdown` (or the run is resumed within `runResumeMinutes`).
- `session.jsonl`: `event: session_start` rows (see Events). `nbt_keys.json`: `{version, itemsSampled, paths: {"<nbt path>": {count, types[], kinds[], examples[]}}}`.
- `augments.jsonl` (JSONL, no `schema`): `event: roll` `{t, item, type, tier, mythic, cost, targets{row: min}, must[], rolled{}, hit, manual?}` (`manual: true` on a roll made with DR's own Augment button: empty targets, `cost` as DR charged; 3.0.0 ignores the key) and
  `event: run` `{t, item, targets, must[], rolls, gems, result, sets, name?}`.
- `orbing.jsonl` (JSONL, no `schema`): `event: run` `{t, item, orb, mode?, plan?, sets, used, min, chance, expected, result, metSet, name?, snbt?, rolls?}` (`snbt`, v2: the marked item's stored tag at the run's end, for the Runs row's tooltip; `rolls`: the run's last 500 roll lines, oldest first, as the side log shows them with colour codes and a check on a hit; absent on older rows and on runs without lines); `mode: "planner"` marks a Planner run (its `orb` is REFORGE; the tab labels it "Planner" and leaves it out of the per-orb totals). `plan` (optional, planner runs only) is the plan mode whose policy ran, `CHEAPEST` or `CHANCE`: `expected` is the mean Alteration + Augmentation + Nullification orbs of that policy's estimate and `chance` its success share with the orbs held at the start (not the unbudgeted share). Absent on older rows.
- `upgrades.jsonl` (JSONL, `v: 2`): `{v, t, id, kind: enchant|chaos, item (dr:type), tier, rarity, target?, prot, outcome, level, improve?, detail?, snbt?, mythic?}`. `mythic` (int, no `v` bump) is `dr:mythic` of the item before the attempt (0 normal, 1 or 2 mythic); a row without it is inferred on reading (see [orbing.md](modules/orbing.md)) or unknown. `id` is the item's dupe id and the time (unique per attempt, so folders merge by it). Enchant rows: `target` is the plus level the scroll aimed at (the level before, plus one), `outcome` is `success` (`level` = the new level), `saved` (a protection scroll was used up, `prot` true) or `destroyed`. Chaos rows (no `target`): `outcome` `chaos_improved` (`improve`: DR's results `plus_three_enchants` (older rows: `plus_nine`, read as the same), `one_more_line`, `all_max`, `plus_five_levels`, `transcend` (a mythic becomes red; older rows: `transmute`, read as the same), `augment_all` (a red mythic item: every stat line gains an augment bonus; older rows recorded it as `other` with the lines in `detail`, and a detail with a bonus on every line reads as `augment_all`), or `other` with the changed stat lines in `detail`; a v1 row's `more_stats`/`same_stats`/`fewer_stats` read as `other`) or `chaos_destroyed`. New successful enchants save the resulting stack in `snbt`. Destroyed items save the pre-attempt stack when available. `ItemSnbt.encode` stores the whole item so Enchanting and Orbing can show the icon and tooltip; rows written before 2026-12-26 evening hold only DR's custom data (`ItemRecord.snbt`), which cannot be decoded into an item, so they show no icon. Rows below +4 are recorded and left out of the +4 to +8 table. An item that left the inventory counts only with a failure line or a used Orb of Chaos within 2 s, so a moved or dropped item is no attempt.
- `shops.jsonl` (JSONL, no `schema`): `{e: item|gone, t, owner, slot, name, cat, tier, rarity?, sub?, chaotic?, transcended?, transmuted?,
  cooked?, elite?, price, count, uid?, kind, key, snbt?, dup?, lvl?, gkind?}` (3.1.2 adds `dup` = duplicated, `lvl` = `dr:level` and `gkind` = the gear kind
  from the item id, written only when set; a row without them has them read from its `snbt`, so no version step; the 3.0.0 jar ignores them; a stored `BOW` in `sub` or `gkind`, and in a flag's `kinds` / `subtypes`, reads as `CROSSBOW`). `chaotic` reads as "Chaosed".
  `shop_trades.jsonl` (JSONL, `v` per row): `{v: 1, e: buy|sell, t, item, count, price, peer?, shop?, snbt?}`: `price` is the total in gems; `peer` is the shop's owner for a buy
  and the buyer for a sale; `shop` is the shop's name; `snbt` is the bought stack. `shop_places.json`: `{version: 1, places: [{owner, world, name?, x, y, z, seen}]}`, one per owner
  and dimension (the chest's top centre; `name` is the nameplate's first line).
  `shops_seen.json`: `{"<key>": <last seen ms>}`. `shops_ignored.json`: `{version, keys: [...]}`.
- `shop_flags.json`: `{version, flags: [{category, tiers?, rarities?, subtypes?, variant?, fishVariants?, cooking?, maxPrice?, kinds?, minLevel?, maxLevel?, marks?}]}`
  (3.1.2: `kinds` are gear kinds, `marks` any of CHAOSED, DUPLICATED, TRANSMUTED, TRANSCENDED; the 3.0.0 jar ignores them and so matches more).
  `shop_markers.json`: `{version: 2, markers: [{v: 2, owner, world, x, y, z, time, items: [<SNBT>], marked?, shopName?}]}` (`marked` = a shop marked in the Shops tab, shown until it is opened). `protected.json`: `{version, items: [{dupe, name, snbt?}]}`.
- `map/observations/<dungeon>/pois.json`: `{version: 2, pois: [{id, name, note?, x, y, z, created}], deleted: [id]}`; `deleted` are tombstones so a pack's copy is not
  merged back. `name.txt`: the dungeon's name and a newline.
- `map/observations/<conquest>/beacons.json`: `{version: 1, beacons: [{x, y, z, rgb, active, seen}]}`.
- `map/observations/<village>/buildings.json`: `{version: 1, buildings: [{name, npc, x, y, z}]}`, one row per building name (DR's name, e.g. `Weaponsmith`; one per spot for a building that can stand more than once, e.g. two `Lumber Yard` rows): the position of the best-ranked key NPC of that building seen in the village (`assets/drtcompanion/map/village-buildings.json` ranks them). The village's tiles are `map/live/village-<slug>/<layer>/r.<x>.<z>.png` like any world's. A village world (`village-<slug>`, the guild named by the region tab) is local to the player: it is left out of every map pack export (`MapWorld.isExportable`). No migration yet (version 1); a later format change adds a step like the other observation files.
- `map/observations/<world>/npcs.json`: compact `{version: 2, world, npcs: [{name, role, x, y, z, subRegion?, id?, subRegionId?}]}`, one NPC per line.
- `regions-dev.json`: the `regions-painted.json` format plus `dev: true`, `disabled: [key]`, `attrs: {key: {kind, alignment?, layer}}`,
  `names: [{area, areaId?, subregion?, subregionId?}]` (names added with "+ New") and `reviews: {key: {status, fingerprint?, note?}}`.
  `regions-dev-ranges.json`: `{version: 1, ranges: {"area|sub": [[tier, lo, hi], ...]}}`, enabled ranges only; the bake script reads it.
- `debug/<session>/channels.jsonl`: `event: channel` `{id, count, first?}`: custom payload channels, counted per 10 s window.
  `dialogs.jsonl`: `event: dialog` (`type`, `title`, the dialog as JSON), `dialog_clear`, `dialog_click` (`action: custom|command`, `id`,
  `payload` / `command`, `screen`), `dialog_screen` (`screen`, `title`, `width`, `height`, widgets).
- `map/captures/<world>/<ts>/capture.json`: legacy, written by builds before the modular 3.2.0 and no longer written or read (see the map pack section of data-files-map.md).

## Combat records (3.1.1, Beta; fields added in 3.1.2)

`combat.jsonl` in the data folder: one row per record, written on a background thread, never rewritten except by the join-time prune. A row is
`{"v": 1, "id", "kind": "pve" | "boss" | "dummy" | "pvp", "name", "session", "start", "end", "dealt", "taken", "procs", "est", "heal", "opps"}` and, since 3.1.2,
`"kinds"`, `"kprocs"`, `"ail"`, `"heals"` and `"combatMs"`, and since the combat rework `"env"`, `"phits"` and `"pcombo"`, and since 3.2.3 `"shake"` (Shake It Off clears by ailment, `{"total": ms of ailment removed, "count"}`; written only when not empty) and `"rites"` (Death Rites procs, `{"grasp": {"total": ms taken off Death's Grasp, "count"}}`; written only when not empty) and `"holy"` (Holy Blessing's estimated doubled heals by heal source, `{"total": extra HP, "count"}`; written only when not empty) (all optional: an older row has none and reads with them
empty; the row version stays 1):
- `kind`: `pve` is all damage to and from mobs of one play session (join to disconnect, bosses not in it); `boss` is one boss fight (a fixed
  boss of the world's map table or a named elite with an enemy card); `dummy` (combat rework) is one fight on a training dummy ("… DPS Dummy", not in the PvE total); `pvp` is one fight
  against one player. A boss, dummy or PvP fight ends after 15 s
  without damage to or from that name; the next hit starts another record.
- `id`: `pve-<session>`, `boss-<start>-<name>`, `dummy-<start>-<name>`, `pvp-<start>-<name>`. A record grows, so its row is written again with the same `id` (the PvE
  total every 30 s while it changes and when the session ends, a fight when it ends); the last row of an `id` wins.
- `session`, `start`, `end`: epoch ms (the session is the time of its first combat event).
- `dealt`, `taken`: `{total, hits, biggest, crits, critSum, plainHits, plainSum}`; crit hits are the ones with the crit mark. 3.1.2 adds `samples`
  (up to 128 hit amounts spread over the whole fight, for the median) to `dealt`, to `taken` and to each `kinds` entry. `dealt` is "All": main
  weapon, crossbow and abilities (Thorns and Reflect are in `kinds` only). Damage taken from the environment is in `env`, not in `taken`.
- `procs`: counts by key (`out.crit`, `out.execute`, `out.shatter`, `out.cleave`, `out.scorch`, `out.purify`, `out.shock`, `out.void`, `out.poison`,
  `out.glow`, `out.crush` ..., `in.execute` ... `in.crit`, `my.dodge|block|reflect`, `opp.dodge|block|reflect`), counted from DR's notices and,
  when the notice is off, from the proc's sound. `out.crit` is crits rolled (the notice, also for a crit that was dodged or blocked); crits landed
  are `dealt.crits`. `out.accuracy` is no longer counted (DR broadcasts nothing for it); older rows may have it.
- `est`: estimated totals over the record: `scorch`, `strength`, `shock`, `void` (extra damage), `purify` (lost), `resistance` (prevented);
  since 3.1.2 `poison` (your regeneration blocked) and `chill` (lost to a player's chill); since the combat rework `crit`, `execute`, `shatter`,
  `cleave`, `crush` (their share of what each hit gained), `poisonOpp`, `chillOpp` and `purifyOpp` (what your poison, chill and purify did to
  the opponent). Rules: [combat.md](modules/combat.md), Estimates.
- `heal`: `{total, count}` of potion healing (the potion entry of `heals`).
- `opps`: per opponent name (mob or player) `{dealt, taken, procs?, kprocs?}` in the same shapes (at most 200 names). A mob's name is without DR's element
  mark (`Thieving Slime`); the menu drops it from older test-jar rows. Its `dealt` includes your Thorns and Reflect on it.
- `kinds` (3.1.2): your damage by what dealt it, `{"main": {side}, "crossbow": {side}, "ability": {side}, "ability:<name>": {side}, "thorns": {side},
  "reflect": {side}}` with the side shape above and `samples`. Since the combat rework: `crossbow` is a hit one of your bolts landed with (removed
  next to an entity), `ability` a hit DR marks `✾` (and `ability:<name>` the artifact in hand), `thorns` / `reflect` the lines that name them; any
  other hit is `main` ([combat.md](modules/combat.md), Weapon kinds).
- `kprocs` (3.1.2): your procs by that kind, `{"main.out.crit": 3, "crossbow.out.crit": 1}`; abilities have none. Also per opponent.
- `ail` (3.1.2): damage of your hits on a target while it was afflicted, `{"scorch": {"total", "count"}, "main.scorch": {..}, "crossbow.scorch": {..}}`
  for scorch, poison, shock and void: since the combat rework from the icons on the target's name plate (per entity), else 8 s from
  your notice on that entity. `purify` and `chill` are, since the combat rework, the damage a purified or chilled attacker dealt you; older rows
  have your hits on such targets there.
- `heals` (3.1.2): health received by source, `{"regen" | "lifesteal" | "ally" | "potion" | "other": {"total", "count"}}`, from DR's `+N HP (<source>)` lines.
- `combatMs` (3.1.2): milliseconds in combat (gaps between events up to 10 s since the combat rework, 8 s before; a second for each start); the
  per-second numbers of the menu divide by it.
- `env` (combat rework): damage taken from the environment by source, `{"FALL": {side}, "LAVA": {side}, ...}` (DR names them in capitals).
- `phits` (combat rework): the damage of hits by the damage proc they carried, `{"out.crit": {side}, "out.execute": {side}, "out.shatter",
  "out.cleave", "out.crush", "out.plain": {side}, "in.crit": {side}, "in.plain": {side}}`. Your hit is on the line of every damage proc matched to
  it (within 150 ms; a crit is the `✦` mark) and on `out.plain` (a normal hit) when none came; a hit taken is `in.crit` or `in.plain`.
- `pcombo`: each hit you dealt once, by weapon and its exact combination, `{"main.crit+crush@scorch": {side}, "crossbow.plain": {side}}`
  (`CombatTracker.comboOf`; effects `@scorch`, `@strength`, `@scorch+strength`).

On join, records whose `end` is older than 7 days are deleted (and the rows an `id`'s later row replaced are dropped) unless Settings -> HUD ->
"Keep combat records (Beta)" (`ui.combatKeep`) is on. A row that does not parse is dropped by that prune and skipped when reading. A jar without
this feature ignores the file. The file is private data on the player's machine.
