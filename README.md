# CleanShave

Fixes Minecraft's `Beardifier` so structures no longer generate oversized rectangular plateaus around empty bounding-box margins or air-only connector plates (such as `pillager_outpost/base_plate` and `feature_plate`).

## What it does

- Computes a compact 2D Euclidean distance field for each rigid jigsaw piece's actual non-air/non-marker blocks (`air`, `structure_void`, `jigsaw`, and `structure_block` are ignored).
- Skips empty connector plates completely from both `Beardifier.pieces` and `affectedBox`.
- Applies to all non-`NONE` `TerrainAdjustment` modes (`BEARD_THIN`, `BEARD_BOX`, `BURY`, and `ENCAPSULATE` on 1.20.5+):
  - `BEARD_THIN` uses the ground contact layer so overhanging roofs do not widen terrain plateaus (while keeping support for templates with a tiny 1-block sub-floor dip).
  - `BEARD_BOX`, `BURY`, and `ENCAPSULATE` use the 2D projection of all real blocks in the template.
- Recursively unwraps `ListPoolElement` (e.g. pillager outpost watchtowers) without double-counting contributions.
- Zero configuration required.

## Branches (5 API eras × 2 loaders)

| Era | MC Versions | Branches | Java |
| --- | --- | --- | --- |
| 1 | `1.20` – `1.20.4` | `1.20.1-fabric`, `1.20.1-forge` | 17 |
| 2 | `1.20.5` – `1.21.8` | `1.21.1-fabric`, `1.21.1-neoforge` | 21 |
| 3 | `1.21.9` – `1.21.11` | `1.21.11-fabric`, `1.21.11-neoforge` | 21 |
| 4 | `26.1` – `26.2` | `26.2-fabric`, `26.2-neoforge` | 25 |
| 5 | `26.3` – `26.4.1` | `26.3-fabric`, `26.3-neoforge` | 25 |

## License

CC0-1.0
