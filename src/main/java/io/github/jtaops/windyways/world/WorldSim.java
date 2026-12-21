package io.github.jtaops.windyways.world;

import org.jspecify.annotations.Nullable;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.climate.SeasonalClimate;
import io.github.jtaops.windyways.climate.Shelter;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.entity.SeasonalSpawns;
import io.github.jtaops.windyways.season.Season;
import io.github.jtaops.windyways.season.Seasons;

/**
 * Runs the world simulation. Nothing here scans whole chunks. Each tick a fixed number of random columns is visited:
 *
 * <ul>
 *   <li><b>Near</b> a player (48 blocks) columns get the full treatment: wind, drifting, flying leaves, avalanches.</li>
 *   <li><b>Far</b> from a player (out to 160 blocks) columns are simply brought to the state the season calls for,
 *       which is cheap and means there is no visible edge where the weather stops.</li>
 *   <li><b>Newly loaded</b> chunks get the same catch-up, so land you walk into has already had its weather.</li>
 * </ul>
 */
public final class WorldSim {
	/** Columns visited per player per tick at effect speed 1. */
	public static final int NEAR_COLUMNS = 8;
	public static final int FAR_COLUMNS = 14;
	public static final int NEAR_RADIUS = 48;
	public static final int FAR_RADIUS = 160;
	/** Chunks caught up per tick after loading, and how many columns of each are visited. */
	private static final int CATCH_UP_CHUNKS = 2;
	private static final int CATCH_UP_COLUMNS = 20;
	private static final int MAX_QUEUED_CHUNKS = 1024;
	private static final long TICKS_PER_DAY = 24000L;

	private static final LongArrayFIFOQueue LOADED = new LongArrayFIFOQueue();
	private static @Nullable Climate cached;
	private static long cachedAt = Long.MIN_VALUE;
	private static float nearDebt;
	private static float farDebt;

	private WorldSim() {
	}

	public static void init() {
		ServerTickEvents.END_LEVEL_TICK.register(WorldSim::tick);

		ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (entity instanceof LightningBolt) {
				onLightning(level, entity.blockPosition());
			}
		});

		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
			if (Seasons.hasSeasons(level) && LOADED.size() < MAX_QUEUED_CHUNKS) {
				int chunkX = chunk.getPos().getMinBlockX() >> 4;
				int chunkZ = chunk.getPos().getMinBlockZ() >> 4;
				LOADED.enqueue(((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL));
			}
		});

		ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
			SeasonalClimate.clear();
			Wildfire.clear();
			IceSim.clear();
			EventDirector.reset();
			LOADED.clear();
			invalidate();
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

	public static boolean isDaytime(ServerLevel level) {
		return Math.floorMod(Seasons.dayTime(level), TICKS_PER_DAY) < 12500L;
	}

	private static void tick(ServerLevel level) {
		Climate climate = climate(level);

		if (climate == null) {
			return;
		}

		SeasonalClimate.set(climate.tempShift());

		RandomSource random = level.getRandom();
		long time = level.getGameTime();
		boolean daytime = isDaytime(level);

		EventDirector.tick(level, climate, random);

		nearDebt += NEAR_COLUMNS * climate.effectSpeed();
		farDebt += FAR_COLUMNS * climate.effectSpeed();
		int near = (int) nearDebt;
		int far = (int) farDebt;
		nearDebt -= near;
		farDebt -= far;

		for (ServerPlayer player : level.players()) {
			if (player.isSpectator()) {
				continue;
			}

			BlockPos centre = player.blockPosition();

			for (int i = 0; i < near; i++) {
				int x = centre.getX() + random.nextInt(NEAR_RADIUS * 2 + 1) - NEAR_RADIUS;
				int z = centre.getZ() + random.nextInt(NEAR_RADIUS * 2 + 1) - NEAR_RADIUS;

				if (level.isLoaded(new BlockPos(x, centre.getY(), z))) {
					column(level, x, z, climate, random, daytime);
				}
			}

			for (int i = 0; i < far; i++) {
				int x = centre.getX() + random.nextInt(FAR_RADIUS * 2 + 1) - FAR_RADIUS;
				int z = centre.getZ() + random.nextInt(FAR_RADIUS * 2 + 1) - FAR_RADIUS;

				if (Math.abs(x - centre.getX()) > NEAR_RADIUS || Math.abs(z - centre.getZ()) > NEAR_RADIUS) {
					if (level.isLoaded(new BlockPos(x, centre.getY(), z))) {
						farColumn(level, x, z, climate, random, daytime);
					}
				}
			}
		}

		for (int i = 0; i < CATCH_UP_CHUNKS && !LOADED.isEmpty(); i++) {
			long packed = LOADED.dequeueLong();
			int chunkX = (int) (packed >> 32);
			int chunkZ = (int) packed;

			if (level.hasChunk(chunkX, chunkZ)) {
				for (int j = 0; j < CATCH_UP_COLUMNS; j++) {
					farColumn(level, (chunkX << 4) + random.nextInt(16), (chunkZ << 4) + random.nextInt(16), climate, random, daytime);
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

	/** Everything the weather does to one column close to a player. */
	public static void column(ServerLevel level, int x, int z, Climate climate, RandomSource random, boolean daytime) {
		SnowSim.tick(level, x, z, climate, random);
		IceSim.tick(level, x, z, climate, random, daytime);
		MeltSim.tick(level, x, z, climate, random, daytime);
		LeafSim.tick(level, x, z, climate, random);

		if (climate.windStrength() > 0.7f && random.nextFloat() < Math.min(1.0f, climate.windStrength() * 0.4f)) {
			LeafSim.driftLitter(level, x, z, climate, random);
		}

		if (climate.event() == WeatherEvent.WINDSTORM) {
			flattenGrass(level, x, z, climate, random);
		}
	}

	/**
	 * Brings a distant column to roughly where the season should have it by now. One visit is enough, so newly loaded
	 * land and the far distance look right without the wind, drift and flight physics being run on them.
	 */
	public static void farColumn(ServerLevel level, int x, int z, Climate climate, RandomSource random, boolean daytime) {
		BlockPos surface = new BlockPos(x, Layers.surfaceY(level, Layers.SNOW, x, z), z);
		int snow = Layers.depth(level, Layers.SNOW, x, z);

		if (climate.isFrozen(level, surface)) {
			if (level.canSeeSky(surface) && level.getBrightness(LightLayer.BLOCK, surface) < SnowSim.HEAT_LIGHT) {
				int wanted = expectedSnow(climate, x, z);

				for (int i = snow; i < wanted; i++) {
					if (!Layers.add(level, Layers.SNOW, x, z)) {
						break;
					}
				}
			}
		} else if (climate.isThawed(level, surface) && snow > 0) {
			for (int i = 0; i < Math.min(snow, 8); i++) {
				Layers.remove(level, Layers.SNOW, x, z);
			}
		}

		BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
		BlockState state = level.getBlockState(top);

		if (climate.isFrozen(level, top)) {
			if (IceSim.isOpenWater(level, top, state) && (climate.extreme() == Extreme.HARSH_WINTER || IceSim.nearShore(level, top))) {
				level.setBlockAndUpdate(top, Blocks.ICE.defaultBlockState());
			}
		} else if (climate.isThawed(level, top) && state.is(Blocks.ICE) && Climate.isSeasonal(level, top)) {
			level.setBlockAndUpdate(top, Blocks.WATER.defaultBlockState());
		}

		LeafSim.farTick(level, x, z, climate, random);

		if (climate.season() == Season.SPRING || climate.season() == Season.SUMMER) {
			Layers.remove(level, Layers.LEAVES, x, z);
		}
	}

	/** Roughly how much snow should be lying on open ground by now: a little in late fall, building through winter. */
	public static int expectedSnow(Climate climate, int x, int z) {
		int variation = Math.floorMod(x * 31 + z * 17, 3);

		return switch (climate.season()) {
			case WINTER -> 2 + Math.round(climate.progress() * (climate.extreme() == Extreme.HARSH_WINTER ? 10 : 5)) + variation;
			case FALL, SPRING -> 1 + variation / 2;
			case SUMMER -> 0;
		};
	}

	/** A windstorm tears up the short grass and ferns it can reach. Grass behind a wall is spared. */
	public static boolean flattenGrass(ServerLevel level, int x, int z, Climate climate, RandomSource random) {
		BlockPos pos = new BlockPos(x, Layers.groundY(level, x, z), z);
		BlockState state = level.getBlockState(pos);

		if ((state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.LARGE_FERN))
				&& !Shelter.isSheltered(level, pos, climate) && random.nextFloat() < 0.5f) {
			return level.destroyBlock(pos, false);
		}

		return false;
	}

	/** Lightning starts a fire in whatever it hits, unless the rain puts it straight out. */
	private static void onLightning(ServerLevel level, BlockPos strike) {
		if (climate(level) == null || level.isRaining()) {
			return;
		}

		// The bolt is placed at the first open block above what it hit, which is where the fire starts.
		Wildfire.strike(level, new BlockPos(strike.getX(), level.getHeight(Heightmap.Types.WORLD_SURFACE, strike.getX(), strike.getZ()), strike.getZ()));
	}
}
