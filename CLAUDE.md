# Windy Ways

Fabric mod, Minecraft Java 26.4.1, Java 25, Mojang names (the game is unobfuscated). Mod id `windyways`, base package `io.github.jtaops.windyways`.

- Design and build order: `docs/DESIGN.md`. Keep it current when a system lands.
- `src/main` is common code; `src/client` is client-only (split source sets – common code must not reference client classes).
- Server decides rules, client renders. Sync state with payloads; never trust the client.
- World simulation must be budgeted per chunk per tick. No full-chunk or world scans on the tick thread.
- Prefer Fabric API events; use Mixins only where no event exists, and keep them small.
- Versions live in `gradle.properties`; check https://fabricmc.net/develop before bumping.
- Build: `./gradlew build`. CI (`.github/workflows/build.yml`) builds every push.
- All art, sounds and textures must be original to this mod.
