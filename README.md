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
```

## Layout

- `src/main` – game logic that runs on both server and client
- `src/client` – rendering, particles and other client-only code

## License

MIT
