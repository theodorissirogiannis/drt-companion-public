# Dungeon

Covers: `src/dungeon/` · Checked against: 3.2.4

Code: `src/dungeon/java/.../feature/dungeon` (its own source set; texts in `src/dungeon/lang/en_us.json`).
Part of the default jar (owner 2026-12-24: out of beta, shipped from 3.2.1). It can be switched off in Settings → Modules like any
module.

## T5 helper (batch D1)

One HUD element, "Dungeon: T5 helper" (`T5Hud`, id `drtcompanion:dungeon/t5`, movable and scalable in Move HUD). It shows a line only
while its warning is active; while Move HUD is open it shows a sample. The warnings run only inside a T5 dungeon (`SharedDungeon.activeTier() == 5`: chat names the dungeon, written by the dungeon tracker with the run module off or capture paused too): elsewhere nothing is scanned and any shown line is cleared.

| Line | Shown | Ends |
|---|---|---|
| Kill N glacials | Glacial Skeletons (`skeleton` named "Glacial Skeleton") within 48 blocks | none left |
| Imprison: break N crystals / Healing: N crystals / N crystals remaining | End Crystals within 48 blocks; Imprison when Atzeil said Imprison or is in range, Healing when The Void Watcher is in range | none left |
| Stay still: Rampage | chat line `<boss>: Rampage` | the boss's nameplate no longer shows U+F307; 6 s after the line when the glyph was not seen within 2 s; 10 s cap |
| Stay still: Cyclone | chat line `<boss>: Cyclone` | the golden axes / swords (`item_display`) near that boss are gone; 6 s fallback; 10 s cap |

`T5Helper` is the state machine (no Minecraft types): `onChat(line, now)`, `update(Scene, now)` (returns the kinds that appeared, for the
sound) and `lines()`. `T5Scan` builds the `Scene` from the client level every tick; bosses are matched by name (`contains`, `core.domain.Bosses`; a chat call is `BossCast.parse`; the "Dungeon Modifiers:" and "Dungeon Complete!" lines that reset it, and the damage-sum line `EffectMatcher.isTotal` skips, are read by `DungeonRules` in `core.chat.parse` (`isModifiersHeader`, `isComplete`, `isDamageSum`); private-use glyphs are `core.text.Glyphs`). `T5Helper.Phase`
holds the place of the "Run away" timing (batch D2).

## Key builder (batch D3)

A side panel (`KeyPanel`, contribution `drtcompanion:dungeon/keys`, `SCREEN_SIDE` top right) beside DR's Dungeoneer modifier page. It shows
only while the container title is `Dungeoneer` and its items are `dr:type DUNGEON_MODIFIER`; the dungeon is the items' `dr:dungeon_type`
(`PastRuns.tierOf`), re-read four times a second because the items arrive after the window.

- **Table** (`core.domain.dungeon.DungeonModifier`, built from the bundled `dungeons.json` by `core.domain.dungeon.DungeonModifiers`; its rarity order is `Rarity.rank`): one row per page item with the wiki difficulty (`WikiDungeons.modifiers()`, matched by name, then by type, then by
  a name two letters away; the wiki's type is the key's, so the wiki's "Infuence" typo and the item's "Influence" are one modifier), loot and
  stack limit from the item's lore (`Loot Multiplier: +0.15x`, `Stack Limit: N`; the wiki's when absent), damage from the wiki, rarity. Sort: difficulty
  (low 1, medium 2, hard/high 3), loot, loot per difficulty point, rarity, name; click the Sort button, right-click reverses. Click a row +1,
  right-click -1 (kept between 0 and the stack limit), the wheel scrolls the list; the box on the left ticks the row. Hover shows the effect and what the key has of it. The panel's rows are sized so it ends 8 px above the screen's bottom. The keys are a list of rows (own first, then past runs in grey with "read only"; click selects; the box shows 5 keys with its own scroll bar: wheel over the key list or click and drag its bar); the first own key is selected when the page opens.
- **Layout**: the panel is 300 px wide at most; long texts (unknown lines, have summary, off-plan list) wrap at spaces into several lines. Columns: name, Difficulty (Low / Medium / High / Very high), Loot, Dmg. A side panel wider than both sides of the container collapses to its edge tab.
- **Keys** (`KeyStore`, `dungeon/keys.json`, see data-files): per dungeon, named; New key, rename in the field, Delete (asks twice).
  A click on a row with no key makes "Key N".
- **Past runs** (`PastRuns`, through capture's `platform.run.RunLog` service; none while no module provides it): "Run <date>" entries in the same list, read only, from the current wipe’s recorded dungeon history, loaded in the background. Each
  "Dungeon Modifiers:" line is matched to a wiki effect (`core.domain.dungeon.ModifierLine`): every number becomes a placeholder, the text must be the same, and
  the quantity is the first number that differs, run over wiki, rounded, kept between 1 and the stack limit (nothing differs: 1). The damage-sum
  line is skipped; a line that matches nothing is listed as "unknown". "Use as new key" copies the run.
- **Totals** (`core.domain.dungeon.KeyTotals`): loot multiplier = 1 + the sum of loot x quantity, monster damage = the sum of damage x quantity, fragments = the sum of quantities.
- **Copy**: a grey line under the button says what it copies ("Copies the whole key; paste it in chat", or "Copies only the N ticked modifiers", plus "in N parts" for 2+ parts). The mod never sends chat or commands (`NoServerCommandTest`). The button puts `<prefix>T5 key "<name>": 2x Monster
  Rarity, ...` on the clipboard (it reads "Copied" for 1.5 s); the player pastes it into chat. The window stays open. Only the ticked modifiers when any is ticked. Over 256 characters the text is split at ", "
  into `T5 key "<name>" 1/3: ...` parts and the button reads "Copy 1/3", then "Copy 2/3": each click copies the next part.
- **To buy on the slots**: an amber outline and an "xN" badge for the remaining purchases. The badge draws over the modifier icon with a dark backing.
- **Have / need** (batch D4, `HaveNeed` pure, `ItemScan` reads the items): for the key shown, per planned type `toBuy = max(0, quantity - applied -
  in bag - in storage)`; the totals are Dungeon Key Fragments (one per modifier). The key is the bag's Dungeon Key of the page's dungeon that fits the
  plan best (most applied that the plan wants, up to its quantity, then fewest applied that it does not; the first on a tie; none: applied 0). Its
  applied modifiers are `dr:dungeon_modifiers` in the key's custom data (`dr:<type>` lower case to count; `dr:basic_modifier` is the damage sum and
  ignored). Modifier items are `DUNGEON_MODIFIER` items counted by `dr:modifier_type` and stack size. The panel adds a "Have" column (`2+1/4` =
  applied + bag + storage over need, or a tick when covered; green covered, amber partly, red none), a line with the key's state ("key with 5
  modifiers"), the summary "On key: K · in bag: B · stored: S · to buy: N fragments" and "On key, not in plan" for applied modifiers the plan lacks.
- **Slot highlight**: the display-only `SCREEN_SIDE` frame layer (`drtcompanion:dungeon/keys_to_buy`) draws after the container items. It matches the merchant page's modifier stacks by identity.
- **Storage** (`StorageStore`, `dungeon/storage.json`, see data-files): while a `Dungeons and Realms (n/m)` container is open (tick, four times a second)
  its modifier items are counted per dungeon and the page's rows replaced; a page with no item yet is not read (the items arrive after the window).
  Counts of the pages never opened are unknown (0); only counts as last seen, so items taken or bought elsewhere show after the next visit.

The module `uses` `wiki` and `capture` in its descriptor, but compiles against neither: it reads the modifiers from `core.domain.dungeon.DungeonModifiers` and the stored runs through capture's `RunLog` service (`ServiceRef`; absent with capture off). `moduleDeps` has no `dungeon` entry any more.

## Runs views (batch D5)

The module provides the capture module's `RunViews` service (`RunViewsProvider`), so the run browser draws two views above the plain Details; with the module switched off the browser is unchanged. The builders are pure (rows to lines) and tested in `RunViewsTest`.

- **Dungeon run** (`DungeonRunView`, one block per row of the run's `dungeons.jsonl`): the header (dungeon, completion time, loot multiplier, kill rank and score, group); **Key** (each "Dungeon Modifiers" line read back with `EffectMatcher`: the wiki name, the quantity, the wiki's difficulty; lines no wiki modifier matches are kept as text, the damage-sum line is dropped); **Kills** (`kills.jsonl` rows whose time `t` lies in the dungeon's span, the dungeon row's `t` minus its completion time; bold names are listed first as bosses; when no row falls in the span every kill of the run is used and the line says "whole run"); **Gems** (`rewardGems` and the `gems_received` rows of `events.jsonl` in the span); **Drops** (the row's `rewards`, the Transcendence and Wisdom orb counts).
- **Conquest run** (`ConquestRunView`, from the run summary's `conquest` object): the final standings (rank, guild, points, your guild marked with a star) with each player's points, then your own PvP kills and deaths and whom you killed (the `pvp` and `pvpKills` counters). Not available in the data: the points over time (only the last guild board is recorded, not the minute updates) and other players' kills (only your own are recorded). The conquest board also stays in the plain Details.

## Settings (section `dungeon`)

`keyBuilder` (the panel, on by default) and `keyPrefix` (the text the key message starts with, default `/p `).

`t5Hud` (the window), `t5Glacials`, `t5Crystals`, `t5Rampage`, `t5Cyclone` (each line, on by default) and `t5GlacialsSound`, `t5CrystalsSound`,
`t5RampageSound`, `t5CycloneSound` (the line's own sound when it appears, on by default: `src/dungeon/resources/assets/drtcompanion/sounds/dungeon/`: `glacials`, `crystals`, `rampage` / `cyclone` when cast, and `run_away` at Cyclone's run-away moment (`.ogg`; `stay_still.ogg` stays in the jar but is not played: `T5Hud.STAY_STILL_VOICE` is off, as the voice came too late), played by `ProcSounds.playBundled` at the master volume; the orb pickup if it cannot be played). A config 3.2.1 saved had them off (the default then): the first tick turns the four on once and sets the hidden `t5SoundsRev` to 1, so a later choice stays. The state is forgotten on disconnect (`onReset`) and by
the chat lines "Dungeon Modifiers:" and "Dungeon Complete!".

The key builder colours a modifier's rarity with the shared data colours (`DataPalettes.rarity`, the same as `Theme.rarity`).
