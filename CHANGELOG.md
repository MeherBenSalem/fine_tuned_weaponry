# Runeborn 3.4.0

## Added
- **Name your Ember Shrines.** Open a shrine and choose **Rest**, then **Rename**, or pick any other shrine under
  **Travel** and rename it from there. Names can be up to 32 characters, only you see yours, and leaving the box empty
  brings back the shrine's first name.
- **Kindled shrines are marked on your map** when Remnants Minimap is installed (2.0.0 or newer). The marker carries the
  shrine's name, follows it when you rename the shrine, and goes away when a shrine you travel to is gone. Shrines you
  kindled before this version get theirs the next time you use them. A marker you delete stays deleted. Set
  `markShrinesOnMap` to `false` in `config/runeborn-client.json` to turn this off.

# Runeborn 3.3.0

## Added
- **Equip load (off by default).** With `equipLoadEnabled` set to `true` in `config/runeborn-server.json`, armour
  heavier than a full iron set slows movement and attack speed, up to 8 % in full netherite. The thresholds and both
  penalties are configurable; see the README's Configuration section.

# Runeborn 3.2.0

## Added
- **Weapon scaling per world.** `<world>/runeborn/weapon_scaling_reference.json` lists every weapon, seal and staff
  with its exact scaling and requirements. Copy entries into `weapon_scaling.json` in the same folder to change them,
  or add other mods' weapons under `items` with their own class, scaling and requirements. `/runeborn reload`
  applies changes without a restart.

# Runeborn 3.1.0

## Added
- **Operators can reset another player's origin by name.** `/runeborn origin reset <player>` clears that
  player's origin and attributes and opens the origin picker for them, the same as when they reset their own.
  `/runeborn origin reset` with no name still resets your own origin. The player has to be online.

# Runeborn 3.0.4

## Changed
- **No gameplay changes.** The project now uses the NightBeam multiloader layout, so each Minecraft version
  builds from its own folder at the root of the repository. The jars are built the same way from the same code,
  and worlds, configs and other mods are not affected.

# Runeborn 3.0.3

## Fixed
- **The Fabric 1.21.1 version no longer crashes at launch.** The game stopped while loading with a mixin error
  ending in "No refMap loaded", because the Fabric 1.21.1 jar never told the game where to find Runeborn's name
  mappings. The mappings are now named, so Runeborn loads on Fabric 1.21.1 again. The other versions and loaders
  were not affected.

# Runeborn 3.0.2

## Fixed
- **Melee hits did almost no damage to L_Ender's Cataclysm bosses.** Swords, axes, spears and every other weapon
  Runeborn scales did next to no damage (often 0.1) to Ignis, the Netherite Monstrosity, the Harbinger and the other Cataclysm
  bosses, so they healed faster than you could hurt them. Pickaxes, spells and staves were not affected. Runeborn
  sent each scaled hit through the boss's damage rules twice, and Cataclysm counted it twice against its damage
  cap. Each hit now goes through once.
- A hit on a player that Runeborn changed (frostbite, warding, PvP damage) no longer goes through the difficulty
  multiplier twice.

# Runeborn 3.0.1

## Fixed
- **The armor value was drawn on top of the health number.** With bar numbers on and any armor worn, the HUD drew
  the shield and its value at the same spot as "200 / 200", so the health number looked doubled or smeared. The
  health number now comes first and the armor readout sits after it.
- Boss bars and the target bar now leave room for the bar numbers when the window is narrow.

# Runeborn 3.0.0

Fine Tuned Weaponry is now **Runeborn**: a ground-up remake as a souls-like RPG progression mod.
The mod id is now `runeborn`, so this release does not carry over items from Fine Tuned Weaponry 2.x.

## Added
- Rune-based leveling with eight attributes (Vigor, Mind, Endurance, Strength, Dexterity, Intelligence,
  Faith, Arcane), runes dropped on death and recoverable where you fell.
- 10 origins with starting attributes, an armament and a kit.
- 74 armaments in 19 classes with five damage types, S–E scaling, attribute requirements and status
  buildup (bleed, frost, poison, blight).
- 23 weapon arts and 12 spells (sorceries and incantations) on an FP pool.
- Reinforcement to +25 (tempering stones) or +10 (lustrous stones) and 13 whetstone affinities.
- Ember Shrines: kindle, rest, level up, reinforce, infuse, upgrade flasks, fast travel, merchant,
  relic exchange, crown shards and rebirth.
- Ember and Azure flasks with upgradable charges and potency.
- Mob levels by distance and dimension, champions with 10 affixes.
- Seven summonable Sovereign bosses with phases and abilities. The Wither, Ender Dragon, Warden and
  Elder Guardian also drop relics and crown shards.
- Stamina, a dodge roll with invulnerability frames, and status buildup on hit.
- New HUD (HP, FP and stamina bars, runes, flasks, equipment, target and boss bars), event banners,
  status and shrine screens, and rich weapon tooltips.
- Shared progression with RPG Attribute System. Shrine level-ups need it installed, and every rune level
  bought also grants RPG levels (`rpgLevelsPerRuneLevel`) through its own level-up pipeline. Without it,
  the Level Up service stays locked and everything else works.
- A Runeborn advancement tab: 22 feats, from kindling a shrine to felling every Sovereign.
- The Codex, a guide to every system with crafting recipes; Runeborn recipes are added to the recipe book.
- Server and client JSON configs, and `/runeborn` operator commands. The status key is <kbd>I</kbd>
  (RPG Attribute System uses <kbd>K</kbd>).
- Builds for Minecraft 1.20.1 (Forge, Fabric), 1.21.1 (NeoForge, Fabric), 26.2 and 26.3
  (NeoForge, Fabric).

## Removed
- The 2.x weapon catalog, gem sockets, Weapons Anvil, Weapons Forge and Research Table.
- The Jauml dependency. Runeborn has no dependencies besides Fabric API on Fabric.
