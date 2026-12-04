# Botanikos 0.1.1

Botanikos adds **Lawn** and **Lawn Layer** to Fabric on Minecraft 1.20.1. Both blocks use the biome’s grass colour and have short, raised blades that lean in the direction you place them at three different angles. The surface and the scattered blade layout repeat together across six by six blocks, at 64×64 pixels per block.

Find both in Creative under **Natural Blocks**. Place adjacent rows in opposite directions to make alternating mowing strips. The block uses the same biome tint in every direction, so the visual contrast depends on the blade geometry and lighting. **Lawn Layer** starts at one eighth of a block. Place more layers on top to increase the height up to a full block while keeping the original direction. Layers can also be waterlogged. AmbientSounds can count both blocks as grass for its local ambience.

On an exposed lawn, an edge slopes down to terrain exactly one layer lower. The turf drops one eighth of a block over the outer five sixteenths (about 22°), and the blades follow the surface. This works alongside Lawn Layers and other bottom-up layers, including Conquest grass and gravel. A single Lawn Layer can also meet a full grass block in the next column down. Larger drops keep their vertical faces. The bevel is visual, so walking, placing and stacking still use the original layer heights.

Use the [Axiom mowing brush](tools/axiom/README.md) to mow existing layered grass in strips and keep each block’s height and waterlogging. The edges update automatically when you paint or change the neighbouring terrain.

Put the JAR in the profile’s `mods` folder with Fabric Loader 0.16.10 or later and Fabric API 0.92.11+1.20.1 or later for Minecraft 1.20.1. Clients running Sodium 0.5.x also need Indium for the slopes and directional fronds. For multiplayer, install Botanikos on the server and each client.

To build from source, use Java 17 and run `gradlew.bat build` on Windows or `./gradlew build` on other platforms. The installable JAR is in `build/libs`.
