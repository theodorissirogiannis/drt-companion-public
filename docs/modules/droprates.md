# Drop rates (maintainer only)

Covers: `src/droprates/` · Checked against: 3.2.3

Code: `src/droprates/java/.../feature/droprates` (its own source set; texts in `src/droprates/lang/en_us.json`). **Not part of the shipped jar.**
Without it the Beta Vendor looks as before. Built like [orbtools](orbtools.md), but it needs no other module.

## What it does

The Beta Vendor's category pages ("Weapons (1/1)") make their items again on every click that changes a setting of the page, with the page's
Rarity setting; on RANDOM the rarity of each item is rolled with the game's real rates. A run clicks over and over, counts the rarity of every
item of each RANDOM redraw and stops at a set number of legendaries. The first use was a proof of concept on tier 1 (Weapons, 4 items a redraw on the test shard); the "Ability Artifacts (1/1)" page
makes 13 items a redraw (slots 0 to 12, player heads, same controls in slots 45 to 48), so it samples about 3 times as fast.

- **Page detection** (`Page.detect`, pure): the open screen is a container of 54 slots whose title is `<Page> (<a>/<b>)`, slot 45 is "Return",
  slot 47 an experience bottle "Item Level: N" and slot 48 a nether star "Rarity: X". Anything else is not a page and the panel is not shown.
  Every category page qualifies (Weapons, Ability Artifacts, ...); a run samples the page open at Start and stops when another page opens. Tier = `(level - 1) / 20 + 1`, at most 5.
- **Panel** (`DropratesPanel`, a `SCREEN_SIDE` contribution): page, level and tier, the Rarity setting, the counts per rarity with their share, items,
  redraws counted and skipped (with the last skip reason), legendaries against the cap, the re-roll method in use, Start / Stop and a status line
  ("set Rarity to RANDOM" when the run cannot start).
- **Settings** (own tab "Drop rates"): legendary cap (100, 1 to 5000), click interval in ticks (2, at least 1), re-roll method (auto, level, rarity).
- **Loop** (`Sampler`, a client tick; `GameEnv` is the only class that touches the game): one click in flight at a time.
  - *By level* (`Reroll`): +1 and -1 alternate so the level stays in the starting tier (at the tier's top level it starts with -1). *By rarity*:
    Rarity to the next value (RANDOM to COMMON), then back; only the RANDOM redraw is counted, the other is not a skip but an intermediate step.
    *Auto* starts by level and changes to rarity when a level click changes the level item and not the items.
  - The mouse buttons are assumed (left = +1 / next, right = -1 / previous) and checked from the level or rarity the click led to; a click that
    moved the other way swaps them and the panel shows a note.
  - After a click it waits for the redraw. When every item carries a dupe id (`dr:dupe`, unique per item the server makes) and none of them was on
    the page before the click, the redraw is whole and is read at once if `Redraw.check` passes. Otherwise (no ids, an old id still shown, a check
    that fails) it waits until the items' names, lore and ids (slots 0 to 44) change and then stay unchanged, with the rest of the page and an empty
    cursor, for 2 ticks. After 40 ticks it repeats the click once, then stops with "no redraw".
  - The click interval counts from the click: the next click waits for both the interval and the read redraw, so at 1 or 2 ticks a cycle is the
    server's reply plus a tick. The only clicks are a left or right PICKUP on slot 47 or 48 (`GameEnv.click` refuses the rest).

## When a redraw is counted (`Redraw.check`)

All of: Rarity says RANDOM; the page is the run's (same title) and the level item parses with the starting tier; every item in slots 0 to 44 has a
rarity line "Rarity [Lv N]" whose N is the level item's; the item count is what the page held at the start. Otherwise it is skipped with a reason
("Rarity is not RANDOM", "tier changed", "partial redraw", "item level differs from the level item", "page changed"). A counted-looking redraw
that holds a dupe id of the redraw counted before it is skipped too ("an item was already counted"), so a page is never counted twice. A redraw on a fixed rarity
(every item COMMON) is therefore never counted. A redraw where all items share one rarity is counted on RANDOM, as it can happen.
The run ends on: the legendary cap (the redraw that reaches it is counted whole, so the total can pass the cap by up to the item count), Stop, the screen
closing, a page change, a disconnect, Rarity not RANDOM when it should be, "no redraw" and a safety cap of 50,000 clicks. A chat line gives the totals.

## Data

`rolls.jsonl` (a row per counted redraw, a row per skip) and `summary.json` (counts per page and tier, summed over runs) in the module's data folder: see
[data-files.md](../data-files.md) and [data-files-map.md](../data-files-map.md). No player names, no item names and no item data but the dupe id.

- `rolls.jsonl`, version 2: a counted row is `{"version":2,"t","page","level","tier","method","rarities":[...],"dupes":[...]}`, the two lists in
  slot order (an item without an id has ""); about 40 bytes an item. A skip row is `{"version":2,"t","skip","page","level","tier","rarity"}`.
  Version 1 rows (the first proof of concept) have no `dupes`.
- `summary.json`, version 2: `{"version":2,"pages":{"<page>":{"<tier>":{counts, items, redraws, legendaries, first, last}}}}`; a version 1
  file's `tiers` block (Weapons only) is kept beside it, untouched.

## Building it

`nice -n 19 ./gradlew --max-workers=1 build -Pdrt.modules=all,droprates -Pversion=2.x.y-droprates` (the module is in `optionalModules` in `gradle/modules.gradle`;
`checkPackedJar` fails when the default jar holds its classes).

## Tests

`PageTest` (detection), `RedrawTest` (RANDOM against fixed rarity, tier change, partial redraw, level mismatch, new dupe ids), `RerollTest` (alternation at the tier
edges, swapped buttons), `SamplerTest` (counter, cap, settle wait, the read at once with dupe ids, the interval from the click, a repeated page, the auto switch to the rarity method, stops), `RollLogTest` (rows and summary),
`DropratesModuleTest` (descriptor, no requirement), `FileInventoryTest` (the files' rows). The in-game check is the proof of concept in the PR.
