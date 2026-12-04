# Botanikos 0.1.0

Botanikos adds **Lawn** and **Lawn Layer** to Fabric on Minecraft 1.20.1. Both blocks use the biome’s grass colour and have short, raised blades that lean in the direction you place them at three different angles. The surface and the scattered blade layout repeat together across six by six blocks, at 64×64 pixels per block.

Find both in Creative under **Natural Blocks**. Place adjacent rows in opposite directions to make alternating mowing strips. The block uses the same biome tint in every direction, so the visual contrast depends on the blade geometry and lighting. **Lawn Layer** starts at one eighth of a block. Place more layers on top to increase the height up to a full block while keeping the original direction. Layers can also be waterlogged. AmbientSounds can count both blocks as grass for its local ambience.

Use the [Axiom mowing brush](tools/axiom/README.md) to mow existing layered grass in strips and keep each block’s height and waterlogging.

Put the JAR in the profile’s `mods` folder with Fabric Loader 0.16.10 or later and Fabric API 0.92.11+1.20.1 or later for Minecraft 1.20.1. For multiplayer, install it on the server and each client.

To build from source, use Java 17 and run `gradlew.bat build` on Windows or `./gradlew build` on other platforms. The installable JAR is in `build/libs`.
