# Unreleased

## Added

- The [Axiom mowing brush](tools/axiom/README.md) can now mow a checkerboard with the grass leaning in four directions. Choose the square size and starting corner, or switch off **Four directions** for a two-direction pattern. Load the updated script in Axiom to use it with your existing Botanikos installation.

# ERYDON Botanikos 1.0.15

## Added

- AmbientSounds now counts ornamental grasses and lavender as grass, and hedges, topiary and wisteria as leaves. Both lawn blocks still count as grassy ground. Forest sounds also need nearby logs.

# ERYDON Botanikos 1.0.14

## Changed

- Boxwood and yew hedges can now follow the foot of an angled wall. Shallow diagonals stay joined even when blocks occupy the two spaces between the ends. Solid walls can hide part of the foliage.

# ERYDON Botanikos 1.0.13

## Added

- Boxwood and yew hedges now join diagonally. Place matching pieces one block along and one across for a 45° run, or two along and one across for a shallower angle. In 1.0.13, both spaces between the ends must be clear for a shallow join.

# ERYDON Botanikos 1.0.12

## Added

- Plant White Lavender or Lilac Lavender at 1½ blocks tall. Right-click with the same colour to cycle through 2, 1 and 1½ blocks. Each size has six shapes chosen by planting position.

## Changed

- Pampas Grass now has tapered ivory plumes with small gaps between the strands. Pale highlights pick out individual strands and give the plumes more depth at all three sizes.

# ERYDON Botanikos 1.0.11

## Added

- Plant Pampas Grass, Dark Fountain Grass, Pink Miscanthus or Feather Reed Grass. Each starts at 2½ blocks tall. Right-click with the same grass to cycle through 3½, 1½ and 2½ blocks, with six different shapes per size chosen by planting position.

# ERYDON Botanikos 1.0.10

## Changed

- Boxwood and yew hedges have darker green foliage and rounded top edges. Yew has a wider curve with more sprays of needles curling over the sides. Stacked sections keep a continuous wall of foliage.

## Fixed

- With Smooth Lighting on, lanterns cast a gradual light across boxwood and yew hedges instead of lighting up one square at a time.

# ERYDON Botanikos 1.0.9

## Changed

- Look for **ERYDON Botanikos** in Mod Menu and on the Creative tab. The emblem now reads **ERYDON Botanikos Emblem**. All block and item IDs stay the same.

# Botanikos 1.0.8

## Fixed

- Buxus and yew topiary no longer show repeating vertical shadow stripes with supported Complementary shaders. The leaf pattern also follows the curve of the crown without mirroring at the side joins.

# Botanikos 1.0.7

## Changed

- Boxwood and yew hedges follow gentle slopes, including bends and steps across full blocks. Adjacent pieces join across height differences of up to two eighths of a block. Taller hedges follow the same slope when stacked.
- On hedges built before 1.0.7, replace any upper pieces that still sit level above a sloping base, working from the bottom up.

# Botanikos 1.0.6

## Changed

- Stacked rows of wisteria form one thicker canopy. Leaf sprays overlap across the join, and three lengths of flower cluster hang from different heights.
- Lilac Wisteria and White Wisteria now use `botanikos:wisteria_lilac` and `botanikos:wisteria_white`. Test worlds using the old `botanikos:wisteria` and `botanikos:white_wisteria` IDs will need those plants replaced.

# Botanikos 1.0.5

## Added

- White Wisteria joins the existing lilac variety in any direction. Mix the two colours across a pergola or stack horizontal runs to create overlapping tiers.

## Changed

- Darker leaves extend above and beyond the canopy. Four crossing planes give each flower cluster an eight-point profile from above.
- Wisteria stems hug solid walls and bend away where a wall ends. The bark has more variation in grain and colour.
- Stems reach down to meet layered ground and bottom slabs. Their roots can be selected there.

# Botanikos 1.0.4

## Added

- Build climbing wisteria with one block. Stack it for twisted stems and extend it sideways for a flowering canopy. Right-click with an empty hand to train individual pieces.

## Changed

- Medium and large Buxus and yew balls, beehives and cones have a third layer of leaves near the surface. The twelve revised crowns together use 12% fewer baked quads. Small plants keep their original appearance.

# Botanikos 1.0.3

## Added

- Plant Buxus or yew beehives and cones. Both curve in at the base, and the cone has a rounded tip. Right-click with the matching item to cycle through three heights.

## Changed

- Boxwood hedges and topiary now have darker, more even greens. Fine shadows and clearer veins help individual leaves stand out.

# Botanikos 1.0.2

## Fixed

- Closed triangular gaps where a steep lawn meets a single Lawn Layer on top of another block. Existing lawns pick up the fix automatically.

# Botanikos 1.0.1

- Mod Menu now shows the full Botanikos name on the plaque. The Creative tab keeps its animated B and the help screen keeps its animated name plaque.

# Botanikos 1.0.0

## Added

- Plant boxwood or yew hedges. They join around corners and rise into taller runs when stacked.
- Place a matching topiary ball and right-click with the same item to choose one of three sizes. Sneak while placing another ball on top to stack the crowns.
- Lay lawns in opposite directions for mowing stripes. Stack up to eight lawn layers and use waterlogging where needed.
- Find all six garden items under the animated B on the Botanikos Creative tab or in Natural Blocks. Hover over an item for placement tips.
- Open Botanikos in Mod Menu for links to the garden guide and issue tracker beneath the animated name plaque.

## Changed

- Earlier test worlds keep their medium and large topiary. When the old parts load together, each complete plant converts to one planting block with its size preserved.

## Fixed

- Lawn edges meet across changes in layer height. Raised blades keep more consistent lighting at the joins.
- Compatible Complementary shaders apply leaf lighting to garden foliage in both the shared terrain pass and the separate cutout pass.

## Installation

Use Fabric on Minecraft 1.20.1, Java 17 or later, Fabric Loader 0.16.10 or later and Fabric API 0.92.11+1.20.1 or later for that game version. Install Botanikos on each client and the server. Add Indium on clients using Sodium 0.5.x. Axiom, Iris and Mod Menu are optional.
