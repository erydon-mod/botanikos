# Botanikos 0.1.6

Botanikos adds box edging, clipped topiary and directional lawns to Fabric on Minecraft 1.20.1. Look in **Natural Blocks** for the garden blocks.

### Box Edging

Place **Box Edging** (`botanikos:box_edging`) along a path or around a bed. A single row is half a block wide and half a block high. Adjacent pieces join across block boundaries. Two perpendicular neighbours form a rounded bend, and three or four form a junction. The foliage uses the same leaves as the Buxus balls.

Stack a second piece to make a two-block-high hedge. Both pieces fill their full height. Each further piece adds one block, up to the world's build height. Removing pieces updates the hedge immediately. A piece left on its own vertically returns to half height.

### Topiary

**Buxus** has small, rounded leaves in opposite pairs. **Yew** has darker sprays of flat needles. A short woody stem lifts each clipped crown just off the ground. Gaps in the outer foliage reveal darker leaves farther inside. The shrubs come in one-, two- and three-block sizes, with the same 64-pixel leaf scale throughout.

Each ball occupies one planting block. Its crown can overlap neighbouring hedges, walls and other crowns. You can walk through the whole plant and point at the visible crown or stem to select it. Intact topiary planted in 0.1.5 keeps its position and automatically releases the extra cells once the whole shrub is loaded.

The small balls use `botanikos:topiary_ball_buxus` and `botanikos:topiary_ball_yew`. Append `_medium` or `_large` for the two- and three-block forms.

### Lawn

**Lawn** and **Lawn Layer** use the biome’s grass colour and have short, raised blades that lean in the direction you place them at three different angles. The surface and the scattered blade layout repeat together across six by six blocks, at 64×64 pixels per block.

Place adjacent rows in opposite directions to make alternating mowing strips. The block uses the same biome tint in every direction, so the visual contrast depends on the blade geometry and lighting. **Lawn Layer** starts at one eighth of a block. Place more layers on top to increase the height up to a full block while keeping the original direction. Layers can also be waterlogged. AmbientSounds can count both blocks as grass for its local ambience.

Where the neighbouring terrain is lower or the edge opens onto air, the top eighth of the lawn slopes down over the outer five sixteenths of a block (about 22° along a straight edge). On larger drops the wall continues vertically beneath the bevel. The turf cuts diagonally across outside corners and dips at inside corners when only the diagonal neighbour is lower. The blades follow both shapes. Ordinary full blocks give the same support as eight layers, including when a lawn meets stone or glass. Walking, placing and stacking still use the original layer heights.

The turf, raised blades and grass rim sample the active grass block colour at their position. They follow the biome grass colormap, resource-pack overrides to the grass colour provider and the client’s biome blending setting. The soil keeps its own colour.

Use the [Axiom mowing brush](tools/axiom/README.md) to mow existing layered grass in strips and keep each layer’s height and waterlogging. You can also convert other full blocks into Lawn and exclude ERYDON-tagged blocks. The edges update automatically when you paint or change the neighbouring terrain.

Put the JAR in the profile’s `mods` folder with Fabric Loader 0.16.10 or later and Fabric API 0.92.11+1.20.1 or later for Minecraft 1.20.1. Clients running Sodium 0.5.x also need Indium for the slopes and directional fronds. For multiplayer, install Botanikos on the server and each client.

To build from source, use Java 17 and run `gradlew.bat build` on Windows or `./gradlew build` on other platforms. The installable JAR is in `build/libs`.
