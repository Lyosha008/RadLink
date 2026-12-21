# RadLink Mod Documentation

RadLink is a Minecraft mod for Forge, Fabric, and NeoForge that expands the game's customization options. Create custom content and use JSON configurations or scripts to control gameplay; feature coverage currently differs by loader.

### Loader port status

The Gradle project has `common`, `forge`, `fabric`, and `neoforge` modules. `common` is shared code; it is not the Forge loader. Forge 1.20.2 gameplay sources are temporarily in `common/src/main/java`; Forge 1.20.1 currently builds only a bootstrap and does not provide the full RadLink gameplay implementation. NeoForge 1.20.2 has a native server runtime for tick scripts, lightning-triggered world scripts, login validation, and the join/leave, dimension-change, block/item interaction, block break/place, item pickup/craft/drop/use, combat, damage, and death triggers; it also supports JSON-defined datapack commands, disabled-arm interaction restrictions, persisted `/radlink privilege` management (`grant`, `revoke`, `list`, and `clear`), and `/radlink reload`, `/radlink validate`, and `/radlink getDimension`. Its startup registry loads JSON custom items (including food, projectile, energy-storage, and tool types), blocks (including directional, energy-storage, and multi-block crop blocks), armor (including horse armor), potion effects, and custom mobs with spawn eggs; custom mob models and animations support JSON, JEM, and BBModel definitions. Registered content is added to a RadLink creative tab; client settings can hide its contents, customize the title screen, select a local content directory, and choose a multiplayer server address. NeoForge custom tools also apply `tool_speed` and `tool_attack_damage` values. Local resource/data packs provide generated basic models, translations, block drops, and recipes. NeoForge now downloads server content into a verified per-server cache and loads it on the next launch; changed content requires a restart before reconnecting. This is not full Forge/Fabric parity: custom GUI screens beyond the settings screen and other loader-specific integrations are still missing. This project configures NeoForge only for Minecraft 1.20.2. Although a Forge-compatible NeoForge 1.20.1 legacy line existed upstream, this project does not build or label a Forge artifact as NeoForge for 1.20.1; use the Forge target instead.

NeoForge registers custom content at game startup. Dedicated servers read `level-name` from `server.properties`; clients use the local world selected by `serverOrWorldName` in `config/radlink-client.toml` (or the latest local save when it is blank). In the NeoForge `[NeoForge]` section, `serverOrWorldName` selects a local world or identifies the multiplayer server whose content cache should be used, `contentDirectory` selects a local `radlink` folder, `menuCustomizationEnabled` toggles title-screen customization, and `creativeTabEnabled` toggles the custom tab's contents. Set the server address in Options -> RadLink before connecting; the first connection downloads changed content and asks you to restart, after which the cache is loaded before custom registries are created. Restart after changing these settings. Set the JVM property `-Dradlink.contentDirectory=<absolute path>` to override the content folder.

For Fabric, set contentDirectory in config/radlink-fabric.properties to the absolute path of the server's radlink data folder before launching a dedicated server.

When clients join, Fabric and NeoForge download supported files, but their definitions are registered on the next launch. Therefore, the first connection and any server content update require a full Minecraft restart before reconnecting.

The client installs synchronized assets/ files as a managed resource pack under resourcepacks/, while server data/ files are installed as a managed data pack in the world's datapacks/ directory and reloaded by the server. RadLink only replaces pack folders containing its own marker, leaving user-created packs untouched.

For Fabric, `serverAddress` selects the server cache at startup; clear it to stop using that server's content. If no cache exists, Fabric does not fall back to `contentDirectory` or another local world. NeoForge uses `serverOrWorldName` as described above. An empty content directory never selects an arbitrary local world folder.

Fabric's RadLink configuration screen is available under Options -> RadLink. It lets you edit the local contentDirectory, set an optional serverAddress for selecting a synchronized server cache, enable main-menu customization, and toggle RadLink's creative tab (disabled by default; changes require a full game restart because tabs are registered at startup). A blank server address selects local content.

NeoForge also provides RadLink Settings under Options -> RadLink. It edits the selected server/world name and local content folder and toggles title-screen customization and the custom creative tab's contents. The client stores verified multiplayer packs under `radlink/cache/` and selects the matching pack at startup.

When enabled, Fabric loads menu_background.json and its images from the selected content folder, supporting backgrounds, animated and custom button textures, button layouts, visibility, custom text, hover groups, and links. Saving updates the managed client resource pack, refreshes the HUD, and invalidates menu texture caches.

New items, blocks, and mobs require a full game restart to apply. Use /radlink reload to reload scripts and data packs while in a world.

Minecraft 1.20.2 is the default build target. Select an individual loader with `-PtargetLoader=fabric`, `-PtargetLoader=forge`, or `-PtargetLoader=neoforge`; `-PtargetLoader=all` is the default and builds every loader configured for that Minecraft version. In PowerShell, quote each Gradle `-P` argument so the Minecraft version is passed intact. Examples:

```powershell
.\gradlew.bat '-PtargetMinecraftVersion=1.20.1' '-PtargetLoader=fabric' 'build'
.\gradlew.bat '-PtargetMinecraftVersion=1.20.1' '-PtargetLoader=forge' 'build'
.\gradlew.bat '-PtargetMinecraftVersion=1.20.1' '-PtargetLoader=all' 'build'
.\gradlew.bat '-PtargetMinecraftVersion=1.20.2' '-PtargetLoader=fabric' 'build'
.\gradlew.bat '-PtargetMinecraftVersion=1.20.2' '-PtargetLoader=forge' 'build'
.\gradlew.bat '-PtargetMinecraftVersion=1.20.2' '-PtargetLoader=neoforge' 'build'
.\gradlew.bat '-PtargetMinecraftVersion=1.20.2' '-PtargetLoader=all' 'build'
```

Five Minecraft/loader combinations are configured: Fabric and Forge for 1.20.1, and Fabric, Forge, and NeoForge for 1.20.2. The 1.20.1 `all` profile therefore builds only Fabric and Forge; selecting `neoforge` for 1.20.1 is rejected with an explanation. JARs are written to `fabric/build/libs/`, `forge/build/libs/`, and `neoforge/build/libs/`. Forge 1.20.1 currently produces a bootstrap-only JAR; Forge 1.20.2 includes the shared gameplay sources but is not feature-complete. Successful packaging does not replace launch or multiplayer smoke tests.

# ATTENTION!
* Not all files here are updated all the time, so taking world files, for example, Changi or player files, is not the best idea.

---

## Table of Contents

1. [Folder Structure and File Locations](#1-folder-structure-and-file-locations)
   - [Custom crafting recipes](#custom-crafting-recipes)
   - [Custom commands](#custom-commands)
   - [Custom items and item models](#custom-items-and-item-models)
   - [Custom blocks and block models](#custom-blocks-and-block-models)
   - [Custom potion effects](#custom-potion-effects)
   - [Names, textures, and reloading](#names-textures-and-reloading)
2. [Mod Configuration (`radlink-client.toml`)](#2-mod-configuration-radlink-clienttoml)
3. [Main Menu Customization (`menu_background.json`)](#3-main-menu-customization-menu_backgroundjson)
4. [Script System Basics](#4-script-system-basics)
5. [Conditions (`if` / `If`)](#5-conditions-if--if)
    - [Periodic world-time events](#periodic-world-time-events)
    - [Area Zones (`on_enter` / `on_leave`)](#area-zones-on_enter--on_leave)
    - [Armor Equip/Unequip (`equip` / `unequip`)](#armor-equipunequip-equip--unequip)
    - [Damage and Attack (`onTakeDamage` / `onAttack`)](#damage-and-attack-ontakedamage--onattack)
    - [Player Join/Leave (`join` / `leave`)](#player-joinleave-join--leave)
    - [Opening a GUI (`open_gui`)](#opening-a-gui-open_gui)
    - [Block Break (`block_break`)](#block-break-block_break)
    - [Block Place (`block_place`)](#block-place-block_place)
    - [Item Pickup (`item_pickup`)](#item-pickup-item_pickup)
    - [Item Crafting (`item_craft`)](#item-crafting-item_craft)
    - [Energy Triggers and Conditions](#energy-triggers-and-conditions)
    - [Custom Tools](#custom-tools)
    - [`query` vs `calc` - What's the Difference?](#query-vs-calc--whats-the-difference)
    - [Complete Condition Reference](#complete-condition-reference)
6. [Actions (`then` / `Then`)](#6-actions-then--then)
    - [`for` loops](#for-loops)
    - [`while` loops](#while-loops)
    - [`stop_sound` - Stop a playing sound](#stop_sound---stop-a-playing-sound)
    - [`push` and `velocity` - Apply motion](#push-and-velocity---apply-motion)
    - [`for_each_entity` - Run actions for nearby entities](#for_each_entity---run-actions-for-nearby-entities)
    - [`for_each_block` - Run actions for nearby blocks](#for_each_block---run-actions-for-nearby-blocks)
    - [`break` and `continue` - Control a loop](#break-and-continue---control-a-loop)
    - [Wait / Delay between actions](#wait--delay--pause-between-actions)
7. [Variables and Placeholders](#7-variables-and-placeholders)
8. [Branching Logic (`case`)](#8-branching-logic-case)
9. [Creating Custom Mobs](#9-creating-custom-mobs)
---

## 1. Folder Structure and File Locations

Script and content files are stored with the world/server data. Forge transfers server content during its connection handshake; Fabric and NeoForge transfer it after joining through their networking channels. A changed server pack is saved to a per-server cache and requires a full game restart because custom registries are created at startup. On Fabric, `/radlink reload` refreshes the active data pack, scripts, commands, and client resources; newly registered items, blocks, and mobs still require a game restart. Forge also uses this command to reload client GUI configuration and locally available textures.

### A) Single-Player Worlds
```
run/saves/<World_Name>/radlink/
```

### B) Automatically synchronized multiplayer content
```
Forge:  <Minecraft game folder>/radlink/servers/<sanitized server address>/pack-<content hash>-<transfer id>/
Fabric: <Minecraft game folder>/radlink/servers/<address slug>-<address hash>/pack-<content hash>/
NeoForge: <Minecraft game folder>/radlink/cache/
```
Forge uses its existing per-server cache layout; Fabric uses an address-safe folder name with a SHA-256 suffix to avoid collisions; NeoForge stores verified single-file caches and selects them by configured server address. Non-alphanumeric characters are replaced with `_`, the address is lowercased, and the port remains part of the server identity. For example, `RadLink.aternos.me:29550` produces a Fabric folder beginning with `radlink_aternos_me_29550-`.
```
<Minecraft game folder>/radlink/servers/radlink_aternos_me_29550-<address hash>/
```
Clients do not need to copy these files manually. The sync transfers supported RadLink definition files, `pack.mcmeta`, files under `recipes/`, `custom/`, `assets/`, and `data/`; unrelated files and `variables.json` are not sent. On Fabric, the active RadLink `assets/` pack is enabled automatically and marked required, so it cannot be disabled from Minecraft's resource-pack screen; it takes effect after a full restart. Only the currently selected local/server pack is required, not stale caches for other servers. `data/` is loaded by the authoritative server as a data pack and is synchronized to clients by Minecraft's normal server data-pack flow.

### Available files inside `radlink/`

| File | Purpose |
|------|---------|
| `assets/` | Custom resources and textures |
| `custom/` | User-defined custom scripts (any `.json` file) |
| `data/` | Generation data and data packs |
| `armor_item.json` | Settings and scripts for custom armor items |
| `blocks.json` | Behavior and event scripts for custom blocks |
| `effects.json` | Registration and parameters for custom potion effects |
| `global.json` | Global events and world tickers |
| `items.json` | Item scripts and definitions (including interaction triggers) |
| `menu_background.json` | Customization of the main menu and buttons |
| `mobs.json` | Custom mob attributes and behavior |
| `variables.json` | Dynamic world variables and reusable script functions |
| `pack.mcmeta` | Metadata for datapack / resource pack |

### Custom Scripts (`custom/` folder)

The `custom/` folder inside `radlink/` lets you add your own scripts without editing `global.json`. Simply place any `.json` file in this folder - RadLink loads all of them automatically on every tick.

```
run/saves/<World_Name>/radlink/custom/
├── my_script.json
├── another_script.json
└── anything.json
```

Each file must contain a JSON array of script objects (same format as `global.json`):

```json
[
  {
    "if": {
      "who": "entity",
      "entity": { "==": "player" }
    },
    "then": [
      { "say": "Hello from custom script!" }
    ]
  }
]
```

**Restrictions for custom scripts:**

Custom scripts have the same capabilities as `global.json` scripts, with the following restrictions for safety:

- **`command` action is blocked** - custom scripts cannot execute Minecraft commands directly.
- All other actions (`say`, `set`, `add`, `effect`, `particle`, `spawn`, `teleport`, `sound`, etc.) work normally.
- All conditions (`who`, `entity`, `block`, `query`, `calc`, `timeCycles`, `keyPress`, etc.) work normally.

This allows players to create and share custom scripts safely without risking server abuse through command execution.

### Custom crafting recipes

Choose either one combined file or one file per recipe. Both use the same short JSON format, and you can mix the two methods as long as recipe IDs are unique. RadLink converts the definitions to standard Minecraft datapack recipes during startup.

**One file for all recipes:** put an array in `radlink/recipes.json`:

```json
[
  {
    "id": "atmosphere_checker",
    "type": "shaped",
    "pattern": ["III", "IGI", "IRI"],
    "key": {
      "I": "minecraft:iron_ingot",
      "G": "minecraft:glass_pane",
      "R": "minecraft:redstone_block"
    },
    "result": "radlink:atmosphere_checker"
  }
]
```

**One file per recipe:** put one recipe object in `radlink/recipes/<recipe_id>.json`. The file name becomes the recipe ID, so the object does not need an `id` field. For example, `radlink/recipes/atmosphere_checker.json` can contain:

```json
{
  "type": "shaped",
  "pattern": ["III", "IGI", "IRI"],
  "key": {
    "I": "minecraft:iron_ingot",
    "G": "minecraft:glass_pane",
    "R": "minecraft:redstone_block"
  },
  "result": "radlink:atmosphere_checker"
}
```

The recipe ID in `recipes.json` determines the generated file name and defaults to the `radlink` namespace. In an individual file, its name determines the ID; an optional `id` property can override it. `shaped` and `shapeless` are supported, as are `smelting`, `blasting`, `smoking`, and `campfire` recipes. Ingredient values may be item IDs, `#tag` IDs, objects in Minecraft's standard format, or arrays of alternatives; a bare ingredient ID defaults to the `minecraft` namespace. A result may be a short item ID or an object such as `{ "item": "radlink:alloy", "count": 2 }`; bare result IDs default to `radlink`. Cooking recipes use Minecraft's standard output count of one. Both short formats generate standard files in `radlink/data/<namespace>/recipes/`; restart the world/server to apply changes.

Alternatively, existing standard Minecraft recipe files can still be written directly in:

```
radlink/data/radlink/recipes/<recipe_id>.json
```

For example, `radlink/data/radlink/recipes/respirator.json` creates a recipe in the `radlink` namespace. The recipe file name is its ID; ingredient and result IDs use the usual `namespace:item_id` format. Custom items defined by RadLink can be used as ingredients or results, for example `radlink:test_food`.

Shaped recipe example (a 3x3 glass recipe for a custom respirator):

```json
{
  "type": "minecraft:crafting_shaped",
  "pattern": [
    "###",
    "###",
    "###"
  ],
  "key": {
    "#": { "item": "minecraft:glass" }
  },
  "result": { "item": "radlink:respirator", "count": 1 }
}
```

Shapeless recipe example (one golden apple makes one custom food):

```json
{
  "type": "minecraft:crafting_shapeless",
  "ingredients": [
    { "item": "minecraft:golden_apple" }
  ],
  "result": { "item": "radlink:test_food", "count": 1 }
}
```

RadLink creates a default shapeless recipe using one diamond for each custom item if no matching recipe exists yet. A matching short-format definition or vanilla recipe file takes precedence. The short-format source files and generated datapack recipes are included in multiplayer content synchronization.

### Custom commands

Define each command in its own JSON file in the world's datapack:

```
radlink/data/radlink/commands/<command_name>.json
```

The file name (without `.json`) becomes the command name. For example, `mycommand.json` adds `/mycommand`. The JSON `name` property is not used.

```json
{
  "permission_level": 2,
  "arguments": [
    {
      "name": "target",
      "type": "player"
    }
  ],
  "actions": [
    {
      "type": "chat_message",
      "say": "Command executed!"
    }
  ]
}
```

`permission_level` is optional and defaults to `0`. Level `2` restricts the command to operators and single-player worlds with cheats enabled. Currently, `player` is the supported argument type; it adds an optional player argument, for example `/mycommand Steve`. When supplied, that player is passed as the entity context to regular RadLink script actions.

`actions` can contain RadLink script action objects. The `chat_message` action shown above sends its `say` text to the command source. Run `/reload` or `/radlink reload` after changing command JSON files. These files are included in multiplayer content synchronization. Fabric registers the same JSON commands from the configured content directory when the server command tree is created and after a data-pack reload.

RadLink also provides `/radlink getDimension <player>`, which prints the selected online player's current dimension ID in chat. For example, `/radlink getDimension @s` reports the command sender's dimension; a player name or any selector that resolves to exactly one online player can be used. This built-in command requires permission level 2.

The built-in `/radlink privilege` commands are also available on Forge and Fabric: use `grant <player> <privilege>`, `revoke <player> <privilege>`, `list <player>`, or `clear <player>`. These commands require permission level 2 and update the player's stored RadLink privileges.

Use `/radlink validate` to check RadLink configuration JSON for malformed files, incorrect root/field types, unknown fields in item, block, armor, effect, and mob definitions, missing or duplicate definition IDs, invalid recipe structures, unrecognized script actions, and invalid function definitions or calls. Definition fields are checked against the same Java models used to load them. The command requires permission level 2 and reports up to 50 issues with their file and JSON path. On both Forge and Fabric, a player joining a world is shown the first five configuration issues; run `/radlink validate` to see up to 50 issues on demand.

### Custom items and item models

Define ordinary items, food, projectile items, and tools in the root `radlink/items.json` file as a JSON array. IDs are normalized to lowercase, and spaces become underscores; use simple IDs made of letters, digits, and underscores. An ID without a colon becomes `radlink:<id>`. To choose another registry namespace, write it before a colon, for example `my_mod:Crr` becomes `my_mod:crr`:

`maxStackSize` is optional and defaults to `64`. Add an `energy` object to give an item an energy buffer; energy items are automatically limited to a stack size of one. `energy.type` accepts `FE`, `RF`, or `AE` and defaults to `FE` for existing definitions.

```json
[
  {
    "id": "copper_token",
    "maxStackSize": 64
  }
]
```

For example, an item configured as an FE battery can store up to 100,000 FE, receive at most 1,000 FE per operation, and provide up to 500 FE per operation:

```json
{
  "id": "portable_battery",
  "name": "Portable Battery",
  "energy": {
    "type": "FE",
    "capacity": 100000,
    "maxReceive": 1000,
    "maxExtract": 500,
    "initialEnergy": 0
  }
}
```

The stored charge is saved with the item stack. `maxReceive` and `maxExtract` default to the full capacity; `initialEnergy` defaults to zero. On Forge, `FE` and `RF` expose `ForgeCapabilities.ENERGY`; `AE` uses RadLink's typed energy capability and converts at `1 AE = 4 RF`. On Fabric, energy items and blocks expose the bundled Team Reborn Energy API, with `AE` converted to its RF-compatible unit scale. This is built-in RadLink storage, not an Applied Energistics 2 network/API integration, charging GUI, or built-in generator. No additional mod is required to define or store any of these types.

Energy buffers use the same schema for blocks. For example, an AE cell with a capacity of 25,000 AE:

```json
{
  "id": "ae_cell",
  "energy": {
    "type": "AE",
    "capacity": 25000,
    "maxReceive": 100,
    "maxExtract": 100
  }
}
```

Code that uses RadLink's `RadlinkEnergyCapabilities.ENERGY` can read or transfer the configured unit through `RadlinkEnergyStorage`; that capability is available for all three types. FE/RF buffers additionally interoperate with Forge Energy consumers and generators.

For a namespaced item, its model and texture resources use that namespace too. For `"id": "my_mod:Crr"`, provide the texture at `radlink/assets/my_mod/textures/item/crr.png` and, if needed, the model at `radlink/assets/my_mod/models/item/crr.json`; the generated default model is created there when absent. A namespaced item can also be referenced by its full ID, such as `my_mod:crr`, in recipes and other item-ID fields.

The item icon is a Minecraft item model. Put its texture at `radlink/assets/radlink/textures/item/copper_token.png`. RadLink creates a generated item model at `radlink/assets/radlink/models/item/copper_token.json` if one does not already exist. That default model uses the matching texture when present, otherwise it uses the diamond texture. You can also set `"texture": "radlink:item/copper_token"` in the item definition; the value is a resource location, and `radlink:item/copper_token` refers to `assets/radlink/textures/item/copper_token.png`.

To customize the item model, create or edit `assets/radlink/models/item/<id>.json`. For example:

```json
{
  "parent": "minecraft:item/generated",
  "textures": {
    "layer0": "radlink:item/copper_token"
  }
}
```

This is the standard Minecraft item-model format; it supports normal item-model parents, display transforms, and overrides. RadLink only creates a default model when the file is absent, so a custom model is left in place.

Food fields (`item_type`, `nutrition`, `saturation`, `eat_duration`), tool fields (`tool_tier`, `hoe_block`, `hoe_replacement`), and item interaction scripts are described in [Script System Basics](#4-script-system-basics). A thrown item is configured with `"item_type": "projectile"`; on Forge and Fabric it uses the snowball projectile entity and runs its configured hit script on impact. Tools are configured with `"item_type": "hoe"`, `"pickaxe"`, `"shovel"`, `"axe"`, or `"sword"`; Fabric uses the same vanilla material tiers and configurable hoe block replacement as Forge. This JSON option does not define a separate projectile entity, flight animation, or independent projectile model. Its item icon/model is configured like any other item above.

### Custom blocks and block models

Define blocks in the root `radlink/blocks.json` file. Each entry creates both a block and its placeable item, both registered as `radlink:<id>`:

```json
[
  {
    "id": "copper_panel",
    "name": "copper_panel",
    "maxStackSize": 64,
    "hardness": 3.0,
    "resistance": 6.0,
    "directional": false,
    "emitsLight": true,
    "lightLevel": 12
  }
]
```

Supported block fields are `id`, `name`, `description`, `maxStackSize`, `hardness`, `resistance`, `directional`, `collision`, `emitsLight`, `lightLevel`, and `energy`. `description` adds one tooltip line to the block item and accepts a string or an array of text parts, concatenated without separators. Energy block descriptions support `${block.current_energy}` and `${block.energy_capacity}` to show the block item's stored amount and configured capacity in its energy unit; the stored amount is available on the item when charge is preserved with `keepOnBreak: true`. These `block.*` placeholders are block data, not entries from `variables.json`; other `${...}` placeholders continue through normal RadLink text resolution. `collision` controls whether entities collide with the block and defaults to `true` for regular blocks and `false` for crops. Set it to `false` to walk through a regular block or `true` to make a crop solid. Set `emitsLight` to `true` to enable block light, then set `lightLevel` from 0 to 15 (default 15); without `emitsLight: true`, the block does not emit light. Hardness and resistance control breaking and explosion resistance. A normal block uses the same texture on every face. RadLink creates a default cube model, blockstate file, and item model if the corresponding files do not exist. This creates a basic solid block that drops itself; `blocks.json` does not configure block inventories, special drop tables, sounds, or other block behavior. Use a `who: "block"` script in `global.json` for supported script behavior.

```json
{
  "id": "solid_fuel_generator",
  "description": ["${block.current_energy}", " / ", "${block.energy_capacity}"],
  "energy": {
    "type": "FE",
    "capacity": 100000,
    "keepOnBreak": true
  }
}
```

This displays, for example, `250 / 100000` on a charged generator item. Text arrays use the same `${...}` placeholder syntax as other RadLink text; there is no special `+` object syntax. The `block.*` values come from the block item's own energy data, not from `variables.json`; a tooltip on the block item cannot read the charge of a block that is still placed in the world. Fabric supports block descriptions, resolves these energy placeholders using the configured energy units, and passes remaining text through the shared client placeholder resolver.

Set `energy` on a non-crop block to give it a persistent typed energy buffer. The same fields and defaults as item energy apply:

```json
{
  "id": "solid_fuel_generator",
  "name": "Solid Fuel Generator",
  "directional": true,
  "hardness": 3.0,
  "resistance": 6.0,
  "energy": {
    "type": "FE",
    "capacity": 100000,
    "maxReceive": 1000,
    "maxExtract": 500,
    "initialEnergy": 0,
    "keepOnBreak": true,
    "inputSide": ["front", "up"],
    "outputSide": ["back", "down"]
  }
}
```

The stored amount survives world saves. `maxReceive` and `maxExtract` are per-operation limits, and may be set to `0` to disable charging or discharging. `inputSide` limits charging and `outputSide` independently limits extraction; each accepts one side as a string or multiple sides as an array of strings: `front`, `back`, `left`, `right`, `up`, and `down`. Relative horizontal sides use the block's `FACING` and require `"directional": true`; `up` and `down` are absolute. Omitting either field leaves that operation available from every face; listing all six sides has the same effect. An empty array disallows that operation from every face. Set `keepOnBreak` to `true` to preserve the current charge in the dropped block item; placing that item restores the charge. The charged block item is limited to a stack size of one and exposes the same energy capability while it is an item. If omitted or `false`, breaking the block drops it without preserving its charge. FE/RF buffers expose `ForgeCapabilities.ENERGY`; AE buffers expose only RadLink's typed capability. The AE:RF conversion is 1:4; RF and FE are 1:1. On Fabric, energy-enabled blocks expose the bundled Team Reborn Energy API; AE values are converted using the same 1:4 ratio. Fabric supports `keepOnBreak` for energy-enabled blocks, but energy-enabled items are not ported yet. This provides storage, not an automatic generator, consumer, or GUI. Crops cannot have energy storage.

Growing crops can also be defined in `blocks.json` with `"type": "crop"` and a `harvestItem`. Crops use vanilla random growth and lighting behavior. `plantOn` selects the block the crop is planted on; it defaults to `minecraft:farmland`, and an unqualified block ID is interpreted in the `minecraft` namespace. `stages` controls the number of growth stages from 1 to 8 (default 8), `bonemeal` enables or disables bone-meal growth (default `true`), and `mobsCanTrample` controls whether mobs can trample the farmland beneath the crop (default `true`). The crop's own item (`radlink:<id>`) is its seed and can be replanted. A mature crop drops one configured harvest item, and breaking any age drops one seed. `harvestItem` accepts a namespaced item ID such as `minecraft:carrot`; an unqualified ID is interpreted as `radlink:<id>`.

The optional `size` object sets the real occupied block dimensions: `x`, `y`, and `z` each range from 1 to 4, defaulting to 1. For example, `{"x": 1, "y": 2, "z": 1}` makes a two-block-tall crop, while `{"x": 2, "y": 2, "z": 2}` occupies a 2×2×2 block volume. The whole volume must be clear when planting; breaking any part removes the entire crop, and drops are only produced once. Multi-block crops render each occupied cell using the same stage texture.

```json
[
  {
    "id": "blueberry",
    "name": "blueberry",
    "type": "crop",
    "harvestItem": "minecraft:sweet_berries",
    "plantOn": "minecraft:farmland",
    "stages": 5,
    "bonemeal": false,
    "mobsCanTrample": false,
    "collision": false,
    "size": { "x": 1, "y": 2, "z": 1 },
    "maxStackSize": 64,
    "hardness": 0.0,
    "resistance": 0.0,
    "directional": false
  }
]
```

Provide one transparent stage texture per stage at `radlink/assets/radlink/textures/block/blueberry_stage0.png` through `blueberry_stage4.png` for the five-stage example. RadLink generates the crop models, age/part blockstates, seed item model, and a default loot table. Existing custom files are preserved; generated blockstates and loot tables from older RadLink versions are upgraded to include the new part property. Edit or remove generated files if you want to replace the defaults.

For the example above, the default texture path is:

```
radlink/assets/radlink/textures/block/copper_panel.png
```

The generated block model is `assets/radlink/models/block/copper_panel.json`, the blockstate is `assets/radlink/blockstates/copper_panel.json`, and the block's inventory model is `assets/radlink/models/item/copper_panel.json`. These are standard Minecraft resource-pack JSON files. To use a custom block model, put its model JSON in `models/block/` and point the blockstate variant at it. To change how the placed block looks versus its inventory item, edit the blockstate and item model separately.

For a simple cube, the three files can look like this:

`assets/radlink/models/block/copper_panel.json`

```json
{
  "parent": "minecraft:block/cube_all",
  "textures": {
    "all": "radlink:block/copper_panel"
  }
}
```

`assets/radlink/blockstates/copper_panel.json`

```json
{
  "variants": {
    "": { "model": "radlink:block/copper_panel" }
  }
}
```

`assets/radlink/models/item/copper_panel.json`

```json
{
  "parent": "radlink:block/copper_panel"
}
```

The names in `blockstates` and model `parent` values are resource locations without `.json`; texture references also omit `.png`. Models exported from Blockbench must use the Minecraft Java block/item model format. Put the exported model JSON in `models/block/` (or `models/item/` for an item), put its PNG texture under `textures/`, and update the blockstate or item model to reference it.

Set `"directional": true` for a block that faces north, south, east, or west when placed. Its default model uses these four textures (up and down both use the top texture):

```
assets/radlink/textures/block/copper_panel_front.png
assets/radlink/textures/block/copper_panel_back.png
assets/radlink/textures/block/copper_panel_side.png
assets/radlink/textures/block/copper_panel_top.png
```

RadLink generates the matching cube model and horizontal-facing blockstate when those files are absent. If you provide your own model or blockstate, it must include the facing variants required by the directional block.

Custom mobs have their own top-level guide in [Section 9](#9-creating-custom-mobs).

### Custom potion effects

Define effects in the root `radlink/effects.json` file. Each entry registers a potion effect identified as `radlink:<id>`:

```json
[
  {
    "id": "antidote_boost",
    "name": "Antidote Boost",
    "color": "#55CC88",
    "isBad": false
  }
]
```

`color` is a hexadecimal color used by the effect, with or without a leading `#`; `isBad` selects the harmful (`true`) or beneficial (`false`) category. Add its visible name to `assets/radlink/lang/en_us.json` as `"effect.radlink.antidote_boost": "Antidote Boost"`. The effect can be applied by the script `effect` action with `"id": "radlink:antidote_boost"`. Definitions currently set the effect's category and color only; they do not let JSON add custom ticking, damage, or other effect behavior.

### Names, textures, and reloading

Custom item and armor definitions may use `name` as a display name; it supports runtime placeholders such as `${player}` and `${x}`. If omitted, the normal Minecraft translation key is used. Static block names continue to use translation keys, so add translations to `assets/radlink/lang/en_us.json` (or another locale), for example:

```json
{
  "item.radlink.copper_token": "Copper Token",
  "block.radlink.copper_panel": "Copper Panel"
}
```

For blocks, the translation key uses the block definition's `name` value; for items without an explicit `name`, it uses the item ID. A block `name` containing a placeholder is rendered as dynamic text instead of a translation key.

All paths above are relative to the world's `radlink/` folder. Use PNG textures and lowercase file names. RadLink preserves existing model and blockstate files rather than regenerating them, so edit or remove a generated file if you want to replace its contents. New items and blocks are registered during game startup: restart Minecraft (and reconnect after the server's content-sync restart notice) after changing definitions. Resource-only changes can be reloaded with Minecraft's resource reload, but a full restart is the safest way to verify them. These files are included in multiplayer content synchronization.

## Custom armor (`items.json` or `armor_item.json`)

Add armor definitions to `items.json` alongside regular items by specifying `slot`; existing definitions in `armor_item.json` continue to work. The `slot` field supports `head`/`helmet`, `chest`/`chestplate`, `legs`/`leggings`, and `feet`/`boots` for wearable player armor. Set `durability` to the exact number of uses before the armor breaks and `defense` to the number of armor points it grants. If `defense` is omitted, the selected material's default is used. Use `horse` (also `horse_armor`) for horse armor; set its separate `protection` value and texture.

```json
[
  {
    "id": "custom_helmet",
    "name": "Custom Helmet",
    "maxStackSize": 1,
    "slot": "head",
    "material": "iron",
    "durability": 250,
    "defense": 3,
    "texture": "radlink:item/custom_helmet"
  },
  {
    "id": "custom_chestplate",
    "name": "Custom Chestplate",
    "maxStackSize": 1,
    "slot": "chest",
    "material": "iron",
    "durability": 250,
    "defense": 8,
    "texture": "radlink:item/custom_chestplate"
  },
  {
    "id": "custom_leggings",
    "name": "Custom Leggings",
    "maxStackSize": 1,
    "slot": "legs",
    "material": "iron",
    "durability": 250,
    "defense": 6,
    "texture": "radlink:item/custom_leggings"
  },
  {
    "id": "custom_boots",
    "name": "Custom Boots",
    "maxStackSize": 1,
    "slot": "feet",
    "material": "iron",
    "durability": 250,
    "defense": 3,
    "texture": "radlink:item/custom_boots"
  },
  {
    "id": "custom_horse_armor",
    "name": "Custom Horse Armor",
    "maxStackSize": 1,
    "slot": "horse",
    "protection": 11,
    "texture": "radlink:item/custom_horse_armor",
    "horseTexture": "radlink:textures/entity/horse/armor/custom_horse_armor.png"
  }
]
```

`texture` is the inventory icon. For player armor, provide armor layer textures in `assets/radlink/textures/models/armor/` using the armor texture name plus `_layer_1.png` and, for leggings, `_layer_2.png`. For horse armor, `horseTexture` is the horse's armor texture; if omitted, it defaults to `assets/radlink/textures/entity/horse/armor/<id>.png`.

Fabric supports these definitions from both `armor_item.json` and `items.json`; player armor uses the regular helmet/chest/legs/boots slots, and horse armor uses the horse slot. Custom armor is registered at startup, so restart Minecraft after changing its definition or assets.

---

## 2. Mod Configuration (`radlink-client.toml`)

Located in `.minecraft/config/radlink-client.toml`. Main parameters:

| Parameter | Values | Description |
|-----------|--------|-------------|
| `isMenuChange` | `true` / `false` | Must be `true` to enable the custom main-menu background and button changes. `false` leaves the vanilla menu unchanged. |
| `serverOrWorldName` | `""`, world name, or server address | Selects where the client loads `menu_background.json` and which server's content cache to use. The cache is keyed by host/IP, not port. If empty, the mod searches for the latest world save. |

Saving these settings in RadLink's in-game configuration screen reloads client resources and custom GUIs immediately. This refreshes the in-game overlay and reinitializes the title screen; it does not reload the connected server's datapack.

*Example:*
```toml
isMenuChange = true
serverOrWorldName = "RadLink.enderman.cloud"
```

For multiplayer synchronization, install the same RadLink version on the client and the Forge server, put definitions/assets under the active server world's `radlink/` folder, and set `serverOrWorldName` to the server's IP/host. The port may be omitted; this is recommended for worlds opened to LAN because Minecraft assigns a new port each time. The server world folder is selected from `server.properties` (`level-name`, default `world`). No HTTP server, extra port, or separate URL is used: files travel over the existing Forge connection. Servers on the same host share one cache, which is updated when content changes.

On the first connection, RadLink compares the server content with the local cache and downloads changed files before Forge synchronizes item/block/effect registries. It then disconnects with a restart notice. Fully close and relaunch Minecraft, then reconnect; simply rejoining without restarting does not register new content. If the cache already matches, RadLink checks that every item ID defined by the server is present in the client's item registry; if any are missing, the connection is rejected before the world loads. RadLink also stops world loading if the save contains missing `radlink:` registry entries, protecting the save from Forge removing those entries. Set `serverOrWorldName` to the matching world folder or server address, restart Minecraft, and try again. The client stores each snapshot as a single-line Base64 `.radlinkcache` file in `.minecraft/radlink/cache`. The compressed contents are encrypted with AES-GCM; a random local key is generated in `.minecraft/config/radlink-cache.key`. This prevents casual viewing, but is not protection against someone who can inspect the client and its local key. At most three cache files are retained globally; the oldest unused cache is removed when a new one is added. At startup, RadLink temporarily decrypts the selected cache to a ZIP file for Minecraft's resource loader and removes that temporary file when Minecraft exits. A transfer is limited to 1,024 files, 32 MiB per file, and 64 MiB total.

---

## 3. Main Menu Customization (`menu_background.json`)

Allows changing the background (including frame-by-frame animation), modifying button positions and textures, hiding them, or adding new custom buttons. After editing this file or its textures, run `/radlink reload` to refresh the in-game overlay immediately; main-menu changes are applied the next time the title screen is opened. In multiplayer, this reloads files already present in the client's selected content folder; server content synchronization still occurs during connection.

### Structure
```json
{
    "fps": 20,
    "frames": [
        "bg_0.png",
        "bg_1.png",
        "bg_2.png"
    ],

    "buttons": {
        "singleplayer": {
            "x": 20, "y": 80,
            "width": 180, "height": 30,
            "frames": ["btn_single_0.png", "btn_single_1.png"],
            "hover_frames": ["btn_single_hover_0.png", "btn_single_hover_1.png"],
            "fps": 12
        },
        "multiplayer": {
            "x": 20, "y": 120,
            "width": 180, "height": 30
        },
        "language": {
            "use": "No"
        },
        "accessibility": {
            "use": "No"
        },
        "realms": {
            "use": "No"
        }
    },

    "custom_buttons": [
        {
            "text": "Mod Guide",
            "x": 20, "y": 200,
            "width": 180, "height": 20,
            "url": "https://wiki.example.com",
            "use": "Yes"
        }
    ]
}
```

Buttons can be animated with `frames` and, optionally, a separate `hover_frames` animation. The button's `fps` controls both animations and overrides the top-level background `fps`; if omitted, it uses the background FPS (10 by default). This works for both standard and custom buttons. When a button uses a texture or animation frames, its text is hidden by default; set `"showText": true` to draw the text over the image. Button frame filenames are also searched in `assets/radlink/textures/gui/` inside the selected world's `radlink` folder.

Custom button labels can use the same text-part arrays shown below. To group several labels under one link, add a `unite` array to a `custom_buttons` entry; each object with `text` becomes a label, and a group `url` (or a URL-only member) is applied to those labels. Text objects can specify their own `x` and `y` positions. For text-only grouped labels without an explicit `width`, these coordinates anchor the text's top-left corner directly; the text is not centered inside an invisible button. Its clickable area fits the text and keeps the configured alignment when the menu viewport is resized.

### In-game text overlays

Text fields accept either a string or an array of parts; array parts are concatenated without separators. This works for HUD `in_game` text, custom menu button labels, script `say` messages, and item lore. In an array, `{"RemSym": N}` removes `N` Unicode code points: place it after text to trim the end, or before text to trim the beginning. Variable placeholders are resolved before trimming where that text type supports variables. Lore arrays can also retain their existing color/italic formatting objects.

```json
{
  "in_game": [
    { "x": 5, "y": 225, "text": ["${life}", {"RemSym": 2}] },
    { "x": 5, "y": 200, "text": [{"RemSym": 2}, "${money}"] }
  ]
}
```

The menu background texture is stretched to fill the current menu viewport using the image's actual dimensions. Button `x`, `y`, `width`, and `height` values are scaled to fit the current viewport while preserving their proportions, and the title screen is reinitialized when the window size changes (including switching between fullscreen and windowed mode). `referenceGuiScale` is the GUI scale used when laying out the values against a 1920×1080 reference resolution; it defaults to `3`, so a layout authored at GUI scale 3 retains its original coordinates and sizes at 1920×1080.

### Standard button keys in `buttons`
* `singleplayer` - Single Player
* `multiplayer` - Multi Player
* `mods` - Mods
* `options` - Options
* `quit` - Quit Game
* `language` - Language Selection / Globe Icon
* `accessibility` - Accessibility Settings / Human Icon
* `realms` - Minecraft Realms

The `accessibility` key also controls Minecraft's vanilla accessibility button, including the `narrator.button.accessibility` translation key used by Minecraft 1.20.1, so it can be hidden or customized using the same options.

### Parameter `use`
Accepts `"No"`, `"false"` or `"0"` to completely hide the button.

---

## 4. Script System Basics

RadLink scripts are JSON arrays of script definitions. Each definition has:

| Key | Type |Description |
|-----|------|-------------|
| `id` | `string` |Unique identifier for the script/item/block |
| `name` | `string` |Display name |
| `maxStackSize` | `int` |Maximum stack size (for items) |
| `item_type` | `string` |Optional item behavior type. Use `"food"` for edible items, `"projectile"` for throwables, or `"hoe"` / `"pickaxe"` / `"shovel"` / `"axe"` / `"sword"` for tools; if omitted, it is a normal item. |
| `tool_tier` | `string` |(Tools) Material tier: `wood`, `stone`, `iron`, `gold`, `diamond`, `netherite`. Defaults to `stone`. |
| `hoe_block` | `string` |(Hoe only) Block the hoe converts, e.g. `"minecraft:dirt"`. Defaults to `minecraft:dirt`. |
| `hoe_replacement` | `string` |(Hoe only) Block the hoe places, e.g. `"minecraft:farmland"`. Defaults to `minecraft:farmland`. |
| `nutrition` | `int` |Food hunger points restored; defaults to `4` for food items. |
| `saturation` | `number` |Food saturation modifier; defaults to `0.3` for food items. |
| `eat_duration` | `int` or `string` |Time required to eat the food. Can be a plain number (ticks), or a string with a unit suffix: `"5s"` for seconds, `"1m"` or `"1min"` for minutes, `"100t"` for ticks. Defaults to `32` ticks. Must be positive.|
| `trigger` | `string` |Item interaction that starts the script; see the supported trigger list below |
| `if` | `object` |**Main condition block**. Checked at the beginning of event processing, or at projectile impact for projectile items. |
| `then` | `array` or `object` |**Actions**. Executed if the `if` condition is met. |

Fabric applies `eat_duration` to food items using the same tick/time-unit syntax as Forge. Dynamic placeholders in custom item, tool, projectile, player-armor, and horse-armor names and lore use RadLink's shared client text resolver; player-specific placeholders refer to the client player viewing the item.

### Item interaction triggers

Put a `trigger` on an item definition in `items.json`. A matching item script in `global.json` can use the same trigger. Trigger names are case-insensitive; each definition supports one trigger.

| Trigger | When it runs |
|---------|--------------|
| `right_click` | Use the held item in the air, or right-click a block/entity |
| `left_click` | Left-click a block or attack an entity with the held item; left-clicking air is not sent to the server by Minecraft |
| `right_click_block` | Right-click a block with the held item |
| `left_click_block` | Start a left-click interaction with a block (not necessarily a completed block break) |
| `attack_entity` | Attack an entity with the main-hand item |
| `interact_entity` | Right-click an entity with the held item |
| `eated` | Finish eating a food item (runs after the food is consumed) |
| `throw` | Drop the item from the inventory (runs when the item is thrown on the ground) |
| `onTakeDamage` | Runs when the player holding the item takes damage |
| `onAttack` | Runs when the player attacks an entity while holding the item |

Interactions are processed on the server. Forge dispatches item interactions through Forge events; Fabric uses Fabric callbacks and mixin hooks for events without a public callback. Block/entity triggers use the clicked target's block position for script actions; `right_click`, `eated`, and `onTakeDamage` use the player's position. The item in the event's hand (or the consumed stack for `eated`) is used to find the matching definition.

Fabric also runs scripted mob paths and delayed return teleports through the shared server-tick controllers. `grant_privilege` and `revoke_privilege` persist the same `player_privileges` entries as Forge and apply the `stealth`/`hidden` effects to online players and again when they join.

Script text and commands can read item registry IDs from the triggering player: `${main_hand_item}` (or `${held_item}`) and `${off_hand_item}` read the current main/off hand, while `${player:Steve.main_hand_item}` and `${player:Steve.off_hand_item}` read an online player's hands by name. `${trigger_item}` is the ID of the item that started the current item trigger. For the `throw` trigger, `${dropped_item}` is the ID of the stack that was dropped; it remains available to actions after a `wait` as well. IDs include their namespace (for example, `minecraft:diamond`), and an empty hand resolves to `minecraft:air`.

```json
{
  "id": "minecraft:diamond",
  "trigger": "throw",
  "then": [
    { "say": "Dropped ${dropped_item}; main hand now has ${main_hand_item}" }
  ]
}
```

```json
[
  {
    "id": "scanner",
    "name": "Scanner",
    "maxStackSize": 1,
    "trigger": "right_click_block",
    "then": [
      { "say": { "text": "Scanned block at the position you clicked." } },
      { "sound": { "id": "minecraft:block.note_block.pling", "volume": 1.0, "pitch": 1.0 } }
    ]
  }
]
```

To check for an entity at one or more positions relative to the clicked block, use `entity.on: "coordinates"` with `relCoordinates` in a nested `If`:

```json
{
  "id": "summon_on_bone_block_with_entity",
  "name": "Bone Block Summoner",
  "maxStackSize": 1,
  "trigger": "right_click_block",
  "if": {
    "block": {
      "==": "minecraft:bone_block",
      "get": ["coordinates"]
    }
  },
  "then": [
    {
      "If": {
        "entity": {
          "on": "coordinates",
          "type": { "!=": "radlink:wooden_chicken" },
          "relCoordinates": [
            {
              "x": { "~": "0" },
              "y": { "~": "1" },
              "z": { "~": "0" }
            }
          ]
        }
      },
      "Then": [
        { "summon": { "type": "radlink:wooden_chicken" } }
      ]
    }
  ]
}
```

The clicked block position is the origin for each entry in `relCoordinates`; each entry must define `x`, `y`, and `z`. In this example, the condition checks the block one above the clicked bone block, not whether an entity is standing on the bone block itself. The entity that triggered the script is excluded from this search, so a player standing there cannot satisfy the condition by itself. Coordinates accept relative values such as `{ "~": "1" }` and absolute numeric values. `type` accepts an entity ID, an array of IDs, or `==` / `!=` selectors, so it can match or exclude any entity type without a hard-coded list. A negative-only selector such as `"type": { "!=": "minecraft:chicken" }` also passes when no other entity occupies the checked position; a matching excluded entity alone does not pass. If `relCoordinates` is omitted, `entity.on: "coordinates"` keeps the legacy behavior of checking for a mob standing on the clicked block. Replace the IDs with the block and entity types you want to use.

Food items use Minecraft's normal eating behavior. Add `"item_type": "food"` to make a custom item edible; optional `nutrition` and `saturation` values control how much hunger and saturation it restores, and `eat_duration` sets the eating time - it accepts plain numbers (ticks), or strings with units like `"3s"` (seconds), `"1m"` (minutes), or `"60t"` (ticks). The `eated` trigger runs once the eating finishes, not when the player starts holding right-click. Fabric uses the same duration parser and defaults to Minecraft's normal 32 ticks when `eat_duration` is omitted:

```json
{
  "id": "test_food",
  "name": "Test Food",
  "maxStackSize": 1,
  "item_type": "food",
  "nutrition": 6,
  "saturation": 0.8,
  "eat_duration": 60,
  "trigger": "eated",
  "then": [
    { "say": { "text": "Food eaten!" } }
  ]
}
```

Projectile items use right-click to launch one copy of their own item stack using the snowball projectile entity and throw sound. One item is consumed per throw, except in creative mode. They do not inherit snowball's built-in damage; actions only run after impact, and entities are damaged only when a `damage` action explicitly targets them. For projectile items, `trigger: "right_click"` identifies the script to run at impact; the script does not run when the projectile is launched. The item icon/model uses the normal item-model files documented above; the JSON definition does not provide a separate projectile entity model or animation:

```json
{
  "id": "test_projectile",
  "name": "Test Projectile",
  "maxStackSize": 64,
  "item_type": "projectile",
  "trigger": "right_click",
  "if": {
    "who": "any",
    "any": { "==": "was_hit" }
  },
  "then": [
    {
      "case": [
        {
          "If": {
            "was_hit": {
              "who": "entity",
              "entity": { "==": ["minecraft:zombie", "minecraft:skeleton"] }
            }
          },
          "Then": { "damage": 5.0 }
        },
        {
          "If": {
            "was_hit": {
              "who": "block",
              "block": { "==": "minecraft:diamond_block" }
            }
          },
          "Then": {
            "say": { "text": "Hit a diamond block!" }
          }
        }
      ]
    }
  ]
}
```

For a projectile's `if` and a nested `was_hit` condition, `who` accepts `"any"` (an entity or block), `"entity"`, or `"block"`. Add the matching `entity` or `block` selector to restrict the hit target. Selectors accept `"any"`, a resource ID such as `"minecraft:diamond_block"` / `"minecraft:blaze"`, an array of IDs, or an object using `==` / `!=`. The action context is the hit entity or block position, so `damage` affects only the entity actually hit.

### Custom Tools

Create custom tools by setting `item_type` to one of the supported tool types. Each tool inherits the standard Minecraft behavior for its type (mining speed bonuses, attack damage, etc.) based on the specified `tool_tier`.

**Supported tool types:**

| `item_type` | Tool class | Description |
|-------------|------------|-------------|
| `hoe` | HoeItem | Converts blocks (default: dirt -> farmland)|
| `pickaxe` | PickaxeItem | Mines stone-type blocks |
| `shovel` | ShovelItem | Digs dirt, sand, gravel |
| `axe` | AxeItem | Chops wood and strips logs |
| `sword` | SwordItem | Melee weapon with bonus damage |

**Tool parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| `tool_tier` | `string` | Material tier: `wood`, `stone`, `iron`, `gold`, `diamond`, `netherite`. Defaults to `stone`. |
| `tool_attack_damage` | `number` | NeoForge: damage modifier added to the selected tier's attack damage. Defaults to the RadLink tool-type value. |
| `tool_speed` | `number` | NeoForge: Minecraft attack-speed modifier. Defaults to the RadLink tool-type value. |
| `hoe_block` | `string` | (Hoe only) Block the hoe processes. Defaults to `minecraft:dirt`. |
| `hoe_replacement` | `string` | (Hoe only) Block placed after processing. Defaults to `minecraft:farmland`. |

**Tool examples:**

```json
[
  {
    "id": "custom_pickaxe",
    "name": "Custom Pickaxe",
    "maxStackSize": 1,
    "item_type": "pickaxe",
    "tool_tier": "diamond"
  },
  {
    "id": "custom_hoe",
    "name": "Custom Hoe",
    "maxStackSize": 1,
    "item_type": "hoe",
    "tool_tier": "iron",
    "hoe_block": "minecraft:dirt",
    "hoe_replacement": "minecraft:farmland"
  },
  {
    "id": "custom_sword",
    "name": "Custom Sword",
    "maxStackSize": 1,
    "item_type": "sword",
    "tool_tier": "netherite"
  },
  {
    "id": "custom_axe",
    "name": "Custom Axe",
    "maxStackSize": 1,
    "item_type": "axe",
    "tool_tier": "iron"
  },
  {
    "id": "custom_shovel",
    "name": "Custom Shovel",
    "maxStackSize": 1,
    "item_type": "shovel",
    "tool_tier": "diamond"
  }
]
```

Tools work with all standard item triggers (`right_click`, `right_click_block`, `attack_entity`, etc.). A hoe converts the specified block to its replacement when right-clicked, consuming 1 durability per use. Other tools behave like their vanilla counterparts with the specified tier determining mining speed, durability, and attack damage.

If `item_type` is absent, RadLink creates a regular item; without a `trigger`, it has no scripted behavior. Supported non-empty `item_type` values are `"food"`, `"projectile"`, `"hoe"`, `"pickaxe"`, `"shovel"`, `"axe"`, and `"sword"`; any other value is rejected with an error rather than silently creating a different item.

`right_click` includes item use in the air, on blocks, and on entities. Use `right_click_block` or `interact_entity` when the script should run only for that target type. A click trigger represents an interaction attempt, not necessarily a successful block break or entity attack.

### How triggers and scripts work

1. On startup, `Radlink` reads `items.json`, `blocks.json`, `armor_item.json`, and `effects.json` from the selected world's `radlink` directory and registers the custom content. Item definitions are therefore read when content is registered; restart the game/world after changing what items exist.
2. `ItemUseHandler` listens to Forge's server-side interaction events, identifies the held item, and loads the matching item/global script definition. `global.json` and item scripts are checked separately, so both can run for the same interaction if both definitions match.
3. The script's `trigger` must match the event. Its top-level `if` condition is checked next; only then does `ScriptEngine` execute `then` actions. The same script engine is also used by global tick/death scripts and JSON-defined commands.
4. `WorldTickHandler` and `PlayerDeathHandler` provide the existing global world and death script paths. `ClientMenuHandler` and `ClientAnimationHandler` handle client-only menu customization and screen overlays; they do not run server gameplay scripts.

To add another server-side item trigger, register a Forge event subscriber in `ItemUseHandler`, pass the event's player, hand's `ItemStack`, and context position to `dispatch`, then document the new exact trigger string in the table above. Client-only input (such as a left click into empty air or a key press) needs a client-to-server network message before it can safely run gameplay actions.

### `if` vs `If`

| | `if` (lowercase) | `If` (capital I) |
|---|------------------|--------------------------|
| **When checked** | At the **beginning** of event processing | **Inside** the action list (dynamically) |
| **Purpose** | Global gate - decides if the script runs at all | Branching logic inside `then` - similar to if-then-else |
| **Typical use** | Checking entity type, block state, item in hand | Checking variable values during action execution |

Character case is crucial in JSON scripts!

---

## 5. Conditions (`if` / `If`)

Conditions are checked inside `checkConditions()` (main `if`) and `checkNestedCondition()` (nested `If`).

### Periodic world-time events

Use `"who": "time"` with `timeCycles.every` in `global.json` to run a script every set number of in-game days. The first run happens when the world reaches that day count (day 25, then day 50, 75, and so on for an interval of 25). It runs once per matching day and is saved in `variables.json`, so repeated world ticks, dimensions, and server restarts do not repeat it that day.

```json
{
  "if": {
    "who": "time",
    "timeCycles": {
      "every": ["25", "days"]
    }
  },
  "then": [
    {
      "say": "Warning! A sharp deterioration in air quality is expected in the next 24 hours. Wearing respiratory protection is recommended."
    }
  ]
}
```

`every` must contain a positive whole number and the unit `"day"` or `"days"`. For other time conditions, the existing `timeCycles.now` form (for example `"isNewDay"`) remains available. The `say` action accepts either a plain string or the existing `{ "text": "..." }` object.

### Area Zones (`on_enter` / `on_leave`)

Use `"who": "area"` in `global.json` to trigger scripts when an entity enters or leaves a rectangular region (AABB box). The zone is defined by six coordinates: `min_x`, `min_y`, `min_z`, `max_x`, `max_y`, `max_z`. The engine automatically swaps min/max values if they are inverted, so you can specify the corners in any order.

```json
{
  "if": {
    "who": "area",
    "min_x": -10,
    "min_y": 60,
    "min_z": -10,
    "max_x": 10,
    "max_y": 80,
    "max_z": 10,
    "entity": "player"
  },
  "then": {
    "on_enter": [
      { "say": { "text": "You entered the danger zone!" } },
      { "effect": { "add": "speed", "duration": 100 } }
    ],
    "on_leave": [
      { "say": { "text": "You left the danger zone." } },
      { "effect": { "remove": "speed" } }
    ]
  }
}
```

**Area zone parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| `who` | `string` | Must be `"area"` |
| `min_x`, `min_y`, `min_z` | `number` | Minimum corner of the AABB box (world coordinates) |
| `max_x`, `max_y`, `max_z` | `number` | Maximum corner of the AABB box (world coordinates) |
| `entity` | `string` | Which entities to track: `"player"` (default), `"any"` / `"all"` (every entity), or a specific entity type ID like `"minecraft:zombie"` |

**Action blocks:**

| Key | When it fires |
|-----|---------------|
| `on_enter` | Executed once when the entity **enters** the zone |
| `on_leave` | Executed once when the entity **leaves** the zone |
| `then` | Fallback - used as `on_enter` if `on_enter` is not present |

The engine tracks each entity-zone pair internally, so the trigger fires only on the transition (entering or leaving), not every tick while inside the zone. You can define multiple independent zones in `global.json`; each zone is identified by its coordinates.

You can also combine area zones with other conditions. For example, adding a `calc` or `query` condition inside the same `if` block will further filter when the zone trigger fires.

### Armor Equip/Unequip (`equip` / `unequip`)

Use the top-level `"trigger": "equip"` or `"trigger": "unequip"` field in `global.json` to run a script when a living entity equips or removes matching armor. This works for players, horses, and any other mob that can wear armor. Put optional entity and item filters inside `if`.

```json
[
  {
    "id": "netherite_chestplate_equipped",
    "trigger": "equip",
    "if": {
      "entity": "player",
      "item": "minecraft:netherite_chestplate"
    },
    "then": [
      { "say": { "text": "Netherite chestplate equipped! You are now well protected." } },
      { "effect": { "add": "strength", "duration": 200 } }
    ]
  },
  {
    "id": "netherite_chestplate_unequipped",
    "trigger": "unequip",
    "if": {
      "entity": "player",
      "item": "minecraft:netherite_chestplate"
    },
    "then": [
      { "say": { "text": "Netherite chestplate removed." } },
      { "effect": { "remove": "strength" } }
    ]
  }
]
```

**Equip trigger parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| Top-level `trigger` | `string` | Must be `"equip"` or `"unequip"` |
| `entity` | `string` | Which entities to track: `"player"` (default), `"any"` / `"all"` (every living entity), or a specific entity type ID like `"minecraft:horse"` |
| `item` | `string` | (Optional) Filter by a specific item ID, e.g. `"minecraft:iron_boots"` or `"radlink:custom_armor"`. If omitted, any armor change triggers the event |

The engine tracks each entity's armor state internally, so each trigger fires only on its transition, not every tick while the armor is worn. For compatibility, the older `if.who: "equip"` format with `then.equip` and `then.unequip` actions is still accepted; new scripts should use top-level triggers.

For horses, use `"entity": "horse"` to detect when horse armor is put on or taken off. The `item` filter lets you target specific armor types, such as `"minecraft:golden_horse_armor"`.

### Damage and Attack (`onTakeDamage` / `onAttack`)

Use `"who": "damage"` in `global.json` to trigger scripts when a living entity takes damage or attacks another entity. This works for players, mobs, and any other living entity.

```json
{
  "if": {
    "who": "damage",
    "entity": "player"
  },
  "then": {
    "onTakeDamage": [
      { "say": { "text": "You took damage! Be careful!" } },
      { "effect": { "add": "regeneration", "duration": 100 } }
    ],
    "onAttack": [
      { "say": { "text": "You attacked an enemy!" } },
      { "effect": { "add": "strength", "duration": 200 } }
    ]
  }
}
```

**Damage trigger parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| `who` | `string` | Must be `"damage"` |
| `entity` | `string` | Which entities to track: `"player"` (default), `"any"` / `"all"` (every living entity), or a specific entity type ID like `"minecraft:zombie"` |

**Action blocks:**

| Key | When it fires |
|-----|---------------|
| `onTakeDamage` | Executed when the entity **takes damage** (health decreases) |
| `onAttack` | Executed when the entity **attacks** another entity (within 20 ticks of the attack) |

The engine tracks each entity's health internally to detect when damage is taken. The `onAttack` trigger uses Minecraft's built-in attack tracking (`getLastHurtByMob`) and fires within 20 ticks (1 second) after an attack occurs. You can define multiple independent damage scripts in `global.json`; each script is identified by its ID.

For mobs, use `"entity": "zombie"` or any other entity type to detect when they take damage or attack players.

### Player Join/Leave (`join` / `leave`)

Use the top-level `"trigger": "join"` or `"trigger": "leave"` field in `global.json` to run a script when a player joins or leaves the server. Put optional player filters inside `if`. The player's name, UUID, and position are available through the standard entity-based placeholders.

```json
[
  {
    "trigger": "join",
    "if": {},
    "then": [
      { "say": { "text": "Welcome, ${player}!" } },
      { "effect": { "add": "speed", "duration": 100 } },
      { "give": { "item": "minecraft:diamond", "count": 1 } }
    ]
  },
  {
    "trigger": "leave",
    "if": {},
    "then": [
      { "say": { "text": "Goodbye, ${player}!" } },
      { "title": { "text": "See you soon!" } }
    ]
  }
]
```

**Join/Leave trigger parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| Top-level `trigger` | `string` | Must be `"join"` or `"leave"` |
| `entity` | `string` | (Optional) Filter by player name or UUID to trigger only for a specific player |

**Available placeholders:**

| Placeholder | Description |
|-------------|-------------|
| `${player}` | The joining/leaving player's name |
| `${entity_x}`, `${entity_y}`, `${entity_z}` | The player's block position |

The join trigger fires when the player fully connects to the server. The leave trigger fires when the player disconnects. Both triggers pass the player as the entity, so all entity-based conditions and actions work normally. For compatibility, existing scripts using `if.who` with `join` or `leave` still work; new scripts should use the top-level `trigger` field.

### Player Dimension Change (`dimension_change`)

Use the top-level `"trigger": "dimension_change"` in `global.json` to run a script after a player changes dimensions. The player is the action entity, and actions run in the destination dimension. The optional `from_dimension` and `to_dimension` filters match the source and destination dimension IDs; `dimension` is a shorthand filter for the destination.

```json
[
  {
    "trigger": "dimension_change",
    "if": {
      "from_dimension": "minecraft:overworld",
      "to_dimension": "examplemod:moon"
    },
    "then": [
      { "say": { "text": "${player} arrived in ${dimension}." } }
    ]
  }
]
```

Dimension IDs are namespaced resource IDs, not numeric world indexes. Vanilla IDs include `minecraft:overworld`, `minecraft:the_nether`, and `minecraft:the_end`; for a modded dimension, use the ID registered by that mod, such as `examplemod:moon`. Filters accept a string, an array of IDs, or a selector such as `{ "==": "examplemod:moon" }` / `{ "!=": "minecraft:overworld" }`. If no dimension filter is specified, the trigger matches every player dimension change. RadLink matches dimensions by their IDs, so it does not need a separate integration for each dimension mod; the corresponding mod must still be installed to make that dimension available.

### Energy Triggers and Conditions

Use the top-level `trigger` value `energy_full` or `energy_empty` in `global.json`. These events fire when a RadLink energy block or energy item actually changes from not-full to full, or from non-empty to empty; they do not repeat every tick while the storage remains at that boundary. Item events are tracked while the stack is in an online player's inventory or dropped in the world; items inside container inventories are not tracked yet. Put an optional block/item filter and energy threshold in `if`.

```json
[
  {
    "id": "generator_full",
    "trigger": "energy_full",
    "if": {
      "block": { "==": "radlink:solid_fuel_generator" },
      "energy": { "current": { ">=": 500 }, "capacity": { ">=": 500 } }
    },
    "then": [{ "say": "The generator reached its energy threshold." }]
  },
  {
    "id": "battery_empty",
    "trigger": "energy_empty",
    "if": {
      "item": "radlink:portable_battery",
      "energy": { "source": "item", "current": { "==": 0 } }
    },
    "then": [{ "say": "Your battery is empty." }]
  }
]
```

`energy` accepts a number or comparisons using `>`, `>=`, `<`, `<=`, `==`, and `!=`. A direct comparison such as `{ "energy": { ">=": 500 } }` checks the stored amount. Named comparisons are also available: `current` (aliases: `stored`, `amount`, `current_energy`), `capacity`, and `percent` (0–100); each takes the same comparison syntax. `type` can filter by `FE`, `RF`, or `AE`. Use `source: "block"` or `source: "item"` to choose the storage; otherwise RadLink checks the event item, then the entity's main-hand item, and finally the block at the condition position. For item checks without an event item, `hand: "main"` (default) or `hand: "off"` selects the player's held stack. Values use the storage's configured unit (`AE`, `FE`, or `RF`).

The threshold condition can be used in ordinary `if` and nested `If` conditions as well as with energy triggers. For example, a script can run only while a block contains at least 1000 FE by using `{ "energy": { "source": "block", "current": { ">=": 1000 } } }` in its `if`.

The mod supports all dimensions from all mods; just specify the mod ID and the dimension ID. For example, here are some examples with dimensions.:

- Eden - `divinerpg:eden`
- The Wildwood - `divinerpg:wildwood`
- Apalachia - `divinerpg:apalachia`
- Skythern - `divinerpg:skythern`
- Mortum - `divinerpg:mortum`
- Iceika - `divinerpg:iceika`
- Vethea - `divinerpg:vethea`
- Dungeon of Arcana - `divinerpg:arcana`
- The Twilight Forest - `twilightforest:twilight_forest`
- The Aether - `aether:the_aether`
- Blue Skies: Everbright - `blue_skies:everbright`
- Blue Skies: Everdawn - `blue_skies:everdawn`
- Ratlantis - `rats:ratlantis`

### Opening a GUI (`open_gui`)

Use the top-level `"trigger"` field in `global.json` to select a GUI event. `"trigger": "open_gui"` runs for any container GUI; `"trigger": "open_gui_<type>"` runs only for that menu. The generic `open_gui` and matching specific trigger both fire for the same opening, and normal conditions and actions are available inside `if`. The script `id` remains an optional identifier and does not select the event.

Set the top-level `trigger` to one of these GUI event values (these are trigger values, not script IDs): `open_gui_anvil`, `open_gui_beacon`, `open_gui_blast_furnace`, `open_gui_brewing_stand`, `open_gui_cartography_table`, `open_gui_chest`, `open_gui_crafting_table`, `open_gui_enchanting_table`, `open_gui_furnace`, `open_gui_grindstone`, `open_gui_hopper`, `open_gui_horse`, `open_gui_inventory`, `open_gui_lectern`, `open_gui_loom`, `open_gui_merchant`, `open_gui_other`, `open_gui_shulker_box`, `open_gui_smithing_table`, `open_gui_smoker`, or `open_gui_stonecutter`. `open_gui_other` matches container menus not listed above. The misspelled alias `open_gui_anvail` is also accepted for compatibility. Non-container screens such as pause/options menus do not trigger these events.

```json
[
  {
    "trigger": "open_gui_anvil",
    "if": {},
    "then": [
      { "say": { "text": "${player} opened an anvil." } }
    ]
  }
]
```

The event is detected on the client and sent to the server, where the active menu determines the specific type. The player is the action entity, so player placeholders and entity filters work as usual.

### Block Break (`block_break`)

Use the top-level `"trigger": "block_break"` field in `global.json` to run a script when a player breaks a block. Put an optional block selector inside `if`. The broken block's position and type are available through placeholders, and the player who broke the block is passed as the entity.

```json
[
  {
    "trigger": "block_break",
    "if": {
      "block": { "==": "minecraft:stone" }
    },
    "then": [
      { "say": { "text": "${player} broke stone at ${block_x}, ${block_y}, ${block_z}!" } },
      { "particle": { "type": "flame", "x": "${block_x}", "y": "${block_y}", "z": "${block_z}", "count": 10 } }
    ]
  },
  {
    "trigger": "block_break",
    "if": {
      "block": { "==": "minecraft:ore_diamond" }
    },
    "then": [
      { "say": { "text": "Diamond ore found by ${player}!" } },
      { "sound": { "id": "minecraft:entity.experience_orb.pickup", "volume": 1.0 } }
    ]
  }
]
```

**Block break trigger parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| Top-level `trigger` | `string` | Must be `"block_break"` |
| `block` | `object` | (Optional) Filter by block type, e.g. `{ "==": "minecraft:stone" }` |
| `entity` | `string` | (Optional) Filter by player name or UUID to trigger only for a specific player |

**Available placeholders:**

| Placeholder | Description |
|-------------|-------------|
| `${player}` | Name of the player who broke the block |
| `${block_x}` / `${block_y}` / `${block_z}` | Coordinates of the broken block |
| `${entity_x}` / `${entity_y}` / `${entity_z}` | Coordinates of the player |

The trigger fires immediately after the block is broken but before the item drops. For compatibility, scripts using `if.who: "block_break"` still work; new scripts should use the top-level `trigger` field.

### Block Place (`block_place`)

Use the top-level `"trigger": "block_place"` field in `global.json` to run a script when a player places a block. Add a `block` selector inside `if` to match a specific block; if `block` is omitted, the trigger runs for any placed block. Multi-block placements are checked once for each placed block.

```json
[
  {
    "trigger": "block_place",
    "if": {
      "block": { "==": "minecraft:diamond_block" }
    },
    "then": [
      { "say": { "text": "${player} placed a diamond block at ${block_x}, ${block_y}, ${block_z}." } }
    ]
  },
  {
    "trigger": "block_place",
    "if": {},
    "then": [
      { "say": { "text": "${player} placed a block." } }
    ]
  }
]
```

`block` uses the normal block selector format, such as `{ "==": "minecraft:stone" }` or `{ "!=": "minecraft:air" }`. The player who placed the block is passed as the entity, so player filters and placeholders work as usual.

### Item Pickup (`item_pickup`)

Use the top-level `"trigger": "item_pickup"` field in `global.json` to run a script after a player successfully picks up an item. Add an `item` selector inside `if` to match specific item IDs; if `item` is omitted, the trigger runs for any picked-up item. This condition checks the picked-up stack, not the item held in the player's hand.

```json
[
  {
    "trigger": "item_pickup",
    "if": {
      "item": { "==": "minecraft:diamond" }
    },
    "then": [
      { "say": { "text": "${player} picked up a diamond." } }
    ]
  },
  {
    "trigger": "item_pickup",
    "if": {},
    "then": [
      { "say": { "text": "${player} picked up an item." } }
    ]
  }
]
```

`item` uses the normal item selector format, including `==`, `!=`, or an array of accepted item IDs. The player who picked up the item is passed as the entity, so player filters and placeholders work as usual.

### Item Crafting (`item_craft`)

Use the top-level `"trigger": "item_craft"` field in `global.json` to run a script when a player crafts an item in a crafting table. The crafted item is available for filtering, so you can target specific items being crafted.

```json
[
  {
    "trigger": "item_craft",
    "if": {
      "item": { "==": "minecraft:diamond_sword" }
    },
    "then": [
      { "say": { "text": "${player} crafted a diamond sword!" } },
      { "particle": { "type": "flame", "x": "${player_x}", "y": "${player_y}", "z": "${player_z}", "count": 20 } }
    ]
  },
  {
    "trigger": "item_craft",
    "if": {
      "item": { "==": "minecraft:netherite_pickaxe" }
    },
    "then": [
      { "say": { "text": "Powerful netherite pickaxe crafted by ${player}!" } },
      { "effect": { "add": "strength", "target": "${player}", "duration": 200 } }
    ]
  }
]
```

**Item crafting trigger parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| Top-level `trigger` | `string` | Must be `"item_craft"` |
| `item` | `object` | (Optional) Filter by crafted item, e.g. `{ "==": "minecraft:diamond_sword" }` |
| `entity` | `string` | (Optional) Filter by player name or UUID to trigger only for a specific player |

**Available placeholders:**

| Placeholder | Description |
|-------------|-------------|
| `${player}` | Name of the player who crafted the item |
| `${player_x}` / `${player_y}` / `${player_z}` | Coordinates of the player |

The trigger fires after the item is crafted and added to the player's inventory. Use `item` conditions to target specific crafted items, or `entity` filtering to target specific players.

### `query` vs `calc` - What's the Difference?

Both are used to check variable values, but they serve different purposes:

| | `query` | `calc` |
|---|---------|--------|
| **Purpose** | Simple comparison of a variable against a value | Evaluate a mathematical expression, then compare the result |
| **Math operations** | Comparison operators only (`>=`, `>`, `<=`, `<`, `==`, `!=`, range) | Arithmetic, functions, constants, factorials, and parentheses |
| **How variables are used** | Variable names are **object keys** | Variables are inserted inside the **expression string** via `${...}` |
| **Best for** | Quick threshold checks | Formulas needing arithmetic, trigonometry, logarithms, roots, or factorials |

> *"If `query` seems too simple, `calc` evaluates an expression with arithmetic, functions, constants, and factorial operators."*

#### `query` - Simple Variable Check

Compares a world variable directly with a number or operator object.

**Form 1 - Object (single variable):**
```json
{ "query": { "global_atmosphere": { ">=": 10 } } }
```

**Form 2 - Array (computed value vs threshold):**
```json
{ "query": [
    { "random": [{ "from": 0 }, { "to": 1 }, { "numbers_after_comma": 2 }] },
    { "<=": 0.05 }
] }
```

*Examples from `global.json`:*
```json
{ "query": { "global_atmosphere": { ">": 100 } } }
```
```json
{ "query": { "entity_disease_progress": { ">": 0 } } }
```

#### `calc` - Mathematical Expression Evaluation

`calc` is a **condition**, not an action: RadLink evaluates the formula, then compares its numeric result with the comparison field(s). Put it inside `if`.

**The shape to remember:**
```json
"if": {
  "calc": {
    "expression": "FORMULA_GOES_HERE",
    ">=": 10
  }
}
```

- `expression` is always a JSON **string**. Write the formula between its quotes.
- Put the comparison beside `expression`, not inside the formula. Here, `">=": 10` means “the formula's result is at least 10”.
- The comparison can be `>`, `>=`, `<`, `<=`, `==`, or `!=`. You can include more than one comparison; all of them must be true.
- `${variable}` is replaced with its current value before the formula is calculated. Use numeric variables/values in a formula.
- A formula must produce one finite real number. `calc` only decides whether the `if` condition passes; use the `calculate` action below when you need to save and display its result.

#### Build a formula step by step

1. Write the math you want to calculate: `2 + 3 * 4`.
2. Put that math in the `expression` string.
3. Add a comparison field to say what result should pass. For example, `">=": 14` passes because multiplication is calculated first and the result is `14`.

```json
{
  "if": {
    "calc": {
      "expression": "2 + 3 * 4",
      ">=": 14
    }
  }
}
```

Parentheses change the order: `(2 + 3) * 4` is `20`, while `2 + 3 * 4` is `14`. When unsure, add parentheses to make the intended order obvious.

#### Ready-to-use examples

**Compare a variable after calculating with it.** If `global_atmosphere` is `240`, this calculates `240 / 2` (`120`) and passes the `>= 100` check:
```json
{
  "calc": {
    "expression": "${global_atmosphere} / 2",
    ">=": 100
  }
}
```

**Require a value to be within a range.** Multiple comparison fields are combined with AND, so the result must be at least `10` and at most `20`:
```json
{
  "calc": {
    "expression": "${global_atmosphere}",
    ">=": 10,
    "<=": 20
  }
}
```

**Use powers and roots.** `2^3` is `8`; `sqrt(81)` is `9`; together they make `17`:
```json
{
  "calc": {
    "expression": "2^3 + sqrt(81)",
    "==": 17
  }
}
```

**Use a function with several arguments.** `clamp(value, minimum, maximum)` keeps a number inside the chosen limits; here `150` becomes `100`:
```json
{
  "calc": {
    "expression": "clamp(150, 0, 100)",
    "==": 100
  }
}
```

**Use trigonometry.** Trigonometric functions take radians. `rad(30)` converts 30 degrees to radians; rounding avoids comparing a floating-point result to an exact decimal:
```json
{
  "calc": {
    "expression": "round(sin(rad(30)) * 1000)",
    "==": 500
  }
}
```

**Use logarithms.** `log(x)` is base 10, so `log(1000)` is `3`; `ln(e)` is the natural logarithm of Euler's number and is `1`. For any base, use `log(value, base)`, or write the base as an index, such as `log3(81)` or `log₃(81)`:
```json
{
  "calc": {
    "expression": "log3(81) + log_(2 + 1)(81)",
    "==": 8
  }
}
```
The indexed form also accepts decimals, for example `log2.5(6.25)` or `log_2.5(6.25)`. When the base is a full expression, put it in parentheses after the underscore: `log_(sqrt(9))(81)`. The older `log(value, base)` form remains supported.

**Sum a sequence using Sigma notation.** `Σ(index=start, end, expression)` evaluates the expression once for each integer index, including both endpoints. Here `i` takes the values `1` through `5`, so the sum of squares is `55`:
```json
{
  "calc": {
    "expression": "Σ(i=1, 5, i^2)",
    "==": 55
  }
}
```
You can also write `sigma(i=1, 5, i^2)` if you cannot type `Σ`. The index is local to the summation; nested sums are supported, for example `Σ(i=1, 3, Σ(j=1, i, j))` equals `10`. Bounds must be integers; if the start is greater than the end, the sum is `0`. To keep expressions safe, one evaluation is limited to 10,000 total summation terms. This differs from `sum(1, 2, 3)`, which adds the values explicitly listed as arguments.

**Use factorials.** `5!` means `5 × 4 × 3 × 2 × 1` (`120`); `3!!` means `3 × 1` (`3`):
```json
{
  "calc": {
    "expression": "5! + 3!!",
    "==": 123
  }
}
```

**Use complex numbers, then compare a real result.** `i` is the imaginary unit (`i² = -1`). `abs(3 + 4i)` is the magnitude `5`, so the final result is valid for comparison:
```json
{
  "calc": {
    "expression": "abs(3 + 4i)",
    "==": 5
  }
}
```

Another complex example: `(3 + 4i) * (3 - 4i)` equals `25`; `real(...)` extracts the real part for the condition:
```json
{
  "calc": {
    "expression": "real((3 + 4i) * (3 - 4i))",
    "==": 25
  }
}
```

#### Operators, constants, and functions

**Operators and order:** parentheses first; then function calls and postfix factorials; then powers (`^`); then unary `+`/`-`; then `*`, `/`, `%`; finally `+` and `-`. For example, `2 + 3 * 4` is `14`, and `(2 + 3) * 4` is `20`. Exponentiation groups from right to left: `2^3^2` means `2^(3^2)` (`512`).

**Constants:** `pi`/`π`, `e`, `tau`/`τ` (`2π`), `phi`/`φ` (golden ratio), and `i` (imaginary unit). The symbols `π`, `τ`, and `φ` can be used directly in the expression.

**Supported functions:**
* Trigonometry: `sin`, `cos`, `tan`/`tg`, `cot`/`cotan`/`cotg`/`cotangent`/`ctg`, `sec`, `csc`/`cosec`; inverse functions `asin`/`arcsin`, `acos`/`arccos`, `atan`/`arctan`/`arctg`, `acot`/`arccot`/`arcctg`, `asec`/`arcsec`, and `acsc`/`arccsc`/`arccosec`
* Hyperbolic functions: `sinh`, `cosh`, `tanh`, `coth`, `sech`, `csch`, `asinh`, `acosh`, and `atanh`
* Powers and roots: `pow`, `square`/`sqr`, `cube`, `sqrt`, `cbrt`, and `root(value)` for a square root or `root(value, degree)`/`nroot`/`nthroot` for an n-th root
* Logs and exponentials: `exp`, `expm1`, `ln`, `log1p`, `log`, `log10`, and `log2`; `log(x)` is base 10, `ln(x)` is natural log, and any positive base other than 1 is supported through `log(value, base)`, `log3(value)`, `log_3(value)`, `log₃(value)`, or `log_(base expression)(value)`
* Rounding and number helpers: `floor`, `ceil`, `round(value)` or `round(value, decimal_places)`, `roundTo(value, decimal_places)`, `rint`, `trunc`, `frac`/`fraction`, `abs`, `sign`/`signum`, `percent`, `deg`/`degrees`, and `rad`/`radians`
* Aggregates and interpolation: `min`, `max`, `sum`, `product`, `avg`/`average`/`mean`, `median`, `clamp`, `lerp`, `step`, `smoothstep`, `hypot`, `atan2`, `mod`/`remainder`; indexed sums use `Σ(i=start, end, expression)` or `sigma(...)`
* Integer and special functions: `gcd`, `lcm`, `nCr`/`choose`, `nPr`/`permute`, `factorial`/`fact`, `doublefactorial`/`dfact`, `gamma`, `erf`, and `erfc`

**Important limits:**
* Angles are in radians. `rad(degrees)` converts degrees to radians; `deg(radians)` converts radians to degrees.
* `round(value)` rounds to the nearest integer. `round(value, decimal_places)` and `roundTo(value, decimal_places)` round to the requested decimal place (`2` keeps two digits after the decimal point; `-1` rounds to the nearest ten). Decimal places must be an integer from `-15` to `15`; halfway values round away from zero.
* `root(value)` is a square-root shorthand; `root(value, degree)` requires an integer degree from 1 to 1000. Negative values are accepted for odd degrees, for example `root(-27, 3)` is `-3`; an even root of a negative number produces a complex value.
* Factorials require non-negative integers: `!`/`factorial(x)` accepts values through 170, and `!!`/`doublefactorial(x)` through 300. `nCr`/`nPr` require `0 <= r <= n <= 170`; `gcd`/`lcm` require integers.
* Complex arithmetic supports `+`, `-`, `*`, `/`, powers, and implicit multiplication such as `2i`. Complex-capable functions include `sqrt`, `cbrt`, `root`, `sin`, `cos`, `tan`, `sinh`, `cosh`, `tanh`, `exp`, `ln`, and `log`.
* A complex result cannot be ordered or directly compared by `calc`. Extract a real value with `real(...)`/`re(...)`, `imag(...)`/`im(...)`, `abs(...)`/`magnitude(...)`, or `arg(...)`/`phase(...)`; `conj(...)`/`conjugate(...)` returns the complex conjugate.
* A logarithm requires a positive argument and a positive base other than 1. Negative arguments can be evaluated through complex logarithms, for example `imag(log₃(-1))`.
* Invalid operations (such as division by zero, an invalid function argument, or a non-finite result) fail the math evaluation instead of producing `NaN` or infinity.

#### `calculate` - Calculate and Store a Result

Use the `calculate` action when you need the formula's result in later actions. It uses the same expression syntax and `${...}` placeholders as `calc`, but saves the result to the variable named by `store`. Real results are stored as numbers; complex results are stored as expression-ready text, such as `i` or `2.0+3.0i`.

```json
{
  "id": "calculate_example",
  "trigger": "right_click",
  "then": [
    {
      "calculate": {
        "expression": "2 + 3 * 4",
        "store": "answer"
      }
    },
    {
      "say": "Answer: ${answer}"
    }
  ]
}
```

The first action stores `14` in `answer`; the next action prints `Answer: 14`. A complex result can also be saved and displayed:

```json
{
  "calculate": {
    "expression": "root(-1)",
    "store": "square_root_of_minus_one"
  }
},
{
  "say": "Square root of -1: ${square_root_of_minus_one}"
}
```

This prints `Square root of -1: i`. `store` follows RadLink's normal variable resolution: a new ordinary name is scoped to the triggering entity or block, while an existing shared key is updated as-is. Prefix the name with `var:` (for example, `var:answer`) to explicitly store a shared variable. Put calculation and output in separate action objects in the `then` array to guarantee this order.

Round a formula before saving it. The same rounding functions work anywhere a real-valued math expression is accepted, including `calc` conditions:

```json
{
  "calculate": {
    "expression": "round(log(5, 3), 2)",
    "store": "answer"
  }
},
{
  "say": "Rounded answer: ${answer}"
}
```

Here `log(5, 3)` is the logarithm of `5` with base `3`; `round(..., 2)` stores `1.46`. For example, use `round(${value}, 2)` to round a numeric variable. The same `log3(5)`, `log₃(5)`, and `log_(3)(5)` notations are also available when you prefer to put the base under the log symbol.

### Complete Condition Reference

| Condition | Type | Example | Description |
|-----------|------|---------|-------------|
| Top-level `trigger` | `string` |`"open_gui_anvil"` | Selects global events such as `join`, `leave`, `dimension_change`, `block_break`, `equip`, `unequip`, GUI opening, `item_pickup`, `item_craft`, or `block_place`; put it beside `if`, not inside it|
| `who` | `string` |`"entity"` or `"block"` | Defines context for world-tick scripts; legacy event selectors such as `block_break`, `equip`, `join`, and `leave` remain accepted for compatibility |
| `block` | `object` |`{ "block": { "==": "minecraft:furnace" } }` | Matches a block ID; event triggers such as `block_place` can omit it to match any block |
| `lit` | `boolean` |`{ "lit": true }` | Checks if block state has `lit` property |
| `entity` | `object` / `array` |`{ "entity": { "==": "player" } }` | Checks entity type (`==` or `!=`); item entities can also filter their stack with an `item` field |
| `item` | `object` / `string` |`{ "item": { "==": "minecraft:diamond" } }` | Checks an entity's held item, or the event stack for `item_pickup` / `item_craft`; those event triggers can omit it to match any item |
| `from_dimension` | `string` / `array` / `object` |`"minecraft:overworld"` | Filters the source dimension for `dimension_change`; IDs use `namespace:path` |
| `to_dimension` / `dimension` | `string` / `array` / `object` |`"examplemod:moon"` | Filters the destination dimension for `dimension_change`; `dimension` is an alias for `to_dimension` |
| `query` | `object` / `array` |`{ "query": { "global_atmosphere": { ">=": 10 } } }` | Simple variable comparison |
| `calc` | `object` |`{ "calc": { "expression": "${x} + 1", ">=": 5 } }` | Math expression evaluation + comparison |
| `timeCycles` | `object` |`{ "timeCycles": { "now": "isNewDay" } }` | Checks if a new Minecraft day has started |
| `time_check` | `object` |`{ "time_check": { "ago": "second", "time": 100 } }` | Checks elapsed time |
| `var` | `object` |`{ "var": "${heat}", ">": 100 }` | Shorthand variable check (nested `If`) |
| `super` | `boolean`/ `number` / `string`|`{ "super": true }` or `{ "super": 1 }` - 20x speed (every 0.05s)<br> `{ "super": 2 }` or `{ "super": "True" }` - 10x speed (every 0.1s)<br> `{ "super": 3 }` or `{ "super": "Ultimate" }` - ~7x speed (every 0.15s)| Marks script as priority. Higher values = faster condition checks |
| `limited_response` | `number` / `object` |`{ "limited_response": 3 }` | Limits how many times a script's actions can execute (see below) |
| `keyPress` | `string` / `array` / `object` |`{ "keyPress": "CapsLock" }` | Checks if a keyboard key or mouse input is active (see below) |

Global event selection for `join`, `leave`, `dimension_change`, `block_break`, `equip`, `unequip`, GUI opening (`open_gui`, `open_gui_<type>`), `block_place`, `item_pickup`, and `item_craft` uses the top-level `trigger` field, outside `if`; event filters remain inside `if`. For compatibility, existing `join`/`leave`, `block_break`, `equip`, and GUI scripts using `if.who` continue to work, but new scripts should use `trigger`.

For dropped items in `global.json`, use `who: "entity"`, match the item entity with `entity: { "==": "item", "item": "minecraft:coal" }`, and match a nearby block using `block.coordinates_1`. `coordinates_1` is relative to the entity's block position. In the same condition, `query` can compare `${block.current_energy}` and `${block.energy_capacity}` for that block. Put `add_energy` and `remove_item` in the same action object to make them transactional: the item is removed only if the complete energy amount fits and is added successfully. This also works when `maxReceive` is `0`.

```json
{
  "id": "coal_fuel_generator",
  "if": {
    "who": "entity",
    "entity": { "==": "item", "item": "minecraft:coal" },
    "block": {
      "==": "radlink:solid_fuel_generator",
      "coordinates_1": ["~", "~-1", "~"]
    },
    "query": { "${block.current_energy}": { "!=": "${block.energy_capacity}" } }
  },
  "then": [
    {
      "add_energy": {
        "amount": 100,
        "block": "radlink:solid_fuel_generator",
        "coordinates": ["~", "~-1", "~"]
      },
      "remove_item": {
        "item": "minecraft:coal",
        "amount": 1
      }
    }
  ]
}
```

The example checks the block one below the dropped item (equivalent to the item being at `~ ~1 ~` relative to the generator). Energy amount uses the block's configured unit (`FE`, `RF`, or `AE`). The query reads the installed block's stored energy and capacity; if there is not enough room for the full `100`, neither the energy nor the coal is consumed.

**Comparison operators supported in condition values:**
* `>=`, `>`, `<=`, `<` - numeric comparisons
* `==`, `!=` - equality / inequality
* Array form `[ { "from": 0 }, { "to": 100 } ]` - range check (value is between `from` and `to` inclusive)

### `limited_response` - Limit Script Executions

Limits how many times a script's actions can execute. Once the limit is reached, the script stops running entirely. The limit is tracked per script `id` and persists until the world is reloaded.

Simple form - specify the number of executions directly (default is `1`):

```json
{
  "id": "one_time_message",
  "if": {
    "who": "entity",
    "entity": { "==": "player" },
    "block": {
      "coordinates_1": ["~", "~-1", "~"],
      "this": "water"
    },
    "limited_response": 1
  },
  "then": [
    { "say": "You stepped in water! (only shown once)" }
  ]
}
```

Execute 5 times:

```json
{
  "id": "five_times",
  "if": {
    "who": "entity",
    "entity": { "==": "player" },
    "limited_response": 5
  },
  "then": [
    { "say": "This message appears up to 5 times!" }
  ]
}
```

Object form - use `times` or `count` for clarity:

```json
{
  "if": {
    "who": "entity",
    "limited_response": { "times": 3 }
  },
  "then": [
    { "say": "Appears 3 times" }
  }
}
```

If `limited_response` is present but no number is specified, the default limit is `1` (the action runs once and then stops).

### `item` - Check Item in Entity's Hand

Checks what item any `LivingEntity` (players, mobs, animals) is holding. By default checks the main hand. Use the `hand` field to check the off-hand:

```json
{
  "if": {
    "who": "entity",
    "entity": { "==": "zombie" },
    "item": { "==": "minecraft:iron_sword" }
  },
  "then": [
    { "say": "Zombie holds an iron sword!" }
  ]
}
```

Check the off-hand instead:

```json
{
  "if": {
    "who": "entity",
    "item": { "hand": "offhand", "==": "minecraft:shield" }
  },
  "then": [
    { "say": "Entity has a shield in off-hand!" }
  ]
}
```

The `hand` field accepts `"main"` (default) or `"off"` / `"offhand"`. Works with all comparison operators: `==`, `!=`, and resource selectors like `{"==": ["minecraft:iron_sword", "minecraft:diamond_sword"]}`.

### Coordinate shorthand in `coordinates_1`

When specifying coordinates relative to an entity or block, three formats are supported:

| Format | Meaning | Example |
|--------|---------|---------|
| `"~"` | Same as entity/block position | `"~"` -> current X |
| `"~N"` | Relative offset (like Minecraft commands) | `"~-1"` -> current Y − 1 |
| `{"~": "N"}` | Object-style relative offset | `{"~": "-2"}` -> current Z − 2 |
| `"100"` | Absolute coordinate | `"100"` -> exactly 100 |

```json
{
  "if": {
    "who": "entity",
    "entity": { "==": "player" },
    "block": {
      "coordinates_1": ["~", "~-1", "~"],
      "this": "water"
    }
  },
  "then": [{ "say": "Player is standing in water!" }]
}
```

### Auto `minecraft:` prefix

When checking blocks, entities, items, or effects, if the ID does not contain a colon (`:`), the engine automatically prepends `minecraft:`. This means `"water"` is treated as `"minecraft:water"`, `"cow"` as `"minecraft:cow"`, etc.

### Block check with `this`

In block conditions, `this` is an alias for `==`. Use it when `coordinates_1` is also present to avoid key conflicts:

```json
{
  "block": {
    "coordinates_1": ["~", "~-1", "~"],
    "this": "lava"
  }
}
```

### Lightning bolt block detection

When the entity is a `lightning_bolt`, the block check automatically falls back to the block **below** and then **above** the lightning's position if the exact position does not match. This makes it easy to detect what block lightning struck.

### `or` - Logical OR in conditions

Combine multiple conditions with `or` - the condition passes if any sub-condition matches:

```json
{
  "if": {
    "or": [
      { "var": "global_heat", ">": 100 },
      { "var": "global_temperature", ">": 200 }
    ]
  }
}
```

### `was_hit` - Projectile hit check

Check whether a projectile hit a specific entity or block type:

```json
{
  "If": {
    "was_hit": {
      "entity": { "==": "zombie" }
    }
  }
}
```

Use `"any"` in projectile hit selectors to match any entity or block type. The `"was_hit"` marker checks only that a hit occurred, regardless of target type:

```json
{ "was_hit": { "any": { "==": "was_hit" } } }
```

### `died_of` - Death cause check

In death events, check the cause of death with `died_of`. Supported values: `"explosion"`, `"fall"`, `"fire"`, `"projectile"`, `"drowning"`, or any damage type ID:

```json
{
  "If": {
    "entity": [{ "==": "player", "died_of": "explosion" }]
  }
}
```

### `query` array syntax

The `query` condition supports a compact array format: `[variable, operator, value]`:

```json
{
  "if": {
    "query": ["global_heat", ">", 50]
  }
}
```

### `time_check.ago` - Elapsed time

Check elapsed time using `time_check` with `ago` and `time`. The `ago` field specifies the time unit:

| Unit value | Meaning |
|------------|---------|
| `"second"`, `"seconds"`, `"sec"` | Time in seconds (converted to ticks: `time × 20`) |
| `"tick"`, `"ticks"` | Time in ticks (1 tick = 1/20 second) |

---

## 6. Actions (`then` / `Then`)

Actions are executed when conditions pass. They can be a single object or an array of objects.

| Action | Type | Example | Description |
|--------|------|---------|-------------|
| `explosion` | `object` | `{ "explosion": { "radius": 4.0, "fire": false } }` | Creates an explosion at entity/block position |
| `summon` | `object` | `{ "summon": { "type": "minecraft:zombie", "count": 1, "path": [[100, 64, 200]], "speed": 0.3 } }` | Spawns an entity and optionally sends a mob along a path |
| `move` | `object` | `{ "move": { "path": [[100, 64, 200]], "speed": 0.3 } }` | Sends the triggering mob along a scripted path |
| `damage` | `number` | `{ "damage": 5.0 }` | Deals magic damage to the entity |
| `ignite` | `number` / `object` | `{ "ignite": 5 }` | Sets the entity on fire for the given number of seconds |
| `push` | `object` / `array` | `{ "push": { "direction": "up", "strength": 1.0 } }` | Adds a velocity impulse to the entity without dealing damage |
| `velocity` | `object` / `array` | `{ "velocity": { "x": 0, "y": 1, "z": 0 } }` | Replaces the entity's current velocity |
| `effect` | `object` | `{ "effect": { "id": "minecraft:regeneration", "duration": 100, "amplifier": 1 } }` | Applies a potion effect |
| `command` | `string` | `{ "command": "give @s minecraft:diamond 1" }` | Executes a server command |
| `sound` | `object` | `{ "sound": { "id": "minecraft:entity.experience_orb.pickup", "volume": 1.0, "pitch": 1.0 } }` | Plays a sound |
| `stop_sound` | `string` / `object` | `{ "stop_sound": { "id": "minecraft:entity.experience_orb.pickup" } }` | Stops a sound for players in the current dimension |
| `for_each_entity` | `object` | See below | Runs nested actions for each matching entity within a radius |
| `for_each_block` | `object` | See below | Runs nested actions for each matching block within a radius |
| `while` | `object` | `{ "while": { "condition": [{ "type": "and" }, { "variable": "history", "equals": true }], "actions": [...] } }` | Repeats actions each server tick while the logical variable condition matches |
| `doWhile` | `object` | `{ "doWhile": { "condition": [{ "type": "and" }, { "variable": "history", "equals": true }], "actions": [...] }` | Runs actions once immediately, then repeats each tick while the condition matches |
| `particle` | `object` | `{ "particle": { "type": "minecraft:flame", "count": 10, "speed": 0.1 } }` | Spawns particles |
| `say` / `message` | `object` | `{ "say": { "text": "Atmosphere: ${global_atmosphere}" } }` | Sends chat message to all players (supports `${variables}`) |
| `replace_inventory_items` | `object` | `{ "replace_inventory_items": { "item": "minecraft:potion", "replace_with": "minecraft:glass_bottle" } }` | Replaces matching items in the player who triggered the script |
| `wait` / `delay` | `int` or `string` | `{ "wait": "2s" }` | Pauses execution between actions; accepts ticks, `"5s"` (seconds), `"1m"` (minutes), `"100t"` (ticks) |
| `add` | `object` | `{ "add": { "global_atmosphere": 1.0 } }` | Adds value to a variable (if result ≤ 0, variable is removed) |
| `calculate` | `object` | `{ "calculate": { "expression": "2 + 3", "store": "answer" } }` | Evaluates a math expression and stores its numeric result in a variable |
| `set` | `object` / `array` | `{ "set": { "has_right_arm": 3.0 } }` | Sets a variable value |
| `set` (blocks) | `array` | See below | Sets a single block or fills an area |
| `tp` | `object` | See below | Teleports an entity |
| `run` | `array` | `{ "run": [ { "command": "..." }, { "command": "..." } ] }` | Runs multiple actions in sequence |
| `call` | `string` / `object` | See [Reusable functions](#reusable-functions-call) | Inserts a named function's actions at this point |

### `stop_sound` - Stop a playing sound

Stop a sound on clients in the current dimension. `id` may be omitted to stop all sounds matching the optional sound category; `source` is a Minecraft sound category such as `players`, `blocks`, or `ambient` and is also optional.

```json
{ "stop_sound": { "id": "minecraft:entity.experience_orb.pickup", "source": "players" } }
```

### `push` and `velocity` - Apply motion

Both actions affect the current action entity and do not deal damage. `push` adds an impulse to existing motion; `velocity` replaces the current motion. Motion values are in blocks per tick. A vector can be written as `[x, y, z]` or `{ "x": x, "y": y, "z": z }`. Alternatively, use `direction` with `strength`: `up`, `down`, `north`, `south`, `east`, `west`, or `look_vector` (the entity's full view direction, including pitch). Directional vectors are normalized before applying strength.

```json
{ "push": { "direction": "up", "strength": 1.0 } }
```

```json
{ "push": { "direction": "look_vector", "strength": 1.5 } }
```

For radial knockback without an explosion or damage, use `away_from` with a world-coordinate `origin`. Inside `for_each_entity`, `origin: "loop_center"` means the point around which entities are being searched:

```json
{
  "for_each_entity": {
    "radius": 6,
    "if": { "entity": { "==": "minecraft:zombie" } },
    "actions": [
      { "push": { "direction": "away_from", "origin": "loop_center", "strength": 0.8 } }
    ]
  }
}
```

`origin` also accepts `[x, y, z]` or `{ "x": x, "y": y, "z": z }`; coordinates may be relative, for example `["~", "~1", "~-2"]`.

### `for_each_entity` - Run actions for nearby entities

The current script entity is the center of the search (or the script block position if there is no entity). The center entity itself is excluded. `radius` is a Euclidean distance in blocks, and `if` optionally uses the regular RadLink condition syntax to filter each candidate. Inside `actions`, the current candidate becomes the action entity, so actions such as `damage`, `effect`, and `ignite` apply to it. The radius is limited to 64 blocks and each invocation processes at most 256 matching entities.

```json
{
  "for_each_entity": {
    "radius": 8,
    "if": {
      "entity": { "==": ["minecraft:zombie", "minecraft:skeleton"] }
    },
    "actions": [
      { "damage": 4 },
      { "ignite": 5 }
    ]
  }
}
```

`ignite` accepts the fire duration in seconds directly, or an object such as `{ "duration": 5 }`.

### `for_each_block` - Run actions for nearby blocks

The current script entity is the center of the search (or the script block position if there is no entity). `radius` is a Euclidean distance measured to block centers, with a maximum of 12 blocks. By default air blocks are skipped; set `include_air` to `true` to include them. The optional `if` uses the regular RadLink condition syntax, so `if.block` filters the block at each candidate position. Nested actions receive that position as their block context, allowing existing `set` actions to modify it. The original script entity remains the entity context. Each invocation processes at most 256 matching block positions, and unloaded chunks are skipped.

```json
{
  "for_each_block": {
    "radius": 8,
    "if": {
      "block": { "==": "minecraft:stone" }
    },
    "actions": [
      {
        "set": [
          {
            "mode": [
              { "mode_type": "set_block" },
              { "coordinates_1": ["~", "~", "~"] }
            ],
            "block": "minecraft:moss_block"
          }
        ]
      }
    ]
  }
}
```

### `replace_inventory_items` - Replace matching player items

This action checks every slot in the triggering player's inventory and replaces matching items while preserving their total count:

```json
{
  "replace_inventory_items": {
    "item": [
      "minecraft:potion",
      "minecraft:splash_potion",
      "minecraft:lingering_potion"
    ],
    "replace_with": "minecraft:glass_bottle"
  }
}
```

`item` accepts one item ID, an array of item IDs, or an item tag written as `"#namespace:tag_name"` (the object form `{ "tag": "namespace:tag_name" }` also works). Unqualified IDs default to the `minecraft` namespace. The action only applies when the script was triggered by a player: matching items are removed and replaced in the inventory when space allows. It never drops items on the ground; replacement items that do not fit are discarded.

### `set` - Blocks (Single Block or Fill Area)

**A) Single block (`mode_type: "set_block"`):**
```json
{
    "set": [
        {
            "mode": [
                { "mode_type": "set_block" },
                { "coordinates_1": [{ "~": "0" }, { "~": "1" }, { "~": "0" }] }
            ],
            "block": "minecraft:fire"
        }
    ]
}
```

**B) Fill area (`mode_type: "fill"`):**
```json
{
    "set": [
        {
            "mode": [
                { "mode_type": "fill" },
                { "coordinates_1": [{ "~": "-1" }, { "~": "-1" }, { "~": "-1" }] },
                { "coordinates_2": [{ "~": "1" }, { "~": "-1" }, { "~": "1" }] }
            ],
            "block": "minecraft:diamond_block",
            "harvestLevel": 2,
            "tests": [
                { "isAir": false, "type": "destroy", "filter": "white_wool" }
            ]
        }
    ]
}
```

**Coordinate syntax:** `"~"` means current position; `{ "~": "-1" }` means current + offset.

`harvestLevel` is optional and applies when `tests` sets `"type": "destroy"`: it selects the tool tier for drops (0 wooden, 1 stone, 2 iron, 3 diamond, 4 or higher netherite). If the block requires a better tool, it is not destroyed. Blocks that do not require a specific tool can still be destroyed at any tier, as in vanilla Minecraft. Without `harvestLevel`, the block is destroyed using the normal script behavior. `filter` may be a block ID to restrict affected blocks; `"no"`, `"none"`, or `"any"` means no block-ID filter. For projectile-hit scripts, use `was_hit` with `who: "block"` to run a block action only when the projectile hits a block.

Minecraft block, item, and entity IDs may omit the namespace: `"dirt"` is treated as `"minecraft:dirt"`. IDs with an explicit namespace, such as `"modid:custom_block"`, are matched as written.

**Fill `tests` fields:**
* `isAir` - `true`/`false`, only modify blocks matching air condition
* `type` - `destroy`, `keep`, `replace`
* `filter` - block ID filter (only blocks matching this ID are affected)
  
### `tp` - Teleport Entity

**A) Simple teleport:**
```json
{
    "tp": {
        "mode": [
            { "mode_type": "teleport" },
            { "coordinates": [{ "~": "0" }, { "~": "1" }, { "~": "0" }] }
        ]
    }
}
```

**B) Teleport with return after delay (`revive_teleport`):**
```json
{
    "tp": {
        "mode": [
            {
                "mode_type": "revive_teleport",
                "coordinates": [500, { "~": "15" }, 200],
                "return_delay_ticks": 60
            }
        ]
    }
}
```
*1 tick = 1/20 second. `return_delay_ticks: 60` = 3 seconds.*

`revive_teleport` also restores health, clears fire, and switches spectator mode back to survival.

**C) Teleport to another dimension:**
```json
{
    "tp": {
        "dimension": "end",
        "mode": [
            { "mode_type": "teleport", "coordinates": [100, 64, 0] }
        ]
    }
}
```

`dimension` is optional. If omitted, the entity stays in the dimension it is in when the teleport action runs, including after a delay. Use `overworld`, `nether`, or `end` for the vanilla dimensions, or a full dimension ID such as `minecraft:the_end` or `example:moon`.

### `${player}` placeholder

In `say` text and other formatted script text, `${player}` resolves to the name of the entity that triggered the action. In `command` actions, `${player}` and `$player` are both replaced with that entity's name:

```json
{ "command": "give ${player} diamond 1" }
```

### `summon` - Path Movement

The `summon` action can give a spawned mob a route using `path`, `speed`, and `after_path`. Routes can be written as absolute waypoints or with the legacy direction string:

```json
{
  "summon": {
    "type": "minecraft:zombie",
    "count": 1,
    "path": [[100, 64, 200], [105, 64, 200], [105, 64, 205]],
    "speed": 0.3,
    "after_path": "stop"
  }
}
```

Each waypoint is an absolute world position `[x, y, z]` or an object such as `{"x": 100, "y": 64, "z": 200}`. A single waypoint can be an object or coordinate triple. Minecraft's pathfinding navigates between points and chooses a walkable route around terrain; coordinates may include decimals.

`type` can also be an array of entity definitions. Each entry uses `entity` for the entity ID and may include `nbt` as an object or an array of objects; the NBT objects are combined and applied before the entity is added to the world. The `isBaby` boolean is applied to ageable entities directly and to other entities through their standard `IsBaby` NBT field (used by zombies, for example). String `type` values continue to work as before:

```json
{
  "summon": {
    "type": [
      {
        "entity": "minecraft:zombie",
        "nbt": [{ "isBaby": true }]
      }
    ],
    "path": "10xL15xF",
    "speed": 1,
    "after_path": "stop"
  }
}
```

Every definition in the `type` array is spawned; `count`, when set, repeats each definition.

Direction strings start at the mob's current block and always use fixed world coordinates, regardless of which way the mob is facing. Consecutive steps in the same direction are combined into one segment. Horizontal direction routes steer directly between their waypoints instead of asking Minecraft's pathfinder to choose a different route; walls or other obstructions can therefore prevent completion. Absolute waypoint arrays still use Minecraft pathfinding. Ground-navigation mobs spawned in the air wait until they land before starting the route, so the direction path is based on their landing position:

| Character | Direction |
|-----------|-----------|
| `l` / `L` | Left (-X) |
| `r` / `R` | Right (+X) |
| `u` / `U` | Up (+Y) |
| `d` / `D` | Down (-Y) |
| `f` / `F` | Forward (-Z) |
| `b` / `B` | Backward (+Z) |

Use `NxDirection` to repeat a direction, e.g. `4xL` means four blocks along -X. Commas and spaces between directions are optional; direction changes create new waypoints, so `frfr` makes a stepped route, not a straight diagonal. Vertical `U` / `D` segments and absolute waypoint arrays continue to use Minecraft navigation. Invalid directions, unreachable waypoints, or routes that take too long are reported in the log and stop safely.

To move an existing mob, use the `move` action:

```json
{
  "then": [
    {
      "move": {
        "path": [
          { "x": 100, "y": 64, "z": 200 },
          { "x": 110, "y": 64, "z": 200 }
        ],
        "speed": 0.5,
        "after_path": "wander"
      }
    }
  ]
}
```

`move` applies to the entity that triggered the script if it is a mob. In a custom mob's own `mobs.json` trigger, it routes that custom mob itself. Waypoint arrays and direction strings work the same way as for `summon`.

**Speed:**

The `speed` parameter is a positive movement-speed multiplier. It is used by direct movement for horizontal direction strings and by Minecraft navigation for waypoint arrays or vertical directions. Default is `0.25`; higher values make the entity move faster.

**After path behavior:**

The `after_path` parameter controls what the entity does after completing its path. Default is `"stop"`.

| Value | Behavior |
|-------|----------|
| `"stop"` | Holds the mob in place after the route, clearing movement and jumps while leaving unrelated AI enabled (default) |
| `"wander"` | Entity resumes normal AI behavior after the path |
| `"loop"` | Entity repeats the path from the beginning indefinitely |

**Example - looping path:**

```json
{
    "summon": {
        "type": "minecraft:zombie",
        "path": "frfr",
        "speed": 0.3,
        "after_path": "loop"
    }
}
```

The controller gives scripted movement priority over ordinary movement goals while the route is active. Each route is limited to 512 waypoints; `stop` continuously holds the mob still and clears jumps, while `wander` releases movement control back to its normal AI.

### `for` loops

Use a `for` action to repeat an action list a fixed number of times. It follows the familiar `for i in range(a)` idea: the index starts at `0` and stops before `a`. Write the loop variable in action text or values as `${i}`.

```json
{
  "then": [
    {
      "for": {
        "var": "i",
        "range": 5,
        "actions": [
          { "say": "Loop number ${i}" }
        ]
      }
    },
    { "say": "The loop is finished." }
  ]
}
```

This prints loop numbers `0` through `4`, then prints the final message. `range` can also be a number stored in a RadLink variable, for example `"range": "${loop_count}"`. The loop variable exists only inside that loop and does not change `variables.json`. For safety, one loop is capped at 1,000 repetitions and expansion is capped at 10,000 actions. A loop's actions are expanded in order, so a `wait` between them pauses the sequence as usual.

### `break` and `continue` - Control a loop

Put `{ "break": true }` or `{ "continue": true }` as its own action object inside a loop's `actions` to control the nearest enclosing loop. `break` exits that loop; `continue` skips the rest of the current iteration. They work with numeric `for`, `for_each_entity`, `for_each_block`, `while`, and `doWhile`, including inside nested `If`, `case`, or `run` actions. In `while`/`doWhile`, `continue` skips the rest of the current body; `break` stops future repetitions. A `wait` in a numeric `for` keeps the loop position, so either command still applies to the correct iteration after the wait.

For example, stop scanning when a creeper is found, skip zombies, and damage other nearby entities:

```json
{
  "for_each_entity": {
    "radius": 8,
    "actions": [
      {
        "If": { "entity": { "==": "minecraft:creeper" } },
        "Then": [{ "break": true }]
      },
      {
        "If": { "entity": { "==": "minecraft:zombie" } },
        "Then": [{ "continue": true }]
      },
      { "damage": 2 }
    ]
  }
}
```

The validator reports `break` or `continue` when used outside a loop.

### `while` loops

Use `while` to repeat actions once per server tick (up to 20 times per second) while its condition matches. `condition` starts with a logical operator (`and`, `or`, `not`, `xor`, `nand`, `nor`, or `xnor`), followed by one or more variable comparisons. `and` requires every comparison to match; `or` requires at least one; `not` negates exactly one comparison; `xor` requires an odd number of comparisons to match; `nand` is false only when all comparisons match; `nor` requires none to match; and `xnor` requires an even number to match. Each comparison reads the variable from `variables.json` and checks it against `equals`; it does not assign a value. `do` is an alias for `actions`.

For example, this checks that both `history` and `first` are currently `true` in `variables.json`:

```json
{
  "then": [
    {
      "while": {
        "condition": [
          { "type": "and" },
          { "variable": "history", "equals": true },
          { "variable": "first", "equals": true }
        ],
        "actions": [
          { "particle": { "type": "minecraft:happy_villager", "count": 1 } }
        ]
      }
    }
  ]
}
```

Change the operator type to `or` to continue while either comparison matches, or to `xor` to continue when an odd number match. `not` takes exactly one comparison, for example:

```json
{
  "while": {
    "condition": [
      { "type": "not" },
      { "variable": "history", "equals": true }
    ],
    "actions": [{ "say": "History is not enabled" }]
  }
}
```

The loop checks the variable once per server tick and runs its action list at most once per tick. Avoid chat messages or expensive actions in the body, since they repeat every tick. `wait`, `delay`, and `pause` are not supported inside a `while` body.

### `doWhile` loops

`doWhile` uses the same condition format and logical operators as `while`, but it always runs its `actions` once immediately when the action is reached. It then checks the condition; if it matches, the actions repeat once per server tick starting on the next tick. If it does not match, the loop ends after the first run. This means actions in the body may change variables before the first condition check.

```json
{
  "doWhile": {
    "condition": [
      { "type": "and" },
      { "variable": "history", "equals": true },
      { "variable": "first", "equals": true }
    ],
    "actions": [
      { "particle": { "type": "minecraft:happy_villager", "count": 1 } }
    ]
  }
}
```

As with `while`, `wait`, `delay`, and `pause` are not supported inside the loop body.

### `wait` / `delay` - Pause between actions

Insert a `wait` or `delay` action anywhere in a `then` array to pause execution before the next action. The pause supports the same time units as `eat_duration`:

| Format | Example | Meaning |
|--------|---------|---------|
| Plain number | `{ "wait": 100 }` | 100 ticks (5 seconds) |
| Seconds | `{ "wait": "2s" }` | 2 seconds |
| Minutes | `{ "delay": "1m" }` or `{ "delay": "1min" }` | 1 minute |
| Ticks (explicit) | `{ "wait": "40t" }` | 40 ticks |

**Example - delayed explosion:**

```json
{
  "then": [
    { "say": { "text": "Get ready..." } },
    { "wait": "2s" },
    { "say": { "text": "3..." } },
    { "wait": "1s" },
    { "say": { "text": "2..." } },
    { "wait": "1s" },
    { "say": { "text": "1..." } },
    { "wait": "1s" },
    { "explosion": { "radius": 5.0, "fire": true } }
  ]
}
```

**Example - delayed teleport:**

```json
{
  "then": [
    { "say": { "text": "Teleporting in 3 seconds..." } },
    { "delay": "3s" },
    { "tp": { "mode": [{ "mode_type": "teleport", "coordinates": [100, 64, 200] }] } }
  ]
}
```

When a `then` array contains `wait`, `delay`, or `pause`, the actions are executed sequentially across server ticks. Actions before the first wait execute immediately; after each wait, the next action waits for the specified duration or condition.

`wait` and `delay` also accept an object with `for` (or `duration` / `time`), `stop_if`, and `continue_if`. Conditions use the same format as a nested `If`. `stop_if` is checked before the wait starts and on every tick while waiting; if it matches, the current action queue and all actions after it are canceled. `continue_if` skips the wait if it already matches, or releases it early when it becomes true. If both a timer and `continue_if` are supplied, whichever happens first continues the queue.

```json
{
  "then": [
    { "wait": {
        "for": "10s",
        "stop_if": { "var": "global_abort", "==": 1 },
        "continue_if": { "var": "global_ready", "==": 1 }
    }},
    { "say": { "text": "The wait completed without being canceled." } }
  ]
}
```

Use `pause` for a temporary stop that resumes after a timer, a condition, or whichever happens first when both are provided. A condition-only pause waits until the condition matches; `stop_if` can still cancel the rest of the queue.

```json
{ "pause": { "for": "5s", "until": { "var": "global_ready", "==": 1 } } }
```

### `If`/`Then`/`Else` inside `then`

You can nest conditional execution directly inside `then` using `If`/`Then`. Add `Else` (or lowercase `else`) to run a fallback action list when the condition does not match:

```json
{
  "then": [
    {
      "If": { "var": "global_health", "<": 20 },
      "Then": [{ "effect": { "type": "speed", "duration": 100 } }],
      "Else": [{ "say": "Health is high enough." }]
    }
  ]
}
```

`Then` runs when `If` is true; otherwise `Else` runs if present. Without `Else`, a false condition does nothing. Both branches accept a single action object or an array of actions; conditions inside `If` use the same syntax as other script conditions.

---

## 7. Variables and Placeholders

### Variable Types

| Type | Prefix / ID | Scope | Persistence |
|------|-------------|-------|-------------|
| **Shared** | `global_`, namespaced ID such as `my_mod:quest`, or explicit `var:<ID>` | Entire world/server; accessible from any script file | Saved in `variables.json` |
| **Player / block scoped** | Plain ID not already present as a variable in `variables.json` | Bound to the triggering player UUID or block location | Saved in `variables.json` |

Any exact variable key already present in `variables.json` is shared: scripts can read or update it by that exact ID, regardless of which JSON file they are in. The reserved `functions` object stores function definitions and is not treated as a variable. Namespaced IDs are shared automatically. To create a shared variable with any other ID, use the `var:` prefix in `set`, `add`, conditions, or text placeholders; the prefix is syntax and is not stored as part of the ID. Plain unprefixed IDs that are not already stored keep the existing player/block-scoped behavior.

For example, one script can create a namespaced value and another can query or change it:

```json
{ "set": { "my_mod:quest_progress": 3 } }
```

```json
{
  "if": { "query": { "my_mod:quest_progress": { ">=": 3 } } },
  "then": [{ "add": { "my_mod:quest_progress": 1 } }]
}
```

For an arbitrary ID that is not namespaced, explicitly mark it, for example `{ "set": { "var:quest.progress": 3 } }`, `{ "var": "var:quest.progress", ">=": 3 }`, or `${var:quest.progress}`.

### Placeholders in Text

Use `${variable_name}` inside text fields to insert a variable or a built-in value. This works in script messages/commands, custom item and mob names, item lore, HUD text, and custom menu labels.

```json
{ "say": { "text": "Current atmosphere: ${global_atmosphere}" } }
```

Placeholder syntax also supports `(variable_name)`:
```
${global_atmosphere}   or   (global_atmosphere)
```

Built-in text placeholders include `${player}` (automatic player/entity name), `${x}`, `${y}`, `${z}` (automatic block coordinates), `${coordinates}` (all three coordinates), `${dimension}` (dimension ID), and `${uuid}`. Aliases include `${player_name}`, `${player_x}`, `${player_y}`, `${player_z}`, `${coords}`, `${position}`, `${world}`, and `${player_uuid}`. Automatic placeholders use the local player in client text and the script's triggering entity (or action position for coordinates) in server scripts.

To refer to a particular username, use `${player:Steve}` for that player's name, or add a property after a dot: `${player:Steve.x}`, `${player:Steve.y}`, `${player:Steve.z}`, `${player:Steve.coordinates}`, `${player:Steve.dimension}`, or `${player:Steve.uuid}`. This works in the same dynamic text fields as the automatic placeholders. The server resolves properties for online players across dimensions; client-side coordinates and other live properties are available only while that player entity is loaded by the client. If a selected player's live property is unavailable, the placeholder is left unchanged instead of being replaced with `0`.

For example, an item in `items.json` can be named `"${player}'s compass at ${player:Steve.coordinates}"`: the first placeholder follows the current local player; the second always selects Steve.

```json
{
  "id": "owner_compass",
  "name": "${player}'s compass at ${coordinates}",
  "maxStackSize": 1
}
```

### Reusable functions (`call`)

Use a function when the same group of actions is needed in more than one script. For example, put this definition in `radlink/variables.json`:

```json
{
  "functions": {
    "report_ore_break": {
      "params": ["ore_name"],
      "actions": [
        {
          "say": {
            "text": "${player} broke ${ore_name} at ${block_x}, ${block_y}, ${block_z}."
          }
        }
      ]
    }
  }
}
```

Then call it from `radlink/global.json`. This example reports when a player breaks diamond ore:

```json
[
  {
    "trigger": "block_break",
    "if": {
      "block": { "==": "minecraft:diamond_ore" }
    },
    "then": [
      {
        "call": {
          "function": "report_ore_break",
          "args": { "ore_name": "diamond ore" }
        }
      }
    ]
  }
]
```

When diamond ore is broken, RadLink runs the function's `say` action. `${ore_name}` is replaced with the argument `diamond ore`; `${player}` and the block coordinates are filled in from the event. To reuse the same function for another ore, add another `block_break` entry and pass a different `ore_name`.

Each function has an optional `params` list and a required `actions` list. Function arguments replace matching `${name}` or `$(name)` placeholders in those actions. A placeholder occupying the whole JSON value keeps its original type, so a numeric argument stays numeric; other placeholders such as `${player}` remain for normal runtime resolution. Functions can call other functions, but recursion is rejected and expansion is limited to 16 nested calls. Function bodies run as if their actions were written at the call site, in order, and do not return a value. The validator checks function names, required arguments, and unknown arguments.

### `variables.json`

Variable values are managed automatically by the mod. Keep function definitions alongside them; RadLink preserves the `functions` object whenever it saves variables. For example:

```json
{
  "global_atmosphere": 150.0,
  "global_last_day": 12.0,
  "heat_<dimension>_<x>_<y>_<z>": 45.0,
  "entity_disease_progress_<UUID>": 3.0,
  "functions": {}
}
```

Put function definitions inside `functions`, as in the example above. RadLink preserves this object when it saves variable values.

---

## 8. Branching Logic (`case`)
```json
[
    {
        "id": "atmosphere_checker",
        "name": "atmosphere_checker",
        "maxStackSize": 1,
        "trigger": "right_click",
        "then": [
            {
               "If": { "entity": { "==": "player" } },
               "Then": [
                   {
                      "case": [
                         {
                            "If": { "query": { "global_atmosphere": { ">=": 100 } } },
                            "Then": [
                               { "say": { "text": "Critical atmospheric level!" } }
                            ]
                         },
                         {
                            "If": { "query": { "global_atmosphere": { ">=": 50 } } },
                            "Then": [
                               { "say": { "text": "Atmosphere is normal." } }
                            ]
                         }
                      ]
                   }
               ]
            }
        ]
    }
]
```

---

## 9. Creating Custom Mobs

RadLink custom mobs let you define basic attributes and behavior, then provide a model, PNG texture, and optional idle, walk, and attack animations. The mob definition, model, and texture are read during startup; restart the game/server after changing them.

Fabric registers the same `mobs.json` definitions as Forge, including the mob entity, configured attributes and AI, sound events, `trigger.detected` actions, spawn eggs, custom models/animations, and `drop_table`. As with Fabric items and blocks, the server's content must be available to the client before startup: after the first server sync, fully restart the client so it registers the custom entity before reconnecting. Natural spawn rules are not generated; use `/summon radlink:<id>` or the configured spawn egg.

### Where to put model and animation files

All custom mob files go in the `radlink` folder inside the world folder:

- Single-player world: `.minecraft/saves/<world_name>/radlink/`
- Server: `<server_world_folder>/radlink/` (the world folder is usually named `world`)

For a mob with `"id": "heat_core"`, the folder structure looks like this:

```text
<world_folder>/radlink/
├── mobs.json
└── assets/
    └── radlink/
        ├── models/
        │   └── entity/
        │       ├── heat_core.bbmodel    # or heat_core.jem or heat_core.json
        ├── animations/
        │   └── entity/
        │       └── heat_core.json        # optional RadLink animations for JSON/JEM models
        └── textures/
            └── entity/
                └── heat_core.png
```

Replace `<world_folder>` with your actual world folder; do not include the angle brackets in the folder name. The model filename must match the mob's `id`. For `.bbmodel`, animations are stored inside the model file, so no separate animation file is needed. The `.java` file exported by Blockbench is Java source code for a mod project; it is not a standalone animation asset that RadLink loads from the world folder. RadLink reads the animation data from the `.bbmodel` itself. For RadLink JSON models and `.jem`, `animations/entity/heat_core.json` is an optional RadLink-specific animation file.

On a server, these files must be placed in the server's world folder. RadLink sends them to connecting clients. In single-player, place them in that world's folder.

### Define the mob

Create the mob list in `<world_folder>/radlink/mobs.json`. Each entry registers a summonable mob as `radlink:<id>`:

```json
[
  {
    "id": "heat_core",
    "name": "Heat Core",
    "max_health": 40,
    "movement_speed": 0.22,
    "attack_damage": 6,
    "armor": 10,
    "follow_range": 20,
    "hitbox_width": 0.9,
    "hitbox_height": 1.6,
    "can_be_hurt": true,
    "can_be_hurt_by_players": true,
    "can_be_knocked_back": true,
    "can_be_pushed": true,
    "can_be_pushed_by_explosions": true,
    "can_move": true,
    "can_jump": true,
    "afraid_of_water": false,
    "arthropod": false,
    "undead": false,
    "zombified_piglin_anger": false,
    "has_gravity": true,
    "despawn": true,
    "can_be_fished": true,
    "behavior": "neutral",
    "look_at_player": true,
    "random_look_around": true,
    "spawn_egg": true,
    "spawn_egg_background_color": "#D29B54",
    "spawn_egg_highlight_color": "#F5E9CE",
    "model_scale": 1.0,
    "shadow_size": 0.5,
    "head_rotation_pivot_offset": [0.0, 4.0, 0.0],
    "texture": "entity/heat_core",
    "ambient_sound": "minecraft:entity.blaze.ambient",
    "hurt_sound": "minecraft:entity.blaze.hurt",
    "death_sound": "minecraft:entity.blaze.death",
    "step_sound": "minecraft:entity.blaze.shoot"
  }
]
```

Options for each `mobs.json` entry:

| Field | Default |Description |
|---|---:|---|
| `id` | required |Lowercase entity ID, used as `/summon radlink:<id>`. |
| `name` | Minecraft default |Display name of the mob. |
| `max_health` | `20` |Maximum health points. |
| `movement_speed` | `0.25` |Movement speed attribute. |
| `attack_damage` | `2` |Melee damage attribute. |
| `armor` | `0` |Armor points that reduce incoming damage. Each armor icon represents 2 points (for example, `10` shows 5 icons). |
| `follow_range` | `16` |Distance used to find/track targets. |
| `hitbox_width`, `hitbox_height` | `0.6`, `1.8` |Collision and selection box, in blocks. |
| `behavior` | `passive` |`passive`, `neutral` (retaliates when hurt), or `hostile` (targets players). Neutral/hostile mobs use melee attacks. |
| `can_be_hurt` | `true` |`false` makes the mob immune to damage. |
| `can_be_hurt_by_players` | `true` |`false` blocks damage caused by players, including player-owned projectiles, while other damage sources still work. |
| `can_be_knocked_back` | `true` |`false` gives full resistance to damage knockback. |
| `can_be_pushed` | `true` |`false` prevents physical pushing from entity collisions without disabling the mob's own movement or AI. |
| `can_move` | `true` |`false` disables walking/attack movement and prevents pushes/knockback from moving the mob. It can still fall if gravity is enabled. |
| `can_jump` | `true` |`false` prevents the mob from jumping, including jumps triggered by its AI. |
| `can_be_pushed_by_explosions` | `true` |`false` prevents explosion knockback without preventing explosion damage. |
| `afraid_of_water` | `false` |Gives the mob Enderman-like water sensitivity: it avoids water while pathfinding and takes damage in water or rain. |
| `arthropod` | `false` |Gives the mob Minecraft's arthropod type, including Bane of Arthropods interactions. Cannot be combined with `undead: true`. |
| `undead` | `false` |Gives the mob Minecraft's undead type, including Smite, healing/harming potion behavior, and undead-targeting interactions. Cannot be combined with `arthropod: true`. |
| `zombified_piglin_anger` | `false` |When hurt, the mob targets its attacker and nearby custom mobs with this option enabled join the retaliation. |
| `has_gravity` | `true` |`false` disables gravity so the mob stays at its current height; this does not add flying AI. |
| `despawn` | `true` |`false` prevents natural despawning when the mob is far from players. |
| `can_be_fished` | `true` |`false` prevents the fishing hook from reeling the mob in. |
| `look_at_player` | `true` |Whether the mob looks at nearby players. |
| `random_look_around` | `true` |Whether the mob uses vanilla AI to turn its head and look around on its own. |
| `model_scale`, `shadow_size` | `1`, `0.5` |Rendered model scale and shadow size; model scale does not resize the hitbox. |
| `head_rotation_pivot_offset` | `[0, 0, 0]` |Offsets the head's rotation pivot as `[x, y, z]` model units for Blockbench models, without moving it at rest. Positive Y raises the pivot; `16` model units equal one block. |
| `texture` | `entity/<id>` |Texture path, relative to `assets/radlink/textures/`, without `.png`. |
| `model_format` | `json` |Model file format: `json` (`<id>.json`), `jem` (`<id>.jem`), or `bbmodel` (`<id>.bbmodel`), stored in `assets/radlink/models/entity/`. |
| `idle_animation`, `walk_animation`, `attack_animation` | `idle`, `walk`, `attack` |Animation names. For `bbmodel`, these select embedded Blockbench animations for idle, movement, and successful melee hits; an `animation.` prefix is optional. The other formats use RadLink animation keys; omit unused tracks from the animation definition. |
| `ambient_sound`, `hurt_sound`, `death_sound`, `step_sound`, `attack_sound` | *(vanilla/default)* |Optional registered sound event ID, such as `minecraft:entity.zombie.hurt` or `modid:entity.example`. A missing or empty field keeps the parent entity's default sound; an ID without a namespace uses `minecraft`. `attack_sound` plays after a successful melee hit or configured projectile launch. |
| `spawn_egg` | `false` |`true` registers a spawn egg in the RadLink creative tab; it also works in-world and in dispensers. |
| `spawn_egg_background_color`, `spawn_egg_highlight_color` | `#D29B54`, `#F5E9CE` |Six-digit RGB hex colors (`#RRGGBB`, `RRGGBB`, or `0xRRGGBB`) for the egg's two tinted layers. |
| `detection_range` | `16` |Radius in blocks for a configured `trigger.detected` condition. |
| `trigger_cooldown_ticks` | `20` |Minimum ticks between executions of a mob's `then` actions while its detected entity remains nearby. |
| `intelligence` | `0.0` |Shooting accuracy bonus from `0.0` (no bonus) to `0.9` (maximum accuracy). Reduces the `inaccuracy` value in `Shoot` actions: `finalInaccuracy = baseInaccuracy * (1.0 - intelligence)`, clamped to a minimum of `0.1`. For example, `intelligence: 0.5` halves the inaccuracy, making the mob shoot twice as accurately|
| `animation_speed` | `1.0` |Multiplier for all mob animation speeds. Value of `1.0` is normal speed, `1.5` plays animations 1.5× faster, `0.5` plays them half speed. Affects idle, walk, and attack animations. |
| `drop_table` | *(none)* |Array of drop entries - each entry defines an item, drop chance, and quantity range. See [Mob Drop Table](#mob-drop-table-drop_table) below. |

Set both `can_move` and `has_gravity` to `false` for a stationary mob that hovers at the height where it was spawned. Spawn mobs with `/summon radlink:<id>`; natural spawn rules are not generated.

### Mob Drop Table (`drop_table`)

Define what items a mob drops when killed using the `drop_table` field in `mobs.json`. Each entry specifies an item, a drop chance (0.0–1.0), and an optional quantity range. You can also add XP (experience) drops using the `"type": "xp"` entry type.

**Item drop parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| `item` / `id` | `string` | Item registry ID, e.g. `"minecraft:iron_ingot"` or `"radlink:custom_item"`. |
| `chance` | `number` | Drop probability from `0.0` (never) to `1.0` (always). Defaults to `1.0`. |
| `count` | `int` or `[int, int]` | Number of items dropped. A single number drops that exact amount. An array `[min, max]` drops a random amount between min and max (inclusive). Defaults to `1`. |

**XP drop parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| `type` | `string` | Set to `"xp"` or `"experience"` to define an XP drop entry. |
| `count` | `int` or `[int, int]` | Amount of XP dropped. A single number drops that exact amount. An array `[min, max]` drops a random amount between min and max (inclusive). Defaults to `0` (no XP dropped). |
| `unit` | `string` | XP unit type: `"points"` (XP points, default) or `"levels"` (Minecraft experience levels). When set to `"levels"`, the `count` value is converted to XP points using Minecraft's level formula. |
| `chance` | `number` | Drop probability from `0.0` (never) to `1.0` (always). Defaults to `1.0`. |

**Drop table example (items only):**

```json
{
  "id": "heat_core",
  "name": "Heat Core",
  "max_health": 40,
  "behavior": "neutral",
  "drop_table": [
    {
      "item": "minecraft:iron_ingot",
      "chance": 1.0,
      "count": [1, 3]
    },
    {
      "item": "minecraft:gold_nugget",
      "chance": 0.5,
      "count": 2
    },
    {
      "item": "minecraft:blaze_rod",
      "chance": 0.1
    }
  ]
}
```

**Drop table example (items + XP):**

```json
{
  "id": "heat_core",
  "name": "Heat Core",
  "max_health": 40,
  "behavior": "neutral",
  "drop_table": [
    {
      "item": "minecraft:iron_ingot",
      "chance": 1.0,
      "count": [1, 3]
    },
    {
      "type": "xp",
      "count": [10, 30],
      "unit": "points",
      "chance": 1.0
    },
    {
      "type": "xp",
      "count": 1,
      "unit": "levels",
      "chance": 0.3
    }
  ]
}
```

In this example, the Heat Core always drops 1–3 iron ingots, always drops 10–30 XP points, and has a 30% chance to drop 1 experience level (which equals a certain number of XP points based on the player's current level).

Dropped items appear as entity drops at the mob's death location and can be picked up by nearby players. XP drops appear as experience orbs that the player can collect by walking over them.

**Looting support:** If the mob is killed by a player holding a weapon enchanted with Looting, the drop chance for each entry is increased by 1% per Looting level (e.g., Looting III adds 3% to every drop chance, capped at 100%). This matches vanilla Minecraft's Looting behavior and applies to both item and XP drops.

### Keyboard and Mouse Input (`keyPress`)

Checks whether the player is holding a keyboard or mouse button, or has just scrolled the mouse wheel. Works in any condition block (`if`) where an entity (player) is available.

**Supported keys:**

| Key name | Description |
|----------|-------------|
| `a` – `z` | Any letter of the English alphabet (case-insensitive) |
| `0` – `9` | Number keys |
| `f1` – `f25` | Function keys |
| `left_control` | Left Ctrl key |
| `right_control` | Right Ctrl key |
| `control` | Either Ctrl key (left or right) |
| `left_shift`, `right_shift` | Individual Shift keys |
| `shift` | Either Shift key |
| `left_alt` | Left Alt key |
| `right_alt`, `altGr`, `alt_gr` | Right Alt key, including the AltGr aliases |
| `alt` | Either Alt key (left or right) |
| `left_super`, `right_super`, `super` | System/Windows (or Command) keys |
| `tab` | Tab key |
| `caps_lock` | Caps Lock key |
| `escape`, `enter`, `space`, `backspace` | Main control keys |
| `insert`, `delete`, `home`, `end`, `page_up`, `page_down` | Navigation keys |
| `left`, `right`, `up`, `down` | Arrow keys |
| `print_screen`, `scroll_lock`, `pause`, `num_lock`, `menu` | Other standard keys |
| `apostrophe`, `comma`, `minus`, `period`, `slash`, `semicolon`, `equal`, `left_bracket`, `backslash`, `right_bracket`, `grave_accent` | Punctuation keys |
| `kp_0` – `kp_9`, `kp_decimal`, `kp_divide`, `kp_multiply`, `kp_subtract`, `kp_add`, `kp_enter`, `kp_equal` | Numeric keypad keys |
| `m1` – `m8` | Mouse buttons 1–8 (`m1` is left, `m2` is right, `m3` is middle; extra buttons depend on the mouse) |
| `scroll_up`, `scroll_down` | Vertical mouse-wheel movement; stays active briefly so server-side scripts can detect it |
| `scroll_left`, `scroll_right` | Horizontal mouse-wheel movement, when supported by the mouse |

Mouse button aliases include `mouse1`–`mouse8`, `left_mouse`, `right_mouse`, and `middle_mouse`. Keypad aliases include `numlock` for `num_lock` and `divide`/`keypad_divide`/`numpad_divide` for `kp_divide`; `slash` refers to the slash key on the main keyboard.

**Simple form - check one key:**

```json
{
  "if": {
    "who": "entity",
    "entity": { "==": "player" },
    "keyPress": "m1"
  },
  "then": [
    { "say": "Left mouse button is pressed!" }
  ]
}
```

**Detect a mouse-wheel scroll:**

```json
{
  "if": {
    "who": "entity",
    "entity": { "==": "player" },
    "keyPress": "scroll_up"
  },
  "then": [
    { "say": "The mouse wheel was scrolled up!" }
  ]
}
```

**Check with comparison operators:**

```json
{
  "if": {
    "who": "entity",
    "keyPress": { "==": "control" }
  },
  "then": [
    { "say": "Ctrl is held!" }
  ]
}
```

**Check multiple keys (any one pressed):**

```json
{
  "if": {
    "who": "entity",
    "keyPress": ["a", "b", "c"]
  },
  "then": [
    { "say": "A, B, or C is pressed!" }
  ]
}
```

**Negation - check a key is NOT pressed:**

```json
{
  "if": {
    "who": "entity",
    "keyPress": { "!=": "shift" }
  },
  "then": [
    { "say": "Shift is NOT pressed" }
  ]
}
```

Key names are case-insensitive: `"CapsLock"`, `"caps_lock"`, and `"CAPS_LOCK"` all work; `"altGr"` and `"alt_gr"` both match the right Alt key. Mouse scroll names are `scroll_up`, `scroll_down`, `scroll_left`, and `scroll_right`; each is a short pulse rather than a held input. When you use `"control"`, `"shift"`, `"alt"`, or `"super"` without specifying left/right, the condition is true if either side is pressed.

### Add mob triggers and actions

Mobs can detect nearby entities and run actions from their own `mobs.json` entry. The current trigger is `detected.type`; the value can be an entity ID such as `zombie` or `minecraft:zombie`. The mob checks within `detection_range` and runs the actions no more often than `trigger_cooldown_ticks`:

```json
{
  "detection_range": 16,
  "trigger_cooldown_ticks": 20,
  "trigger": {
    "detected": { "type": "minecraft:zombie" }
  },
  "then": [
    { "animation": "attack" },
    { "sound": "arrow.shoot" },
    {
      "Shoot": {
        "projectile": "minecraft:arrow",
        "in": "trigger",
        "speed": 1.5,
        "damage": 2.0,
        "inaccuracy": 1.0
      }
    }
  ]
}
```

`animation` plays the mob's configured `attack_animation`; `sound` accepts a sound ID (including the shorthand `arrow.shoot`) or an object such as `{ "id": "minecraft:entity.arrow.shoot", "volume": 1, "pitch": 1 }`. `Shoot` creates the specified vanilla projectile, assigns the custom mob as its owner, and aims it at the detected entity when `"in": "trigger"` is set. The `damage` field sets the **final damage** the projectile deals (for `AbstractArrow`-based projectiles like arrows, the internal `baseDamage` is automatically divided by `speed` so that `speed × baseDamage = damage`). Other `then` entries are processed by RadLink's regular script action engine.

### Add visibility conditions (`if`)

Before running the `then` actions, the mob can check a visibility condition with `"if"`. This lets you require line-of-sight to the target or allow the mob to see through walls:

```json
{
  "detection_range": 16,
  "trigger_cooldown_ticks": 20,
  "trigger": {
    "detected": { "type": "minecraft:zombie" }
  },
  "if": {
    "see": "trigger"
  },
  "then": [
    { "animation": "attack" },
    { "sound": "arrow.shoot" },
    {
      "Shoot": {
        "projectile": "minecraft:arrow",
        "in": "trigger",
        "speed": 1.5,
        "damage": 2.0,
        "inaccuracy": 1.0
      }
    }
  ]
}
```

| Condition | Behavior |
|-----------|----------|
| `"see": "trigger"` | Requires clear line-of-sight to the detected entity. The mob will not act if walls or other blocks block the view. |
| `"see": { "target": "trigger", "throughWalls": true }` | Allows the mob to see the target through walls. The actions will run even if there is no direct line-of-sight. |

The `"if"` block is optional. When omitted, the mob runs its actions whenever the trigger condition is met, regardless of visibility.

### Import a Blockbench model

Set the model format in the mob's `mobs.json` entry. For example:

```json
{
  "id": "heat_core",
  "name": "Heat Core",
  "model_format": "bbmodel",
  "idle_animation": "idle",
  "walk_animation": "walk",
  "attack_animation": "attack",
  "texture": "entity/heat_core"
}
```

For `.bbmodel`:

1. In Blockbench, create a model using the **Modded Entity** format and save it as `heat_core.bbmodel`.
2. Put the model file here: `<world_folder>/radlink/assets/radlink/models/entity/heat_core.bbmodel`.
3. Export the PNG texture separately and put it here: `<world_folder>/radlink/assets/radlink/textures/entity/heat_core.png`.
4. Add the `model_format`, `idle_animation`, `walk_animation`, and `attack_animation` fields to the mob entry. Each value must match an animation name in Blockbench. `idle_animation` plays while standing, `walk_animation` while moving, and `attack_animation` when the mob successfully hits a target. For example, set `attack_animation` to `attack` or `animation.attack` for an animation named `attack`.
5. Restart the world or server.

The `.bbmodel` importer supports bones, cubes, per-face UVs, and position, rotation, and scale animations embedded in the Blockbench project. It supports the `Modded Entity` project format, including its `modded_entity_flip_y` coordinate setting. PNG textures are not extracted automatically; export the texture separately and make sure the `texture` path in `mobs.json` matches the PNG's name and location. Cubes are supported, but arbitrary meshes and planes are not. Animations exported as `.java` source are not needed: keep them in the `.bbmodel` and select their names in `mobs.json`.

For `.jem`, use the same model folder but name the file `heat_core.jem`, and set `"model_format": "jem"` in `mobs.json`. JEM imports the model and texture coordinates, but not animations. To add animations, create a separate RadLink file at `<world_folder>/radlink/assets/radlink/animations/entity/heat_core.json`; an example is provided below in the "Add animations" subsection.

If `"model_format": "json"` is specified or omitted, RadLink uses its own model at `assets/radlink/models/entity/heat_core.json`. Optional animations for this format are defined in `assets/radlink/animations/entity/heat_core.json`.

### Make the model

For the example mob with `"id": "heat_core"`, create `<world_folder>/radlink/assets/radlink/models/entity/heat_core.json`:

```json
{
  "texture_width": 64,
  "texture_height": 64,
  "bones": [
    {
      "name": "body",
      "pivot": [0, 0, 0],
      "cubes": [
        { "origin": [-4, -12, -2], "size": [8, 12, 4], "uv": [0, 0] }
      ],
      "children": [
        {
          "name": "head",
          "pivot": [0, -12, 0],
          "cubes": [
            { "origin": [-3, -6, -3], "size": [6, 6, 6], "uv": [0, 16] }
          ]
        }
      ]
    }
  ]
}
```

Each bone can have a `pivot`, starting `rotation` in degrees, `cubes`, and nested `children`. Bone names must be unique; a bone named `head` follows the mob's head look direction. Cube `origin`, `size`, and bone `pivot` are `[x, y, z]` in model units (16 units equal one block); model Y increases downward. The cube origin and its size describe its box, while the pivot is the point around which its bone rotates.

### Draw a texture that fits the model

The texture is an atlas: one flat PNG containing the painted surfaces of every cube. It is not a picture of the whole mob. For the example, make a **64 × 64 pixel RGBA PNG** named `<world_folder>/radlink/assets/radlink/textures/entity/heat_core.png`; the `texture_width` and `texture_height` in the model must match the PNG's actual dimensions. If the `texture` field in `mobs.json` is omitted, the texture defaults to `entity/<id>`. Otherwise it is a resource path without `textures/` or `.png` (for example `entity/heat_core`).

For each cube, `uv: [u, v]` is the pixel coordinate of the **top-left corner of that cube's UV net** on the atlas. RadLink uses Minecraft Java's standard box UV layout: the six faces are packed as a rectangular strip, not independently positioned. If a cube has size `[X, Y, Z]`, its net needs `2 * (X + Z)` pixels in width and `Y + Z` pixels in height. The side faces occupy the middle `Y` rows; the top and bottom face strips each occupy `Z` rows. For example, the body above has size `[8, 12, 4]`, so its net is **24 × 16 pixels** starting at `[0, 0]`.

The body net can be thought of as two aligned strips (each row is schematic):

```text
Caps:  u=0    [empty 4][  top 8  ][ bottom 8 ][empty 4]   (4 px high)
Sides: u=0    [west 4][ north 8 ][ east 4 ][ south 8 ]    (12 px high)
```

In the diagram, the four side faces span `Y` pixels vertically and have widths `Z, X, Z, X`; the two cap faces are `X × Z`. Minecraft's standard layout determines which edge of each face touches each neighboring edge. Paint the adjacent edge pixels consistently so there are no visible color seams when the cube is assembled. This same rule applies to the head cube, whose `[0, 16]` UV and `[6, 6, 6]` size require a **24 × 12 pixel** net.

Practical workflow:

1. Decide the cube sizes and atlas dimensions first. Keep each cube's full net inside the atlas and give different cubes separate, non-overlapping UV rectangles. UV coordinates and sizes are in pixels, not model units.
2. In your pixel-art editor, create a transparent PNG at the exact atlas dimensions. Draw each cube's six faces in its allocated rectangle, using the net dimensions above. Use crisp pixels; if your editor has scaling/interpolation options, use nearest-neighbor when zooming or resizing.
3. Use a consistent orientation and lighting convention across faces (for example, slightly lighter top and darker underside). Mark face boundaries temporarily in a separate layer if helpful, then remove the guide layer before exporting.
4. Export as PNG with the exact filename and dimensions. Alpha transparency can make texels transparent, but it does not remove a geometric face from a cube.
5. Start the server and client and test with `/summon radlink:heat_core`. Check every side and the top/bottom in-game; UV misalignment, stretched art, and seams are easiest to catch by rotating around the mob. Adjust UV placement or artwork and restart to reload.

Avoid putting a UV rectangle partly outside the atlas or overlapping another cube's rectangle: that produces clipped or shared artwork. A larger atlas provides more pixels for details, but does not change model dimensions. A larger cube UV net provides more texture pixels for that cube; it does not automatically scale the geometry. RadLink's own JSON format uses one shared UV origin per cube and the fixed Minecraft box layout; use the `.bbmodel` importer when the model needs independent UVs for each face.

### Add animations

For the RadLink JSON model and `.jem`, optional RadLink animations go in `<world_folder>/radlink/assets/radlink/animations/entity/heat_core.json`. This JSON format is only for those model formats. For `.bbmodel`, animations are embedded in the Blockbench project; select their names with `idle_animation`, `walk_animation`, and `attack_animation` in `mobs.json`. RadLink blends idle and walk animations based on movement and plays the attack animation after the mob lands a melee hit. Do not copy Blockbench's generated `.java` source into the world's `animations/entity` folder. In RadLink animation JSON, times are in ticks; keyframe values are `[x, y, z]`, with rotations in degrees, positions in model units, and scales as multipliers:

```json
{
  "animations": {
    "idle": {
      "loop": true,
      "length_ticks": 20,
      "bones": {
        "head": {
          "rotation": [
            { "time": 0, "value": [0, 0, -4] },
            { "time": 10, "value": [0, 0, 4] },
            { "time": 20, "value": [0, 0, -4] }
          ]
        }
      }
    },
    "walk": {
      "loop": true,
      "length_ticks": 10,
      "bones": {
        "body": {
          "rotation": [
            { "time": 0, "value": [-4, 0, 0] },
            { "time": 5, "value": [4, 0, 0] },
            { "time": 10, "value": [-4, 0, 0] }
          ]
        }
      }
    }
  }
}
```