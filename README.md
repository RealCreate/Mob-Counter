# Mob Counter

A small client-side Fabric mod that shows how many of each mob are near you, with each mob's head next to its count, plus an optional mob ESP (outlines through walls, tracer lines and boxes) to find them.

Works on **Minecraft 26.2 and 26.3** (one jar for both), in single-player and on any server. Nothing needs to be installed on the server.

```
Mobs: 26 (32m)
[zombie head]   5× Zombie
[cow head]      4× Cow
[skeleton head] 3× Skeleton
...
```

## Usage

- Press **M** to show or hide the counter. You can change this key.
- Open the settings from **Mod Menu** (click Mob Counter, then the settings icon), or bind the optional "Open Mob Counter settings" key.

## Settings

| Setting | What it does |
|---|---|
| **Colours** | A colour for each mob type: Hostile, Passive, Water, Ambient (bats), Neutral (villagers, golems), plus the title. Click the swatch to cycle through colours, or type a hex code like `#FF8800`. |
| **Range** | How far to look: 16, 32, 48, 64, 96 or 128 blocks. |
| **Mob heads / Mob names / Background** | Turn each part of the box on or off. With names off you get just heads and counts. |
| **Move on screen...** | Drag the box anywhere on screen. Arrow keys nudge it by a pixel (hold Shift for 10). It keeps its place when you resize the window. |
| **Keybinds** | Click a key button, then press the new key (or a mouse button). Esc unbinds it. The keys are also listed under Options → Controls → Key Binds → Mob Counter. A key shown in red is also used by something else. |

Settings are saved to `config/mobcounter.json`.

## Mob ESP

Open **Settings → Mob ESP...**, or bind the "Turn mob ESP on/off" key.

| Setting | What it does |
|---|---|
| **Outline** | A glowing outline around each mob in its colour, visible through walls. |
| **Tracers** | A line from your crosshair to each mob, so you can follow it. Mobs behind you point to the side of the screen you need to turn to (or the bottom if they're straight behind). |
| **Boxes** | A box around each mob, visible through walls. |
| **Range / Lines** | How far ESP reaches (16–256 blocks) and how thick tracers and boxes are. |
| **Mob types** | Click Hostile, Passive, Water, Ambient or Neutral to turn ESP on or off for all of them. |
| **Individual mobs** | Every mob in the game, with search. For each one: follow its type, always on, or always off, and its own colour (click the colour square to open the colour picker). A mob's own colour is also used in the counter. ↺ puts it back to its type's settings. |

The colour picker has red/green/blue sliders, a hex box and a palette of preset colours.

ESP only shows mobs your game knows about, so on servers it is limited by the server's entity tracking range. Many servers don't allow ESP mods, so check the rules first.

If there are more mob types than fit on screen, the box shows the most common ones and a "+N more types" line. It hides with the rest of the HUD when you press F1.

On servers it can only count mobs the server sends to your game (usually within about 48–80 blocks), so very large ranges may show fewer mobs than are really there.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.19.3 or newer for your Minecraft version.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for your Minecraft version in your `mods` folder.
3. Recommended: [Mod Menu](https://modrinth.com/mod/modmenu), to open the settings from the mod list.
4. Download `mob-counter-<version>.jar` from [Releases](https://github.com/RealCreate/Mob-Counter/releases) and put it in your `mods` folder.

Needs Java 25 (the Minecraft launcher provides it).

## Building

```sh
./gradlew build                 # compiles against 26.2, output in build/libs/
./gradlew build -Ptarget=26.3   # test-compile against 26.3
```

The jar is compiled against 26.2 and runs on 26.3 unchanged. One thing to know if you edit the code: 26.3 switched its input system from GLFW to SDL, so key code constants such as `InputConstants.KEY_M` have different values in each version (77 vs 16). The mod looks keys up by name (`"key.keyboard.m"`) at runtime instead, so don't use those constants for default keys.

### In-game test

```sh
./gradlew runProductionClientGameTest                 # on 26.2
./gradlew runProductionClientGameTest -Ptarget=26.3   # on 26.3
```

This starts the real game (headless on Linux, needs `xvfb`; 26.3 also needs Vulkan, e.g. `mesa-vulkan-drivers`), spawns a set of mobs and checks the counter: the toggle key, rebinding the key in the settings screen, dragging the box, the Mod Menu button, and ESP through a wall. Screenshots are saved to `run/screenshots/`.

## Releases

Every push to `main` automatically builds the mod and publishes a new [GitHub Release](https://github.com/RealCreate/Mob-Counter/releases) with the jar attached. The version goes up by one patch each time (1.0.0 → 1.0.1 → ...). Pushes that only change `.md` files or the license are skipped.

For a bigger bump (1.0.x → 1.1.0, or → 2.0.0), put `#minor` or `#major` in the first line of the commit message, or open **Actions → Build and release → Run workflow** and pick `minor` or `major`.
