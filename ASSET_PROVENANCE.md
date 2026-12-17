# Botanikos artwork

## Lawn

The 4 December 2026 artwork began with two original, text-prompted images generated for Botanikos using OpenAI image generation. Conquest Reforged served as a visual reference for how adjacent grass should look in the game. No Conquest artwork went into the shipped textures.

| Image used during authoring | SHA-256 of the source image |
|---|---|
| Mown grass | `ed043f32786507285052540bea06014e22e4baeddbb73e1e47360dddca61d330` |
| Garden soil | `a25d34d71432ffe83b3a621a05970436732478823a094e2bf036e538f0c5fa7c` |

The seven files below live in `assets/botanikos/textures/block`. The first lawn appeared in commit `9c2ca79`. Commit `e10ebd7` contains the seven textures used in 1.0.0.

| PNG files | How they were made |
|---|---|
| `mowed_lawn_top`, `mowed_lawn_edge` | Python, NumPy and Pillow processed the grass image into a repeating greyscale surface and a cutout edge for biome tinting. |
| `mowed_lawn_layer_rim` | The edge image supplied the colour values for the opaque layer rim. |
| `mowed_lawn_soil` | The separate soil image was resampled, made tileable and adjusted to the lawn's palette. |
| `mowed_lawn_blades`, `mowed_lawn_blades_profile`, `mowed_lawn_fronds` | Seeded Python drawing routines painted the raised grass blades and their profiles into transparent sprite sheets. |

## Topiary and hedges

[The source artwork script](tools/art/topiary_textures.py) draws both species, both sprig patterns, the stem and both repeating hedge textures using Python and Pillow. These seven artwork files are part of Botanikos.

## Mod icon

`assets/botanikos/icon.png` is the unmodified transparent 256 × 256 Parterre C emblem from the Botanikos marketing pack. The Blender design combines Kylorion stone, polished bronze and a raised B in Cinzel SemiBold. See [third-party notices](THIRD_PARTY_NOTICES.md) for font credits.
