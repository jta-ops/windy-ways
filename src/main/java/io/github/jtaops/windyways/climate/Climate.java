package io.github.jtaops.windyways.climate;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;

import io.github.jtaops.windyways.season.Season;
import io.github.jtaops.windyways.season.SeasonClock;
import io.github.jtaops.windyways.season.Seasons;
import io.github.jtaops.windyways.settings.Settings;
import io.github.jtaops.windyways.settings.WindySettings;

/**
 * A snapshot of the weather the mod cares about: season, wind, the day's event and how far the season has shifted
 * temperatures. Everything is worked out from the season clock, so the server and every client agree without any
 * extra syncing. Simulation code takes a {@code Climate} as a parameter so it can be tested with made-up weather.
 *
 * @param season       current season
 * @param progress     0..1 through the season
 * @param event        today's special weather, usually {@link WeatherEvent#NONE}
 * @param windX        wind direction, unit vector X
 * @param windZ        wind direction, unit vector Z
 * @param windStrength 0 is calm, 1 is a normal breezy day, 2 and above is a storm
 * @param tempShift    added to a biome's temperature for the time of year
 * @param effectSpeed  the player's effect speed setting
 */
public record Climate(Season season, float progress, WeatherEvent event, float windX, float windZ, float windStrength, float tempShift, float effectSpeed) {
	/** Vanilla's line between rain and snow. */
	public static final float FREEZING = 0.15f;
	/** Temperature lost per block climbed above the tree line start. */
	public static final float LAPSE_PER_BLOCK = 0.004f;
	public static final int LAPSE_START_Y = 80;
	public static final float EVENT_CHANCE = 0.10f;

	/** The climate right now in this level, or {@code null} where there are no seasons. */
	public static @Nullable Climate of(Level level) {
		SeasonClock clock = Seasons.clock(level);

		if (clock == null) {
			return null;
		}

		return at(clock, Seasons.dayTime(level), Settings.get(level));
	}

	public static Climate at(SeasonClock clock, long dayTime, WindySettings settings) {
		Season season = clock.season(dayTime);
		float progress = clock.progress(dayTime);
		long seasonTime = dayTime + clock.offsetTicks();
		WeatherEvent event = eventAt(clock, dayTime);

		// Direction wanders slowly; two sine waves of different length keep it from repeating in an obvious loop.
		double t = seasonTime;
		double angle = 1.3 * Math.sin(t / 9000.0) + 0.9 * Math.sin(t / 23000.0 + 1.7) + 0.35 * Math.sin(t / 2100.0 + 0.4);
		// Strength breathes in gusts.
		double gust = 0.55 + 0.3 * Math.sin(t / 1700.0) + 0.15 * Math.sin(t / 530.0 + 2.0);
		double seasonal = switch (season) {
			case FALL -> 1.15;
			case WINTER -> 1.2;
			case SPRING -> 1.0;
			case SUMMER -> 0.8;
		};
		float strength = (float) (Math.max(0.05, gust) * seasonal) * event.windMultiplier() * settings.windStrength();

		return new Climate(season, progress, event, (float) Math.cos(angle), (float) Math.sin(angle), strength, tempShift(season, progress, event), settings.effectSpeed());
	}

	/** A hand-made climate for tests and tools. */
	public static Climate fixed(Season season, float progress, WeatherEvent event, float windX, float windZ, float windStrength) {
		return new Climate(season, progress, event, windX, windZ, windStrength, tempShift(season, progress, event), 1.0f);
	}

	/** Length of one event slot. A slot is a day, or a twelfth of the season when seasons are shorter than 12 days. */
	public static long eventSlotTicks(SeasonClock clock) {
		return Math.max(200L, Math.min(SeasonClock.TICKS_PER_DAY, clock.ticksPerSeason() / 12L));
	}

	public static long eventSlot(SeasonClock clock, long dayTime) {
		return Math.floorDiv(dayTime + clock.offsetTicks(), eventSlotTicks(clock));
	}

	public static WeatherEvent eventAt(SeasonClock clock, long dayTime) {
		long slot = eventSlot(clock, dayTime);

		if (unit(slot, 0x5EA50L) >= EVENT_CHANCE) {
			return WeatherEvent.NONE;
		}

		return WeatherEvent.forSeason(clock.season(dayTime), unit(slot, 0xE7E27L));
	}

	/** How much the time of year moves temperatures. Winter is deeply negative, summer mildly positive. */
	public static float tempShift(Season season, float progress, WeatherEvent event) {
		float shift = switch (season) {
			case FALL -> lerp(progress, 0.1f, -0.5f);
			case WINTER -> progress < 0.5f ? lerp(progress * 2.0f, -0.7f, -0.9f) : lerp((progress - 0.5f) * 2.0f, -0.9f, -0.7f);
			case SPRING -> lerp(progress, -0.35f, 0.1f);
			case SUMMER -> progress < 0.5f ? lerp(progress * 2.0f, 0.1f, 0.3f) : lerp((progress - 0.5f) * 2.0f, 0.3f, 0.1f);
		};

		return switch (event) {
			case BLIZZARD -> shift - 0.3f;
			case HEATWAVE -> shift + 0.4f;
			default -> shift;
		};
	}

	/** Temperature at a block: the biome's own temperature, colder with height, shifted by the season. */
	public float temperature(LevelReader level, BlockPos pos) {
		return temperature(level.getBiome(pos).value().getBaseTemperature(), pos.getY());
	}

	public float temperature(float biomeTemperature, int y) {
		return biomeTemperature - Math.max(0, y - LAPSE_START_Y) * LAPSE_PER_BLOCK + tempShift;
	}

	/**
	 * True where this mod, not vanilla, decides between frozen and thawed. Biomes that are frozen all year are left
	 * to vanilla, and so are biomes where it never rains.
	 */
	public static boolean isSeasonal(LevelReader level, BlockPos pos) {
		var biome = level.getBiome(pos).value();
		return biome.hasPrecipitation() && biome.getBaseTemperature() >= FREEZING;
	}

	/** True where the season has pushed a normally mild place below freezing. */
	public boolean isFrozen(LevelReader level, BlockPos pos) {
		return isSeasonal(level, pos) && temperature(level, pos) < FREEZING;
	}

	/** True where a normally mild place is above freezing right now. */
	public boolean isThawed(LevelReader level, BlockPos pos) {
		return isSeasonal(level, pos) && temperature(level, pos) >= FREEZING;
	}

	/** The wind as a one-block step on the grid (each of dx, dz is -1, 0 or 1; never both 0). */
	public int stepX() {
		return Math.abs(windX) > 0.38f ? (windX > 0 ? 1 : -1) : 0;
	}

	public int stepZ() {
		int dz = Math.abs(windZ) > 0.38f ? (windZ > 0 ? 1 : -1) : 0;
		return stepX() == 0 && dz == 0 ? 1 : dz;
	}

	public boolean isStormy() {
		return event == WeatherEvent.WINDSTORM || event == WeatherEvent.BLIZZARD;
	}

	/**
	 * How far along leaf colour and leaf fall are at a given height, 0 (green) to 1 (fully turned). High ground turns
	 * first: the mountaintop starts on the first day of fall and sea level half a season later.
	 */
	public float leafTurn(int y) {
		return switch (season) {
			case FALL -> {
				float height = Math.max(0.0f, Math.min(1.0f, (y - 62) / 100.0f));
				float start = 0.5f * (1.0f - height);
				yield Math.max(0.0f, Math.min(1.0f, (progress - start) / 0.25f));
			}
			case WINTER -> 1.0f;
			case SPRING -> Math.max(0.0f, 1.0f - progress * 2.5f);
			case SUMMER -> 0.0f;
		};
	}

	private static float lerp(float t, float from, float to) {
		return from + (to - from) * t;
	}

	/** A repeatable pseudo-random value in 0..1 for a slot number. */
	private static float unit(long value, long salt) {
		long h = value * 0x9E3779B97F4A7C15L + salt;
		h ^= h >>> 32;
		h *= 0xD6E8FEB86659FD93L;
		h ^= h >>> 32;
		h *= 0xD6E8FEB86659FD93L;
		h ^= h >>> 32;
		return (h >>> 40) / (float) (1 << 24);
	}
}
