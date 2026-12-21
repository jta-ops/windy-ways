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
| Settings | `settings/` | Wind strength, effect speed, event chance and switches; saved, synced, edited on the settings screen. |
| Climate | `climate/Climate` | One snapshot per tick: season, wind, today's event, extreme year, temperature shift. Derived from the clock and settings alone. |
| Shelter | `climate/Shelter` | Wind does not pass through full solid blocks. |
| World loop | `world/WorldSim` | Near columns, far columns and newly loaded chunks. |
| Layers | `world/Layers` | Shared physics for snow and leaf piles. |
| Snow, ice, melt | `world/SnowSim`, `IceSim`, `MeltSim` | Winter, the thaw, the bloom and the dry season. |
| Leaves | `world/LeafSim` | Crumbling, litter, regrowth. |
| Wildfire | `world/Wildfire` + `BaseFireBlockMixin` | Fire fronts and charring. |
| Growth | `world/Growth` + `BlockStateBaseMixin` | Growth speed. |
| Players, events, animals | `world/PlayerWeather`, `EventDirector`, `entity/SeasonalSpawns` | Blizzard exposure, goggle read-outs, announcements, lightning, spawns. |
| Looks | `client/` | Tints, leaf and gust particles, goggle views, settings screen. |

## The rules

**Wind.** Direction wanders slowly; strength gusts between roughly 0.1 and 1.2 on a normal day, times the wind strength setting. On the block grid the wind is one of eight directions. A weather vane points where it blows.

**Temperature.** Biome temperature, minus 0.004 per block above y=80, plus a seasonal shift (about +0.3 at midsummer, −0.9 at midwinter). Below 0.15 is freezing. Biomes that are frozen or dry all year are left to vanilla.

**Where it runs.** Within 48 blocks of a player every rule below runs in full. From there out to 160 blocks, and in every newly loaded chunk, columns are simply set to what the season calls for (snow depth, ice, bare or leafy trees), so there is no visible edge.

**Events.** Each day has a chance of one event (10% by default; the settings screen changes the chance and switches individual events off). Events are rolled at most once a minute however short the seasons are. `/season event <name>` starts one, `/season event clear` ends it.

| Event | Season | Effect |
|---|---|---|
| Windstorm | any | Wind ×2.6. Tears up exposed grass and ferns, strips leaves, moves snow and litter. |
| Blizzard | winter | Snow ×3, wind ×2.2, colder. Outside and away from light: damage every second and extra hunger. |
| Downpour | spring | Rain, crops ×1.5, rivers lap their banks, trickles run across open ground. |
| Heatwave | summer | Hotter, crops ×0.5, water dries fast, fire spreads further. |
| Dry lightning | summer | Clear sky; every 5 seconds a bolt hits the tallest of 12 random spots near each player. |

**Extreme years.** One year in four is extreme, in either its winter or its summer, announced on the season's first day. A harsh winter is colder, snows twice as hard up to 3 blocks deep, freezes lakes solid right across and triples the event chance. A scorching summer stops all crop growth, kills grass and flowers, dries ponds of up to 60 blocks, thins the trees, doubles fire spread and triples the event chance.

**Snow.** Falls where it is freezing, raining and open to the sky, burying grass and flowers. Block light of 11 or more melts it. Eight layers on a block from `#windyways:weak_roofs` with two blocks of air under it breaks the block. Snow landing on stairs slides off the low side. Snow at least 3 layers deep that stands 2 or more layers above a neighbouring column slides one layer down, and keeps sliding; a log beside it holds it.

**Drift.** A layer of snow or litter the wind can reach is carried up to 6 blocks downwind. It climbs a one-block step, stops in front of anything taller, and drops as soon as it enters a wind shadow.

**Ice.** Open water touching land or ice freezes to brittle ice, which breaks under a sprint or a fall. Within 2 blocks of land brittle ice thickens to ice; further out it stays brittle. The thaw turns brittle ice to water at once and ice to water within a visit or two. In summer, up to 5 blocks of exposed ice or packed ice per two-chunk region melt into water sources.

**Melt.** Above freezing, snow in full sky light by day melts two layers a visit; elsewhere one layer one visit in four. The last layer fills a one-block hollow with water, or 35% of the time leaves a trickle.

**Trickles.** A trickle is a thin skin of water (a hidden block drawn with the game's water, so it cannot wash anything away). Every 1 to 2.5 seconds it runs to lower ground or creeps sideways, at most four times, so it is always gone within 10 seconds. It vanishes on touching real water.

**Bloom and drought.** In spring, sunlit grass grows scattered flowers and fresh short grass, and burned ground turns back to grass. In summer, water in direct sun dries if its pond is 20 blocks or fewer, one deep and not beside farmland.

**Leaves.** In fall and winter, deciduous leaves (`#windyways:deciduous_leaves`) whose windward face is open start crumbling once their height has turned: the mountaintop on day one, sea level from mid-fall. Stages 1 to 3 thin out, stage 4 is bare branches. Sheltered leaves hold on until winter. A windstorm or scorching summer crumbles exposed leaves of any tree up to stage 2. Out of season a tree recovers two stages a visit. Player-placed leaves are never touched. Crumbling leaves keep a `distance` like vanilla leaves and fall apart if the tree is cut.

**Litter.** 40% of the time a crumbling stage drops one layer of litter: it flies downwind (at most 10 blocks) sinking one block in two, stops at the first solid block and lands as a leaf pile. A pile is never more than one block deep; extra litter spills onto a neighbouring column half the time and otherwise breaks up. Litter blown more than 10 blocks from any tree breaks up. Litter rots away in spring and summer.

**Growth.** For blocks in `#windyways:winter_dormant`: freezing 0, cool ×0.5, warm ×1, scorching ×0.75; then spring ×2, summer ×1.5, fall ×1.25, winter ×0; saplings on burned ground ×4.

**Wildfire.** Any fire block that appears touching `#windyways:wildfire_fuel` joins the wildfire, however it was lit; lightning lights whatever it strikes unless it is raining. Fire spreads downwind (occasionally sideways), follows the ground, climbs trunks and walls, never stands beside water, and burns out after about 3 seconds. What it touched is left charred: logs and planks become their charred forms, grass and dirt become burned ground, leaves and litter are gone. Spread is strongest in summer and weakest in winter. At most 400 cells burn at once.

**Animals.** Every 30 seconds (faster with effect speed), if fewer animals than the season's cap are within 48 blocks of a player, a small group spawns 24 to 48 blocks away. Spring groups include babies. Cows, pigs, chickens and wolves come as the breed for the weather: cold in winter, warm in summer.

## Blocks and items

| Thing | Use |
|---|---|
| Wind goggles | Show streaks of wind and say whether you are sheltered. |
| Temperature goggles | Show ground temperature as coloured motes and whether crops will grow. |
| Weather vane | Points where the wind blows. |
| Ash | Fertiliser, used like bone meal. Dropped by burned ground and charred logs. |
| Leaf pile | Stacks to 8 layers; a deep pile breaks a fall. |
| Brittle ice | Breaks under a sprint or a fall. |
| Burned ground | Saplings on it grow four times as fast. Drops dirt and sometimes ash. |
| Charred logs (9 woods) | Building block; drop charcoal. |
| Charred planks (9 woods) | Building block. |

Crumbling leaves (11 kinds) and trickles have no items.

## Art

Blocks borrow the game's own textures wherever they can: leaf piles are stacked sheets of vanilla leaf litter, charred blocks are vanilla logs, planks and dirt under a dark tint, brittle ice is vanilla frosted ice, trickles are vanilla water. Drawn for this mod (by `tools/generate_assets.py`): thinning leaves, bare branches, ember overlay, both goggles, ash, and the leaf and gust particles.

## Not built yet

- New animal species with their own models
- Custom sounds
- Snow, trickles and piles reacting when the block under them is removed
- A config file for the numbers above
- Compatibility checks with Sodium, Iris and other season mods
