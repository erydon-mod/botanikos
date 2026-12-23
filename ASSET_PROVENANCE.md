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

## Wisteria

[The wisteria artwork script](tools/art/wisteria_textures.py) draws the original bark and canopy tiles, four leaf sprays and four hanging flower clusters in both lilac and ivory using seeded Python and Pillow routines. The spray sheet and both flower sheets use two-by-two grids of 64-pixel cutouts.

## Ornamental grasses and lavender

[The grass generator](tools/art/ornamental_grasses.cjs) draws the original blades, stems and three intersecting plume planes at 64 pixels per block. It also projects the inventory icons. The reference photographs guided the colours and growth habits. Conquest reeds were a reference for arranging transparent foliage. All pixels and geometry come from the seeded drawing routines.

[The lavender generator](tools/art/lavender.cjs) draws the original grey-green sprigs, stems and three-plane flower spikes for White Lavender and Lilac Lavender. The shape and colours take inspiration from [‘Edelweiss’](https://www.rhs.org.uk/plants/218197/lavandula-%C3%97-intermedia-edelweiss/details) and [‘Provence’](https://plants.ces.ncsu.edu/plants/lavandula-x-intermedia-provence/common-name/lavender-provence/). The generator creates every pixel from seeded drawing routines. The six layouts share cutouts of matching lengths and place them at different angles and positions.

Run `node tools/art/ornamental_grasses.cjs` with Node.js 22.15 or newer to rebuild both families' cutout pages and icons in `assets/botanikos/textures/block/ornamental_grass` and the corresponding geometry in `assets/botanikos/grass`. Keep those resources together. Each geometry file stores three sizes with six layouts each, in order from small to large. Each layout has a face count followed by the page, texture rectangle, origin and two edge vectors for every cutout.

## Botanikos emblem and name plaque

Oliver's Parterre C artwork combines Kylorion stone, polished bronze and raised Cinzel SemiBold lettering. The two Blender animations use a moving light over the same materials as the still artwork. See [third-party notices](THIRD_PARTY_NOTICES.md) for font credits.

The Collection exporter samples the original transparent PNG sequences at 20 frames per second from 24 fps renders. Each loop omits the separate closing frame that duplicates the first lighting state.

| Artwork | Source and use |
| --- | --- |
| `assets/botanikos/icon.png` | The transparent 512 × 512 icon for Fabric and Mod Menu uses the full Botanikos name plaque on a padded square canvas from the Botanikos marketing pack. |
| `assets/botanikos/textures/item/emblem.png` | The 52-frame B animation supplies 43 square frames of 64 × 64 pixels for the Creative tab. Minecraft advances one frame each tick. |
| `assets/botanikos/textures/gui/botanikos-logo-gui.png` | The 183-frame name plaque animation supplies 152 frames of 256 × 70 pixels for the Mod Menu help screen. |
| `docs/branding/botanikos-logo.gif` | The same name plaque rendered against black for the repository README. This GIF stays outside the game JAR. |
