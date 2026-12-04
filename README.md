# Botanikos 0.1.0

Botanikos adds **Lawn** and **Lawn Layer** to Fabric on Minecraft 1.20.1. They use the biome’s grass colour, short, raised blades that lean in the direction you place them. The surface and the scattered blade layout repeat together across six by six blocks, at 64×64 pixels per block.

Find both in Creative under **Natural Blocks**. Place one row facing forward, then turn around for the next row to make alternating stripes. **Lawn Layer** starts at one eighth of a block. Place more layers on top to increase the height up to a full block while keeping the original direction. Layers can also be waterlogged.

Put the JAR in the profile’s `mods` folder with Fabric Loader 0.16.10 or later and Fabric API 0.92.11+1.20.1 or later for Minecraft 1.20.1. For multiplayer, install it on the server and each client.

To build from source, use Java 17 and run `gradlew.bat build` on Windows or `./gradlew build` on other platforms. The installable JAR is in `build/libs`.
