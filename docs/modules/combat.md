# Combat

Covers: `src/combat/` · Checked against: 3.2.3

The DPS meter, the estimates and proc lines under it, and the Combat tab with one record per PvE session, boss fight, training-dummy fight and PvP fight. Out of beta since
2026-12-24 (owner); the estimates stay estimates.

Source:
- `core/combat` (pure, no Minecraft): `CombatTracker` (reads the events and books them), `FightClock`, `Tally` (one stretch of combat), `CombatRecord` (a
  saved row), `CombatStore`, `Notices`, `Proc`, `Names`, `HealSources`, `HitSample`.
- `src/combat/java/.../feature/combat` (the module's source set):
  - `CombatLive` feeds the tracker from the game, `CombatTargets` finds the entity a hit landed on.
  - `DpsMeter` keeps the four meters, `DpsMeterHud` draws the window, `CombatLines` builds the rows under it.
  - `CombatScreen` is the Combat tab, `CombatView` its list and detail lines, `DetailColumns` their layout, `CombatCleanUp`.
  - `CombatSettings` holds the module's settings.

The standing decision: combat estimates are Beta.

## What is read

| Input | From | Used for |
|---|---|---|
| Hit lines `N [✦✾]?DMG (src)? -> target [N HP]` and `-N [✦✾]?HP (attacker) [N HP]` | `DpsMeter.onChat` | damage dealt and taken; `✦` is a crit that landed, `✾` an ability's hit; the `[N HP]` of your hit is the target's HP after it |
| Combat notices (`* CRIT *`, `* TARGET EXECUTED *`, `* OPPONENT DODGED (name) *` ...) | `DpsMeter.NOTICE` | proc counts; ailment windows when the target's plate cannot be read |
| Sounds | `SoundHeard` input (`combat-procs`) | procs when their notice is off and "Use sounds when DR's messages are off" is on; `item.crossbow.shoot` within 4 blocks of you is your crossbow shot |
| Heal lines `+N HP (<source>) [..]` | `DpsMeter.HEAL` | healing received by source (regeneration, life steal, Blood Drinker, Devour, own class skills, beacon, ally ability, potion, other) |
| Status glyphs `effect_strength`, `effect_resistance` | `DrBarsState` effects | Strength and Resistance on you |
| The main hand's item (`dr:type WEAPON_ARTIFACT`, named "Artifact: <ability>") | `CombatLive.watchArtifact` | the ability whose `✾` hits come in the next 2 s |
| The entity you attack (`PlayerAction` ATTACK_ENTITY, `combat-target`) | `CombatTargets.attacked` | a hit line naming it within 1.5 s landed on it |
| Name plates (the text display riding a mob or player) | `CombatTargets` | which entity a hit landed on, its maximum HP (the plate's bar) and its ailments: `U+F300` Scorch, `U+F301` Chill, `U+F302` Shock, `U+F303` Poison, `U+F304` Purify, `U+F305` Void |
| Your arrows and bolts (`ProjectileSeen`, `combat-bolts`) | `CombatLive.projectile` | a bolt removed within 3 s of leaving and within 3 blocks of a living entity's box (not you) landed on it |
| The region tab's zone icon (`SessionLocation.tab().zone()`) | `CombatLive.tick` | a finished fight's meter line goes when the tab turns to `safe` |

## Fights and records

**A fight** (`FightClock`, one for PvE and one for PvP) starts with a hit dealt or taken. It lasts until 10 s after the last hit dealt or taken, or heal received,
in it (owner Q1: the time to heal up after). A heal outside a fight starts nothing, but it still counts in the session's healing. Damage from the environment
neither starts nor keeps a fight. The meter's current fight (`CombatTracker.live`, the rows under the meter) restarts after 10 s without a hit, proc or heal.

**Combat seconds** (`Tally.combatMs`) are the gaps between events up to 10 s, plus 1 s for each start. Every per-second number divides by them, never by the
session's length: the meter's rows, the estimates and the Combat tab.

**Records** (`combat.jsonl`; fields in [data-files.md](../data-files.md#combat-records-311-beta-fields-added-in-312)):
- **PvE:** all damage to and from mobs in one play session is one record; bosses are not in it.
- **Boss:** one record per boss fight. A boss is either a fixed boss in the map's table for your world (`FixedBosses`, provided by the map module) or a named elite
  with an enemy card. DR's mark in front of a name is dropped before the lookup (`Names.clean`), so "✹ The Dark One" is still a boss.
- **Dummy:** one record per fight on a training dummy (a name ending in "DPS Dummy", `Names.dummy`); its hits are not in the PvE total.
- **PvP:** one record per fight per player (a name in the tab list). A boss, dummy or PvP fight ends after 15 s without damage to or from it.
- Records older than 7 days are deleted on join, unless "Keep combat records" is on.

## Who a hit landed on

A hit you dealt is keyed by the entity it landed on, by its UUID (`CombatTargets.of`). It is the first of these that applies:
1. the entity one of your bolts landed next to within 50 ms;
2. the entity you attacked within 1.5 s;
3. the nearest living entity within 32 blocks whose plate name (element mark, guild and level dropped) or player name is the line's name;
4. otherwise, the name itself.

The per-target 8 s windows live in `core.combat.TargetAilments` (`SharedAilments.get()`), shared through the core: the tracker writes them, and other features (the HUD's plate icons) read them without knowing the combat module.

A hit's ailments are that entity's plate icons when its plate can be read (an empty plate means none). Otherwise they are your ailment notices of the last 8 s on
that entity. The shock baselines are per entity (`Tally.Base`), so two mobs with the same name never share them. The menu groups opponents by name.

## What dealt a hit

`CombatTracker.dealt`, built from the owner's tests with the projectile debug rows (plan 2.2 and 2.5):
- **Ability:** the line carries DR's `✾` mark. It is also booked on `ability:<name>`, the ability of the artifact in hand or held in the last 2 s. With no
  artifact, a `✾` line 4.5–7 s after your own "has activated Death's Grasp." is the Reaver's explosion: `ability:Death's Grasp`. In the owner's test
  of 2026-12-24 the explosion came 5.1–5.3 s after the activation, one `✾` line per mob it hit, each the same amount; together they were 40 % of all
  your damage in those 5 s, Thorns included (747 × 4 = 40 % of 7,470).
- **Thorns / Reflect:** the line names them. Each has its own line (`thorns`, `reflect`), outside All; the opponent's total still includes them.
- **Crossbow or main weapon**, decided in this order:
  1. one of your bolts is removed next to an entity within 20 ms of the line (measured 0–2 ms, either order): crossbow. So is a hit within 60 ms after a
     bolt left when a bolt lands within 1 s (impact passes through its first target);
  2. you attacked an entity yourself (the client's attack, `CombatTracker.attacked`) at most 500 ms before the hit: main weapon;
  3. one of your bolts left at most 800 ms before the hit, is still in flight and no other hit used it: crossbow. A bolt that kills its target flies on, so
     its removal comes late (20–60 s) or far from the target; in the owner's test of 2026-12-24 (p7) bolt hits came 8–470 ms after the bolt left;
  4. the first hit within 700 ms after your shot sound when the shot's bolt never showed (the server removed it before sending it): crossbow;
  5. otherwise the main weapon.

  Each bolt counts once per entity it lands next to (multishot, chain, impact). A bolt removed away from any entity, or stuck for over 3 s, is no longer in
  flight. A hit waits up to 20 ms (1 s after a bolt left) for its bolt. All and the opponent count it at once; your procs that come with it take its
  weapon once that is decided.

"All" (`Tally.dealt`) is main weapon + crossbow + abilities, each also on its own line.

## Procs

**Notices.** A proc is told by its notice (`Notices.parse`), which covers every notice DR prints, including `TARGET CRUSHED / SLOWED / CHILLED / SILENCED`, `GUARDED
N DMG (N GUARD)`, `GUARD +N` and `OPPONENT GUARDED (name)`. Procs on you (executed, shattered ...) have notices only. A crit on you is the `✦` of the `-N ✦HP` line.

**Sounds.** DR turns notices off by default. With "Use sounds when DR's messages are off" on, a proc's sound counts too (`Notices.ofSound`):

| Proc | Sound |
|---|---|
| Crit | `entity.player.attack.crit` |
| Execute | `entity.player.hurt` at pitch 0.5 |
| Opponent dodged | `entity.zombie.infect` |
| Opponent blocked | `entity.zombie.attack_iron_door` |
| Cleave | `entity.player.attack.sweep` |
| Shatter | `item.wolf_armor.break` |
| Crush | `item.mace.smash_ground` |
| Void | `block.respawn_anchor.deplete` |
| Scorch | `entity.blaze.shoot` |
| Poison | `entity.puffer_fish.sting` |
| Shock | `entity.breeze.deflect` |
| Purify | `block.enchantment_table.use` |

Shatter, crush and void were measured in the owner's test of 2026-12-24; chill has no reliable sound. A sound counts only when no notice for the same proc
comes within 150 ms, and a notice only when no sound already counted it, so nothing counts twice.

**Crits.** "Critical hit, rolled" is the `* CRIT *` notice, which also comes for a crit that was then dodged or blocked. "Critical hit, landed" is the hits with the
`✦` mark. In the owner's test, 29 of 144 crit notices had no damage line.

**Procs matched to hits.** Each of your procs other than the crit notice belongs to the hit you dealt within 150 ms of it, before or after
(`CombatTracker.procOnHit`). A damage proc (`Proc.addsDamage`: execute, shatter, cleave, crush) books that hit on its line (`Tally.phits`, `out.<proc>`), and a
landed crit on `out.crit`. A hit with none of them within 150 ms is a **Normal hit** (`out.plain`); ailments and other effects (scorch, glowing, ...) add no
damage line, their hits are in the ailments section. Procs on you are not matched to hits: hits taken are only split into `in.crit` and `in.plain`.

**Combinations.** Once a hit's 150 ms have passed, it is also booked once on the line of its exact combination, by weapon (`Tally.combos`, saved as
`pcombo`): its damage procs in a fixed order (crit, execute, shatter, cleave, crush; `plain` with none), then the effects that raised it, Scorch on the target
and Strength on you (`main.crit+crush@scorch`, `crossbow.plain@strength`; `CombatTracker.comboOf`). A hit whose weapon is decided later is booked when it is.

**Not reliable or not trackable:**
- Accuracy: DR broadcasts nothing for it (owner reports it to the DR team). The `entity.splash_potion.break` sound is an elemental hit's, not accuracy's.
- Piercing: the target's armour is not exposed; the owner's test only showed a relative +2.7 %.
- Chill's sound: only one sample.
- Ailment notices: printed only when the ailment is applied, which is why the plate icons are used.
- Other players' damage on mobs: no swing animations arrive, so it is not tracked (owner decision, see the wiki page above).

## Estimates

What effects and procs changed, over a fight or a record. In the meter's rows they are per second (over combat seconds); in the Combat tab, totals and per second.
An ailment on a target is its plate icon; without a readable plate, the 8 s after your notice or sound on that entity.

| Estimate | Rule |
|---|---|
| Crit, procs, Scorch, Strength (one hit) | Every factor that raised a hit **multiplies**: a landed crit ×2.15, execute, shatter, cleave, crush (below), Scorch on the target ×1.15, Strength on you ×1.2. Together they added `hit × (1 − 1/product)`, shared between them in the ratio of their logarithms (`Tally.shares`), so the shares add up to what the hit gained. Alone, a factor gets `hit × (1 − 1/factor)`. |
| Purify on you (lost) | `* PURIFIED *` on you for 8 s: you deal 20 % less, so `hit × 20/80` was lost |
| Purify on them (prevented) | your purify on the attacker (its plate icon, else your notice on it): it deals 20 % less, so `its hit on you × 20/80` was prevented |
| Resistance (saved) | the Resistance glyph on you: 20 % less taken, so `hit taken × 20/80` was prevented |
| Shock | per target: (average hit while shocked − average hit before it was shocked) × the shocked hits; needs a hit before the shock |
| Execute | factor 1 + 1.23 × the share of HP the target was missing before the hit. That share comes from the line's `[N HP]` plus the hit, over the maximum from the plate's bar; no factor when the maximum is not known |
| Shatter, Cleave, Crush | factors ×1.74 / ×1.47 / ×1.42 |
| Void | on-hit procs are 4/3 as likely on a voided target: a quarter of every on-hit proc's share there (crit, execute, shatter, cleave, crush; not Thorns or Reflect) |
| Poison on you (regeneration blocked) | your regeneration per second outside poison (DR's "Healing" lines) × the seconds poisoned. The poison counts for its 8 s, in combat or not, unless a heal by life steal ends it early |
| Poison on them (PvP; regeneration blocked) | each player's regeneration per second while not poisoned, from your hit lines: what their HP gained between two of your hits (gaps up to 30 s). Multiplied by the seconds your poison was on them, for its full 8 s even out of combat. If their HP rises while poisoned (life steal), the poison ends there. |
| Chill on you (damage lost) | a chill on you (`CHILLED`, from a player or an ice mob) lowers your energy, so you swing less often. Lost = (your hits per second while not chilled − while chilled) × the chilled seconds × your average hit while not chilled. Needs 5 s in each part |
| Chill on them (damage prevented) | the same with their hits on you while your chill was on them: for a player over the fight; for each mob (by entity) over the time from its first to its last hit on you, a chilled hit being one while its plate shows the icon or within 8 s of your chill on it |

| Combo Strike (about) | The Fast's skill modifier, only when the skill tree you last opened shows it chosen (its hover title is dark green; `SkillStore.chosen`): while The Fast runs (8 s from "has activated The Fast.", or until it wears off), each weapon hit on the same target as the one before gains 5 % more, up to 40 % (factor 1 + 0.05 × the hits before it in the streak; another target starts a new streak). It shares a hit's gain with the other factors. In the owner's test of 2026-12-24 the median plain hit went from 683 (first of a streak) to 860–930 from the third on during The Fast, against a flat ~550 outside it |

**Limits:**
- The proc factors were measured on a dummy with no other effect; how DR stacks them is assumed to be multiplication.
- A hit's shares are booked 150 ms after it (its procs can come that late), so the meter's rows trail the hit by that much.
- Poison and chill follow the plan's formulas and are unit-tested on synthetic data; no recorded session has real poison or chill on a player yet.

## Elemental mobs and the environment

DR puts an element mark in front of an elemental mob's name: `♨` fire, `❄` ice, `⚡` lightning, `☣` poison, `✞` pure, `✹` void. Such mobs spawn with that
element, put its effect on you with each hit and have double HP. The mob health frames (`MobHealthHud`, `NameplateBars`) show the mark in DR's own colour
(`Plate.markColour`). The combat records and the menu drop it (`Names.clean`), so "☣ Bandit" and "Bandit" are one opponent type.

Damage taken from the environment (`Names.environment`: DR names it in capitals, such as FALL, LAVA, WITHER, CONTACT, IN FIRE, ON FIRE, DROWNING) gets one
line per source under Damage taken, outside All.

## The DPS meter

A movable window (`DpsMeterHud`; Move HUD entry `dps`) with up to four lines: PvE Dealt, PvE Taken, PvP Dealt, PvP Taken.
- **Each line:** its fight's DPS (the total over the fight's length, recomputed only when a hit lands) and either the median hit (Basic) or the fight's total
  (Full). Dealt and taken of one kind share a fight.
- **While the fight runs** the line is bright. After it ends (10 s) the line stays dimmed until the region tab's zone icon *turns to* `safe`, or a new PvE or
  PvP fight starts (owner Q7). Only a change to safe counts, so a fight on a training dummy inside a safe zone stays until the next fight. With no region tab,
  nothing changes.
- **With Full detail** the estimate rows follow:
  - the estimates (per second): losses in red, gains (extra damage, damage prevented) in the plain colour;
  - the weapon lines (main weapon, crossbow, ability; Thorns and Reflect), each with its own switch, with per second and median;
  - healing by source (plain colour);
  - the average and median of your Critical hit and Normal hit hits;
  - the Procs and On you counts, then "Your defence" (what you dodged, blocked, reflected, guarded) and "Their defence" (your opponents');
  - in a PvP fight, under each player's damage line, that player's own defence against you ("Defence under each player");
  - the PvP opponents.
- **Hint:** a fight with three hits and no proc at all shows "Turn on combat messages in /toggles".

Totals also go to the run counters (`damage.pveOut` ...), and each hit is a line in the DMG chat section.

## The Combat tab

Main menu → "Combat" lists the sessions newest first, each with its PvE total, boss fights and PvP fights. The screen is full-window (the whole screen minus a margin, like the map), so the detail pane gets the width; a detail label too long for the room before its first column takes its own row with the values under it (`DetailColumns`), never an ellipsis. The detail canvas has a fixed height, counted for a pane a little narrower than the screen leaves it (`CombatScreen.paneWidth`); the spare width only leaves blank room at the end. The buttons:
- **Clean up:** the shared `ui/CleanUpScreen` with `CombatCleanUp`: size on disk, records, "Delete older than N days" and "Delete all", each asked twice.
- **Delete session:** every record of the selected session.
- **Delete:** one record, asked twice.

The size on disk is shown at the bottom.

**Layout** (`DetailColumns`, pure): a line is a label and up to five value columns, right-aligned at the pane's edge; a heading carries its column titles.
- **Widths:** the columns line up across every table. The k-th column from the right is as wide as its widest cell over all lines with two or more values,
  plus a 6 px gap, which is also kept between the label and the first column.
- **Dividers:** a grey `|` sits in the gap before each column.
- **One-value lines** (Started, Length) are right-aligned at the edge and do not widen the tables. Biggest hit sits under its table's Total.
- **Long labels:** a heading whose label would run into its titles puts the titles on their own line; any other label that is too long is cut with "...".

The canvas height assumes a 300 px pane.

**Detail of a record:**
1. **Damage dealt** (Total, Per second, Avg hit, Median hit):
   - All;
   - Main weapon, Crossbow and Ability, with one line per ability under it;
   - Thorns and Reflect;
   - **By proc, main weapon** / **By proc, crossbow** / **By proc, ability**: one full row per combination (`pcombo`), fewest procs first: "Normal hit",
     "Normal hit (+ Scorch)", "Crit", "Crit (+ Scorch + Strength)", "Crit + Crush" ... Each hit is on exactly one row. A record from before combinations
     shows one row per damage proc (`phits`) instead;
   - the biggest hit.
2. **Damage taken**, the same columns: All, each environment source, Critical hit and Normal hit, then the biggest hit.
3. **Elemental ailments** (Scorch, Poison, Shock, Void): the damage of your hits on a target while it was afflicted (Damage, Per hit, Per second),
   split into main weapon and crossbow. **Chill** and **Purify** change what their victim does to you (fewer swings, 20 % smaller hits), so their rows are
   the afflicted attacker's hits on you.
   - "Extra (est.)" is what your ailment on them changed (`CombatView.extraKey`): Scorch, Shock and Void their extra damage; Chill and Purify the damage
     they prevented; Poison the regeneration it blocked.
4. **Procs** in four groups (your hits on them, their hits on you, your defence, their defence), with Count, Landed, Per minute and, for your hits, the
   Main weapon and Crossbow counts (abilities have none). Count is every notice (a crit's is "rolled"); Landed is how many came with a hit that dealt
   damage: the `✦` hits for your crit, the matched hits for execute, shatter, cleave and crush, blank for the rest.
5. **Healing received** by source.
6. **Per mob type** (or **per player**): one line per type (`MobTypes.of`: Skeleton, Orc ...; elemental mobs included) with Dealt, Taken and your procs on it.
   The per-proc split per mob type is stored (`opps.*.kprocs`) but not shown.

The menu names procs in full (`Proc.label`: "Critical hit", "Glowing"); the meter's rows keep `Proc.shortLabel` ("Crit").

## Shake It Off

DR prints nothing when the Warrior's Shake It Off clears an ailment. `CombatLive.tick` gives `ShakeWatch` the time left of each ailment effect on the player (`Ailments`, without Poison: a life-steal heal ends it early too); one that disappears with more than 1.5 s left, while the node is chosen and you are alive, is a clear. `CombatTracker.shakeCleared` counts it on the running fight (dropped outside one) in `Tally.shake`: per ailment the seconds removed and the count. The record keeps it as `"shake": {"<ailment>": {"total": ms, "count": n}}` (only when not empty); the Combat tab's record view shows "N ailments cleared (Scorch 2, Chill 1) · Ns of ailments removed", the meter's full lines a "Shake It Off" row "cleared N · -Ns" (only when N > 0; Settings -> Combat "Shake It Off line", under the proc lines switch).

## Death Rites

DR prints nothing for the Reaver's Death Rites (a kill may take 2 s off Death's Grasp). The class ability's cooldown is the status-row overlay, which shrinks in steps of 1/16 (Death's Grasp 46 s, a step every 2.9 s). `DrSlots` publishes each step of Death's Grasp's overlay (only that ability) to `SharedCooldownJumps` (platform/session, one `core.combat.CooldownJumps`), the core's kill watch publishes each kill of yours (`MobKilled.mine()`: a hit, or a solo-inferred death within 24 blocks; the combat module subscribes) so Death Rites needs no capture setting ("Track kills" and the run module do not matter), and `CombatLive.tick` polls it. A step to k/16 at time t puts the end of the cooldown at `t + k * length / 16`, the same instant at every step without a proc; a step whose end is at least 0.7 s earlier than the last step's, with a kill from 1.5 s before to 0.7 s after it, counts as one proc per 2 s of shift (never more than the kills in the window). Counted only while the node is chosen and a fight runs (`CombatTracker.ritesProcs`, `Tally.rites`). It is an **estimate**: the length must be learned from one finished cycle first, and a lagging HUD or a missed kill shifts the count by a proc. The record keeps `"rites"`; the Combat tab's record view shows "Death Rites: N procs · -Ns cooldown", the meter's full lines a "Death Rites" row "N · -Ns" (only when N > 0; Settings -> Combat "Death Rites line", under the proc lines switch). Check against the owner's recording of 2026-12-26: the cooldown that ran 46 s without kills ended 36 s with five procs.

## Holy Blessing

DR prints no marker when the Paladin's Holy Blessing doubles a heal received. `HealDoubles` (core, pure) estimates it: per source it keeps the median of the last 20 heals as the baseline (at least 3 first); a heal within 1.5 % (and at least 2 HP) of twice the baseline counts as doubled, adds half of it as extra HP, and does not move the baseline. Only fixed-size sources are judged (Rejuvenation, Holy March, Devour, potions, the beacon buff): the owner's test showed exact doubles there (643 and 1286), while life steal, regeneration, Cleansing Aura, Leeching Poison (merged poison ticks), Blood Rites, Blood Drinker and Blood Siphon vary in size, so a double cannot be told from noise. Ally heals are not counted. `CombatLive.heal` feeds it only while the node is chosen; the record keeps `holy` by source; the Combat tab shows it under the healing and the full meter has a "Holy Blessing" row (setting `combat.meterHolyBlessing`, under the sources lines).

## Heal lines

DR's heal lines `+N HP (<source>) [N Overhealth]` are combat lines. With the DMG section on, they leave the main chat and show there as "+N ← source".
`HealSources.of` adds each one to its source:
- "Healing": regeneration;
- "Life Steal";
- "Blood Drinker" and "Devour": the Warrior passives, each on its own line (Blood Drinker a share of your current HP once a second on hit, Devour 5 % of your maximum HP on a kill; owner's Berserk test, 2026-12-24);
- your own class skills and buffs, each on its own line: "Blood Rites", "Holy March" and "Beacon Buff" (seen in the owner's logs), "Blood Siphon", "Leeching Poison", "Cleansing Aura" and "Rejuvenation" (the node's name; no own line of these in the logs yet, an ally's shows as "<P>'s Cleansing Aura");
- "Health Potion" / "Splash Potion": potions;
- "<P>'s ...": an ally's ability;
- anything else: other.

## Settings

All on the module's **Combat** tab of the Settings screen (`CombatSettings.page`).

**Combat log**
- "Combat HUD detail" (`ui.combatDetail`, Basic / Full, default Basic): what the meter shows (see The DPS meter). A file with only 3.1.1's
  `ui.combatLines` reads as Full (on) or Basic (off); `Settings.migrateCombatDetail` does this, and the old key stays for an older jar.
- "Keep combat records" (`combat.combatKeep`, off).
- "DPS meter" (`hud.dpsHud`, on).
- "Use sounds when DR's messages are off" (`ui.combatSounds`, off).

**DPS meter lines**
- PvE dealt / PvE taken / PvP dealt / PvP taken (`combat.meterPveOut` ..., on). A line that is off never shows, not even in the Move HUD preview; its totals
  still count.
- "Main weapon line", "Crossbow line", "Artifact ability line", "Thorns and Reflect lines" (`combat.meterMain`, `meterCrossbow`, `meterAbility`,
  `meterSources`, on).
- "Main weapon and crossbow" (`combat.meterWeapons`, Two lines / One line). One line shows "Weapons": both together, per second and the median of both
  samples; only while both lines are on.
- "Proc lines" (`combat.meterProcs`, on): the Procs and On you rows and each proc's estimate row.
- "Defence line" (`combat.meterDefence`, on).
- "Defence under each player" (`combat.meterPlayerDefence`, on, needs the defence line): PvP only, a line under each player's damage with their dodges, blocks, reflects and guards against you (`Tally.Opp.procs`).

Every switch of this group needs **DPS meter** (`hud.dpsHud`): while it is off they are greyed ("Needs DPS meter").

**Procs under the meter** and **Defences under the meter**: one switch per proc (`combat.meterProcCrit` ...) and per defence (`combat.meterDefenceDodge`
...). A proc's switch hides its count, yours and the one on you, and its estimate rows (Chill hides both chill estimates). Strength and Resistance are no
procs and always show. These switches change only the meter, never the records or the Combat tab. They need their group's switch ("Proc lines", "Defence line") and are greyed while it is off.

## Module wiring

`drtcompanion:combat` is a `DrtModule` (`CombatDrtModule`), loaded through the `drtcompanion:module` entrypoint (source set `src/combat`), activation
`SESSION`, no parent and no `requires`, so it runs with the run module off.

It registers:
- the `combat` tick (210);
- the `dps-meter` and `combat-live` resets, and the `combat-live` and `combat-live-flush` stops (the save on exit);
- the `dps-meter` subscriber of the `CombatLine` fact;
- the shared `AbilityState` (`SharedAbilities`, written from every chat line by the core's chat table, so it works whichever modules run): Death's Grasp's explosion window (`ClassAbilities`, 4.5 to 7 s after your "has activated Death's Grasp.") and Combo Strike's window (The Fast running);
- the MONITOR rows `combat-procs` (`SoundHeard`), `combat-bolts` (`ProjectileSeen`) and `combat-target` (`PlayerAction`);
- the DPS meter window: a movable OVERLAY contribution `hud/dps` (layout key `dps`, PANELS phase, order 90, anchored to the screen's right edge a little
  under its middle). It shows while the module runs and `hud.dpsHud` is on, whatever the DRT HUD switch says.

The core publishes the `CombatLine` fact on every chat line (`app/InputTable.liveHud`, from `LineKinds.isCombatLine`). `Session.count("damage", ...)` is a
no-op without an active run. `COMBAT_DETAIL` stays in the core settings on an allow-list (`ModuleSettingsU2b2Test`), because the load migration writes it.
The HUD host reads the keep switch through `hud.ModuleReads.keepCombat()`, which is false while the module is absent.

The prune of old records runs on the first tick with a player and after each disconnect. The combat screen is opened from `app.menu`; its texts are in
`src/combat/lang/en_us.json`.
