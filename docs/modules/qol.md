# Quality of Life (`drtcompanion:qol`)

Covers: `src/qol/` · Checked against: 3.2.3

Modular batch U2c. Code: `src/qol/java/.../feature/qol` (its own source set, see [build.md](../build.md)): `QolDrtModule`, `QolSettings`,
`QualityRoll`, `NbtTooltip`. The Shift upgrade preview is `feature/qol/upgrade` (`UpgradePreview`; `UpgradeModel` and the entry points `UpgradeFeature` are its `upgrade.api`, F6): `QolDrtModule` and `QualityRoll` reach it only through that api. Texts in `src/qol/lang/en_us.json`.


## What it owns

- Tooltip rows (input rows on `Tooltip`, owned by the module so they stop with it): roll quality (still needs the HUD module), NBT under the tooltip
  (hold Alt) and the upgrade preview (hold Shift; its panels are a display-only `SCREEN_SIDE` `fill()` frame layer drawn by the UI host).
- Settings (section `ui`, keys unchanged, no migration): `qualityRoll`, `nbtTooltip`, `upgradePreview`, `fishGlow`, `hideHeldName`, `hideEquipLines`,
  gated as before (HUD for fish glow and held name, Chats for equip lines). Its page is the **Quality of Life** tab, between HUD and Capture; The death messages join it as a group.
- `platform.QolPolicy`: the base reads fish glow (a mixin), the hidden held-item name (`HudTable`) and the hidden equip lines (`Hooks`) through it.
  Every reader is false while the module is absent, off or not running.

Toasts are the [notifications](notifications.md) module (C6a1) and `combatSounds` is the combat module's row; the Display tab no longer exists.

## Restyled containers (3.2.1 T4/T5)

Home: the restyle is the HUD module's (T12b). The setting `ui.restyleContainers` (`HudSettings.RESTYLE_CONTAINERS`, default on, HUD tab "Items" group) is
read by `platform.ContainerLook` through `ContainerLook.enabled`, which `HudDrtModule` installs as "setting on and the HUD module runs"; with the HUD off
every container is vanilla. The look is drawn by `app.host.ContainerSkinDraw`. DR's 9x6 windows are told apart by the title art
(`core.domain.DrContainerLayout`): the bank, collection bin and Tab N (`F200 F000 F201`) have four tabs (the current one is the position of `F209` among
the `F208/F209` markers), two option buttons (slots 7, 8) and a well on every grid slot; the merchant (`F204 F000 F205`) has five tier tabs in row 0 (the current one from "Tier N" in the title), wells only on filled trade slots and a divider between the two blocks. Scrap gear and exchange trinkets use the **bank art** (`F200 F000 F201`) with no `F208/F209` tab markers: a `STORAGE` title with no marker has no tabs (slots 0..6 draw nothing, 7 and 8 are the option buttons) and a well on every input slot. A merchant with tier tabs and the consumables have an empty row 1: at the screen's init
(`AbstractContainerScreenMixin.drt$compactRows`, only for a 222 high image, so a resize does not shift twice) the slots from row 2 on, the player's
rows and the inventory label move up 18 px and the image shrinks by 18 (client side; slot numbers stay). Consumables (the merchant art with
"Consumables" in the title) are DR's bank row 0 (slots 0..3, the stone raised, slots 7, 8 options) and the five tier tabs in slots 20..24 (row 2, the invisible `bank/blank` items DR puts there; numbers 1..5 in tier colours drawn behind the slot, so a real item icon stays on top), a line under row 0 and one under the tier tabs (each open
under its raised tab; the second one follows the row move) and wells only on filled slots. On a painted DR window every code point `U+F200..U+F2FF` (frames, tab markers, per-slot frames, tier labels) is hidden, keeping its advance; the spacers `U+F000..U+F0FF` and the text stay.

- **Which screens.** Every `AbstractContainerScreen` with a vanilla background, one general rule and no title list: chest boxes (Village Refinery,
  Mount Selector, player shops ...), shulker, hopper, dispenser, furnaces, brewing, anvil, villager, horse, the player inventory. Not restyled:
  the creative inventory. **DR's own art** screens (Bank, Collection Bin, bank tabs, Consumables, Merchant tiers ...) are plain boxes too (3.2.1 T11b): DR draws them with
  resource-pack glyphs in the *title*, and `U+F200..U+F207` are its light frame and dark slot grid. `ContainerLook.hideArt` marks those glyphs hidden (style
  insertion `HIDDEN_GLYPH`) in every text of a restyled screen, and `FontGlyphMixin` (an `@Inject` at the return of `Font.getGlyph(int, Style)`, which
  hands the text builder a glyph with the original's metrics whose `createGlyph` returns null) draws them as nothing: the builder reads the advance from `info()`
  and adds a glyph only when `createGlyph` gives one (javap of `Font$PreparedTextBuilder.accept`), so the later glyphs and the name stay in place (the text is prepared after `text(...)` returns, so a flag could not be used, the marker travels in the style). The
  mod's panel, slot wells, separator and label colour then apply as for a chest. `U+F000..F00F` and `F0F0..F0FF` are spacers; `F208` on (tab markers, tier tabs) are still drawn.
- **How.** `GuiGraphicsExtractorMixin` cancels the texture blits under `textures/gui/container/` (all blits end in `innerBlit`) and the skin paints one
  panel over the screen's box; `AbstractContainerScreenMixin` draws a slot well under every slot before the QoL glow; the vanilla label colour
  (0x404040) is replaced by the text token. `app.host.ContainerSkinDraw` is the drawing (tokens `CoreTokens.BG/SLATE_EDGE/TEXT`, `ui.ContainerTokens`);
  a line separates the container part from the player's rows (`inventoryLabelY`). Sprites (furnace flame and arrow, brewing bubbles, anvil
  field, villager trades) are vanilla's and draw over the panel; the part of those that is baked into the vanilla texture (the empty arrow outline) is gone.
- **Inventory.** `core.domain.InventoryLayout` holds the positions (sketch in its Javadoc): no recipe book (`AbstractRecipeBookScreenMixin` skips the
  button, `RecipeBookComponentMixin` makes the inventory's book never visible without sending anything), no "Crafting" label, slots 0 to 4 in one framed column
  right of the model (result first, at x 82), the off-hand under the armour column, the rows below 28 px lower (image 176 x 194), the model moved down 9 px.
  The free area where the crafting grid was (`InventoryLayout.tabsArea`, `VanillaPart.INVENTORY_TABS`, bounds from `GuiFrame`) holds the side panels' collapsed
  tabs (`>> ORBING` ...), stacked and scaled down to its width by `StandardUiHost.side` (at least 0.6, else they dock outside as before); an expanded panel docks right.
  `AbstractRecipeBookScreen` overrides `extractRenderState` without calling the container screen's, so `AbstractRecipeBookScreenMixin` also calls `ContainerLook.begin/end`.
  `InventoryScreenMixin` writes the positions at every `init` through `SlotAccessor`, vanilla ones when the setting is off, so toggling it needs no restart.
  Slot numbers and clicks are untouched.
- Side panels dock to `leftPos/topPos/imageWidth/imageHeight`, which include the taller inventory.

## Upgrade preview (C5a)

`UpgradePreview.contribution()` is a display-only `SCREEN_SIDE` contribution anchored `UiAnchor.fill()` (a frame layer, see architecture.md) on container screens, gated by the "Upgrade preview" setting. Its `FRAME` canvas does the placement through `Painter`: the item's own tooltip is measured with `tooltipWidth/Height`, vanilla's `DefaultTooltipPositioner` (kept in qol) gives where it sits, and the stack of up to four previews goes to its right (left when there is no room, shrunk to the screen height) drawn with `Painter.tooltip` in the item's DR tooltip style. `onTooltip` still only notes the hovered gear item; a note older than 100 ms is ignored. The mouse comes from `MouseHandler` (a canvas gets no mouse). The model is present whenever the setting is on (the host caches a model for 50 ms, so a model only while an item is noted would show late); the canvas draws nothing without a fresh note.

## Target crosshair

`TargetCrosshair`: while `Minecraft.hitResult` is an `EntityHitResult` on a living, alive entity (a mob or a player) that is not
an `ArmorStand`, vanilla's crosshair sprite is replaced by an X (two 1 px diagonals, `CoreTokens.WHITE`, drawn with `fill`
around the sprite's centre pixel by `QolPolicy.paintCrosshair`; the module only decides and gives the pixels). Vanilla only makes an entity hit inside the player's entity interaction range
(`LocalPlayer.raycastHitResult`), so the hit result is "in reach and looking at its hitbox". `HudMixin` wraps the first
`blitSprite` of `Hud.extractCrosshair` (the sprite; the attack indicator's blits come after it and stay) and asks
`QolPolicy.paintCrosshair`; the module binds `TargetCrosshair::paint` there. First person and F1 are vanilla's own
conditions for calling `extractCrosshair`. Settings `qol.targetCrosshair` (default on) and `qol.targetCrosshairSize`
(5..31 step 2, default 9; the pixels of each arm's span).

## Death messages (folded into QoL, R6)

The Death module no longer exists: its code is `feature.qol.death` in the QoL source set, registered by `QolDrtModule` through `DeathFeature.register` (the `death-messages` tick at 280, the `death-watch` reset, the `death/message` overlay in the foreground layer at order 200, the fact subscribers `PlayerDied`, `PlayerSlain`, `PvpKill`, `PlayerKilledPlayer`, `ItemEnchanted` and the `death-chat` system-line listener; its subscribers run after the map's `death-waypoint`). The setting `death.deathMessages` (section `death`, key unchanged) is a group of the QoL tab and switches the feature; the QoL module switch gates it with the rest. The data file `deaths.json` is in `qol/` (the step `drtcompanion:core/qol-fold` moves the interim `death/` folder; a switched-off `modules.drtcompanion:death` turns the setting off). The module `uses` the map (the region name of a death place): QoL runs without it, and a partial jar packs the map with QoL (`moduleDeps`). The map's death waypoint row (`map.deathWaypoint`) stays on the map's tab. Dry is a module of its own now ([dry.md](dry.md)).

3.1.2 batch H (plan items Q1 and Q2). Code: `src/qol/java/.../feature/qol/death` (part of the QoL source set, see [build.md](../build.md); `DeathWatch`, `DeathMessages`, `DeathAnnouncement`, `SlainLine`, `WeaponFlair`, `Loadout`,
`DeathCounter`, `EnchantStreak`), bundled texts `assets/drtcompanion/death/death_messages.json`, the settings tab in `app/menu/SettingsTable`. The decision (on by default,
on screen only, verbatim) is in the wiki: *Death messages are on screen, verbatim and on by default*.

Rampage alerts: the setting `death.rampageAlerts` (on) switches them. `SessionEffects.pvp` publishes the fact `PlayerKilledPlayer(killer, victim)` for every kill line whose killer is a player (yours, a "was eliminated by" conquest line, others'; a mob's kill never); `DeathWatch.playerKilled` feeds `RampageCounter` (pure, per killer, at most 256 killers kept). The fifth kill of one killer within 5 minutes shows "<name> is on a rampage" (`DeathAnnouncement`, kill colour) and plays `sounds/death/pentakill.ogg` through `ProcSounds.playBundled`; that killer's count then starts again, and a disconnect forgets all counts. Nothing is written to disk.

### The Quality of Life tab (Q1)

Settings has a tab **Quality of Life** (id `qol`, no module switch of its own). It holds rows that moved there from other tabs; their config keys did not
change and Settings search finds them under the new tab. A moved row is still greyed "module off" when the module it came from is off (`SettingsTable.gateOf`):
the HUD, Chats (Hide equip lines) or Capture (Announce pickups) switch; the map rows and the new one have none.

| Heading | Rows (key) | Came from |
|---|---|---|
| Inventory | Slot glow (`qol.slotGlow`: tier fill and rarity outline on every container slot; `SlotGlowSlot`, the drawing is `platform.item.SlotGlow`, shared with the HUD icons; R10 moved it here from the HUD), Roll quality on tooltips (`qualityRoll`; on a mythic also the `R─◆─E───L` scale of its main base stat beside "Mythic [Lv N]", the wiki's `MythicGrade.bar`, enchant taken out), NBT on tooltips (`nbtTooltip`, off: hold Alt over an item to list its custom data under the tooltip, at most 40 lines), Upgrade preview (`upgradePreview`, on for a new config, off otherwise: hold Shift over a weapon, armour piece or crossbow to draw the item one level higher (not on an item an Orb of Chaos was used on), at +1 enchant, after an Orb of Chaos and, on a normal mythic, after an Orb of Transcendence (the red mythic: DMG, HP, ARMOR and ENERGY REGEN one rarity up from where the spread sits, the roll at the same place in its bracket, bonus lines unchanged; `MythicGrade.transmuted`) beside its tooltip, the transmutation preview with its rarity word dark red; `UpgradePreview`, numbers in `UpgradeModel`), Low-durability pop-up (`durabilityPop`) | HUD |
| World | Fish glow (`fishGlow`), Target crosshair (`targetCrosshair`) and its size (`targetCrosshairSize`) | HUD |
| | Death waypoint (`deathWaypoint`), Rift waypoints (`riftWaypoints`), Gateway waypoints (`gatewayWaypoints`), Rift / gateway minimum tier (`eventMinTier`) | Map |
| Screen | Low-HP screen edges (`lowHpTint`), Low-energy screen edges (`lowEnergyTint`), Low food near crosshair (`foodWarning`), Hide held item name (`hideHeldName`), Mythic pop-ups (`toasts`) | HUD |
| Chat | Hide equip lines (`hideEquipLines`) | Chats |
| | Announce pickups (`chatPickup`) | Capture |
| Fun | Death messages (`deathMessages`, config `ui.deathMessages`, on) | new |

Other rows that help play but stay where they are (the plan did not list them): Move with the map open, Compass letters, Keep chat until I clear it, Mount bars.

### Death messages (Q2)

`run` no longer calls `DeathWatch`: it publishes the facts `PlayerDied`, `PlayerSlain`, `PvpKill` and `ItemEnchanted` and the death module subscribes `DeathWatch.died`, `slain`, `killed` and `itemChanged` (`app.FactTable` keeps `Waypoints.setDeath`, which runs before `died`, on `PlayerDied`). They run when the dispatch that published them ends, so a kill line's `lastSlain` is set before the death-penalty line (another dispatch) reads it. `SlainLine` lives in `core.domain`, the player-or-mob check in `platform.session.OnlinePlayers`, `EnchantStats` in `core.domain`.

**What the player sees.** One message in the middle of their own screen, title style (`DeathAnnouncement`: scale 3 down to 1.5, wrapped when it still does not fit,
fades in over 0.25 s, holds 3.5 s, fades out over 1 s; red for a death, gold for a kill). It is a HUD element (`deathmessage`, not gated by the HUD module: the
setting switches it), so DR's own region titles after the respawn are not disturbed, and it is never sent to chat, not even the DRT section.

**When.** `RunTracker.playerDied` (the death-penalty line or the health check, once per 10 s) calls `DeathWatch.died`: it counts the death, takes the place
and the loadout, and the message is chosen 300 ms later (a kill line that follows the health check is then known). In 14 of 14 deaths in the owner's logs the kill
line came 0 to 15 ms before the death-penalty line. A kill: `SessionEffects.pvp` calls `DeathWatch.killed` after counting a player kill.

**Which message.** `DeathMessages.pick`: among the messages of that kind (death or kill) that name a condition and hold, a random one that is not the one shown last;
none holds: a death takes the unconditional line 72, a kill shows nothing. The file lists, per message, the owner's line number, label, text and condition
verbatim, and the implemented condition as atoms (`when`, all must hold; documented in the file's `_doc`, pinned by `DeathMessages.known`).

| Line | Text (as written) | Owner's condition | Implemented as | Source in the mod |
|---|---|---|---|---|
| 72 | Zilrim defenitely balanced this | Generic | any death with nothing else holding | none |
| 73 | Leon wouldn't have died here | after a multiple of ten deaths | `everyTenthDeath`: the character's count % 10 = 0 | `DeathCounter` |
| 74 | Zaadlobs veggy testicles slapped you hard | Primeval Forest | region or sub-region is Primeval Forest | `AtlasData` at the death spot, else DR's region tab |
| 75 | You should of stashed those good drops before a named player doomed you | holding epic/legendary drops | `epicDrops`: epic or better gear that is not worn and not slot 1 (the drop counter's rule) | `Loadout` (`DropRule`, `dr:rarity`) |
| 76 | Now you lost Mitsukis fishing spear | dying with a spear on you | `spear`: a `FISHING_SPEAR` in the inventory | `Loadout` |
| 77 | Stop trying to buy yourself to T5 legendary like Fightland | dying with a pickaxe on you | `pickaxe`: a `PICKAXE` in the inventory | `Loadout` |
| 78 | Dark wouldn't have died with 10FPS here | Dungeon | `dungeon`: the dimension is `minecraft:dungeon_*` | `DrWorlds.isDungeonDimension` |
| 79 | You should have viewed if Boss is online | PvP, only while farming in Maltai | `pvp` and a region or sub-region that starts with Maltai (Maltai Library, Outskirts, Throne; region Dead Peaks) | kill line, atlas |
| 80 | Fuck you Akis and your RNG | 3 successful Chaos or +4, +5, +6 without a protection scroll | `enchant` kind: the third counted success since the last failure (see below) | item data (`InventoryWatcher`), `EnchantStreak` |
| 81 | Noice Win would be proud of you | 3 player kills in one run | on a kill: `kills:3`, the run's `pvp.kills` is 3 | `RunTracker.runKills` |
| 82 | Run the BR swath will come after you | kill a player named that ends with BR | on a kill: the victim's name ends with `br` (case-insensitive, batch N) | the kill line |
| 83 | You shouldn't mess with the CollosarGinger | Rift | `rift`: the dimension is `minecraft:rift_*` | `DrWorlds.isRiftDimension` |
| 84 | Maybe you should watch a Pizzahut tutorial | die to tier 1 mobs | `tier1Killer`: the killer is not a player and its name is white (T1 colour) | the kill line's name colour |
| 85 | These Ultracash pay to win players | die from a player that has a named or lored | `pvp` and `namedWeapon`: the weapon's hover has lore after its rarity line, is Mythic, or (batch N) the weapon only carries a name of its own (`WeaponFlair.renamed`) | kill line hover (`WeaponFlair`) |
| 86 | Coffees events are dope | dying with a scythe as the main weapon | `scythe`: hotbar slot 1 is a `WEAPON` whose item is a hoe | `Loadout` |
| 87 | Maybe you should of used an auto clicker | PvP, only if dying in Mure | `pvp` and the sub-region is Mure | kill line, atlas |
| 88 | Maybe Legomaniacs collection strategy was good after all | Outpost | `outpost`: the sub-region holds an outpost (`AtlasItem.outpostSize`) | atlas |
| 89 | Maybe you'll be in the next pking idiots montage | PvP, die to a named player | `killer:<player>` (a player, case-insensitive) | kill line |
| 90 | VK vs ZL typa shit | PvP, die on Avalon Stronghold | `pvp` and the sub-region is Stronghold of Avalon | kill line, atlas |
| 91 | Chukaboo would have escaped this lad | PvP, die in Jagged Rocks | `pvp` and the region or sub-region is Jagged Rocks | kill line, atlas |
| 92 | (a line naming that player) | PvP, die to a named player | `killer:<player>` | kill line |

**Line 80 (batch N, `EnchantStreak`).** "Fuck you Akis and your RNG": 3 successful Chaos or +4, +5, +6 without a protection scroll; kind `enchant`, no atom. DR prints **no success line** for an enchant or an Orb of Chaos (the owner's session of 2026-12-11: six scrolls on common T3 leggings, +1 to +6, only "You bought ... Scroll: Enchant Iron Armor." in chat). A success is read from the item: `InventoryWatcher.observeEnchants` compares each held item (same dupe id, different data) before and after the tick; the enchant level up (`dr:enchant_level`; only the +4, +5 and +6 steps and above count, the first three do not) or `dr:item_flags` bit 16 (Chaos) newly set at the same level is one success. It works with capture off. The rule chosen: **3 successes since the last failure**, any mix of enchants and Chaos orbs, any items; the third shows the message (a gold centred announcement like a kill message) and the count starts over. A failure resets it: the chat lines "Your enchantment scroll FAILED but since you had scroll protection, your item was saved." and " Item destroyed." (`DeathWatch.onChat`, from the live chat handler), and an enchant of an item that carried a protection scroll (`dr:enchant_protected`; "without a protection scroll"). The owner's +4, +5, +6 sequence triggers it at +6 (`EnchantStreakTest`).

**Dungeon and rift deaths.** DR does not kill a player in a dungeon or a rift passage: it eliminates them ("[Dungeon] <name> has been eliminated.", "[Rift Passage] <name> has been eliminated.", system chat) with no death-penalty line, so the death fact never fires there. The player's own elimination line (`core.domain.Elimination`) counts as their death for the messages (`DeathWatch.onChat` → `died()`; a second death signal within 10 s is the same death), so line 78 (dungeon) and line 83 (rift) show. The run's death count and the map's death waypoint still follow only the death fact.

**Lines 93 and 94 (2026-12-25).** "Get off the frickin treeeeee": kind `drop`, atoms `mythic` and `at:Blayshan's Tree`; gear gathered as a fresh drop (`ItemAcquired`, which carries DR's effective rarity since fact version 2) that is Mythic or Red Mythic while the player stands in Blayshan's Tree. "Giakoumakis would be proud": kind `level`, atom `level:105`; DR's "New Level: 105" line (`core.domain.LevelUp`). Like a kill message, a drop or level-up shows only a message whose condition holds.

**Player or mob.** DR's "X was slain by Y with W." line is printed for a mob's kill too, so the line alone does not say whether Y is a player. `SlainLine` reads the
colour-coded line: the verb "eliminated" (conquest) and a guild tag or a rank (`S`, `S+`, `S++`, `STAFF`) before the name mean a player; several words with neither
mean a mob; one plain word is a player only when the tab list knows it (`getPlayerInfo`). In the owner's logs (101 distinct kill lines) this sorted them into 13
eliminated, 6 tagged players, 2 single-word mobs and 80 multi-word mobs. A mob's tier is the last colour code of its name (white T1, green T2, aqua T3, purple T4,
yellow T5; a named elite in grey is none). `PVP_SLAIN` still reads only the last word of the killer, so a mob's kill still counts under PvP deaths in the run counters (unchanged).

**Where.** At the death spot: the map's `PlaceNames` service (region, sub-region or the nearest label within 120 blocks, outpost flag: the party frame's rule; a region-only leftover outline no longer names the death's region first), else DR's region tab if it was drawn in the last 10 s (the same order as the minimap
caption). No region lookup in a dungeon or rift.

**What was carried.** The inventory is already empty when a death is reported, so `DeathWatch.tick` keeps the loadout every 0.5 s while alive (`Loadout.Ring`, 10 entries);
a death uses the newest one taken at least 1.5 s before it.

**The death counter.** `deaths.json` in the data folder, per character (the account digest of `tierlock.json`), see [data-files.md](../data-files.md). It counts from the first
death after the update; a character's tenth death is the first "every tenth" one.

Line 79 stays for player kills only (owner's answer, 2026-12-12). Tests: `EnchantStreakTest`, `DeathMessagesTest`, `SlainLineTest`, `WeaponFlairTest`, `LoadoutRingTest`, `DeathCounterTest`, `DeathAnnouncementTest`, `SettingsQolTest`, the schema and inventory
tests. The in-game checks are in the private testing docs.

### Message (C5a)

The death and kill message is `DeathAnnouncement.contribution()`: a fixed full-frame OVERLAY in the foreground phase at order 200 (after the map), with no tree while nothing shows. Its colours are the tokens `death/death` and `death/kill`.

An item shown in chat (SHOW) has no `dr:*` data in its hover: `UpgradePreview.gear` then takes level and rarity from the lore ("Mythic [Lv 100]", `UpgradeModel.fromLore`) and the enchant from the "[+N]" in the name, so the grade bar draws there too.
