# Celestium Ascension

A late-game Fabric mod for Minecraft Java. Beat the Warden, the Wither and the End, craft Celestium, and upgrade your netherite gear into Celestium gear with its own abilities.

- Armor, sword, spear, axe, pickaxe, shovel, hoe and horse armor, each with its own ability
- A Warden fight with a boss bar and new drops
- 3x3 mining, vein mining, wall climbing, double jump and ore outlines

## Install

| Minecraft Java | Jar | Fabric Loader | Fabric API |
|---|---|---|---|
| 26.1, 26.1.1, 26.1.2 | `+mc26.1.x` | 0.19.3 or newer | 0.155.5 or newer |
| 26.2 | `+mc26.2` | 0.19.3 or newer | 0.158.0 or newer |
| 26.3 | `+mc26.3` | 0.20.1 or newer | 0.169.4 or newer |
| 26.4 | `+mc26.4` | 0.20.1 or newer | 0.169.4 or newer |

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

## Controls

| Ability | How to use it |
|---|---|
| Celestium Vision (helmet) | Press **X**. You can change the key in Controls |
| Double jump (leggings) | Press jump again in the air. 3 second cooldown |
| 3x3 crafting (leggings) | Click the **3x3** button in the inventory |
| Wall climb (boots) | Hold sneak and walk into a wall at least 2 blocks high |
| 3x3 mining (pickaxe, shovel) | Right-click to turn it on or off. With the shovel, look at the sky or a block that cannot become a path |
| Fortune or Silk Touch (pickaxe) | Hover over the pickaxe in your inventory and press **Shift** |
| Vein mining (pickaxe) | Always on for ores. Sneak to mine one block |
| Ground slam (shovel) | Jump, sneak in the air, then attack while looking down at a block. When you land, a pink beam shows the nearest Trial Chamber for 60 seconds |
| 3x3 harvest (hoe) | Right-click a ripe crop |

## Changes that affect everyone

These apply to every player in the world or on the server, with or without Celestium gear:

- **Anvils:** the "Too Expensive" limit is gone for all items.
- **Wardens block arrows and other projectiles below 70% health.** A shot that would take a Warden below 70% is blocked too.
- Hitting a Warden with a mace costs the mace extra durability.
- Wardens have a boss bar, and their drops are replaced: one Sculk Catalyst, one Heart of the Warden and a small chance of a Sculk Symbiote.

## Celestium Vision

Vision outlines the normal Minecraft ores through blocks, up to 16 blocks away. You must craft and wear the Celestium Helmet, and it only works when the server runs Celestium. On any other server it stays off.

## Compatibility and limitations

Tested together on 26.1.2, 26.2, 26.3 and 26.4: Iris, Sodium, Lithium, Entity Culling, ImmediatelyFast, Distant Horizons and Mod Menu. Easy Anvils was tested on the same versions.

Vision was tested on those versions with shaders off and with BSL, Complementary Reimagined, MakeUp Ultra Fast, Photon and Sildur's Vibrant.

- There is no config file.
- Vision only shows normal Minecraft ores, not ores from other mods.
- Vein mining breaks at most 128 blocks per click.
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
