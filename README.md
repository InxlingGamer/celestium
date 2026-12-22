# Celestium Ascension

A late-game Fabric mod for Minecraft Java. Beat the Warden, the Wither and the End, craft Celestium, and upgrade your netherite gear into Celestium gear with its own abilities.

- Armor, sword, spear, axe, pickaxe, shovel, hoe and horse armor, each with its own ability
- A Warden fight with a boss bar and new drops
- 3x3 mining, vein mining, tree felling, wall climbing, double jump and ore outlines
- Gear that never breaks: at its last durability point it rests until you repair it
- A settings screen, HUD helpers, your own ore colors and a colorblind-safe preset
- Settings for servers in one config file, and data pack tags for modpacks

## Install

| Minecraft Java | Jar | Fabric Loader | Fabric API |
|---|---|---|---|
| 26.1, 26.1.1, 26.1.2 | `+mc26.1.x` | 0.19.3 or newer | 0.155.5 or newer |
| 26.2 | `+mc26.2` | 0.19.3 or newer | 0.158.0 or newer |
| 26.3 | `+mc26.3` | 0.20.1 or newer | 0.169.4 or newer |
| 26.4, 26.4.1 | `+mc26.4` | 0.20.1 or newer | 0.169.4 or newer |

1. Install Fabric Loader for your Minecraft version.
2. Put Fabric API and the matching Celestium jar in the `mods` folder.
3. For multiplayer, do this on the server and on every player's computer, with the same Celestium version.

The game must run on Java 25. Iris is optional.

A player with Celestium can join servers without it. A player without Celestium cannot join a server that has it.

## Getting started

1. Kill a Warden. It always drops one Heart of the Warden.
2. Collect a Nether Star, Dragon's Breath, a Heavy Core, Amethyst Shards and Blaze Powder.
3. Craft Celestium and a Celestium Upgrade. The recipes appear in the recipe book once you have a Nether Star.
4. At a smithing table, combine the upgrade, a netherite item and one Celestium.
5. Optional: combine the chestplate with an elytra at an anvil for 200 levels.

Hold Shift over a Celestium item to see what it does and which keys it uses.

## Controls

| Ability | How to use it |
|---|---|
| Celestium Vision (helmet) | Press **X** |
| Choose the ores Vision shows | Press **Z** |
| Double jump (leggings) | Press jump again in the air. 3 second cooldown |
| Glide boost (Elytra Chestplate and leggings) | Press jump while gliding. Shares the double jump cooldown |
| 3x3 crafting (leggings) | Click the **3x3** button in the inventory |
| Wall climb (boots) | Hold sneak and walk into a wall at least 2 blocks high |
| 3x3 mining (pickaxe, shovel) | Right-click to turn it on or off. With the shovel, look at the sky or a block that cannot become a path |
| Fortune or Silk Touch (pickaxe) | Hover over the pickaxe in your inventory and press **V** |
| Vein mining (pickaxe) | Always on for ores. Look at an ore to see the whole vein outlined. Sneak to mine one block |
| Tree felling (axe) | Always on for natural trees: chop one log and the whole tree falls (up to 128 logs). Look at a log to see it outlined in gold. A matching sapling from your inventory is planted. Sneak to chop one log |
| Ground slam (shovel) | Jump, sneak in the air, then attack while looking down at a block. When you land, a beam shows the nearest Trial Chamber for 60 seconds, with its name and distance. Below Y 0 it finds an Ancient City, in the Nether a Nether Fortress. Once every 30 seconds |
| 3x3 harvest (hoe) | Right-click a ripe crop. Works on wheat, carrots, potatoes, beetroots, nether wart, torchflowers, pitcher plants, cocoa, sweet berries and tagged crops of other mods |

X, Z and V can be changed in Controls. Turning Vision, 3x3 mode or Fortune/Silk Touch on or off plays a short chime that only you hear.

Wearing all four armor pieces makes the crystals on the armor glow. Options > Skin Customization > Celestium Glow turns the glow off for your view. The Sculk Symbiote only works in the hotbar or the offhand.

## Gear never breaks

A Celestium tool, weapon or armor piece never loses its last durability point. There it goes dormant: its icon dims, a low chime plays, and the tooltip says "Dormant: repair with Celestium". While dormant, its abilities, armor, damage and enchantments pause. Repair it with Celestium at an anvil, or with Mending.

Dropped Celestium items never despawn (a server setting), survive explosions and cactus, and float back up out of the void.

## Settings screen and HUD

Celestium Settings opens from Mod Menu, if you have it, or from the button in the ore filter screen (Z). It has:

- **Celestium Glow**, **Tool Modes** (a badge next to the hotbar with 3x3 and Fortune or Silk Touch), **Vein and Tree Size** (how many ores or logs the next click breaks, below the crosshair) and **Auto-Replant**.
- **Vision Ore Counter**: how many ores of each type are in range while Vision is on, as a row or a column, in one of four places.
- **Vision Range**: a shorter range than the server allows, if you want fewer outlines or more frames.
- **Vision Ore Filter...**, the same screen as Z. There, **Ore Colors...** sets your own color for each ore, and **Colors** switches to the **Colorblind-Safe** preset.

The ground slam has its own cooldown bar next to the hotbar. Statistics > General also lists Ores Vein-Mined, Trees Felled, Structures Found with Ground Slam, Crop Growth Boosted and Rage Gained.

## Changes that affect everyone

These apply to every player in the world or on the server, with or without Celestium gear. The server settings can turn them off:

- **Anvils:** the "Too Expensive" limit is gone for all items.
- **Wardens block arrows and other projectiles below 70% health.** A shot that would take a Warden below 70% is blocked too.
- Hitting a Warden with a mace costs the mace extra durability.
- Wardens have a boss bar, and their drops are replaced: one Sculk Catalyst, one Heart of the Warden and a small chance of a Sculk Symbiote.

## Celestium Vision

Vision outlines ores through blocks, up to 16 blocks away. Ores from other mods are shown too if the mod tags them as ores (`c:ores`), each type with its own color. Press Z to choose which ores you see.

You must craft and wear the Celestium Helmet, and it only works when the server runs Celestium. On any other server it stays off.

## Server settings

The file `config/celestium-server.properties` is made the first time a server or singleplayer world starts, with an explanation for each setting. Changes count after a restart or after opening the world again. Wrong values are logged and replaced by the default.

| Setting | Default | What it does |
|---|---|---|
| `celestiumVision` | true | Celestium Vision on or off |
| `visionRange` | 16 | Reach of Vision, 1 to 64 blocks |
| `wardenChanges` | true | Boss bar, protection from projectiles and extra mace wear of the Warden |
| `growthAura` | true | The hoe makes crops grow faster |
| `growthAuraRange` | 50 | Reach of the hoe, 1 to 500 blocks |
| `growthAuraSpeed` | 20 | How many times faster crops grow, 2 to 100 |
| `groundSlamCooldown` | 30 | Seconds between two ground slams, 0 to 3600 |
| `anvilsWithoutLimit` | true | No "Too Expensive" for any item. When off, only Celestium items keep no limit |
| `veinMining` | true | The pickaxe breaks a whole ore vein with one click |
| `veinMiningLimit` | 128 | The most ores one click of vein mining breaks, 1 to 1024 |
| `areaMining` | true | The pickaxe and shovel can mine 3x3 |
| `treeFelling` | true | The axe fells a whole tree |
| `doubleJump` | true | Double jump with the leggings |
| `glideBoost` | true | Glide boost with the Elytra Chestplate and the leggings |
| `wallClimb` | true | Wall climbing with the boots |
| `sculkSymbiote` | true | The Sculk Symbiote works. When off, it is only an item |
| `dropsNeverDespawn` | true | Dropped Celestium items stay until someone picks them up |

The server sends these values to every player who joins. A server with Vision turned off refuses players with Celestium 1.2.0 and asks them to update.

## Data pack tags

| Tag | Default | What it changes |
|---|---|---|
| block `celestium:celestium_shovel_area_mineable` | dirt, grass, sand, gravel, clay, mud and the like | What the shovel digs in 3x3 |
| block `celestium:shovel_bonus_drops` | the same blocks | Where the shovel can find raw gold, raw iron and diamonds |
| block `celestium:celestium_hoe_supported_crops` | the vanilla crops and `#minecraft:crops` | The crops of the hoe |
| block `celestium:tree_trunks`, `celestium:tree_crowns` | logs and mushroom stems; leaves, wart blocks, shroomlights and mushroom caps | What the axe fells, and the crown that makes it a tree |
| structure `celestium:slam_targets/<dimension>` | overworld: Trial Chambers; Nether: Nether Fortress | What the ground slam finds |
| structure `celestium:slam_targets_below_zero/<dimension>` | overworld: Ancient City | What it finds below Y 0 |

`<dimension>` is the dimension's namespace and path, for example `minecraft/overworld`. A dimension without its own tags uses the overworld's.

## Compatibility and limitations

Tested together on 26.1.2, 26.2, 26.3 and 26.4: Iris, Sodium, Lithium, Entity Culling, ImmediatelyFast, Distant Horizons and Mod Menu. Easy Anvils was tested on the same versions. Tree felling was tested with FallingTree (26.2, 26.4) and Tree Harvester (26.4).

Vision, the outlines, the beams, the HUD and the glow were tested on those versions and on 26.4.1, with shaders off and with BSL, Complementary Reimagined, MakeUp Ultra Fast, Photon and Sildur's Vibrant.

- Vision and vein mining only know ores from other mods if those mods tag them as ores.
- Vein mining breaks at most 128 blocks per click (a server setting, up to 1024). Tree felling fells at most 128 logs.
- Celestium armor cannot be trimmed.
- Items from commands or the Creative menu do not have the enchantments that smithing adds.
- Another mod or data pack that changes the Warden's drops can conflict with Celestium.
- If another mod lets you fly, taking off the leggings can end that flight.
- Take the chestplate off before removing the mod. Otherwise the 5 extra hearts stay on your player.
- Tested on Windows with an NVIDIA card, and on Linux with software graphics and no shaders. Not tested on AMD or Intel graphics, on macOS or on large servers.

## Updating an older world

Back up the world first. Celestium converts items and blocks from earlier versions as you load them. See [MIGRATION.md](MIGRATION.md).

## Building

Use JDK 25 and run:

```text
gradlew clean test runDatagen build identityAudit
```

This builds for Minecraft 26.2 and writes the jar to `build/libs`. For another version, add `-Pmc=26.1`, `-Pmc=26.3` or `-Pmc=26.4`. Those jars are in `build/versions/<version>/libs`.

`src` holds the code for 26.2. A file in `versions/<version>/src` replaces the file with the same path in `src`, and 26.4 also uses the files of 26.3. After changing a file in `src`, check whether `versions` has a copy that needs the same change.

In-game tests:

```text
gradlew runClientGameTest -Pmc=26.4
gradlew runClientGameTest -Pmc=26.4 -PonlyTest=VisionOutline -PvisionIris
```

The second command also measures Vision with every shader pack in the test folder's `shaderpacks`.

## License

[MIT](LICENSE)
