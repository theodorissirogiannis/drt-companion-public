# Bundled data: generators and schemas

Covers: `src/main/resources/assets/drtcompanion/`, `src/statistics/resources/`, `scripts/map/`, `scripts/wiki/`, `scripts/stats/` · Checked against: 3.2.3

The data the jar ships under `src/main/resources/assets/drtcompanion/` (`wiki/`, `aliases/`, `lang/`; the map's data is the map module's, `src/map/resources/assets/drtcompanion/map/`) and the offline
Python scripts that build part of it. The files the mod writes for the player are in [data-files.md](data-files.md).

## Provenance and permission (public mirror)

The jar's data comes from Dungeon Realms (DR), the mod's own work, or public resources. The public repo's `NOTICE` states the
same. A DR administrator approved publishing the DR data with the mod; it is licensed for use with the mod only,
not under MIT.

| Data | Source | Permission |
|---|---|---|
| `wiki/wiki.json`, `wiki/dungeons.json`, `wiki/faq.json`, `wiki/guild.json` (`faq` and `tips` are in `src/wiki/resources/assets/drtcompanion/wiki/`, the rest in `src/main/resources`; `guild.json` is in the core because `GuildPerkLine` reads its find-perk steps) | DR's menus, the webapp API and the server's text | DR: included with an administrator's permission |
| `wiki/tips.json` | the server's ">> TIP" chat lines, word for word | DR: same |
| `wiki/item_ranges.json` | min and max of item stats, derived from recorded items | DR (its stat rules): same |
| `data/*.json` (mob types, named elites, relic perks, stat names, `shop_catalog.json`) | DR's game data and shops | DR: same |
| `map/*.json`, `aliases/regions.json` | DR's world (regions, NPCs, chests, ores, spawns, dungeons, village buildings), observed and measured | DR: same |
| `orbing/planner.json` | bonus modifier families, caps, per-kind type weights fitted from recorded items and shop listings, median orb and ore prices | DR (its item rules): same |
| `patchnotes.json` | links to the server's patch notes | DR: same |
| `death/death_messages.json`, `lang/`, `changelog.json` | the mod's author | MIT |
| `sounds/effects/*.ogg` (4 files) | public sound resources, free to distribute | listed in `public/assets.json` |
| `icon.png` | project icon made for the mod by its author (AI-generated, the author's own) | listed in `public/assets.json`; may be redistributed with the mod |
| `textures/hud/arrow_right.png` | the party frame's direction arrow (64 px, right-pointing), supplied by the owner | listed in `public/assets.json`; may be redistributed with the mod |

Minecraft's own textures are not in the jar: the map draws the game's items and entity textures at runtime. Fabric Loader and
Fabric API (Apache-2.0) are separate downloads. The map pack ("DRT Companion Map") is a separate download built by
`scripts/release/build_map_pack.py`; it carries DR's map data and the same permission applies.

## Themes (`assets/drtcompanion/themes/<id>.json`)

One colour theme per file, all checked against `schemas/theme.schema.json` (the schema's name is not the file's): `{"id", "name", "dark", "hudPair" (optional),
"roles": {"<role>": "#RRGGBB|#AARRGGBB"}, "tokens": {"<token id>": "#RRGGBB|#AARRGGBB"}}`. `id` is `[a-z0-9_]+` and also the value of
`ui.theme`; `roles` names any of the 18 `ThemeRole` keys (a role left out is derived for `hover` and `selected`, otherwise taken from DRT
Classic); `tokens` overrides single tokens by their id (`drtcompanion:core/accent`). `drt_classic.json` is the base and sets every role
to today's colours. `hudPair` (a light theme's) names the dark theme whose backgrounds the world HUD uses, so white HUD text stays readable. A player's files in `config/drtcompanion-themes/` use the same format (read only, bad ones skipped with a log warning).

The 14 bundled presets (`ThemeFiles.BUNDLED`): dark `drt_classic`, `catppuccin_mocha`, `tokyo_night`, `dracula`, `nord`, `gruvbox_dark`, `sakura`,
`emerald`; light `drt_classic_light`, `catppuccin_latte`, `tokyo_night_day`, `gruvbox_light`, `rose_pine_dawn`, `solarized_light`. Sakura and
Emerald are the mod's own (a vibrant accent on near-black). The others take their colours from the palettes of Catppuccin, Tokyo Night,
Dracula, Nord, Gruvbox, Rosé Pine and Solarized (all MIT or similarly permissive; credit: the Catppuccin, Folke Lemaitre / Tokyo Night,
Zeno Rocha / Dracula, Arctic Ice Studio / Nord, Pavel Pertsev / Gruvbox, Rosé Pine and Ethan Schoonover / Solarized authors). Some neutral
and accent values are adjusted a few steps so that body text reaches 4.5:1 and dim text 3:1 against `bg` (`ThemePresetsTest` checks every
file). A `dark: false` theme also darkens coloured text (see `docs/architecture.md`, text rule).

## Schemas

Every JSON file in the jar under `assets/drtcompanion/` (the `map/`, `wiki/` and `aliases/` data, `lang/en_us.json` and `changelog.json` and `patchnotes.json`, `death/death_messages.json`, `sounds.json`, the `data/` files, the `themes/` files; 44 files) has a
JSON Schema (draft 2020-12) in `schemas/<file>.schema.json`, written from the file and its reader (the key sets are closed, so a renamed or
missing key fails). `BundledDataSchemaTest` validates each file against its schema with networknt json-schema-validator 2.x (test scope
only), reads it through `BundledJson` with its own reader (every entry must arrive) and fails when a bundled file has no schema. The Python
generators in `scripts/` stay standard-library only, run with `python3 -I` and do not validate: the Java test is the only schema check
(Q18). The files are not versioned by the mod (they ship with the jar); `version` in `aliases/regions.json`, `region_ranges.json` and
`spawn_levels.json` is the generator's own.

The schemas are in `schemas/` (one per bundled file).

`data/*.json` (3.1.3 batch G) is the game knowledge that used to be Java tables; the inventory and what stays in code is in the private static-data review. All are hand-written (from the code they replaced), `{"version": 1, "_doc", ...}`, with a schema each and a test that the loaded data equals what the code had:
`named_elites.json` (`elites: [{name, tier}]`, the seed of `state/named-elites.json`, `NamedElites`), `stat_names.json` (`stats: [{key, label}]`, `StatNames`), `mob_types.json` (`types: [...]`, `MobTypes`), `shop_catalog.json` (`rarities`, `orbs`, `tablets`: `[{id, name}]`, `ShopCatalog`; the ore and fish tiers are `core.domain.Ores` / `Fish`) and `relic_perks.json` (`perks: [{kind, label, relic}]`, `StatPanel`). They are read through `BundledJson`; a missing file gives an empty table. To add a named elite, a stat label or a mob type, edit the file and run `./gradlew test`.

`lang/en_us.json` holds the keys of the key bindings (`key.*`) and, since 3.1.3 batch G, the texts of the Settings screen and the Move HUD editor: `drtcompanion.settings.<tab>.<row>.name` / `.desc` and `drtcompanion.settings.<tab>.title` (`SettingsTable`), `drtcompanion.hud.<element id>` (the host's layout ids), `drtcompanion.tab.<tab id>` and `.short` (`MainTabs`), `drtcompanion.menu.*` (row values, button faces, notes), `drtcompanion.stats.*`, `drtcompanion.debug.*`, `drtcompanion.map.*`, `drtcompanion.proc.*` and one family per screen (`drtcompanion.shopsScreen.*`, ...); the families are listed in the private static-data review. Code reads them through `core.io.Lang`: in the game `platform.text.LangBridge` answers from the selected language (Minecraft loads `lang/<code>.json` from the jar or a resource pack and falls back to en_us), without it (tests, the Python scripts) the English file answers; a key nobody has shows as itself. `LangKeysTest` and `MainTabsLangTest` fail when a key the code uses is missing or a key of the file is unused. Texts that are still in code are listed in the private static-data review. A resource reload (also a language change) rebuilds the Settings tabs; texts in static fields change at the next game start.

`changelog.json` is hand-written: `{"version": 1, "entries": [{"version": "3.1.0", "summary"?, "sections"?: [{"heading", "items": [...]}]}]}`,
newest version first, read by `Changelog.load` (`core/text`) and shown in the menu's Changelog tab (`GuiChangelog`). An entry has a
one-line `summary` or sections (Improved, Fixed, Added) of short player-facing items. Add the next release's entry on top when it is
released; `ChangelogTest` pins the current file.

`death/death_messages.json` is the owner's death, kill, drop, level-up and enchant messages, hand-written and shipped as he wrote them (`schemas/death_messages.schema.json`): `{"_doc", "version": 1, "messages": [{"line", "label", "text", "condition", "on", "when"}]}`.
`line` is the line of his notes, `label` and `condition` his words next to the text, `text` the message; `on` is `death` or `kill`; `when` is the implemented
condition, a list of atoms that must all hold (none = any death), which `_doc` lists and `DeathMessages.known` pins. Line 80 (three successful Chaos orbs or +4 to +6
without a protection scroll) is not in the file: DR prints no success line the mod could count, so it waits for data D4 (a debug session of that enchanting). Read by
`DeathMessages` (`feature/qol/death`); a message is added or changed by editing the file, with its atom if it needs a new condition.

`sounds.json` (3.1.3 batch C) defines the mod's own sound events for the proc sounds, in Minecraft's sounds.json format: `{"proc.item_find": {"sounds": [{"name": "drtcompanion:effects/item_find", "type": "file"}]}, ...}`. Each event plays a bundled Ogg Vorbis file, `assets/drtcompanion/sounds/effects/<kind>.ogg` (four small files; their source and licence are not recorded yet, see `public/assets.json`). A player's own `.ogg` or `.wav` replaces one from the Effects settings (see [data-files.md](data-files.md), "Custom sounds"). A resource pack replaces one by its own `assets/drtcompanion/sounds.json` (see [modules/hud.md](modules/hud.md), "Proc sounds"). `ProcKindTest` checks that every proc kind has its entry; `schemas/sounds.schema.json` pins the shape.

`patchnotes.json` is a hand-written summary of DR's patch notes: `{"version": 1, "title", "date" (yyyy-MM-dd), "source" (the page's URL), "sections": [{"heading", "items": [...]}]}`,
read by `PatchNotes.load` (`core/text`) and shown in the menu's Patch notes tab (`GuiPatchNotes`), which also links to `source` through vanilla's
confirm-link screen. It is a concise summary in our own words under the page's own section headings, not a copy. The mod makes no web request: the
copy is refreshed only when the owner asks. To refresh: read DR's page, rewrite `patchnotes.json` (new `title`, `date`, `source` and sections),
update `PatchNotesTest` if the title or date is pinned, and mention it in the changelog.

`map/village-buildings.json` is hand-written: `{"version": 1, "buildings": [{"name", "npcs": [...], "multiple"?}]}`, read by `VillageBuildingTable.parse` (`feature/map/obs`). `name` is DR's own `"multiple": true` marks a building a village can build more than once (Lumber Yard, Timber Yard, Clay Yard, Stone Yard, Grain Silo): each spot of its NPC is its own row. The NPCs of the storage yards, the Logging Camp, the Farm, the Ceramic Workshop and the seven Headquarters NPCs were assigned by the owner from the Blueprint Merchant's descriptions and the storage NPCs' speech; the Headquarters is placed at its first-listed NPC (the Cartographer, nearest the middle of the group).
building name ("Weaponsmith", "Lumber Mill", "Headhunter Hq"); `npcs` are the guild NPCs (by their nameplate name) that stand in it, the main one first. In a guild village
the map places a building at the position of the best-ranked of its NPCs it has seen there, so the table decides which NPC means which building and the village decides where.
It was built from the DOG guild's village (the one with every building) and the chat lines of its NPCs; an NPC is listed only when the building is certain from what DR says
(the NPC's own lines, the building's upgrade messages, the shop window's title, or the NPC's name). To add one: add the NPC to its building's list (or a new building), then run `./gradlew test`.

## Generator scripts

Offline Python under `scripts/` (standard library only, run with `python3 -I`). Tests: `python3 -B -m unittest discover -s scripts/map`
`python3 -B -m unittest discover -s scripts/wiki` and `python3 -B -m unittest discover -s scripts/stats`. Each script's header says what it reads; the inputs (database backups, debug
sessions, the owner's lists) are never committed.

| Script | Writes |
|---|---|
| `scripts/map/gen_markers.py` | `map/markers.json`, from a plain-SQL database backup (`--from-sql`; `scripts/dbcopy.py` reads only the named world tables) |
| `scripts/wiki/gen_wiki.py` | `wiki/wiki.json` (regions, sub-regions, tablets, elites), from menu dumps and the backup; `--transmuted items.jsonl…` (also with `--base`) adds each named-elite piece's hidden rarity (`grade`) and its red mythic's base stats and rarity (`red: {base, grade}`) from items logged before and after an Orb of Transmutation |
| `scripts/wiki/gen_dungeons.py` | `wiki/dungeons.json`, from `data/wiki-dungeons/` (read by `WikiDungeons`; the `modifiers` object by `core.domain.dungeon.DungeonModifiers`) |
| `scripts/wiki/gen_guild.py` | `wiki/guild.json`, from the webapp's public Guild Village API (the one script that reads the network; the mod itself never does) |
| `scripts/itemdb/build_item_stats.py` | `wiki/item_ranges.json` (and the webapp's `docs/data/item-stats.json`), from the owner's recorded items; read-only, stdlib only |
| `scripts/map/gen_subregions.py` | `map/subregions.json` and the sub-region part of `wiki.json`; mapping `scripts/map/subregion_map.json`, tier review `scripts/map/subregion_tiers.csv` |
| `scripts/map/gen_npcs.py` | `map/npcs.json`, from debug captures (`--debug DEBUG_DIR`) |
| `scripts/map/gen_spawn_levels.py` | `map/spawn_levels.json`, from the owner's spawner and elite lists; `check_spawn_levels.py` re-checks its rule against a player's spawn areas |
| `scripts/map/bake_dev_regions.py`, `bake_region_ranges.py` X
| `scripts/map/gen_ores_extra.py` | `map/ores_extra.json`, the ore supplement: the owner's veins of chosen sub-regions (`--obs OBSERVATIONS --subregion "Dead Peaks\|Steelpeak Mines"`, default the five Dead Peaks and two Al Sahra sub-regions listed in the script), from `ores.json` and the paint tool's `regions-dev.json`; schema `schemas/ores_extra.schema.json`, merged by `OreExtras` / `OreTracker` |
| `scripts/map/gen_chest_keys.py` | `data/standby/chest_keys.json` (not shipped, see `data/standby/README.md`) |
| `scripts/map/vault_keys.py` | offline replay of the vault key statistics (numbers only) |
| `scripts/fixtures/make_*fixtures.py` | the scrubbed test fixtures |

### Orbing planner data (`orbing/planner.json`)
The orbing planner's baseline (`core/domain/orbing/BonusRules`, schema `schemas/planner.schema.json`): the exclusive
families (element, vs., defence, find, and `crushing_execute` and `chain_impale`, which have no affix), the attributes, the
line cap per rarity, per item kind each modifier type's relative integer draw weight (only ratios matter) and its share (the
chance the type is on a legendary Alteration roll), and median prices per tier (Alteration, Augmentation, Nullification,
the affix ore). The weights are a maximum-likelihood fit to 9,477 Alteration rolls recorded with the orbtools Sample
(1,000 legendary rolls per kind, 1,477 sword planner rolls), 2026-12-26, under the model: line count uniform 1..cap,
weighted draws without repeats, one per family; the fit script is not kept. The player's own rolls refine the weights in
play (`PlanWeights`, the baseline worth 1000 rolls).

### Skill catalog (`skills/trees.json`)
DR's four class skill trees, read by `core/skills/SkillCatalog` (pure; a missing file gives an empty catalog). Schema:
`{"version": 1, "nodes": [{"class": "Rogue|Reaver|Warrior|Paladin", "name", "kind": "passive|modifier|ability", "max", "description", "cooldownSeconds"?}]}`,
sorted by class, kind and name. 99 passive and modifier nodes (Rogue, Reaver, Warrior 25; Paladin 24) and the four class abilities (kind `ability`: the "Active:" hover on the swap key, with `cooldownSeconds` from its "Cooldown: N Seconds" line; `SkillCatalog.abilities()`, apart from `all()`; the drop-key dashes are not read). It holds only DR's node text: the
description is the first paragraph of the node's hover, lines joined into one sentence, without the `Current:` / `Next Level:`
lines, the click hint or anything about a player. A fixed copy: nothing updates it from the game. Regenerate when the owner
decides, from debug rows of the "Profile > Skill Tree" dialog (a private capture, never committed):
`python3 -I scripts/skills/build_trees.py <dialogs.jsonl> > src/main/resources/assets/drtcompanion/skills/trees.json`
(rules ported from `SkillTree`; tests `python3 -B -m unittest discover -s scripts/skills`, fixture with invented node text).

### Guild tab data (`wiki/guild.json`)

`python3 -I scripts/wiki/gen_guild.py [--base URL] [--from-dir SAVED] [--out FILE]` reads the webapp's public, login-free API (default base `https://drtheorywebappnode.vercel.app/api/v1`, the server of the webapp's `docs/api/openapi.yaml`) with plain GET requests and a generic User-Agent (`drt-companion-gen/1.0`), and nothing else is sent: `/game-rules` (tier names), `/guild-village/tier-layout?tier=1..5`, `upgrade-path?tier=1..5`, `structures`, `materials`, `build-costs`, `structure-levels`, `storage-prereqs`, `config` and `building-perks`. If the API cannot be reached the script stops and leaves the file as it is. Refresh by running it and committing the file; `--from-dir` re-reads saved responses (`layout<N>.json`, `path<N>.json`, `structures.json` ...). Tests: `python3 -B -m unittest discover -s scripts/wiki`.
`{source, generated, config{rationMinutesPer, rationBreadCost, rationUnlockHqTier}, tiers[5]{tier, label, minX, minY, maxX, maxY, buildings[{id, name, x, y, w, h, tier}], path[{name, count, newCount, tier, action}]}, structures[29]{id, name, type, dimensions, description, functionality, levelSynced, hqBasis, levels[{level, costs[{material, amount}], requires[{name, level, count}], buildSeconds?, maxBuilds?, collector?, effect?}], perks[{name, level, value, cost}]}}`. A grid cell is one block of the guild village; `action` is `build`, `upgrade` or `build_upgrade`; a structure's `levels` hold a row only where the build has a cost (like the webapp's table), `hqBasis` means its tiers are HQ tiers, `perks` only for Functionality structures. The values are the API's, only joined (costs by material order, storage requirements without duplicates, the collector multiplier as a number). The icon of each building is not in the file: `WikiGuild.icon` maps the webapp's names to vanilla items (`docs/modules/wiki.md`).

### Tips (`wiki/tips.json`)

Hand-maintained: the server's ">> TIP - " chat messages, colour codes removed, sorted into topics (`sections[{name, tips[{text, lastSeen?}]}]`). The tips come from the owner's chat logs since December 2025 (the mod's chat and run logs, the game's `logs/*.log.gz` and an older game instance). A tip the server still sends has no `lastSeen`; an older wording it stopped sending carries the month it was last seen ("Dec 2026") and comes after the current tips of its topic (`BundledDataSchemaTest` checks the order). To refresh, search the newest logs for `>> TIP - ` and add the new texts by hand.

### Item Ranges data (`wiki/item_ranges.json`)

`python3 -I scripts/itemdb/build_item_stats.py "<.minecraft>/drt-companion" --json docs/data/item-stats.json --game src/main/resources/assets/drtcompanion/wiki/item_ranges.json --md docs/data/item-stats.md` streams the recorded items of the current wipe (`outside-runs/*/items|snapshots.jsonl`, `runs/*/items|snapshots|drops.jsonl`, `debug/*/containers.jsonl`; nothing else is opened, nothing is copied) and reads DR's advanced tooltip brackets ("HP: +4811 (4640-4913)") as the min-max of the item's kind, tier, rarity and level. Values at a tier's first and last level that no item showed are computed from the nearest seen levels and marked. How, what is excluded (enchanted items for HP, ENERGY REGEN and DMG, Mythic items, augment bonus parts) and the coverage table: [data/item-stats.md](data/item-stats.md). Tests: `python3 -B -m unittest discover -s scripts/itemdb`.
`{schema:3, generated, window{since, first_row, last_row}, kinds[{id, label, group, tiers[{tier, first, last, knee, rarities[{id, items, stats[{n, r, f, l, b, c, d?, s?, x?}]}], attributes[{n, r, v, b, c}]}]}]}`: `id` is SWORD, AXE, SCYTHE, POLEARM, CROSSBOW, HELMET, CHESTPLATE, LEGGINGS or BOOTS (a kind without data is left out); a stat's `n` is its tooltip name, `r` its role (base, innate, attribute, augment), `f` and `l` the [min, max] pairs at the first and last level (two pairs for DMG and ARMOR, `null` for an unknown value), `b` two letters for how they were found (o seen, i between seen levels, e past them, u unknown) and `c` the items behind it. Attributes depend on neither the rarity nor the item level (measured; tier 5 above level 100 only raises the mins, by a rule), so a tier lists them once in `attributes`, each as one bracket `v` (the lowest min to the highest max seen at levels up to the knee; for levels above 100 `WikiLevels.attributeAt` applies min + round half up of (max - min) x 5 % x (level - 100); `b` one letter: o seen on an item, u never seen), and `rarities[].stats` holds the base, innate and augment stats. An augment line (`r` augment) is one bracket `v` too, `b` d when it takes the bracket of the attribute it adds. The base stats that grow with the level (DMG, HP, ENERGY REGEN) are given at the first and last level only; `core/domain/world/WikiLevels` works out every level in between (the rule and its validation: [data/item-stats.md](data/item-stats.md)): `knee` is the level where the min/max ratio starts to move to the last level's (100 in tier 5, the first level otherwise), `d` the decimals of the values (only when not 0), `s` the inner levels seen on items and `x` the brackets seen at the levels where the rule is one step off (so a seen level is shown as seen). The jar holds only this compact file; the fit details are in the webapp's file `docs/data/item-stats.json` (schema next to it).

### Markers and wiki from the backup
Regenerate (offline; `data.sql` is a plain-SQL restore of the backup, never committed; only the world tables are read, everything else in the dump is skipped unread):
  `python3 -I scripts/map/gen_markers.py --from-sql data.sql [--observed RUNS_DIR]` writes `markers.json` (its `source` and `generated` say which backup),
  `python3 -I scripts/wiki/gen_wiki.py --base src/main/resources/assets/drtcompanion/wiki/wiki.json --from-sql data.sql --out src/main/resources/assets/drtcompanion/wiki/wiki.json [--observed RUNS_DIR]` adds the exact sub-region points (x, y, z), the database spots of named elites with no sighting and the sub-regions where each Fated Tablet drops (without `--base` it rebuilds from the menu dumps first, see the script header). `--observed` takes a folder of `regions.jsonl` files and prints (never fails on) the sub-region names seen in game that the DB lacks and the DB ones never seen; the gen_wiki run also prints name / tier disagreements between the menus and the DB (the menu value is kept). The live-API mode of `gen_markers.py` (`--base` / `--from-dir`) is kept for later. Tests: `python3 -B -m unittest discover -s scripts/map`.

### Sub-regions
**Sub-region data and densities** (`scripts/map/gen_subregions.py`, name mapping `scripts/map/subregion_map.json`, tests `python3 -B -m unittest discover -s scripts/map`): reads the saved region data (`drt-companion/map/atlas/`, never committed), the webapp's `/api/v1/world` copy and your observation files, and writes the committed `subregions.json` and updates the bundled `wiki.json` in place (region and sub-region x / z / box, tiers and `samples`, the new sub-regions; written readable with `scripts/jsonfmt.py`, as every bundled JSON file is). Densities: a tier spans 20 levels; per tier levels 1-5 are Very Low, 6-10 Low, 11-15 Mid, 16-20 High, and in T5 96-99 High, 100-105 Highest. A sub-region with at least 5 mob level readings gets the distinct (tier, band) pairs of them (nameplates in `debug/*/entities.jsonl` and the spawn areas' `levels`, each placed in the smallest outline holding it), else the webapp's. The wiki's region page lists them per sub-region ("T1 Very Low · T1 Low · T2 Mid"); when your own sampled spawn areas rest on more readings than the bundled ones, the page shows yours ("(yours, n)"). Mob levels are read from the plate's first line since an unhurt mob has no health bar ("Red Wizard [Lv 72]"); before this fix almost no spawn area had levels.
**Sub-region boundaries and the tier review round trip** (`scripts/map/subregion_map.json`, `scripts/map/subregion_tiers.csv`): the one switch `"boundaries"` in `subregion_map.json` is `"saved"` (the saved outlines; a sub-region made of several parts is unioned on a 4-block grid, parts at most 8 blocks apart are bridged, and only the outer boundary of each connected piece is kept: one outline, no internal edges, hover and highlight treat the parts as one) or `"webapp"` (every sub-region the webapp has, and the 10 regions, use the webapp's own `bounds` polygon; the saved outlines stay only for the sub-regions the webapp lacks, Merchant's Pass and Desolate Plains, and for the region-only areas). Flip the value and re-run the generator to switch; the flip and its regenerated outputs are one commit, so `git revert` of it goes back. Tiers: a sub-region or region-only area with at least 5 mob level readings gets the distinct (tier, band) pairs of them, else the webapp's, else the territory's tier; region-only areas are sampled like sub-regions (a reading counts for the smallest sub-region holding it, else for the region-only area), and Desolate Plains shares the readings it overlaps with Skullneck Caverns (`shared_readings`). Review round trip: (1) `python3 -I scripts/map/gen_subregions.py --atlas ... --world ... --obs ... --debug ... --export-tiers review.csv` writes one row per sub-region and region-only area (region, sub_region, kind, alignment, tiers_in_mod, tiers_on_webapp, level_samples and an empty `your_tiers` column; a region-only area has an empty sub_region and is told apart by its order within the region); (2) edit the `your_tiers` column: a tier list `4:Low,4:Mid,5:Very Low` replaces the tiers, `keep webapp` takes the webapp's, `keep mod` the generator's own, anything else is reported and ignored; (3) put the file at `scripts/map/subregion_tiers.csv`; (4) run the generator again (it reads that file by default, `--tiers FILE` picks another): a filled `your_tiers` wins over the sampled and the webapp tiers, in `subregions.json`, `wiki.json` and so in every tooltip. Exporting again keeps the `your_tiers` cells already in `subregion_tiers.csv`.

## assets/drtcompanion/statistics/base_rates.json (Statistics base rates, written by scripts/stats/seed_base_rates.py)
The base data of the Statistics module (the Statistics module plan): per table row the number of trials and hits in the recorded play of
one wipe. Counts only: no player name, uuid, chat text, position or item id.
`{"schema":1,"built":"YYYY-MM-DD","period":{"from":"YYYY-MM-DD","to":"YYYY-MM-DD"},"datasets":N,"tabletAreas":{"<tablet>":[["<sub-region>","<region>"],...]},"rows":[{"table":"T1","key":{...},"trials":n,"hits":n,"ifHits":n?,...}]}`
- `table` is `T1`..`T16` (the plan's tables). `key` is a flat object of strings, integers and booleans that names the row; its fields per table:
  T1 `tier`, `elite` (gear from open-world kills; no rarity split); T2 `tier`, `source` (`mob`, `rift_minion`; artifacts drop from Rift Minions);
  T3 `kind` (a slime roll's item kind; trials are all slime rolls) or `kind:"rolls_per_slime"`, `itemFind`; T4 `tier`, `kind:"spawn"` (a Mystic Realmbinder
  per kill) or `kind:"outcome"`, `item`; T5 `elite` (name), `tier`, `item` (`Mythic`, `Dungeon key fragment`, `Orb of Alteration`, `Enchant scroll`, `Gems`, `Fated Tablet`);
  T6 `tier`, `kind` (`fragment`, `key_find_fragment`, `key_find_vault_key`); T7 `tier`, `kind` (`gem_pile` with `gems`, `gem_find_proc`); T8 `source` (`mobs`, `fishing`, `mining`), `tier`;
  T9 `tablet`, `tier`, `elite` (kills inside the outpost's area); T10 `kind:"titan"`, `grade`; T11 `dungeon`, `kind:"transcendence"` (`expected` = the formula's orbs);
  T12 `tier`, `kind` (`gem_find` with `gems`, `treasure`), `item`; T13 `tier`, `kind` (`catch`, `junk`, `treasure`), `item`; T14 `chest` (`normal`, `elite`, `food`), `tier`, `item`
  (`(chest)` is the chest count; `amount` counts the items); T16 `kind` (`headhunter`, `merchant`) and `rarity`
  for the outcome rows. Only confirmed items enter the observed rates. T15 was used for earlier altar rows.
- `trials`, `hits`: non-negative integers. `ifHits` (T1, T2, T5, T9 only): hits on a kill with an "Item Find resulted in a drop" line; `hits` are the base hits without one. A row with `hits` above `trials` counts items per trial (rolls per slime, rewards).
  Elite kills count x2 the base rate for gear and tablets (owner, Q1); the seed prints the measured factor next to the x2 used.
- `period.to` is the last day with a kill; `datasets` the number of data folders read.
- Rules the script applies: open-world kills (not slimes, Realmbinders, rift or gateway mobs, not in dungeons; tier from the kill row); an item belongs to the kill it
  spawned at (pickup time minus ground age within 1.5 s of the kill, within 6 blocks of the body); chest loot is a potion, Orb of Alteration, enchant scroll or gem pouch picked up within 1.5 blocks
  of the chest's centre (3D when the chest's and the pickup's heights are both recorded, else along the ground: the mod's `ChestLoot`); any other pickup made at a chest may still belong to a kill, as in the mod; a spot belongs to the smallest non-safe sub-region box holding it, else to its region box; a tablet counts only for kills in its area: the outpost's own sub-region, the sub-regions of the same region whose box holds the outpost's coordinates, and sub-regions where it dropped at least twice at 1 in 1000 kills or better (`tabletAreas` in the file is that final map; the mod's `OutpostAreas` uses the same rule; outposts and their tablets come from `wiki.json`); the dungeon
  multiplier is 1 + the modifier weights and the expected orbs `constant x min(multiplier - 1, 1)` (Crystal Void 0.13, Infernal Abyss 0.2, Varenglade 0.33, Conjurers Chapel 0.5, Bandit Trove 0.5 and 1.0 from 2026-12-27);
  rows inside a debug session on a test shard (`*-TEST`) or the lobby (`LOBBY-*`) and rows before `--from` are dropped.
- Build: `python3 -I scripts/stats/seed_base_rates.py <capture folder>... --from <wipe date> --out base_rates.json [--debug <debug folder>...]` (a debug folder applies to the capture folder next to it),
  tests `python3 -B -m unittest discover -s scripts/stats`. The data folders are the owners' and testers' `drt-companion/capture` folders (or copies); they stay private and are never committed.
- **Pool the players' exports**: `python3 -I scripts/stats/pool_exports.py <export.json>... [--base base_rates.json]` sums the files "Export my statistics" writes by row and prints per row the base rate, the pooled rate, the number of players and whether the pooled rate is outside the base rate's 95% range (Wilson). A file with an unknown schema is rejected, unknown fields are ignored. It only reports; `base_rates.json` changes only through the seed and rebuild below, after review.
- **Rebuild after a wipe or a balance change**: `scripts/stats/rebuild.sh <capture folder>... --from <wipe date> [--debug <debug folder>...]` runs the tests, the seed into a temp file, the schema check
  (`scripts/stats/check_base_rates.py`) and prints a diff against the committed file (rows that moved more than their old 95% range are marked `!`), then copies the file into place. Review the diff, check the
  elite factor and the tablet rule lines in the seed output, refresh the outposts first (`gen_wiki.py --base wiki.json --outposts scripts/wiki/outposts.json --out wiki.json`, with `outposts.json` copied from DR's Outpost Overview menu) when DR changed the outposts' tablets, and ship the new file in one small PR.

## assets/drtcompanion/map/markers.json (jar resource, since map P5 2026-11-30; written by scripts/map/gen_markers.py)
`{generated, source, pending, worlds:{andalucia:[...], "avalon-city":[...]}}`; each marker `{group, name, tier?, x, y?, z, region?, subRegion?, source?, extra:{...}}`. `group` is one of `dungeons`, `rifts`, `altars`, `hearthstones`, `named_elites` (`teleport_books` was retired: the game dropped them; the mod ignores that group if it appears). Generated from the webapp's PostgreSQL backup of 2026-10-23 (`gen_markers.py --from-sql`; `source` = "webapp database backup 2026-10-23", `generated` = the run date, `pending` = []); each row's `source` is `db-2026-10-23`, which the mod shows as "Source:". It is a **baseline**: the observed named-elite spawns (`map/observations/<world>/elites.json`) beat a wiki sighting (`wiki-elites.json` / jar sightings) beat the database spot, and an observed spawn or sighting hides the database marker of the same elite. Outposts come from `wiki.json` at run time. World split like the website: Avalon City = DB region 3, Andalucia = everything else; hearthstones go to Avalon when all their linked sub-regions are in region 3. `pending` lists website groups still to come (empty now; a group listed there with no markers is greyed out). Config: `map.markers.<group>` and `map.markers.t1`..`t5` (booleans, default true) in the config file.

`wiki.json` additions from the same backup (`gen_wiki.py --from-sql`, a baseline the menu scrapes override): a sub-region has `exact: true`, `y` and `source: "db-2026-10-23"` when the DB had its waypoint (x / z replaced), otherwise it keeps the map box centre and no height; every region has `approx: true` (the DB has no region-level point); a named elite in a region's `elites` has `source` `seen` (sightings > 0) or `database` (sightings 0, with its sub-region).

## assets/drtcompanion/altars/base_rates.json

Schema 2 stores grouped loot outcomes for four random-reward tablets. Each row has an offering, tier, reward
class, successful ritual count and hit count. A reward class counts at most once per successful ritual of that
tablet and tier. Equipment is grouped by rarity; orb and tablet rewards retain their type. Test and lobby
records are excluded.

Regenerate the resource with `python3 -I scripts/stats/seed_altar_odds.py <capture folders> --from <wipe date> --debug <debug folders> --out <file>`.
The bundled file contains offering and reward labels and counts.
