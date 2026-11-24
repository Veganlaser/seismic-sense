# Seismic Sense: Fabric · NeoForge · Forge (Minecraft 1.21.9–1.21.10)

Feel the world through the ground. Press **V** to switch it on: the world fades
to black, and you "see" through vibrations. Footsteps, doors, falling blocks and
explosions send pixel ripples through connected solid terrain, revealing whatever
they pass. **Crouch** or press **G** to stomp out a strong ping. Your sense fades
while your feet are off the ground, and you only detect creatures standing on it;
once detected, they keep glowing until they leave the area.

## Controls

| Key | Action |
| --- | --- |
| **V** | Toggle Seismic Sense |
| **G** | Stomp (also: crouch, unless turned off in settings) |
| **O** | Settings |

Rebind them under Options → Controls → Key Binds → Seismic Sense.
On NeoForge and Forge the settings are also reachable from the **Mods** list
(select Seismic Sense → **Config**).

## Project layout

```
common/    all the real code (logic, rendering, menus, mixins), shared by every loader
fabric/    Fabric glue + build      → jars/seismicsense-fabric-*.jar
neoforge/  NeoForge glue + build    → jars/seismicsense-neoforge-*.jar
forge/     Forge glue + build       → jars/seismicsense-forge-*.jar
build-all.bat   builds all three and copies the jars into jars/
```

Each loader folder is its own independent Gradle build that pulls in `../common`.
Change code in `common/` once, and every loader gets it.

## Build it

1. Install **Java 25 JDK** (Temurin).
2. Double-click **`build-all.bat`**. The first build of each loader downloads
   Gradle, Minecraft and that loader, so the first run takes a while.
3. The jars land in **`jars/`**. Use the one matching your loader:
   - Fabric: also needs **Fabric API** in `mods`.
   - NeoForge / Forge: nothing else needed.

To build just one loader, open its folder and double-click `build-and-log.bat`.
If a build fails, send that folder's `build-log.txt` to Claude.

## In-game notes

- Don't use the **Fabulous** graphics setting / "Improved Transparency": it takes a
  different render path that the mod doesn't hook yet.
- Settings are saved to `.minecraft/config/seismicsense.json` (shared by all loaders).
- Client-side only: it never needs to be on a server.

## Versions

| Loader | Minecraft | Loader version | Build plugin |
| --- | --- | --- | --- |
| Fabric | 1.21.9–1.21.10 | Fabric API 0.138.4+1.21.10, Mod Menu 16.0.1 (optional) | Loom 1.19 (remap) |
| NeoForge | 1.21.9–1.21.10 | 21.10.64 (built against) | ModDevGradle 2.0.148 |
| Forge | 1.21.9–1.21.10 | 60.1.18 (built against; needs 59+) | ForgeGradle 7 |
