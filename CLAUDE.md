# Windy Ways

Fabric mod, Minecraft Java 26.4.1, Java 25, Mojang names (the game is unobfuscated). Mod id `windyways`, base package `io.github.jtaops.windyways`.

- Design and rules: `docs/DESIGN.md`. Keep it current when a system lands.
- **Version** is a whole number in `gradle.properties` (`version=3`). Every change delivered to the owner bumps it by one. Never renumber or re-version work that is already delivered.
- **Delivery:** finished work goes straight onto `main`, with no pull requests. Use the scratch branch `work` for compile-and-test runs, then fast-forward `main` to it.
- Do not go back and change delivered work to fit a rule the owner set later; new rules apply from the next change on.
- Assets are generated: edit `tools/generate_assets.py` and re-run it, never the JSON or PNG files. Prefer the game's own textures; the owner dislikes flat or noisy hand-made textures.
- `src/main` is common code; `src/client` is client-only (split source sets – common code must not reference client classes).
- Server decides rules, client renders. Sync state with payloads; never trust the client.
- World simulation must be budgeted per chunk per tick. No full-chunk or world scans on the tick thread.
- Prefer Fabric API events; use Mixins only where no event exists, and keep them small.
- Versions live in `gradle.properties`; check https://fabricmc.net/develop before bumping.
- Build: `./gradlew build`. CI (`.github/workflows/build.yml`) builds every push.
- All art, sounds and textures must be original to this mod.

## Testing

- Game tests live in `src/gametest` (test mod `windyways-test`) and run on a headless server: `./gradlew runGameTest`. CI runs them on every push. Add a test with each mechanic; a mixin that fails to apply fails this run.
- The cloud workspace cannot reach the Fabric or Mojang servers, so nothing builds there. Push to a branch and read the CI result (`gh run watch`, `gh run view --log-failed`).
- Client game tests (`SettingsScreenTest`) run the real client headless in CI and save screenshots to the run's "Screenshots" artifact. The cloud workspace cannot download artifacts, so a person has to open them.
- CI runs cannot be cancelled from the cloud workspace; a new push to the branch cancels the old run.
- Nobody can see the live game from CI. Anything visual needs a person to run `./gradlew runClient`.

## 26.4 API notes (differs from older tutorials)

- No `Level.getDayTime()`. Use `Seasons.dayTime(level)`, which reads `level.getDefaultClockTime()` (world clocks).
- Command arguments must be the game's own types, converted with `.toBrigadier()`: `new IntegerArgument(MinMaxBounds.Bounds.between(a, b)).toBrigadier()`. Plain Brigadier `IntegerArgumentType` crashes at startup.
- Command permissions: `PermissionPredicates.require(id, PermissionLevel.GAMEMASTERS)` from Fabric's permission API.
- Per-world saved and synced state: Fabric data attachments on the level (`((AttachmentTarget) level)`).
- Client GUI lives on `client.gui`: `client.gui.setScreen(screen)`, `client.gui.screen()`, chat via `client.gui.hud.getChat().addClientSystemMessage(text)`.
- `BlockState.blocksMotion()` is gone: use `state.getCollisionShape(level, pos).isEmpty()` or `state.isCollisionShapeFullBlock(level, pos)`.
- Sounds come in sets: `SoundEvents.SNOW.breakSound().orElseThrow().value()` (also `GLASS`, `GRASS`, `STONE`, `ICE`; `placeSound()` too).
- No `ServerLevel.setWeatherParameters`: run the `/weather` command (`EventDirector.weather`).
- Redraw chunks on the client with `ClientLevel.setSectionRangeDirty(minSX, minSY, minSZ, maxSX, maxSY, maxSZ)`; `LevelRenderer.allChanged()` is gone.
- `BlockAndTintGetter` lives in `net.minecraft.client.renderer.block` (client only). Tints: `BlockTintSource` + Fabric `BlockColorRegistry`.
- Entity types are `EntityTypes.COW` etc.; spawn with `type.spawn(level, pos, EntitySpawnReason.NATURAL)`.
- To find out whether a vanilla method exists, call it in a scratch class and read the CI compile errors (javac prints the expected arguments when the name is right).
- Heightmaps (`MOTION_BLOCKING`, `MOTION_BLOCKING_NO_LEAVES`) do not count this mod's blocks or thin snow. Use `Layers.surfaceY` / `Layers.groundY`, or `WORLD_SURFACE` when any non-air block will do.
- The game-test world is void (no rain). Tests that need weather call `requireSeasonalBiome`, which runs `/fillbiome ... plains`. Arenas have barrier walls one block outside them, so keep wind sources at least 6 blocks in from the upwind edge.
- A model that names a texture that does not exist logs `Missing textures in model <id>` in the client game test. After changing assets, search the CI log for that line.
