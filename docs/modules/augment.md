# Augments

Covers: `src/augment/` · Checked against: 3.2.4

The Augments tab, its odds box and statistics. Source: `src/augment` (`feature.augment`, carved in B8b). The player's summary is in the [README](../../README.md#modules).

## Module (modular H6)

`drtcompanion:augment` is a `DrtModule` (`feature/augment/AugmentDrtModule`), a carved module (`src/augment`, a `drtcompanion:module` entrypoint; it registers after the shopping module). Contributes the augment panel (one box, the odds a section after the stat rows) as one `SCREEN_SIDE` contribution, anchored to `VanillaPart.DIALOG_BODY` (under the smith dialog's action button, centred on the body, capped to the free height and scrolled; docked right when the dialog has under 60 px free or the smith is the container form), drawn by the UI host (`AugmentSidePanel`: `Line`s, `Button`s, the reroll cost as a `Field`; no canvas), registers the `augment` and `augment-once` ticks (positions 30 and 40), its own input row (`augment-manual`, an outgoing-packet MONITOR row: the player's own click on the smith dialog's Augment button), the every-line chat listener `ctx.chat().onLine` (new in B8b: the host calls it for each chat or system line that is not the action bar, before the system-line listeners; the `-150G` and `Transaction successful.` lines) and the smith dialog reader. `augment-manual` now runs after the debug module's `dialog-capture` row (the module registers later); neither reads the other. `StatNames` moved to `core.domain` and the run-edit function `AugmentLog.editRun` to `core.io.RunLogEdits`, which orbing shares. Uses `protection`. Its texts are the lang fragment `src/augment/lang/en_us.json`.

Switched off (Settings, Modules; takes effect at once, no restart): its ticks and panel stop, the player's own augment click and the chat lines are skipped; the augment history is kept. `DisableEachModuleTest` covers it.

**Target sets (C5a).** `AugmentRules` keeps its five sets in `core.rules.TargetSets<Integer>` (rarity per stat key, red rows, a set is met when every red row and one other row is), shared with `OrbRules`; `AugmentRules.setMet` / `metSet` delegate to it. The run log and history formats are unchanged.

## The side panel on one screen (3.2.1 T11b, T12c)

Under a smith dialog (`DIALOG_BODY` has room) the panel is laid out compact so nothing scrolls: `AugmentPanelLayout.plan(statCount, availW, roomH)` gives a `Plan`
(compact, log lines 2 to 6) from the free area under the dialog's buttons (`DialogState.actionsBelow`: width, and height down to the footer
row). It is designed for the real area of a DR dialog at 1080p and GUI scale 2: about 450 x 190 GUI px. Compact is one box (`UiNode.Panel` holding a `UiNode.Split`, both halves `Panel.bare`) in two halves.
Left: the Limit - + No cap and Reroll field row; a "Sets" label with the buttons 1 to 5 (each with a tooltip: "Set N: click to edit its targets below", green = the item meets it, blue = being edited, grey = empty); Start and Augment x1; then one row per stat, all in one column (its name in its rarity's colour, cut to 13 characters, in a fixed-width canvas of `AugmentPanelLayout.NAME_W`, then the five tier radios and the mandatory box, so every row's radios start at the same x); the last log lines.
Right: the status, the item's tier, Spent and the odds rows (`AugmentOddsRows.fit` cuts them to the rows beside the left half: the sections before "YOUR SETS" go first, then the tail, which ends in a pointer to the Augments tab's Odds page). There is no separate odds contribution; the scrolled column keeps the odds as its last section. Same buttons and keys as the column.

The odds model (landing counts, rarities, the landing maths) is the pure `core.domain.augment.AugmentOdds`; the feature passes it the target maps and must-sets.
The estimate (`compactHeight`, constants in `AugmentPanelLayout`) is not measured text: under about 444 x 150 px, or when the single stat column does not fit with one log line (seven stats fit at 190 px), the old one-column layout is used and the host scrolls it.

The smith panel marks the lowest augment rarity that reaches the Legendary rounded bonus for an existing non-mythic bonus line. It uses the displayed base roll and the [verified rounding rule](../data/item-stats.md#o2-the-augment-bonus). The marker is advisory and does not change the selected rarity or rule sets.

## Remembered setup and Reset
The Augment page keeps the target sets (targets, red boxes, the edited set) of the items last in the smith, by dupe id, 20 at most, in `augment-costs.json` under `helper.augment` (`AugmentHelperState`; [data-files.md](../data-files.md)). An empty smith changes nothing, another item gets its own sets (empty at first) and the old item's are kept, so the sets are still there when the item comes back, after closing the smith or relogging. The gem limit and No cap are settings and were already kept. **Reset** (the limit row in the compact panel, above Start in the one-column panel; two clicks within four seconds) empties the current item's sets, sets the limit back to 5000 and turns No cap off.

## Upgrades
Enchant scrolls are tracked in [Enchanting](enchanting.md) and Orb of Chaos outcomes in [Orbing](orbing.md). The `scripts/upgrades/summarise.py <data folder>...` FAQ tool is unchanged.

## Augments
The Runs page's run detail ends with a ROLLS list (newest first, the last 500, as the side log writes them, a roll that met a target ends in a check). It is built from the run's logged rolls (`AugmentStats.rollsOf`), so it is empty for runs whose rolls do not add up to the run's roll count. The Augment side panel keeps the stable width described in [orbing.md](orbing.md).
- **Screen.** `AugmentsScreen` (a SCREEN contribution drawn by the UI host; the menu tab opens it with `ctx.ui().screen`). Odds, Statistics and Runs are the screen's own tabs; the Odds page has the cost field; the footer holds Clean up, the scope button (Current wipe / All wipes), Rename and Delete (two clicks) on the Runs page, and Close. The log is read off the client thread and read again after a delete or rename, a scope change and an archive or restore.
- **Clean up** (3.1.2 batch N). The tab's Clean up button (bottom left) opens the shared clean-up window (`ui/CleanUpScreen`, `AugmentLog.cleanUp()` = `LogCleanUp` on `augments.jsonl`): size on disk, rolls and runs, oldest row; delete rows older than N days or all, confirmed with a second click. Archived wipes are kept.
- **Reroll cost per item** (3.1.2): DR's price depends on the item ("Augment for 40 gems" tier 3, 100 tier 4, 150 tier 5; a mythic item more). The price read from the smith's dialog is kept per tier and mythic level in `state/augment-costs.json` (`<tier>.<mythic>`, `AugmentCosts`; before 3.1.3 `augment["cost.<tier>.<mythic>"]` in the config), the cost box shows the price of the item in the smith and typing a number overrides it for that item only (this session), and the odds box, the Augments tab and the gem limit use it; `augment.rollCost` (150) is only the fallback for a kind not seen yet. An Imprint price is never taken as the roll cost.
- **Manual rolls** (3.1.2): a roll made with DR's own Augment button in the Weaponsmith / Armorsmith dialog is logged like the mod's, with `"manual":true`, no targets (so never a hit) and the gems DR charged. The click (the outbound `dr:dialog` packet whose `dr_click` is the dialog's Augment clickable, seen after Protection's cancel) arms `ManualRoll`; DR's "-40G", "Transaction successful." and the smith dialog shown again with the rolled item (150 to 420 ms and about 170 ms after the click in the owner's capture, 108 of 108 smith rolls) complete it, in either order; a refusal or 4 s without an answer drops it. The mod's own Start and Augment x1 clicks never arm it (`modClick`) and nothing arms during a run. The old chest smiths are not covered (DR replaced them on 2026-12-03).
- **Augments** (tab with three parts). **Odds**: the smith's odds box for the last item you looked at (the reroll cost is set in the Augment panel at the smith).
  **Statistics**: what augmenting cost and rolled (totals, rarity of every augment, roll combinations). **Runs**: each augment run,
  renamable and deletable. Data: `drt-companion/augments.jsonl`.

The Odds, Statistics, and run detail tables use the shared table renderer. The rarity and roll distribution rows keep their coloured bars beside the values. Hover a clipped cell to read its full text.

**No settings tab (modular C6a2).** The module has no settings of its own, so it has no tab; its switch is on Settings, Modules.
