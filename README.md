# Mob Counter

A small client-side Fabric mod that shows a list of every mob near you, with its type.

Works on **Minecraft 26.2 and 26.3** (one jar for both).

## Usage

| Key | Action |
|---|---|
| **M** | Turn the mob list on or off |
| *(unbound)* | Cycle scan range: 16 → 32 → 64 → 128 blocks |
| *(unbound)* | Switch between **every mob** and **grouped by type** |

You can rebind all three under **Options → Controls → Key Binds → Mob Counter**.

The list appears in the top-left corner:

- **Every mob view:** one line per mob, nearest first: name (plus its name tag, if it has one), type, distance.
- **Grouped view:** one line per kind of mob, with the count and the distance to the nearest one.

Mob types are colour-coded: **Hostile** (red), **Passive** (green), **Water** (aqua), **Ambient** (grey, e.g. bats), **Neutral/Other** (yellow, e.g. villagers, iron golems).

If the list is taller than the screen, it shows the nearest mobs and an "...and N more" line. The list hides with the rest of the HUD when you press F1.

It only counts mobs your client knows about, so on servers the range is limited by the server's entity tracking distance.

## Install

1. Install [Fabric Loader](https://fabricmc.net/use/) 0.19.3 or newer for your Minecraft version.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) for your Minecraft version in your `mods` folder.
3. Put `mob-counter-<version>.jar` in your `mods` folder.

Needs Java 25 (the Minecraft launcher provides it).

## Building

```sh
./gradlew build              # compiles against 26.2, output in build/libs/
./gradlew build -Ptarget=26.3  # test-compile against 26.3
```

The jar is compiled against 26.2 and runs on 26.3 unchanged. One thing to know if you edit the code: 26.3 switched its input system from GLFW to SDL, so key code constants such as `InputConstants.KEY_M` have different values in each version (77 vs 16). The mod looks keys up by name (`"key.keyboard.m"`) at runtime instead, so don't use those constants for default keys.

## Releases

Every push to `main` automatically builds the mod and publishes a new [GitHub Release](https://github.com/RealCreate/Mob-Counter/releases) with the jar attached. The version goes up by one patch each time (1.0.0 → 1.0.1 → ...). Pushes that only change `.md` files or the license are skipped.

For a bigger bump (1.0.x → 1.1.0, or → 2.0.0), open **Actions → Build and release → Run workflow** and pick `minor` or `major`.
