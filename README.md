# Action Assist

Action Assist is a client-side Fabric and NeoForge mod for Minecraft 1.21.1 to 26.2 with two hands-off macros built for ATM10 To the Sky, a pebble macro and a crop macro. Use automation only where the world or server rules allow it.

## Features

- **Pebble macro**: look at a dirt block with an empty hand and start it, and it holds sneak and right-clicks 20 times per second to drop pebbles, shift-clicks a picked-up pebble from the hand into the main inventory and compacts stacks of four or more pebbles in the 2x2 crafting grid
- **Crop macro**: look at a crop and start it, and it right-clicks 20 times per second while holding the vein-mining key (FTB Ultimine's by default) so right-clicks harvest and replant the whole field, and it taps sneak on every other client tick for Squat Grow
- **Deposits**: select a chest or any container block within reach and the macro empties its inventory into it when the inventory fills, without you looking at it
- **Reserved slots**: whatever occupies your inventory when a macro starts is never moved, compacted or deposited, and a macro needs at least three free slots to start
- **Safe stops**: synthetic inputs are released whenever a macro stops, a screen opens or the player disconnects, and a macro stops with an action-bar message if it cannot deposit

## Requirements

- Minecraft 1.21.1 to 26.2
- Java 21+
- Fabric Loader 0.19.3+ w/ [Fabric API](https://modrinth.com/mod/fabric-api) or NeoForge 21.1.244+

## Commands/Keybinds

- G502 `G5` (`Mouse Button 5`) - starts or stops the pebble macro
- G502 `G4` (`Mouse Button 4`) - starts or stops the crop macro
- `F6` - selects or clears the deposit container you are looking at

- `/actionassist config [status]` - shows every setting
- `/actionassist config vein_mine_key [status]` - shows the vein-mining key mapping name
- `/actionassist config vein_mine_key <key mapping name>` - sets it
- `/actionassist config compact_items [status]` - shows the compacted item ids
- `/actionassist config compact_items add <item>`, `/actionassist config compact_items remove <item>` - adds or removes one item id
- `/actionassist config compact_items clear` - disables compaction
- `/actionassist config status_messages [status]` - shows whether status messages are on
- `/actionassist config status_messages <enable|disable|toggle>` - turns action-bar status messages on or off
- `/actionassist config reload` - re-reads `config/actionassist.json`, and recreates it with defaults if it was deleted

Starting one macro while the other runs switches to it.

## Config

`config/actionassist.json` is created on the first client launch. Edits apply with `/actionassist config reload`, which keeps the current settings if the file is invalid, and a macro already running keeps the key and items it started with.

- `vein_mine_key` - the name of the key mapping the crop macro holds, `key.ftbultimine` by default, and another vein miner works if you use its key mapping name, and if no loaded mod registers it, the crop macro runs without it and reports that
- `compact_items` - JSON array of item ids the pebble macro crafts in the 2x2 grid, the Ex Deorum pebbles by default, and an empty array disables compaction, and an item that does not craft is skipped until the macro restarts
- `status_messages` - `true` or `false`, `true` by default

## Compatibility

- Minecraft 1.21.1, 1.21.4, 1.21.5, 1.21.8, 1.21.10 and 1.21.11 need Java 21, and Minecraft 26.1.2 and 26.2 need Java 25, and the loader and Fabric API or NeoForge versions must match the exact Minecraft version
- Every listed Minecraft version has both a Fabric and a NeoForge artifact, and artifact names include the Minecraft version and loader
- Do not install the mod on a dedicated server, because it contains client-only automation and input code
- The macros automate the pack's mechanics and do not add pebble drops, crop growth or vein harvesting themselves
- The `F6` default can conflict with debug controls, so rebind it under Options > Controls > Key Binds > Action Assist if needed

## Documentation

- [Building and GameTests](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/GRADLE_RUN_TASKS.md)
- [Releases](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/RELEASE.md)
- [Modrinth publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/MODRINTH.md)
- [CurseForge publishing](https://github.com/brainage04/MinecraftModConventions/blob/main/docs/CURSEFORGE.md)
- [Macros](docs/MACROS.md) - how each macro, the deposits and the reserved slots work
- [Development](docs/DEVELOPMENT.md) - the targets, the client GameTests and recordings
- [Icon](docs/icon/README.md) - the mod icon and its sources
