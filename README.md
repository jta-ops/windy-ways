# Windy Ways

A Fabric mod for Minecraft: Java Edition 26.4.1 that adds seasons which change the rules of the world, with wind tying them together.

- **Fall** – leaves turn from the mountaintop down, drop, and pile up behind walls.
- **Winter** – nothing grows, snow stacks in layers, roofs collapse, drifts build, lakes freeze, avalanches slide.
- **Spring** – snow melts in sunlight first, and every layer that fell becomes water.
- **Summer** – ponds dry, grass yellows, lightning starts wind-driven fires, burned ground regrows fastest.

The full feature list and build order are in [docs/DESIGN.md](docs/DESIGN.md).

## Building

Requires Java 25.

```
./gradlew build        # jar lands in build/libs/
./gradlew runClient    # launch the game with the mod
./gradlew runGameTest        # server-side game tests
./gradlew runClientGameTest  # opens the real client, tests the settings screen, saves screenshots
```

## Settings screen

Press `O` in the Overworld, or run `/windyways`, to change season length (from 1 real minute up to 96 days), wind strength and effect speed. Operators and the owner of a singleplayer world can change them.

## Commands

- `/season` – show the season, day and year
- `/season set <fall|winter|spring|summer>` – jump to the start of a season (operators)
- `/season length <days>` – set how many days a season lasts (operators)

## Layout

- `src/main` – game logic that runs on both server and client
- `src/client` – rendering, particles and other client-only code

## License

MIT
