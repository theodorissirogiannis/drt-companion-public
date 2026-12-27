# Data versions, migrations and wipes

Covers: `src/main/java/com/drtheory/companion/core/io/` · Checked against: 3.2.3

How the files of [data-files.md](data-files.md) are versioned and upgraded: the `version` key, `migrations.json`, the numbered steps, the wipes and the archive, and the capture row envelope. The inventory of the files themselves is in [data-files.md](data-files.md).

## Versions

- Every JSON **object** file the mod writes has a top-level `"version"`, written as its **first key**; every other key keeps the
  place it had. A file without `version` is version 0, or the value of the kind's legacy field (`format`, `v`) when it has one.
- The legacy `format` / `v` keep being written next to `version`, permanently, so an older jar (a rollback, or another player's)
  reads the file as before: `chests.json`, `ores.json`, `vault_keys.json`, `pack.json` write `version` then `format`;
  `regions-painted.json` and `regions-dev.json` write `version`, `world`, `format`; each marker in `shop_markers.json` carries `v: 2`.
- **Arrays and entry-keyed maps** (`waypoints.json`, `wiki-elites.json`, `deleted_runs.json`, `run_names.json`, `shops_seen.json`)
  are never wrapped: their versions are in `migrations.json` of the data folder,
  `{"version": 2, "files": {"waypoints.json": 2, ...}}`. At launch a file listed there at a version above this jar's is frozen for
  the session (no write, a copy once as `<name>.v<N>.bak`), and a `migrations.json` whose own `version` is above 2 is read, kept
  as it is with every section (frozen, `migrations.json.v<N>.bak`) and not rewritten.
- **One-off fixes** are numbered steps in the same record, `"steps": {"<name>": <n>}`, in the folder whose data they fixed (D3.5):
  `regions-purge` 2 and `hot-zone-cleanup` 1 in the world folder, `vault-key-replay` 1 in `map/observations/` (all worlds), `state-from-config` 2 and `readable-json` 1 in the data folder (`readable-json` lays out, once, the `.json` files an older jar left on one line: the data folder's own and `map/observations/<world>/`'s, the way their writers do; not `run_current.json`, `.jsonl`, `archive/` or `map/atlas/`), and the two
  fixes applied on every load, `chest-settle-by-state` 1 and `region-renames` 1. The `.done` markers are kept and still written: an older jar checks only them. A record only ever gains or raises entries.
- **Rollback test** (`RollbackTest`, skipped when the 3.0.0 jar is not at `-Ddrt.rollback.jar`, default the owner's `build/libs`): the 3.0.0
  readers, loaded in their own class loader, read a data folder written by today's jar and must keep every entry of every kind they read;
  fields they do not know (`version`, the ids of D3.6) are ignored.
- **Steps** (`core.io.Schema`, `Migration(from, to, step)`) run in memory on every load, in order; a version with no step between
  it and the next has the same content (the file only gets the stamp).
- Steps that change content today:

| File | From | To | What the step does |
|---|---|---|---|
| `chests.json` | 0, 1 | 2 | drops rows of blocks that are not a trial spawner or a vault (logged) |
| `pois.json` | 0, 1 | 2 | writes `legacy-<hash>` ids for points that have none |
| `ores.json` | 0, 1, 2, 3 | 4 | drops the veins (logged): format 1 counted buried ore and formats 2 and 3 typed veins by vanilla name (`iron` merged two Dungeon Realms ores), so nothing can be mapped; the file is the `.v<N>.bak` and a capture or the cave scan finds the veins again |
| `ores.json` | 4 | 5 | no key changes; veins within 3 blocks are joined after every load |
| `waypoints.json` | 2 | 2 | 3.1.2 adds the optional `keep` (true = a permanent waypoint, never removed on reaching it), no version step: a file without it has no permanent waypoint. The 3.0.0 jar ignores `keep`, so a rolled-back jar removes such a waypoint on reaching it, as it always did; no entry is lost (`RollbackTest`). Batch M adds the optional `hidden` (true = a permanent waypoint the player hid: not drawn on the HUD, the minimap or the map, still listed), no version step; the 3.0.0 jar ignores it and draws the waypoint; a rename is the `name` field |
| `waypoints.json` | 1 | 2 | no key changes: no `kind` = ordinary waypoint. The 3.0.0 jar ignores `kind`: it reads the death waypoint as an ordinary one ("Death point") and saves it without `kind`; no entry is lost (`RollbackTest`) |
| `regions-painted.json`, `regions-dev.json` | 0, 1 | 2 | adds `areaId` and `subregionId` (the id of the name, `Ids.slug`) next to `area` and `subregion` in every chunk entry and, in the dev file, in every `names` entry (D3.6) |
| `spawns.json` | 0, 1 | 2 | adds `baseId` next to each area's `base` (the mob name) |
| `npcs.json` | 0, 1 | 2 | adds `id` next to each NPC's `name` and `subRegionId` next to `subRegion` |
| `elites.json` | 0, 1 | 2 | adds `id` next to each elite's `name` |
| `drtcompanion.json` | 1 | 2 | leaves `hud_offsets["minimap.legacyAnchor"] = 1` (and a `hud_offsets` object if there is none); changes no offset. See Config, "Minimap anchor" |
| `drtcompanion.json` | 4 | 5 | the new `profession` element (the profession XP bar) gets the HP / EXP frame's `hud_offsets` and scale, shifted 64 px × (scale − 1) down, unless it has its own; an older jar ignores the keys |
| `shop_markers.json` | 1 | 2 | drops markers without `v` or with `v` below 2 (logged): they were anchored to the nameplate or to the player's feet and the file does not say which |

- **The 3.1.2 spawn clean-up** (`SpawnCleanup`, step `spawn-cleanup` 1 in a world folder's `migrations.json`; `wiki-elites-purge` 1 in the data
  folder's). Once per launch, before the observers read anything, every world folder under `map/observations/` is looked at: the areas of
  `spawns.json` recorded for loot slimes (base name "Loot Slime", or any full name ending in it) are removed, and the points of `elites.json`
  (the spots where chat announced a named elite) are emptied; in the data folder `wiki-elites.json` becomes `{}`. A file that changes is first
  kept as `<name>.pre-3.1.2.bak` (never replaced). Normal mob areas, the named-elite markers and the pack's markers are untouched. The files keep
  their shape, so a 3.0.0 jar reads them (fewer rows); the step is recorded only where something was removed. These spawns are not recorded any more.
- **The 3.1.2 rift and gateway clean-up** (`SpawnCleanup.runEvents`, step `event-spawn-cleanup` in a world folder's `migrations.json`, a step of its
  own: a folder the first clean-up already ran for gets it too). Generation 1 removed "Rift Lurker" and "Infernal Demon"; **generation 2** (3.1.2 batch M,
  step number 2, backup `spawns.json.pre-3.1.2-events2.bak`) also removes the full names "Rift Minion", "Rift Titan", "Infernal Imp" and "Infernal Witch", and
  every area with the full name "Infernal Daemon" or "Infernal Skeleton" whose centre is within 40 blocks of one of those (a gateway's pack; the same
  names far from any event are the Daemon and Demonic regions' own mobs and stay). Once per world folder of an open world (Andalucia, Avalon City,
  Weferi Island; a dungeon, conquest or village keeps its own), the file first kept as the backup. The step is recorded after the run, whether or not
  something was removed. These spawns are not recorded any more (`SpawnSet.chanceSpawn`, and the pack mobs while an event mob is in view) and a pack's
  copy loses them when it is merged.
- **Names and ids** (D3.6, C.3 rule 2). Where a file keeps a name the world or the player supplied (painted and sampled regions, mobs,
  NPCs, elites), the name stays in the field it always had and its id is written next to it in a field of its own (`core.io.NameIds`:
  `Ids.slug` of the name, written on every save, left out when nothing of the name is left). Nothing is re-keyed or renamed: world folders,
  `map.markers.*` keys and `map/observations/` file names stay, and readers go on reading the name, so an older jar sees the same file. No
  id is needed in `pois.json` (has `id` + `name`), `attrs`/`reviews`/`disabled` of the dev file (keyed by `RegionRanges.key`),
  `wiki-elites.json` (a map keyed by the name), `name.txt` (the folder is the id) and `map.markers.*` (booleans keyed by the frozen slug).
- **Capture rows are an event log**: never edited row by row, readers upcast old `schema` rows. Exceptions: `RegionRows.purge`
  and deleting whole days or runs. **Player logs** (`augments.jsonl`, `orbing.jsonl`, `upgrades.jsonl`, `shops.jsonl`, `shop_trades.jsonl`, `vault_keys.jsonl`) have no
  `schema`; every row they write starts with `"v":1` (a row without `v` is version 0) and is read through a `RowUpcaster`
  (`RowUpcasters`: `AugmentLog.ROWS`, `OrbLog.ROWS`, `ShopRow.ROWS`, `ShopTrade.ROWS`, `VaultKeyRows.ROWS`). Version 0 to 1: `augments.jsonl` turns
  a line with `"all":true` and no `must` into `must` = every target; the others read the same. Their in-place edits (`AugmentLog`
  and `OrbLog` rename or delete a run, `ShopLog.delete`, `RegionRows.purge`) all go through `Jsonl.rewrite` (atomic, holds the
  file's append lock, leaves a file it cannot read whole as it is) and keep every line they do not change byte for byte.

## Wipes and the archive (3.1)

A wipe is a cut-off, a date and a name (Settings > Wipes), in `wipes.json`: `{"version": 1, "wipes": [{"id": "w20260101", "date":
"2026-01-01", "name": ..., "archived": {"at", "from", "to", "counts": {"runs.jsonl": 12, ...}}}]}` (`archived` only while archived). It
covers the rows dated **before** its date, back to the previous wipe's date (inclusive; the first wipe has no `from`); rows on or after the
newest wipe's date stay live. An archived wipe keeps its span (`from`, `to`, ms); a new wipe inside it is refused. `wipes.json` was never
released, so its meaning changed without a migration. Archiving moves the rows whose time (`startedAt` for runs, `t` otherwise) is in the span, byte for byte, into
the owner's `archive/<id>/` (since 3.2.0: `capture/archive/<id>/runs.jsonl`, `augment/archive/<id>/augments.jsonl`, `shopping/archive/<id>/shops.jsonl` and `shop_trades.jsonl`, `orbing/archive/<id>/orbing.jsonl`), with their side files (the entries of
`deleted_runs.json`, `run_names.json` and, for items no live row mentions, `shops_seen.json`) and the run folders `capture/archive/<id>/runs/<runId>/`.
Rows without a time and the shared pre-split logs stay live. Restoring merges the rows back by time and removes the `archive/<id>/` folders.
Every move is journalled in `core/archive-move.json` (states `copying`, `copied`/`removed`, `merging`/`merged`; `<file>.part` copies) and is finished or rolled back at the next launch; no row is lost or doubled at any step (`WipeMoveTest`). **Rollback:** the 3.0.0
jar reads only the live files, so it sees the unarchived rows, and leaves `archive/`, `wipes.json` and `archive-move.json` alone (`RollbackTest`).

## Capture row envelope

Every row has the envelope:

| field | type | notes |
|-------|------|-------|
| `schema` | int | 10 (`ModInfo.SCHEMA`) |
| `event` | string | see below |
| `t` | long | wall clock ms (client) |
| `session` | uuid | new per world join |
| `seq` | long | monotonic within a session |
| `server` | string | the address the player typed in the server list (see Identity keys) |
| `player` | string | the account name at that moment |
| `dim` | string | dimension id, e.g. `minecraft:overworld` (schema 9 and below: the 1.12.2 dimension number, `0`) |
| `run` | string\|null | active farming run id (`run-yyyyMMdd-HHmmss`); schema 1 rows have none |

### Reading older rows

Capture rows are never rewritten. Every reader (`RunStore`, `VaultKeyReplay`, `RegionGrid`) takes rows through `core.io.CaptureRows`,
which runs one `RowUpcaster` per old schema (1 to 9, up to 10) in memory and stamps the row `schema` 10. The steps are listed in the
Javadoc of `CaptureRows`; the ones that change a value: 1 to 2 adds `run: null`; 2 to 3 keys the `orbs` / `orbsByTier` counters by
display name (was `CHAOS_ORB`); 3 to 4 drops the tier from the `ores` keys and keeps it in `oresByTier`; 9 to 10 turns `dim` `0`,
`-1`, `1` into `minecraft:overworld`, `minecraft:the_nether`, `minecraft:the_end`. Every other bump added fields or event kinds only.
A row above schema 10 or with no schema is read as it is. Fixtures: `golden/old/capture/schema<N>/` (one row of each file per
schema that exists in the owner's captures: 1 to 7 and 9; none of 8).
