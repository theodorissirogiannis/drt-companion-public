# Architecture

Covers: `src/main/java/com/drtheory/companion/`, `src/test/java/com/drtheory/companion/arch/` · Checked against: 3.2.3

The mod is one Gradle module, `com.drtheory.companion`, in five layers. What the core offers, and what belongs in it, is in [core.md](core.md). The public API is the source set `src/api` (`api.v0`, `api.DrtApi`, `api.Status`, and `core.id`, which the API uses; main sees it, it sees only Minecraft and the loader; dump in `api/drtcompanion-api.txt`, see [build.md](build.md)). A module carved out of `src/main` (so far `channel`, `src/channel/java/.../feature/channel`) is a source set of the same module: it sees main, main never sees it (main reaches it through the `drtcompanion:module` entrypoint and the `ModuleContext.chat()` hooks), the jar holds both, and the package names do not change. `ArchitectureTest` scans the carved classes too. `src/test/.../arch/ArchitectureTest` and `StateRulesTest`
(both part of `./gradlew build`) enforce the rules below; a failing rule is a design error: move the class down, or inject it from
`app`. Nothing is frozen.

```
com.drtheory.companion
├── app/            entry point, the feature list (Features), HUD / input / chat tables, session host, key actions
│   ├── menu/       menu shell: welcome, changelog, patch notes, module menus, settings, wiki host, HUD editor
│   └── hud/        HUD elements that read several features
├── platform/       Minecraft adapters
│   ├── input/      typed raw input records + one ordered dispatcher (Inputs)
│   ├── dialog/     smith dialog helpers
│   ├── hudtext/    DR HUD font decoding (DrHudText) and the panel / plate / bar parse rules (parse/)
│   ├── item/       DR item data (ItemRecord, DrItem, DrTags)
│   ├── session/    Session: the world / run state and its writers; `PlayerState` (alignment, trinkets, buffs, XP), `Identity` (`accountHash`), `SessionLocation` (region tab and player-bar location), `PartyStatus` (the parsed party / objectives panel); the core's `DrBarsReader.tick` publishes the last two
│   ├── text/       Component to legacy-code text (Legacy), LangBridge (the game language for core.io.Lang)
│   └── mixin/      thin mixins, listed in drtcompanion.mixins.json
├── core/           pure Java, no net.minecraft: config, io (AtomicFiles, JsonStore, Gsons, BundledJson, Lang), text, skills (`SkillTree`, `Passives`, `SkillCatalog`: the bundled copy of DR's skill trees that every module reads), domain (Tier, Rarity, ids; `domain.world`: the world catalog `WorldCatalog`, `WikiLevels`, `WikiRanges`)
├── ui/             widget toolkit and Theme (the palette); knows no feature
├── hud/            HUD framework: HostLayout (the bound host's layout, the core's one path to it), HudVisibility, PanelsLayout, plus the base-owned pieces `RecentHits`, `EffectLog`, `NbtTooltip`, `UpgradePreview`, the DPS / combat state (`DpsMeter`, `CombatLive`, `CombatLines`, `ProfessionXp`, `DrSlots`, `ObjectiveToggles`, `RiftTitan`: parse and fields, no drawing) and `hud/chat` (`ChatFeed`, `ChatFrame`); base only
└── feature/        one package per feature
    run (with parse)   debug   map (atlas, markers, obs, view)   hud (with parse)   wiki
    augment   orbing   shopping   protection   death   dry   statistics   combat
```

A feature has up to three parts: a `model` (pure), trackers and stores (the Minecraft side) and views (screens, HUD elements). Each
feature's translators from raw input to domain values sit in its `parse` package; the DR chat translators (`ChatRules`, `DungeonRules`, `WorldRules` and the rest) are in `core.chat.parse`, reading a Minecraft-free `core.chat.DrLine`.

The colour tokens and themes, the UI host contract and the renderer ratchet are in [ui-contract.md](ui-contract.md).

## Performance for modules (modular D3)
`core.diag.Perf` (Minecraft-free) times work by key: two `nanoTime` reads, a few atomic adds and one histogram bucket, no allocation. A module makes its own keys once (`Perf.key("map", "surface")`, written as `surface` in `perf.jsonl`; the map's are in `MapPerfKeys`) and wraps work with `long t = Perf.start(); ...; Perf.end(KEY, t);`. The host times every contribution on its own, with no module code: each tick entry (`tick:<id>`), HUD element (`hud:<id>`), input row (`input:<type>/<id>`) and fact subscriber (`fact:<type>/<id>`); each also opens a Minecraft profiler zone `drtcompanion:<owner>/<id>` (`Perf.begin/finish`; `Features.init` hands `Perf` the profiler, so the core stays Minecraft-free). While someone measures (Diagnostics "Measure performance", or the Debug perf stream) `PerfWindow` closes a window every 10 s; the Diagnostics tab lists the top 10 contributions by p95 and by ms/s with the suggested budgets (1 ms per tick contribution, 0.25 ms p95 per HUD element), the bug report summary the top 5 by p95. Budgets are shown, never enforced.

## Rules

| # | Rule | Test |
|---|---|---|
| 1 | No cycles between `feature.<x>` slices. A feature reaches another only downward through public classes, or through a list `app` builds. | `noCyclesBetweenFeatures` |
| 2 | `core..` and `feature..model..` import nothing from `net.minecraft..` or `com.mojang..`. | `coreAndModelsAreMinecraftFree` |
| 2b | `core` depends on nothing above it (`feature`, `ui`, `hud`, `platform`, `app`). | `coreDependsOnNothingAbove` |
| 2c | `platform` (adapters and mixins) depends on `core` only (not `ui`, `hud`, `feature`, `app`). The mixins reach the features through `platform.GameHooks`, which `app` installs. | `platformDependsOnlyOnCore` |
| 3 | Nothing outside `platform.mixin` depends on it, except the classes of the top-level `platform` package (the adapters that wrap the accessors and invokers). | `nothingDependsOnMixins` |
| 4 | `ui` does not depend on `feature` or `app`. | `uiDoesNotDependOnFeatures` |
| 4b | `hud` (the HUD framework beside `ui`) does not depend on `feature` or `app`. | `hudDependsOnBaseOnly` |
| 2d | `api` depends on `core.id` only (no game, feature, app or other core package). | `apiDependsOnIdOnly` |
| 2e | No `feature` depends on `app.host`. | `featuresDoNotKnowTheHost` |
| 2f | Only `app` (and `platform.mixin`) depends on Fabric's event, screen, message, networking, key-mapping, item, HUD and resource-loader APIs. | `onlyTheHostRegistersFabricEvents` |
| 5 | Nothing outside `app` depends on `app`. | `nothingOutsideAppDependsOnApp` |
| 5b | Only `app` starts features: no class outside `app` calls `init`, `register` or `preload` of another feature. | `onlyAppStartsFeatures` |
| 6 | No public mutable state: a non-final static field and a static array field are private (accessors only). | `StateRulesTest` |
| 7 | The feature-edge ratchet: every direct `feature.<x>` to `feature.<y>` dependency is listed in `src/test/resources/arch/feature-edges.txt` (`x -> y`). A new edge fails; so does a listed edge that is gone (delete it: the list only shrinks). The target is an empty list. | `featureEdgesOnlyShrink` |

`./gradlew stateGuard` adds the SpotBugs side of rule 6: it fails on any `MS_*` / `PA_*` finding (live-service accessors are listed in
`gradle/spotbugs-exclude.xml` for `MS_EXPOSE_REP`). A feature forgets its world on disconnect through `ctx.lifecycle().onReset` (the official ones: `app/CoreContributions`).

## The public API and the module host (`api.v0`, `app.host`)

`api.v0` is the mod's public API (experimental until a stable version): `DrtModule` (`descriptor()`, `register(ModuleContext)`),
`ModuleDescriptor` (id, name key, stage, API range, `requires`, `uses`, default-enabled, activation), `ModuleContext` (the module id and
`services()`: `provide(type, impl)` and `ref(type)`) and `ServiceRef.find()` (null while the provider is not active). It depends on
`core.id` and the client types a HUD element draws with (`GuiGraphicsExtractor`, `DeltaTracker`), never on the app or a feature (rule 2d). `ModuleContext.ticks().every(id, [order, gate,] Runnable)` (gate `TickGate`: NONE, SAMPLING, EVERY_200) and
`inputs().row(type, InputPhase, id, boundary, InputFailure, Predicate)` (B4a): a module's row on a `platform.input` record type, added by `app.host.InputRows` to the dispatcher `InputTable` builds (`Hooks.register` attaches them after the build); phases run in `InputPhase` order and, inside a phase, the host's rows first and then the modules' in registration order, so the order of the table does not depend on which module registered when; `InputFailure.CANCEL` rows fail closed and survive their module's crash (`removeOwner` keeps them), `PASS` rows are removed with it. `chat().onLine(id, listener)` (B8b) is the every-line variant of `onSystemLine` (chat and system lines that are not the action bar, called first). A module's places on the map go through `platform.map.MapPlaces` (B8a; the shopping module provides its marked shops, `app.ExtraPlaces` hands them to `Waypoints.extra` while it is active), and a module that must read its files again after a wipe restore sets a hook in `core.wipe.WipeReloads` (the shop log), which the Settings wipe code fires. A module block the host draws goes through a service: `platform.hudtext.ObjectivesEntry` (B4b; the refinery provides it, `HudDrtModule` binds `PanelsHud` to its `ServiceRef`, nothing is drawn while no active module provides it). Module texts are lang fragments: `src/<module>/lang/en_us.json`, merged with main's file into the jar's one `lang/en_us.json` by `mergeLang`. `facts().subscribe(Class<F>, id, Consumer<F>)` (B5): a module's subscriber of a `api.v0.fact` type, added by `app.host.FactRows` after the host's subscribers of the same type (modules in registration order), owner-tracked like the rows. `lifecycle().onReset / onStop(id, Runnable)` (H2; bodies are `Runnable`s). A module never calls Fabric's HUD registry and has no HUD element API: it contributes to the UI host (`ui().contribute`); `ModuleContext.hud()`, `HudElementSpec` and `HudRender` were removed in C6d6a (the API was never released). `screens().afterInit(id, ScreenHook)` (H4): the hook gets the screen and a `ScreenInputs` (`allowClick/Release/Drag/Scroll/Key/Char`, `afterKey`, `onRemove`); `keys().mapping(id, translationKey, defaultKey, Runnable)`; `lifecycle().onResourceReload(id, Consumer<ResourceManager>)`. A module never registers a Fabric event (rule 2f).

Screens, keys and reloads (H4): `app.host.ScreenHooks` is the one `ScreenEvents.AFTER_INIT` listener (`FabricScreens`); it calls every active owner's hook in registration order, and the inputs a hook registers are guarded (`hook:screen:<id>`) and answer neutrally (`true`: the screen handles the input) while the owner is not active or after a failure. `KeyRegistry` registers each declared mapping with Fabric at once (`FabricKeys`; category `drtcompanion:main`, translation keys and defaults pinned by `KeyActionsTest`), because Fabric takes mappings only at start; each tick it drains every mapping's clicks and runs the action of the active owners' keys (`hook:key:<id>`), so a disabled module's key stays in Controls and does nothing. `ResourceReloads` registers listeners as `drtcompanion:<id>` (`FabricResources`). Game exit still goes through `FabricHost.installLifecycle` and `lifecycle().onStop`; `ScreenHooksTest`, `KeyRegistryTest` cover the dispatch.

HUD phases (`app.host.HudPhases`, C6d6a): `HudTable.register` adds one Fabric layer per phase of `HudPhase.ORDER` (`frame`, `world_overlay`, `panels`, `foreground`, `chat_top`) with `addLast` (after vanilla's layers, in phase order); the 11 replaced vanilla elements stay in `HudTable.REPLACED`. `HudPhases.draw` draws the core's own vanilla chat in `chat_top` (under `HudGuard`, only while a host is bound) and then runs the tail, the UI host's overlay draw of that phase. A frame allocates nothing. `HudTableTest` pins the replaced elements.

Contributions (`app.host.Contributions`, owner-tracked like services): ticks run in ascending `order` (ties keep registration order; a module's
default is 1000, after every official entry), resets and stops in registration order. An id is unique across modules (a second throws and
crashes that module); a CRASHED or UNSATISFIED module's contributions are removed, a disabled one registers nothing. Each tick body runs under
`Guard` (`tick:<id>`); a reset or stop hook that throws is logged and the rest still run. The official features register through the core owner
in `app/CoreContributions`, at order 10, 20, 30, ... (`STEP` 10, so a module can slot between two), and with an optional shared perf timer (`Perf.Key`, host-internal, not in the API; the id of a key such as `map/region_log`).
`Features` keeps `INIT`, the tick loop (gates, shared perf groups) and the Fabric hooks; `FeaturesTest` / `FeaturesResetTest` pin the tick and reset order.

`app.host.ModuleHost` finds the `drtcompanion:module` entrypoints (none is official yet) at client init, after `DiagWiring` and before
the rest of `Features.init`, and logs one `core.diag` line per module. Lifecycle: DISCOVERED, then UNSATISFIED or
CRASHED, or REGISTERED, then ACTIVE (or DISABLED when the switch is off). Two phases: every `register` first, whatever the switch (Fabric closes key registration after init, so a module switched on later must already have declared its keys; services are owner-tracked), then validation, then activation. A switched-off module is registered but contributes nothing until switched on (`SessionHooks` owner hooks included).
A throw in the constructor, `descriptor()` or `register()` marks only that module CRASHED and removes its registrations. A duplicate id
(the first wins) or a `requires` that is unknown, not active or on a cycle makes the module UNSATISFIED and removes its registrations; an
unknown `uses` only warns. `drtcompanion:core` is the base as a pseudo-module: always ACTIVE, its id cannot be taken. No feature knows
`app.host` (rule 2e).

## Diagnostics (`core.diag`)

`core.diag` is Minecraft-free: `Diag` (created once by `app/DiagWiring`, reached through `Diag.emit` so a failure report cannot fail), `ModLog` (`ModLog.of(id)`: the `[DRT/<module>]` log line plus a `DiagEvent`), `Ring`, `Fingerprints`, `Redactor` (names come from providers) and the per-launch file `core/diag/<launch>.jsonl`. `core.io.Failures` keeps its API and also records through `Diag`; `core.io.Workers` lists the background executors. Format: [data-files-rows.md](data-files-rows.md). `BugReport` (D2) builds the local bug-report zip and the 1,800-character clipboard summary from the rings and an `Input` that `app.menu.BugReports` fills (versions, jar shape, module states, issues, config, server address); `app.menu.GuiBugReport` is the preview and `app.DiagCommand` registers `/drt diag` through `ClientCommandRegistrationCallback` only (a client command, never sent to the server; `NoServerCommandTest`).

## The dispatcher (`core.event`)

One typed `Dispatcher` (Minecraft-free) with explicit registration, named phases, owner-attributed removable listeners and no
reflection or annotation subscription (a standing decision). `platform.input.Inputs` is its thin
adapter: `InputTable` registers listeners with a `Phase`, an owner `Id` (the module) and a local id; mixins and callbacks keep calling
`Inputs.dispatch`.

- **Inputs** are what the game hands the mod (one record type per `Topic`). They run synchronously, phase by phase `GUARD`, `MODIFY`,
  `DEFAULT`, `MONITOR`, in registration order within a phase. A listener that returns true consumes the input and nothing after it runs.
  `InputTableTest` pins the computed order.
- **Chat lines** (`ChatLine`): `live-hud` (the core's) and the map module's `pond`, `vault-key` and `conquest` are MODIFY listeners that look at every line and never consume (the map observers skip a line marked `FROM_ACTION_BAR`); `dungeon`, `world` and `rules` are DEFAULT listeners of the capture chain, called only while `Session.capturing()` (a filter in `InputTable`, not a listener that consumes), and `dungeon` may consume a line to stop `world` and `rules`. `ChatContext.dispatch` is the entry: a chat, system or title line is dispatched as it is; an action-bar line only when it is a gem / tax / XP line and capture is on, as a SYSTEM line with the `FROM_ACTION_BAR` kind (`ChatLine.entering`). Each listener has its guard `chat:<name>` (failure passes the line on).
- **DR's boss bars (C3a): reading in the core, drawing in the HUD module.** `platform.hudtext.DrBarsReader` is a core tick entry (`bossbars`, order 10): it parses the boss bars and publishes the session location (`SessionLocation`), the party status (`PartyStatus`), the conquest bar and the objectives panel (to the event module's `EventSinks`, wired in `Features.init`) and keeps the read model `DrBarsState` (player, ring frames, effects, slots, keys, panel, cards, enemy bars). The core provides the `PlayerArea` service from it. It runs with the HUD module off. The HUD module's `BossBars` only decides what DRT draws (`handles`, `takesPlain`, `statusHidden`) and its `bossbars-hud` tick (order 11) feeds `DrSlots` and `EffectLog`; the drawing reads `DrBarsState`. `platform.HudSeams` carries what the core's vanilla-HUD rules ask of the module (action bar, action-bar text, chat kinds); the module's `ui().replaces` parts go back to vanilla with the module off. The core imports nothing from `feature.hud` (ArchUnit).
- **Polled sources**: `platform.input.HudPoller` (tick entry `hud-poller`) takes the sidebar, tab header and boss bars every client tick
  and dispatches each only when it differs from the last one dispatched (record equality; `TabHeader` compares its strings), so
  the debug HUD stream and `EventWatch` read changes, not a poll of their own. It forgets its readings on disconnect.
- **One disconnect**: Fabric's `DISCONNECT` is registered once (`Hooks.world`) and dispatches `SessionLeft` (an `anyThread` topic:
  Fabric fires it from the thread that closes the connection). Its listeners run in this order, pinned by `InputTableTest`: `diag`
  (session end), `reset` (`Features.resetAll`), then the map module's `map`, `pond-observer`, `spawn-observer`, `chest-observer`, `vault-key-observer`.
- **Plugin payloads** arrive on the network thread; `CustomPayloadMixin` hands the `Payload` input to the main thread before dispatching.
- **Facts** are what the mod concludes. `publish(fact)` queues; subscribers of the fact's exact class see it breadth-first (a fact
  published during delivery goes to the end of the queue), when the outermost dispatch ends and once per tick (`Inputs.tick()`).
  `FactRecorder` records them for tests.
  Fact types are Minecraft-free records in `api.v0.fact` (E8: the public API, so modules other people write can use them; `EnchantStats` moved with them), each a `Fact` with a stable `id()` (`drtcompanion:<module>/<name>`) and a
  `version()` (both constants). The first ones are the live-HUD chat facts, published by `ChatEvents.liveHud` and subscribed to in
  the HUD module's subscribers (the core's own table is empty since C4b; the combat module subscribes `combat/line` itself): `ability/used` (`AbilityUsed`,
  AbilityTimers; only the player's own activate / worn-off lines and cooldown lines), `durability/low` (`DurabilityLow`, DurabilityPop),
  `buff/started` (`BuffStarted`, BuffBar), `hearth/cast` (`HearthCast` START / TICK / CANCEL, Hearthstone); all version 1. The HUD reacts
  right after the chat line's dispatch, in the same tick. `ChatFactReplayTest` replays the chat corpus and compares the facts with
  `replay/expected/facts.chat.txt`. `capture/mob_killed` (`MobKilled`, v2: uuid, base name, tier, bold, x/y/z, others nearby, `credited`, `attribution` HIT / SOLO_INFERRED / NEARBY, `mine()`) is
  published by the core's `KillWatch` (a core tick) once per kill seen, with the run module off too and subscribed to in `MapInputs.facts` (owner `map`, one subscriber `kill-areas`: when
  `credited`, `SpawnObserver.onKill`, then `VaultKeyObserver.onKill`). **Delivery:** a fact published while no dispatch or drain is in
  progress (e.g. from a tick) is delivered before `publish` returns; one published during a dispatch or delivery waits for its end
  (breadth-first).
  **Death, pickup and proc facts (E6, all v1, `capture/` ids):** `player_died` (`PlayerDied`: position and dimension, published by
  `RunTracker.playerDied` after its 10 s de-dup; subscribers in order: `map` `death-waypoint` -> `Waypoints.setDeath`, then `death`'s (added by the death module)
  `death-snapshot` -> `DeathWatch.died`), `player_slain` (`PlayerSlain`: a kill line whose victim is you -> `DeathWatch.slain`),
  `pvp_kill` (`PvpKill`: victim, run kills -> `DeathWatch.killed`), `player_killed_player` (`PlayerKilledPlayer`: killer, victim, every player-killer kill line -> `DeathWatch.playerKilled`, the rampage alert), `item_enchanted` (`ItemEnchanted`: `EnchantStats` before and after ->
  `DeathWatch.itemChanged`), `item_acquired` (`ItemAcquired`: name, amount, source; no subscriber yet) and `proc_fired` (`ProcFired`
  EXPECT / DROP -> `ProcTitle`). The kill line's player-or-mob decision is `platform.session.OnlinePlayers.killerIsPlayer` (the parser is
  `core.domain.SlainLine`). The pickup tick is `platform.session.DropNotices`: the feed announces a drop line, the inventory claims the
  newest unclaimed announcement of that name within 120 s. `ProcTitle.reset` is its own `onReset` contribution.
- **Services.** `core.event.Service<T>` (`install`, `@Nullable get`, `clear`) holds an optional service one module offers another; the
  consumer copes with `null`. `platform.session.HotZoneQuery` (`eliteReason(uuid, baseName, x, y, z, now)`) is provided by `MapDrtModule` as a module service
  (`MapHotZoneQuery`); `CaptureDrtModule` installs a delegate into `KillTracker` (the run module's sink of `KillWatch`) that asks its
  `ServiceRef` at each use, so without the map no kill counts as a hot-zone elite.
  `platform.session.ChestIndex` (`@Nullable String typeAt(x, y, z)`) is provided the same way (`MapChestIndex`, the chest records of the
  world being played) and read by `ChestTracker`; without it every opening is recorded with type "unknown". The chunk feed is a hub in
  the core, `platform.map.ScannedChunks` (`listen`, `publish`): the map's `ChunkScanner` publishes each scanned chunk, `capture` listens
  (chest scan); capture does not depend on the map module.
- **Module contracts.** A module reaches another only through one of three contracts: a service (`core.event.Service`, a type in `core`
  or `platform`), a fact (`api.v0.fact`) or a register; a parent is named by id (`Id.of("capture")`), never by its module class. The
  exceptions are `maptools` to `map` and `orbtools` to `orbing`. `ArchitectureTest.modulesTalkOnlyThroughContracts` finds a class of
  `feature.<x>` that depends on `feature.<y>` and `FeatureBoundaryTest` finds a class that reaches inside a feature outside its `.api`
  package (the features are listed in `FeatureBoundaryTest.FEATURES`, as packages under `feature/`: `hud/guild`, `hud/tierlock`, `hud/status`, `hud/nameplates`, `hud/objectives`, `orbing/planner`, `orbing/imprint`, `capture/dungeon`, `capture/conquest`, `capture/browser`, `capture/dashboard`, `capture/drops`, `qol/upgrade`, `shopping/markers`, `shopping/prices`, `map/packs`, `map/region`, `map/obs/routes`, `map/obs/live`, `map/obs/places`, `map/obs/ores`, `map/obs/ponds`, `map/obs/spawns`, `map/obs/chests`, `map/vaultkeys` and `map/waypoints`; the map tools are exempt from the map features, owner decision Q2). Both are strict (`ArchitectureTest.STRICT = true`, since M5): a violation fails the build, and
  `build/reports/arch/module-contracts.txt` and `feature-boundaries.txt` list any. The api size ratchet (N1): `src/test/resources/arch/feature-api.txt` lists, per feature of `FEATURES`, the top-level classes of its `api` package; `FeatureBoundaryTest.apiPackagesOnlyShrink` fails with "api grew" when an api package holds an unlisted class and with "api shrank, delete the line" when a listed class is gone (`SNAPSHOT_UPDATE=true` rewrites it). N4 cut the map features' lists to the entry point plus the value types other code reads (62 classes to 25); the map's shared code calls the entry points' delegating methods, and the stores, observers and sets are inside the feature. The observation category contract (N3): `map/obs/api/ObsCategory` is what one category does for the map besides drawing (pack files, init, facts, ticks, flush, save before an export, disconnect, chat, kill and particle input), and `ObsCategoryList` is the ordered list the map's shared code iterates. The map layer contract (N1): `map/obs/api/MapLayer` is what one observation category does on the map: draw on the fullscreen map (`drawBig`) and the minimap (`drawMini`, the layer checks its own minimap switch), a side panel (`drawPanel`, `panel*` input) and pointer input (`press`, `clickHovered`, `release`, `dragged`, `panned`, `editing`, `stopEditing`), all with no-op defaults. A layer has a `Slot` (`AREAS`, `CHESTS`, `SPAWNS`, `ROUTES`, `POINTS`, `ENTITIES`, `LABELS`; the view draws a slot at its own place) and an `order()` inside it. `view/MapLayerList` holds the sorted list, built from one `api` entry point per feature (`RegionLayer`, `PondLayer`, `OreLayer`, `RouteLayer`, `PlaceLayers`, `ChestLayer`, `SpawnLayer`, `LiveLayer`), and draws a slot at a fixed place around the marker overlay that stays in the view (big map: `AREAS` after the atlas outlines, then `CHESTS`, `SPAWNS`, `ENTITIES` after the perf line, `LABELS` after the menu row; then `ROUTES`, the routes panel and `POINTS` last; minimap: `AREAS`, chests, `POINTS`, `ROUTES`, spawns and markers, `ENTITIES`, `LABELS`). `GuiMap` reaches the route panel, the route editor and the POI click only through the list. The two exceptions are the only module-to-module edges
  outside the three contracts (`moduleDeps` keeps just `maptools` to `map` and `orbtools` to `orbing`); orbtools reaches orbing only
  through `OrbToolsHook` (its `Tools` and `Sampler`). Every service a module reads is declared as `uses` (including the pairs
  map/hud and capture/dungeon: `uses` is not checked for cycles, unlike `requires`).
- **Chest facts** (published by `ChestTracker`, v1, all `capture/...`, subscribed by the map module in `MapInputs.facts`): `chest_discovered` (x/y/z, block,
  type: a particle typed a spawner), `chest_opened` (x/y/z: unlock message or block change), `chest_rewarded` (x/y/z: Miscellaneous
  reward), `chest_seen` (x/y/z, block, state, ominous: a chunk scan; the map drops it while world sampling is paused) and
  `chest_state_changed` (same fields: a block update). Facts of one input are delivered when its dispatch ends, so a chest opened by
  a block change gets its run-side type (`Opened.typedLater`) read from `ChestIndex` on the next `tick`, after the map recorded the
  opening. `ChestFinder` and `VaultIndex` (pure) live in `core.domain`; the chunk-scan timing (the map's `chests` perf key) is taken in `Wiring`.
- **Removal.** `ListenerHandle.remove()` is idempotent and safe during a dispatch: listener lists are copy-on-write arrays rebuilt on
  register and remove, so a dispatch allocates nothing in the steady state (checked by `DispatcherTest`).
- **Thread.** Dispatch and publish are main-thread only. `Inputs.tick()` binds the main thread on the first client tick; an
  off-thread call throws under `-Ddrt.selftest` and in tests, and in production is dropped after one log line. Two topics are
  dispatched on a network thread by design and marked `anyThread`: `Payload` (the plugin channel; its handler hops to the main thread)
  and `Outbound` (a packet send may come from any thread); their listeners must be thread-safe and no facts are drained there.

## Facts and events for modules (E8)

**Inputs vs facts.** An input is what the game hands the mod (a chat line, a click, a packet); listeners run in phases and may consume it. A fact is what the mod concludes from inputs; it is observed, never consumed. The host stays the fan-out hub: it always publishes its own facts (`CombatLine`, `PlayerDied`, ...) and every subscriber, host or module, gets each one.

**Subscribing.** `ctx.facts().subscribe(FactClass, id, consumer)` for a typed fact, `ctx.facts().subscribe(Id factId, id, consumer)` for a `NamedFact` by id. The host's own subscribers run first (none since C4b), then the modules' in registration order.

**Publishing.** `ctx.facts().publish(fact)` queues a fact the module owns. Its id must be in the module's namespace and module (`drtcompanion:capture/run_ended` from run); a mismatch throws `IllegalArgumentException` under `-Ddrt.selftest=true` and in tests and is logged and dropped in production. A fact published while the module is off, unsatisfied or crashed is dropped (debug log, once per type). The host's own publishes (`Inputs.dispatcher().publish`) take any id.

**Typed vs named.** A module may declare its own fact record in its source set. Another module subscribes to it by class only when it compiles against it (a declared `uses`, see `moduleDeps`). For loose coupling publish a `NamedFact(id, version, data)`: data values are String, Number, Boolean or a List of those, copied immutable at construction. First example: run publishes `drtcompanion:capture/run_ended` (version 1: `runId`, `dungeon`, `durationMs`, `outcome`) when it ends a kept run; nothing but a test subscribes yet.

**Guarantees** (`FactPublishTest`, `FactRowsTest`): fan-out to every subscriber in registration order, host first; observe-only; a throwing subscriber is logged and the others still get the fact; a subscriber of an off owner gets nothing; an off publisher's facts are dropped; a fact published during delivery goes to the end of the queue (breadth-first); `NamedFact` is immutable. The facts run, hud and `ProcFeedback` publish today are the host's conclusions and stay core publishes.

## Identifiers and persisted keys

- **Id grammar.** `core.id.Id` is `<namespace>:<module>[/<segment>...]`; the namespace and every segment match `[a-z0-9_]+` (no `.`
  or `-`). The namespace is `drtcompanion` for the mod's own ids and the mod id for a third party's; the first path segment is the
  module. `Id.requireUnique` guards registries. The older `core.domain.Ids.slug` rule (which allows `.` and `-`) stays for ids already on disk.
- **Persisted-key snapshot.** `PersistedKeysSnapshotTest` compares the config keys (`Settings`), the `hud_offsets` element ids, the state
  files, the files of `data-files.md`, the key-binding keys and the sound ids with `src/test/resources/snapshots/persisted-keys.txt`.
  A change fails with the diff: moving a key needs a migration step (`core/io/migrate`, S4) and a new snapshot
  (`SNAPSHOT_UPDATE=true ./gradlew test --tests '*PersistedKeysSnapshotTest'`; the same variable rewrites `feature-edges.txt`).

## The pattern registry

Every regex the mod reads server text with is registered: `core.text.PatternRegistry.Entry(key, pattern, find, examples,
counterExamples)`, built by `core.chat.parse.RulePatterns` from the rule tables themselves (`ChatRules.ALL`,
`DungeonRules.ALL`, `WorldRules.ALL`; no second list to keep) and the `patterns()` of the `core.text` classifiers
(`LineKinds`, `DrDialogs`, `EquipLines`, `BuffTime`, `Strip`). A rule that accepts any line (`(?s).*`, a pure state guard)
has no wording and is not registered.

- **Keys.** `drtcompanion:<parser>/<rule>`: the rule id with `.` as `/` and `-` as `_` (the `Id` grammar has neither), the
  parser's own prefix dropped (`drops.portal-shards` of the chat table is `drtcompanion:chat/drops/portal_shards`,
  `dungeon.enter` is `drtcompanion:dungeon/enter`, a classifier is `drtcompanion:text/line_kinds/gem_tax`). A `chat_event`
  row names the rule that wrote it in `src` (see `data-files-rows.md`).
- **Examples.** `src/test/resources/patterns/examples.txt` has a `[key]` block per entry: `+ line` the pattern applies to,
  `- line` it does not. `PatternRegistryTest` requires both for every entry, unique valid keys, and that every rule of
  the three tables is registered.
- **ReDoS guard.** `PatternRedosTest` runs every entry on 10 kB adversarial inputs (runs of the characters of its own
  examples, the examples repeated and stretched, each ending in a failing tail) and fails above 50 ms; it prints the
  slowest five. A pattern that fails is rewritten without changing what it accepts (`BuffTime`'s digits run
  uses a lookbehind and a possessive quantifier).
- **Corpus coverage.** `UnparsedLinesTest`: every SYSTEM / GAME_INFO line of `replay/window_*.jsonl`, `shapes_chat.jsonl` and
  `shapes_actionbar.jsonl` applies to a registered pattern or has its shape (digits as `#`) in
  `replay/expected/unparsed.approved.txt` (regenerate with `-Dreplay.update=true`, review the diff).
- **Dump.** `./gradlew dumpPatterns` writes `build/patterns.json` (not part of `build`).

## Dependency order of the features

From the bottom: `wiki`, `debug` (the capture engine, carved in B7; the session files and stream switches are in `core.diag.debug` and `platform.debug`); then `hud` (since R5 it holds the event watch, the refinery reader and the channel tag, which were modules on top of it); then `map`; then `qol` (U2c: the Quality of Life module and parent of `death` and `dry`; the base reads it through `platform.QolPolicy`), `death` (uses `hud` and `map`); then `combat` (needs no other feature: the core publishes the combat lines it reads, so it runs with `run` off); then `run` (feeds the dry counters; it reaches `death`, `map` and most of `hud` only through facts); `dry` (the Dry tab) reads them from above `run`. `wiki` reads the map's data through `platform.wiki.WikiEnv` (B6a): the interface sits in main, `app.menu.WikiHost` implements it and the host provides it as the `WikiEnvs` service, so the carved module has no edge to `map`. The event state (`Conquest`, `HotZone`, `EventTimer`, `EventText`) is Minecraft-free and lives in `core.domain.worldevent` (B6b), so the HUD, map and run read it with no edge to `event`; the watcher `EventWatch` (the module, `src/event`) writes it from its own tab-header and chat rows and from `platform.hudtext.EventSinks` (a service it provides; `Features.init` hands the boss-bar and objectives-panel feeds to it while it is active) and reads the player's area through the host's `PlayerArea` service (the core provides it from `DrBarsState`). The item modules (`protection`, `augment`,
`orbing`, `shopping`; `shopping`, `augment` and `orbing` are carved in their own source sets since B8a and B8b) use only `hud` and `wiki` besides each other. `hud` is carved in its own source set since B9c (it uses `map` only: since B10a the run side reaches it through the `platform.hudtext.RunHud` service, provided by the run module). `run` is carved in its own source set since B10b (it uses `map` only; the core reaches it through `platform.input.ChatIntake` (the chat pipeline's front end, installed by the module), `platform.session.RunRecorder` (the active run for the session), `hud.Toasts` (the notices, drawn beside the run panel or alone) and the `RunHud` service; `dry` sees its classes through `moduleDeps`, see [build.md](build.md)). These are the edges rule 7 allows today (4); the goal is zero
direct feature imports, with features meeting through `core` contracts and lists `app` builds.

## Input and state

Raw input (chat lines, packets, containers, tooltips, key presses, entity snapshots) is built into one record per source in
`platform.input` by a mixin or a Fabric callback, and handed to the ordered dispatcher `Inputs`. The tick order of the features is
the list in `app.Features`. World and run state lives in `platform.session.Session`; `app.SessionHost` / `SessionControl` start and
reset it.

## Error Prone

The everyday compile runs only NullAway (an error, but only in packages marked JSpecify `@NullMarked`). The default checks run in
`errorProneScan` (part of `metrics`) as warnings in `build/reports/errorprone/warnings.txt`.

## Port notes: what changed from 1.12.2

The original Minecraft 1.12.2 / Forge version is the v1.2.2 release. The port kept the run, dungeon and chat-event logic, the counters
and the run history files; these are the mechanisms that differ.

| area | 1.12.2 (Forge) | 26.3 (Fabric) |
|------|----------------|---------------|
| item data | root NBT tag | `minecraft:custom_data` component; `ItemRecord.tag` = custom_data + `PublicBukkitValues` (namespace stripped) flattened; raw custom_data and the full component patch are logged too |
| lore / names | `display.Lore` strings with § codes | `LORE` / hover-name Components → rebuilt to § codes (`platform.text.Legacy`) so the parsers are unchanged |
| chat | `ClientChatReceivedEvent` (CHAT / SYSTEM / GAME_INFO) | Fabric `ClientReceiveMessageEvents` GAME (overlay = GAME_INFO) and CHAT; drop announcements accepted from SYSTEM too |
| hover items | `show_item` JSON NBT | `HoverEvent.ShowItem(ItemStackTemplate).create()` |
| packets | Netty handler | mixin on `ClientPacketListener` (take-item, title, subtitle, particles), injected after the main-thread hop |
| HUD / screens | `RenderGameOverlayEvent`, GuiScreen | Fabric `HudElementRegistry`, `GuiGraphicsExtractor`, 26.3 `Screen` / `Button.builder` / `EditBox` |
| config | Forge `.cfg` + Mod Options screen | `config/drtcompanion.json` (same keys, plus `hud_layout`); settings via Run history → HUD settings |
| keybinds | `ClientRegistry`, `en_US.lang` | `KeyMappingHelper`, `KeyMapping.Category`, `lang/en_us.json` |
| chests | `loadedTileEntityList` | 17³ block scan around the player; particle ids `happy_villager` / `end_rod` / `dragon_breath` |

The run / dungeon / chat-event logic, counters, JSONL formats (schema 10) and run history files are the same as 1.12.2 v1.2.2.

## The menu (Numpad 8)

The main screen has the tabs Welcome, Changelog and Patch notes, then one tab per module that is present and switched on (`MainTabs`). The top-right buttons are Main menu (the Welcome screen) and Settings
(`MenuButtons`; shorter labels below 340 px). The menu's screens are pages that replace each other: each implements `ui.MenuPage`, whose `origin()` is the screen the player was on before the first page opened (the game, or a container), so one Escape closes the whole menu back to it, however many tabs and pages were visited (`MenuPage.resolve`). Escape with a text field focused or a dropdown open only leaves that; otherwise the standard host closes before it asks the module (`ScreenSession.key`), so a module cannot keep a screen open. Done and Back buttons still go back one page where they exist. There is no Modules page: a module's state and its Re-enable button are in Settings → Modules, and Move HUD is the first row of Settings → HUD. To add a module screen: contribute a menu tab (`ctx.menus().tab`).

What the mod may do on the player's behalf (clicks, packets, input) and what it shows beyond vanilla is listed, with the owner's
ruling on each, in the private automation review. A change that adds such a place updates that table.

## Network rule

The mod makes no web requests. `ArchitectureTest.onlyNetTalks` forbids, outside the optional `net` module (package `com.drtheory.companion.net`, not written yet), sockets, `URLConnection`, `java.net.http`, `javax.net`, netty, the authlib services, `URL.openConnection/openStream` and the account token; `reflectionOnlyInAppAndSelfTest` keeps `Class.forName`, `ClassLoader.loadClass`, `MethodHandles.Lookup.findClass` and `ServiceLoader` to `app` and `platform.MixinSelfTest`, so reflection cannot go around it. `java.net.URI` (the patch-notes link for vanilla's confirm screen), Fabric payload taps and `Util.getPlatform().openUri` are allowed. The `noNetwork` build task proves the same on the built jar (see [build.md](build.md)). No class needed an exception.

## Module tabs and settings pages (modular U2a)

The core names no module in its menus. A module adds its main-menu tab with `ctx.menus().tab(entry, tabId, order[, shown])`: the strip shows Welcome, Changelog and Patch notes, then the tabs of the modules that are present, switched on and whose own `shown` rule says so (`MenuShell.moduleTabs` feeds `ui.MainTabs`; Dry hides its tab while its tracker is off). A module adds Settings rows with `ctx.settings().page(SettingsPage)`: a page is a tab of its own (the owner's master switch first, placed before the host tab it names, default before Modules) or a group joined into a host tab (`joins`, `beforeGroup`; Refinery adds its group to the HUD tab). The module's stored settings are `Setting` objects it declares itself and hands to `ctx.settings().register(...)`, so the config reads them with the host's (`Settings.register`; module keys the file lacks are written when the module starts). `SettingsTable` builds the Settings tabs from the base rows and the pages of the modules that are there (a build without the module has no tab and no rows). The central switch in Settings → Modules is the only switch; that row shows the module's state and a Re-enable for a crashed module. Row kinds today: header, note, toggle; the others (stepper, choice, action, text, colour) are added with the first module that needs them. Row texts are lang keys `drtcompanion.settings.<module>.<key>.name/.desc` in the module's own lang fragment. Each module declares its own settings.

## Settings entry kinds (modular U2b1)

A module's `SettingsPage` lists `SettingsEntry` rows; the Settings screen draws them with the look of its own rows, finds them by name and description, and greys them while the module is off. Kinds: `Header` (group heading), `Note`, `Toggle` (stored boolean), `Stepper` (stored int, min/max/step/unit, wraps at the ends, Shift steps five times), `Choice` (cycles a stored string over options; an option's text is `drtcompanion.settings.<page>.<key>.opt.<option>`), `Action` (button), `Text` and `Colour` (stored string edited in the row; a colour is kept only as `#RRGGBB`), `Custom` (the module's `Cell` gives the value and takes the click). The base rows that other modules read stay on the core's tab `display`.

## Module settings in their modules (modular U2b2)

Every setting that belongs to a module is declared by that module (`<Module>Settings`: capture, map, combat, death (in QoL), dry, debug, with the HUD (event, channel and refinery groups included), shopping and protection ones before) and registered through `ctx.settings()`; `core/config/Settings.java` keeps the base settings and two allow-listed ones (`COMBAT_DETAIL`: the `combatLines` load migration; `DEBUG_LOGGING`: the debug mirror). `ModuleSettingsU2b2Test` parses the plan's table and fails when a constant left in the core is not base. The core's own reads of a module setting go through a bridge with a safe default (`hud.ModuleReads` for the toast layout and the keep-combat switch) or a service the module provides (`EventMinTier`, read by the map). A module row may name a tab of another module (`SettingsPage.group(..., joins, ...)`): it has nowhere to go and is dropped when that tab is absent. A `SettingsEntry.Custom.Cell` may supply its own name and description (`label()`, `desc()`) for rows built from data (the map's layers). The upgrade step `drtcompanion:core/settings-modules` copies the 3.1.x values to the module sections, keeps the old keys and is idempotent. The Modules menu tree is built from the registered descriptors (`ModuleDescriptor.order`, `parent`, `defaultEnabled`) and the switches modules declare with `ctx.settings().switchable(...)` (the HUD module declares `hud/chat_feed`, Chats); a parent that is neither a loaded module nor a declared switch makes the child UNSATISFIED ("Parent missing"). Mod Menu: no build for Minecraft 26.3 exists yet (U2c checked), so there is no compat island.

## Health and issues (modular D1)

A problem the player should know about is an `api.v0.Issue` (id `<namespace>:<module>/<segment>`, owner, severity INFO / WARN / ERROR, title and detail as lang keys with arguments, zero or more fixes: a label key plus an action). A module reports through `ctx.health()`: `raise(issue)`, `clear(id)` and `condition(id, failing, issue)`, which the host asks at most once a second on the game thread (`Features.tick`) and only while the module runs. A module may report only under its own module id. The registry is `app.host.Health` (`ModuleStates.health()`):

- an issue is open from raise to clear; raising an open id again replaces it without a new log or toast; each raise and clear is one `health` diagnostic event (`issue.raised`, `issue.cleared`);
- the issues of a module that is off or absent are hidden; the core's issues (owner `drtcompanion:core`) always show;
- a new WARN or ERROR issue is announced once per launch as a toast (the `NoticePosted` fact, drawn by the [notifications](modules/notifications.md) module, so nothing without it), never as a chat line; a note (INFO) is not announced;
- the host raises its own issues from the module states: a CRASHED module (error, fix Re-enable) and an UNSATISFIED one (note with what it waits for). The core raises a stopped contribution (note), a fail-closed contribution that keeps failing (error; its only fix turns the registering module off, by hand), a full disk (error, fix Resume capture) and a settings file written by a newer jar (warning). The map module raises the missing or incomplete map pack (warning; the Map pack warning setting suppresses it).

Settings, Diagnostics is a base tab (also in the core-only jar): the open issues grouped by severity, each with its fix buttons, "No problems." when none, and a one-line state for each module.

### Safe mode, bisect and verbose logging (D4)
`core.config.ModuleOverlay` holds modules off for the session without touching the file: `ModuleSwitches.enabled` and the module-gated `Setting.get()` read it (`ModuleSwitches.persisted` is the file's value), so a module held off is DISABLED at once through `ModuleHost.switchesChanged` and item protection reads "switch off, nothing refused". `core.diag.SafeMode` (property `drtcompanion.safe`, one-launch flag file `safe-mode.txt`) holds all of them; `CrashStreak` counts launches in a row whose `running.lock` was left behind (2 offers safe mode; the lock cannot tell which code crashed, so the offer says "the mod was loaded"); `Bisect` is the pure halving over the modules in dependency order (a module after its `requires` and parent; the held half is a suffix nothing else needs; at most ceil(log2 n) questions) and `BisectFile` keeps its state across restarts. `app.SafetyControl` wires them: the banner, the offer and each bisect question are issues of the core (fixes Leave safe mode, Restart in safe mode, Dismiss, Yes, No, Stop, Turn it off); nothing switches to safe mode on its own. `ModLog.verbose(id, on)` is per module path (a module covers the ids under it), kept in `diagnostics.verbose.<id>`; a verbose line is INFO with `[verbose]` in `latest.log` and a DEBUG event of kind `verbose` (kept in the launch file) in the diagnostics.

