# Debug module

Covers: `src/debug/` · Checked against: 3.2.3

Debug capture (off by default) and its session folders. Source: the capture engine in `src/debug` (`feature.debug`); the stream switches `platform.debug.DebugStreams`, the session folders `platform.debug.DebugStore` and their files `core.diag.debug` (`DebugSessions`, `DebugPrune`, `SessionWriter`) stay in the core, so the Settings Debug tab lists and prunes sessions with the module off or absent. The player's summary is in the [README](../../README.md#modules).

## Debug module
**As a `DrtModule`.** `feature.debug.DebugDrtModule` (`drtcompanion:debug`, `SESSION`, off by default) is a carved module (`src/debug`, B7). It registers the capture tick `debug-logger` (order 110), its input rows (particles, sounds, dialogs, plugin channels, the polled sidebar, tab header, boss bars and containers; skipped while it is off), the dialog screen hook and the channel sink; the boss bars are described through the `platform.hudtext.BarDescriber` service `Features.init` provides. `app.Wiring` installs the stream gates (`debug-channels`, `DebugStreams.install`), `SessionHost` flushes and `CoreContributions` keeps the exit hook (`DebugStore.end`) that ends the session whatever the module's state, so a module switched on later works and a session open when it is switched off still gets its end time at exit. The mod has no debug key mapping, so nothing of it is missing from Controls.

Settings has a **Debug** tab with the module switch (`modules."drtcompanion:debug".enabled`, off by default) and one switch per capture stream (`debug.<key>`, all on by default). It is **independent of runs and of the Telemetry
(capture) switch**: it needs the module, at least one stream and a world. Off, nothing is captured; the stream switches keep their values. Other features never name the Debug module: each stream is a `core.diag` channel (`Channels.X`, id `drtcompanion:<module>/<name>`: `debug/{entities,containers,hud,dialogs,particles,sounds,channels}`, `run/{action_bar,probes}`, `map/perf`, `hud/events`) and a producer asks `Channels.X.on()` (module + stream + world) and hands the row to `Channels.X.write(ChannelRow…)`. `DebugStreams.install()` (an `app.Wiring` step) installs the gates and the module the sink; without the module a write is dropped.

| stream | key | file / rows | what the stream is |
|---|---|---|---|
| Entities | `debug.entities` | `entities.jsonl` | every entity within `capture.debugRadius` (default 48, 8-256, a stepper in the tab) |
| Containers | `debug.containers` | `displays.jsonl` | with the entities switch, within 32 blocks, 10 Hz: `display_pose` (item display position and transformation: translation, left / right rotation, scale; changes of 0.01 or more), `display_gone`, `nameplate` (text of a text display riding a living entity, with its glyphs above U+E000 as hex) |
| `player.jsonl` | with the entities switch: your own effects (`effect_start` / `effect_change` on a new amplifier / `effect_end`) every tick, and Dungeon Key / modifier items in your inventory (`dr_item` with full lore and data when the slot changes, `dr_item_gone`) every second |
| `containers.jsonl` | every container screen with all slots |
| Scoreboard, tab list, boss bars | `debug.hud` | `hud.jsonl` | the three HUD sources, when they change |
| Action bar | `debug.actionBar` | `actionbar.jsonl` | action-bar lines |
| Dialogs | `debug.dialogs` | `dialogs.jsonl` | server dialogs, their widgets and the buttons sent (`DialogCapture`) |
| Particles | `debug.particles` | `particles.jsonl`, `particle` rows | server particles |
| Sounds | `debug.sounds` | `particles.jsonl`, `sound` rows | server sounds |
| Vault and chest probes | `debug.probes` | `particles.jsonl`, `vault_particle`, `chest_probe`, `chest_state`, `fish_variant` rows | research rows for the vault and chest typing and the fish table |
| Plugin channels | `debug.channels` | `channels.jsonl` | one row per channel id per 10 s |
| Map performance | `debug.perf` | `perf.jsonl` | per-subsystem timings; also the timing line on the map screen |
| Mod events | `debug.events` | `hud.jsonl`, rows of other features | `crossbow` (off-hand), `hot_zone`, `map_click`, `unknown_ore_block`, spawn checks |

**HUD sources.** The debug logger does not poll: `HudPoller` (a client tick entry shared with the event watch) dispatches the sidebar, tab header and boss bars when they change, and the HUD stream's handlers write them as before (`DebugRows` still skips a row equal to its last).

**Sessions.** One **session folder** `drt-companion/debug/<yyyy-MM-dd_HH-mm-ss>/` is created by the first row any stream writes (a module on with every stream off, or a quiet moment, makes no folder). It ends when no stream is on any more, on disconnect or on game exit; a run starting or ending never splits it (rows keep their `run` field). `session.json` has the start / end time, server, player and mod version. The tab lists the sessions (start, duration, size, newest first) with a two-click delete; the running one can't be deleted. The HUD pill shows `● DBG` while a stream is on.

**Retention** (works with the module off too): `capture.debugPruneAuto` (delete sessions older than `capture.debugKeepDays`, 7 by default, when the game starts) and the "delete older than N days" button. All of it is in `DebugPrune`.

**Size cap and compression** (3.1.3 batch F, details in [data-files.md](../data-files.md#size-of-the-data-folder-and-smaller-logs)): `capture.debugMaxMb` (default 2048, 0 = no cap, a stepper in the Debug tab) deletes the oldest closed sessions while all sessions together are over it, at game start and when a session ends (never the open one, never the newest); `capture.compressLogs` (default on) compresses closed `.jsonl` files older than two days under `debug/` and `outside-runs/` to `.jsonl.gz` at game start, on a low-priority thread. `containers.jsonl` stores each item once (`ih` / `ref`) and writes a short `container_same` row when a screen is opened again unchanged.

**Migration.** The 3.1.2 single switch `capture.debugLogging` stays in the file and is kept equal to the module switch (a rollback reads what you chose). The 3.2.0 step `drtcompanion:core/modules-map` gives a config with no Debug switch and `capture.debugLogging: true` the Debug module on once (the streams default on, so capture is what it was); one with it off, or a fresh one, starts with the module off. After that the old key is only written, never read.

**Readers.** Every file read goes through `core.io.Jsonl`, which opens `x.jsonl` or `x.jsonl.gz` under the plain name. Only `VaultKeyReplay` (one-time replay of old logs into the vault-key rows) reads `debug/*/entities.jsonl`, to find where a killed mob was first seen; a missing folder or file just means fewer first-seen points. No feature needs a debug stream to work. Offline scripts (`scripts/map`) read session folders and take what they find.

### Files
| file | contents |
|------|----------|
| `entities.jsonl` | every entity within `debugRadius` (48): `entity_seen` / `entity_changed` (name, custom name, health in 10 % steps, equipment with item data, text displays, item displays, dropped items) / `entity_gone` (died / removed / out of range); tropical fish also carry `pattern`, `baseColor`, `patternColor`. Also, from the packets: `projectile_spawn` / `projectile_gone` (every arrow, bolt, trident, fireball … within the radius: `owner`, `mine`, position, `speed`, velocity at spawn; at removal `flightMs` and the living entity nearest to where it ended, `nearId` / `nearUuid` / `nearType` / `nearName` / `nearDist`, within 4 blocks) and `animate` (an entity animation: `action` 0 swing, 3 off-hand swing, 4 crit sparks, 5 magic crit sparks …; the client never gets its own swings) |
| `containers.jsonl` | every container screen you open (chests, bank, shops, NPC menus): title + all slots with item data (an item's full data once per file, then `{"ref","count"}`), re-dumped when contents change; a screen opened again unchanged is a short `container_same` row |
| `hud.jsonl` | sidebar scoreboard, tab-list header / footer, boss bars (with your `px` / `py` / `pz`) — whenever they change |
| `actionbar.jsonl` | action-bar lines (normally ignored), consecutive duplicates skipped |
| `particles.jsonl` | server particles (type, position, count), one row per type + block every 2 s |
| `channels.jsonl` | plugin channels: one `channel` row per custom-payload id per 10 s with a `count` (ids only — no contents, size unknown because the client discards plugin payloads); the server's `minecraft:register` / `c:register` show up as ordinary ids |
Chat and titles are already in `chat.jsonl`. Config keys: `modules."drtcompanion:debug"`, `debug.*`, `capture.debugRadius`, `capture.debugPruneAuto`, `capture.debugKeepDays`, `capture.debugMaxMb`, `capture.compressLogs`, and the legacy `capture.debugLogging`.

## Settings (modular U2b2)

The debug module owns the capture radius (`DebugSettings.DEBUG_RADIUS`, section `debug`, was `capture.debugRadius`); the module owns the whole Debug tab (`DebugSettings.page()`: stream switches, entity radius, session age, size cap, compress, the prune button); the prune button's measuring and deleting state is `platform.debug.DebugDisk`. `DEBUG_LOGGING` stays in the core settings on the allow-list of `ModuleSettingsU2b2Test`: the module switch mirrors it so a 3.1.2 jar reads the same file.
