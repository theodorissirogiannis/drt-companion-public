# DRT Companion: file formats, per-file details

Covers: `src/main/java/com/drtheory/companion/core/io/`, `src/debug/` · Checked against: 3.2.3

The second half of [data-files.md](data-files.md): the debug, wiki, event and run files, one section each; the map files are in [data-files-map.md](data-files-map.md). The inventory table, the conventions, versions and config are in data-files.md. Since 3.2.0 each module's files are in `drt-companion/<module>/`: a path written here relative to the data folder (`runs/<id>/`, `state/`, `archive/<wipe>/`) is inside the owner's folder named in the Owner column of the table (`capture/runs/<id>/`, `core/state/`, `capture/archive/<wipe>/`); `map/` and `debug/` are unchanged.

## Game data: `joined-events.json` and `crossbows.json` (3.1.3)
Two of the `state/` files, explained here; the other state files and the move out of the config are in the Game data section of [data-files.md](data-files.md).
- `joined-events.json`: the rift tears and infernal gateways you joined. Each key is `"<kind>|<place>"` (`"Rift Tear|Ember Pass"`, `"Infernal Gateway|Cyrene Plains"`), the value the time in ms you joined, or `""` once you left or it closed. `WorldEvents` reads it when you
  come back near an event, so its Objectives card, timer and waypoint survive a relog or a restart; a join older than 90 minutes is ignored.
- `crossbows.json`: `byName` is `"<crossbow name>=<bolts>;..."`, how many bolts each crossbow holds. It is learned when the HUD sees that crossbow charged (the larger of its stack count and max stack size), and remembered by name so the bolt counter is right before the first shot; an unseen
  crossbow counts 3 for an Arbalest and 1 otherwise (`CrossbowHud`).

## Debug sessions (2026-11-30)
Debug capture files (`entities`, `containers`, `hud`, `actionbar`, `particles`, `channels`, `perf`, `dialogs` — all `.jsonl`, each written only while its stream of the Debug module is on; see [debug.md](modules/debug.md)) live in
`drt-companion/debug/<yyyy-MM-dd_HH-mm-ss>/`, one folder per debug session, independent of runs (`run` in each row says which run was active; older runs keep their own `debug/` folders).
`session.json` in the folder: `{startedAt, server, player, modVersion, endedAt?}` (ms epoch; `endedAt` is written when the
session ends, missing after a crash). A folder name that clashes within the same second gets a `-2` suffix.
- `displays.jsonl` (entities switch): `display_pose` for every item display within 32 blocks, checked 10 times a second and written when its position or transformation (translation, left/right rotation, scale) moves by 0.01 or more; `display_gone`; `nameplate` when the text of a text display riding a living entity changes, with its private-use glyphs as hex.
- `player.jsonl` (entities switch): `effect_start` / `effect_change` / `effect_end` for the player's own effects; `dr_item` / `dr_item_gone` for Dungeon Key and Dungeon Modifier items in the inventory (full lore and custom data), checked every second.

## Wiki files (2.10.0)
`drt-companion/waypoints.json` — the active waypoints: `[{name, tier, x, y?, z, world?, kind?, keep?, hidden?}]` (no `y` for regions / sub-regions). `keep: true` (written only when set; since 3.1.2) is a permanent waypoint: it is not removed on reaching it; set from the map's right-click menu or the Pin button of the waypoint panel. `hidden: true` (written only when set; since batch M, only on a permanent waypoint) hides it from the HUD, the minimap and the map while the waypoint panel still lists it; a permanent waypoint can also be renamed (its `name`).
`drt-companion/wiki-elites.json` — named elite spawn points learned from chat: `{"<elite>": [[x, y, z], …]}` (last 20 each). Not recorded since 3.1.2; the file is emptied once (`{}`, the old one kept as `wiki-elites.json.pre-3.1.2.bak`).
The wiki's own data ships in the jar (`assets/drtcompanion/wiki/wiki.json`, built by `scripts/wiki/gen_wiki.py`).

## `item` block (any row that carries NBT)
| field | notes |
|-------|-------|
| `id`, `meta`, `count`, `damageable` | registry id, metadata/durability, stack size |
| `name`, `nameClean` | display name with/without `§` codes (colour → rarity hint) |
| `lore`, `loreClean` | `display.Lore` lines — the rendered stat lines; useful for cross-checking NBT values |
| `dupe` | first `dupe` hint value, or null (→ identity is by kind, not individually) |
| `nbtHash` | 20-hex sha1 of the SNBT |
| `semHash` | sha1 without `durability` / `xp` — same dupe + different semHash = item really changed |
| `drType`, `tier`, `rarity` | DR root keys `type`, `tier`, `rarity` |
| `effectiveRarity` | `MYTHIC` (mythic=1), `RED_MYTHIC` (mythic=2, transcendence), else `rarity` |
| `hints[]` | `{field, path, type, value}` for every key named dupe/origin/modifiers/enchant/level/rarity/augment(ation)s/mythic/tier/type/id/uuid/soulbound/untradeable, matched case-insensitively and with any `namespace:` prefix stripped, **anywhere** in the tag except vanilla roots (`ench`, `AttributeModifiers`, `display`, …). `path` shows where DR actually stores each field |
| `origin` | `{raw, parsed, category, player, context, ts, tsUnit, tsMs}` — formats documented in FINDINGS.md of the 1.12.2 source (tag v1.2.2) |
| `mythic` | raw `mythic` int (1/2 seen) or null |
| `nbt` | the full tag as plain JSON (exact NBT types: see `nbt_keys.json`) |
| `snbt` | Mojang SNBT string (keeps type suffixes like `1b`, `3L`) |

## Events
| event | file | extra fields |
|-------|------|--------------|
| `acquired` | items | `source` (`pickup`/`server`), `slot`, `isNewDrop`, `originAgeMs`, `item`, `context` |
| `transferred_in` | items | arrived from a container / GUI (bank, realm chest, merchant, trade): `source`, `slot`, (`delta`), `item`, `context` — never counted |
| `reacquired` | items | `source`, `slot`, `dupe`, `nbtHash`, `nbtSameAsLastSeen`, `prevNbtHash`+`item` if changed, `context` |
| `modified` | items | `slot`, `prevNbtHash`, `prevSnbt`, `item`, `context` — orb/enchant/augment applied in place |
| `stack_gain` | items | `source`, `slot`, `delta`, `total`, `item`, `context` — non-dupe items (gems, orbs, scrolls) |
| `removed` | items | `dupe`, `nbtHash`, `name`, `lastSlot`, `screen`, `container` |
| `duplicate_dupe` | items | `dupe`, `slots[]`, `item` — **same dupe id in two slots at once** |
| `baseline` | snapshots | `reason` (`join_grace`/`bulk_sync`), `slot`, (`total`), `item` |
| `dump` | snapshots | `scope` (`inventory`/`container`), `container`, `slot`, `item` |
| `kill` | kills | `attributed`, `outcome` (`died`/`removed`), `entityId`, `uuid`, `type`, `name`, `raw`, `x,y,z,cx,cz`, `distance`, (`hits`, `msSinceLastHit`, `fightMs`) |
| `session_start` | session | `modVersion`, `mcVersion`, `tzOffsetMin`, `playerUuid` |

### `context`
`screen` (GUI class), `container` (chest title, formatted), `pos {x,y,z,cx,cz}`, `heldSlot`,
`pickup` (only when source = pickup: `ticksBeforeInventory`, `amount`, ground `x,y,z,cx,cz`,
`groundAgeTicks`, `groundNbtHash`, `groundNbtSame`, `groundSnbt` if it differs — tells us
whether the server strips NBT from items lying on the ground), `recentKill` (latest logged death within
15 s: `msAgo` + `kill{t,name,attributed,x,y,z,uuid}`), `chat[]` (`{t,type,text,raw}`, last ≤5 s).

### Slot labels
`hotbar:0-8`, `main:9-35`, `armor:feet|legs|chest|head`, `offhand`, `craft:1-4`, `cursor`, `c:<n>` (container dump).

## Detection rules (what counts as "new")
- **Dupe-tracked** (item has a dupe hint): new = dupe id not seen this session → `acquired`.
  Seen before (banked, traded back, dropped and picked up again) → `reacquired`. Cleared on disconnect.
- **Non-dupe kinds**: key = item id + meta (`*` if damageable) + NBT hash; a total count increase → `stack_gain`.
  An in-place NBT change (lost N of the old kind and gained N of a new kind of the same base in one tick) is not logged.
- **Not drops**: anything appearing in the first `baselineGraceTicks` after join/respawn/world
  change, or more than 4 unseen dupe items appearing in one tick with no GUI open (an inventory resync).

## Kill rows (v0.2)
`attributed`, `via` (`melee`/`crossbow`/`mixed`; rows written before 3.1.2 say `bow` for the same thing), `name` (last real name, health bar and `[Lv N]` stripped), `nameKnown`,
`level`, `tier` (from level), `bold`, `raw`, `rawAtDeath`, position, `otherPlayersNearby` (≤32 blocks), `hits`, `msSinceLastHit`, `fightMs`.

## events.jsonl (`event: chat_event`, `kind`)
Since map P0 (2026-11-30, additive, schema unchanged): `chat_event` rows of kind `region` and `zone`, and every `event: chat` row in chat.jsonl, carry the player position `px`, `py`, `pz` (2 decimals) when a player exists — the map module learns region edges (with Y) from where those lines fire.

Since H1 (additive, schema stays 10): every capture row carries `shard` (the shard the tab header names: `NA-1`, `EU-SUB-1`, `NA-TEST`, `LOBBY-1`) once it is known; rows written before the header was read have none.

Since modular E7 (additive, schema stays 10): a `chat_event` row written through `ChatRow` carries `v` (the row layout version, `1`) and, when a rule of the chat table read the line, `src` (the registry key of that rule, `drtcompanion:chat/<group>/<rule>`, for example `drtcompanion:chat/drops/portal_shards`). A row of the same kind written without a rule (a zone popup) has `v` only. Readers ignore unknown keys; the key of a rule is the one in `build/patterns.json` (`./gradlew dumpPatterns`).

`gems_received{amount}`, `gems_spent{amount}`, `gem_tax{amount,to}`, `territory_bonus{amount,territory}`, `gem_find_proc`,
`portal_shards{amount,from,bold,namedElite,eliteTier}`, `killed_announce{name,bold}`, `elite_kill{name,bucket,namedElite,tier,via}`,
`drop_announce{data:{mob,mobBold,namedElite,label,itemName?,derived?{slot,tier,tierSource,rarity,level},item?}}` (tier from the material — copper T1 since 2026-11 — else the `Rare [Lv 18]` level; slot `CROSSBOW` since 2026-11), `status_effect{target:"self"|"mob",mob?,effect,value}` / `status_effect_end{target,mob?,effect,durationMs}` (DR glyph HUD effect icons, 2026-11), `guild_material{amount,material}`, `fish_examine`,
`fish_caught{fish}`, `mining_saved`, `mining_failed`, `profession_level{tool,level}`, `key_chest{x,y,z}`,
`loot_slime_ambush`, `summoned{what}`, `proc{source,result,mythic,booster?}`, `collection_bin{item}`, `dungeon_enter{dungeon}`, `dungeon_complete{dungeon,clearMs}`, `dungeon_left{player,dungeon}`, `bought{item,amount}`, `zone{zone,rule}`, `alignment{alignment}`, `elite_called{name}`, `region{text}`, `gem_note_created{amount}`, `gem_notes_combined{parts,value}`, `xp_gain{xp,killTier,progress}`, `profession_xp{profession,xp,progress}`, `zone{zone,via?,text?}` (via title / subtitle / hologram), `elite_spawn{name,by,namedElite,x,y,z}`, `shard{shard}`,
`hot_zone{zone,remaining}`, `elite_area{elite}`, `pvp_kill{victim,weapon}`, `pvp_death{killer,weapon,stack?}` (`stack`: the killer's weapon from the kill line's hover, SNBT, since 2.44; the Runs menu shows it with its tooltip). Since 2.13.0: `relic_proc{kind,text,relic}` (kind: weaponConvert, armorConvert, enchantedDrop, namedElite, portalShards, lootSlime, realmbinder, duplicate, rarityUpgrade, tabletExtra, `other: …`), `resurgence`, `lure{fish}`; run counters `relicProcs.<kind>`, `mining.resurgence`, `fishing.lure`. Plus `event: player_death{via}` and `event: chest_opened{type,byClick,x,y,z}`.

## runs.jsonl (`event: run_summary`)
`runId`, `runNumber`, `startedAt`, `endedAt`, `durationMs`, `startReason` (`manual` / `left_safe_zone:<ZONE>` / `dungeon: <name>` / `conquest: <name>`),
`endReason` (`manual`/`new_run`/`entered_safe_zone`/`unclean_shutdown`/`dungeon_ended`/`conquest_ended`/`left_conquest`; empty automatic runs are discarded; runs survive
relogs and are resumed after a crash within `runResumeMinutes`),
`start`/`end` positions, `perHour{kills,gemsReceived,gearDrops,portalShards}`, `dungeonModifiers[]` (3.1.0: the latest dungeon's modifier lines; absent when none), `conquest` (3.1.2, only on a run a conquest started; below), `badges` (3.1.2; below), `counters`:

| counter | keys | source |
|---------|------|--------|
| `gems` | received, taxedToGuild, territoryBonus, gemFindProcs, spent, inventoryGain | chat (+ inventory) |
| `experience` (total, gains, popupXp, popups), `experienceByTier` | chat `+ N EXP [a/b]` (popups = cross-check) | chat |
| `drops` | gear, orbs, tablets, enchantScrolls, potions, gemPouches, keyFragments, riftFragments, teleportBooks, ore, fish, … | NBT |
| `enchantScrolls` (`<name> Tn`), `gemPouches` (name without fill) | | NBT |
| `territoryBonusBy` | territory | chat |
| `gearDropsByTier` / `pureDropsByTier` | T1..T5 (pure = `Monster Drop` or `Reward` generated for you) | NBT |
| `gearDropsByTierRarity` (effective rarity), `mythicDrops`, `gearDropsByType`, `gearByOrigin`, `pureDropsByOrigin`, `namedEliteGear`, `flags.duplicated` | | NBT |
| `dropAnnouncements`, `announcedGearByTier`, `announcedGearByTierRarity`, `announcedGearBySlot`, `announcedOther` | includes drops you did not pick up | chat hover |
| `orbs` / `orbsByTier` | one key per orb: Orb of Alteration / Augmentation / Chaos / Nullification / Wisdom, Relic Orb (all seeded; new orb types appear under their own name) | NBT |
| `ores` (by name: Coal/Emerald/Iron/Diamond/Gold Ore), `oresByTier` | | NBT |
| `fish` | `<SPECIES> raw|cooked[/ITEM_FIND|GEM_FIND|SPEED]` (all 40 seeded), `fishByName` (all 40 Raw/Grilled names seeded) | NBT |
| `tablets` (`tabletType Tn`), `tabletsByName`, `potions` (`Tn name`) | | NBT |
| `keyFragments` (per keyType + `_total`), `riftFragments` (per tier + `_total`) | | NBT |
| `teleportBooks` (by in-game name, all 11 seeded), `teleportBooksByLocation`, `materials` (scrap), `otherItems`, `itemsByType` — MOUNT_SUMMON / JOURNAL / PORTAL_RUNE / tools never count | | NBT |
| `portalShards` (total), `portalShardsBySource`, `portalShardsByTier` | | chat |
| `namedEliteKills` | one key per named elite (all 54 seeded at 0), e.g. `Mitsuki, The Dominator: 1` | chat + kills |
| `namedEliteKillsByTier` | T1..T5 | |
| `lootSlimeKills` | bold "… Loot Slime" (Hoarding / Cursed), per name + `_total` | chat + kills |
| `eliteKills` | **normal elites**: any other bold mob / shard source not in the named-elite list, per name + `_total` | chat + kills |
| `kills` (total, attributed, soloInferred), `killsByTier`, `killsByMob`, `nearbyDeaths` | | entities |

Elite kills come from the portal-shard line (only the spawner/killer gets shards) or a bold-named mob you killed,
deduped per name over 15 s. `X has been killed.` is broadcast to everyone nearby, so it is logged but never counted.
| `dropAnnouncementsByMob`, `dropAnnouncementsByType` | | chat |
| `guildMaterials` | Logs, Clay, Planks, Ceramic… | chat |
| `mining` (oreMined, oreSaved, failed, xp, levelUps, `reachedLevel N`) | pickaxe | chat + NBT |
| `fishing` (catchesExamined, caughtMessages, fishCaught, xp, levelUps, `reachedLevel N`, `fortune` = "Your Fortune made it a <fish>." procs), `fishCaughtMessages`, `fishFortune` (by upgraded fish, e.g. "Herring of Agility") | rod | chat + NBT |
| `misc` | keyChestsUnlocked, lootSlimeAmbushes, `summoned: <mob>`, playerDeaths | chat / player |
| `dungeons` (`entered: <name>`, `completed: <name>`, `_completed`), `dungeonClearSeconds`, `bought` | | chat + titles |
| `procs` (`<source> -> <result>`, plus `mythic` total), `mythicProcs` (by source), `procsBySource`, `collectionBin` (by item), `eliteSpawns`, `alignmentChanges`, `zonesEntered` | | chat |
| `chestsOpened` (by type + `_total`), `chestLootByType`, `chestLoot` | | blocks + pickups |
| `gatherSource` | pickup / server | inventory |

Gathered = ground pickup or server-given (gems/ore/fish go straight to the inventory), and for dupe items an origin
no older than `freshDropMaxAgeSeconds`. Anything from a container or GUI (bank, realm chest, merchant, NPC, trade),
re-acquired items and dumps never count — DR loot chests spill their loot on the ground.

**`conquest`** (3.1.2, a run started by entering a conquest's world, `startReason` `conquest: <name>`; the run is named "<name> #n" in `run_names.json`):
`{name, near, location ("x, y, z", null when unknown), guild (your guild tag, null when unknown), finalBoard (true: the leaderboard DR printed when the conquest ended, false: the last one seen before you left), board: [{rank, guild (tag), guildName (the hover's first line, null without a hover), points, players: [{name, points}]}]}`.
`players` holds every player of the guild's hover, best first (the HUD shows the top three); `board` holds the rows DR printed (at most ten). Your player kills and who killed you are in the run's `pvp`, `pvpKills` and `killedBy` counters (the conquest says "was eliminated by", the same line shape as "was slain by"). A conquest run with a board is kept even when nothing else happened in it.
Old jar: `RunStore` and the 3.0.0 readers take the row as a JSON object, so the unknown field is kept and ignored (`RollbackTest`).

**`drops.jsonl` `stack`** (3.1.3, every new gear drop row): the dropped item as SNBT (`ItemSnbt.encode`), so the Runs menu shows its icon and exact tooltip. Rows from before have no `stack`; the menu rebuilds the item from `item`, `name`, `rarity` and `lore`.

**`badges`** (3.1.2, every new run summary): `{drop, died, kills}`: `drop` is the rarest `epic`, `legendary`, `mythic` or `red_mythic` gear dropped in the run (null when none; from the gear drop rows, tracked while the run runs), `died` is `misc.playerDeaths > 0` or `pvp.deaths > 0`, `kills` is `pvp.kills`. The Runs list's duplication-orb and rare badges (batch L) are not stored: they come from `counters.itemsByType.DUPE_ORB` and a `counters.gearDropsByTierRarity` key ending " RARE", so no format changed. A run from before has no field: the Runs list computes the same from its counters and `drops.jsonl` once per game session on first listing and does not rewrite `runs.jsonl` (append-only).

**Run names** (3.1.2, `run_names.json`, no format change): a run the mod started by leaving a safe zone is named when it ends from `kills.total`, `mining.oreMined` and `fishing.fishCaught`: a second activity with more than 34 % of the three joins the largest, larger first ("Mining & Farming"); otherwise the largest gives "Farming", "Mining" or "Fishing"; a run with none of the three stays "Run #n". Dungeon, conquest, manual and renamed runs are never renamed. The number continues per name.

## dungeons.jsonl (`event: dungeon`)
| field | notes |
|-------|-------|
| `dungeon`, `run` | dungeon name ("Bandit Trove", "Infernal Abyss"), run id it happened in |
| `boss`, `group`, `players` | from the slain/conquered broadcast and "Mob Health Scaling: 0.75 (2 players)" |
| `lootMultiplier` | "Loot Multiplier: x" at the end; else the completion multiplier; **1.0** when DR prints none (T1) |
| `baseLootMultiplier`, `completionLootMultiplier`, `mobHealthScaling` | from the entry block (null when not printed) |
| `completionTimeSec`, `completionTimeSource` | DR's "Completion Time: 33m 10s" (`server`) or entry→completion measured by the mod (`measured`) |
| `killScore`, `killRank` | from "Kill Score Leaderboard" |
| `scores[]` | 3.1.2: every row of the leaderboard, `{rank, player, score}` in DR's order (absent when the dungeon printed none); Run details lists them. An older row has none; the 3.0.0 jar ignores the field |
| `transcendenceChancePct`, `transcendenceDropped`, `transcendenceOrbs` | the chance DR announced **and** whether one actually dropped |
| `wisdomDropped`, `wisdomOrbs` | Orb of Wisdom in the rewards |
| `scrap`, `gear`, `otherDrops`, `rewardGems` | reward breakdown ("+122G" → rewardGems) |
| `rewards[]` | `{name, kind (wisdom/transcendence/scrap/gear/other), tier, rarity}` — from "<you> has received: SHOW" hovers + collection-bin lines (merged within 3 s) |
| `modifiers[]` | "Dungeon Modifiers:" lines |
| `endReason` | `left` / `teleported_out` / `re-entered` |

Run counters: `dungeons` (`entered: X`, `completed: X`, `_completed`), `dungeonClearSeconds`, `dungeonRewards`
(Orb of Wisdom, Orb of Transcendence, scrap, gear, other, gems).

`areasVisited` — area title popups entered during the run; `zone` events include WARZONE.

## Diagnostics: `core/diag/<launch-id>.jsonl` (modular F2)
- One file per game launch in `drt-companion/core/diag/`, named by the launch id (a random UUID, not derived from the account or machine). Line 1 is `{"v":1,"type":"resource","mod":…,"minecraft":…,"loader":…,"fabric_api":…,"java":…,"os":…}`; every other line is a `DiagEvent` (`v` 1): `ts`, `sev`/`sevN` (OpenTelemetry names and numbers), `mod` (`drtcompanion:<module>`), `kind`, `event` (`<module id>/<event>`), `msg` (constant template with `{}`), `args`, optional `exc` (`type`, `msg`, `fp`, in-mod `stack`) and `ids` (`launch`, `session`, `run`, `op`), `thread`.
- Written: every WARN and ERROR, and INFO events of kind `lifecycle` (launch start and stop, world join and leave, `Failures.info`). Own player name, other names, UUIDs, addresses and home folders are scrubbed before writing; chat text never. Written on a background thread; a file stops at 10 MB (then only ERROR), and a write failure ends it for the launch.
- Pruned at start: at most 10 launch files, 14 days (modification time) and 50 MB in total. The memory rings (4,096 events, 256 WARN and up) are not on disk.

## Running sentinel: `core/diag/running.lock` (modular F3)
- Two text lines: the launch id and the game's process id. Created at launch, deleted at a clean `CLIENT_STOPPING`. Found at the next launch with a process id that no longer runs, it means the previous launch crashed: a `launch.previous_crash` WARN event goes to the diagnostics and the title screen shows one notice. Not versioned, never read for anything else, safe to delete.
- The crash report of the game gets "DRT Companion" lines in its System Details (mod version and launch id, guard states, top failure groups, upgrade state); nothing is written for them.

## Safe mode, crash streak, module search: `core/diag/safe-mode.txt`, `crash-streak.txt`, `bisect.json` (modular D4)
- `safe-mode.txt`: one line, written by Diagnostics, "Restart in safe mode" and deleted at the start it applies to, so safe mode lasts one launch. `-Ddrtcompanion.safe=true` does the same for every launch that has the option. In safe mode every module is held off in memory (`ModuleOverlay`); `config/drtcompanion.json` is never changed, so the next normal launch has the modules as they were. Item protection is off with the rest. "Leave safe mode" deletes a flag written again; with the option the player removes the option. Safe mode is never entered on its own.
- `crash-streak.txt`: one number. A launch that finds the previous `running.lock` still there adds one, any other launch writes 0. At 2 Diagnostics offers safe mode (fixes "Restart in safe mode" and "Dismiss", which writes 0). The lock cannot say which code crashed, so the offer reads "the last two launches crashed with the mod loaded", not "DRT crashed it".
- `bisect.json`: `{"v":1,"step":n,"suspects":[ids],"keptOff":[ids],"held":[ids]}` of the module search. Modules in `held` are off for the session (switches untouched); the next launch resumes the step. A finished search keeps the answer here until the player turns the module off or dismisses it; Stop (or the end of the search with no answer) deletes the file. `v` is informational, nothing checks it. An unreadable file is no search.
- Per-module verbose logging is not a file: `diagnostics.verbose.<module id>` is a switch in `config/drtcompanion.json` (default off, a module under it follows it). A verbose line goes to `latest.log` at INFO with a `[verbose]` mark, and to the launch file as a DEBUG event of kind `verbose`.

## Bug report: `core/diag/reports/report-<yyyyMMdd-HHmmss>.zip` (modular D2)
- Written only when the player presses Save in the preview (Settings, Diagnostics, Create bug report); the newest 5 zips are kept. Nothing is uploaded: the player sends the file themselves.
- Members: `summary.txt` (mod, API, game, loader, Fabric API, Java, OS family, jar shape, launch and session ids, module states, open issues, top 10 failure groups), `events.jsonl` (the recent events and errors of the rings, the diagnostics line format), `config.json` (values kept; text values scrubbed), `debug-tail.txt` (only when the Debug module is present) and `chat.txt` (only when "Include chat" is ticked).
- Scrubbed before the text exists: the own name is `<self>`, other players `<player#n>`, UUIDs `<uuid#n>`, IPs `<ip>`, the server address `<server>`, home folders `~`. Chat lines in `events.jsonl` read `<chat omitted>` unless chat is included. The clipboard summary (at most 1,800 characters) is the same text shortened to the top 3 failure groups.

## Upgrade to 3.2.0 (modular S4)
- Before the first step the mod copies the whole config file and the whole data folder to `<.minecraft>/drt-companion-backup/pre-3.2.0-<yyyy-MM-dd_HH-mm-ss>/` (`config/` and `data/` inside), outside the data folder so nothing moves it. After a successful run only the two newest `pre-3.2.0-*` folders stay (the older ones are deleted and logged); a failed run deletes nothing, and a folder whose name does not match is never touched. If the disk is too full (folder size plus 64 MB) nothing is migrated, the mod keeps running on the old data and shows how much is needed.
- Each step is recorded once in `upgrade.json`, so a test jar built at another batch applies only the steps it has not seen. A failing step restores the data and config from the backup and the log to what it was before the run.
- The `completed` marker is written only after a launch that ran every step, reached the title screen and exited cleanly; until then the state is `pending`. A fresh install writes it at once.

## Size of the data folder (D3.7, Q20)

Nothing else limits the data folder, so debug sessions are cleaned up by age. A debug session is a folder `debug/<ts>/`, or the whole
`outside-runs/<day>/debug/` folder (one session; a delete never touches the rest of `<day>/`). A `debug/<ts>/` age counts from `startedAt`
in its `session.json` (the folder name when there is none), never the modification time; a day's `debug/` is as old as the end of that
day, and a day name that is not a strict `yyyy-MM-dd` is never deleted, nor is today's folder or the open session. A session older than
`capture.debugKeepDays` days (default 7, 1 to 365) is deleted at game start (`capture.debugPruneAuto`, default on) and by the Settings
button "Delete debug sessions older than N days" (two clicks); each deletion is logged with its size. `runs/<id>/` and the other files of
`outside-runs/` are not looked at. Settings > Telemetry shows the sizes of `outside-runs/` and `debug/`.

### Smaller logs (3.1.3 batch F)

Three measures keep the logs small; each is readable by the mod's `Jsonl` and the repo scripts' `scripts/jsonl_io.py`, and none rewrites an
existing file into a new form (files written before 3.1.3 stay as they are, and read as before).

- **Items stored once per file** (`core.io.ItemRefs`). In `containers.jsonl` (debug sessions) and `snapshots.jsonl` (per-run and day
  folders) the full item object (`ItemRecord.toJson`: name, lore, nbt, snbt, components) is written the first time its content is seen in a
  file, with an extra `"ih"` (20 hex digits, SHA-1 of the item without `count`); every later row holding the same item writes
  `{"ref":"<ih>","count":n}` in its place. The definition is always earlier in the same file (a writer only refers to what it wrote since it
  opened the file; a file reopened later starts again with full items). A reader rebuilds the full row with `ItemRefs.Resolver` /
  `Jsonl.readResolved` (Python: `jsonl_io.rows`); a reference without a definition (a file cut at the front) is left as it is. A row
  without `ih` / `ref` is an old plain row. `items.jsonl` is not stored by reference (its items are mostly unique; measured no saving).
  3.0.0 and 3.1.x never read these two files (D3: nothing to migrate; the old jar ignores them).
- **A container opened again with unchanged contents** writes a short `container_same` row (`title`, `screen`, `slots`, `items`, the
  usual envelope) in `containers.jsonl` instead of the full dump; a changed container is dumped in full as before. The memory is per
  title and per debug session folder.
- **Compressed closed logs.** At game start (`capture.compressLogs`, default on) every `*.jsonl` under `debug/` and `outside-runs/` that nothing
  wrote to for two days (its modification time) and that is not in the open debug session is written to `<name>.jsonl.gz` (temporary name,
  read back to the gzip CRC and length, moved into place atomically, then the original is deleted; a file that changed meanwhile is
  left). `Jsonl` (and so every mod reader, including the Dry seed and the vault-key replay) opens `<name>.jsonl` or, when only the
  `.gz` exists, that. `runs/<id>/` and the files outside `debug/` and `outside-runs/` are never compressed. **Rollback:** a 3.0.0 jar
  does not open `.gz` (it sees no rows for that file, nothing fails: `RollbackTest`); `gunzip` the files to read that history again.
- **Debug size cap.** `capture.debugMaxMb` (default 2048, 0 = no cap, Settings > Debug): at game start (after the age prune and the
  compression) and when a debug session ends, the oldest debug sessions (by start; `debug/<ts>/` and old `outside-runs/<day>/debug/`)
  are deleted until all of them are under the cap; never the open session, nor the newest one even when it alone is over the cap. Each
  deletion is logged with its size.


## Colour themes (3.2.1)

`config/drtcompanion-themes/<id>.json` is a folder the player makes: one colour theme per file, the same format as the bundled
`assets/drtcompanion/themes/<id>.json` (see [bundled-data.md](bundled-data.md), Themes). `ThemeFiles` reads it once at startup and never
writes it, so a wipe or a clean-up leaves it alone. A file that does not parse, has a bad colour or an unknown role, or repeats an id is
skipped with one `[DRT/theme]` warning; the theme in use is the id in `ui.theme`, and DRT Classic when that id is not found.

## Headhunter coins (3.1.2)

`headhunter.json`: `{"version": 1, "characters": {"<id>": {"yours": N, "guilds": {"<guild tag, lower case>": N}}}}`. `<id>` is the same one-way digest of the player's UUID as in `tierlock.json` and `deaths.json`, never the UUID or the name. `yours` is the player's own Headhunter coins, `guilds` the guild's pool per guild tag (a character who changes guild does not see the old guild's coins). They are read from the "Headhunter Coins" item of the Headhunter HQ Merchant window each time it opens (which replaces the saved numbers) and changed by the guild chat lines (objectives completed, purchases) in between, also while the merchant is closed; they are written when they change and restored on join. A file that does not parse is kept as `.bad-<epoch ms>` and read as empty; a jar without the file ignores it (the 3.0.0 reader never opens it: `RollbackTest`). The setting is `ui.headhunterCoins`.

## Dungeon keys
`dungeon/keys.json` (Dungeon (Beta) module, key builder): `{version: 1, keys: [{tier, name, mods: {<MODIFIER_TYPE>: quantity}}]}`. `tier` is the dungeon's tier 1 to 5 (a key belongs to one dungeon); `mods` maps a modifier type (the wiki's name in upper snake case, `MONSTER_RARITY`) to its quantity (at least 1, never above the modifier's stack limit when set from the panel). A row without a valid tier or name is skipped; an unreadable file is kept as `keys.json.bad-<epoch>` and the list starts empty. The past runs shown next to the keys are not stored: they are read from each run's `dungeons.jsonl`.

`dungeon/storage.json` (key builder, have / need): `{version: 1, pages: [{page, tier, mods: {<MODIFIER_TYPE>: count}}]}`. One row per storage page (`page` is the n/m of the container title `Dungeons and Realms (n/m)`, e.g. `1/2`) and dungeon (`tier` 1 to 5); `mods` counts the modifier items last seen on that page (at least 1). A page seen again replaces all of its rows; a page with no items yet is not read. A row without a page or a valid tier is skipped; an unreadable file is kept as `storage.json.bad-<epoch>`.

## Dry counters (3.1.2)

`dry.json`: `{"version": 1, "characters": {"<id>": {"seeded": <epoch ms>, "kills": {"T5": 160, "E|Mayel, The Cruel": 12, "D|Bandit Trove": 340, "D|*": 900}, "marks": {"T5": {"at": 120, "last": <epoch ms>, "drops": 3}, "T5 RARE": {...}}}}}`.
`<id>` is the same one-way digest of the player's UUID as in `tierlock.json` and `deaths.json`, never the UUID or the name. `"rules"` (added in 3.1.2 round 4; absent = 1) is the version of the counting rules the counters were built with: 1 counted every overworld kill, 2 leaves out the kills of rift and gateway mobs. A character whose `rules` is below the jar's is read from the history again once (the file is copied to `dry.json.bak` first, the first copy stays), then written with the new `rules`; an older jar ignores the field. A **counter** (`kills`) is the
number of kills counted since the tracker started (`T1` to `T5`: kills of that tier in the overworld, not counting the mobs a rift or an infernal gateway spawns; `E|<named elite>`: kills of that elite; `D|<dungeon>`
and `D|*`: mythic rolls, one for every mob you killed in a completed run of that dungeon, and all dungeons together). A **mark** says where the counter stood
at the last drop: `at` is its value then, `last` the time of the drop (epoch ms, 0 = none seen) and `drops` how many were seen; what the Dry tab shows is the
counter minus `at`. A tier-and-rarity mark (`T5 RARE`, rarities `COMMON` ... `MYTHIC`, `RED_MYTHIC`) reads its tier's counter. `lootSeeded` records the additive loot streak replay. `professionSeeded` marks the replay for successful Mining and Fishing Treasure Find streaks. Test-shard keys end in `-test`. `seeded` is when the recorded history
was read into the character's counters (0 = not yet): it is read once, from the runs' `kills.jsonl`, `events.jsonl` (the `elite_kill` rows), `drops.jsonl` and
`dungeons.jsonl` (also under `outside-runs/`), for the rows that carry the character's name, and never again; a reset keeps `seeded`, so the history does not come
back. A file that does not parse is kept as `.bad-<epoch ms>` and read as empty; a jar without the file ignores it (the 3.0.0 reader never opens it:
`RollbackTest`). The setting is `ui.dryTracker` (Settings, Dry, on by default); a 3.0.0 jar keeps the key it does not know when it saves
the config. The rules and the seeding's precision are in [modules/dry.md](modules/dry.md).

## Death messages (3.1.2)

`deaths.json`: `{"version": 1, "characters": {"<id>": {"deaths": N}}}`. `<id>` is the same one-way digest of the player's UUID as in `tierlock.json`
(`player.accountHash`), never the UUID. `deaths` counts the deaths the mod saw for that character, the first one being 1; it is raised on every death
(the death-penalty line or the health check, once per 10 s) whether or not the "Death messages" setting is on, and is not rebuilt from older runs. The
file starts at the first death after the update. A file that does not parse is kept as `.bad-<epoch ms>` and read as empty; a jar without the file ignores
it (the 3.0.0 reader never opens it: `RollbackTest`). The setting is `ui.deathMessages` (Settings → Quality of Life → Fun, on by default); a 3.0.0 jar keeps the
key it does not know when it saves the config.

The messages themselves are bundled, not written: `assets/drtcompanion/death/death_messages.json` ([bundled-data.md](bundled-data.md)).

## Headhunter coins (3.1.2)

`headhunter.json`: see [data-files-rows.md](data-files-rows.md#headhunter-coins-312).

## Dry counters (3.1.2)

See [data-files-rows.md](data-files-rows.md#dry-counters-312).

## Tierlock and chat history (3.1.1)

`tierlock.json`: `{"version": 1, "characters": {"<id>": {"read", "usable", "unlocked": [2, 3], "timed": {"4": <epoch ms the timer ends>}, "needs": {"4": {"dungeon", "level"}}}}}`.
`<id>` is a one-way digest of the player's UUID (the same as `player.accountHash` in the config), never the UUID. `read` is whether `/tierlock`
was read for that character, `usable` the highest tier the last level-up line allowed, `unlocked` the tiers whose dungeon is done, `timed` the moment
each timed unlock opens (the countdown runs on across a relog), `needs` the dungeon (absent when it is done) and level a tier asks for. A
reading of `/tierlock` replaces `unlocked`, `timed` and `needs`. The mod never sends the command. A file that does not parse is kept as
`.bad-<epoch ms>` and read as empty. A jar without the file ignores it.

`chat/<yyyy-mm-dd>.jsonl` (local day): one row per line, `{"v": 1, "t": <epoch ms>, "ch": "main" | "guild" | "party" | "messages", "raw": "<text with § codes>", "item": "<SNBT>"?}`. `main`
is what the vanilla chat showed (a line the mod moved to the EXP, DMG or DRT section or hid is not kept); `guild` is the guild section, whose lines may carry the
hover item (`item`, the stack as SNBT); `party` (DR's `<P>` chat) and `messages` (every `FROM ...` / `TO ...` private message) are the sections of the same names, with `item` too. Written one row at a time on a background thread. On join the newest 5,000 `main`, 2,000 `guild`, 1,000 `party` and 1,000 `messages` rows are put back (oldest first,
followed by a "— earlier —" line that marks where the session starts), straight into the chat component and the section: no chat event fires, so nothing is parsed, logged or counted a
second time. Days older than 7 are deleted on join unless `ui.chatKeepHistory` is on; the Settings button "Clear chat history" deletes them all. The rows hold the line without its time prefix; a restored line gets its own time (the row's `t`) as `[hh:mm]` in front when `ui.chatTimestamps` is on. The
files are private data on the player's machine, like the runs. A jar without this feature ignores the folder.

## Profile log

`profile.jsonl` (the capture folder) (`v: 1`): `{v, schema, event: "profile", t, session, seq, server, run, player, shard?, dim, character, reading}`, the usual envelope plus `character` (the same digest as `dry.json`'s `<id>`, with `-test` on the test shards) and `reading`: `{page: overview|skill_tree|trinkets, stats?: [{name, total, sources: [{label, kind, value}]}], nodes?: [{name, kind, rank, max, current, next, tree?}], trinkets?: [{slot, name}]}`. One row per page reading that differs from the last row written for the same character and page this session, the first reading of a page in a session included; a timed buff in a breakdown (fish buff, hot zone) and the totals alone are no change. The Shards page is not logged. The guild name and the join date of the overview are not read, so they are not stored. Written only while "Save runs to disk" is on.

## Statistics counts

`statistics.json` (the statistics folder): `{"version": 1, "characters": {"<id>": {"seeded": false, "rows": {"T1|elite=false,tier=3": {"trials": 120, "hits": 9, "ifHits": 1, "weight": 123.5}}}}}`.
`<id>` is `Identity.characterKey` as in `dry.json` (one-way digest, `-test` on the test shards, so test-shard play has its own entry). A row name is the table (`T1`..`T15`) and the key fields of `base_rates.json`, sorted by name (`StatsKey`); `ifHits` (only written when not 0) counts the hits on a kill with an Item Find line in tables T1, T2, T5 and T9; the counts are raw; `weight` (only written when not 0) is the sum of the weights of the row's trials (1 + Find/100 where a Find rerolls, doubled for an elite's gear and tablets, the Find of each kill's moment), the base of the expectation. `seeded` is false until the recorded history was read into the counts (the history start). Rows with no counts are not written; no name, position or item id is stored. Written at most every 10 s while playing, on leaving a server and on exit. Module: [modules/statistics.md](modules/statistics.md).

## Statistics export

`export-<yyyy-MM-dd>[-test].json` (the statistics folder; written by the settings action "Export my statistics" for the current character, replaced when made again the same day, test-shard characters get the `-test` name): `{"version": 1, "modVersion": "3.2.4", "baseFrom": "2026-12-03", "baseTo": "2026-12-27", "wipeStart": "2026-12-03", "shard": "main", "day": "2026-12-27", "rows": [{"table": "T1", "fields": {"elite": "false", "tier": "3"}, "trials": 120, "hits": 9, "ifHits": 1, "weight": 123.5}]}`.
Only rows with trials are listed. The file has no character key (`Identity.characterKey` is an account digest), name, uuid, chat, position or time of day; `day` and `wipeStart` are dates. Nothing is uploaded: the player sends the file, and `scripts/stats/pool_exports.py` pools the files they send.

## Find anchor

`finds.json` (the capture folder): `{"version": 1, "characters": {"<id>": {"sources": {"ITEM": {"[+6] <item>": 7.0, "Guild Village Weaponsmith": 10.0}, "GEM": {...}, "KEY": {...}}, "slots": {"head": "[+6] <item>"}, "trinkets": ["Amulet of Fortune"]}}}`. `sources` is the permanent breakdown of each find (the last Profile reading plus the changes since: armor swaps, own-guild perk upgrades, skill passives; timed buffs are never saved), `slots` the armor label each slot held at the last change (so a swap while the game was closed replaces the right share) and `trinkets` the sources that are trinkets (a trinket taken off is dropped on the next Trinkets page). `<id>` as in `dry.json`. A character starts from it as an estimate until the Utility page is read.
