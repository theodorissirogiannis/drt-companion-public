# Item stat baseline (`item-stats.json`)

Covers: `docs/data/`, `scripts/itemdb/` · Checked against: 3.2.3

A reference of DR's gear stats for the webapp: for every weapon class, armour slot and the crossbow, per tier and
rarity, the **min and max of every base stat at the tier's first and last level** (T1 level 1 and 20, T2 21 and 40, T3 41
and 60, T4 61 and 80, T5 81 and 105) and **one bracket per attribute for the whole tier**. The same data is bundled into the mod as
`src/main/resources/assets/drtcompanion/wiki/item_ranges.json` and shown by the wiki's **Item Ranges** tab
([../modules/wiki.md](../modules/wiki.md)); only the full file here carries the fit details.

| File | What |
|---|---|
| `item-stats.json` | The full baseline: per kind, tier, rarity and stat the min and max at both levels, how each value was found, the fit error and the levels seen (an attribute or augment line: one `bracket`), plus `attributes` (each attribute's range per tier over every kind and rarity), `augment_lines` (the augment check, O2) and `meta` (date, data window, counts). |
| `item-stats.schema.json` | JSON Schema (draft 2020-12) of that file; `ItemStatsFileTest` validates the file against it. |
| `item-stats.md` | This page. |

The files hold item kinds, stats and numbers only: no player, guild or custom item names.

## How the numbers were made

DR's advanced tooltip (F3+H) prints each stat with the range that *this item's kind, tier, rarity and level* can roll:
`HP: +4811 (4640-4913)`, `ARMOR: +17 - 19 (16-17, 18-19)`, `ITEM FIND: +5% +2% (3-5)`. The mod records every item it
sees (`loreClean`), so each recorded item is an observation of that bracket at its level. The brackets are exact, not
estimates from the rolled values, so one item gives the min and max of the item's kind at that level.

1. `scripts/itemdb/build_item_stats.py` streams the rows of the current wipe (since 2026-12-02 22:00 UTC) from
   `outside-runs/*/{items,snapshots}.jsonl`, `runs/*/{items,snapshots,drops}.jsonl` and `debug/*/containers.jsonl`.
   It reads nothing else (`shops.jsonl` carries no tooltip text). One item is counted once (its `dr:dupe`, level and enchant).
2. The **kind** comes from the vanilla item id: `_sword` sword, `_axe` axe, `_hoe` scythe, `_shovel` polearm, `crossbow`,
   `_helmet`, `_chestplate`, `_leggings`, `_boots` (the same rule as `ShopKinds.gearKind`). Armour is keyed by slot only: the
   material follows the tier (copper T1, chainmail T2, iron T3, diamond T4, gold T5). The tier is the level's band
   (`Tier.fromLevel`); the **rarity** and level are on the `Rare [Lv 45]` line (`Transmuted Rare` counts as Rare: its ranges
   are identical, checked on 27 kind/level pairs).
3. Per kind, tier, rarity, stat (and part: DMG and ARMOR have a low and a high roll, so two brackets) the observations form
   a table level to range. At a level that was **seen**, that range is the value (`observed`). A level that was not seen is
   read from the line between the two nearest seen levels (`interpolated`), or, outside the seen levels, from the line
   through the nearest four (`extrapolated`, a guess; shown as `~538-561?` in the mod). Stats are piecewise linear in the
   level, so a local line is used, never one line over a whole tier. With fewer than two seen levels there is nothing to
   compute (`unknown`).
4. **Fit quality.** Each bound carries `fit`: the least-squares `slope`/`intercept` over all seen levels, `max_residual`
   (largest miss of that one line) and `loo_error` (largest miss when each inner seen level is predicted from its two
   neighbours: the error of an interpolated value). The ranges are rounded to whole numbers (energy regeneration to 0.01), so
   a rounding error of up to 1 is normal. Measured on this data: of 4,386
   bounds with three or more seen levels, 4,281 are predicted within 1 and 4,328 within 2 from their neighbours (median 0);
   HP and DMG of T1 to T4 are all within 0.91; the worst misses are the T5 HP bounds (up to 40, 99 of 132 within 2), where
   the slope changes above level 100. All 425 base-stat cells (DMG, HP, ARMOR, ENERGY REGEN of every kind, tier and rarity) were
   seen at both the first and the last level, so their values are `observed`. Attributes and augment lines do not use the
   fit: they are one bracket per kind and tier (step 6).
5. `attributes` summarises each attribute per tier: the lowest min and the highest max seen, over every kind and rarity, with
   `differs_by_kind` telling whether the range depends on the kind.
6. **Attributes depend on neither the rarity nor the item level** (the owner's rules; O1 below for the numbers). The attribute
   observations of all rarities and levels are pooled per kind and tier into one bracket: the lowest min to the highest max
   seen (tier 5: at the levels up to 100; above it the min rises by a rule, step O1). An attribute seen on any item of the tier is `observed` (`o`); the jar file stores it once per tier (`v`). At the
   1,271 level ends where two or more rarities showed the same attribute of the same kind and tier the brackets are identical
   in every case (0 differ; the full file lists any difference under `attribute_rarity`). Before this rule (schema 2) each
   attribute kept a first-level and a last-level end, 877 ends observed, 436 estimated and 47 unknown; now all 680 attribute
   lines are observed, none unknown (the unknown ends were attributes seen at one level only, 18 of them with both ends unknown).
7. **Base stats at every level** (DMG, HP, ENERGY REGEN). DR's rule: levels raise HP, HP/s and DMG by 1 % of the tier's median
   value for each level above the median and lower them the same below it, "without loss". So a stat is a straight line
   between the tier's first and last level (the measured medians are about 10.5, 30.5, 50, 70 and 93). ARMOR does not scale
   with the level (the same bracket at every seen level of a tier: 2,504 bounds, 0 differences), so it is not worked out. The
   mod works the bracket at any level out from the two stored ends (`WikiLevels.bracket`, mirrored by `level_bracket` in the
   script), rounded half up to the stat's decimals:
   - the **max** is the line between the max at the first level and at the last level;
   - the **min** is that max times a ratio (min/max of the first level's bracket). Measured: up to level 100 the ratio is the
     same at every level of a tier and rarity, and in tier 5 it then moves linearly to the last level's ratio (level 105's
     ratio is higher: its min is raised relative to the max). The same rule with the "knee" at the tier's first level is used
     for T1 to T4 (their ratio does not move, so it makes no difference there). A straight line through the min bounds alone
     was off by up to 54 HP in tier 5 (mean 12); the ratio rule is off by 1.
   - Rounding to whole numbers (energy regen: 0.01) makes up to 1 of miss normal, because the stored ends are rounded already.
     Half up was compared with floor and ceiling: it matches 61 to 100 % of the seen levels exactly, floor 33 to 76 % and ceiling 24 to 79 %.
   Validation against every seen inner level (both bounds of every part of every kind, tier and rarity): the level model
   table in the Coverage section below. The rule is exact for ENERGY REGEN, within 1 for every DMG and HP bound (the rounding of the
   two stored ends), 61 to 100 % exact for HP and 76 to 83 % for DMG. A level where it is off by one is stored as seen
   (`x` in the jar file), so the mod shows a seen level exactly as the item showed it.

## O1: item level and attributes (owner rule, checked)

Owner rule: "item level doesn't influence a tier's attributes, so we don't care where it was seen as long as it has been."
The data agrees up to level 100 and shows one exception above it (tier 5, 4,072 gear observations: 581 at levels 81-100, 27 at
101-104, 1,544 at level 105; 119 of 135 kind/attribute pairs seen both below and above 100 have a higher min above 100):

- **Levels 81-100: no change.** In all 137 tier 5 kind/attribute pairs the max is the same at every level seen (81-105) and
  the min is the same at every level up to 100; at no level did two items list different brackets for the same attribute.
- **Above level 100 the min rises, the max never does.** The min of 119 of the 135 pairs is higher than anything seen up to
  level 100 (SWORD ACCURACY 10-16 up to level 100, 12-16 at 105; FIRE DMG 48-64 and 52-64); 0 maxes differ. It rises step by
  step: above the pre-100 min in 6 of 20 pairs at level 101, 6 of 9 at 102, 12 of 17 at 103, 8 of 11 at 104 and 119 of 135 at
  105 (CROSSBOW IMPALE min 24 up to 95, 25 at 102, 26 at 103, 27 at 105). Same knee at level 100 as the base stats.
- **The items above 100 are not a separate group.** No marker sets them apart: `dr:item_flags` is set on 7 % of the levels
  101-104 items, 1 % of the level 105 ones and 3 % of the others, with the same values (8, 16, 24); the name, the rarity line
  and every NBT key are the same kind. Transcendence is not it: the Orb of Transcendence works on mythic equipment ("Place on
  T1 mythic equipment to raise its rarity by one"; the shop rows mark `"transcended":true` on red mythics), and mythic items
  are not in this data. The level 105 items are mostly Beta Vendor items (1,289 of 1,544, `dr:shard`, price 0); the 101-104 ones
  are drops. They follow one line from level 100 to 105, so the level matters, not the source.
- **The rule (DR staff: "levels above 100 increase min rolls by 5 %"):** `min(L) = min + round_half_up((max - min) x 0.05 x (L - 100))`
  for L = 101-105, max unchanged, `min` and `max` being the bracket of the levels up to 100. Checked against every tier 5
  kind/attribute bracket seen at a level above 100: 192 comparisons, 178 exact, the other 14 off by one step (elemental DMG on
  scythes and crossbows), 0 with another max. The build prints these numbers (`attribute_above_100` in the full file).
- **Decision:** attributes are one bracket per kind and tier. In tier 5 it is the bracket of the levels up to 100 (the max never
  differs); the mod derives the level 101-105 bracket with the rule above (`WikiLevels.attributeAt`) and the Item Ranges tab shows
  both ("ACCURACY 10-16 (Lv 105: 12-16)"). The full file keeps the bracket seen only above level 100 as `above_knee` where it
  differs, as data. The level table of the base stats is unchanged: its knee (step 7) is the same effect.
- Result: 680 attribute lines in the jar file, all `observed`, none unknown. The 436 estimated ends and 47 unknown ends of
  schema 2 are gone. An attribute never seen in a tier is simply not listed (5 attributes seen on a kind in another tier but
  not in this one: AXE T2 LIGHTNING DMG, AXE T3 EXECUTE, SCYTHE T2 CRUSHING, POLEARM T3 PIERCING, CHESTPLATE T2 GEM FIND); they
  wait for more data (the owner's beta-shard items).

## O2: the augment bonus

A second number after a value (`STR: +248 +62`, `+5% +2%`) is an augment's bonus: a share of the roll. 481 bonus lines of
distinct items were checked (rounded half up, DR's rounding):

- **By the item's rarity (the owner's rule: Common 10 %, Uncommon 20 %, Rare 30 %, Epic 40 %, Legendary 50 %, Mythic 25 %)** it
  holds for Mythic only: exact matches Common 0 of 3, Uncommon 2 of 12, Rare 22 of 87, Epic 59 of 183, Legendary 14 of 79,
  Mythic 117 of 117. A rare item shows 10, 20, 30, 40 and 50 % bonuses side by side.
- **By the augment's rarity it holds.** Each item lists its augments in `dr:augmentations` (stat to the augment's level 1-5 =
  Common to Legendary; a mythic item's augment has 6 or 7). Bonus = level x 10 % of the roll, rounded half up, at least 1:
  241 of 241 lines of non-mythic items match (233 without the minimum of 1; the 8 others are 0.3 or 0.4 rounded up to 1 on a
  small percentage). Mythic: 109 of 109 lines are 25 % of the roll. Floor matches 110 of 241 and ceiling 173. So the shares
  are right, by the augment's rarity and not the item's; the tab says so.
- **The `* ` lines.** A starred line is an attribute the augment adds ("* vs. MONSTERS: +11% (8-11)"), with its own bracket. In
  all 6 seen augment lines (of 6) the bracket equals the bracket of the same attribute on the same kind and tier
  (`augment_lines` in the full file: 6 with the attribute, 6 inside it, 6 equal). So an augment line is derived (`d` in the jar
  file, "(rule)" in the tab): it takes its attribute's bracket. The share does not change the bracket: it is the bonus on
  top. The tab shows the share as one line under the attributes.

## What is left out, and why

- **Bonus parts.** A second number after the value (`+5% +2%`, `STR: +248 +62`, in aqua, gold, yellow or grey) is an
  augment's bonus on top of the roll. The bracket never includes it: 210 kind/level/stat groups with and without a bonus
  were compared and the brackets were identical. Only the bracket is read, so bonuses never enter the data. A line that
  starts with `* ` (for example `* vs. MONSTERS`) is an augment's line and is kept apart (`role: augment`). The size of the
  bonus is the augment's rarity (O2 below).
- **Enchant** (`[+N]` in the name, `dr:enchant_level`). The brackets of **HP, ENERGY REGEN and DMG include the enchant**:
  they rise by about 5 % per enchant level (chainmail boots, level 35, rare: HP 257-278 at +0, 270-292 at +1, 296-320 at +3,
  309-334 at +4), and the roll stays inside the raised bracket. Those three stats are therefore read from unenchanted
  items only. **ARMOR and every attribute keep the same bracket at any enchant level**, so enchanted items count for them.
- **Mythic items** (boss and set pieces) have their own stats (their HP bracket is below an epic of the same level), so they are
  not in the table. Starter and training items (`Untradeable`) and anything without a level line are skipped too.
- **Roles.** `base` is DMG, HP, ARMOR, ENERGY REGEN. `innate` is any other line in the first block of the tooltip, fixed per
  kind and rarity (a weapon's own `CRUSHING: +5% (5)`). `attribute` is a random line of the second block (DEX, ITEM FIND ...).
  The same stat name can be both (CRUSHING), so the role is part of the key.
- **Shields** have no tooltips in the data; the kind is not listed. Artifacts and trinkets are not gear here.
- Levels above 100 in tier 5: the min of a base stat's bracket rises faster than the line below (the min/max ratio moves, step
  7), and so does the min of most attributes (O1 below); the max stays where it is.

## Regenerate

```
python3 -I scripts/itemdb/build_item_stats.py "<.minecraft>/drt-companion" \
    --json docs/data/item-stats.json \
    --game src/main/resources/assets/drtcompanion/wiki/item_ranges.json \
    --md docs/data/item-stats.md
```

The data folder is read-only and only the files named above are opened. `--since` moves the start of the data window (epoch
milliseconds; the default is the current wipe), `--generated` fixes the date. `--md` rewrites only the block between the
`coverage` markers below. Tests: `python3 -B -m unittest discover -s scripts/itemdb`. The jar's copy is checked against its
schema by `BundledDataSchemaTest`, the docs copy by `ItemStatsFileTest`.

## Coverage

Items per kind, tier and rarity (distinct items; `-` = none seen; every cell of the nine kinds has at least two items),
then every attribute's range per tier. Data of 2026-12-15, the day of the owner's boundary-level dump.

<!-- coverage:begin -->

| Kind | Tier | Common | Uncommon | Rare | Epic | Legendary |
|---|---|---|---|---|---|---|
| Sword | T1 | 21 | 10 | 8 | 6 | 3 |
| Sword | T2 | 4 | 5 | 4 | 4 | 3 |
| Sword | T3 | 11 | 8 | 8 | 15 | 3 |
| Sword | T4 | 15 | 15 | 21 | 17 | 3 |
| Sword | T5 | 108 | 32 | 16 | 13 | 23 |
| Axe | T1 | 21 | 16 | 7 | 17 | 3 |
| Axe | T2 | 8 | 7 | 8 | 14 | 4 |
| Axe | T3 | 22 | 11 | 11 | 3 | 2 |
| Axe | T4 | 13 | 23 | 13 | 9 | 4 |
| Axe | T5 | 67 | 35 | 17 | 6 | 5 |
| Scythe | T1 | 20 | 5 | 12 | 4 | 3 |
| Scythe | T2 | 11 | 4 | 8 | 4 | 4 |
| Scythe | T3 | 4 | 7 | 8 | 4 | 2 |
| Scythe | T4 | 8 | 9 | 17 | 12 | 4 |
| Scythe | T5 | 48 | 32 | 21 | 10 | 4 |
| Polearm | T1 | 17 | 16 | 8 | 5 | 23 |
| Polearm | T2 | 17 | 10 | 6 | 9 | 3 |
| Polearm | T3 | 6 | 8 | 5 | 4 | 2 |
| Polearm | T4 | 12 | 25 | 20 | 14 | 8 |
| Polearm | T5 | 436 | 172 | 50 | 20 | 4 |
| Crossbow | T1 | 22 | 25 | 17 | 3 | 7 |
| Crossbow | T2 | 11 | 8 | 11 | 5 | 2 |
| Crossbow | T3 | 17 | 11 | 20 | 11 | 7 |
| Crossbow | T4 | 21 | 34 | 19 | 25 | 3 |
| Crossbow | T5 | 17 | 44 | 10 | 5 | 4 |
| Helmet | T1 | 28 | 26 | 12 | 3 | 3 |
| Helmet | T2 | 12 | 6 | 12 | 12 | 2 |
| Helmet | T3 | 20 | 9 | 47 | 26 | 4 |
| Helmet | T4 | 24 | 35 | 18 | 8 | 3 |
| Helmet | T5 | 38 | 48 | 15 | 11 | 18 |
| Chestplate | T1 | 26 | 26 | 12 | 7 | 2 |
| Chestplate | T2 | 11 | 7 | 9 | 10 | 2 |
| Chestplate | T3 | 17 | 14 | 35 | 14 | 2 |
| Chestplate | T4 | 28 | 27 | 24 | 20 | 3 |
| Chestplate | T5 | 79 | 62 | 23 | 6 | 9 |
| Leggings | T1 | 21 | 22 | 22 | 12 | 2 |
| Leggings | T2 | 15 | 11 | 13 | 7 | 2 |
| Leggings | T3 | 21 | 15 | 41 | 13 | 4 |
| Leggings | T4 | 26 | 30 | 24 | 18 | 5 |
| Leggings | T5 | 64 | 58 | 18 | 7 | 8 |
| Boots | T1 | 24 | 18 | 21 | 16 | 2 |
| Boots | T2 | 13 | 6 | 14 | 3 | 3 |
| Boots | T3 | 20 | 11 | 29 | 16 | 3 |
| Boots | T4 | 19 | 27 | 22 | 31 | 4 |
| Boots | T5 | 53 | 61 | 15 | 7 | 12 |
| Shield | T1 | - | - | - | - | - |
| Shield | T2 | - | - | - | - | - |
| Shield | T3 | - | - | - | - | - |
| Shield | T4 | - | - | - | - | - |
| Shield | T5 | - | - | - | - | - |

Attribute ranges (lowest min to highest max seen at any level, over every kind and rarity):

| Attribute | T1 | T2 | T3 | T4 | T5 |
|---|---|---|---|---|---|
| ACCURACY | 4-6 | 5-8 | 6-10 | 8-12 | 10-16 |
| BLOCK | 3-4 | 3-4 | 3-4 | 3-4 | 4-5 |
| CHAIN | 7-11 | 8-13 | 11-16 | 13-20 | 16-24 |
| CLEAVE | 2-3 | 3-4 | 4-6 | 5-8 | 6-10 |
| COOLDOWN RECOVERY | 7-10 | 7-10 | 7-10 | 7-10 | 7-10 |
| CRITICAL HIT | 2-3 | 3-4 | 4-6 | 5-8 | 6-10 |
| CRUSHING | 2-3 | 3-4 | 4-6 | 5-8 | 6-10 |
| DEX | 175-200 | 200-225 | 225-250 | 250-275 | 275-300 |
| DODGE | 3-4 | 3-4 | 3-4 | 3-4 | 4-5 |
| ELEMENTAL RESISTANCE | 15-25 | 15-25 | 15-25 | 15-25 | 15-25 |
| ENERGY DRAIN | 6-9 | 6-9 | 6-9 | 6-9 | 6-9 |
| EXECUTE | 2-3 | 3-4 | 4-6 | 5-8 | 6-10 |
| FIRE DMG | 3-5 | 6-10 | 12-19 | 24-38 | 48-77 |
| GEM FIND | 6-10 | 6-10 | 6-10 | 6-10 | 6-10 |
| GLOWING | 15-30 | 20-40 | 25-50 | 30-60 | 35-70 |
| HEALING | 4-6 | 4-6 | 4-6 | 4-6 | 4-6 |
| ICE DMG | 3-5 | 6-10 | 12-19 | 24-38 | 48-77 |
| IMPALE | 10-16 | 12-20 | 16-24 | 20-30 | 24-36 |
| INT | 175-200 | 200-225 | 225-250 | 250-275 | 275-300 |
| ITEM FIND | 3-5 | 3-5 | 3-5 | 3-5 | 3-5 |
| KEY FIND | 3-5 | 3-5 | 3-5 | 3-5 | 3-5 |
| LIFE STEAL | 8-12 | 6-10 | 5-8 | 5-8 | 5-8 |
| LIGHTNING DMG | 3-5 | 6-10 | 12-19 | 24-38 | 48-77 |
| MOVEMENT SPEED | 8-10 | 8-10 | 8-10 | 8-10 | 8-10 |
| MULTISHOT | 3-6 | 4-8 | 6-10 | 8-12 | 10-15 |
| PIERCING | 3-4 | 4-6 | 5-8 | 6-10 | 8-12 |
| POISON DMG | 3-5 | 6-10 | 12-19 | 24-38 | 48-77 |
| PURE DMG | 3-5 | 6-10 | 12-19 | 24-38 | 48-77 |
| REFLECT | 3-4 | 3-4 | 3-4 | 3-4 | 4-5 |
| SHATTER | 2-3 | 3-4 | 4-6 | 5-8 | 6-10 |
| SLOW | 3-5 | 4-6 | 5-8 | 6-10 | 8-12 |
| STR | 175-200 | 200-225 | 225-250 | 250-275 | 275-300 |
| THORNS | 2-3 | 2-4 | 3-4 | 3-5 | 4-5 |
| VIT | 175-200 | 200-225 | 225-250 | 250-275 | 275-300 |
| VOID DMG | 3-5 | 6-10 | 12-19 | 24-38 | 48-77 |
| vs. ELITES | 15-24 | 18-27 | 21-30 | 24-33 | 27-36 |
| vs. MONSTERS | 5-8 | 6-9 | 7-10 | 8-11 | 9-12 |
| vs. PLAYERS | 5-8 | 6-9 | 7-10 | 8-11 | 9-12 |

Tier 5 attributes above level 100 (min + round half up of (max - min) x 5 % x (level - 100), max unchanged): 192 comparisons of a kind/attribute bracket at a level 101-105 with the bracket of the levels up to 100, 178 exact, 14 off by one step, 0 with another max.

Attributes by rarity: at 1291 level ends where two or more rarities showed the same attribute, 0 differ.

Level model (every seen inner level of a DMG, HP or ENERGY REGEN bracket predicted from the first and last level brackets, bounds min and max counted separately; errors in the stat's own units):

| Stat | Tier | Seen inner levels | Mean abs error | Max abs error | Exact |
|---|---|---|---|---|---|
| DMG | T1 | 368 | 0.1875 | 1 | 81% |
| DMG | T2 | 216 | 0.2037 | 1 | 80% |
| DMG | T3 | 260 | 0.2038 | 1 | 80% |
| DMG | T4 | 512 | 0.1699 | 1 | 83% |
| DMG | T5 | 492 | 0.2378 | 1 | 76% |
| ENERGY REGEN | T1 | 150 | 0 | 0 | 100% |
| ENERGY REGEN | T2 | 124 | 0 | 0 | 100% |
| ENERGY REGEN | T3 | 202 | 0 | 0 | 100% |
| ENERGY REGEN | T4 | 230 | 0 | 0 | 100% |
| ENERGY REGEN | T5 | 208 | 0 | 0 | 100% |
| HP | T1 | 150 | 0.2267 | 1 | 77% |
| HP | T2 | 124 | 0.3871 | 1 | 61% |
| HP | T3 | 202 | 0.005 | 1 | 100% |
| HP | T4 | 230 | 0.1 | 1 | 90% |
| HP | T5 | 208 | 0.3077 | 1 | 69% |

<!-- coverage:end -->
