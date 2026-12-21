# Windy Ways – design

## Principles

- **The server owns the rules, the client owns the looks.** Season, wind, snow depth and ice thickness are decided on the server and synced. Colours, particles and sounds are client-side.
- **Budgeted work.** Simulation runs on a few random columns per loaded chunk per tick (like vanilla random ticks), never on whole-world scans.
- **Thin loader layer.** Fabric-specific code (entrypoints, events, networking registration) stays in small classes so a NeoForge port is mechanical.
- **Own look.** The mod ships its own blocks, textures, particles and sounds; nothing is borrowed from other mods.

## Systems

| System | Code | What it does |
|---|---|---|
| Season clock | `season/` | Per-world calendar, saved and synced, `/season` command. |
| Climate | `climate/Climate` | One snapshot per tick: season, wind direction and strength, today's event, temperature shift. Worked out from the clock alone, so server and clients agree with no extra packets. |
| Shelter | `climate/Shelter` | Wind does not pass through full solid blocks. A block is sheltered if a wall stands within 5 blocks upwind. |
| World loop | `world/WorldSim` | Each tick visits 10 × effect speed random columns within 64 blocks of every player and hands each to the systems below. |
| Layers | `world/Layers` | Shared physics for snow and leaf piles: add, remove, depth, and wind drift. |
| Snow | `world/SnowSim` | Snowfall to 2 blocks, torch melting, roof collapse at 8 layers, shedding from stairs, avalanches. |
| Ice | `world/IceSim` | Shore-in freezing to thin ice, thickening to ice, thaw. |
| Melt | `world/MeltSim` | Sunlit snow first, puddles, ponds in hollows, river banks flooding, summer drying. |
| Leaves | `world/LeafSim` | Windward leaves swap to crumbling blocks, shed leaves that fly and pile, bare in winter, regrow in spring. |
| Wildfire | `world/Wildfire` | Lightning-started fire fronts that run downwind over fuel and stop at water. |
| Growth | `world/Growth` + `BlockStateBaseMixin` | Growth speed from temperature (biome, height, season), season boosts, burned-ground bonus. |
| Players | `world/PlayerWeather` | Blizzard exposure damage and hunger; goggle read-outs. |
| Events | `world/EventDirector` | Announces the day's event, sets the weather, throws dry lightning. |
| Animals | `entity/SeasonalSpawns` | Extra seasonal spawns near players, with a cap per season. |
| Looks | `client/ClientWeather`, `client/SeasonColors` | Leaf and grass tints by season, falling leaves, spindrift, goggle views. |

## The rules

**Wind.** Direction wanders slowly; strength gusts between roughly 0.1 and 1.2 on a normal day, times the wind strength setting. On the block grid the wind is one of eight directions.

**Temperature.** Biome temperature, minus 0.004 per block above y=80, plus a seasonal shift (about +0.3 at midsummer, −0.9 at midwinter). Below 0.15 is freezing. Biomes that are frozen or dry all year are left to vanilla.

**Events.** Each day has a 10% chance of one event. With seasons shorter than 12 days, a "day" for this roll is a twelfth of a season.

| Event | Season | Effect |
|---|---|---|
| Windstorm | any | Wind ×2.6. Tears up exposed grass and ferns, strips leaves, moves snow and leaf piles. |
| Blizzard | winter | Snow ×3, wind ×2.2, colder. Outside and away from light: 1 damage a second and extra hunger. |
| Downpour | spring | Rain, crops ×1.5, puddles spread. |
| Heatwave | summer | Hotter, crops ×0.5, puddles and ponds dry fast, fire spreads further. |
| Dry lightning | summer | Clear sky, a strike near each player every 10 seconds. |

**Snow.** Falls where it is freezing, raining and open to the sky. Block light of 11 or more melts it. Eight layers on a block from `#windyways:weak_roofs` with two blocks of air under it breaks the block. Snow landing on stairs slides off the low side. Snow at least 3 layers deep that stands 2 or more layers above a neighbouring column slides one layer down, and keeps sliding; a log beside it holds it.

**Drift (snow and leaf piles).** A layer the wind can reach is carried up to 6 blocks downwind. It climbs a one-block step, stops in front of anything taller, and drops as soon as it enters a wind shadow. Drifts stop growing at 3 blocks deep.

**Ice.** Open water touching land or ice freezes to thin ice. Thin ice becomes ice with time. Sprinting on thin ice breaks it. In the thaw ice goes back to thin ice, then water.

**Melt.** Above freezing, snow in full sky light by day melts every visit; elsewhere one visit in four. The last layer leaves a puddle, or a water block if it sits in a one-block hollow. In spring, water spills puddles onto banks level with it. In summer puddles dry, and so do ponds of 20 blocks or fewer that are one deep and not beside farmland.

**Leaves.** In fall and winter, deciduous leaves (`#windyways:deciduous_leaves`) whose windward face is open start crumbling once their height has turned: the mountaintop on day one, sea level from mid-fall. Stages 1 to 3 thin out, stage 4 is bare branches. Each stage sheds one layer of leaves, which flies downwind sinking one block in two, stops at the first solid block and falls onto a leaf pile. Sheltered leaves hold on until winter. A windstorm in any season crumbles any exposed leaves up to stage 2. In spring and summer the stages run backwards to vanilla leaves. Player-placed leaves are never touched. Crumbling leaves keep a `distance` like vanilla leaves and fall apart if the tree is cut.

**Growth.** For blocks in `#windyways:winter_dormant`: freezing 0, cool ×0.5, warm ×1, scorching ×0.75; then spring ×2, summer ×1.5, fall ×1.25, winter ×0; saplings on burned ground ×4.

**Wildfire.** Starts where lightning strikes in summer when it is not raining. Burns on `#windyways:wildfire_fuel`, spreads downwind (occasionally sideways), follows the ground up or down one block, never beside water, and leaves burned ground. At most 400 cells burn at once. Burned ground turns back to grass in spring.

**Animals.** Every 30 seconds (faster with effect speed), if fewer animals than the season's cap are within 48 blocks of a player, a small group spawns 24 to 48 blocks away. Spring groups include babies.

## Not built yet

- New animal species with their own models
- Custom particles and sounds (vanilla ones are used)
- Fall colour for cherry, pale oak and azalea leaves (their vanilla models take no tint)
- Snow, puddles and piles reacting when the block under them is removed
- A config file for the numbers above
- Compatibility checks with Sodium, Iris and other season mods
