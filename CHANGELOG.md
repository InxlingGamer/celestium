# Changelog

## 1.3.0

**New**
- Celestium Vision also shows ores from other mods that are marked as ores (`c:ores`), each type with its own color.
- Ore filter: press Z to choose which ores Vision shows. Saved in `config/celestium-client.properties`.
- Vein preview: looking at an ore with the pickaxe outlines every block that one click will break, in the ore's Vision color.
- The ground slam's beam is thicker and shows the distance to the Trial Chamber in blocks.
- Icons on the rage, stun and double jump bars, and the number of rage stacks on the rage bar.
- Wearing the full armor set makes its crystals glow. Options > Skin Customization > Celestium Glow turns it off for your view.
- Holding Shift over a Celestium item shows its abilities and controls. Without Shift it only shows a short hint.
- A short chime when you turn Vision, 3x3 mode or Fortune/Silk Touch on or off. Only you hear it.
- New advancements: X Marks the Chamber, Seeing Red, Motherlode and Who Needs Ladders?
- Server settings in `config/celestium-server.properties`: Vision and its range, the Warden changes, the hoe's growth aura (range and speed), the slam cooldown and the anvil limit. The defaults are the same as in 1.2.0.
- The 26.4 file also runs on Minecraft 26.4.1.
- **Tree felling:** the Celestium Axe fells a whole tree with one click, up to 128 logs, and outlines in gold what it will fell. It plants a matching sapling from your inventory (four for a 2x2 trunk), and the leaves of the felled tree decay quickly. Huge fungi and huge mushrooms fall too. Sneak to chop one log. Logs placed by players are never felled. If another tree mod fells a kind of tree, Celestium leaves that kind to it.
- **More ground slam targets:** below Y 0 the slam finds the nearest Ancient City, in the Nether the nearest Nether Fortress. Each has its own beam color, and the label names the target.
- **Hoe for all crops:** the 3x3 harvest and the growth aura also work on torchflowers, pitcher plants, cocoa, sweet berries and crops of other mods that are tagged as crops.
- **Glide boost:** with the Elytra Chestplate and the Leggings, jump while gliding for a push forward. It shares the double jump cooldown.
- **Gear never breaks:** at its last durability point a Celestium tool, weapon or armor piece goes dormant instead. Its icon dims, a low chime plays, and its abilities, armor and enchantments pause until you repair it.
- Dropped Celestium items never despawn, survive explosions and cactus, and float back up out of the void.
- **Celestium Settings** screen, from Mod Menu or the Z screen: the glow, the tool mode badge, the vein and tree size, auto-replant, the ore counter, the ore filter, ore colors and your Vision range.
- **HUD:** a cooldown bar for the ground slam, a badge next to the hotbar that shows 3x3 and Fortune or Silk Touch, the number of ores or logs the next click breaks below the crosshair, and a Vision ore counter.
- **Ore colors:** pick your own color for each ore, or the Colorblind-Safe preset.
- **Vision range:** each player can choose a shorter range than the server allows.
- **Statistics:** Ores Vein-Mined, Trees Felled, Structures Found with Ground Slam, Crop Growth Boosted and Rage Gained, in Statistics > General.
- Two more advancements: Sounding the Depths and Frequent Flyer.
- More server settings: vein mining and its limit, 3x3 mining, tree felling, double jump, glide boost, wall climb, the Sculk Symbiote, and whether dropped Celestium items despawn.
- Data pack tags for the blocks the shovel digs in 3x3 and finds bonus drops in, the crops of the hoe, the trunks and crowns the axe fells, and the slam targets of each dimension.

**Changed**
- Fortune and Silk Touch switch with V instead of Shift. The key can be changed in Controls.
- The ground slam has a 30-second cooldown.
- The Sculk Symbiote only works in the hotbar or the offhand.
- A server with Vision turned off refuses players with Celestium 1.2.0 and asks them to update.
- After a ground slam, holding the attack button does not mine until you release it.
- The shovel finds raw gold and raw iron half as often as before, and blocks placed by players give no bonus drops.
- The mod does less work on the server and the client: old-world conversion, the helmet, the death screen, mining, the hoe, the Symbiote, the Warden's boss bar, tree felling and Celestium Vision.

**Fixed**
- On very narrow screens the rage, stun and double jump bars could cover the hotbar.

## 1.2.0

**New**
- Versions for Minecraft 26.1, 26.1.1, 26.1.2, 26.3 and 26.4, next to 26.2.
- New texture for the Block of Celestium.

**Changed**
- Celestium Vision only works on servers that run Celestium.
- Vein mining breaks at most 128 blocks per click.
- The Block of Celestium needs a netherite or Celestium pickaxe.
- The extra hearts from the chestplate and horse armor start empty, so swapping armor no longer heals you.
- 3x3 mining, vein mining and the hoe's harvest respect spawn protection, the world border and claim mods that use Fabric's block break events.
- The held item's name shows above the extra hearts.
- The mod is now called Celestium Ascension and uses the MIT licence.

**Fixed**
- The game or server could crash when a player disconnected while mining a 3x3 area.
- 3x3 and vein mining kept going after the tool broke.
- With the pickaxe or shovel in hand, right-clicking a door, trapdoor, gate, bed, bell, cake or note block now uses the block.
- The shovel's ground slam no longer digs up the ground.
- Double jump height was uneven, and the jump could stop working after changing game mode. Taking the leggings off and on no longer resets the cooldown.
- Arrows and Thorns damage no longer trigger the spear's effects.
- The Touch Grass and Bound to the Sky advancements now also work when you shift-click the item.
- The Warden's boss bar could stay on screen after you died and walked away.
- When a hoe broke in the off hand, the weapon in the main hand lost its damage.
- New worlds no longer show a second Celestium advancement tab or a warning about old worlds.

## 1.1.2

- Vein mining only works with the Celestium Pickaxe.
