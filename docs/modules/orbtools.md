# Orb tools (maintainer only)

Covers: `src/orbtools/` · Checked against: 3.2.3

Code: `src/orbtools/java/.../feature/orbtools` (its own source set; texts in `src/orbtools/lang/en_us.json`). **Not part of the shipped jar.**
The player's jar has no Sample page in the orbing panel; the panel works the same otherwise. Built like [maptools](maptools.md).

## What it holds

- The **Sample page** of the orbing panel (a Sample tab after Planner): the orb to use (Alteration, Reforge or Divinity), a count field
  (`UiNode.Field`, 100 at first), Start / Stop, the progress "n / X" and the totals of the marked item's kind, tier and rarity in the file
  (rows per orb; for Alteration the bonus types with their number of rolls and share, top 12, most first). Code: `OrbToolsImpl`.
- The **data file** `samples.jsonl` in the module's data folder (`SampleLog`, row format in [data-files-rows.md](../data-files-rows.md)): one row per orb used,
  appended on a background thread (`drt-orbtools`); the same thread reads the file once on first use to keep the totals and counts every
  new row. Owned by this module (`docs/data-files.md`).
- The **queue**: the page samples the orbing queue (`helper.queue`, the panel's QUEUE list) item by item. Each queued item has its own count
  field (kept in memory by dupe id, empty = the main count); Start walks the queue once: an item that reaches its count ends with "Sample done",
  the queue's own advance (`OrbingModule.tickQueue`, as after a finished target run) drops it and starts the next with a new `session` id;
  any other stop (out of orbs, Stop, inventory closed, an item missing) ends the whole queue. The page shows "Item i / k" and "n / X".
- `OrbtoolsDrtModule` (requires `orbing`, parent `orbing`) installs `OrbToolsImpl` into the hook in `register`. No settings.

## How orbing reaches it

Orbing owns the extension point and never names this module: `OrbToolsHook` (public: `Tools` with `page()`, `press(key)` and `record(sample)`,
and the data records `Item`, `Entry`, `Sample`) and `OrbSample` (public: the page's state, the orb and count, `start` / `stop`, the marked
item's facts). Without the module the hook is empty: the panel has no Sample tab, `OrbSample.shown()` is false whatever the tab state, and the
hook's `press` and `page` answer nothing. The panel's header (status, marked item, Mark / Unmark, tabs) is orbing's (`OrbSidePanel.samplePanel`);
keys with the prefix `smp:` go to the tools first.

How a run goes (the clicking is the existing machinery, nothing is re-implemented):
- **Reforge and Divinity** are a normal run with no target (`OrbingModule.startSample`, flag `sampling`): the run limit is X, the per-orb step
  (`settle`) hands the before / after lines to `OrbSample.record` and skips the target check, the "buff off" stop, the affix step and the history
  row, so the sample holds the raw rolls. The page's type is switched to the chosen orb.
- **Alteration** rides on the planner session with no plan (`PlannerSession.startSample`, flag `sampling`): `tick` acts with an Alteration whatever
  the item shows, and `sampleSettle` (beside `settle`) records the bonus lines after each one. No Augmentation or Nullification, no imprint
  (an imprinted item is refused), no goal, no history row. The Planner part has to be on in Settings, as for the planner itself.
- Both stop on the usual guards: count reached ("Sample done"), out of the orb, the marked item gone, the inventory closed, an unsafe click, a
  refused item (protected, chaotic).

## Building it

`nice -n 19 ./gradlew --max-workers=1 build -Pdrt.modules=all,orbtools -Pversion=2.x.y-orbtools` builds the default jar plus this module
(`orbtools` needs `orbing`: `moduleDeps` and `moduleNeeds` in `gradle/modules.gradle`; it is in `optionalModules`). `checkPackedJar` fails when
the default jar holds this module's classes and `modrinth_publish.py` refuses a jar that lists it.

## Tests

`OrbtoolsModuleTest` (without the module no Sample page; with it the hook is filled; the module requires orbing), `OrbSampleTest` (the tab and
the page only with the tools, the count field), `SampleLogTest` (the row, the totals, reading the file back), `DisableEachModuleTest` (the
`orbtools` case), `ArchitectureTest` (the one edge `orbtools -> orbing`, `feature-edges.txt`), `FileInventoryTest` (the file's row),
`scripts/release/test_modrinth_publish.py` (a jar with the module is refused). The in-game checks are in the private testing notes for orbing.
