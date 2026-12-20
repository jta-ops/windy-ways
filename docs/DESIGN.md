# Windy Ways – design

## Principles

- **The server owns the rules, the client owns the looks.** Season, wind, snow depth and ice thickness are decided on the server and synced. Colours, particles and sounds are client-side.
- **Budgeted work.** Simulation runs on a few random columns per loaded chunk per tick (like vanilla random ticks), never on whole-world scans.
- **Thin loader layer.** Fabric-specific code (entrypoints, events, networking registration) stays in small classes so a NeoForge port is mechanical.
- **Own look.** The mod ships its own blocks, textures, particles and sounds; nothing is borrowed from other mods.

## Systems

| System | What it does |
|---|---|
| Season clock | Per-world day counter → season + progress (0–1). Saved with the world, synced to clients, `/season` command. |
| Wind | Global direction + strength that drifts over time; gusts and blizzards. Drives leaves, snow drift, fire spread, particles. |
| Temperature | Biome temperature − altitude − season. Decides leaf turn order, snow vs rain, freeze and melt. |
| Snow | Layers 1–8 then full blocks; roof load, steep-roof shedding, wind stripping and drifting, torch melting, avalanches. |
| Ice | Freezes shore-inward; thin ice cracks under sprinting; thick ice is fast for boats. |
| Leaves | Colour by temperature; leaf litter piles that cushion falls. |
| Melt and flood | Tracked snowfall becomes water in spring; sunlit snow melts first. |
| Drought and fire | Ponds dry, grass yellows, lightning fires run downwind to water, burned ground boosts saplings. |

## Build order

1. ✅ Season clock, saved state, sync, `/season` command, settings screen
2. Winter basics: ✅ nothing grows · layered snow accumulation · torch melting
3. Wind + drifting snow + blizzards
4. Roof load and shedding, avalanches
5. Ice: shore-in freezing, thin/thick ice
6. Spring melt and flooding
7. Fall leaves: colour roll-down, falling leaves, piles
8. Summer: drought, yellow grass, wildfire, regrowth
9. Visual pass: custom particles, sky/fog tinting, sounds, textures
10. Config and compatibility (Sodium/Iris, other season mods)

## How it works so far

- **Calendar.** `SeasonClock` is an offset plus a season length. Season time is the overworld's day clock plus the offset, so clients work out the season themselves and the clock is only synced when it changes. Sleeping moves the calendar; `/time set` does not (the jump is absorbed into the offset). Default: 12 days per season, new worlds start on the first day of fall.
- **Nothing grows.** Blocks in the `windyways:winter_dormant` block tag skip random ticks in winter. Data packs can edit the tag. Bone meal is not blocked yet.

- **Settings.** `WindySettings` (wind strength, effect speed) is saved on the overworld and synced like the clock. The settings screen (`O` key or `/windyways`) edits a copy and sends `UpdateSettingsPayload` on Done; the server accepts it from operators and from the owner of a singleplayer world. Season length can go down to one real minute so a whole year can be watched quickly.
- **Rule for every new mechanic:** multiply its per-tick rate by `Settings.get(level).effectSpeed()`, and anything wind-driven by `windStrength()`. Nothing reads these two yet, because snow, wind, leaves and fire are not built.

## Open questions

- Should crops grow in winter indoors near heat (a greenhouse rule)?
- Should bone meal work in winter?
