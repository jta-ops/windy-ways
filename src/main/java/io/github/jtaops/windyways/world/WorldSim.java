package io.github.jtaops.windyways.world;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.SeasonalClimate;
import io.github.jtaops.windyways.climate.Shelter;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.entity.SeasonalSpawns;
import io.github.jtaops.windyways.season.Seasons;

/**
 * Runs the world simulation. Nothing here scans chunks: each tick a small, fixed number of random columns around
 * every player is visited, and each system does a little work on the column it is handed. The effect speed setting
 * scales how many columns are visited.
 */
public final class WorldSim {
	/** Columns visited per player per tick at effect speed 1. */
	public static final int COLUMNS_PER_TICK = 10;
	/** How far from a player the weather is simulated. */
	public static final int RADIUS = 64;
	private static final long TICKS_PER_DAY = 24000L;

	private static @Nullable Climate cached;
	private static long cachedAt = Long.MIN_VALUE;
	private static float columnDebt;

	private WorldSim() {
	}

	public static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(WorldSim::tick);

		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof LightningBolt) {
				onLightning(level, entity.blockPosition());
			}
		});

		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			SeasonalClimate.clear();
			Wildfire.clear();
			EventDirector.reset();
			cached = null;
			cachedAt = Long.MIN_VALUE;
		});
	}

	/** This tick's climate for a level, worked out once and shared by everything that asks. */
	public static @Nullable Climate climate(Level level) {
		if (!Seasons.hasSeasons(level)) {
			return null;
		}

		long now = level.getGameTime();

		if (cached == null || cachedAt != now) {
			cached = Climate.of(level);
			cachedAt = now;
		}

		return cached;
	}

	/** Forget the cached climate. Called whenever the clock or the settings change. */
	public static void invalidate() {
		cached = null;
		cachedAt = Long.MIN_VALUE;
	}

	private static void tick(ServerLevel level) {
		Climate climate = climate(level);

		if (climate == null) {
			return;
		}

		SeasonalClimate.set(climate.tempShift());

		RandomSource random = level.getRandom();
		long time = level.getGameTime();
		boolean daytime = Math.floorMod(Seasons.dayTime(level), TICKS_PER_DAY) < 12500L;

		EventDirector.tick(level, climate, random);

		columnDebt += COLUMNS_PER_TICK * climate.effectSpeed();
		int columns = (int) columnDebt;
		columnDebt -= columns;

		for (ServerPlayer player : level.players()) {
			if (player.isSpectator()) {
				continue;
			}

			BlockPos centre = player.blockPosition();

			for (int i = 0; i < columns; i++) {
				int x = centre.getX() + random.nextInt(RADIUS * 2 + 1) - RADIUS;
				int z = centre.getZ() + random.nextInt(RADIUS * 2 + 1) - RADIUS;

				if (level.isLoaded(new BlockPos(x, centre.getY(), z))) {
					column(level, x, z, climate, random, daytime);
				}
			}
		}

		if (time % 10L == 0L) {
			Wildfire.step(level, climate, random);
		}

		if (time % 20L == 0L) {
			for (ServerPlayer player : level.players()) {
				PlayerWeather.tick(level, player, climate);
			}
		}

		long spawnInterval = Math.max(40L, (long) (600.0f / climate.effectSpeed()));

		if (time % spawnInterval == 0L) {
			for (ServerPlayer player : level.players()) {
				SeasonalSpawns.tick(level, player, climate, random);
			}
		}
	}

	/** Everything the weather does to one column of the world. */
	public static void column(ServerLevel level, int x, int z, Climate climate, RandomSource random, boolean daytime) {
		SnowSim.tick(level, x, z, climate, random);
		IceSim.tick(level, x, z, climate, random);
		MeltSim.tick(level, x, z, climate, random, daytime);
		LeafSim.tick(level, x, z, climate, random);

		if (climate.windStrength() > 0.7f && random.nextFloat() < Math.min(1.0f, climate.windStrength() * 0.4f)) {
			Layers.drift(level, Layers.LEAVES, x, z, climate);
		}

		if (climate.event() == WeatherEvent.WINDSTORM) {
			flattenGrass(level, x, z, climate, random);
		}
	}

	/** A windstorm tears up the short grass and ferns it can reach. Grass behind a wall is spared. */
	public static boolean flattenGrass(ServerLevel level, int x, int z, Climate climate, RandomSource random) {
		BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
		BlockState state = level.getBlockState(pos);

		if ((state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.LARGE_FERN))
				&& !Shelter.isSheltered(level, pos, climate) && random.nextFloat() < 0.5f) {
			return level.destroyBlock(pos, false);
		}

		return false;
	}

	/** Lightning starts a fire. In the dry season, on dry ground, that fire is a wildfire. */
	private static void onLightning(ServerLevel level, BlockPos strike) {
		Climate climate = climate(level);

		if (climate == null || !Wildfire.canStart(climate) || level.isRaining()) {
			return;
		}

		BlockPos ground = new BlockPos(strike.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, strike.getX(), strike.getZ()), strike.getZ());
		Wildfire.ignite(level, ground);
	}
}
