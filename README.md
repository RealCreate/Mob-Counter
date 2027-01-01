# Mob Counter

A small client-side Fabric mod that shows how many of each mob are near you, with each mob's head next to its count, plus an optional mob ESP (outlines through walls, tracer lines and boxes) to find them.

Works on **every Minecraft 26 version** (26.1 to 26.4.1; pick the [jar for yours](#install)), in single-player and on any server. Nothing needs to be installed on the server.

```
Mobs: 26 (32 blocks)
[zombie head]   5× Zombie
[cow head]      4× Cow
[skeleton head] 3× Skeleton
...
```

## Usage

- Switch **Mob counter** on in the settings, or set a key for it (there is no default key: M is used by Xaero's World Map and other map mods). If you had M from an older version and another mod also uses it, it is unset once and a chat message tells you. Whenever one of Mob Counter's keys clashes with another mod, you get a chat message when you join a world.
- Open the settings from **Mod Menu** (click Mob Counter, then the settings icon), or bind the optional "Open Mob Counter settings" key. Everything is on one screen, laid out like Tweakeroo's (see below).
- With **MiniHUD**, Tweakeroo, Litematica or another mod that uses MaLiLib installed, Mob Counter is also in the list of mods at the top right of their settings. Pick it to open Mob Counter's settings; Esc goes back. None of those mods are needed.

## Settings

One screen with a row of tabs (**All**, General, Mobs, ESP, Chests, Info Panel, Visuals, X-ray, Inventory, Utilities, Hotkeys), a search box, and one scrolling list. Every row has the setting's name on the left, then its control, its key if it has one, and **RESET** (greyed out when the setting is at its default). Hover over a name to read what it does.

| In a row | How it works |
|---|---|
| **true / false** | Click to switch. |
| **A choice** | Click for the next one, right-click for the previous one. |
| **A number** | Click it and type the new one (it replaces the old number), or press **↔** for a slider. |
| **A colour** | Click the square for the colour picker, or type a hex code like `#FF8800` (or `#FF880080` to make it half see-through). |
| **A key** (NONE if there is none) | Click it, then press the new key or a mouse button. For a **key combination**, hold several keys together (e.g. Ctrl and B) and let go. The small button next to it switches a combination between any order (`+`) and in this order (`→`). Esc or Delete removes the key. Combinations work while playing (not in menus or chat); Minecraft's Controls screen shows a key with a combination as "Not Bound", and setting a key there replaces the combination. A key shown in red is also used by something else; hover over it to see what. The **?** button at the top explains keys with examples. |

**General → Theme** changes the look of Mob Counter's screens: Minecraft (the normal buttons, so it follows your resource pack, such as High Contrast), Dark, Midnight or High contrast.

The **Mobs** tab has the counter:

| Setting | What it does |
|---|---|
| **Mob counter** | Show or hide the counter. |
| **Counter range** | How far to look: 16, 32, 48, 64, 96 or 128 blocks. |
| **Counter position** | Drag the box anywhere on screen. Arrow keys nudge it by a pixel (hold Shift for 10). It keeps its place when you resize the window. |
| **Mob heads / Mob names / Counter background** | Turn each part of the box on or off. With names off you get just heads and counts. |
| **Count babies separately** | On (the default): baby mobs get their own line, such as "2× Baby Cow", right below the adults of the same mob. Off: adults and babies are counted together. |
| **Colour: ...** | A colour for each mob type: hostile, passive, water, ambient (bats), other (villagers, golems, traders), plus the title. |
| **Entity rendering** | Turn off to hide every entity in the world: mobs, other players, dropped items, minecarts, armor stands and so on. You still see yourself in third person. The counter and ESP tracers/boxes keep working, so you can still find mobs. |
| **Reset the counter** | Puts colours, display options, position and the main keys back to their defaults, after asking. ESP settings are kept. |

Settings are saved to `config/mobcounter.json`.

## More features

Compact mode, the chunk line and alerts are in the **Mobs** tab, the info panel and chest tracker have their own tabs, spawn spots, the lag finder and export are in **Utilities**, and profiles in **General**.

| Feature | What it does |
|---|---|
| **Info panel** | A panel at the top of the screen for whatever you look at (up to 8 blocks away), in Jade's dark style: it fades in, stays a moment after you look away, fades out, and smoothly resizes between things. Mobs: name, health as hearts (one heart and the numbers for big mobs), armour, baby, saddled, owner of tamed pets, villager job and level, horse speed (m/s) and jump height (m) coloured from red (poor) to aqua (best). Blocks: name, crop growth, redstone power, honey level, and the weakest tool that gets the drop as a small icon next to the name, with ✔ or ✖ for the tool in your hand. Remembered containers show their contents as item icons. The mod it comes from is shown at the bottom (can be switched off). Invisible mobs and players are skipped, like in Jade. If Jade, WTHIT or Hwyla is installed, Mob Counter's panel is switched off once so the two don't overlap (you can switch it back on). In the Info Panel tab you can change its size (50-150% in 5% steps; text and icons stay smooth at every size, and the panel shows while the mouse is on that row), drag it anywhere on screen, and choose what it does with boss bars: move below them (default), hide while they show, or draw on top. |
| **Compact mode** | The counter as one short line: the total and a count per mob type, in the mob type colours. |
| **This chunk line** | An extra line in the counter with the number of mobs and entities in the chunk you're standing in. |
| **Alerts** | A chat message and a ping when a mob you chose comes near, for example "⚠ Creeper nearby: 8 blocks NE". Choose the mobs with **Alerts: which mobs** (the ⚠ button next to each mob in the mob list). One alert per mob; a mob alerts again only after it has been gone for 30 seconds. Alert range 16–128 blocks. |
| **Spawn spots** | Marks every block near you where hostile mobs can spawn. **Red**: any time (dark). **Yellow**: only at night (open to the sky). Light them up or cover them to stop spawns. Range 8–32 blocks. |
| **Lag finder** | The chunks with the most entities (mobs, dropped items, minecarts...) among those your game has loaded, with how far away they are. **Mark** draws a box around a chunk and a line pointing to it until you get there. |
| **Export counts** | Copies the mob counts and the most crowded chunks to the clipboard and saves them to a text file in the `mobcounter-exports` folder. |
| **Chest tracker** | Remembers what's in every chest, barrel, shulker box, hopper and other container you open (saved per world/server and dimension). The tracker screen has tabs: **All items** shows everything in your storage as one grid of icons with totals (big numbers shortened, e.g. 7.1k); type to filter it and click an item (or press Enter) to make the containers holding it light up through walls with a label like "32× Iron Ingot", and a line points to one of them. **Containers** lists the remembered containers, nearest first. **Settings** opens the Chests tab of the settings, which has tracking on/off, how long highlights last (5 s to 10 min in 5 s steps, or until cleared), where the tracer points (the nearest, the furthest, or the container with the most or the fewest of the searched item), the highlight colour (with transparency), Xaero waypoints, the key and forget all. The grid and list scroll with the mouse wheel, by dragging the scrollbar, or by holding the mouse on the items and moving it up or down. While you have a found container open, the slots holding the item you searched for are marked in the highlight colour (green by default) (also a shulker box that has it inside). A container stops glowing when you open it. Everything you open builds up into a database of your whole world, in every dimension: press **All** next to the search box to search and list the containers of every dimension (the tooltip says how many are in the Nether, the End...; picking one that is in another dimension tells you where it is). A container is only forgotten when you are within 32 blocks of it and it is surely gone (broken or replaced, seen on 3 checks in a row), so far-away storage and slow-loading chunks never wipe anything; a copper chest that oxidises or is waxed is still remembered. On servers (up to Minecraft 26.3) each world has its own list, recognised by the world's seed fingerprint, so the servers behind one proxy address don't mix, and joining by a different address (local IP, domain) finds the same list. Lists saved by address in older versions are copied into the right world automatically when their containers are found around you (or with **Chests: old lists** in the settings). Since Minecraft 26.4 servers no longer send that fingerprint, so there the list is kept per server address; lists made on older versions are copied over when their containers are found around you. Lists are saved in the background, so saving never freezes the game. A backup is made on each day you play, and the last 5 are kept in `config/mobcounter/chests/backups`. With Xaero's maps, the waypoints follow you between dimensions. Changes made by hoppers or other players show up when you open the container again ("checked 5 min ago"). |
| **Xaero's maps** | With [Xaero's Minimap](https://modrinth.com/mod/xaeros-minimap) installed, found containers also get green waypoints on the minimap, the [World Map](https://modrinth.com/mod/xaeros-world-map) and in the world. Optionally every remembered container is shown as a grey dot on the world map. Both are optional; Mob Counter works without them. |
| **Living Seasons** | With the [Living Seasons](https://github.com/RealCreate/Living-Seasons) mod installed, the info panel makes room for its season dial and shows a dragon's kind and growth, the danger level of monsters far from spawn (singleplayer) and crops that are too cold to grow. Its dragons, guards, companions, marauders and robbers have their own heads in the counter. The elder dragon is only counted once you can see it, and shows as friendly once it is tame. |
| **Profiles** | Save your settings under a name (e.g. "Farming", "Exploring") and switch between them with a click or a key. Each profile keeps its own colours, ranges, ESP and feature settings. |

Optional keys (set them in the settings, or in Controls; in the settings any key can also be a combination like Ctrl + B): info panel on/off, spawn spots on/off, open the lag finder, next profile, open the chest tracker, and show/hide all entities.

## Visuals, X-ray and utilities

Mob Counter also does the jobs of several small mods, each with its own switch, so you can turn off what you don't use.

| Feature | Where | What it does | Replaces |
|---|---|---|---|
| **Fullbright** | Visuals | Everything fully lit, even deep caves at night. Optional key. | Full Brightness Toggle |
| **No Darkness effect** | Visuals | The Darkness effect (Warden, sculk shriekers) no longer dims and pulses the screen, and its fog is gone. | No Darkness |
| **No water / lava / powder snow fog** | Visuals | See as far under water, in lava and inside powder snow as on land. Each one separately. | Clear Water/Lava/PowderSnow |
| **Hide screen overlays** | Visuals | No underwater texture, no fire over the screen while burning, no frozen frame in powder snow. | |
| **X-ray** | X-ray | Only the blocks in your list are drawn, so ores, spawners and chests show through stone. The world is fully lit while it's on. **X-ray: blocks and colours** has a search to add any block, a colour per block, and ready-made lists: Ores, Valuables, Redstone, Storage. Optional key. With Sodium installed some blocks may not hide (use the boxes instead). | XrayMod |
| **Boxes through walls** | X-ray | A box in each block's colour around every X-ray block near you (16–64 blocks), visible through walls. Works with X-ray off too, and with Sodium. | XrayMod (ESP) |
| **Ores from the seed** | X-ray | Minecraft 26.1 and 26.2 only. For servers that hide ores (anti-xray): enter the world's seed and the mod works out where that seed puts the ores on your X-ray list, in the Overworld and the Nether, and draws the same boxes. Fake ores the server puts in the stone are left out, also with **X-ray** and **Boxes through walls** on. The seed is kept per world or server, and you have to know it (on your own server: `/seed`). A prediction: ores that were mined and covered up again still show. Not for data packs or plugins that change ores (or Paper's `feature-seeds`), amplified or large biomes worlds, or chunks from before 1.18. | |
| **Freecam** | Utilities | Set a key: the camera leaves your body and flies through walls while your player stays still. Walk keys to move, Jump up, Sneak down, Sprint faster; fly speed 0.25×–5×. Switches off when you die, leave, or (optionally) take damage. | Freecam |
| **Autofish** | Utilities | Holding a fishing rod, it reels in by itself when a fish bites and (optionally) throws again. **Save the rod** stops before the rod breaks, and **Use the next rod** switches to another fishing rod in your hotbar. Optional key. | XPlus Autofish |
| **Auto brew** | Utilities | Right-click a brewing stand with an ingredient, blaze powder or a bottle in your hand: one goes into the right free slot and the stand closes again. If it doesn't fit, or your hand is empty, the stand stays open. A stand without fuel gets blaze powder as fuel first. Also puts in the extra ingredients of servers with the **mcMMO** plugin (can be switched off). Optional key. | AutoBrewer |
| **Brewing run** | Utilities | Your player walks past your brewing stands and makes potions by itself, with the ingredients in your inventory. See [Brewing run](#brewing-run). | |
| **Quickcraft** | Inventory | Hold **Ctrl** and click a recipe in the recipe book: it's crafted straight into your inventory. **Ctrl + Shift**: a full stack. With a full inventory, or with **Alt** held too, the whole stack in your hand is dropped first and crafting goes on, so what doesn't fit is thrown out. A locked slot is never dropped. Filling the grid by hand with Ctrl held crafts too. Stays off if the Quickcraft mod is installed. | Quickcraft |
| **Shulker box preview** | Inventory | Shulker box tooltips show the contents as a 9×3 grid of items, in the box's colour. | Shulker Box Tooltip |
| **Macro keys** | Utilities → Macro texts, and Hotkeys | 10 keys that each send a chat message or a command (`/home`). Several in one macro: separate them with `;;`, e.g. `/spawn;;/time set day`. Keys can be combinations like the other keys. The button at the top switches between macros for **all worlds** and macros for **only this world or server** (each server behind a proxy counts separately); a macro set for this world wins there, and one left empty uses the all-worlds text. | Macro Keybinds |
| **Mouse Tweaks** | Inventory | **RMB Tweak** (right-drag puts one item in each slot right away), **LMB Tweak With Item** (press on a stack and drag over the same item to collect it; with Shift, shift-click those slots), **LMB Tweak Without Item** (Shift + left-drag shift-clicks every slot you pass) and **Wheel Tweak** (scroll down over a stack to push items into the other inventory one at a time, up to pull matching ones; in your own inventory between hotbar and the rest), with the same Search Order, Scroll Direction and Scroll Scaling options. Not in the creative inventory. Stays off if the Mouse Tweaks mod is installed. | Mouse Tweaks |
| **Item Scroller moves** | Inventory | With the mouse over a stack in any inventory (not creative). **Wheel**: Shift moves a whole stack, Ctrl every stack of that item, Ctrl + Shift everything. **Alt + click** moves every stack of the item, Alt + Shift everything. **Drag**: Shift + right button leaves one item in each slot, Ctrl moves one item from each; hold W or S too to move up or down. **Drop key (Q) + drag** throws: Shift stacks, Shift + right button all but one, Ctrl one of each. Holding items, **Shift + click** an empty slot to bring all matching items there, or outside to throw them all. Each kind can be switched off, and an optional key switches them all. Stays off if Item Scroller is installed. | Item Scroller |
| **Inventory sorting** | Inventory | Small **sort buttons** above chests, barrels, shulker boxes, ender chests, dispensers, hoppers and your own inventory: same items are stacked together, then put in order (item type, name, amount or id; turn the wheel over the button to change it). Two more buttons sort in **columns** or in **rows**, so each kind of item gets its own. The hotbar is left alone unless you switch that on; it can be filled up first. Optional **keys** for all three: they sort the part under the mouse, or your inventory with no screen open. Works on any server (normal slot clicks). | Inventory Profiles Next, Mouse Wheelie |
| **Move and throw** | Inventory | A button (and optional keys) to put in everything the container already has, or take out everything you already have; with Shift, everything. A key throws every stack of the item under the mouse. Other stacks of the item under the mouse are tinted. | Inventory Profiles Next |
| **Locked slots** | Inventory | Click the **padlock** button above your inventory, then click or drag over slots (or use the lock key). Locked slots are never sorted, moved, thrown or used to refill; Shift + click and the drop key don't empty them. Optionally, locked slots that are empty stay empty when you pick things up. | Inventory Profiles Next |
| **Gear sets** | Inventory | Two buttons in your inventory: one **saves** what is in each hotbar slot, your armour and offhand; the other **puts those items back** there from anywhere in your inventory (armour is put on). There are 9 sets: turn the wheel over the buttons to choose one, or use the keys (next set, set 1, 2 and 3), also with no screen open. If the exact item is gone, a similar one stands in (best pickaxe, sword, food, helmet... you have); can be switched off. | Inventory Profiles Next (profiles) |
| **Auto refill** | Inventory | Off by default. When the stack in your hand or offhand runs out, or your tool breaks, the next one is taken from your inventory (a similar tool if there is no other). Optionally swaps a tool before it breaks. | Inventory Profiles Next |
| **Crafting help** | Inventory | **Saved recipes**: a panel of 18 next to a crafting table. Click an empty place to save the recipe in the grid; click a recipe to fill the grid, with Shift to fill it up, with Ctrl to craft as many as possible (Alt too: throw them). **Continuous crafting** (button next to the sort buttons) fills the grid again when it runs out. Shift + wheel over the result fills the grid or takes the result. | Item Scroller, Inventory Profiles Next |
| **Quick trading** | Inventory | **Shift + click** a villager's trade to do it as often as possible. Mark trades as **favourites** and do all of them with one button. Shift + wheel over the result puts the price in or takes the result. | Item Scroller, Inventory Profiles Next |
| **Autoclicker** | Utilities | Clicks **attack**, **use** and **jump** for you, each held down or clicked every 1-40 ticks (shown as clicks per second). Attack can also click exactly **when your weapon is fully charged**. Options: only when aiming at a mob, never hit players, pets, villagers, named mobs, your iron golems or item frames, not while blocking with a shield, stop before your tool breaks, stop at low health, keep going in menus and when you tab out (AFK farms; in singleplayer open the world to LAN, as the pause menu pauses the game), and a small on-screen line in the corner you pick. One key starts and stops it; it is always off after joining. | Auto Clicker |

## Brewing run

For a brewing room where one lever moves all the bottles: flick it once and the finished potions drop out of the stands, flick it again and the stands get new bottles.

1. Open **Utilities → Brewing run** (or set a key for it) and press **Choose lever and stands**. Right-click the lever and every brewing stand, in the order to visit them; right-click one again to take it out. Press Esc when done. This is saved for each world and dimension.
2. Click a potion. The game's potions can be made longer or stronger, and splash or lingering, with the two buttons above the list. **+ New potion** makes your own: give it a name and click the ingredients in the order they go in, such as the custom potions of a server with mcMMO. **Copy** starts one from a potion of the game.
3. Have the ingredients in your inventory (and blaze powder for stands without fuel) and press **Start**, or use the start/stop key.

Your player turns and walks to each stand, puts one of the ingredient in, and goes on to the next; when the brewing is done, the next ingredient follows. After the last one it flicks the lever, waits until the bottles are out of all stands, flicks it again, waits for the new bottles, and starts over. It goes on until there isn't enough of an ingredient for another round, or for the number of **rounds** you set.

- A walk key, Esc at a stand or the start/stop key stops it, and so does getting hurt. Start again and it goes on where it was. Any other menu only pauses it. When you tab out, Minecraft opens the pause menu, which pauses it too (F3 + P switches that off).
- It walks on level ground, up one block and down up to three. It can't open doors or climb ladders.
- Your inventory is sorted first (can be switched off), and nothing is taken from locked slots.
- Some servers don't allow mods that play for you. Check the rules of yours.

## Mob ESP

Open the **ESP** tab in the settings, where you can also set a key for it.

| Setting | What it does |
|---|---|
| **Outline** | A glowing outline around each mob in its colour, visible through walls. |
| **Tracers** | A line from your crosshair to each mob, so you can follow it. Mobs behind you point to the side of the screen you need to turn to (or the bottom if they're straight behind). |
| **Boxes** | A box around each mob, visible through walls. |
| **Range / Line width** | How far ESP reaches (16–256 blocks) and how thick tracers and boxes are. |
| **ESP: hostile mobs** and so on | Turn ESP on or off for a whole mob type. |
| **ESP: single mobs** | Every mob in the game, with search (scroll with the mouse wheel or drag the scroll bar). For each one: follow its type, always on, or always off, and its own colour (click the colour square to open the colour picker). A mob's own colour is also used in the counter. **Reset** puts it back to its type's settings. |

The colour picker has a colour square (grey to full colour from left to right, bright to dark from top to bottom), a hue bar, a transparency bar on a checkerboard, red/green/blue and **Transparency** sliders (0% solid, 100% invisible), a hex box (`#RRGGBB`, or `#RRGGBBAA` where the last two digits are how solid it is: `FF` solid, `80` half, `00` invisible), a before/after preview and a palette of preset colours.

Mobs that already glow (Glowing effect, spectral arrows) keep their own outline colour. Performance mods that hide entities behind walls (for example Sodium's entity culling or the Entity Culling mod) may stop outlines from showing through walls; boxes and tracers still work.

ESP only shows mobs your game knows about, so on servers it is limited by the server's entity tracking range. Many servers don't allow ESP mods, so check the rules first.

Hostile mobs are listed first, then the most common. If there are more mob types than fit on screen, the box ends with a "+N more types" line. It hides with the rest of the HUD when you press F1, and while the F3 debug screen is open.

Modded mobs (and invisible ones) are shown with their spawn egg instead of their head.

If `config/mobcounter.json` has a mistake in it, only the broken settings are reset; the original file is kept as `mobcounter.json.bak` and you get a chat message.

On servers it can only count mobs the server sends to your game (usually within about 48–80 blocks), so very large ranges may show fewer mobs than are really there.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.19.3 or newer for your Minecraft version.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for your Minecraft version in your `mods` folder.
3. Recommended: [Mod Menu](https://modrinth.com/mod/modmenu), to open the settings from the mod list.
4. Download the jar for your Minecraft version from [Releases](https://github.com/RealCreate/Mob-Counter/releases) and put it in your `mods` folder:

   | Minecraft | Jar |
   |---|---|
   | 26.1, 26.1.1, 26.1.2 | `mob-counter-<version>-mc26.1.jar` |
   | 26.2, 26.3 | `mob-counter-<version>-mc26.2-26.3.jar` |
   | 26.4, 26.4.1 | `mob-counter-<version>-mc26.4.jar` |

Needs Java 25 (the Minecraft launcher provides it).

## Building

```sh
./gradlew build                   # for 26.2 and 26.3, output in build/libs/
./gradlew build -Ptarget=26.1.2   # for 26.1, 26.1.1 and 26.1.2
./gradlew build -Ptarget=26.4.1   # for 26.4 and 26.4.1
./gradlew build -Ptarget=26.3     # test-compile against 26.3
```

Nearly all code is in `src/main` and the same for every version. What differs is in `src/versions`, in folders named after the versions they are for (`only-26.1`, `from-26.2`, `until-26.3`, `from-26.4`); `build.gradle` picks the ones that fit. Every setting is one line in `Settings.java` (which also explains how to add one). Screens extend `ModScreen` and draw in `drawScreen`, and calls that changed go through `GameCompat`, `UiCompat` and `ContainerCompat`.

The jar compiled against 26.2 runs on 26.3 unchanged. One thing to know if you edit the code: 26.3 switched its input system from GLFW to SDL, so key and mouse-button constants such as `InputConstants.KEY_M` or `MOUSE_BUTTON_LEFT` have different values in each version (M: 77 vs 16; left button: 0 vs 1). Java copies `static final` number constants into our jar when it is compiled, so always look keys and buttons up by name at runtime (`InputConstants.getKey("key.keyboard.m")`, `"key.mouse.left"`), in the mod and in the tests.

### In-game test

```sh
./gradlew runProductionClientGameTest                 # on 26.2
./gradlew runProductionClientGameTest -Ptarget=26.3   # on 26.3 (or 26.1.2, 26.4.1...)
./gradlew runProductionClientGameTest -Ptarget=26.3 -PmodJar=path/to/26.2-built.jar   # the release jar on 26.3
```

This starts the real game (headless on Linux, needs `xvfb`; 26.3 and newer also need Vulkan, e.g. `mesa-vulkan-drivers`), spawns a set of mobs and checks the counter: the toggle key, rebinding the key in the settings screen, dragging the box, the Mod Menu button, and ESP through a wall. A second test (`MobCounterEdgeCaseGameTest`) checks the edge cases: broken config files, ESP while the camera shakes, every screen at small windows and large GUI scales, key binding, the colour picker, Reset, F3, a 270-mob farm, changing dimension and dying. Screenshots are saved to `run/screenshots/`. The first 26.3 run downloads the game's assets and can take over 10 minutes.

To test next to Living Seasons, pass its jar (it needs a newer Fabric Loader):

```sh
./gradlew runProductionClientGameTest -Ptarget=26.4.1 -Ploader_version=0.20.1 -PextraMods=path/to/living-seasons.jar -Ptests=seasons
```

## Releases

Every push to `main` automatically builds the mod, runs the in-game tests with each jar on every Minecraft version it is for (26.1 to 26.4.1) and, if they pass, publishes a new [GitHub Release](https://github.com/RealCreate/Mob-Counter/releases) with the three jars attached. The version goes up by one patch each time (1.0.0 → 1.0.1 → ...). Pushes that only change `.md` files, the license or the `.github` folder are skipped.

For a bigger bump (1.0.x → 1.1.0, or → 2.0.0), put `#minor` or `#major` in the first line of the commit message, or open **Actions → Build and release → Run workflow** and pick `minor` or `major`.

What changed in each version is in [CHANGELOG.md](CHANGELOG.md). Write new changes under **Unreleased** (`### Added`, `### Changed`, `### Fixed`): the release uses that part as its notes and then renames it to the new version number. To copy edited older entries onto their release pages, run **Actions → Update release notes from changelog → Run workflow**.
