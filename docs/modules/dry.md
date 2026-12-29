# Dry tab (3.1.2 batch O)

Covers: `src/dry/` · Checked against: 3.2.4

How long you have gone without a drop. Main menu -> **Dry** tab (right after Combat; the entry is hidden while the tracker is off). The switch is Settings -> Dry -> **Dry tracker** (on by
default); off, nothing is counted and the tab is hidden. Source: `core/dry` (pure: `DryModel`, `DryTally`, `DryStore`), `core/dry/DryFacts` (the events Capture announces), `src/dry/java/.../feature/dry` (its own source set, see [build.md](../build.md); `DryLive` the live
counters, `DrySeed` the one-time history read, `DryEvents` rift and gateway kills, `DryElites` which named elite an item belongs to; `DryScreen` (the SCREEN contribution the UI host draws), `DryView`, `DryCleanUp`). The file,
`dry.json`, is in [data-files-rows.md](../data-files-rows.md#dry-counters-312).

## What the tab shows

Select an activity on the left. **Dry** shows eligible opportunities since the last hit, **Drops** shows hits
recorded in the streak tracker, and **Last seen** shows when the target last occurred. The [Statistics
tab](statistics.md) summarizes overall trials, rates and luck.

| Group | Rows | Dry counts |
|---|---|---|
| Tiers | T1 to T5 | your kills of that tier since your last gear drop of that tier |
| Tier and rarity | every tier x Common, Uncommon, Rare, Epic, Legendary, Mythic (and Red Mythic once one dropped) | kills of the tier since your last drop of that tier **and** rarity |
| Named elites | every elite with bundled drop data (54) | kills of that elite since one of its items dropped |
| Dungeons | "All dungeons", then each dungeon seen | mythic rolls since a mythic reward of a completed run |
| Transcendence | All dungeons and each dungeon seen | eligible completions since an Orb of Transcendence |
| Rift Titans | Monstrous, Colossal, Menacing, Malevolent | known-grade encounters since the selected grade |
| Trinkets | Common through Legendary | individual trinkets from Headhunter purchases and merchant exchanges combined since the selected rarity |
| Treasure Scrolls | Combat, Mining, Fishing | eligible kills, ores or catches since a scroll of that source. Each parchment's lore identifies its source |
| Mining orbs | Orb of Chaos and Orb of Wisdom | Successful Mining Treasure Finds, including procs that award neither orb |
| Fishing treasure | Name Tag and Lore Book | Successful Fishing Treasure Finds, including procs that award neither item |
| Slime rewards | Orb of Duplication, Orb of Chaos, Orb of Wisdom and Unbounded Fate | attributed recognized slime reward rolls since the selected outcome |


Everything is the **current character's**, with test-shard data in its own partition. "Reset group" (selected group) and "Reset all"
start the counts from now after a second click; "Clean up" opens the shared clean-up window (`ui/CleanUpScreen`, `DryCleanUp`): the size of the file, the number of rows,
"reset the rows whose last drop is older than N days" and "reset everything". A reset keeps the one-time history read from coming back.

## How things are counted (`DryTally`, live and seeded alike)

- **A kill** is one of yours: the run counters' rule (hit by you, or an unattributed death with nobody else near and within 24 blocks). In the overworld it counts for its
  tier T1 to T5. Kills in a rift, a conquest or an event count for nothing, and neither do the kills of the mobs a rift or an infernal gateway spawns in the overworld (Rift Minions, Infernal Imps and Witches, and the Infernal Daemons and Skeletons that stand within 40 blocks of one that died in the last 10 minutes; the map's list, `SpawnSet.EVENT_MOBS`): they drop nothing, the event pays by its reward. (Counting them made T1 look 648 kills dry: 602 were one gateway's.) A mob kill in a **dungeon** counts as a roll of the dungeon's run instead (DR's dungeon mobs
  drop nothing; the rewards come at the end).
- **A drop** is a gear item a mob generated for you (origin "Monster Drop" or "Reward" with your name): its tier's count and its tier-and-rarity count start again. A rarity
  is exact: an epic does not start the rare's count. Items from other players' drops, chests, clue scrolls, gateways, rift titans, shops and dungeon rewards are not mob drops.
- **A named elite** counts a kill once per elite kill (`DropEffects.eliteKill`, which already merges the "killed" and the portal-shard line within 15 s). Its count starts
  again when one of its items drops for you, from a mob or as a dungeon reward; the items are the bundled ones (`wiki.json` "eliteItems"): the item's `dr:custom_set`
  is the elite's short name, else the item's own name. The live counts are also shown on the Named elite card of the objectives panel (`SharedDry`, `hud.eliteCardDry`). `DryLive` also publishes the tier counters (`T1`..`T5`) there (`SharedDry.tierDry`): the drops counter in the HUD shows the highest unlocked tier's (`hud.dropTierDry`).
- **A completed dungeon run** (`DungeonTracker.record` with a completion) adds the mobs you killed in it to its dungeon and to "All dungeons" as mythic rolls. A mythic
  or red mythic gear piece among your rewards starts both counts again. Kills of a dungeon you left without completing are dropped when you enter another.

Why counters and marks: a kill adds one to a counter; a drop stores the counter's value (and the time). "Dry" is the counter minus that value, so the tier-and-rarity rows
cost nothing extra per kill. `DryModel` documents the keys.

## Seeding the history (once per character)

When a character is first seen with the tracker on (and `dry.json` has no `seeded` time for it) a background thread reads the history under the data folder:
`runs/*/` and `outside-runs/*/` `kills.jsonl`, `events.jsonl` (only the `elite_kill` rows of named elites), `drops.jsonl` and `dungeons.jsonl`, the rows whose `player` is
the character's name and whose time is before the moment the read started. The rows of all files are sorted by their millisecond time stamp (a kill before a named-elite
kill before a drop before a completed dungeon when equal) and run through `DryTally`; the live events that arrive meanwhile wait and are replayed on top. The tab says
"Reading your history..." until it is done (about a second for 16 MB of kills). The seeded time is saved, so it never runs again, and a reset does not bring it back.

Precision: the order is the log's. A kill row's time is when the mob died, a drop row's when the item reached the inventory, so a drop picked up later than its
kill is counted after it (and kills made between the two before it). A kill the mod did not log (the mod was off, or a skill's kill it could not attribute while
others were near) is missing; so is a drop of such a time. Within one dungeon run the kills are simply counted: the rolls need no order. Counters of other characters
are seeded when they first join (the rows carry the name, not the id).

The added loot groups are backfilled once from the same source facts used in live play. An existing character's
gear and mythic streaks and reset marks are kept. Resets of the new groups persist across reloads too.

Rules version: `dry.json` stores `rules` (2 now). A file written by the first build (no `rules`) is read from the history again once, after a copy to `dry.json.bak`.

## Hooks

`KillTracker.countForRun` (kills), `RunTracker.gathered` (gear, next to `DropLog.write`), `DropEffects.eliteKill` (named elites), `DungeonTracker.record` (completion).
The history thread installs a finished seed under the same lock as live counting. `DryLive.tick` saves at most every 10 s; the file is also written on disconnect and when the game closes.

## Module (modular H8a)
`drtcompanion:dry` is a `DrtModule` (`feature/dry/DryDrtModule`), loaded through the `drtcompanion:module` entrypoint (B5), activation `SESSION`, `requires` `capture` (it announces kills, named-elite kills, gear drops and completed dungeons as `core.dry.DryFacts` through the dispatcher at the five places it already saw them, and provides the recorded history as the `platform.run.PastActivity` service, read by `RunHistory`; `DryLive` subscribes and `DrySeed` reads the service, so dry compiles without capture's classes). Registers the `dry` tick (290), the `dry-live` reset and the `dry-live-flush` stop (the save on exit still runs when the session is gone). The dry screen is opened from `app.menu`; its 12 `drtcompanion.dryScreen.*` texts are in `src/dry/lang/en_us.json`. The `DrySettings.DRY_TRACKER` switch keeps working inside the tracker.

**Top-level (R6).** The module has no parent any more (it was a child of Quality of Life): it `requires` the Capture module (`drtcompanion:capture`), so it does not run while Capture is off or absent (Settings -> Modules says "requires Capture"), and QoL off does not touch it. Its switch is still `modules.drtcompanion:dry`, state kept. Its setting `dry.dryTracker` has a Settings tab of its own (before Modules).

## Settings (modular U2b2)

The dry module's page (`DrySettings`) is the Dry tab of Settings (a tab of its own since R6, after Combat). The switch `DRY_TRACKER` (`core.dry.DrySwitch.TRACKER`, section `dry`) is declared in the core and registered by the Capture module, which keeps the section's place in the config file (the golden file pins it); the Dry module reads it and shows its row; the step `settings-modules` copies `ui.dryTracker` there.
