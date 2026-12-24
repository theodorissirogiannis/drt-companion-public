# DRT Companion

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)
[![Latest release](https://img.shields.io/github/v/release/theodorissirogiannis/drt-companion-public)](https://github.com/theodorissirogiannis/drt-companion-public/releases/latest)
[![Modrinth](https://img.shields.io/badge/Modrinth-drt--companion-1bd96a)](https://modrinth.com/mod/drt-companion)

A client-side companion mod for the **Dungeon Realms** server, for **Minecraft 26.3** with **Fabric**.

It reads what the game already shows you (chat, item tooltips, the server's HUD, your inventory) and turns it into run
statistics, augment odds, a world map with a minimap, a wiki and a cleaner HUD. It never clicks, moves or sends anything
for you.

> Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
> Not affiliated with or endorsed by Dungeon Realms.

## Install

1. **Java 25.** Minecraft 26.3 needs it; most launchers can download it for you.
2. **Fabric Loader 0.19.5 or newer** for Minecraft 26.3 (your launcher's Fabric installer does this).
3. Put these two files in the instance's `mods` folder:
   - `drt-companion-<version>.jar`, from [Modrinth](https://modrinth.com/mod/drt-companion) or the
     [releases page](https://github.com/theodorissirogiannis/drt-companion-public/releases/latest);
   - **Fabric API 0.164.0+26.3** or newer for 26.3 (Modrinth).
4. Start the game, join the Dungeon Realms server and press **Numpad 8** to open the menu.

**The world map** is a separate, optional download: [DRT Companion Map](https://modrinth.com/mod/drt-companion-map) on
Modrinth. Put its jar in `mods` next to DRT Companion. Without it the map still fills in as you explore.

**Coming from DRT Telemetry (the older name)?** Remove the old `drt-telemetry-<version>.jar`. On the first start the mod
moves your old folder and settings to the new names, so you lose nothing.

## Privacy

The mod has **no network code**. It opens no connection, sends no data and has no account. Everything it records is
written to files on your own PC, in `.minecraft/drt-companion/` and `.minecraft/config/`. Deleting a folder only deletes
that data. You can read the source here to check.

## The menu

Press **Numpad 8** (rebindable under Options, Controls, Key Binds, "DRT Companion").

- **Tabs:** Welcome, Runs, Augments, Orbing, Shops, Map, and Combat (Beta) and Dry. The Changelog and Patch notes open
  from the menu too.
- **Top right:** **Wiki**, **Move HUD** (drag, resize and choose when each HUD element shows) and **Settings**.
- **Settings** has a page for each part of the mod: Augment, Chats, Debug, Effects, HUD, Map, Orbing, Protection,
  Quality of Life, Shopping, Telemetry, Wiki and Wipes. Every part has a master switch.

Other keys: **M** opens the map, `=` and `-` zoom the minimap, Numpad 7 starts a run (Shift or Ctrl with it ends the run),
Numpad 6 shows or hides the run stats panel, Numpad 9 dumps item data for a bug report.

## What it does

- **Runs.** A run starts by itself when you leave a safe zone and ends when you come back. Each run is saved on its
  own and listed in the **Runs** tab (rename, delete, size on disk). It tracks loot (gear with its rolled stats, orbs,
  scrolls, gems and the gem tax), kills by tier and mob, XP, elites and dungeons.
- **Events.** Hot Zone elites, the conquest board and event timers: the elites a Hot Zone made elite are counted per run,
  and a conquest shows its time left and the top players per guild.
- **Augments and smiths.** A tab with the smith's odds box for the last item you looked at, statistics of what
  augmenting cost and rolled, and each augment run. The odds box also sits beside the smith's and the Enchanter's
  windows.
- **Orbing.** A panel beside the inventory: mark an item, pick Reforge or Divinity, give the rolls you care about a
  target percentage and let it orb until the rules are met or the limit is reached. An odds box shows the chance and the
  expected number of orbs, and the Orbing tab lists every run.
- **Shopping.** Flag the kinds of item you want to buy. In a player shop every match is outlined and listed with its
  price, and the hits stay on screen as a floating list on the shop's chest. Every item seen in a shop is saved in the
  **Shops** tab with its price history.
- **Protection.** Mark items so nothing can ruin them by accident.
- **Map and minimap.** The fullscreen map (**M** or the Map tab) shows the ground you have walked, with layers,
  markers, regions and sub-regions, and what the mod learned: loot chests, fish ponds, ore veins, mob spawn areas,
  named-elite spawn points and NPCs. It has search, waypoints and a region paint tool. The markers and mob heads are
  drawn from the game's own textures. The world map of the server comes from the **DRT Companion Map** download, and
  you can export your own map as a pack for friends (below).
- **HUD.** The server's glyph HUD is read and redrawn: the HP, EXP and hunger frame, energy and mana, cooldown bars, the
  action bar, buffs, a durability row, named-elite and party frames, DPS meters, the run stats panel and the objectives
  stack. **Move HUD** lets you place each element. **Combat (Beta)** adds estimates of what status effects changed, proc
  counts and PvP per player; these are estimates and may change.
- **Refinery timers.** At the guild village refinery: "Divinity orb ready in 23m" for your own orb refinements (and for
  another player's), a chat note when yours is ready, and how long the stored ore lasts.
- **Dry.** A tab that says how long you have gone without a drop: kills since your last gear drop per tier and rarity,
  per named elite, and mythic rolls of your completed dungeons.
- **Effects.** An "Item Find!" title and sounds for the server's Item Find, Gem Find, Key Find and Loot Buff lines, with a
  switch for each and a play button to preview. You can use your own sounds: put `.ogg` or `.wav` files in
  `.minecraft/config/drtcompanion/sounds/` and pick one in Settings, Effects. The same page holds the **death
  messages**, a short message on your own screen when you die or kill a player (on by default; it is never sent to chat).
- **Quality of Life.** Small helpers in one place: item colours by quality, roll quality and an upgrade preview on
  tooltips, custom item data (NBT) when you hold Alt (off by default), fish glow, low-HP and low-energy screen edges, a
  low-food warning, death and rift waypoints, hiding equip lines in chat.
- **Wiki.** Regions, tablets, named elites, trinkets, orbs, affixes, food, ores, fish, treasure scrolls, ability
  artifacts and the FAQ, plus the **Dungeons** tab (each dungeon's challenges and modifiers), the **Guild** tab (the
  Guild Village), a **Tips** tab with every tip the server has sent, by topic, and an **Item Ranges** tab with the min and
  max of each stat for a weapon or armour kind, tier and rarity.
- **Debug** (Settings, Debug; off by default). Records what is around you into session folders, which helps when you
  report a bug.

## Sharing the map

A **map pack** is one zip with your map tiles and what the mod learned in each world.

- **Make one.** Settings, Map, Advanced map settings: turn on **Map tools on the map screen**. Open the map and press
  **EXPORT**. The file is written to `.minecraft/drt-companion/map/export/` as `drt-map-pack-<date>.zip`.
- **Use one.** Rename it `drt-map-pack.zip` and put it in `.minecraft/config/`. The game loads it by itself, even while
  running. Your own sightings always win over the pack; the pack only fills gaps.
- A pack that is missing or unreadable is ignored.

## Files and settings

- `.minecraft/config/drtcompanion.json`: your settings and HUD layout. `drt-map-pack.zip` goes here too.
- `.minecraft/config/drtcompanion/sounds/`: your own effect sounds.
- `.minecraft/drt-companion/`: everything the mod saves: your runs, the augment, orbing and shop records, your protected
  items, what the mod learned about the game, your map and the debug sessions.

## Build from source

You need JDK 25.

```
./gradlew build
```

The jar is in `build/libs/`. `./gradlew runClient` starts a development client and `./gradlew spotlessApply` formats the
code. Pull requests are not accepted: see [CONTRIBUTING.md](CONTRIBUTING.md).

## Verify a download

From 3.1.5 on the jar is reproducible: building the release's tag with JDK 25 (Temurin) gives the same jar as the release.
Build it as above and compare `sha256sum build/libs/drt-companion-<version>.jar` with the SHA-256 in the release notes (or
unzip both jars and `diff -r` them).

## Bugs and ideas

Open an [issue](https://github.com/theodorissirogiannis/drt-companion-public/issues). The forms say what to include.
Remove chat lines and player names from logs before you attach them. Server problems are for Dungeon Realms' own support.

## Licence

The code is under the [MIT licence](LICENSE). The bundled Dungeon Realms data (wiki, tips, map and shop data), the sounds
and the icon are not MIT: see [NOTICE](NOTICE). Minecraft's assets are not included; the mod uses the game's own at
runtime. Fabric API is a separate download under the Apache License 2.0.

Not an official Minecraft product. Not approved by or associated with Mojang or Microsoft.
Not affiliated with or endorsed by Dungeon Realms.
