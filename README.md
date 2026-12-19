# Realistic Night Vision

Night vision mod for Minecraft by Victory Fire Studios.

You build goggles from a housing and image intensifier tubes, and the view through them works like real tubes: grain and noise when it's dark, halos and afterglow around bright lights, auto gain on each tube on its own, green or white phosphor.

## Features

- Goggles: PVS-14, PVS-7, PVS-31, RPNVG, GPNVG-18, L3 F-PANO, AN/PSQ-42 ENVG-B and a dual bridge mount
- Tubes with their own gain, resolution, halo and FOM. Calibrate them in the Tube Calibrator and fit them at the NVG Workbench
- Thermals: PAS-29B ECOTI clip-on, Skeet IR, thermal sensors
- IR laser and flashlight / weapon light
- Darkness Controller and NVG Quality Controller for world settings

Keys: N for night vision, L for the weapon light.

Works with Curios (goggle slot), Custom NPCs (NPCs can wear goggles), Distant Horizons and Iris shaders.

## Download

Get the jar from the [releases page](https://github.com/ID9999/realistic_night_vision_mod/releases).

- 1.21.1 NeoForge: `realisticnightvision-1.21.1-<version>-neoforge.jar`
- 1.20.1 Forge: `realisticnightvision-1.20.1-<version>-forge.jar`

## Source

- `neoforge-1.21.1`: NeoForge 21.1.265, Java 21 (main version)
- `forge-1.20.1`: Forge 47.4.13, Java 17 (ported from the 1.21.1 one)

To build, put the jars listed in `libs/README.md` into that folder's `libs` folder (only compiled against, not included in the mod), then run `gradlew build`. The jar ends up in `build/libs`.

## AI use

AI tools were used for the additions on top of the base mod, like the shaders, newer features and the 1.20.1 port, and for a few simple textures. All the 3D models, their textures and the NVG overlays were made by hand without AI.

## License

All Rights Reserved, see [LICENSE.txt](LICENSE.txt). You can play it and use it in videos and screenshots, but don't reupload it, release edited versions or use the code or assets somewhere else without asking first.

The Gradle setup is from the NeoForged MDK (MIT, see `TEMPLATE_LICENSE.txt`).
