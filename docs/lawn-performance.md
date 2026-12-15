# Lawn performance in Botanikos 0.1.13

The upward chamfer adds **zero saved block states**. There are still four states for Lawn and 64 for Lawn Layer, including facing and waterlogging. Minecraft computes the shape when rebuilding a chunk. Existing lawns need no conversion.

## Model building

We compared 0.1.12 and 0.1.13 on the same machine using Java 17 and Minecraft 1.20.1. The test emitted the actual baked models into an Indigo counting renderer. Each layout covers 12 × 12 blocks, all four facings and the complete 6 × 6 texture repeat. After six warm-ups, each of 13 paired passes emitted 7,920 blocks per version, alternating which version ran first.

| Layout | 0.1.12 µs/block | 0.1.13 µs/block | CPU time saved | World reads before → after | Quads before → after |
| --- | ---: | ---: | ---: | ---: | ---: |
| Flat Lawn | 3.28 | 1.63 | 51.0% | 14 → 17 | 129.61 → 129.61 |
| Flat four-layer lawn | 3.87 | 2.55 | 35.8% | 9 → 9 | 133.61 → 129.61 |
| Full and eight layers | 3.40 | 1.70 | 50.5% | 14 → 17 | 129.61 → 129.61 |
| Full and seven layers | 5.59 | 3.17 | 42.0% | 19.5 → 14.5 | 131.61 → 130.61 |
| Full and six layers | 5.47 | 4.12 | 24.5% | 19.5 → 11.5 | 137.61 → 131.61 |
| Seven and three layers | 5.33 | 4.30 | 23.7% | 17 → 10 | 135.61 → 132.61 |
| Corners in 3 × 3 patches | 6.00 | 4.14 | 26.2% | 16.33 → 9.67 | 135.17 → 131.83 |
| Six-block-wide terraces | 4.32 | 2.72 | 37.4% | 13.67 → 12.83 | 132.61 → 129.94 |

Times are medians. The saving is the median percentage across matched pairs. Counts are averages per block. Light is fixed and the test precalculates vanilla culling. It excludes GPU drawing, shader costs, lighting computation, chunk uploads and the rest of Minecraft. These percentages describe **CPU time building the Lawn model**. They cannot predict a frame rate increase.

## Costs and limits

- The biggest cost remains the grass blades. Each block still emits about 129 blade faces, including both sides of every blade. The same density, three pitches, mowing directions and 6 × 6 pattern are preserved. A dense lawn can still be demanding to draw with shaders.
- Baking the four directions once lets a flat full block submit its blade mesh directly. This uses about 1.9 MiB of additional Indigo mesh data per atlas. Other heights translate the blades vertically and keep the existing light sampling.
- Each block samples its immediate neighbours once for the shape. Side clipping reuses those heights. The extra reads on full lawns check the next cell up for stacked layers. Flat interiors share a result, hidden walls are skipped and straight vertical rims use a single quad per material.
- The shape cache stores only geometry encountered during play. Its index has 6,561 slots, one for each possible combination of eight raised, flat or lowered points. The eight test layouts populated 18 shapes and used about 36 KiB. A separate stress test found 3,104 shapes using about 4.8 MiB across 390,625 neighbourhoods. No tiles, biome colours, positions or worlds are stored in the cache.
- Temporary allocation per block stayed at 48 bytes for flat full lawns. It rose from 144 to 164 bytes in the two-layer step test and fell from 144 to 116 bytes at one-layer steps. These figures include the test context and depend on JVM optimisation.

## Running the checks

`gradlew.bat verifyLawnGeometry` runs automatically during `build`. It checks all layer pairs, all 4,096 arrangements of four lawn heights around a corner, full blocks, stacked edges, thin turf and slab support.

`gradlew.bat benchmarkLawn` runs a shorter standalone benchmark for the current checkout with five warm-ups and nine measured passes. Compare equivalent machines and keep other workloads steady. The benchmark is separate from the build because timings vary.

In a separate Minecraft test world, we checked matching views with Sodium, Indium and Iris, both with Complementary Unbound enabled and with shaders off. The checks included one-, two- and four-layer drops, a stack over a full block, thin layers, bends and a junction. The first prototype exposed a triangular gap at a stacked corner. The final build restores the small face that closes it. Both versions showed an isolated sky-coloured pixel on a four-layer edge with shaders off.
