# Statistics (counters, history start, expectations and luck)

Covers: `src/statistics/` · Checked against: 3.2.4

Statistics compares your own drops and attempts with the recorded base rates. It is on by default in Settings → Modules and uses Capture for live events and recorded history. Live and test shards keep separate player totals.

## Files and classes

| What | Where |
|---|---|
| Bundled base rates (trials and hits per table row, tablet areas) | `src/statistics/resources/assets/drtcompanion/statistics/base_rates.json`, schema in [bundled-data.md](../bundled-data.md); built by `scripts/stats/seed_base_rates.py` |
| Row names, base loader | core `core/stats/StatsKey` (`T1\|elite=false,tier=3`: fields sorted by name, so a bundled row and a live row have one text), `BaseRates` (loads the file once; a bad or missing file reads as no rows) |
| Counting | core `core/stats/StatsTally` (pure: `apply(LootFacts)`), `StatsModel` (one character's counts), `StatsStore` (`statistics.json`), `StatsView` (the read API: base and own side by side per table, expected drops and luck per row, plus the Item Find check), `Finds` (Item, Gem and Key Find at a moment), `StatsHistory` (the replay of recorded play and the wipe start), `Luck` (the maths) |
| The module | `feature/statistics`: `StatisticsDrtModule` (descriptor, subscribes to the nine `LootFacts` it counts, reset and stop hooks), `StatsLive` (the current character's tally, saved at most every 10 s, on leaving a server and on exit; `rows()` and `summary()` are what the screen will read; `recount()` is the settings button's entry point) |
| Data | `statistics.json` in the module's data folder: `{"version":1,"characters":{"<id>":{"seeded":false,"rows":{"<row name>":{"trials","hits","ifHits","weight"}}}}}`. `<id>` is `PlayerState.characterKey` (one-way, `-test` on the test shards, so test-shard play is counted apart and never pooled). No name is stored. See [data-files-rows.md](../data-files-rows.md#statistics-counts) |

## What counts

Counts are raw: the elites' weight of 2 is not in the trials and hits; each trial adds its weight to the row's `weight` (see Expected drops). The row names and filters are the seed's (`seed_base_rates.py`), so the live count and the base data speak of the same rows.

| Table | Live | How |
|---|---|---|
| T1 gear, T2 artifacts, T4, T6, T7, T8 (mobs) | yes | every normal overworld kill of tier 1 to 5 is a trial; the first gear / artifact / gem pile of the kill, each key fragment, a Key Find or Gem Find proc within the seed's window of the kill, and a parchment from it are the hits; a hit on a kill with an Item Find line goes to `ifHits` (T1, T2, T5, T9) |
| T3 slimes, T4 outcomes | yes | per loot slime kill: rolls per slime split by Item Find, and one row per item kind (trials = all rolls); a Realmbinder spawn fact is the T4 spawn hit of the latest normal kill of yours up to 3 s before it (its tier); the kill of the Realmbinder itself counts as an outcome trial, and recognized relic and beacon rewards count as outcomes |
| T5 named elites | yes | trials per named-elite kill, hits per item kind (Augmentation, Chaos, Nullification and Wisdom orbs are left out as in the seed); the tier is the T5 row's tier of the bundled data |
| T9 tablets | yes | a kill is a trial of every tablet whose area holds its spot (`OutpostAreas.tabletsAt` with the bundled `tabletAreas`); tablet quantities from matched kills count. Ground pickups without a confirmed drop area are shown separately without a rate or luck estimate |
| T10 titans | yes | grade from the fact's text, "unknown" for `?` |
| T11 dungeons | yes | a recorded completion with a kill score or confirmed player group is a trial; credited Orb of Transcendence rewards are hits |
| T12 ore, T13 fishing | yes | an ore or a catch is a trial of the proc row; Gem Find, Treasure and Junk lines go to the nearest ore (3 s) or catch (4 s). Reward item rows use the parent proc hits as their trials, including for previously saved counts |
| T14 chests | yes | every typed normal, elite or food chest opening is a trial. Replay reconciles typed vault unlocks, block openings and nearby chest loot context. Each loot category counts once per chest |
| Altar rituals | **no** | shown in the separate [Altars module](altars.md) |
| T8 Treasure Scrolls | yes | Tattered Parchment's lore or recorded origin identifies combat, mining or fishing. History matches its tier to an eligible kill, ore or catch in the same recording and session. |
| Mining Gem Find amounts | yes | measured gem totals and sample counts are kept separately from older proc counts |

## History start

The first time a character is seen with `seeded: false`, `StatsLive` reads its recorded play on a background thread (`PastActivity.loot`, Capture's `RunHistory`), drops every fact before the start of the current wipe (the newest wipe the player entered in `wipes.json`, else the first day of the bundled base data), and replays the rest through a fresh tally in time order (`StatsHistory.replay`; within a millisecond kills, ore, catches and chests come first). Facts that arrive while it reads wait in a queue and are counted on top of the result, so nothing is counted twice or lost. The result replaces the counts read so far (the history includes them); when there is no history the counts stay. Then `seeded` is set. `StatsLive.recount()` does the same on demand.

Combat gem receipts are matched to kills in the same recorded run, session and dimension, using run start and end when available. The latest nearby kill is preferred. A payout just before a kill can match that kill if no earlier kill qualifies. A linked pickup and a receipt count once for the same kill. Profession proc messages are captured separately.

On first use with older saved counters, a scoped replay backfills combat gems and fragments, tablets, Treasure Scrolls, profession results, chests, Realmbinders, dungeon orb rewards and merchant results. Other rows keep their existing counts. When recorded history is shorter than stored results, the outcome totals already stored are retained.

Historical kills do not carry the Find percentage in effect at the time. This wipe uses neutral Find expectations, including for previously saved counts. A later manually entered wipe starts fresh counters; live trials after that wipe can use the Find in effect, while history without that evidence remains neutral. Elite gear and tablet expectations retain their multiplier.

## The tab and settings

The Statistics window has tabs for Mobs, Named Elites, Tablets, Slimes, Realmbinders, Dungeons, Titans, Mining, Fishing, Chests, Treasure Scrolls and Trinkets. A tier list appears where applicable. Boss names have a flexible column and clipped text is available on hover. The active tab's overall luck and applicable Find check appear above the column headers. Player Rate uses the character's own hits and trials. Bundled Base Rate combines evidence across player captures. Rates read as `1 in N`, and luck reads as a percentage above or below the expected result.

Mining Gem Find shows average gems per proc when there are measured amounts. Realmbinder spawns are tiered and share a drops and rift outcomes table. Rift outcomes use a portal near the player's summon signal or the start of an attributed fight. Ambiguous world announcements stay unclassified. Titan rows use the stone tier and confirmed grade, including Malevolent for legendary Titans. Dungeon mythics are split by item and boss.

The module has its own **Settings** tab: Recount from history, Reset my statistics and Export my statistics. Clean up is also available in the Statistics window. Rows are refreshed at most once a second.

## Trinkets

The untiered tab shows Headhunter purchases and Trinket Merchant exchanges separately. An own Headhunter purchase
counts only when the confirmed quantity matches the newly received trinkets. The merchant supports handing in
multiple sets of three same-type inputs. Confirmed exchanges count one result per distinct replacement at its own rarity.
The bundled
Headhunter baseline contains 23 corroborated purchases by item. Merchant baseline odds appear when there are recorded
successful outcomes to seed. Live counts and newly recorded replay events use the same result fact.

## Export

The settings row **Export my statistics** (S6) writes `export-<yyyy-MM-dd>[-test].json` into the module's data folder (`StatsLive.export()`, built by core `StatsExport`), opens the folder and shows the file name on the row (or "Could not save the file"). The file holds the current character's counts and nothing else: schema version, mod version, the period of the bundled base rates, the wipe start date, `shard` (`main` or `test`), the export day, and per row with trials the table, key fields, trials, hits, ifHits and weight. It has no character key (an account digest), name, uuid, chat, position or time of day. Nothing is uploaded; the player sends the file. `scripts/stats/pool_exports.py` sums the files they send and compares them with the base rates (see [bundled-data.md](../bundled-data.md)); it never changes `base_rates.json`. Row format: [data-files-rows.md](../data-files-rows.md#statistics-export). The tab has no export button; the settings row is the only entry.

## Event attribution

Mining resolves ore tiers from the DR ore names when the item has no tier tag. Mining and fishing Treasure Find
use their recorded source and can associate a proc with its ore or catch arriving a moment later. Fragment
totals use the received stack quantity, with the same bounded kill fallback as gems for receipts without a
ground link. The dungeon rows separate Orb of Transcendence from boss mythics.
