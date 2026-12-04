# Axiom mowing brush

1. Open Axiom’s **Editor Mode**, select **Script Brush**, then paste [mow-lawn.lua](mow-lawn.lua) into the code editor in **Tool Options**.
2. Set the **Forward stripe width** and **Reverse stripe width** in blocks. Use the same value for equal-width stripes. **North-south stripes** runs the stripes along Z and measures their widths along X. Turn it off for east-west stripes.
3. Set **Stripe start coordinate** to the X coordinate of the first stripe edge for north-south stripes, or to the Z coordinate for east-west stripes. Ctrl-click the slider to type a coordinate beyond its range. **Start with a reverse stripe** swaps the direction at that edge. Forward means north or east, depending on the axis.
4. Paint over the layers. Set the brush size and shape to cover the slope and use Axiom’s normal tool mask when you want a smaller target area. Save the brush as a preset if you want to reuse the settings.

The brush defaults to existing Conquest Grass Block Layers and Botanikos Lawn Layers. It copies the exact layer count from 1 to 8 and preserves waterlogging. **Also mow full grass blocks** adds ordinary grass blocks, including Conquest’s version, and full Botanikos Lawn blocks. These remain full-height Lawn blocks.

The lawn automatically bevels exposed edges and corners, including where the terrain drops several layers just outside the brush stroke. A full block supports the lawn like eight layers. Changing a layer height or undoing a stroke updates the edges as well.

Turn on **Also mow other layered blocks** with a tool mask for the materials you want to convert, such as a mixed slope built from several Conquest layer blocks. This option includes targeted blocks with a `layers` value from 1 to 8 and makes the new lawn dry if the source has no waterlogging property. An eight-layer source stays an eight-layer Lawn Layer.

**Also mow other full blocks** starts off. Turn it on to convert dirt, stone, glass and other full cubes into full-height Lawn with the same stripe settings. Double slabs qualify. Single slabs, stairs and fences keep their shape and material.

On Botanikos **0.1.2**, the brush recognises vanilla 1.20.1 cubes, verified Conquest Reforged 1.7.0 blocks, standard tagged double slabs and ERYDON’s tagged full-block family. It skips unfamiliar shapes. From **0.1.3**, the brush can check the placed block’s collision shape directly, including blocks from other mods.

**Exclude ERYDON blocks** starts on and applies to every conversion option. It skips members of the `erydon:erydon_blocks` block tag. Turn it off to include eligible ERYDON blocks in a stroke.

Keep the same stripe settings across passes and the pattern will line up at every height. For example, with both widths at `3`, north-south stripes, a start coordinate of `0`, and a forward stripe first, X coordinates `0` to `2` face north, `3` to `5` face south, and `-3` to `-1` face south.
