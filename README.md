# Seismic Sense

*Feel the world through the ground.*

A client-side Minecraft mod for **Fabric, NeoForge and Forge**. Toggle seismic sense and the world goes dark. Footsteps, stomps, doors, block breaks and explosions send vibrations rippling through connected solid terrain, revealing every surface they pass through. Rock carries vibrations far, while sand, leaves and wool dampen them, and air and water stop them. Creatures you sense through the ground stay outlined with Minecraft's glowing effect.

## Controls

| Key | Action |
| --- | --- |
| **V** | Toggle Seismic Sense |
| **G** | Stomp: a strong, wide pulse (crouching also stomps unless turned off) |
| **O** | Settings menu |

All keys can be rebound under *Options → Controls → Key Binds → Seismic Sense*. The settings are also available from the Mods list (NeoForge/Forge) and from [Mod Menu](https://modrinth.com/mod/modmenu) on Fabric.

## Features

- Vibrations travel block by block through the terrain, so caves beneath you are revealed.
- Pixel-art ripples on Minecraft's 16×16 texture grid, one-pixel block edges and real block shapes (slabs, stairs, fences, bushes).
- Five colour themes (Sculk, Moonlight, Ember, Amethyst, Earth) with stepped, palette-style fading.
- Sensed mobs and players stay highlighted. Players glow in their Locator Bar colour (team colour on 1.21.5), and mobs glow in a colour you choose.
- Optional outline on yourself, in your Locator Bar colour or a custom RGB colour.
- A passive faint pulse while standing still, and the sense fades while you're airborne.
- Compatible with Sodium (tested on 26.2 and 26.3).

## Supported versions

Each Minecraft version group is a separate, self-contained project folder:

| Folder | Minecraft | Fabric API | NeoForge | Forge | Java |
| --- | --- | --- | --- | --- | --- |
| [`mc-26.3`](mc-26.3) | 26.3 | 0.166.2 | 26.3.0.102 | 66+ | 25 |
| [`mc-26.2`](mc-26.2) | 26.2 | 0.161.0 | 26.2.0.95 | 65+ | 25 |
| [`mc-26.1`](mc-26.1) | 26.1 – 26.1.2 | 0.155.3 | 26.1.x | 62+ | 25 |
| [`mc-1.21.11`](mc-1.21.11) | 1.21.11 | 0.141.6 | 21.11.x | 61+ | 21 |
| [`mc-1.21.10`](mc-1.21.10) | 1.21.9 – 1.21.10 | 0.138.4 | 21.9+ | 59+ | 21 |
| [`mc-1.21.8`](mc-1.21.8) | 1.21.6 – 1.21.8 | 0.136.1 | 21.6+ | 56+ | 21 |
| [`mc-1.21.5`](mc-1.21.5) | 1.21.5 | 0.128.2 | 21.5.x | 55+ | 21 |

Fabric needs Fabric API. Mod Menu is optional.

## Project layout (inside each version folder)

```
common/     All the real mod code, shared by every loader (no loader APIs)
fabric/     Fabric entry point + fabric.mod.json   (standalone Gradle build)
neoforge/   NeoForge entry point + neoforge.mods.toml (standalone Gradle build)
forge/      Forge entry point + mods.toml          (standalone Gradle build)
build-all.bat   Builds all three loaders and copies the jars into jars/
```

Each loader folder adds `../common` as an extra source folder. Rendering hooks Minecraft directly through mixins, so it doesn't depend on any loader's render events.

## Building

1. Install a **Java 25 JDK** (e.g. [Temurin](https://adoptium.net/)). Gradle downloads Java 21 automatically for the older versions.
2. Open the version folder you want, e.g. `mc-1.21.11`.
3. On Windows, double-click **`build-all.bat`**. To build one loader, run **`build-and-log.bat`** in that loader's folder, or `./gradlew build` on macOS/Linux.
4. The jars appear in `jars/` (or in `<loader>/build/libs/`).

The first build of each loader downloads and sets up Minecraft, which takes a few minutes. If a download times out, run it again.

## License

[MIT](LICENSE) © GunnaTheEvil
