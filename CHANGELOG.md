# Changelog

All changes to Mob Counter, newest first. Releases up to 1.11.3 work on Minecraft 26.2 and 26.3, newer ones on every Minecraft 26 version.

<!--
How this file is used: write what's new under "Unreleased" (### Added / ### Changed / ### Fixed).
When a push to main is released, the release workflow uses the "Unreleased" part as the GitHub release
notes and then renames it to the new version number, with a fresh empty "Unreleased" above it.
-->

## Unreleased

## 1.18.5 – 1 January 2027

### Fixed
- **Ores from the seed (X-ray)** on servers that fill the stone with fake ores (Paper's anti-xray): with **X-ray** or **Boxes through walls** on as well, the fakes were drawn too and hid the real ones. Now, while the ores from the seed are on, ores that are closed in on all sides only get a box if the seed puts them there. Ores you can see into from a cave or tunnel always show.

## 1.18.4 – 1 January 2027

### Fixed
- **Keys in an inventory** (sort, move, throw, lock a slot, craft all, gear sets, Item Scroller on/off) now also work when they are set to a mouse button or to a combination like Ctrl + S. Before, those did nothing while an inventory was open. Holding the lock key no longer locks and unlocks the slot over and over.
- **Mouse Tweaks:** press on a stack and drag to collect the same items, as in the original mod. Collected items now stay on the mouse instead of being put down where you let go.
- **Mouse wheel and Ctrl + drag at a brewing stand** on servers with mcMMO: no stack is left on the mouse that isn't really there, which blocked the next move.
- **Autoclicker:** holding use or jump lets go when that is switched off while it runs, for example by changing to another profile.
- **Keep locked slots empty:** on a slow server, items could be moved out of their locked slots right after joining or changing dimension.

## 1.18.3 – 1 January 2027

### Fixed
- **Changing a number again**, such as the autoclicker's ticks: clicking the box now selects the old number, so what you type replaces it. Before, it was typed behind the old one (12 behind a 4 made 412), which was too high and not used. The same for colour codes and the X-ray seed.
- A number that is too low or too high now becomes the lowest or highest one that's possible, and a number box always shows the number in use when you leave it.

## 1.18.2 – 1 January 2027

### Changed
- **Quickcraft** now works exactly like the original mod, step by step:
  - With a full inventory it drops the stack in your hand and keeps crafting, throwing out what you made when it doesn't fit. Before, **Ctrl + Shift** with a full inventory stopped halfway and left the rest in the grid.
  - **Alt** drops the stack in your hand and puts what you made in your inventory, instead of throwing away what you made. Hold the slot where it lands (the last one of the hotbar) to throw that out too.
  - Filling the grid by hand with Ctrl held crafts as well.
  - A locked slot is never dropped, and it stays off if the original Quickcraft mod is installed too.

## 1.18.1 – 1 January 2027

### Changed
- **Brewing run** is much quicker: your player turns faster, clicks a stand as soon as it is in reach instead of stopping in front of it, and closes it right after putting the ingredient in, the way Auto brew does.

### Fixed
- **Brewing run** on servers with mcMMO stopped with "the server didn't take Gunpowder" (or another ingredient the game knows) although it was in the stand.
- **Auto brew** on servers with mcMMO could leave a stack on your cursor that wasn't really there.

## 1.18.0 – 30 December 2026

### Added
- **Brewing run** (Utilities): your player walks past your brewing stands and makes potions by itself. Choose the lever and the stands once by right-clicking them, pick a potion and press Start. Each stand gets one of each ingredient; then the lever is flicked to drop the finished potions, and once more for new bottles, and it starts over until an ingredient runs out. It stops as soon as you press a walk key or get hurt, and can go on where it was.
- **Your own potions** for the brewing run: **+ New potion** puts one together step by step from any items, for servers with custom potions such as with mcMMO.

## 1.17.1 – 29 December 2026

### Fixed
- **Living Seasons:** marauders, companions and robbers show their face in the counter instead of a plain square, and a tame elder dragon has the colour of a friendly mob.

## 1.17.0 – 24 December 2026

### Added
- **In the settings of MiniHUD, Tweakeroo, Litematica** and other mods that use MaLiLib, Mob Counter is now in the list of mods at the top right. Picking it opens Mob Counter's settings, and Esc goes back. Optional: nothing changes without those mods.

## 1.16.0 – 24 December 2026

### Added
- **Ores from the seed (X-ray, Minecraft 26.1 and 26.2):** boxes around ores on servers that hide them (anti-xray). Enter the world's seed at **X-ray: this world's seed** and switch on **X-ray: ores from the seed**, both in the X-ray tab. The mod works out where that seed puts the ores on your X-ray list, for the Overworld and the Nether, without asking the server. You need the seed; the mod can't find it out. It's a prediction, so ores that were mined and covered up again still show, and it doesn't fit worlds with data packs or plugins that change ores, amplified or large biomes worlds, or chunks from before 1.18.

## 1.15.0 – 24 December 2026

### Added
- **Auto brew** (Utilities, off by default): right-click a brewing stand with an ingredient, blaze powder or a bottle in your hand, and one goes into the right slot and the stand closes again. If it doesn't fit, the stand stays open. Also knows the extra ingredients of servers with mcMMO (can be switched off). Optional key.

## 1.14.0 – 24 December 2026

### Added
- **Sort in columns or in rows:** two new buttons (and keys) next to the sort button. Each kind of item gets its own column or row. The wheel over a sort button changes the order, and there is a new order by item id.
- **Item Scroller moves:** move whole stacks, all matching items or everything with the wheel, Alt + click or by dragging, and throw items by dragging with the drop key held.
- **Move and throw:** buttons and keys to move everything the other side already has (Shift: everything), and a key to throw every stack of an item.
- **Locked slots:** a padlock button above your inventory. Locked slots are never sorted, moved or emptied by accident.
- **Gear sets:** 9 saved layouts instead of one. Your saved layout is now set 1.
- **Auto refill** (off by default): a new stack or tool in your hand when one runs out or breaks.
- **Crafting help:** 18 saved recipes next to a crafting table, crafting as many as possible, and continuous crafting.
- **Quick trading:** Shift + click a villager's trade to do it as often as possible, and favourite trades.
- Other stacks of the item under the mouse are tinted.
- **Themes** for Mob Counter's screens (General → Theme): Minecraft (follows your resource pack), Dark, Midnight and High contrast.

### Changed
- **New settings screen:** all settings are now on one screen, laid out like Tweakeroo's: tabs at the top (All, General, Mobs, ESP, Chests...), a search box, and one list with each setting's name, control, key and a RESET button. It replaces the menu with separate screens. Your settings and keys stay as they are.
- Keys are set in the same row as what they switch, and the **Hotkeys** tab lists them all.
- Numbers can be typed, or set with a slider (the ↔ button).

### Fixed
- **Sorting with bundles:** sorting could put items inside a bundle. Bundles now only change places.

## 1.13.0 – 24 December 2026

### Added
- **Works together with the [Living Seasons](https://github.com/RealCreate/Living-Seasons) mod** (optional, nothing to set up):
  - The **info panel** stays below the season dial, and moves along when the dial comes down at sunrise. It also finds the boss bars again, which Living Seasons moves down.
  - The **counter** and the info panel show the heads of its dragons and guards, and the elder dragon counts as hostile. They are in the mob list for ESP and alerts too.
  - The elder dragon stays a **secret** until you can see it: the counter, ESP, alerts and the info panel don't give it away.
  - New lines in the **info panel**: a dragon's kind and growth, how dangerous a place makes a monster ("Danger V", in singleplayer), and "Too cold to grow" for crops in winter.
  - Its parchments (villages, caravans) slide in over the counter instead of under it.

## 1.12.1 – 22 December 2026

### Fixed
- **Chest tracker freezes:** with many remembered containers, saving the list froze the game for up to a second. It is now saved in the background.

### Changed
- **Smaller chest tracker files:** lists are now compressed (`<world>.json.gz`). Your existing lists are converted the first time you join each world, and the old file is moved to the backups.
- **Fewer chest tracker saves:** changes are saved at most every 30 seconds, and when you leave the world or close the game.
- **Chest tracker backups:** the last 5 daily backups are kept (was 7).

## 1.12.0 – 22 December 2026

### Added
- **Every Minecraft 26 version:** now also works on **26.4 and 26.4.1**, and on **26.1, 26.1.1 and 26.1.2**. There are three jars, so download the one for your version: `mc26.1`, `mc26.2-26.3` or `mc26.4`.

### Changed
- **Chest tracker on 26.4 servers:** servers no longer send the fingerprint that told their worlds apart, so on 26.4 the list is kept per server address. What you remembered on older versions is copied over when you are near those containers. Behind one proxy address, worlds share a list.

### Fixed
- **Mouse buttons on 26.3:** the game numbers mouse buttons differently since 26.3. The sort and layout buttons, Mouse Tweaks dragging, the colour picker's square and bars, and right-clicking a key to change its order now react to the right button.

## 1.11.3 – 8 December 2026

### Fixed
- **Autoclicker** now works in **freecam**: it keeps attacking and using what your player was looking at when freecam started, while you fly the camera around. (Jump is skipped in freecam, as the jump key flies the camera up.)

## 1.11.2 – 8 December 2026

### Fixed
- **Autoclicker** now really keeps attacking while a menu is open and when you tab out of the game. The game blocks attacks while any screen is open, so it didn't hit anything in the pause menu before.

### Changed
- **Keep going in menus** (was "Keep going in the pause menu") now covers every screen: the pause menu (also when you tab out), your inventory, chat and so on. Switch it off to make the autoclicker wait while a menu is open. In singleplayer the pause menu pauses the whole game; open the world to LAN to keep it going there.

## 1.11.1 – 8 December 2026

### Changed
- **Autoclicker:** armour stands now get hit like mobs (before, **Don't hit players and pets** skipped them). A named armour stand is still left alone, like named mobs.

## 1.11.0 – 8 December 2026

### Added
- **Inventory sorting** (Utilities → Sorting and layout...). A small sort button sits above chests, barrels, shulker boxes, ender chests, dispensers and hoppers, and above your own inventory. One click puts same items together into full stacks, then orders them, with empty slots at the end. Works on any server, as it uses normal slot clicks.
  - **Sort order:** item type (like items together, in the game's own order), name (A-Z) or amount (what you have most of first).
  - Your **hotbar is left alone** unless you switch on **Sort the hotbar too**.
  - **Sort key** (not set by default): in an inventory it sorts the part under the mouse; with no screen open it sorts your inventory.
- **Saved inventory layout.** Two more buttons in your own inventory, next to the sort button:
  - **Save layout** remembers what is in each hotbar slot, your armour slots and your offhand.
  - **Put back** moves those items back to their slots from anywhere in your inventory (armour gets put on, the shield goes to the offhand). Whatever was in the way goes where the item came from.
  - If the exact item is gone (broken pickaxe, eaten food), **a similar one stands in**: the best pickaxe, sword, axe, food or helmet you have. Can be switched off (**Use similar items**).
  - **Put back key** (not set by default) works with no screen open too, e.g. right after you respawn and pick your things up.
- The buttons hide themselves if Inventory Profiles Next is installed, as it has its own in the same place.

## 1.10.0 – 7 December 2026

### Added
- **Autoclicker** (Utilities → Autoclicker settings..., with its own on/off key). Clicks **attack**, **use** and **jump** for you; each can be held down or clicked every 1 to 40 ticks (the button also shows clicks per second). Replaces Auto Clicker (by Mikey, MIT), with these extras:
  - Attack can click **when your weapon is fully charged**, for full damage on every hit, as well as at a fixed speed or held down (to keep mining).
  - **Don't hit players and pets** (on by default): never hits players, tamed animals and horses, villagers, named mobs, iron golems you built, armor stands, item frames, boats or minecarts.
  - **Only when aiming at a mob**, **Not while blocking** (shield up), **Save the tool** (stops before the item in your hand breaks) and **Stop at low health** (3 hearts).
  - **Keep going in the pause menu**, for AFK farms with the game in the background. Chat and the inventory still pause it, and it lets go of every key it held.
  - It is always off after you join a world or server, and a small **Autoclicker: Attack** line shows in the corner you pick while it runs.
- **Mouse Tweaks** (Utilities → Mouse Tweaks...), working like the Mouse Tweaks mod (by YaLTeR, BSD-3-Clause), with the same options, names and defaults:
  - **RMB Tweak:** holding items, hold right-click and move over slots: one item goes into each slot straight away.
  - **LMB Tweak With Item:** holding items, hold left-click and move over slots with the same item to pick them all up onto your stack; with Shift, they are shift-clicked instead.
  - **LMB Tweak Without Item:** with nothing held, hold Shift and left-click, then move over slots: each one is shift-clicked.
  - **Wheel Tweak:** scroll over a stack to move items one at a time: down puts them in the other inventory, up takes matching items from it. In your own inventory it moves between the hotbar and the rest. **Wheel Tweak Search Order**, **Scroll Direction** (including Inventory Position Aware) and **Scroll Scaling** as in Mouse Tweaks.
  - Works in every inventory except the creative one. If the Mouse Tweaks mod is installed too, Mob Counter's stays off so they don't both act on one click.
- **Macro keys per world and per server.** The button at the top of the Macro keys screen switches between macros for **all worlds** and macros for **only the world or server you are in**. A macro set for this world wins there; left empty, the all-worlds one is used (shown greyed out in the box). Each server behind a proxy (lobby, survival...) counts as its own, and the same server joined by another address is still the same one, like the chest tracker.

### Changed
- **Info panel size:** text, hearts and item icons now look smooth at every size. Before, sizes like 85% or 115% made letters and icons jagged and uneven (some pixels twice as wide as others); at 100% (and other sizes that fit the screen pixels exactly) it stays pixel-sharp. The size slider moves freely and goes in 5% steps instead of 10% (the arrow keys move it one step), the panel glides to its new size instead of jumping, and while the mouse is on the slider the panel shows so you can see the size as you drag.

## 1.9.1 – 7 December 2026

### Fixed
- **Freecam:** clicking while in freecam no longer mines, attacks or uses items on whatever your (left behind) player is looking at.
- **Quickcraft** only crafts after you Ctrl-click a recipe in the recipe book. Before, holding Ctrl while moving items into the crafting grid by hand (or pressing Ctrl + Q) could craft by surprise.
- **Autofish** no longer stops for good when the chat or inventory is open at the moment it should throw again; it waits until the screen closes. On a laggy server it no longer reels in twice. **Use the next rod** now also works when a rod breaks (not only with Save the rod).
- **Macro keys:** a chat message longer than 256 characters is cut to 256, instead of getting you disconnected from the server.
- **X-ray:** a block added to the list sometimes stayed hidden until X-ray was switched off and on. Changing the list or a colour no longer makes the game rebuild the whole world after every click (once, when you close the list). Loading a profile with another X-ray list now updates X-ray right away.
- **X-ray boxes** are no longer drawn around lava and water: a lava lake used up all the boxes and hid the ores.

### Changed
- **Settings menu:** each part's short description is shown under its button again (it disappeared once there were seven parts); the menu uses two columns when that is what makes room for it. Shorter descriptions.
- Key buttons now say what they are, e.g. **Fullbright key: Not Bound** next to **Fullbright: OFF**, instead of two buttons both starting with "Fullbright".
- Options that only matter when another one is on are greyed out until it is: Throw again / Save the rod / Use the next rod (Autofish), Box range (Boxes through walls).
- X-ray settings: the first heading is now **See through stone** (it said "X-ray" three times).
- X-ray block list: the search box shows its hint even while it's selected, and the counter only says "scroll for more" when there is more.
- Macro keys: shows **Page 1 of 2** when the macros don't all fit.

## 1.9.0 – 7 December 2026

### Added
Mob Counter can now replace several other mods. Each part has its own switch, and three new buttons in the settings menu: **Visuals**, **X-ray** and **Utilities**.
- **Fullbright** (Visuals): everything fully lit, even deep caves at night, with an optional key. Replaces Full Brightness Toggle.
- **No Darkness effect** (Visuals): the Warden's and sculk shriekers' Darkness no longer dims and pulses the screen. Replaces No Darkness.
- **No water, lava and powder snow fog** (Visuals), each with its own switch, plus **Hide screen overlays** (underwater texture, fire on screen, frozen frame). Replaces Clear Water/Lava/PowderSnow.
- **X-ray**, from the old XrayMod: only the blocks in your list are drawn, so you see ores, spawners and chests through stone; the world is fully lit while it's on. Pick blocks with a search, give each a colour, or load a ready-made list (Ores, Valuables, Redstone, Storage). Optional key.
- **Boxes through walls** (X-ray): a coloured box around every X-ray block near you, visible through walls, even with X-ray off.
- **Freecam** (Utilities): fly the camera through walls while your player stays still, with a fly speed setting; it switches off when you take damage (can be turned off). Replaces Freecam.
- **Autofish** (Utilities): reels in when a fish bites and throws again, can stop before the rod breaks, and can move on to the next rod in your hotbar. Optional key. Replaces XPlus Autofish.
- **Quickcraft** (Utilities): Ctrl-click a recipe in the recipe book to craft it straight into your inventory (Ctrl + Shift for a full stack, Alt to drop it). Based on Quickcraft by Alex811 (MIT). Replaces Quickcraft.
- **Shulker box preview** (Utilities): shulker box tooltips show their contents as a grid in the box's colour. Replaces Shulker Box Tooltip.
- **Macro keys** (Utilities → Macro keys...): 10 keys that send a chat message or command; several in one macro separated by `;;`. Replaces Macro Keybinds.

### Changed
- The settings menu switches to two columns of buttons on small windows, so all seven parts fit.

## 1.8.5 – 6 December 2026

### Added
- **New main menu for the settings.** Mod Menu and the settings key now open a menu with one button per part of the mod, each with a short description: **Mobs** (counter, colours, ESP, alerts), **Chest tracker**, **Info panel** (the box at the top of the screen showing what you look at) and **Other tools** (spawn spots, lag finder, export, profiles).
- **Key combinations.** Any Mob Counter key can now be several keys held together: click the key button, hold e.g. Ctrl and B, and let go. Right-click the button to switch between **any order** (`Ctrl + B`) and **in this order** (`Ctrl → B`, Ctrl must be pressed first). Works with mouse buttons too. A **How keys work** page (the **?** buttons, or the main menu) explains it with examples.
- **Better colour picker:** a colour square (grey to full colour, bright to dark), a hue bar, and a see-through bar on a checkerboard, plus a before/after preview. The red/green/blue sliders and the palette are still there.
- **Transparency for every colour.** A **Transparency** slider (0% solid, 100% invisible), and hex codes can have two extra digits: `#RRGGBBAA` (`FF` solid, `80` half see-through, `00` invisible). Plain `#RRGGBB` still works. Used by tracers, ESP boxes, chest highlights and the counter text (outlines through walls are always solid).
- **Chest tracker: pick the highlight colour** (boxes, labels, tracer and marked slots) in its Settings tab.
- **Chest tracker: choose where the tracer points**: the nearest container, the furthest, or the one with the most or the fewest of the item you searched for (shulker boxes inside count too).
- **Chest tracker: drag to scroll.** Hold the scrollbar and move it, or hold the mouse on the items and move it up or down (a click without moving still picks the item). The scrollbar is wider and lights up under the mouse.

### Changed
- "More features" is split up: compact mode, the chunk line and alerts are under **Mobs → Alerts & more**; spawn spots, lag finder, export and profiles are under **Other tools**. The info panel and chest tracker have their own buttons in the main menu.

### Fixed
- In More features, the **Alert mobs...** button covered the **Profiles** heading and ran into the Profile button. The game tests now check every settings screen for buttons on top of each other.

## 1.8.4 – 6 December 2026

### Fixed
- **Chest tracker forgot your chests.** Containers out of view were wrongly treated as missing and deleted, so walking away from your storage wiped the list. They are now only forgotten when you are near them and they are really gone.
- On servers behind a proxy (Velocity, BungeeCord), all the servers shared one chest list and wiped each other's chests. Each server world now has its own list, recognised by the world itself instead of the address, so joining by a different address (local IP, domain) also finds the same list.
- The mob counter and info panel no longer draw over the player list: holding Tab now covers them.

### Added
- Chest lists saved by older versions are copied into the right server world automatically when their containers are found around you. **Import old lists** in the chest tracker's Settings tab copies them all at once. Old files are never deleted.
- Daily backups of the chest lists (the last 7 days are kept) in `config/mobcounter/chests/backups`, and an **Open folder** button.
- A chest list file that can't be read is kept (as `.broken`) instead of being overwritten, and items another server's mods or datapacks added are kept in the file.

## 1.8.3 – 6 December 2026

### Added
- **Searched items are marked inside chests:** when you open a container you searched for, the slots holding that item (or a shulker box with it inside) are marked green.
- **The chest tracker works for your whole world:** the new **Here / All** button searches and lists the containers of every dimension. Tooltips show how many containers hold an item in the Nether, the End, etc., and picking something that is only in another dimension tells you where it is.

### Changed
- The show/hide key no longer defaults to M, because Xaero's World Map and other map mods use M. If you had M and another mod also uses it, it is unset once and a chat message tells you. Keys that clash with other mods are reported every time the game starts.
- If Jade, WTHIT or Hwyla is installed, Mob Counter's info panel is switched off once so the two panels don't overlap (you can switch it back on).
- A container is only forgotten when you are within 32 blocks of it and it has been gone for 3 checks in a row.

### Fixed
- The ESP outline through walls now also works with Sodium and Entity Culling installed.
- Xaero's waypoints now update when you change dimension, and old "found" waypoints no longer stay behind.
- The Lag Finder marker is cleared when you change dimension instead of pointing at the wrong place.
- Copper chests stay remembered when they oxidise or get waxed.
- Long chest names in the Containers list and long lines in the Lag Finder are shortened instead of overlapping.
- The info panel no longer shows invisible mobs and players.
- On very small screens the counter shows "+N more types" instead of "No mobs nearby".
- "Container" and "5 min ago" can now be translated.
- Less stutter: the spawn spot scan is spread out over half a second, and mob heads are no longer rebuilt every frame.

## 1.8.2 – 6 December 2026

### Changed
- Tidier settings screen: display switches on the left, colours on the right, and one row of buttons for Move, Mob ESP and More features.
- While a key button is waiting for a key, Esc now removes the key, like Minecraft's own Controls screen (Delete and Backspace still work too).

## 1.8.1 – 6 December 2026

### Added
- New **Info panel** settings screen: on/off, mod name, size 50–150%, what to do with boss bars, move, and its key.
- The move screen now moves both the mob counter and the info panel.

### Changed
- By default the info panel moves down below boss bars instead of covering them.

### Fixed
- The mob head in a resized info panel.
- Opening the move screen from the title screen, before joining a world.

## 1.8.0 – 6 December 2026

### Added
- **All items overview:** the chest tracker screen now has tabs (All items / Containers / Settings). All items shows everything in your storage as one grid of icons with totals (big numbers shortened, like 7.1k); click an item or press Enter to highlight the containers holding it.
- The info panel shows a remembered container's contents as item icons, health as hearts, and horse speed (m/s) and jump height (m) coloured from poor to best.
- The highlight time is a slider: 5 seconds to 10 minutes, or until cleared.

### Changed
- The info panel looks like Jade: dark theme, smooth fade in and out, and smooth resizing.

### Fixed
- Mob heads: every vanilla mob and baby was checked and the framing fixed; mobs that can't look good as a head (fish, phantoms...) show their spawn egg.

## 1.7.0 – 6 December 2026

### Added
- **Chest tracker:** remembers what's in every container you open (chests, double chests, barrels, shulker boxes, hoppers...), saved per world and dimension. Search for an item, also inside shulker boxes, and the containers holding it light up through walls with a label and a line to the nearest one.
- The info panel shows what a remembered container holds and when it was last checked.
- **Xaero's Minimap and World Map** (optional): found containers become green waypoints, and optionally every remembered container shows as a grey dot on the world map.

## 1.6.1 – 6 December 2026

### Added
- The info panel shows the weakest tool that gets a block's drop as an icon, with a tick or cross for the tool in your hand.

## 1.6.0 – 5 December 2026

### Added
- New **More features** screen with:
  - **Info panel** for the mob or block you look at: health, armour, baby, owner, villager job, horse stats, crop growth, tool needed, redstone power and the mod it's from.
  - **Alerts:** a chat message and a sound when a mob you choose comes near.
  - **Spawn spots:** red (any time) and yellow (night only) tiles where hostile mobs can spawn.
  - **Lag finder:** the most crowded loaded chunks, with a marker to go there.
  - **Export:** mob counts and crowded chunks to the clipboard and a text file.
  - **Profiles:** named sets of settings, switched with a click or a key.
  - **Compact mode** and a "this chunk" line for the counter.

## 1.5.0 – 5 December 2026

### Added
- **Babies separately** (on by default): baby mobs get their own line, like "2× Baby Cow", below the adults.

## 1.4.0 – 5 December 2026

### Added
- **Entity rendering** switch and key: hides every entity except yourself. The counter and ESP keep working.

### Fixed
- The entity rendering switch on 26.3.

## 1.3.1 – 3 December 2026

### Fixed
- A crash when opening the settings from Mod Menu right after starting the game.

## 1.3.0 – 3 December 2026

### Added
- A chat hint on your first world join with the toggle key, and a warning if another mod uses the same key.

### Changed
- Hostile mobs are listed first, modded and invisible mobs show their spawn egg, and dark heads get a light background.
- The counter hides while the F3 screen is open.
- All settings screens fit small windows. Reset asks first; the colour picker can't be saved with a wrong colour code.

### Fixed
- ESP boxes and lines stay on the mobs when the camera shakes (getting hurt, view bobbing, nausea), and mobs right next to you get a box.
- A broken settings file no longer resets everything: only the broken settings are reset, the old file is kept as `mobcounter.json.bak`, and a chat message tells you.

## 1.2.0 – 3 December 2026

### Added
- **Mob ESP:** a glowing outline through walls, lines from the crosshair to each mob, and optional boxes, in each mob's colour. Settings for style, range and line width, on/off per mob type, and a searchable list of every mob with its own switch and colour.
- A colour picker with sliders, a colour code box and preset colours.

## 1.1.0 – 3 December 2026

### Added
- One row per mob type with its head, count and name, plus a total.
- A settings screen (Mod Menu or a key): colours per mob type, range, heads, names, background, keybinds and reset.
- Drag the counter anywhere on screen.

## 1.0.1 – 3 December 2026

### Changed
- Behind-the-scenes update to the automatic release builds.

## 1.0.0 – 3 December 2026

### Added
- First release: a counter of the mobs near you that you can show and hide.
