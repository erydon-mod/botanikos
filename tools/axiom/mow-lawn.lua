-- Alternate the lay of existing Botanikos and Conquest turf.
local forwardWidth = $int(Forward stripe width,3,1,64)$
local reverseWidth = $int(Reverse stripe width,3,1,64)$
local northSouth = $boolean(North-south stripes,true)$
local stripeStart = $int(Stripe start coordinate,0,-64,64)$
local reverseFirst = $boolean(Start with a reverse stripe,false)$
local alsoMowFull = $boolean(Also mow full grass blocks,false)$
local alsoMowOtherLayers = $boolean(Also mow other layered blocks,false)$
local mowFullCubes = $boolean(Also mow other full blocks,false)$
local excludeErydon = $boolean(Exclude ERYDON blocks,true)$

local botanikos = blocks.botanikos
if not botanikos then return end

local currentBlock = getBlock(x, y, z)
if currentBlock == nil then return end
local lawnLayer = botanikos.mowed_lawn_layer
local conquestLayer = blocks.conquest and blocks.conquest.grass_block_layer
local isGrassLayer = currentBlock == lawnLayer or currentBlock == conquestLayer
local isFullGrass = alsoMowFull and (currentBlock == blocks.grass_block or currentBlock == botanikos.mowed_lawn)
if not (isGrassLayer or isFullGrass or alsoMowOtherLayers or mowFullCubes) then return end

local currentState = getBlockState(x, y, z)
if excludeErydon and blocks.erydon and isBlockTagged(currentState, "erydon:erydon_blocks") then return end

-- Even at eight layers, a layer keeps its identity and waterlogging.
local layers = getBlockProperty(currentState, "layers")
if layers ~= nil then
    if not (isGrassLayer or alsoMowOtherLayers) then return end
    layers = tonumber(layers)
    if not lawnLayer or not layers or layers < 1 or layers > 8 or layers % 1 ~= 0 then return end
elseif not isFullGrass then
    if not mowFullCubes then return end
    if not botanikosIsFullCube then
        error("Also mow other full blocks requires Botanikos 0.1.3 or later.")
    end
    if not botanikosIsFullCube(x, y, z) then return end
end

-- Count across the rows using world coordinates, including west/north of zero.
local across = northSouth and x or z
forwardWidth = math.max(1, forwardWidth)
reverseWidth = math.max(1, reverseWidth)
local cyclePosition = (across - stripeStart) % (forwardWidth + reverseWidth)
local inFirstStripe = cyclePosition < (reverseFirst and reverseWidth or forwardWidth)
local isForward = inFirstStripe ~= reverseFirst
local facing
if northSouth then
    facing = isForward and "north" or "south"
else
    facing = isForward and "east" or "west"
end

local targetState
if layers then
    local waterlogged = getBlockProperty(currentState, "waterlogged") == "true"
    targetState = withBlockProperty(lawnLayer,
        "facing=" .. facing .. ",layers=" .. layers .. ",waterlogged=" .. tostring(waterlogged))
else
    local lawn = botanikos.mowed_lawn
    if not lawn then return end
    targetState = withBlockProperty(lawn, "facing=" .. facing)
end

-- Returning a state changes only the current brush target and honours tool masks.
if targetState ~= currentState then return targetState end
