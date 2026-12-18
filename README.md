# Realistic Night Vision

A Minecraft mod by **Victory Fire Studios** that makes night vision far more realistic. You build goggles from housings and image intensifier tubes. What you see through them behaves like real tubes: noise and grain in the dark, halos and afterglow around bright lights, separate automatic brightness control for each tube, and green or white phosphor.

## Contents

- **Goggles:** PVS-14 monocular, PVS-7, PVS-31 binoculars, RPNVG, GPNVG-18 panoramic, L3 F-PANO and AN/PSQ-42 ENVG-B fusion goggles, and a dual bridge mount.
- **Tubes:** green and white phosphor image intensifiers, each with its own specs (gain, resolution, halo, FOM). Unfinished tubes are calibrated to a spec grade in the Tube Calibrator and fitted into housings at the NVG Workbench.
- **Thermal:** PAS-29B ECOTI clip-on, Skeet IR thermal monocular, thermal sensors.
- **Equipment:** IR laser, flashlight / weapon light.
- **World settings:** Darkness Controller and NVG Quality Controller.

Default keys: **N** toggles night vision, **L** toggles the weapon light.

## Versions

| Folder | Minecraft | Loader | Java |
|---|---|---|---|
| [`neoforge-1.21.1`](neoforge-1.21.1) | 1.21.1 | NeoForge 21.1.265 | 21 |
| [`forge-1.20.1`](forge-1.20.1) | 1.20.1 | Forge 47.4.13 | 17 |

Current version: **1.0.5**. The 1.21.1 NeoForge version is the main one; the 1.20.1 Forge version is ported from it.

Optional support: Curios (a goggle slot), Custom NPCs (NPCs wearing goggles), Distant Horizons, and Iris shader packs.

## Building

Each folder is a standalone Gradle project.

1. Put the jars listed in that folder's [`libs/README.md`](neoforge-1.21.1/libs/README.md) into its `libs` folder. The build only compiles against them; they aren't included in the mod.
2. In the folder, run `gradlew build` (`gradlew.bat build` on Windows).
3. The mod jar is in `build/libs`.

## License

Copyright © 2026 Victory Fire Studios. **All Rights Reserved.** You may play the mod and make videos and screenshots with it. You may not re-upload it, release modified versions, or use its code or assets elsewhere without permission. See [LICENSE.txt](LICENSE.txt) for the full terms.

The Gradle build setup comes from the NeoForged MDK, which is under the MIT license (see `TEMPLATE_LICENSE.txt` in each folder).
