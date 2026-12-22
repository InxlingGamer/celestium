# Updating a world to Celestium 1.3.0

Worlds from Celestium 1.1.0, 1.1.1 and 1.1.2 were tested with 1.3.0 on Minecraft 26.2, 26.3 and 26.4, and worlds from 1.2.0 on 26.1.2, 26.2, 26.3 and 26.4. 1.3.0 saves a few new things: with each player the time of the last ground slam and the five Celestium statistics; with each dimension the loose earth blocks that players placed (`celestium:placed_earth`, so they give no shovel bonus drops); and on a falling sand or gravel block whether a player placed it. Blocks placed before 1.3.0 count as natural. A world opened in a newer Minecraft version cannot go back to an older one.

## Before upgrading

1. Stop the old server or close the world normally.
2. Make a complete backup of the world and player data.
3. Install the same Celestium version on the server and every client.
4. Keep the backup until all important dimensions, chunks, containers, and entity inventories have been visited.

## Compatibility behavior

The former `shopsandtools` dependency ID is still provided as an alias. Saved registry IDs are handled separately by a hidden bridge:

- All legacy item IDs and the legacy Celestium block remain registered but are excluded from creative tabs and new content.
- Item stacks convert to `celestium:*` while preserving count and the complete component patch, including damage, enchantments, names, lore, and custom data.
- Player inventories, armor, offhand, ender chests, open menus, loaded containers, dropped items, equipment, and mount inventories are migrated when loaded.
- Loaded chunk palettes replace the legacy Celestium block with `celestium:celestium_block`.
- Legacy transient attribute IDs are removed before canonical modifiers are applied, preventing duplicate bonuses.
- Legacy advancement criteria and recipe-book discoveries are transferred to their canonical IDs without re-awarding advancement rewards. The legacy advancements themselves are invisible and can no longer be earned.
- Containers and chest minecarts that still hold an unopened loot table are skipped, so their loot is rolled only when a player opens them.
- The backup warning is logged when the first legacy content is converted, not in every new world.
- Migration version and conversion totals are stored in `celestium:migration_state`.

The bridge is idempotent and stays in the mod, because unloaded chunks may still contain old content.

## Network compatibility

The server and every player need the same Celestium version and the same Minecraft version.
