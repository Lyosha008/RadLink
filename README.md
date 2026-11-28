# RadLink Mod Documentation

RadLink is a Minecraft Forge mod that lets you create custom items, mobs, events, blocks, armor, effects, and fully customize the game's Main Menu using flexible JSON configurations and a built-in script engine.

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
    - [Block Break (`block_break`)](#block-break-block_break)
    - [Item Crafting (`item_craft`)](#item-crafting-item_craft)
    - [Custom Tools](#custom-tools)
    - [`query` vs `calc` - What's the Difference?](#query-vs-calc--whats-the-difference)
    - [Complete Condition Reference](#complete-condition-reference)
6. [Actions (`then` / `Then`)](#6-actions-then--then)
    - [Wait / Delay between actions](#wait--delay--pause-between-actions)
7. [Variables and Placeholders](#7-variables-and-placeholders)
8. [Branching Logic (`case`)](#8-branching-logic-case)
9. [Creating Custom Mobs](#9-creating-custom-mobs)
---

## 1. Folder Structure and File Locations

Script and content files are stored with the world/server data. For multiplayer, RadLink transfers the server's content to the client during the Forge connection handshake, before registry synchronization. Use `/radlink reload` to reload client GUI configuration and textures that are already available locally without reconnecting.

### A) Single-Player Worlds
```
run/saves/<World_Name>/radlink/
```

### B) Automatically synchronized multiplayer content
```
<Minecraft game folder>/radlink/servers/<sanitized server address>/pack-<content hash>-<transfer id>/
```
Every character except English letters, digits, `_`, and `-` in the configured address is replaced with `_`. The port is part of the address and therefore part of the folder name. For example, `RadLink.aternos.me:29550` becomes:
```
<Minecraft game folder>/radlink/servers/RadLink_aternos_me_29550/
```
Clients do not need to copy these files manually. Only RadLink definitions, `pack.mcmeta`, and files under `assets/` or `data/` are transferred; unrelated files and `variables.json` are not sent.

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
| `variables.json` | Dynamic world variable storage |
| `pack.mcmeta` | Metadata for datapack / resource pack |

### Custom Scripts (`custom/` folder)

The `custom/` folder inside `radlink/` lets you add your own scripts without editing `global.json`. Simply place any `.json` file in this folder — RadLink loads all of them automatically on every tick.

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

- **`command` action is blocked** — custom scripts cannot execute Minecraft commands directly.
- All other actions (`say`, `set`, `add`, `effect`, `particle`, `spawn`, `teleport`, `sound`, etc.) work normally.
- All conditions (`who`, `entity`, `block`, `query`, `calc`, `timeCycles`, `keyPress`, etc.) work normally.

This allows players to create and share custom scripts safely without risking server abuse through command execution.

### Custom crafting recipes

Recipes use Minecraft's standard datapack recipe JSON format. Put each recipe in:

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

RadLink creates a default shapeless recipe using one diamond for each custom item if its recipe file does not exist yet. To provide your own recipe, create `<item_id>.json` in the recipes folder before starting/loading the world; an existing file is kept and used instead of the default. Recipes and their files are included in multiplayer content synchronization.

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

`actions` can contain RadLink script action objects. The `chat_message` action shown above sends its `say` text to the command source. Run `/reload` or `/radlink reload` after changing command JSON files. These files are included in multiplayer content synchronization.

### Custom items and item models

Define ordinary items, food, projectile items, and tools in the root `radlink/items.json` file as a JSON array. IDs are normalized to lowercase, and spaces become underscores; use simple IDs made of letters, digits, and underscores. An ID without a colon becomes `radlink:<id>`. To choose another registry namespace, write it before a colon, for example `my_mod:Crr` becomes `my_mod:crr`:

`maxStackSize` is optional and defaults to `64`.

```json
[
  {
    "id": "copper_token",
    "maxStackSize": 64
  }
]
```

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

Food fields (`item_type`, `nutrition`, `saturation`, `eat_duration`), tool fields (`tool_tier`, `hoe_block`, `hoe_replacement`), and item interaction scripts are described in [Script System Basics](#4-script-system-basics). A thrown item is configured with `"item_type": "projectile"`; it uses the snowball projectile entity and its hit scripts. Tools are configured with `"item_type": "hoe"`, `"pickaxe"`, `"shovel"`, `"axe"`, or `"sword"`. This JSON option does not define a separate projectile entity, flight animation, or independent projectile model. Its item icon/model is configured like any other item above.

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

Supported block fields are `id`, `name`, `maxStackSize`, `hardness`, `resistance`, `directional`, `collision`, `emitsLight`, and `lightLevel`. `collision` controls whether entities collide with the block and defaults to `true` for regular blocks and `false` for crops. Set it to `false` to walk through a regular block or `true` to make a crop solid. Set `emitsLight` to `true` to enable block light, then set `lightLevel` from 0 to 15 (default 15); without `emitsLight: true`, the block does not emit light. Hardness and resistance control breaking and explosion resistance. A normal block uses the same texture on every face. RadLink creates a default cube model, blockstate file, and item model if the corresponding files do not exist. This creates a basic solid block that drops itself; `blocks.json` does not configure block inventories, special drop tables, sounds, or other block behavior. Use a `who: "block"` script in `global.json` for supported script behavior.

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

Names are supplied by Minecraft language files; the JSON `name` field is not a general-purpose display-name setting. Add translations to `assets/radlink/lang/en_us.json` (or another locale), for example:

```json
{
  "item.radlink.copper_token": "Copper Token",
  "block.radlink.copper_panel": "Copper Panel"
}
```

For blocks, the translation key uses the block definition's `name` value; for items, it uses the item ID. Keep block `name` values simple (for example, `copper_panel`) so they are suitable for a translation key.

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
serverOrWorldName = "RadLink.aternos.me:29550"
```

For multiplayer synchronization, install the same RadLink version on the client and the Forge server, put definitions/assets under the active server world's `radlink/` folder, and set `serverOrWorldName` to the server's IP/host. The port may be omitted; this is recommended for worlds opened to LAN because Minecraft assigns a new port each time. The server world folder is selected from `server.properties` (`level-name`, default `world`). No HTTP server, extra port, or separate URL is used: files travel over the existing Forge connection. Servers on the same host share one cache, which is updated when content changes.

On the first connection, RadLink compares the server content with the local cache and downloads changed files before Forge synchronizes item/block/effect registries. It then disconnects with a restart notice. Fully close and relaunch Minecraft, then reconnect; simply rejoining without restarting does not register new content. If the cache already matches, the connection continues normally. The client stores each snapshot as a single-line Base64 `.radlinkcache` file in `.minecraft/radlink/cache`. The compressed contents are encrypted with AES-GCM; a random local key is generated in `.minecraft/config/radlink-cache.key`. This prevents casual viewing, but is not protection against someone who can inspect the client and its local key. At most three cache files are retained globally; the oldest unused cache is removed when a new one is added. At startup, RadLink temporarily decrypts the selected cache to a ZIP file for Minecraft's resource loader and removes that temporary file when Minecraft exits. A transfer is limited to 1,024 files, 32 MiB per file, and 64 MiB total.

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

### Parameter `use`
Accepts `"No"`, `"false"` or `"0"` to completely hide the button.

---

## 4. Script System Basics

RadLink scripts are JSON arrays of script definitions. Each definition has:

| Key | Type | Description |
|-----|------|-------------|
| `id` | `string` | Unique identifier for the script/item/block |
| `name` | `string` | Display name |
| `maxStackSize` | `int` | Maximum stack size (for items) |
| `item_type` | `string` | Optional item behavior type. Use `"food"` for edible items, `"projectile"` for throwables, or `"hoe"` / `"pickaxe"` / `"shovel"` / `"axe"` / `"sword"` for tools; if omitted, it is a normal item. |
| `tool_tier` | `string` | (Tools) Material tier: `wood`, `stone`, `iron`, `gold`, `diamond`, `netherite`. Defaults to `stone`. |
| `hoe_block` | `string` | (Hoe only) Block the hoe converts, e.g. `"minecraft:dirt"`. Defaults to `minecraft:dirt`. |
| `hoe_replacement` | `string` | (Hoe only) Block the hoe places, e.g. `"minecraft:farmland"`. Defaults to `minecraft:farmland`. |
| `nutrition` | `int` | Food hunger points restored; defaults to `4` for food items. |
| `saturation` | `number` | Food saturation modifier; defaults to `0.3` for food items. |
| `eat_duration` | `int` or `string` | Time required to eat the food. Can be a plain number (ticks), or a string with a unit suffix: `"5s"` for seconds, `"1m"` or `"1min"` for minutes, `"100t"` for ticks. Defaults to `32` ticks. Must be positive. |
| `trigger` | `string` | Item interaction that starts the script; see the supported trigger list below |
| `if` | `object` | **Main condition block**. Checked at the beginning of event processing, or at projectile impact for projectile items. |
| `then` | `array` or `object` | **Actions**. Executed if the `if` condition is met. |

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

Interactions are processed on the server, only if the Forge event was not cancelled. Block/entity triggers use the clicked target's block position for script actions; `right_click`, `eated`, and `onTakeDamage` use the player's position. The item in the event's hand (or the consumed stack for `eated`) is used to find the matching definition.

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

Food items use Minecraft's normal eating behavior. Add `"item_type": "food"` to make a custom item edible; optional `nutrition` and `saturation` values control how much hunger and saturation it restores, and `eat_duration` sets the eating time - it accepts plain numbers (ticks), or strings with units like `"3s"` (seconds), `"1m"` (minutes), or `"60t"` (ticks). The `eated` trigger runs once the eating finishes, not when the player starts holding right-click:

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
| `hoe` | HoeItem | Converts blocks (default: dirt → farmland) |
| `pickaxe` | PickaxeItem | Mines stone-type blocks |
| `shovel` | ShovelItem | Digs dirt, sand, gravel |
| `axe` | AxeItem | Chops wood and strips logs |
| `sword` | SwordItem | Melee weapon with bonus damage |

**Tool parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| `tool_tier` | `string` | Material tier: `wood`, `stone`, `iron`, `gold`, `diamond`, `netherite`. Defaults to `stone`. |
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

`right_click` does not include block/entity interactions: Forge has separate events for those, so use the corresponding trigger. A click trigger represents an interaction attempt, not necessarily a successful block break or entity attack.

### How triggers and scripts work

1. On startup, `Radlink` reads `items.json`, `blocks.json`, `armor_item.json`, and `effects.json` from the selected world's `radlink` directory and registers the custom content. Item definitions are therefore read when content is registered; restart the game/world after changing what items exist.
2. `ItemUseHandler` listens to Forge's server-side interaction events, identifies the held item, and loads the matching item/global script definition. `global.json` and item scripts are checked separately, so both can run for the same interaction if both definitions match.
3. The script's `trigger` must match the event. Its top-level `if` condition is checked next; only then does `ScriptEngine` execute `then` actions. The same script engine is also used by global tick/death scripts and JSON-defined commands.
4. `WorldTickHandler` and `PlayerDeathHandler` provide the existing global world and death script paths. `ClientMenuHandler` and `ClientAnimationHandler` handle client-only menu customization and screen overlays; they do not run server gameplay scripts.

To add another server-side item trigger, register a Forge event subscriber in `ItemUseHandler`, pass the event's player, hand's `ItemStack`, and context position to `dispatch`, then document the new exact trigger string in the table above. Client-only input (such as a left click into empty air or a key press) needs a client-to-server network message before it can safely run gameplay actions.

### `if` vs `If` / `iF`

| | `if` (lowercase) | `If` / `iF` (mixed case) |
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

Use `"who": "equip"` in `global.json` to trigger scripts when a living entity equips or unequips armor. This works for players, horses, and any other mob that can wear armor.

```json
{
  "if": {
    "who": "equip",
    "entity": "player",
    "item": "minecraft:netherite_chestplate"
  },
  "then": {
    "equip": [
      { "say": { "text": "Netherite chestplate equipped! You are now well protected." } },
      { "effect": { "add": "strength", "duration": 200 } }
    ],
    "unequip": [
      { "say": { "text": "Netherite chestplate removed." } },
      { "effect": { "remove": "strength" } }
    ]
  }
}
```

**Equip trigger parameters:**

| Parameter | Type | Description |
|-----------|------|-------------|
| `who` | `string` | Must be `"equip"` |
| `entity` | `string` | Which entities to track: `"player"` (default), `"any"` / `"all"` (every living entity), or a specific entity type ID like `"minecraft:horse"` |
| `item` | `string` | (Optional) Filter by a specific item ID, e.g. `"minecraft:iron_boots"` or `"radlink:custom_armor"`. If omitted, any armor change triggers the event |

**Action blocks:**

| Key | When it fires |
|-----|---------------|
| `equip` | Executed once when the matching armor item is **equipped** |
| `unequip` | Executed once when the matching armor item is **unequipped** |

The engine tracks each entity's armor state internally, so the trigger fires only on the transition (equipping or unequipping), not every tick while the armor is worn. You can define multiple independent equip scripts in `global.json`; each script is identified by its ID and item filter.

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

Use `"who": "join"` or `"who": "leave"` in `global.json` to trigger scripts when a player joins or leaves the server. The player's name, UUID, and position are available through the standard entity-based placeholders.

```json
[
  {
    "if": {
      "who": "join"
    },
    "then": [
      { "say": { "text": "Welcome, ${player}!" } },
      { "effect": { "add": "speed", "duration": 100 } },
      { "give": { "item": "minecraft:diamond", "count": 1 } }
    ]
  },
  {
    "if": {
      "who": "leave"
    },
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
| `who` | `string` | Must be `"join"` or `"leave"` |
| `entity` | `string` | (Optional) Filter by player name or UUID to trigger only for a specific player |

**Available placeholders:**

| Placeholder | Description |
|-------------|-------------|
| `${player}` | The joining/leaving player's name |
| `${entity_x}`, `${entity_y}`, `${entity_z}` | The player's block position |

The join trigger fires when the player fully connects to the server. The leave trigger fires when the player disconnects. Both triggers pass the player as the entity, so all entity-based conditions and actions work normally. You can combine `who` with other conditions (such as `entity` filtering) to target specific players.

### Opening a GUI (`open_gui`)

Use `"who": "open_gui"` in `global.json` to run a script when a player opens any container GUI. Add a specific `open_gui_<type>` trigger to run it only for one kind of menu. The generic `open_gui` and matching specific trigger both fire for the same opening, and normal conditions and actions are available.

Supported specific triggers include `open_gui_anvil`, `open_gui_beacon`, `open_gui_blast_furnace`, `open_gui_brewing_stand`, `open_gui_cartography_table`, `open_gui_chest`, `open_gui_crafting_table`, `open_gui_enchanting_table`, `open_gui_furnace`, `open_gui_grindstone`, `open_gui_hopper`, `open_gui_horse`, `open_gui_inventory`, `open_gui_lectern`, `open_gui_loom`, `open_gui_merchant`, `open_gui_shulker_box`, `open_gui_smithing_table`, `open_gui_smoker`, and `open_gui_stonecutter`. Unrecognized container menus use `open_gui_other`. The misspelled alias `open_gui_anvail` is also accepted. Non-container screens such as pause/options menus do not trigger these events.

```json
[
  {
    "id": "opened_anvil",
    "if": { "who": "open_gui_anvil" },
    "then": [
      { "say": { "text": "${player} opened an anvil." } }
    ]
  }
]
```

The event is detected on the client and sent to the server, where the active menu determines the specific type. The player is the action entity, so player placeholders and entity filters work as usual.

### Block Break (`block_break`)

Use `"who": "block_break"` in `global.json` to trigger scripts when a player breaks a block. The broken block's position and type are available through placeholders, and the player who broke the block is passed as the entity.

```json
[
  {
    "if": {
      "who": "block_break",
      "block": { "==": "minecraft:stone" }
    },
    "then": [
      { "say": { "text": "${player} broke stone at ${block_x}, ${block_y}, ${block_z}!" } },
      { "particle": { "type": "flame", "x": "${block_x}", "y": "${block_y}", "z": "${block_z}", "count": 10 } }
    ]
  },
  {
    "if": {
      "who": "block_break",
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
| `who` | `string` | Must be `"block_break"` |
| `block` | `object` | (Optional) Filter by block type, e.g. `{ "==": "minecraft:stone" }` |
| `entity` | `string` | (Optional) Filter by player name or UUID to trigger only for a specific player |

**Available placeholders:**

| Placeholder | Description |
|-------------|-------------|
| `${player}` | Name of the player who broke the block |
| `${block_x}` / `${block_y}` / `${block_z}` | Coordinates of the broken block |
| `${entity_x}` / `${entity_y}` / `${entity_z}` | Coordinates of the player |

The trigger fires immediately after the block is broken but before the item drops. You can combine `who` with `block` conditions to target specific block types, or with `entity` filtering to target specific players.

### Item Crafting (`item_craft`)

Use `"who": "item_craft"` in `global.json` to trigger scripts when a player crafts an item in a crafting table. The crafted item is available for filtering, so you can target specific items being crafted.

```json
[
  {
    "if": {
      "who": "item_craft",
      "item": { "==": "minecraft:diamond_sword" }
    },
    "then": [
      { "say": { "text": "${player} crafted a diamond sword!" } },
      { "particle": { "type": "flame", "x": "${player_x}", "y": "${player_y}", "z": "${player_z}", "count": 20 } }
    ]
  },
  {
    "if": {
      "who": "item_craft",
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
| `who` | `string` | Must be `"item_craft"` |
| `item` | `object` | (Optional) Filter by crafted item, e.g. `{ "==": "minecraft:diamond_sword" }` |
| `entity` | `string` | (Optional) Filter by player name or UUID to trigger only for a specific player |

**Available placeholders:**

| Placeholder | Description |
|-------------|-------------|
| `${player}` | Name of the player who crafted the item |
| `${player_x}` / `${player_y}` / `${player_z}` | Coordinates of the player |

The trigger fires after the item is crafted and added to the player's inventory. You can combine `who` with `item` conditions to target specific crafted items, or with `entity` filtering to target specific players.

### `query` vs `calc` - What's the Difference?

Both are used to check variable values, but they serve different purposes:

| | `query` | `calc` |
|---|---------|--------|
| **Purpose** | Simple comparison of a variable against a value | Evaluate a mathematical expression, then compare the result |
| **Math operations** | Comparison operators only (`>=`, `>`, `<=`, `<`, `==`, `!=`, range) | Full arithmetic (`+`, `-`, `*`, `/`, `%`, `^`, parentheses, `multiply`, etc.) |
| **How variables are used** | Variable names are **object keys** | Variables are inserted inside the **expression string** via `${...}` |
| **Best for** | Quick threshold checks | Complex formulas where you must calculate first, then compare |

> *"If `query` seems too simple for you, you can use `calc` with advanced functions such as multiplication, division, addition, subtraction, exponentiation, etc."*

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

Evaluates an expression string (with `${variable}` placeholders substituted) and compares the result.

**Basic form:**
```json
{ "calc": { "expression": "${global_atmosphere} / 2", ">=": 100 } }
```

**With nested math in the comparison value:**
```json
{ "calc": { "global_atmosphere": { ">=": { "multiply": [5, 2] } } } }
```

*Example from `items.json`:*
```json
{ "calc": { "expression": "${global_atmosphere} / 2", ">=": 100 } }
```

**Supported math in `calc` / `evaluateMath()`:**
* Operators: `+`, `-`, `*`, `/`, `%` (modulo), `^` (power)
* Parentheses: `(`, `)`
* Unary plus/minus

### Complete Condition Reference

| Condition | Type | Example | Description |
|-----------|------|---------|-------------|
| `who` | `string` | `"entity"` or `"block"` | Defines context for world-tick scripts |
| `block` | `object` | `{ "block": { "==": "minecraft:furnace" } }` | Matches a specific block ID (used with `who: "block"`) |
| `lit` | `boolean` | `{ "lit": true }` | Checks if block state has `lit` property |
| `entity` | `object` / `array` | `{ "entity": { "==": "player" } }` | Checks entity type (`==` or `!=`) |
| `item` | `object` / `string` | `{ "item": { "==": "minecraft:diamond" } }` | Checks item in any entity's hand (see below) |
| `query` | `object` / `array` | `{ "query": { "global_atmosphere": { ">=": 10 } } }` | Simple variable comparison |
| `calc` | `object` | `{ "calc": { "expression": "${x} + 1", ">=": 5 } }` | Math expression evaluation + comparison |
| `timeCycles` | `object` | `{ "timeCycles": { "now": "isNewDay" } }` | Checks if a new Minecraft day has started |
| `time_check` | `object` | `{ "time_check": { "ago": "second", "time": 100 } }` | Checks elapsed time |
| `var` | `object` | `{ "var": "${heat}", ">": 100 }` | Shorthand variable check (nested `If`) |
| `super` | `boolean` / `number` / `string` | `{ "super": true }` or `{ "super": 1 }` - 20x speed (every 0.05s)<br> `{ "super": 2 }` or `{ "super": "True" }` - 10x speed (every 0.1s)<br> `{ "super": 3 }` or `{ "super": "Ultimate" }` - ~7x speed (every 0.15s) | Marks script as priority. Higher values = faster condition checks |
| `limited_response` | `number` / `object` | `{ "limited_response": 3 }` | Limits how many times a script's actions can execute (see below) |
| `keyPress` | `string` / `array` / `object` | `{ "keyPress": "CapsLock" }` | Checks if a keyboard key or mouse input is active (see below) |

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
| `"~"` | Same as entity/block position | `"~"` → current X |
| `"~N"` | Relative offset (like Minecraft commands) | `"~-1"` → current Y − 1 |
| `{"~": "N"}` | Object-style relative offset | `{"~": "-2"}` → current Z − 2 |
| `"100"` | Absolute coordinate | `"100"` → exactly 100 |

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
| `summon` | `object` | `{ "summon": { "type": "minecraft:zombie", "count": 1, "path": "frfr", "speed": 0.3 } }` | Spawns an entity, optionally moving it along a path |
| `damage` | `number` | `{ "damage": 5.0 }` | Deals magic damage to the entity |
| `effect` | `object` | `{ "effect": { "id": "minecraft:regeneration", "duration": 100, "amplifier": 1 } }` | Applies a potion effect |
| `command` | `string` | `{ "command": "give @s minecraft:diamond 1" }` | Executes a server command |
| `sound` | `object` | `{ "sound": { "id": "minecraft:entity.experience_orb.pickup", "volume": 1.0, "pitch": 1.0 } }` | Plays a sound |
| `particle` | `object` | `{ "particle": { "type": "minecraft:flame", "count": 10, "speed": 0.1 } }` | Spawns particles |
| `say` / `message` | `object` | `{ "say": { "text": "Atmosphere: ${global_atmosphere}" } }` | Sends chat message to all players (supports `${variables}`) |
| `wait` / `delay` | `int` or `string` | `{ "wait": "2s" }` | Pauses execution between actions; accepts ticks, `"5s"` (seconds), `"1m"` (minutes), `"100t"` (ticks) |
| `add` | `object` | `{ "add": { "global_atmosphere": 1.0 } }` | Adds value to a variable (if result ≤ 0, variable is removed) |
| `set` | `object` / `array` | `{ "set": { "has_right_arm": 3.0 } }` | Sets a variable value |
| `set` (blocks) | `array` | See below | Sets a single block or fills an area |
| `tp` | `object` | See below | Teleports an entity |
| `run` | `array` | `{ "run": [ { "command": "..." }, { "command": "..." } ] }` | Runs multiple actions in sequence |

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

The `summon` action supports optional `path` and `speed` parameters to make spawned entities walk along a custom trajectory.

```json
{
    "summon": {
        "type": "minecraft:zombie",
        "count": 1,
        "path": "frfrfrfr",
        "speed": 0.3
    }
}
```

**Path format:**

A string of direction characters. Each character moves the entity one block in that direction.

| Character | Direction |
|-----------|-----------|
| `l` / `L` | Left (West, -X) |
| `r` / `R` | Right (East, +X) |
| `u` / `U` | Up (+Y) |
| `d` / `D` | Down (-Y) |
| `f` / `F` | Forward (South, -Z) |
| `b` / `B` | Backward (North, +Z) |

**Repeat syntax:**

Prefix a direction with `Nx` to repeat it N times. For example, `4xL` moves 4 blocks left.

**Examples:**

* `"l,u"` - moves left, then up
* `"rlllr4xLudd"` - right, left, left, left, right, then 4 left, up, down, down
* `"frfrfrfr"` - moves diagonally forward-right
* `"4xf2xr"` - moves 4 blocks forward, then 2 blocks right

**Speed:**

The `speed` parameter controls walking speed as a multiplier. Default is `0.25`. Higher values make the entity walk faster.

**After path behavior:**

The `after_path` parameter controls what the entity does after completing its path. Default is `"stop"`.

| Value | Behavior |
|-------|----------|
| `"stop"` | Entity stops moving after the path |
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

The entity walks using Minecraft's navigation system, so it avoids obstacles and follows terrain.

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

When a `then` array contains `wait` or `delay`, the actions are executed sequentially across server ticks. Actions before the first wait execute immediately; after each wait, the next action waits for the specified duration.

### `If`/`Then` inside `then`

You can nest conditional execution directly inside `then` using `If`/`Then`:

```json
{
  "then": [
    {
      "If": { "var": "global_health", "<": 20 },
      "Then": [{ "effect": { "type": "speed", "duration": 100 } }]
    }
  ]
}
```

---

## 7. Variables and Placeholders

### Variable Types

| Type | Prefix | Scope | Persistence |
|------|--------|-------|-------------|
| **Global** | `global_` | Entire world/server | Saved in `variables.json`, survives player death and logout |
| **Player** | (none) | Bound to player UUID | Saved per-player |
| **Block** | (none) | Bound to dimension + X,Y,Z | Saved per-block location |

### Placeholders in Text

Use `${variable_name}` inside any text field (`say`, `message`, command text, etc.) to insert the current variable value at runtime.

```json
{ "say": { "text": "Current atmosphere: ${global_atmosphere}" } }
```

Placeholder syntax also supports `(variable_name)`:
```
${global_atmosphere}   or   (global_atmosphere)
```

### `variables.json`

This file is managed automatically by the mod. You generally do not need to edit it manually, but its structure is:

```json
{
    "global_atmosphere": 150.0,
    "global_last_day": 12.0,
    "heat_<dimension>_<x>_<y>_<z>": 45.0,
    "entity_disease_progress_<UUID>": 3.0
}
```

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
    "can_be_knocked_back": true,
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
    "texture": "entity/heat_core"
  }
]
```

Options for each `mobs.json` entry:

| Field | Default | Description |
|---|---:|---|
| `id` | required | Lowercase entity ID, used as `/summon radlink:<id>`. |
| `name` | Minecraft default | Display name of the mob. |
| `max_health` | `20` | Maximum health points. |
| `movement_speed` | `0.25` | Movement speed attribute. |
| `attack_damage` | `2` | Melee damage attribute. |
| `armor` | `0` | Armor points that reduce incoming damage. Each armor icon represents 2 points (for example, `10` shows 5 icons). |
| `follow_range` | `16` | Distance used to find/track targets. |
| `hitbox_width`, `hitbox_height` | `0.6`, `1.8` | Collision and selection box, in blocks. |
| `behavior` | `passive` | `passive`, `neutral` (retaliates when hurt), or `hostile` (targets players). Neutral/hostile mobs use melee attacks. |
| `can_be_hurt` | `true` | `false` makes the mob immune to damage. |
| `can_be_knocked_back` | `true` | `false` gives full resistance to damage knockback. |
| `can_move` | `true` | `false` disables walking/attack movement and prevents pushes/knockback from moving the mob. It can still fall if gravity is enabled. |
| `can_jump` | `true` | `false` prevents the mob from jumping, including jumps triggered by its AI. |
| `can_be_pushed_by_explosions` | `true` | `false` prevents explosion knockback without preventing explosion damage. |
| `afraid_of_water` | `false` | Gives the mob Enderman-like water sensitivity: it avoids water while pathfinding and takes damage in water or rain. |
| `arthropod` | `false` | Gives the mob Minecraft's arthropod type, including Bane of Arthropods interactions. Cannot be combined with `undead: true`. |
| `undead` | `false` | Gives the mob Minecraft's undead type, including Smite, healing/harming potion behavior, and undead-targeting interactions. Cannot be combined with `arthropod: true`. |
| `zombified_piglin_anger` | `false` | When hurt, the mob targets its attacker and nearby custom mobs with this option enabled join the retaliation. |
| `has_gravity` | `true` | `false` disables gravity so the mob stays at its current height; this does not add flying AI. |
| `despawn` | `true` | `false` prevents natural despawning when the mob is far from players. |
| `can_be_fished` | `true` | `false` prevents the fishing hook from reeling the mob in. |
| `look_at_player` | `true` | Whether the mob looks at nearby players. |
| `random_look_around` | `true` | Whether the mob uses vanilla AI to turn its head and look around on its own. |
| `model_scale`, `shadow_size` | `1`, `0.5` | Rendered model scale and shadow size; model scale does not resize the hitbox. |
| `head_rotation_pivot_offset` | `[0, 0, 0]` | Offsets the head's rotation pivot as `[x, y, z]` model units for Blockbench models, without moving it at rest. Positive Y raises the pivot; `16` model units equal one block. |
| `texture` | `entity/<id>` | Texture path, relative to `assets/radlink/textures/`, without `.png`. |
| `model_format` | `json` | Model file format: `json` (`<id>.json`), `jem` (`<id>.jem`), or `bbmodel` (`<id>.bbmodel`), stored in `assets/radlink/models/entity/`. |
| `idle_animation`, `walk_animation`, `attack_animation` | `idle`, `walk`, `attack` | Animation names. For `bbmodel`, these select embedded Blockbench animations for idle, movement, and successful melee hits; an `animation.` prefix is optional. The other formats use RadLink animation keys; omit unused tracks from the animation definition. |
| `spawn_egg` | `false` | `true` registers a spawn egg in the RadLink creative tab; it also works in-world and in dispensers. |
| `spawn_egg_background_color`, `spawn_egg_highlight_color` | `#D29B54`, `#F5E9CE` | Six-digit RGB hex colors (`#RRGGBB`, `RRGGBB`, or `0xRRGGBB`) for the egg's two tinted layers. |
| `detection_range` | `16` | Radius in blocks for a configured `trigger.detected` condition. |
| `trigger_cooldown_ticks` | `20` | Minimum ticks between executions of a mob's `then` actions while its detected entity remains nearby. |
| `intelligence` | `0.0` | Shooting accuracy bonus from `0.0` (no bonus) to `0.9` (maximum accuracy). Reduces the `inaccuracy` value in `Shoot` actions: `finalInaccuracy = baseInaccuracy * (1.0 - intelligence)`, clamped to a minimum of `0.1`. For example, `intelligence: 0.5` halves the inaccuracy, making the mob shoot twice as accurately. |
| `animation_speed` | `1.0` | Multiplier for all mob animation speeds. Value of `1.0` is normal speed, `1.5` plays animations 1.5× faster, `0.5` plays them half speed. Affects idle, walk, and attack animations. |
| `drop_table` | *(none)* | Array of drop entries - each entry defines an item, drop chance, and quantity range. See [Mob Drop Table](#mob-drop-table-drop_table) below. |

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