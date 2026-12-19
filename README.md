# CleanShave

Fixes Minecraft's `Beardifier` so structures no longer generate oversized rectangular plateaus around empty bounding-box margins or air-only connector plates (such as `pillager_outpost/base_plate` and `feature_plate`).

## What it does

- Computes a compact 2D Euclidean distance field for each rigid jigsaw piece's actual non-air/non-marker blocks (`air`, `structure_void`, `jigsaw`, and `structure_block` are ignored).
- Skips empty connector plates completely from both `Beardifier.pieces` and `affectedBox`.
- Applies to all non-`NONE` `TerrainAdjustment` modes (`BEARD_THIN`, `BEARD_BOX`, `BURY`, `ENCAPSULATE`):
  - `BEARD_THIN` uses the ground contact layer so overhanging roofs do not widen terrain plateaus (while keeping support for templates with a tiny 1-block sub-floor dip).
  - `BEARD_BOX`, `BURY`, and `ENCAPSULATE` use the 2D projection of all real blocks in the template.
- Recursively unwraps `ListPoolElement` (e.g. pillager outpost watchtowers) without double-counting contributions.
- Zero configuration required.

## Branches

- `26.3-fabric` — Minecraft 26.3 (Fabric)
- `26.3-neoforge` — Minecraft 26.3 (NeoForge)
- `1.21.1-fabric` — Minecraft 1.21.1 (Fabric)
- `1.21.1-neoforge` — Minecraft 1.21.1 (NeoForge)

## License

CC0-1.0
