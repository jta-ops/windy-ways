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
 * temperatures. Everything is worked out from the season clock and the synced settings, so the server and every
 * client agree without extra packets. Simulation code takes a {@code Climate} as a parameter so it can be tested
 * with made-up weather.
 *
 * @param season       current season
 * @param progress     0..1 through the season
 * @param event        today's special weather, usually {@link WeatherEvent#NONE}
 * @param extreme      whether this season of this year is an extreme one
 * @param windX        wind direction, unit vector X
 * @param windZ        wind direction, unit vector Z
 * @param windStrength 0 is calm, 1 is a normal breezy day, 2 and above is a storm
 * @param tempShift    added to a biome's temperature for the time of year
 * @param effectSpeed  the player's effect speed setting
 */
public record Climate(Season season, float progress, WeatherEvent event, Extreme extreme, float windX, float windZ, float windStrength, float tempShift, float effectSpeed) {
	/** Vanilla's line between rain and snow. */
	public static final float FREEZING = 0.15f;
	/** Temperature lost per block climbed above the tree line start. */
	public static final float LAPSE_PER_BLOCK = 0.004f;
	public static final int LAPSE_START_Y = 80;
	/** One year in four is extreme. */
	public static final float EXTREME_YEAR_CHANCE = 0.25f;
	/** Events are rolled at most once a minute, however short the seasons are, so they never pile up. */
	public static final long MIN_EVENT_SLOT = SeasonClock.TICKS_PER_MINUTE;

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
		Extreme extreme = extremeAt(clock, dayTime);
		WeatherEvent event = eventAt(clock, dayTime, settings);

		// Direction wanders slowly; sine waves of different length keep it from repeating in an obvious loop.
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

		return new Climate(season, progress, event, extreme, (float) Math.cos(angle), (float) Math.sin(angle), strength, tempShift(season, progress, event, extreme), settings.effectSpeed());
	}

	/** A hand-made climate for tests and tools. */
	public static Climate fixed(Season season, float progress, WeatherEvent event, float windX, float windZ, float windStrength) {
		return fixed(season, progress, event, Extreme.NONE, windX, windZ, windStrength);
	}

	public static Climate fixed(Season season, float progress, WeatherEvent event, Extreme extreme, float windX, float windZ, float windStrength) {
		return new Climate(season, progress, event, extreme, windX, windZ, windStrength, tempShift(season, progress, event, extreme), 1.0f);
	}

	/** Length of one event slot. A slot is a day, or a twelfth of the season when seasons are short. */
	public static long eventSlotTicks(SeasonClock clock) {
		return Math.max(MIN_EVENT_SLOT, Math.min(SeasonClock.TICKS_PER_DAY, clock.ticksPerSeason() / 12L));
	}

	public static long eventSlot(SeasonClock clock, long dayTime) {
		return Math.floorDiv(dayTime + clock.offsetTicks(), eventSlotTicks(clock));
	}

	/** Whether the year a moment falls in is extreme, and if so which of its seasons. */
	public static Extreme extremeYear(long year) {
		if (unit(year, 0xE87A3EL) >= EXTREME_YEAR_CHANCE) {
			return Extreme.NONE;
		}

		return unit(year, 0x51DE5L) < 0.5f ? Extreme.HARSH_WINTER : Extreme.SCORCHING_SUMMER;
	}

	/** The extreme in force right now: only during the matching season of an extreme year. */
	public static Extreme extremeAt(SeasonClock clock, long dayTime) {
		Extreme year = extremeYear(clock.year(dayTime));
		Season season = clock.season(dayTime);

		if ((year == Extreme.HARSH_WINTER && season == Season.WINTER) || (year == Extreme.SCORCHING_SUMMER && season == Season.SUMMER)) {
			return year;
		}

		return Extreme.NONE;
	}

	public static WeatherEvent eventAt(SeasonClock clock, long dayTime, WindySettings settings) {
		if (settings.forcedEvent() != 0 && dayTime < settings.forcedUntil()) {
			return WeatherEvent.values()[settings.forcedEvent()];
		}

		long slot = eventSlot(clock, dayTime);
		// Extreme seasons are stormy ones: three times the usual chance.
		float chance = settings.eventChance() * (extremeAt(clock, dayTime) == Extreme.NONE ? 1.0f : 3.0f);

		if (unit(slot, 0x5EA50L) >= chance) {
			return WeatherEvent.NONE;
		}

		WeatherEvent event = WeatherEvent.forSeason(clock.season(dayTime), unit(slot, 0xE7E27L));
		return settings.allows(event) ? event : WeatherEvent.NONE;
	}

	/** How much the time of year moves temperatures. Winter is deeply negative, summer mildly positive. */
	public static float tempShift(Season season, float progress, WeatherEvent event, Extreme extreme) {
		float shift = switch (season) {
			case FALL -> lerp(progress, 0.1f, -0.5f);
			case WINTER -> progress < 0.5f ? lerp(progress * 2.0f, -0.7f, -0.9f) : lerp((progress - 0.5f) * 2.0f, -0.9f, -0.7f);
			case SPRING -> lerp(progress, -0.35f, 0.1f);
			case SUMMER -> progress < 0.5f ? lerp(progress * 2.0f, 0.1f, 0.3f) : lerp((progress - 0.5f) * 2.0f, 0.3f, 0.1f);
		};

		shift += switch (event) {
			case BLIZZARD -> -0.3f;
			case HEATWAVE -> 0.4f;
			default -> 0.0f;
		};

		return switch (extreme) {
			case HARSH_WINTER -> shift - 0.4f;
			case SCORCHING_SUMMER -> shift + 0.5f;
			case NONE -> shift;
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

	/** Which of eight compass directions the wind blows towards: 0 east, 2 south, 4 west, 6 north, odd in between. */
	public int compassIndex() {
		return Math.floorMod((int) Math.round(Math.atan2(windZ, windX) / (Math.PI / 4.0)), 8);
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
			case SPRING -> Math.max(0.0f, 1.0f - progress * 4.0f);
			case SUMMER -> 0.0f;
		};
	}

	private static float lerp(float t, float from, float to) {
		return from + (to - from) * t;
	}

	/** A repeatable pseudo-random value in 0..1 for a slot or year number. */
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
