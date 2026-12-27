# HUD: refinery timers (guild village)

Covers: `src/hud/` · Checked against: 3.2.3

Part of the HUD module ([hud.md](hud.md)).

3.1.3 batch B (plan items G2 and G3). Code: `src/hud/java/.../feature/hud/refinery` (`Refinery` reads the screen and the chat, `RefineryHud` draws), pure rules in
`feature/hud/refinery/model` (`RefineryText`, `OrbTimers`, `OreRates`, `RefineryLines`), texts in `src/hud/lang/en_us.json` (`drtcompanion.refinery.*` and the Refinery block's settings keys), state in
`drt-companion/hud/state/refinery.json` (see [data-files.md](../data-files.md)). Settings: HUD tab **Refinery timers** (`refineryHud`) and **Refinery ore**
(`refineryOres`), Quality of Life **Orb ready note** (`refineryChat`). The block has no Move HUD element of its own: it is the last block of the objectives stack (`RefineryHud.entry` supplies a `DrPanels.Kind.REFINERY` entry through the `platform.hudtext.ObjectivesEntry` service, `app/hud/PanelsHud` appends it) and moves with "Objectives".

**Bakery restock.** The guild village bakery ("Bakery Merchant" screen) gets the same kind of entry, titled "Bakery", after the refinery's: "Restock in 1h 29m", then "Restocked ✓" once the time passed. `Refinery` reads the open bakery screen every 10 ticks; `BakeryTimer.restockMs` takes the time from an item's lore line `Restock Time: 1h 29m 59s` and keeps the end time as `bakery.restockAt` in `refinery.json`, so it survives a restart; a read with items but no such line clears it. Setting: HUD tab **Bakery restock timer** (`refinery.bakeryHud`, on).

## Registration (R5)

The refinery is part of the HUD module, not a module of its own: `HudDrtModule.registerRefinery` adds the `refinery` tick (position 250), a MONITOR/PASS input row for the container click, a system-line listener for the guild chat and provides the `ObjectivesEntry` service that `PanelsHud` asks. It has no switch of its own: switching the HUD off stops the reader, its chat notes and its objective entry; the state is kept. `DisableEachModuleTest` covers the HUD case. Its settings (`RefinerySettings.HUD/ORES/CHAT`, section `refinery`) are the "Refinery block" group of the HUD tab, before the Event panels group.

## What the player sees

One block titled "Refinery" in the objectives style, drawn under the last objective block (at the objectives' top when there is none) and only while it has something to say: one line per orb kind that is refining or waiting to be retrieved (yours, and other players': one slot per kind whoever uses it), then a line per ore the refinery holds.

- Another player's: `Divinity: <name>, ready in 23m`, `Divinity: <name>, ready (not retrieved)`, `Reforge: <name>, refining (time unknown)`. The "Orb ready" note below is for your own orbs only.
- `Divinity orb ready in 23m`, `Reforge orb ready ✓` (stays until claimed), `Reforge orb refining (time unknown)` (see below). Both kinds can run at the same time.
- When an orb becomes ready the DRT note `Your Divinity orb is ready at the Village Refinery.` is written to the main chat once (also when it finished while you were away, at the first tick after login).
- `Orichalcum: 58 left, ≈ 39m` once the cycle length is known, else `Orichalcum: 212 stored (3h ago)`. An ore with nothing left is not shown.

## How each is detected

**Orbs.** The screen titled "Village Refinery" is read twice a second while it is open (no debug logging needed).

| Item on the screen | Meaning |
|---|---|
| `Refinement: Orb of Divinity` / `Orb Of Reforging`, lore `[ Refinement Time: 7m 30s]` | idle; the time is what a refinement takes now and is remembered per kind (`full`). It is not fixed: 30 m / 2 h in some sessions, 7 m 30 s / 30 m in others, `Instant` for a Reforge with equipment (stored as 0) |
| `Refining: ...`, `Refiner: <name>`, `[ Refinement Time: 23m 46s]` | running; the refiner's name is kept (`who`), yours or another player's, and the end is `now + the time left` (exact) |
| `Refined: ...`, `Refiner: <name>` | done, waiting to be retrieved: ready |
| the idle item | nothing is refining that kind: the timer is cleared |

Guild chat: `<TAG> <name> has started a divine / reforge refinement.` (anyone's) starts a timer without opening the screen: the end is `now + the last remembered full time` of that kind; without a remembered time (or with `Instant`) the HUD says "refining (time unknown)" and the screen fixes it. `<TAG> <name> claimed their divine / reforge refinement orb.` (or `claimed <owner>'s ...`) by anyone clears the kind.

**Ore.** `Ore Stored: n/max` on each `<Ore> Ore` item is recorded per ore with the time. The cycle length is read from the upgrade item `Ore processing speed` ("Ore processing speed: 150+" under Current Benefits): it is the seconds of one smelting cycle. Each cycle takes 3 ore of every stored type, all types in parallel, so the counts fall in steps of 3 and a type with `c` ore is done after `ceil(c / 3)` cycles. "Max ore storage" is a separate upgrade with its own level (the denominator of `Ore Stored`); neither is inferred from the other.

Smelting takes 3 ore per cycle, so a store of `3k + r` ore stops at `r` (1 or 2 never smelt): the end time is that of the last full cycle (`floor(n / 3)` cycles), the count stops at `r` (`Row.remainder`) and a row with fewer than 3 ore left is not shown.

The cycle clock does not start at the deposit, so with one snapshot the time is the upper bound `floor(c / 3) × cycle`. A series of snapshots (since the last deposit, withdrawal or click on the screen, which each start a new one) narrows the phase of the clock: a count seen `m` cycles below the first says boundary `m` had passed when it was first seen and boundary `m + 1` had not while it was last seen. The estimate is the middle of the remaining interval. A drop that is not a whole number of cycles, more ore than before, a different cycle length, a gap of over 30 minutes or contradicting bounds start a new series.

Full stack, `ceil(capacity / 3) × cycle` (both levels read from their own items; `OreRates.fullStackMs`, tested for all nine combinations):

| storage \ speed | 180 s (L0) | 165 s (L1) | 150 s (L2) |
|---|---|---|---|
| 192 (L0, 64 cycles) | 3h12m | 2h56m | 2h40m |
| 240 (L1, 80 cycles) | 4h00m | 3h40m | 3h20m |
| 288 (L2, 96 cycles) | 4h48m | 4h24m | 4h00m |

Each cycle gives 2 scrap per type ("3 ore -> 2 scrap" in the Kaulgan Ironfist dialog); the HUD does not show scrap.

## What needs the owner's in-game data

The ore model rests on three captured sessions (levels 1 and 2). A level 0 store (180 s) and an ore count that is not a multiple of 3 after a deposit are not seen yet; the private testing docs list the in-game checks.
