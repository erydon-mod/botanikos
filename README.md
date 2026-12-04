# Botanikos 0.1.0

Botanikos adds **Mowed Lawn**, a decorative grass block for Fabric on Minecraft 1.20.1. It has short, raised blades arranged in rows and a seamless six-by-six surface pattern with 64×64 pixels per block.

Find **Mowed Lawn** in Creative under **Natural Blocks**, or use `/give @s botanikos:mowed_lawn`. Place a row while facing one direction, then turn around and place the next row to make alternating stripes. The lawn picks up the local biome’s grass colour.

Put the JAR in the profile’s `mods` folder with Fabric Loader 0.16.10 or later and Fabric API 0.92.11+1.20.1 or later for Minecraft 1.20.1. For multiplayer, install it on the server and each client.

To build from source, use Java 17 and run `gradlew.bat build` on Windows or `./gradlew build` on other platforms. The installable JAR is in `build/libs`.
