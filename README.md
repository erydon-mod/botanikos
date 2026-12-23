# ERYDON Botanikos 1.0.15

![Animated Botanikos logo](docs/branding/botanikos-logo.gif)

Botanikos adds lavender, ornamental grasses, climbing wisteria, boxwood and yew hedges, clipped topiary and directional lawns to Fabric on Minecraft 1.20.1. Look for the animated **B** on the **ERYDON Botanikos** Creative tab. All eighteen items are also in **Natural Blocks**.

If you use Mod Menu, select **ERYDON Botanikos** and open its configuration screen. The Botanikos plaque appears above links to this guide and the issue tracker. Earlier builds use **Botanikos** in both Mod Menu and Creative.

### Lavender

![White and Lilac Lavender at 1, 1½ and 2 blocks, rendered from the mod's models](docs/lavender.png)

Plant **White Lavender** (`botanikos:lavender_white`) or **Lilac Lavender** (`botanikos:lavender_lilac`). Both start at **1½ blocks** tall. Right-click with the same colour to cycle through **2**, **1** and **1½** blocks.

Each size has six shapes chosen by planting position. Larger plants spread wider and have more silver-green leaves and flower spikes, all at 64 pixels per block. The three intersecting planes along each spike keep the flowers visible from the side.

Like the ornamental grasses, lavender sits on layered ground and lets you walk through it. Only the root takes up a block.

### Ornamental grasses

![The four grasses at 1½, 2½ and 3½ blocks, rendered from the mod's models](docs/ornamental-grasses.png)

| Grass | Appearance | Block ID |
| --- | --- | --- |
| Pampas Grass | Tapered plumes with fine ivory highlights | `botanikos:pampas_grass` |
| Dark Fountain Grass | Arching dark seed heads | `botanikos:dark_fountain_grass` |
| Pink Miscanthus | Branching pink fans | `botanikos:pink_miscanthus` |
| Feather Reed Grass | Narrow golden spikes | `botanikos:feather_reed_grass` |

Each grass starts at **2½ blocks** tall. Right-click it with the same item to cycle through **3½**, **1½** and **2½** blocks. Each size uses 64 pixels per block. Larger clumps spread wider and have more blades and flower heads. Three planes meet along each plume to keep it full from the side.

Each plant uses one block at the root, fits layered ground and lets you walk through it. Aim at the body or the central plumes to select it. The outermost tips leave room to work on the next block.

Each size has six layouts. Botanikos uses Synapheia's staggered position rule with two groups of three, so neighbouring blocks get different layouts and a plant keeps its appearance when the world reloads. This works independently of ERYDON.

### Wisteria

Use **Lilac Wisteria** (`botanikos:wisteria_lilac`) or **White Wisteria** (`botanikos:wisteria_white`). Both colours join each other, so you can change colour halfway along a branch.

1. Stack four blocks on either side of a path. The lower pieces twist together into woody stems. The tops flower. Stems reach down to meet layered ground and bottom slabs.
2. Join the tops with a horizontal row. Build another row alongside it for a wider pergola or directly above it for one thicker canopy. Stems follow solid walls and the flowers hang on the open sides.
3. Right-click a piece with an empty hand to cycle between **Automatic**, **Stem** and **Flowering canopy**. Use Stem for a bare branch or Canopy to add flowers partway up an upright. Return it to Automatic to follow the surroundings again.

Automatic placement responds to the blocks you build. The vine never spreads on its own. Pieces flower at the top of a stack and wherever the vine branches sideways. Leaf sprays overlap between rows, and short, medium and long flower clusters hang from different heights. There are 32 variations chosen by position, so a long row keeps its pattern when you reload it. You can walk through the stems and flowers.

### Hedges

![Boxwood at 45° and yew at a shallower angle, rendered from the hedge models. The squares show where to plant each piece.](docs/hedge-diagonals.png)

Place **Boxwood Hedge** (`botanikos:box_edging`) or **Yew Hedge** (`botanikos:yew_hedge`) along a path or around a bed. A single row is half a block wide and half a block high. Adjacent pieces of the same species join across block boundaries. Two perpendicular neighbours form a rounded bend, and three or four form a junction. Both species use the matching topiary's 64-pixel foliage artwork on a continuous six-by-six repeat.

For a **45° diagonal**, place each matching piece one block along and one across. For a **shallower diagonal**, go two blocks along and one across. A nearer hedge takes priority, so filling in a corner makes the hedge follow the bend.

Both diagonals can follow the foot of an angled wall. Blocks between the ends stay in place, even where the foliage overlaps them. A solid wall can hide part of the join.

Both hedges have dark green foliage. Yew has a cooler green and a softer curve along the top, with sprays of needles wrapping over the edges.

Stack a second piece to make a two-block-high hedge. The sides stay straight between stacked pieces. Low edging meets the taller hedge in a single rise with a rounded end. Each further piece adds one block, up to the world's build height. A piece left on its own vertically returns to half height. Players can walk through the hedge and select it by its outline.

Place the hedge directly on layered ground. A run follows rises and falls of up to two eighths of a block per step, including the step from a full block to a thin layer on the next level. Steeper changes leave rounded ends. Stack matching pieces to carry the slope along the top of a taller hedge.

A single piece forms a circular column. Stack pieces in the same spot to make a taller round column. Adjacent pieces within reach join the run.

Enable **Smooth Lighting** in Minecraft's video settings for a gradual falloff of lantern light across hedge sections.

### Topiary

Choose a **Ball**, **Beehive** or **Cone** in either **Buxus (Boxwood)** or **Yew**. Beehives have a broad base and a domed crown. Cones taper to a rounded tip. Both curve under at the base to reveal a short woody stem.

Buxus has small, rounded leaves in opposite pairs. Yew has sprays of flat needles. Medium and large crowns have three closely spaced layers of leaves with darker foliage behind them.

Right-click with the matching shape and species to cycle through heights of one, two and three blocks. You can also change `size` or `layers` with a Debug Stick. Plants centre on their planting block and sit flush on layered terrain. The crown can overlap hedges, walls and other crowns. You can walk through the plant and point at the crown or stem to select it.

Sneak and use a matching topiary item on top of a crown to stack another plant. A different shape or species can be placed on top with a regular right-click. The upper stem extends one eighth of a block into the lower crown. Choose the size of each lower plant before stacking so the trunks stay joined.

Minecraft and Axiom use the same outline to select the hedge and topiary on a low layer. A closer wall or the ground still takes precedence.

| Shape | Buxus | Yew |
|---|---|---|
| Ball | `botanikos:topiary_ball_buxus` | `botanikos:topiary_ball_yew` |
| Beehive | `botanikos:topiary_beehive_buxus` | `botanikos:topiary_beehive_yew` |
| Cone | `botanikos:topiary_cone_buxus` | `botanikos:topiary_cone_yew` |

Existing medium and large balls move to the matching size state when their chunks load.

### Lawn

**Lawn** and **Lawn Layer** use the biome’s grass colour and have short, raised blades that lean in the direction you place them at three different angles. The surface and the scattered blade layout repeat together across six by six blocks, at 64×64 pixels per block.

Place adjacent rows in opposite directions to make alternating mowing strips. The block uses the same biome tint in every direction, so the visual contrast depends on the blade geometry and lighting. **Lawn Layer** starts at one eighth of a block. Place more layers on top to increase the height up to a full block while keeping the original direction. Layers can also be waterlogged.

The upper lawn slopes down by one eighth over the outer five sixteenths of a block (about 22°). When two lawns differ by at least two eighths, the lower lawn slopes up to meet it. A two-layer step becomes one continuous slope. Larger drops keep a short vertical face between the two bevels.

The blades follow both slopes and wrap around corners. This also works where a Lawn Layer sits on top of a full block. Ordinary full blocks such as stone and glass support the lawn without making it climb a wall. Walking, placing and stacking still use the original layer heights.

The turf, raised blades and grass rim sample the active grass block colour at their position. They follow the biome grass colormap, resource-pack overrides to the grass colour provider and the client’s biome blending setting. The soil keeps its own colour.

Use the [Axiom mowing brush](tools/axiom/README.md) to mow stripes or a checkerboard into existing grass. Turn on **Checkerboard** and set **Square size** for alternating squares. Both patterns keep each layer’s height and waterlogging. You can also convert other full blocks into Lawn and exclude ERYDON-tagged blocks. The edges update automatically when you paint or change the neighbouring terrain.

### AmbientSounds

If you use AmbientSounds, its basic sound engine recognises all Botanikos plants automatically. Both lawn blocks count as grassy ground. Ornamental grasses and both lavender colours count as tall grass. Hedges, topiary and wisteria count as leaves.

Grass and lavender can contribute to insect sounds. Forest ambience also needs nearby logs. What you hear depends on the surrounding planting, biome, time and weather. Existing gardens work without replanting.

## Install and play

Use Minecraft 1.20.1 with Java 17 or later, Fabric Loader 0.16.10 or later and Fabric API 0.92.11+1.20.1 or later for this Minecraft version. Put the Botanikos JAR in the profile’s `mods` folder. For multiplayer, install Botanikos on the server and each client.

Clients running Sodium 0.5.x also need Indium for lavender and ornamental grass variations, lawn slopes, directional fronds, hedge joins and connected wisteria. Axiom, Iris and Mod Menu are optional.

With Iris and a compatible Complementary shader, lavender, ornamental grasses, wisteria leaves and flowers, hedge leaves, topiary crowns and raised lawn blades use the shader's leaf lighting. Light can soften the edges while the cutout textures keep their original coverage.

See the [release notes](CHANGELOG.md). To [report a problem](https://github.com/erydon-mod/botanikos/issues), include your Minecraft, Fabric and Botanikos versions and the steps to reproduce it. For a rendering issue, include your renderer, shaders and a screenshot if possible.

## Build and check

To build from source, use Java 17 and run `gradlew.bat build` on Windows or `./gradlew build` on other platforms. The installable JAR is in `build/libs`.

The build checks wisteria connections and mesh reuse, topiary meshes and selection outlines, lawn height pairs, corners, stacked joins and the supported foliage lighting calls. Run `gradlew.bat verifyWisteria` for a breakdown of the geometry used in sample vine layouts. Run `gradlew.bat benchmarkLawn` separately to measure the CPU time and geometry used to build eight sample lawns. See the [lawn performance audit](docs/lawn-performance.md) for the comparison of 0.1.12 and 0.1.13.

Run `gradlew.bat verifyOrnamentalGrasses` to check all 72 grass layouts and 36 lavender layouts, texture coverage, selection by position and rendering with Indigo. Run `gradlew.bat verifyHedgeSlopes` to check diagonal and sloping hedge joins, texture alignment, selection and mesh reuse.

Run `gradlew.bat verifyAmbientSounds` to check every registered Botanikos block against its sound group, including older topiary blocks. This check runs without AmbientSounds installed.

Run `gradlew.bat check verifyTopiaryMigration` for the same checks as GitHub. The server tests use a disposable Fabric GameTest world. They cover planting and resizing lavender and grasses, hedges following changes to the ground, selection over low layers, and medium and large topiary surviving conversion and reloading across a chunk boundary. The report is in `build/test-results/topiary-migration/result.xml`.

If a sync service locks the build folder, set `-PbotanikosBuildDir=<local output directory>` to keep generated files outside the synced repository.

## Licence

Botanikos by Oliver uses [Oliver's Minecraft Mods Restricted License 1.0](LICENSE). See the [artwork sources](ASSET_PROVENANCE.md) and [third-party notices](THIRD_PARTY_NOTICES.md) for separate terms and attribution.
