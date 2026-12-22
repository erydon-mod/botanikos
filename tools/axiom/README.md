# Axiom mowing brush

In Axiom’s **Editor Mode**, select **Script Brush** and paste [mow-lawn.lua](mow-lawn.lua) into the code editor in **Tool Options**. Save the script as a preset to use it again.

## Choose a pattern

- **Checkerboard** – Turn on **Checkerboard** and set **Square size** in blocks. The default makes 3×3 squares. Set **Start X** and **Start Z** to the north-west corner of a square.
- **Stripes** – Leave **Checkerboard** off. Set **Forward stripe width** and **Reverse stripe width** in blocks. Set **Stripe start coordinate** to the X coordinate of the first stripe edge for north-south stripes, or the Z coordinate for east-west stripes.

**Four directions** starts on for checkerboards. Each arrow below shows the way the grass leans in one square, with north at the top. Turn **Four directions** off to compare the original two-direction pattern.

~~~text
Four directions    Two directions
  ↑  →  ↑  →         ↑  ↓  ↑  ↓
  ←  ↓  ←  ↓         ↓  ↑  ↓  ↑
  ↑  →  ↑  →         ↑  ↓  ↑  ↓
  ←  ↓  ←  ↓         ↓  ↑  ↓  ↑
~~~

Turn off **North-south mowing** to rotate the blades a quarter turn clockwise. **Start in reverse** turns them halfway around. Neither control moves the square grid. For stripes, **North-south mowing** sets the direction of the runs.

Ctrl-click a coordinate slider to type a value beyond its range. Keep the same settings between strokes and the pattern will line up across slopes and either side of zero.

## Paint the lawn

Set the brush size and shape to cover the slope and use Axiom’s tool mask to limit the area you paint.

The brush defaults to existing Conquest Grass Block Layers and Botanikos Lawn Layers. It copies the exact layer count from 1 to 8 and preserves waterlogging. **Also mow full grass blocks** adds ordinary grass blocks, including Conquest’s version, and full Botanikos Lawn blocks. These remain full-height Lawn blocks.

The lawn automatically bevels exposed edges and corners, including where the terrain drops several layers just outside the brush stroke. A full block supports the lawn like eight layers. Changing a layer height or undoing a stroke updates the edges as well.

Turn on **Also mow other layered blocks** with a tool mask for the materials you want to convert, such as a mixed slope built from several Conquest layer blocks. This option includes targeted blocks with a `layers` value from 1 to 8 and makes the new lawn dry if the source has no waterlogging property. An eight-layer source stays an eight-layer Lawn Layer.

**Also mow other full blocks** starts off. Turn it on to convert dirt, stone, glass and other full cubes into full-height Lawn with the chosen pattern. Double slabs qualify. Single slabs, stairs and fences keep their shape and material.

On Botanikos **0.1.2**, the brush recognises vanilla 1.20.1 cubes, verified Conquest Reforged 1.7.0 blocks, standard tagged double slabs and ERYDON’s tagged full-block family. It skips unfamiliar shapes. From **0.1.3**, the brush can check the placed block’s collision shape directly, including blocks from other mods.

**Exclude ERYDON blocks** starts on and applies to every conversion option. It skips members of the `erydon:erydon_blocks` block tag. Turn it off to include eligible ERYDON blocks in a stroke.
