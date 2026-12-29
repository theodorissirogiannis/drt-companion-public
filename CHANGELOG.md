# Changelog

## 3.2.4

### Added
- Statistics shows drop rates, player totals and luck by activity, with separate live and test-shard histories and an export of your counts.
- Altars shows the ritual success rules, statistics grouped by tier and offering type, and runs with hoverable offerings and rewards.
- Enchanting has its own Odds, Statistics and Runs tabs. New successful enchants save the resulting item for inspection.
- Dry tracks dungeon Transcendence, Rift Titan grades, trinkets, Treasure Scrolls, Mining orbs, Fishing rewards and slime drops.
- Weapon and armor tooltips show the recorded drop source and player. Named-elite mythics also identify the elite.
- The smith panel marks when a lower augment rarity gives the same rounded bonus as Legendary.
- Optional mana colours on ability shortcuts and artifacts show when you can cast twice or lack mana for one cast.

### Changed
- Capture keeps tracking during play. Save runs to disk controls which activity is recorded for later.
- Dry, Orbing, Augments, Combat and Shops share table layout and full-text hover for clipped cells.
- Short confirmations and the selected Relic swap use centered dialogs.
- HUD elements move independently and hotbar labels show current key bindings.

### Fixed
- Dungeon Collection Bin gear with a verified origin can be attributed to its original run during the active wipe.
- The Dungeoneer shows modifier quantities above the item icons and lets you scroll recorded keys independently.
- Improved tracking for tablets, key fragments, gems, chest openings, Treasure Scrolls, Realmbinders, and trinket exchanges.

## 3.2.3

### Added
- Orbing tab: Odds, Statistics and Runs pages for plus scrolls (+4 to +8) and the Orb of Chaos. Runs lists every attempt, with the icon and tooltip of items that were lost. Upgrades moved here from the Augments tab.
- Odds page: the standard success of each plus scroll and the Orb of Chaos results for normal, mythic and red mythic items; chances for several scrolls in a row, with and without the Lost City of Avalon stronghold buff; the chance an Orb of Chaos adds one specific line; bonus weight tables for weapons and armour.
- Planner: bonus weights measured from 9,477 Alteration rolls. It now knows that Crushing and Execute, and Chain and Impale, never roll together.
- Planner and Divinity: a Steps list that says what the run will do and why, so you can also do it by hand.
- Divinity: an Imprint switch. The run stops when the hardest line reaches its target, and the Enchanter's auto-imprint has that line already picked. After the imprint, Start continues on the other lines.
- Orbing: a queue of up to 20 marked items. The helpers keep their state, and each page has its own Reset.
- Planner: prices from your shop history, and an option to skip the affix end step.
- HUD status rows: Paladin ally passives and ability modifiers; Champion, Overwhelming Odds, Berserk / The Fast and Death's Grasp; a row per ailment on you that says what it does; a setting for each row, listed under its class.
- HUD: group passives. Passives that share a timer merge into one line (Start, <50%, Stacks, Nearby) and wrap onto a taller row instead of shrinking.
- HUD: effects and ailments as icons under the frame.
- Name plates: class icons for Frenzy, Cull The Weak and Potency.
- Combat: your own class-skill and beacon heals as their own sources; each player's defence under their meter line; Death Rites procs; a Holy Blessing doubled-heals estimate.
- Drops: "Dry: N" on the elite card and a tier dry count on the drops counter.
- Inventory: a MENU button at the bottom of the side column.
- Wiki FAQ: a refresh with new sections (classes, gear and rarities, enchanting, orbs, dungeons, rifts, professions, strongholds and mounts) and the latest Orb of Chaos and Transcendence facts.

### Changed
- Rows under the HP frame: one column; fish, beacon and bakery turn into icons from 5 rows, and every row from 9; hunger and profession sit under the bars; the rows scale together; rows use DR's own effect names and shorter texts.
- Buff rows end with DR's own combat timer, and passives show only in real fights.
- Orbing estimates use measured rolls: the Enchanter minimum, rounding and the buff check.
- Red mythic naming: the orb is the Orb of Transcendence, and the chaos result is "Transcend".
- Wiki: the dungeon mounts use DR's new names, and the Plains of Cyrene stronghold gives +10% Key Find.
- Under the hood: a large clean-up of the mod's internals for steadier, faster play.

### Fixed
- Start-of-combat rows show again, use the character you are playing (not the last skill tree you opened), and restart with The Fast.
- Divine Protection is shown on the HP frame.
- Class ability phases are read from chat, so the countdown is steadier.
- On-kill rows, Death Rites and the T5 helper credit the right kills. Death's Grasp rows last until the explosion, and abilities survive a world change.
- Maces in shops, gem values in every locale, key colours and the grade bar on shown items.
- Proc labels are readable in a full-window combat screen.
- Wiki item hovers show the real tooltip, including Mythic and Red Mythic.
- Orb of Chaos results are read correctly: +3 enchants, +5 levels from the item level, and Augment every line on red mythics.
- The queue fits its panel, queued items are numbered, and Divinity continues after the queue moves on.

## 3.2.2

### Added
- Orbing planner. Pick the lines you want on an item and the planner shows the odds, the expected orbs and the cost, then runs the orbs for you and stops when the target is met. Reforge, Divinity, the planner and the Enchanter imprint each have their own switch.
- Divinity "use affixes": the planner finishes a line with affixes (class affixes for STR, DEX, INT and VIT included), which is cheaper than another Divinity.
- Hands-free Enchanter: the planner picks the item, the target line and starts the imprint or its removal by itself.
- Shop price history: a price graph in the Sell and Buy boxes and in the Shops tab. Ignored listings and placeholder prices are left out of prices.
- Made-from values in the shop: what refinery orbs and altar gear are worth from what they are made of.
- Party HUD: a far member's arrow points at them, with a line for the region and place they are in (worked out from their distance as you look around), and "In <dungeon>" while they are in one.
- Treasure scrolls (parchment quests) show as one window under the Headhunter bar, on by default.
- Rampage alert with a pentakill sound.
- Combat: weapon, crossbow, ability, Thorns and Reflect lines; per-mob ailments, shock and void; proc combinations by weapon; switches for each meter line, proc and defence; environment damage lines and DPS Dummy records.
- Headhunter quick buy buttons, a Profession XP element in Move HUD, bakery restock timer, potion and fish counters.
- Settings export, import and restore.
- Skill-tree passives as status rows, with class icons; Warrior passive heals in the Combat tab.
- The killer's weapon with its tooltip in death records; dungeon and rift death messages; Blayshan's Tree mythic and level 105 messages.
- Wiki: red mythic variants with rarity grades, and an Orb of Transcendence panel in the Shift preview.
- Dungeoneer key builder copies the key to the clipboard to paste in chat.

### Changed
- Combat is out of Beta: one fight window for PvE and PvP, effects that stack multiply, measured proc values, and no separate Estimates section.
- In a dungeon only the dungeon objective shows, and in a conquest only the conquest bar (no Refinery, Bakery or scrolls).
- T5 dungeon sounds are on by default; the "stay still" voice is no longer played.
- Buffs can stack under the HP / EXP frame, and the frame grows downward with many rows.
- Long dropdowns (Shop: All) scroll.

### Fixed
- Ability bars keep their own length and name per ability and per artifact.
- The orbing panels no longer flicker or redraw during a run, and roll numbers start at #1.
- The mouse wheel works in the shop's Buy and Price boxes; tierless orbs have their recipes.
- The Dungeoneer key panel fits its frame.
- Skill-tree passives are read again and only count for your class.

## 3.2.1

### Added
- Themes. Settings → Theme has 14 light and dark themes, a custom accent colour and a live preview. The mod's menus, panels and HUD follow the theme.
- Chests, the bank and merchants are drawn in the mod's look, with tabs for the bank and merchant tiers, Consumables, Scrap and Exchange. Turn it off with "Restyle containers".
- Dungeon Realms menus and dialogs match the mod: buttons and tabs from DR's own art, and Buy, Price, Withdraw Gems and Make a Gem Note as small cards with quick amounts (1, 16, 32, 64 to buy; 1k to 100k gems).
- The Price card has ×1k, ×10k and ×100k switches: with one on, type 9 for 9,000 (or 90,000, 900,000).
- Dungeon module. Inside a tier 5 dungeon, warnings with a voice call for Glacials, Crystals, Rampage ("stay still") and Carnage Cyclone ("stay still", then "run away"). Beside the Dungeoneer's modifier page, a key builder: plan keys with each modifier's difficulty, loot and damage, start from a past run's key, see what you have and still need to buy (shown on the page's slots), and put the key into the chat box for your party.
- The Runs screen has a page per dungeon run (time, loot multiplier, kill rank, the key's modifiers, kills, gems and drops) and per conquest run (the final standings and your kills and deaths).
- Party and Messages chat sections.
- Target crosshair (QoL): the crosshair turns into an X while it is on a mob within reach, with a size setting.

### Changed
- The mod menu's tab row scrolls when the tabs do not fit, and the Combat details have more room.
- The Augment panel is one box with its odds card.
- The wiki's named elite values are updated from the latest data.

### Fixed
- Text boxes in the mod's own menus take typed letters again (wiki search, settings text rows, names), not only backspace.
- Items shown in party and private messages keep their hover in the Party and Messages sections.
- Named elite frames no longer jump under the minimap while you target a mob.
- Spacing of buttons and rows in the side panels.

## 3.2.0

### Added
- DRT Companion is now made of modules. Turn whole features on or off in Settings → Modules: HUD, Map, Capture, Dry tracker, Combat, QoL, Wiki, Augment, Orbing, Protection, Shopping, Notifications and Debug. A module that is off stops its features and hides its HUD; its settings keep their values.
- Settings are grouped by module in vertical tabs. Move HUD is the first row of Settings → HUD, and every HUD element can be moved there, the run panel included.
- Notifications are their own module, with their own switch and settings.
- The inventory panels (Orbing, Protection, Shopping, Augment) have a new look: one panel open at a time, buttons in even rows, and a panel taller than the screen scrolls with the mouse wheel.
- On the armorsmith and weaponsmith, the Augment panel is one box under the "Augment for N gems" button, with its odds inside it. Orbing shows its odds inside its own panel.

### Changed
- Run capture is now called Capture: the module, its settings and its data folder (drt-companion/capture/). The Runs screen keeps its name.
- Death messages are part of QoL. The Dry tracker is its own module (it needs Capture). Refinery, Events and the chat channel tag are part of HUD, with their settings in the HUD tab. Combat no longer needs Capture.
- The rarity glow on inventory and chest slots is a QoL setting. The HUD's own item icons keep their outline under "Rarity outline on HUD icons".
- Each module keeps its files in its own folder under drt-companion/. The first 3.2.0 launch moves your files there once, after the backup.
- Esc closes a menu page in one press and goes back to where you opened it from.
- In Augment and Orbing, pressing − or + while No cap is on turns the cap back on.
- The map's region and party readout, and the boss-bar data other HUD parts use, keep updating when the HUD is hidden or boss-bar restyling is off.
- Crash reports now have a DRT Companion section (version, which features stopped and why, the most frequent errors). After a crash, the next launch shows a notice at the title screen.
- A small diag folder (drt-companion/core/diag) keeps one short file per game launch with warnings and start/stop lines; it is pruned automatically (10 launches, 14 days, 50 MB).
- The first 3.2.0 launch backs up your config and the whole data folder to drt-companion-backup/pre-3.2.0-<date>, then upgrades your data once. If the disk is too full it changes nothing and tells you how much space is needed.

### Fixed
- Esc, Shift and the arrow keys work again in the mod's own screens.
- A feature that crashes now stops on its own with a notice, instead of breaking the other features.
- A HUD element that crashes is hidden with a notice, instead of crashing the game.
- A game hook that fails now leaves the game's own behaviour instead of crashing it. The item lock cancels the action when its own check fails.
- Log lines from DRT carry a [DRT/area] prefix, so they are easy to find in latest.log.
- The underground band layers of the map download now appear (needs DRT Companion Map 0.1.1); the game log no longer fills with Invalid path errors.

## 3.1.4

### Changed
- The map's markers and mob heads are drawn from the game's own textures and items.
- The Procs tab in Settings is now called Effects, and the death messages switch moved into it. Its four sounds are new bundled sounds.
- New setups start with a tested HUD layout, with Upgrade preview on, and with the pending chests and the region paint tool off. Your own settings are not changed.
- Pond fish on the map have no coloured background any more, only their tier outline.

### Added
- DRT Companion is now open source under the MIT licence; the source is on GitHub (theodorissirogiannis/drt-companion-public).
- The world map can come from the DRT Companion Map download (Modrinth) instead of a zip in the config folder; it updates by itself when a new map is published.
- You can use your own sounds for Item Find, Gem Find, Key Find and Loot Buff: put .ogg or .wav files in the config/drtcompanion/sounds folder and pick one in Settings, Effects.
- The welcome window says that the HUD can be moved and resized with Move HUD and switched off in Settings.

### Fixed
- Text no longer runs outside the settings menu and other windows: long descriptions wrap, and other long lines end with an ellipsis.
- The warning about an incomplete map is short, stays clear of the buttons and lists the missing areas when you hover it.

## 3.1.3

### Fixed
- The fish buff bar shows the numbers of the fish you ate (a T5 fish no longer shows the T4 numbers), also for buffs that last a minute or more.
- The equip line "+ N% vs. MONSTERS" leaves the main chat with the other lines of a gear change.
- The price drawn on flagged items in a shop sits on the top edge of the slot instead of the bottom, so the stack count stays fully visible.
- Clicking and dragging the scroll bar works again in the Changelog, Wiki, Welcome, Patch notes and Settings screens and the list screens (a left click was not recognised in this game version).

### Added
- Wiki: a Tips tab with every ">> TIP" the server has sent since December 2025, by topic (guilds, dungeons, PvP, trading, gear, fishing, travel, realms, server), current tips first, then the older wordings; the search works across them.
- Refinery timers: at the guild village refinery, a HUD line "Divinity orb ready in 23m" / "Reforge orb ready ✓" for your own orb refinements, and "Divinity: <name>, ready in 23m" for another player's (the time comes from the refinery screen and the guild chat, kept over relogs), with a chat note when one of yours is ready. Settings: HUD, "Refinery timers"; Quality of Life, "Orb ready note".
- The refinery's stored ore in the same HUD element: "Orichalcum: 58 left, ≈ 39m", from the cycle length of the Ore processing speed upgrade (3 ore per cycle of every type), narrowed by your own visits. Settings: HUD, "Refinery ore".
- A new Item Ranges tab in the wiki: pick a weapon class, armour slot or the crossbow, a tier and a rarity to see DR's min and max of every stat and attribute (HP, DMG, Item Find, DEX ...) at the tier's first and last level. An attribute is shown once per tier, as one range, because the rarity does not change it. In tier 5 the minimum of an attribute rises above level 100, so the tab also shows the level 105 range, for example "ACCURACY 10-16 (Lv 105: 12-16)". A table lists the base stats (DMG, HP, Energy Regen) at every level of the tier, worked out with DR's level rule. Values may be off by 1 point due to rounding.
- Hold Alt over an item to see its custom data (NBT) under the tooltip. Off by default: Settings, Quality of Life, "NBT on tooltips (hold Alt)".
- Upgrade preview (Settings, Quality of Life, on for a new setup): hold Shift over a weapon, armour piece or crossbow to see it one level higher (Orb of Wisdom), at +1 enchant (Enchantment Scroll, up to +8) and after an Orb of Chaos (+3, up to +9; not shown on an item that was already chaosed) next to its own tooltip, in the same rarity frame. An item at the last level of its tier (20, 40, 60 or 80) or at level 100 or higher (levels 101 to 105 only drop) has no level box.
- Every drop an Item Find proc gives is a line in the DRT chat section ("Item Find: [+4] Reflective Arcane Platemail Helmet") with the item on hover, instead of the mob's drop line.
- Sounds for Item Find, Gem Find, Key Find and Loot Buff procs, each with its own switch and a Play button: Settings, Procs. Gem Find is off by default. A resource pack can swap any of these sounds for your own.
- An "Item Find!" title in the middle of the screen for about a second and a half, in the colour of the drop's rarity (gold when the drop is not known). Settings, Procs.
- Choose per proc kind where DR's own line goes: the main chat (as before), the DRT chat section or nowhere. Settings, Procs.
- A grey [14:05] time in front of every chat line, in the main chat and in the DRT, damage, EXP and guild sections; restored chat history keeps each line's own time. Settings, Chats, "Timestamps" (on by default) and "Seconds in timestamps".
- When you log in, the chat shows the date and time (with seconds), so the kept chat history shows which day its lines are from.
- The chat input shows which channel your message goes to as a coloured tag in front of what you type: <l> local, <gl> global, <g> guild, <p> party. It follows DR's own lines ("You are now talking in GLOBAL chat.", party chat on and off, guild chat on and off) and is remembered over relogs; a command ("/...") shows no tag, and the tag is only drawn, nothing extra is sent. Settings, Chats, "Channel tag in the chat input" (on by default).

### Removed
- The Flux and Creeper counters (both are gone from the game): the Creepers cell of the stats panel and the run details.
- Gem notes are no longer counted as run loot (chests do not drop them any more), so the Gem notes cell of the stats panel is gone.

### Changed
- The refinery's timers sit under the objectives in the same style and move with them.
- The refinery shows an ore only while it still has a full cycle (3 ore) to smelt; one or two left over are no longer listed.
- Settings: the arrows step down on the left and up on the right of a value, and the descriptions of those rows say so.
- The mod's built-in game lists (the named elites, stat names, mob types, shop catalog and relic perks) are now plain readable data instead of code, so they are easier to check and to fix when the game changes.
- Every text of the menus (Settings rows and values, tabs, buttons, titles, column headers, the Welcome text, the Move HUD names, the stats panel names) is kept in one language file, so a resource pack can reword it and other languages can be added.
- Debug capture is now its own module with its own Settings tab (Debug): a switch for each thing it records (entities, containers, scoreboard / tab list / boss bars, action bar, dialogs, particles, sounds, vault and chest probes, plugin channels, map performance, mod events), the entity radius and the clean-up of old sessions. A stream that is off writes nothing, and no session folder is made until one writes. If debug logging was on, the module starts on with every stream on; otherwise it is off.
- What the mod learns about the game (your worn trinkets and their buffs, fish buffs, joined rifts and gateways, learned cooldowns, crossbow magazines, hearthstone charges, alignment, augment prices, the Enchanter's orb minimums, the named elites) is now kept apart from your settings, so the settings file holds only settings. The first launch moves it over once and keeps a copy of your old settings file (with .pre-3.1.3.bak after its name), then removes the moved entries from the settings file.
- Runs: the gear that dropped shows with its icon, and hovering it shows the item as it dropped, as in the Shops tab.

### Improved
- Much smaller logs: closed day and debug logs older than two days are compressed when the game starts (Settings, Debug, "Compress old logs", on by default; the mod still reads them), a container's items are stored once per file instead of on every snapshot, and a shop opened again with nothing changed is one short row. The debug sessions together are kept under a size cap (Settings, Debug, "Debug size cap", 2 GB by default, 0 = no cap): the oldest closed sessions are deleted first, never the open one.
- Every data file the mod writes or ships is laid out readable, one entry per line, including the ones an older version left on a single line; they are fixed once when the game starts. Nothing about their content changed.
- Fated tablets that DR now calls Legendary (Sword, Axe, Mace, Scythe, Crossbow, Armor and Ability) show that name in the shop lists instead of Epic.

## 3.1.2

### Improved
- The combat menu names every proc in full (Critical hit, not crit).
- Life steal, regeneration and other heal lines (+N HP (Life Steal) ...) go to the DMG chat section instead of the main chat.
- The party frame in large parties (6 or more) shows each member's health bar and HP instead of grey bars.
- The party frame's direction arrow stays in its place before the distance on the member's bar and is drawn after the bar, a little larger, solid white with a black outline and no background.
- The health card over a boss or elite's head uses the same HP and bar as DR's boss bar.
- Rift Titans are named in their rarity's colour: Monstrous green, Colossal aqua, Menacing purple, Malevolent gold.
- The drop counter's icon is always the sword of the tier you hold most drops of.
- The augment cost is read per item: DR's price for the item's tier (and mythic level) is remembered, and the cost box changes only the item in the smith.
- Rolls you make with DR's own Augment button are logged in the Augments tab like the mod's, with what DR charged for each.
- The Shops tab filters by kind (a gear's sword, axe, scythe, polearm, helmet and so on; an ore's, orb's or artifact's own kinds), by when an item was last seen (24 hours to 30 days, which also limits the Lowest, Median and Highest), by level, and by the marks Chaosed, Duplicated, Transmuted and Transcended; list rows carry a badge per mark. The flag editor has the same gear kinds, a level range and the marks.
- Item tooltips are always drawn on top of the Protection, Orbing, Augment and Shopping side panels.
- Chat (the game's and the mod's sections) is the topmost layer of the HUD while it shows.
- A named elite's marker tooltip on the map lists the elite's drops; hold Shift for their stats (Settings, Map: Elite drops in tooltips).
- Party members' names are purple and guild members' cyan, over their heads and on the health cards, when they are lawful; a neutral or chaotic member keeps the alignment colour on the name. The guild tag is left as DR draws it. Settings -> HUD -> "Party and guild name colours".
- The Headhunter objective is split into "Guild" (the first, big objective) and "Personal" (the three below it).
- Run details list every row of a dungeon's kill score leaderboard, not only yours.
- Settings has a Quality of Life tab for the switches that help play: inventory colours, roll quality, the low-durability pop-up, fish glow, the death, rift and gateway waypoints, the screen edges, the low-food warning, the held item name, mythic pop-ups, equip lines and pickup lines. Their config keys are unchanged and Settings search finds them there.
- Health cards over mobs and players no longer overlap: the nearest keeps its place and the others move up until every name reads, and a card never covers a player or mob in front of it.
- The Tierlock entry is hidden for good once tier 5 is open: the level in DR's tab list now tells which tiers you may use, so it also hides for a character that never saw the level-up line.
- Every scrollable pane has a scroll bar you can drag: the Runs, Augments, Orbing, Shops, Combat, Wiki, Changelog, Patch notes and Welcome tabs and Settings.
- Combat menu: opponents are grouped by mob type (Orc, Guardian, Skeleton...); damage has a heading each for what you dealt and took, saying which numbers are per hit and which per second; procs are grouped under Your hits on them, Their hits on you, Your defence and Their defence instead of You / Them on every line.
- The combat menu says Count instead of "how many times", and every number sits in a column at the pane's right edge (Total, Per second, Avg hit, Median hit; Count, Per minute, Main weapon, Crossbow).
- Combat menu, per mob type: one line per type (Skeleton, Orc ...) with what you dealt, what you took and your procs, without a line for each kind (Fiendish Skeleton ...).
- Combat menu: Damage dealt is split into main weapon, crossbow and ability, each with its DPS in combat, average and median hit; damage while afflicted by Scorch, Chill, Poison, Purify, Shock or Void is added per ailment (main weapon and crossbow apart), next to the 3.1.1 estimate; procs show how many came with the main weapon and with the crossbow.
- Combat menu: healing received by source (regeneration, life steal, ally abilities, potions), and two estimates: about how much healing the poison on you blocked, and about how much damage the chill on you cost.
- DR's combat messages are read for everything: Target Crushed, Slowed, Chilled and Silenced, Silenced on you, Guarded and Guard + now count as procs. Sounds count a proc only with the new setting "Use sounds when DR's messages are off (Beta)" (off); the accuracy proc always uses its sound.
- The combat HUD shows each meter's DPS and median hit; "Combat HUD detail (Beta)" in Settings, HUD, switches Full on for the total and the estimate, healing, weapon and proc rows under it (it replaces "Combat lines"; a config with that switch on starts as Full).
- Wiki, Guild tab: the building tiles show names only, without icons.
- The map pack warning also checks the dungeons and the Frostspire Peak conquest, not only the surface of the three worlds, and it looks at the map folders (your own scanned tiles count), so it no longer asks for drt-map-pack.zip when your map is complete.
- Ore markers for Steelpeak Mines and Dead Peaks Merchant's Pass come with the mod, no new map pack needed, and the Surface layer now also shows ore veins deep under the ground (switch: Settings, Map, Deep ores on the Surface layer).
- Ibnir Ruins is only the chaotic cave at its end, and the Excavation Site (wilderness) is its own sub-region.
- Permanent waypoints can be hidden and shown again, and renamed, in the waypoint panel or from the map's right-click menu.
- The mod menu key opens the Welcome page or the new version's Changelog until you have seen them, then the Runs tab.
- The shop's Mythic rarity filter also lists red mythic (Transcended) items.
- Hovering an item in the price help list (selling and buying) shows its full tooltip, as in the Shops tab.

### Fixed
- Guild village map after a tier upgrade: the zoomed-out map kept the old village (the player stood in the void) while the zoomed-in view showed the new one. Village chunks are scanned again whenever they load or change, buildings that are gone are dropped, and building names with no room beside their building are left out instead of drawn far away on a line.
- Exceptional rifts and gateways were never given a waypoint.
- Combat: a boss with an elite mark in front of its name (The Dark One) was counted as PvE, so its record had no damage and no elite counters (Scorch, Purify ...); the mark is now ignored.
- Combat does not count fall damage or other damage from the environment (lava, fire, contact).
- Potion healing was never counted: it is read from the Health Potion and Splash Potion heal lines now.
- Other players were missing on the minimap in dungeons, on Weferi Island and when they were at another height; a small arrow now marks a player more than 10 blocks above or below you.
- The mining and fishing EXP bar no longer shows more XP than its maximum; the totals learned before the wipe are dropped.
- Shops their owner renamed never got a nameplate: the shop is now found by the text over its chest, so its frame sits right and its name is saved next to the owner.
- Loot slime spawn areas, the spots where named elites were announced, and the Rift Lurkers and Infernal Demons that rifts and gateways spawn are no longer recorded or shown on the map; once each, the ones already recorded are removed (the old files are kept as .pre-3.1.2.bak and .pre-3.1.2-events.bak).
- A waypoint can be kept: Pin in the waypoint panel or the map menu keeps it when you reach it. "Set waypoint here" and "Set permanent waypoint here" on the map work on ground the map has not scanned yet too.
- Player kills and deaths in a conquest (DR says "eliminated" there) were not counted.
- The conquest bar no longer comes back for five minutes after the conquest has ended.
- Shops tab: Lv min, Lv max and the mark buttons fit the window (narrow windows show the marks as letters), the mark badges on a list row are no longer cut off by a long name, and Type: Gear also lists the named elite drops, so Gear with Transcended shows the transcended items.
- Shops: DR has no bows any more, so Bow is gone from the shop kinds, types and tablet rewards; stored bows read as crossbows.
- Purchases from player shops were never recorded: DR confirms them with Transaction successful, not a You bought line.
- A kill line of a mob with a two-word name ("slain by Giant Orc") was counted as a PvP death in the run's counters and badges.
- The party member's direction arrow was drawn under the health bar and could not be seen.
- Gear flags (the inventory flag panel) also match named elite drops, as the Shops tab's Type: Gear does; the remaining bow references (item kinds, the weapon card, the elite filter, kill rows) say crossbow.
- Amethyst (iron ore), lapis and the other ore types the owner had scanned in Dead Peaks (Miner's Pass, Steelpeak Crevasse, Deadwater Clearing) and Al Sahra now ship with the mod, so the ore filter shows them without a scan.
- Rift Minions, Rift Titans, Infernal Imps and Witches, and the daemons and skeletons that a gateway brings with them are no longer recorded as spawns or elites, and the saved ones are removed once (the old file is kept as .pre-3.1.2-events2.bak).
- The Tierlock entry was still shown at tier 5: the character's level was only known from the level-up line, which a character already past it never prints.
- The Wiki FAQ's energy cost row says Crossbow instead of Bow.
- Death message line 82 (BR) ignores case, and line 85 (named or lored weapon) also fires for a weapon that was only renamed.
- The Headhunter coins (yours and the guild's) are kept per character and guild, so a relog no longer clears them; opening the Headhunter HQ Merchant again refreshes them.

### Added
- Settings, Map: a minimum tier (T1 to T5) for rift and gateway waypoints.
- Letters N, E, S and W on the minimap frame and on the edges of the full map (Settings, Map: Compass letters).
- A warning when the map pack is missing or lacks a folder a complete pack has (the surface of Andalucia, Avalon City and Weferi Island): one chat line on the first join of a launch and a banner on the map, both naming the pack's version (Settings, Map). Export asks for the pack's version and writes it into the pack; a pack without one reads as version unknown.
- Minimap Elites switch: live elites show with their glow even when Mobs is off.
- Settings, Shopping: Floating shop frames switches the frames over shops off without clearing them.
- Item lock (Settings, Protection, or the switch in the Protection panel): while on, no orb, affix or enchant scroll goes onto any item, the smiths and the Enchanter refuse Augment and Imprint, and the scrap merchant, the trinket exchange and the Destroy Item confirm are refused, until you turn it off. Repair scraps and protection scrolls still work.
- Shops tab: Mark shop puts a floating frame and a waypoint on the selected item's shop, on the map too, until you open it or unmark it (right click its marker on the map); every shop's place and name are saved as you open it.
- Under DR's Price dialog (putting an item in stock) and under the Buy dialogs of a player shop, a box shows the lowest, median and highest price of similar items you have seen, and a scrollable list of the items behind them (the lowest 5, the middle 5 and the highest 5 when there are more than 15). Gear is compared by its type (sword, axe, helmet...), tier and rarity only, not by name, plus or marks (Settings, Shopping: Price help at the price input and when buying).
- Purchases from player shops and your own sales (item, amount, price, shop or buyer, time) are recorded and listed under Trades in the Shops tab; a purchase is recorded when DR confirms it (Transaction successful), gear and stackables alike (Settings, Shopping: Track purchases and sales).
- Settings, Shopping: Prices on flagged items draws the price (12.3k) on each outlined slot inside a shop.
- Move with the full map open: as soon as you move (forward, back, left, right or jump; Shift alone does not count) the map closes, so the crosshair, the camera, attacks and clicks work as in the world, and a small map at 25 % shows in the bottom right corner; it reopens as you left it 2 s after you stop (not after Esc or another screen).
- Routes on the full map: draw named lines by clicking points, drag points to move them, right click to remove one, hide, rename (Enter, Save or a click elsewhere keeps the name) or delete a route; they show on the minimap too (Settings, Map: Routes on the minimap).
- While PvP Combat runs, your party and guild members get no health card and no DR nameplate, only their coloured name, so enemies are easier to see. Settings -> HUD -> "Light party and guild names in PvP".
- Headhunter coins: your coins and the guild's are read when you open the Headhunter HQ Merchant and kept up to date from the guild chat lines (objectives completed, purchases), shown under the Headhunter objectives. Settings -> HUD -> "Headhunter coins".
- Entering a conquest's world starts a run named after it ("Frostspire Peak #2"); it ends when the conquest does and keeps the final guild board with every player's points per guild, your player kills and who killed you. Settings -> Telemetry -> "Start a run in conquests".
- A run the mod starts by itself is named when it ends by its main activity (kills, ores, fish): "Farming #3", "Mining #1", "Fishing #2", or by two when each is over a third of the three, larger first: "Mining & Farming #1". Settings -> Telemetry -> "Name runs by activity".
- The Runs list shows small badges on each run: a diamond for an epic or better gear drop (rarest shown), a pink mark for an Orb of Duplication drop, a blue one for a rare gear drop, a skull when you died and crossed swords with your player kills. The window is wider, so a run's whole row fits.
- Death messages: when you die, a line of banter appears in the middle of your own screen like a title (never in chat), chosen from your area, killer, what you carried and how many times you have died; killing players can bring one too. On by default. Settings -> Quality of Life -> "Death messages".
- Wiki, Guild tab: the webapp's Guild Village page in the game. OVERVIEW has the T1 to T5 buttons, the recommended upgrade path and the tier's building grid (each building a tile with its name, numbered in build order; hover for details). STRUCTURES lists every structure by type with costs, storage needed, build time, limit, Rations, collector and perks. The data ships in the jar, refreshed by the owner's script.
- Clean up in the Augments, Orbing and Shops tabs, and in Runs: the size on disk, delete older than N days or delete all, each confirmed with a second click. Shops clean up the seen items and trades; flags, markers, ignored items and shop places are kept.
- Combat tab: Clean up (size on disk, delete older than N days, delete all), Delete session, and the size on disk, like the other tabs.
- Death message line 80 ("Fuck you Akis and your RNG"): the third successful +4, +5 or +6 enchant or Orb of Chaos in a row without a protection scroll shows it in the middle of your screen; a failed scroll or a destroyed item starts the count again.
- Slot boxes (Settings, Quality of Life: Inventory colours) also show the rarity outline on trinkets (from their lore) and Fated Tablets (from their lore; Unbound Fate, The Veil, The Turning Key, Spoils of War and Abandoned Wealth are Common, The Unshaped is Legendary), and the tier fill on Void and Infernal Beacons (from their level), fish and ores.
- Dry tab (Module menus, beside Combat; Settings, Quality of Life, Dry tracker): how long you have gone without a drop. Kills since your last gear drop of each tier (T5: 160 kills, never), since your last drop of each tier and rarity (T5 Rare: 2,000 kills), per named elite since one of its items dropped, and per dungeon the mythic rolls (one per mob you killed in a completed run) since a mythic reward. Each row shows the count, the drops seen and the time of the last one. The counters start from your recorded runs, once (the kills of rift and infernal gateway mobs are not counted: they drop nothing); Reset group, Reset all and Clean up start them again.

## 3.1.1

### Improved
- Party members far away show DR's direction arrow next to the distance.
- Buffs (fish, beacon, bakery) are their own element in Move HUD and show with the mod's HP frame or with vanilla HP.
- Every HUD element stays fully on screen; saved positions that ended up off screen are pulled back in.
- Health cards of mobs or players you hit stay for 15 seconds, also behind walls and from far away.
- Minimap names: players standing together all get a name, and up to 15 show.
- The menu is tidier: the main screen has Welcome, Changelog and Patch notes, and a Module menus button (top right) opens the module screens (Runs, Augments, Orbing, Shops, Map, Combat) with their tabs; on one, the button reads Main menu and returns to Welcome. Escape closes the menu. Buttons shorten on small windows so everything fits at every GUI scale.

### Fixed
- The low-food bar under the crosshair no longer shows while your energy is empty.
- The damage penalty warning from monsters above your level goes to the EXP chat section, like the EXP penalty.
- The death waypoint is no longer removed right after you die; it goes when you come back to it.
- Settings now explain that party frames and objectives are one bar in DR: turning either off gives both back to DR.

### Added
- Guild villages are mapped: every guild village you enter gets its own map under its guild's name (the Villages chip), with the name of each building (Weaponsmith, Bakery, Stable ...) on the map and the minimap, learned from the building's NPCs. Villages are never part of a map export.
- Patch notes tab: a short summary of DR's Winter Wipe patch notes (tiers, status effects, elements, gear, economy and more) with a link to the full page.
- Equip lines ("old item -> new item" and the stat lines) no longer fill the main chat (Settings, Chats).
- The held item name above the hotbar can be hidden (Settings, HUD).
- Ore and drop counters beside the gem pouch and hearthstone; the icon is the tier you hold most of.
- Tierlock in the objectives: the next tier, its unlock countdown, its dungeon and the level it needs. Type /tierlock once; the mod never sends it.
- Waypoints for rift tears and infernal gateways, with level and time left; gone when you reach them, they close or their time is up; the map's Waypoints panel lists them and each can be removed on its own (Settings, Map).
- Search field in Settings: finds options in every tab by name or description.
- The main chat and the guild section come back after a relog and you can scroll back through all of them; an "earlier" line marks where this session starts. Days older than 7 are removed; Settings can keep them or clear them.
- Combat (Beta): under the DPS meter, estimates per second of what Scorch, Purify, Strength, Resistance, Shock and Void changed, how often your procs (crit, execute, shatter, cleave, accuracy, ailments) and theirs happened, dodges and blocks both ways, and damage per player in PvP. Procs also count from their sounds when DR's combat messages are off. The new Combat tab (Module menus) lists each play session's PvE total, boss fights and PvP fights, and potion healing is counted. Records are deleted after 7 days unless Settings keep them. Beta: the numbers are estimates and may change.

### Removed
- The "Use hearthstone" and "Summon mount" keys, because they are against the Dungeon Realms rules.

## 3.1.0

### Improved
- The mod was rebuilt inside for speed and stability: menus and screens are lighter, saved data upgrades itself safely, and you can still go back to 3.0.0.
- The HUD forgets the last world when you disconnect: no old bars, chat sections or timers after a rejoin.
- Sharper white minimap arrow that clearly shows where you face.
- Move HUD: moving the map no longer drags the runs panel, clicks pick the element you point at, and every box matches its real size.
- The Augments screen loads in the background.
- Debug sessions older than 7 days are cleaned up automatically (Settings shows the sizes and a clean-up button).

### Fixed
- "No map here" on the minimap after leaving a dungeon or with "Restyle boss bars" off.
- DR's energy ring and boss bars sometimes misread after joining, with Sodium/Iris or a texture pack.
- Headhunter and dungeon objectives showing wrongly or not at all after DR's quest rework.
- Party member distance.

### Added
- Names of nearby players on the minimap while you hold Tab (party members always, in green).
- Ready icons for your ability and jump, with your key under them.
- Soft green glow at the bottom of the screen below 20 % energy.
- Death waypoint with a skull, until you reach it.
- Distance of far party members in the party frames.
- Objective switches: give a bar back to DR or hide a panel part.
- Reset worn trinkets from Settings (also automatic when you switch account).
- Wipe archive: archive runs, augments, shops and orbing up to a date, restore any time; stats for the current wipe or all wipes.
- Dungeon modifiers are saved with your runs and shown in Run history.
- This Changelog tab.

## 3.0.0
