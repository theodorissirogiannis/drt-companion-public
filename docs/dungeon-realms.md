# Dungeon Realms

Covers: `src/main/resources/assets/drtcompanion/`, `src/map/resources/assets/drtcompanion/map/`, `src/main/java/com/drtheory/companion/core/skills/` · Checked against: 3.2.3

A reference for the Dungeon Realms (DR) server itself: its worlds, places, classes, items and combat. It describes the
game, not any program that reads it. The facts come from what DR prints (tooltips, chat, menus, the region tab) and from
the data bundled in this repository, so a number here is what DR showed, and a gap is marked "not recorded". The
bundled data and its schemas are in [bundled-data.md](bundled-data.md); the item stat brackets are in
[data/item-stats.md](data/item-stats.md).

Scope notes: places are named, with no coordinates or region bounds. Player data is not used. DR changes its rules
between wipes; the item data in this page is from the wipe that began on 2026-12-02.

## 1. What DR is

DR is a Minecraft server running Minecraft 26.3 with its own RPG rules on top: levelled gear and mobs, five tiers,
four combat classes, dungeons, elites, a gem economy and guild conquest. Everything is server-driven: items carry
custom data (`dr:` keys), and the player sees DR's own tooltips, chat lines, notices and tab-list header.

- **Levels and tiers.** Gear, mobs and players have a level. A tier is a band of 20 levels: T1 is levels 1-20, T2
  21-40, T3 41-60, T4 61-80, T5 81 and up (the highest level seen on gear is 105). Tier colours in names are white (T1),
  green (T2), aqua (T3), light purple (T4) and yellow (T5).
- **Classes.** Rogue, Reaver, Warrior and Paladin, each with a skill tree and one class ability (section 3).
- **Realms.** The server is split into dimensions told apart by id prefix: the main overworld (`minecraft:overworld`),
  dungeon instances (`minecraft:dungeon_<epoch>_<n>`, a new one every run), rift instances (`minecraft:rift_<n>`),
  conquest instances (`minecraft:conquest_<epoch>_<n>`, a new one every conquest) and guild villages
  (`minecraft:village_<uuid>`, one per guild).
- **Alignment.** Places are Lawful, Wilderness, Chaotic or Warzone (section 2); a player can also be "chaotic" (the
  line "YOU ARE NOW CHAOTIC" announces it).
- **Economy.** Gems are the currency (printed as "1.2k" or "1,950G"); guilds are taxed on gem gains ("N gems were paid
  as tax to X."). Dungeon Key Fragments, portal shards, rift fragments and scrap are the other currencies seen.

## 2. Worlds and places

### 2.1 The overworld map

The main map is a continent of eleven named regions plus a declared Birch Forest. Each region has sub-regions (towns,
camps, caves), outposts, named elites and one stronghold. Two smaller maps exist beside it: the city of Avalon (its own
map, eight NPCs recorded) and Weferi island (mob levels 1-2).

Each sub-region carries an alignment and a layer. Of the 151 bundled sub-regions: 91 Wilderness, 16 Chaotic, 12 Lawful,
7 Warzone, 25 with no alignment recorded. 109 are Surface, 35 Caves and 7 Surface and Cave.

- **Lawful** (safe towns and hubs): Andleheim Pier, Avalon City (Safe Zone), Crestguard Keep, Crestwatch, Cyrennica,
  Dark Oak Tavern, Dead Peaks Mountain Camp, Gloomy Hollows, Harrison's Field, Roughblood, Tripoli, Trollsbane Tavern.
- **Chaotic**: Blayshan's Tree, Chief's Glory, Cop'Jak's Tree, Dwarven Mines, Fort Ironcrown, Great Forge of Avalon,
  Helmchen, Ibnir Ruins, Maltai Throne, Mure, Settler's Interlude Ruins, Shimmering Grotto, Sleetstone Temple, The Iron
  Isles, Tomb of Champions, Zephyr's Tower.
- **Warzone**: the seven strongholds (Al Sahra, Arid Expanse, Avalon, Cyrene, Dreadwood, Frozen North, Jagged Rocks).
- **Wilderness**: everything else with an alignment.

DR's region tab spells "Plains of Cyrene" as "Cyrene".

### 2.2 Regions

The "mob levels" are the tier and level bands DR's region tab reported for mobs there (observed, so a band can be
narrower than the true one). An outpost is a capturable point with a team size (1v1 to 5v5) and a tablet it gives.
The tablets are listed in section 4.6.

### Birch Forest

- Tier 0. Mob levels seen: not recorded.
- Stronghold: not recorded.

### Plains of Cyrene

- Tier 1. Mob levels seen: T1 1-20, T2 21-37, T3 41-44.
- Stronghold: Plains Of Cyrene Stronghold (tier 1); holder rewards: +10% Key Find; +10% HP Recovery. Its tablet: Unrivaled Power.
- Outposts (tier, team size, tablet): Cyrene Fields (T1, 3v3, Goblin's Hoard); Cyrene Plains (T1, 4v4, The Scourge); The Traveler's Path (T1, 2v2, Height of Mediocrity); Bandit's Forest (T2, 1v1, Capital Sin); The Crimson Monastery (T2, 3v3, The Scourge).
- Named elites: Mitsuki, The Dominator; Old Wheat Farmer; Raelynn, The Crimson Sorceress; Mad Bandit Pyromancer; Mayel, The Cruel; Mistress Sibyl; Rihker, The Lady of Blood; Old Carrot Farmer; Merida, The Huntress.
- Sub-regions: Bandit's Forest Caverns, Blood Soaked Farm, Cyrennica Arena, Cyrennica Docks, Cyrennica Gardens, Cyrennica Square, Cyrennica Throne, Harrison's Field Well, Bandit Trove, Cyrene Fields, Harrison's Field, Stonehenge, Stronghold of Cyrene, The Fallen Tavern, The Secluded Farmlands, The Traveler's Path, West Dark Thicket, Alpine Valley, Bandit's Forest, Conjurer's Chapel, Cyrennica, Mountain Falls, The Crimson Monastery.

### Weferi

- Tier 1. Mob levels seen: T1 1-2.
- Stronghold: not recorded.
- Sub-regions: Weferi Docks, Weferi Stonehenge.

### Dark Oak Forest

- Tier 2. Mob levels seen: T1 15-20, T2 21-40, T3 41-50.
- Stronghold: not recorded.
- Outposts (tier, team size, tablet): Heart of the Forest (T2, 3v3, The Veil); Helmchen (T2, 4v4, The Unshaped); Widow's Cove (T2, 3v3, Goblin's Hoard); Young Forest (T2, 2v2, Spoils of War); Great Chasm Outlook (T3, 1v1, Spoils of War); Varenglade Ravine (T3, 2v2, The Scourge).
- Named elites: The Warden; Burick's High Priest; Burick, The Fanatic; The Nest Queen; Captain Redbeard; Cop'Jak; Taylor, The Helmchen Lord.
- Sub-regions: Bandit Fortress, Cop'Jak's Tree, Dark Oak Tavern, Forest Ruins, Heart of the Forest, Helmchen, Redbeard's Cove, Spider Infested Woods, Young Forest, Elderwood, Great Chasm Outlook, Varenglade Ravine.

### Dreadwood Swamp

- Tier 2. Mob levels seen: T1 4-20, T2 21-40, T3 41-60, T4 71-80.
- Stronghold: Dreadwood Swamp Stronghold (tier 2); holder rewards: +12% Vs. Monsters; +30% Portal Shards. Its tablet: Unrivaled Power.
- Outposts (tier, team size, tablet): Vinerot Woods (T1, 4v4, Ancestral Protector); Dreadwood Bluffs (T2, 2v2, Abandoned Wealth); Witchwood Marshes (T2, 2v2, Height of Mediocrity); Naga Temples (T3, 4v4, The Reaver); Blayshan's Tree (T4, 5v5, The Unshaped).
- Named elites: Adra, The Shrine Guardian; Siora, The Shaman; Blayshan, The Naga.
- Sub-regions: Gloomy Hollows Well, Vinerot Woods Cave, Vinerot Woods, Dreadwood Bluffs, Dreadwood Thicket, Highland Pass, Stronghold of Dreadwood, Witchwood Marshes, Gloomy Hollows, Naga Temples, Blayshan's Tree.

### Al Sahra

- Tier 3. Mob levels seen: T2 21-39, T3 41-60, T4 61-80, T5 81-88.
- Stronghold: Al Sahra Stronghold (tier 3); holder rewards: +10% Item Find; +25% Equipment Durability. Its tablet: Unrivaled Power.
- Outposts (tier, team size, tablet): Tripoli Outskirts (T2, 3v3, Ancestral Protector); Tripoli Ruins (T3, 3v3, The Veil); Windswept Fields (T3, 3v3, The Paladin); Fezzan (T4, 2v2, Height of Mediocrity); Ibnir Ruins (T4, 3v3, The Scourge); Sebrata (T4, 2v2, Goblin's Hoard); The Overgrown Caverns (T5, 3v3, The Archer).
- Named elites: Ragnar, The Commander; Yakhel, The Ravager; Shog, The Overseer; Rim'Dol, The Blight Augur.
- Sub-regions: Tripoli, Al Sahra Mining Camp, Tripoli Outskirts, Mure, Savannah Oasis, Sebrata, Stronghold of Al Sahra, Tripoli Ruins, Windswept Fields, Excavation Site, Fezzan, Ibnir Ruins, Sebrata Catacombs, Dark Caverns, The Overgrown Caverns.

### Arid Expanse

- Tier 4. Mob levels seen: T3 41-60, T4 61-80, T5 86-101.
- Stronghold: Arid Expanse Stronghold (tier 4); holder rewards: +15% Passive Movement Speed; +20% Mount Movement Speed; -33% Mount Summoning Time. Its tablet: Unrivaled Power.
- Outposts (tier, team size, tablet): Arid Wasteland (T3, 2v2, Capital Sin); Roughblood Reaches (T3, 3v3, The Rogue); Bone's Maw (T4, 3v3, The Scourge); Great Plateau (T4, 3v3, The Warrior); Zephyr's Tower (T4, 3v3, Empowerment); Fort Ironcrown (T5, 3v3, Fortis Murus).
- Named elites: Drak'Thul, The Scourge; Zion, The Skeleton King; Zephyr, The Grand Wizard; Krell, The General.
- Sub-regions: Arid Battlegrounds, Arid Wasteland, Deserted Plains, Overgrown Ruins, Roughblood, Settler's Interlude Ruins, Zion's Tomb, Bone's Maw, Great Plateau, Stronghold of Arid Expanse, Windblown Waste, Zephyr's Tower, Fort Ironcrown.

### Frozen North

- Tier 4. Mob levels seen: T3 41-60, T4 61-80, T5 81-100.
- Stronghold: Frozen North Stronghold (tier 4); holder rewards: +15% Gem Find; -15% Repair Costs; -33% Durability Loss (On Death). Its tablet: Unrivaled Power.
- Outposts (tier, team size, tablet): Bandit Tundra (T3, 2v2, The Warrior); Kona Lake Vantage (T3, 3v3, Height of Mediocrity); Redeye's Hideout (T3, 3v3, The Archer); Glacial Spires (T4, 2v2, Goblin's Hoard); Infernal Caverns (T4, 2v2, The Veil); Shattered Chasm (T4, 2v2, Fortis Murus); The Iron Isles (T4, 2v2, Fortis Murus); Avalon Peaks (T5, 4v4, Goblin's Hoard); Crestguard Keep (T5, 1v1, Ancestral Protector); Frozen Abyss (T5, 3v3, Abandoned Wealth).
- Named elites: The Dark One; Redeye, The Exiled Bandit; Larith, The Guardian; Abyssal Fire Lord; Abyssal Ice Lord; Daeyner, The Infernal Lord; Pyro, The Crazed Bandit; The Forgotten Librarian; Priscilla, The Ice Queen.
- Sub-regions: Crestguard Keep Caverns, Frostspire Peak, Primordial Glacier, Bandit Tundra, Crestwatch, Kona Lake Vantage, Redeye's Hideout, Glacial Spires, Infernal Caverns, Shattered Chasm, Stronghold of Frozen North, The Glass Forest, The Iron Isles, Avalon Peaks, Crestguard Keep, Frozen Abyss, Shimmering Grotto, Sleetstone Temple, The Forgotten Library.

### Primeval Forest

- Tier 4. Mob levels seen: T4 61-80, T5 81-90.
- Stronghold: not recorded.
- Outposts (tier, team size, tablet): Fae Ruins (T4, 2v2, Ancestral Protector); Smuggler's Docks (T4, 2v2, Height of Mediocrity); The Wildwood (T4, 2v2, The Archer); Toadstool Vale (T4, 3v3, The Reaver); Stone Forest (T5, 3v3, The Rogue).
- Named elites: Sylasia, The Mender; Valkir, The Storm Caller.
- Sub-regions: Andleheim Pier, Fae Ruins, Nymph Waters, Siren Headwaters, Smuggler's Docks, The Wildwood, Toadstool Vale, Spire of Storms, Stone Forest.

### Avalon

- Tier 5. Mob levels seen: T4 70-80, T5 81-105.
- Stronghold: Lost City Of Avalon Stronghold (tier 5); holder rewards: +8% Vs. Players; +5% Enchant Success Rate. Its tablet: Unrivaled Power.
- Outposts (tier, team size, tablet): Avalon City (T4, 1v1, Capital Sin); Avalon Lake (T4, 2v2, The Unshaped); Dwarven Mines (T4, 3v3, The Paladin); Imp Quarters (T4, 3v3, The Rogue); Avalon Crossroads (T5, 3v3, The Scourge); Eternal Caverns (T5, 3v3, Empowerment); Great Forge of Avalon (T5, 4v4, The Unshaped); Nymph Caverns (T5, 4v4, The Reaver); Residential District (T5, 3v3, Height of Mediocrity); The Barracks (T5, 3v3, Spoils of War).
- Named elites: Duranor, The Enslaver; Impa, The Impaler; Kilatan, The Daemon Lord; Ben, The Undead Chef; Arethusa, The Empress.
- Sub-regions: Avalon City (Safe Zone), Avalon Lake, Dwarven Mines, Imp Quarters, Avalon City, Avalon Crossroads, Eternal Caverns, Great Forge of Avalon, Nymph Caverns, Residential District, Stronghold of Avalon, The Barracks.

### Dead Peaks

- Tier 5. Mob levels seen: T3 41-60, T4 61-80, T5 81-105.
- Stronghold: not recorded.
- Outposts (tier, team size, tablet): Dead Peaks Encampment (T3, 2v2, Fortis Murus); Deadwater Clearing (T3, 1v1, Abandoned Wealth); Merchant's Pass (T4, 3v3, Capital Sin); Steelpeak Mines (T4, 2v2, The Paladin); Dead Peaks Quarry (T5, 4v4, The Warrior); Ember Pass (T5, 2v2, Capital Sin); Maltai (T5, 5v5, The Unshaped).
- Named elites: Collector of Treasure; Xul'Grath, The Champion; The Blood Butcher.
- Sub-regions: Maltai Sewers, Dead Peaks Encampment, Dead Peaks Mountain Camp, Deadwater Clearing, Steelpeak Crevasse, Twin Arches, Frozen Atoll, Hallowburg Gate, Merchant's Pass, Miner's Pass, Steelpeak Mines, The Last Watch, Dead Peaks Quarry, Ember Pass, Maltai Library, Maltai Outskirts, Maltai Throne.

### Jagged Rocks

- Tier 5. Mob levels seen: T2 31-40, T3 41-60, T4 61-80, T5 81-105.
- Stronghold: Jagged Rocks Stronghold (tier 5); holder rewards: +20% Profession Experience; +1% Treasure Find (Mining); +5% Gem Find (Mining); +1% Treasure Find (Fishing); +5% Junk Find (Fishing). Its tablet: Unrivaled Power.
- Outposts (tier, team size, tablet): Cragstone Ridge (T2, 2v2, Fortis Murus); Cragstone Pass (T3, 2v2, Height of Mediocrity); Goblindor (T3, 3v3, Ancestral Protector); Skullneck Caverns (T3, 4v4, Goblin's Hoard); Tomb of Champions (T3, 5v5, The Unshaped); Trollingor (T3, 3v3, The Unshaped); Chief's Glory Encampment (T4, 2v2, Spoils of War); Crown Fissure (T4, 4v4, The Unshaped); Stonecarved Coast (T4, 3v3, Abandoned Wealth); Chief's Glory (T5, 1v1, The Paladin); Crystal Peak Tower (T5, 2v2, The Veil).
- Named elites: The King of Greed; Azemar, The Great Knight; Mother of Doom; Harbinger of Chaos; Harbinger of Carnage; The Void Watcher; Atzeil, The Crystal King; Skarr, The Chieftain.
- Sub-regions: Crystal Gorge, Desolate Plains Cave, Cragstone Ridge, Cragstone Pass, Ferrous Gorge, Goblindor, Skullneck Caverns, Skullneck Encampment, Tomb of Champions, Trollingor, Chief's Glory Encampment, Crown Fissure, Stonecarved Coast, Chief's Glory, Crystal Cave, Crystal Peak Tower, Crystal Void, Desolate Plains, Stronghold of Jagged Rocks, Trollsbane Tavern.

### 2.3 Caves and sub-areas with their own maps

DR has cave and interior areas that count as places of their own: Skullneck Caverns and Crown Fissure, Tomb of
Champions, Dark Oak Forest caves, Ibnir Ruins, The Overgrown Caverns, Shimmering Grotto (Priscilla's lair), Sebrata
Catacombs, Zion's Tomb, Crystal Cave, Infernal Caverns, Bandit's Forest Caverns and Desolate Plains Cave.

### 2.4 Named elites

A named elite is a unique boss-like mob with a fixed home and its own item drops (54 are bundled with their items,
levels and mythic item stats in `wiki/wiki.json`; the list below is by tier).

- **T1:** Adra, The Shrine Guardian; Mad Bandit Pyromancer; Mayel, The Cruel; Mitsuki, The Dominator; Old Carrot
  Farmer; Old Wheat Farmer.
- **T2:** Captain Redbeard; Cop'Jak; Merida, The Huntress; Mistress Sibyl; Raelynn, The Crimson Sorceress; Rihker, The
  Lady of Blood; Shog, The Overseer; Taylor, The Helmchen Lord; The Nest Queen.
- **T3:** Azemar, The Great Knight; Burick's High Priest; Burick, The Fanatic; Pyro, The Crazed Bandit; Ragnar, The
  Commander; Redeye, The Exiled Bandit; Siora, The Shaman; The King of Greed; The Warden; Yakhel, The Ravager; Zion, The
  Skeleton King.
- **T4:** Abyssal Fire Lord; Abyssal Ice Lord; Blayshan, The Naga; Collector of Treasure; Daeyner, The Infernal Lord;
  Drak'Thul, The Scourge; Duranor, The Enslaver; Impa, The Impaler; Larith, The Guardian; Mother of Doom; Rim'Dol, The
  Blight Augur; Sylasia, The Mender; Zephyr, The Grand Wizard.
- **T5:** Arethusa, The Empress; Atzeil, The Crystal King; Ben, The Undead Chef; Harbinger of Carnage; Harbinger of
  Chaos; Kilatan, The Daemon Lord; Krell, The General; Priscilla, The Ice Queen; Skarr, The Chieftain; The Blood
  Butcher; The Dark One; The Forgotten Librarian; The Void Watcher; Valkir, The Storm Caller; Xul'Grath, The Champion.

Their drops are mythic items (section 4.2). Each elite's home region and sub-region are in the region entries above.
Some elites also appear as dungeon bosses (below).

### 2.5 Mobs

DR names a mob as a level, a tier-coloured name and a type noun. The type nouns seen: acolyte, apparition, bandit, beetle,
blaze, broodmother, crewmate, daemon, demon, dog, dweller, enchantress, enderman, fairy, ghast, goblin, golem, guardian,
guard, hound, imp, insect, lizardman, lurker, mage, magmacube, miner, minion, monk, naga, nymph, orc, pirate, priest,
rat, realmbinder, renegade, rodent, shaman, silverfish, skeleton, slime, sorceress, spider, spirit, titan, torturer,
treasurer, troll, witch, wizard, wolf, zombie. 421 distinct mob names are bundled with the levels they spawned at
(`map/spawn_levels.json`; per-spawn positions are not reproduced here).

A kill is announced as "Victim was slain by Killer with Weapon." (a conquest uses "eliminated" for players). A killer
with a guild tag or a rank (`S++`, `STAFF`) is a player; a name of several words with neither is a mob.

### 2.6 NPCs

474 NPCs are bundled (466 on the main map, 8 in Avalon City): 412 plain NPCs, 42 vendors, 14 guild NPCs, a combat
scroll NPC, a mining scroll NPC and a leaderboard NPC, and 3 without a role recorded. Vendor NPCs run the shops
(section 4.7); each NPC has a location and a sub-region in the data, which is not reproduced here.

### 2.7 Dungeons

Five dungeons, one per tier. A dungeon is a separate instance (a new dimension each run) entered from the Dungeoneer
menu, where each costs 30 Dungeon Key Fragments. Each dungeon has a mount listed with it.

| Tier | Dungeon | Menu name | Mount |
|---|---|---|---|
| 1 | The Bandit Trove | Bandit Trove | Trove Ravager |
| 2 | The Conjurer's Chapel | Conjurers Chapel | Chapel Sniffer |
| 3 | Varenglade | Varenglade | Slimey Joe |
| 4 | The Infernal Abyss | Infernal Abyss | Abyss Strider |
| 5 | Towers of the Crystalline Void | Crystal Void | Void Phantom |

DR's chat spells the names "Bandit Trove", "Conjurers Chapel" (no apostrophe), "Varenglade", "Infernal Abyss" and
"Towers of the Crystalline Void".

**The Bandit Trove (T1).** Defeat the Mad Bandit Pyromancer; it drops Magical Dust, which is used on a hopper to open
the gate. Pull one of the four levers around the heel of the mainmast to spawn the final boss, who spawns minions as it
loses health.

**The Conjurer's Chapel (T2).** Press six buttons to reach the next chapel's gates. Kill all the mobs in the sanctuary
for the Crimson Sigil and the Human Skull and feed each to its hopper (one lock per item). Avoid the falling
chandeliers; after the last one falls, stairs appear. Kill the two elites that guard the boss room to open the gates.
Lady Rihker (Rihker, The Lady of Blood) has three phases: she spawns mobs as you fight her until 60% health; then
circling flames and four blazes to kill; then more spawned mobs until she dies. Mistress Sibyl is also a boss here.

**Varenglade (T3).** Kill the warden for four Mystical Keys and place one in each of four hoppers (the gate locks) to
blast the walls. Three riddles side by side have fixed answers: Ice, 6 and 4. The Priest heals every mob for 10% of its
maximum health while alive, and once more for 30% when he dies. Burick fights in five phases: normal until 50%; ghost
form with minions (cannot be hit until they die); a heal to full at 10% and a switch at 50%; a second ghost phase; and
below 10% he deals 2x damage and has 80% armor until he dies.

**The Infernal Abyss (T4).** Kill the Annihilator for Doorkey 1 and the Devastator for Doorkey 2, one per door. The
Abyssal Ice Lord drops the Heart of Ice and the Abyssal Fire Lord the Heart of Fire; both go into hoppers to start the
last fight. Against Dayner (Daeyner, The Infernal Lord) you first face minions and Abyssal Lord Guards (one guard per
party member, never fewer than 2); then Dayner jumps off his ghast, leaves lava where he walks and spawns slimes, and
below 10% health he enrages for 50% more damage.

**Towers of the Crystalline Void (T5).** Puzzles: a wool teleport puzzle, elytra courses (failing one resets you), a
shulker-push puzzle, a pillar-sequence puzzle, a pattern-match puzzle, a lever puzzle, a redstone puzzle and an end
crystal puzzle; three of them give a Key of Apathy. Bosses:

- **Harbinger of Chaos:** Soul Reap (spawns Glacial Skeletons that explode and heal him if not killed in time); Draining
  Cleave (all around him, only one pie-shaped slice is safe); glowing portals that spawn minions until shot down.
- **Harbinger of Carnage:** minion portals; Cyclone (rotating axes lock onto a player who must stand still); Cyclone
  Throw; Berserk (charges one player repeatedly for double damage); Leap Slam when hit from far away.
- **The Void Watcher:** fought with ranged weapons. Void Rats cover the floor in purple blocks (Blindness and Wither);
  Void Gaze every 5 seconds leaves one safe square of four; at 75%, 50% and 25% health he heals until the four end
  crystal buttons are pressed.
- **Atzeil, The Crystal King:** all the above plus reflections of himself at 50% health and Imprison every 60 seconds
  (a player is encased in crystal and must be freed or their HP is siphoned).

Fixed boss fight spots are bundled for Rihker, Sibyl (Conjurer's Chapel) and Atzeil (Towers). The Void Rat is not a
counted mob in the Towers.

#### Dungeon modifiers

A dungeon key can hold modifiers that make the run harder and raise loot. Each stack adds a loot multiplier; each
modifier has a maximum stack count. The price of a modifier is 1 Dungeon Key Fragment. Mob names in the effects are DR's.

**Common modifiers (any dungeon):**

| Modifier | Rarity | Loot | Max stacks | Effect |
|---|---|---|---|---|
| Minion Armor Increase | Common | +0.05x | 5 | Minions' armor is increased by 20. |
| Minion Speed Increase | Common | +0.03x | 5 | Minions' movement speed is increased by 3%. |
| Minion Silence Chance | Common | +0.04x | 3 | Minions have a 10% chance to inflict silence. |
| Minion Slow Chance | Common | +0.04x | 3 | Minions have a 10% additional chance to inflict slow. |
| Miniboss Armor Increase | Common | +0.03x | 5 | Each miniboss' armor is increased by 20. |
| Miniboss Speed Increase | Common | +0.03x | 5 | Each miniboss' movement speed is increased by 3%. |
| Monster Shatter Chance | Common | +0.04x | 4 | Monsters have a 25% additional chance to shatter. |
| Monster Critical Hit Chance | Common | +0.04x | 4 | Monsters have a 25% additional chance to critically hit. |
| Otherworldly Infuence | Uncommon | +0.03x | 5 | Minions have a 5% chance to summon an entity from another realm upon death. |
| Monster Whirlwind On Death | Uncommon | +0.04x | 4 | Monsters have a 25% chance to whirlwind upon death, dealing a tenth of your maximum health as damage. |
| Clouded Mind | Uncommon | +0.04x | 5 | Players' mana regeneration is reduced by 10%. |
| Weakened Heart | Uncommon | +0.04x | 5 | Players' health regeneration is reduced by 10%. |
| Expired Brew | Uncommon | +0.04x | 5 | Potions are 20% weaker. |
| Miniboss Bodyguards | Rare | +0.06x | 1 | Each miniboss will be accompanied by 4 additional bodyguards. |
| Final Boss Armor Increase | Rare | +0.04x | 5 | The Final Boss' armor is increased by 20. |
| Final Boss Speed Increase | Rare | +0.03x | 5 | The Final Boss' movement speed is increased by 2%. |
| Monster Rarity | Rare | +0.15x | 2 | Monsters wear equipment 1 rarity higher. (Full rare by default) |
| Phalanx | Rare | +0.1x | 1 | Minions take no knockback. |
| Glass Cannon | Rare | +0.08x | 5 | Players' maximum health is 10% lower. |
| Final Boss Bodyguards | Epic | +0.08x | 1 | The Final Boss will be accompanied by 4 additional bodyguards. |
| Twinned | Epic | +0.08x | 1 | The Final Boss is accompanied by a weaker twin. |
| One For All | Epic | +0.15x | 1 | When one player dies, everyone dies. |
| Rejuvenation | Epic | +0.06x | 5 | Monsters heal 1% of their maximum health per second while not in combat. |

**Tier 5 only (Towers of the Crystalline Void):**

| Modifier | Rarity | Loot | Max stacks | Effect |
|---|---|---|---|---|
| Flight Master | Epic | +0.15x | 1 | Failing an elytra course results in death. |
| Frozen Army | Legendary | +0.05x | 1 | The Harbinger of Chaos' Soul Reap spawns twice the number of Glacial Skeletons. |
| Empowered Cleave | Legendary | +0.05x | 1 | The Harbinger of Chaos' Draining Cleave deals double damage. |
| Overwhelm | Legendary | +0.05x | 1 | The Harbinger of Carnage's Cyclone has twice the number of axes, and Cyclone Throw deals 30% more damage. |
| Rage | Legendary | +0.05x | 1 | The Harbinger of Carnage's Berserk lasts twice as long. |
| Impact | Legendary | +0.05x | 1 | The Harbinger of Carnage's Leap Slam radius is increased by 1 block. |
| Voidspawn | Legendary | +0.08x | 1 | The Void Watcher spawns twice as many Void Rats. |
| Rapid Gaze | Legendary | +0.05x | 1 | The Void Watcher's Void Gaze activates 50% faster (5s -> 3.3s). |
| Typhoon | Legendary | +0.05x | 1 | The Crystal King's Cyclone has an extra ring. |
| Linger | Legendary | +0.05x | 1 | The Crystal King's Leap Slam leaves scorched ground for three times as long. |
| Glacial Expansion | Legendary | +0.05x | 1 | The Crystal King's Soul Reap explosions trigger 10 seconds faster and have double the area of effect. |
| Enhanced Cleave | Legendary | +0.05x | 1 | The Crystal King's Draining Cleave has a 50% increased area of effect. |
| Split | Legendary | +0.08x | 1 | The Crystal King spawns four additional reflections at 50% HP. |
| Imprisonment | Legendary | +0.06x | 1 | The Crystal King's Imprison triggers 50% more often (60s -> 40s). |
| Reinforcement | Legendary | +0.06x | 1 | The Crystal King's Imprison beacons have triple the health. |

### 2.8 World events

- **Hot Zone.** A timed event on one region ("Hot Zone: Frozen North 23m" in the tab-list header; seconds near the end).
  While it runs, mobs of that region that spawn as elites are ordinary mobs made elite by the event.
- **Conquest.** A daily guild fight at a named place, in its own instance. DR announces "The Frostspire Peak Conquest
  near Crestwatch is active for 5 more minutes.", "... is beginning in 15 minutes.", "... has begun near Crestwatch." and
  "... has ended.", prints a leaderboard ("1. Name: 13910 Points") and answers the conquest command with "Next
  Conquest: 5h 39m 4s" or "There are currently no active conquests on this shard." Kills there read "eliminated".
- **Rifts.** Rift stones open rift instances. A rift boss is a "Rift Titan" whose adjective is its rarity: Monstrous
  (uncommon, green), Colossal (rare, aqua), Menacing (epic, purple) and Malevolent (legendary, gold). Infernal gateways
  also spawn their own mobs.
- **Vaults.** Loot chests (vault blocks) come in three types by the particle over them: food (happy villager), normal
  (end rod) and elite (dragon breath). The line "The key unlocks a nearby vault" is coloured green for food, white for
  normal and purple for elite. A vault opens when its block state turns to `unlocking`; it stays in the world.
- **Treasure objectives.** 24 objectives are bundled in four categories (Combat, Fishing, Mining, Other),
  each with a min and max count, for example "Kill N elite monsters" (6-10), "Destroy N beacons" (8-12).

## 3. Classes, skills and abilities

Four classes, each with a skill tree of 25 or 26 nodes: one class ability, four ability modifiers and 20 or 21
passives (Paladin has 20 passives, the others 21). Each class has a signature weapon: Rogue sword, Warrior axe, Reaver
scythe, Paladin mace, with a "Mastery" passive for it.

### 3.1 Class abilities

| Class | Ability | Cooldown | Runs for | What DR's tooltip says |
|---|---|---|---|---|
| Rogue | The Fast | 45 s | 8 s | Shed Slowness and Chill, and gain Speed and Haste for 8 seconds. Reset start-of-combat bonuses. |
| Reaver | Death's Grasp | 50 s | 5 s, then an explosion | For 5 seconds, all damage you deal is Marked. At the end of Death's Grasp, it explodes for 40% of the Marked damage, split evenly between enemies within 8 blocks. |
| Warrior | Berserk | 55 s | 10 s | Gain Strength and Resistance for 10 seconds, powering your Berserk skills. |
| Paladin | Divine Protection | 60 s | 10 s | Gain a guard worth 15% of your maximum health for 10 seconds, which takes damage before your health. The hit that breaks it doesn't reach your health. |

"Reset start-of-combat bonuses" means The Fast restarts Analysis, Adroitness, Ambush and First Strike. DR prints
"<Name> has worn off." for The Fast, Berserk and Divine Protection but not for Death's Grasp. Death's Grasp's explosion
(the lines marked with the glyph used for area hits) lands about 5.1 to 5.3 seconds after the activation line.
DR's cooldown line spells it "Deaths Grasp". Run lengths come from recorded casts (The Fast 8 s, Divine Protection 10 s,
Berserk 10 s); the tooltip gives the same numbers.

**Ability modifiers** (one point each, they apply while the ability runs):

- **The Fast:** Combo Strike (5% DPS per consecutive hit on the same target, up to 40%); Executioner (15% Execute
  chance); Invigorating Presence (Strength for you and allies within 10 blocks); The Furious (3 Piercing per weapon
  tier).
- **Death's Grasp:** Binding (Slowness and Glowing aura on enemies within 8 blocks, and on those the explosion hits, for
  5 seconds); Blood Siphon (half the explosion's damage restored to you); Bloodied Frenzy (0.75% more effect per percent
  of missing health); Empowered Cleave (cleave bonus damage 50% to 100%, cleave slow chance 30% to 100%).
- **Berserk:** Bloodthirsty (12% Life Steal for 10 seconds after it ends); Deadly Blows (12% Critical Strike chance);
  Iron Core (immune to Slowness, Chill and knockback); Ragnarok (15% Block and 15% Energy Recovery).
- **Divine Protection:** Consecration (Pure damage +25%); Rejuvenation (heal you and allies 2% of max health per
  second); The Phalanx (Resistance for you and allies within 15 blocks); Undying Will (immune to slowness; if the guard
  breaks, knock back and damage enemies in an 8 block radius for 30% of the guard's starting amount).

### 3.2 Passives

Each passive has a maximum number of points (shown as "max"). Ranges are not recorded in the tree data; the tooltip
gives the effect in words.

**Rogue.** Adrenaline (10): flat Energy Regen for 8 s after a kill. Adroitness (5): extra Execute chance in the first 4 s
of combat. Ambush (5): extra DPS in the first 4 s. Analysis (5): Accuracy in the first 4 s. Band of Thieves (5): damage
and resistance against players. Feather Falling (5): less fall damage. First Strike (5): extra crit chance in the first 4
s. Grave Robber (5): flat item find. Greedy (5): chance to loot gems from kills. It's Just My Nature (5): longer
start-of-combat skills. Leeching Poison (10): part of Poison damage returns as health, and the same share of elemental
damage becomes Poison. Potency (10): more damage to poisoned enemies. Precision (10): a share of Accuracy also acts as
Piercing. Recuperation (10): more healing out of combat. Scoundrel (5): chance to drop out of combat on a kill (a
quarter as likely for monsters). Shadowmeld (10): shorter combat timer. Swift (5): extra dodge. Sword Mastery (5): extra
Execute chance with a sword. Toxic Steel (5): Poison damage times 2^weapon tier. Underdog (5): extra thorns when you
have less max health than your attacker. Vicious (10): extra Critical Power on top of what DEX gives.

**Reaver.** Arcane Literacy (5): shorter teleport channel. Arcane Obscurity (10): Reflect and Thorns below 50% health.
Blood Rites (10): a kill restores part of missing health. Blood Transfusion (5): HP Recovery below 50% health. Cull The
Weak (5): more damage to slowed targets. Death Rites (10): a kill can cut Death's Grasp's cooldown by 2 s. Deathly Chill
(5): Ice damage times 2^weapon tier. Desecration (5): ailments build up faster. Draining (5): recover energy from damage
dealt to you. Leech (10): lifesteal for 5 s after a kill. Mirrored Warding (5): chance to reflect. Mortal Transmutation
(5): lifesteal below 50% health. Necrotic Invigoration (5): Energy Regen below 50% health. Numb (5): ignore part of
enemy thorns and reflect. Phylactery (5): less durability loss on PvE death. Putrid Proliferation (10): extra cleave
chance against enemies that are not slowed. Sapping (5): part of lifesteal added as damage. Scythe Mastery (5): extra
cleave chance with a scythe. Slicing Blows (5): chance to execute slowed enemies. Soul Harvest (10): a kill gives
Strength. Undying (10): Resistance below 25% health.

**Warrior.** Axe Mastery (5): extra shatter chance with an axe. Blood Drinker (10): once a second on hit, recover part
of current health. Champion (5): armor grows each second in combat. Devour (5): chance to refill 5% of health and hunger
on a kill. Fiery Fury (5): Fire damage times 2^weapon tier. Frenzy (10): crit chance against targets under 20% health.
Gladiator (5): healing grows each second in combat. Immovable Object (5): chance to push back enemies on a block.
Juggernaut (10): armor grows each second in combat. Madman (5): a missed swing costs less energy. Overwhelming Odds (5):
cooldown recovery per nearby enemy (max 5). Rage (5): chance of 7.5 energy when hit. Relentless Pursuit (10): chance of
Speed for 5 s when hit. Shake It Off (5): attacks can free you from a harmful effect. Shattering Steel (10): shatter
chance when your armor is higher than the target's. Shield Wall (10): flat block. Sustainability (5): chance to save
weapon durability. Tough Skin (5): part of Elemental Resistance as armor (max 15). Unstoppable Force (5): crits can
ignore dodge ("blodge"). Vampyric (5): scales life steal. Weathered Warrior (10): flat elemental resistance.

**Paladin.** Attunement (5): flat elemental resistance. Bastion (5): block chance against attackers with less max
health. Cleansing Aura (5): part of Pure damage heals you and allies within 15 blocks. Crushing Blows (10): chance of a
crushing blow. Defender (10): flat armor for 4 s after a block. Devotion Aura (5): extra block for you and allies within
25 blocks. Exorcism (5): more damage to monsters. Faith (10): more max health. Guardian Angel (5): armor for allies
within 15 blocks below 50% health. Holy Blessing (10): healing you receive can be doubled. Holy Strikes (5): Pure damage
times 2^weapon tier. Holy Wrath (10): more Pure damage. Mace Mastery (5): extra crush chance with a mace. Purity (5):
part of elemental damage becomes Pure. Quick Recovery (5): flat HP Recovery. Sanctified (10): a stronger Divine
Protection guard. Sanctity (5): shorter Divine Protection cooldown. Smite (5): more damage to players. Strength in
Numbers (5): max health per ally within 15 blocks (up to 4). Zeal Aura (5): allies within 15 blocks gain energy.

### 3.3 Ability artifacts

Beside the class ability, a weapon-artifact item casts one of 13 abilities, each with a mana cost, a cooldown, a range,
a damage multiplier and a target limit. The first artifact on the hotbar is the one cast.

| Artifact | Mana | Cooldown | Range | Damage | Targets |
|---|---|---|---|---|---|
| Smite | 45 | 5 s | 15 | 450% | 1 |
| Arcane Beam | 30 | 3 s | 12 | 250% | 3 |
| Chained Shot | 40 | 5 s | 15 | 350% | 4 |
| Fan Of Knives | 40 | 4 s | 5 | 125% | 9 |
| Flame Blast | 40 | 4 s | 10 | 250% | 3 |
| Shriek | 40 | 4 s | 5 | 225% | 3 |
| Shoulder Bash | 40 | 5 s | 4 | 300% | 3 |
| Cannonball | 40 | 4 s | 20 | 250% | 3 |
| Glacial Whirlwind | 45 | 5 s | 10 | 250% | 3 |
| Zephyr Slash | 40 | 4 s | 10 | 450% | 1 |
| Explosive Shot | 40 | 4 s | 12 | 250% | 1 |
| Flame Wave | 40 | 10 s | 10 | 200% | 5 |
| Homing Fireballs | 40 | 20 s | 10 | 100% | 5 |

## 4. Items

### 4.1 Kinds and tiers

- **Weapons:** sword, axe, scythe (a hoe), polearm (a shovel or mace; DR calls them glaives or polearms), crossbow (the
  bow is gone). Armor: helmet, chestplate, leggings, boots, by material per tier (copper T1, chainmail T2, iron T3,
  diamond T4, gold T5). Also off-hands (shield), weapon artifacts, trinkets and tools (pickaxe, fishing rod, fishing
  spear).
- **Other types:** orbs, gems, gem notes, gem pouches, ore, fish, tablets, enchant scrolls, potions, Dungeon Key
  Fragments, rift fragments, clue scrolls and scrap.
- **Tier from level:** T1 1-20, T2 21-40, T3 41-60, T4 61-80, T5 81-105.

### 4.2 Rarities

Common (grey), Uncommon (green), Rare (aqua), Epic (purple) and Legendary (yellow) are the gear rarities, shown as one
to five bars. Mythic (gold) and Red Mythic (dark red) are above them and full bars. A Mythic's base stats sit between
the normal rarities: a named elite's DMG or HP bracket equals Rare, midway between Rare and Epic, or Epic. An Orb of
Transcendence makes a mythic red: every base stat moves exactly one rarity up and keeps its place in the bracket.
Transmuted gear counts as its rarity (a Transmuted Rare has the Rare ranges). An altar raises Common to Uncommon, Uncommon to
Rare and Rare to Epic (each item in it adds 25%, four make 100%); Epic, Legendary and the mythics have no altar step.

### 4.3 Stat lines

DR's advanced tooltip (F3+H) prints every stat with the range this kind, tier, rarity and level can roll:
`HP: +4811 (4640-4913)`, `ARMOR: +17 - 19 (16-17, 18-19)`, `ITEM FIND: +5% +2% (3-5)`. A second number after a value is an
augment's bonus.

The stat keys (`dr:` custom data) and their tooltip labels: strength STR, dexterity DEX, intellect INT, vitality VIT,
dodge DODGE, block BLOCK, reflection REFLECT, thorns THORNS, healing HEALING, gem find GEM FIND, item find ITEM FIND, key
find KEY FIND, movement speed MOVEMENT SPEED, elemental resistance ELEMENTAL RESISTANCE, energy drain ENERGY DRAIN,
cooldown recovery COOLDOWN RECOVERY, mana recovery MANA RECOVERY, hp recovery HP RECOVERY, absorption ABSORPTION,
accuracy ACCURACY, execute EXECUTE, vs monsters / players / elites (vs. MONSTERS, vs. PLAYERS, vs. ELITES), damage types
VOID, FIRE, ICE, POISON, LIGHTNING and PURE DMG, life steal LIFE STEAL, critical hit CRITICAL HIT, piercing PIERCING,
shatter SHATTER, crushing CRUSHING, cleave CLEAVE, glowing GLOWING, slow SLOW, blinding BLINDING, multishot MULTISHOT, chain
CHAIN, impale IMPALE, health points HP, energy regen ENERGY REGEN, armor ARMOR, and melee and range damage DMG. Armor and
DMG have a low and a high roll, so two brackets.

Item data in a wipe window (since 2026-12-02): per kind, tier and rarity the min and max of every base stat at a tier's
first and last level, and one bracket per attribute for the whole tier, are in
[data/item-stats.md](data/item-stats.md) and `wiki/item_ranges.json` (nine kinds: sword,
axe, scythe, polearm, crossbow, helmet, chestplate, leggings, boots). Rules found in that data: an item's level does not
change a tier's attributes up to level 100; above it (tier 5, levels 101-105) the minimum rises by 5% of the bracket
width per level and the maximum never changes. An augment's bonus is its level (1-5, Common to Legendary; mythics 6 or
7) times 10% of the roll, rounded half up and at least 1; on mythic items it is 25% of the roll.

Roll distribution (measured 2026-12-26 on stored roll doubles and 835-1,461 shown rolls per line): a line's roll is a
continuous fraction uniform between a floor and 1, and the lore shows it rounded, so the lowest and highest shown values
come up about half as often as the ones between (CRITICAL HIT 7-10: 16.6 / 56.9 / 26.5 % against 33 / 33 / 33 %). The
Enchanter's Reforging / Divinity minimum acts as a higher floor: with the 30 % buff no roll is below 0.40 (120 stored
rolls in [0.404, 0.995], estimated floor 0.399 to 0.41 on seven lines; a 0.30 floor is rejected), as if the rolls
"cannot fall on exactly 30 % and go to the next step, 40 %". The 15 % level has no data; the mod assumes 0.25
(`OrbOdds.effectiveFloor`). Items above level 100 have fractional true bounds (ACCURACY "12-16" fits 11.5-16), which the mod
does not model (it uses the printed range, rounded).

A weapon's class bonuses: Rogue sword, Warrior axe, Reaver scythe, Paladin mace (section 3).

### 4.4 Orbs and scrolls

| Item | What DR says it does |
|---|---|
| Orb of Alteration | On same-tier equipment, randomizes all bonus modifiers (1 to 3-5, by rarity). |
| Orb of Wisdom | Raises an item's level by 1. |
| Orb of Augmentation | Adds a random modifier. |
| Orb of Nullification | Removes a random modifier. |
| Orb of Duplication | Makes an identical copy; a duplicate cannot be duplicated again. |
| Orb of Transcendence | On mythic equipment, raises each base stat one rarity; the level does not change; once per mythic. |
| Orb of Chaos | Destroys or improves an item in a special way; chaotic items cannot take orbs. The item shows a "Chaotic" lore line and bit 16 of `dr:item_flags`. |
| Orb of Divinity | Rerolls the values of all bonus stats (not their types). |
| Orb of Reforging | Rerolls the values of all permanent stats (not their types). |
| Scroll: Enchant Weapon | +5% DMG; may DESTROY the item after +3. |
| Scroll: Enchant Armor | +5% HP, +5% ENERGY REGEN; may DESTROY the item after +3. |
| Scroll: Protect Equipment | Protects the next enchantment from destruction. |

The shop lists an Orb of Flight as well. Affixes (alterations) convert one stat into another: Warrior's Proficient Alteration
converts a DEX, VIT or INT modifier into STR and Rogue's converts a STR, VIT or INT one into DEX (the Reaver and Paladin
ones follow the same pattern; their stats are not recorded here), then Prismatic, Polaric, Unwavering and
Alluring Alteration, and Greater Nullification.

### 4.5 Gems, currency and professions

Gems are the currency (G); a gem note holds an amount, a gem pouch carries gems. Ore comes in two kinds by tier:
metals Copper (T1), Tin (T2), Iron (T3), Mithril (T4), Orichalcum (T5), and gemstones Coal (T1), Emerald (T2),
Amethyst (T3), Lapis Lazuli (T4), Hellstar (T5). Fish by tier: Sardine (T1), Herring (T2), Cod (T3), Tuna (T4),
Swordfish (T5); each comes plain (less hunger) or as a buff variant (for example "of Agility": movement speed and
cooldown recovery for 20-30 s; "of Luck": gem find and item find). 33 foods and potions are bundled, from Rations to
Exquisite Elixirs (for example 6000 HP over 5 seconds). Profession experience is printed as "+N EXP (Mining) [x/y]".

### 4.6 Tablets (outpost and stronghold rewards)

| Tablet | Reward | Max stack | Chance |
|---|---|---|---|
| The Scourge | Mythic equipment | 16 | 6.3% |
| Abandoned Wealth | Random-type orb | 3 | 33.3% |
| The Unshaped | Orb of Duplication | 52 | 1.9% |
| Spoils of War | Equipment, random rarity | 3 | 33.3% |
| Ancestral Protector | Weapon, Transmuted Epic | 9 | 11.1% |
| The Reaver / The Paladin / The Rogue / The Warrior / The Archer | Scythe / mace / sword / axe / crossbow, Legendary | 36 | 2.8% |
| Fortis Murus | Legendary armor | 36 | 2.8% |
| Empowerment | Legendary ability artifact | 32 | 3.1% |
| Height of Mediocrity | +4 Uncommon equipment, maximum modifiers | 4 | 25% |
| Goblin's Hoard | +6 Rare equipment, maximum modifiers | 9 | 11.1% |
| Capital Sin | Rare armor with Item, Gem and Key Find | 9 | 11.1% |
| Unrivaled Power | Legendary equipment, maximum Legendary augmented modifiers | 52 | 1.9% |
| The Veil | Realm Beacon | 8 | 12.5% |
| The Turning Key | Dungeon Key | 11 | 9.1% |
| Unbound Fate | A Fated Tablet reward | 1 | 100% |

### 4.7 Shops, relics and trinkets

- **Shop filters** use the six listed rarities (Common to Mythic), ten orbs, the tablet rewards above and the ore and
  fish tiers.
- **Trinkets:** 90 bundled, in five kinds: Ring, Amulet, Glove, Lure and Relic, each in Common to Legendary, with
  effects such as "DURABILITY: +18% (15-20)" or "DOUBLE FIND: +4% (3-4)".
- **Relics** give a perk when a matching event occurs: Relic of Reforging (weapon convert), Refitting (armor convert),
  Empowerment (enchanted drop), the Hunt (named elite progress), the Rift (bonus portal shards), Plundering (loot slime),
  Ascension (rarity upgrade), Realmbinding (realmbinder), Duplication (duplicated drop) and Hoarding (extra tablet).

### 4.8 Drops

DR prints "Mob Name dropped: ITEM" for a drop and "Your Item Find resulted in a drop." for the find stats that triggered
one. The proc sources are Item Find, Gem Find, Key Find and Global Loot Buff; party and alignment bonuses and relic modifier
lines have their own wording. A loot slime, a named elite and a vault are the other sources.

- **Enchant and Orb of Chaos results (observed, 2026-12).** A successful enchant scroll prints no line: the item keeps its dupe id and its `dr:enchant_level` goes up. A failed scroll on a protected item prints "Your enchantment scroll FAILED but since you had scroll protection, your item was saved." and the protection is used up; a failure that destroys the item prints "While dealing with magical enchants, your item VANISHED." as the item leaves the inventory ("Item destroyed." is a different line, also seen when gear is thrown away). An Orb of Chaos on a surviving item keeps its tier and rarity, adds the Chaotic flag and name word, has one of these results, shown on the item (observed on 63 mythic items, 2026-12-26): **Transcend** (mythics only: `dr:mythic` goes 1 to 2, the rolls move to the new ranges, the item level stays), **+3 enchant levels** (`dr:enchant_level` rises by 3, 0 to 3 on every sample; it stops at +9, so a +7 or +8 item goes to +9, owner-stated, and any rise counts as this result), **100% everything** (the item level stays and every rolled line is at the top of its range) and **+5 levels** (the item level rises by 5 and the ranges move up with it, only below level 100; the rolls then usually show at the top of the new ranges, 48 of 48 samples, so a higher level is read as +5 levels even when the rolls look maxed) on mythic items, and **one more line** (one more stat line) on normal items only (not seen yet). A normal item cannot Transcend and a mythic item cannot get one more line (owner-stated). A protection scroll cannot be used on a scroll aimed above +6, so a +7 or +8 attempt is never "saved by protection" (owner-stated; no saved +7/+8 in the owner's 2,000 rows). An item the orb destroys prints "Your item became unstable and VANISHED." (the enchant loss prints the "magical enchants" line above). No chat line was seen for the other results.

## 5. Combat

### 5.1 Hit and heal lines

Chat shows each hit as `<n> DMG -> Target [<hp> HP]` and each hit taken as `-<n> HP (Source) [<hp> HP]`; a glyph (the
four-pointed star or the eight-petal flower) can precede DMG or HP; the flower marks Death's Grasp's explosion, the
star's meaning is not recorded. A heal reads `+<n> HP (Source) [<n>
Overhealth]`, from life steal, regeneration ("Healing"), an ally's ability or a potion. A level gap prints "WARNING: You
are receiving a 10% damage penalty from this monster, due to being 2 levels below it!" and an experience penalty line.
Experience prints as "+N EXP [x/y]". A level-up prints "LEVEL UP" then "New Level: N".

### 5.2 Procs

DR announces a proc with a centred notice and a sound. Yours on a target: Critical hit (`* CRIT *`), Execute, Shatter,
Cleave, Crush, Scorch, Purify, Shock, Void, Poison, Glowing, Chill, Slow and Silence; Accuracy goes through a dodge or
block with a sound only. Theirs on you: Executed, Shattered, Cleaved, Crushed, Scorched, Purified, Chilled, Shocked,
Voided, Poisoned, Slowed, Glowing and Silenced. Your defence: Dodged, Blocked, Reflected, Guarded (`* GUARDED N DMG (N
GUARD) *`) and Guard gained (`* GUARD +N *`); the opponent's defence against you reads `* OPPONENT DODGED (name) *` and so
on. Execute, Shatter, Cleave and Crush are weapon-linked (sword and Rogue, axe and Warrior, scythe and Reaver, mace and
Paladin; section 3.2).

### 5.3 Status effects

DR rides its ailments on hidden vanilla effects and renames two more:

| Vanilla effect | DR name | What it does | Length |
|---|---|---|---|
| bad_omen | Scorched | taking 15% more damage | 159 ticks |
| trial_omen | Shocked | taking more damage | 159 ticks |
| wind_charged | Chilled | less energy | 159 ticks |
| weakness | Purified | dealing 20% less damage | 159 ticks |
| poison | Poisoned | no HP regeneration | 159 ticks |
| glowing | Glowing | visible through walls | 159 ticks |
| slowness | Slowed | moving slower (the cleave's slow) | 59 ticks |
| raid_omen | Void | not recorded | not recorded |
| mining_fatigue | Out of Energy | not recorded | not recorded |

Plain vanilla debuffs that DR leaves unrenamed: wither, blindness, nausea, darkness, unluck, levitation, hunger,
infested, oozing. Every other effect counts as a buff. Fish buff lines read "Fish Buff: ... (20s)".

### 5.4 Ability chat lines and timers

- Activation: `[GUILD] Name has activated The Fast.`
- End: `[GUILD] Name's The Fast has worn off.` (not for Death's Grasp)
- Refused: `The Fast is on cooldown for another 34s.` (also "Deaths Grasp", and an artifact's own line)
- Teleporting: `Teleporting... 3s` while a teleport channels.

Class cooldowns are in section 3.1. Ability artifacts use their own cooldowns (section 3.3). The action bar shows an
ability's remaining time as "[5s]". Start-of-combat passives (Analysis, Adroitness, Ambush, First Strike) act in the first 4
seconds of combat. Leech and Relentless Pursuit last 5 s and Binding 5 s; Adrenaline lasts 8 s.

### 5.5 Other timers and ranges

Conquest and Hot Zone countdowns are in section 2.8. Aura passives have a 15 or 25 block radius; ability modifiers 8, 10
or 15 blocks. Gate and dungeon puzzles have no timers recorded.

## 6. Sources

| Fact area | Source |
|---|---|
| Class abilities, run lengths, chat spellings | `core/skills/ClassAbilities.java` |
| Ailments and effect names | `core/skills/Ailments.java`, `core/skills/Effects.java` |
| Skill tree (abilities, modifiers, passives, cooldowns) | `assets/drtcompanion/skills/trees.json`, `core/skills/SkillCatalog.java` |
| Regions, outposts, strongholds, tablets, elites, trinkets, orbs, foods, ores, fish, artifacts, treasure objectives | `assets/drtcompanion/wiki/wiki.json` |
| Dungeons, bosses, modifiers | `assets/drtcompanion/wiki/dungeons.json`, `core/domain/DungeonTiers.java`, `core/domain/dungeon/` |
| Region level bands, sub-regions and alignment | `src/map/.../map/region_ranges.json`, `subregions.json`, `region_renames.json` |
| NPCs, spawn levels, fixed boss spots | `src/map/.../map/npcs.json`, `spawn_levels.json`, `dungeon_bosses.json`, `dungeon_mobs.json` |
| Named elites and tiers | `assets/drtcompanion/data/named_elites.json` |
| Mob type nouns | `assets/drtcompanion/data/mob_types.json` |
| Stat keys and labels | `assets/drtcompanion/data/stat_names.json` |
| Relic perks, shop rarities, orbs, ore and fish tiers | `assets/drtcompanion/data/relic_perks.json`, `data/shop_catalog.json` |
| Item stat brackets | `assets/drtcompanion/wiki/item_ranges.json`, [data/item-stats.md](data/item-stats.md) |
| Tiers, rarities, item kinds, worlds, vaults, orbs | `core/domain/{Tier,Rarity,ItemKind,GearKind,DrWorlds,VaultChests,OrbType,Chaos,RiftTitan}.java` |
| Procs and chat lines | `core/combat/Proc.java`, `core/text/LineKinds.java`, `core/domain/{SlainLine,LevelUp}.java` |
| World events | `core/domain/worldevent/` |
| Schemas of the data files | [bundled-data.md](bundled-data.md) |
