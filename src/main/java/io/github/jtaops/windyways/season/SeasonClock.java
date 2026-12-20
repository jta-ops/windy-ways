package io.github.jtaops.windyways.season;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * Maps a world's day time onto the season calendar.
 *
 * <p>The clock stores no running counter. Season time is {@code dayTime + offsetTicks}, so the client can work out
 * the season from the day time it already receives, and the clock only needs syncing when it is changed.
 *
 * @param offsetTicks    added to the world's day time to get season time
 * @param ticksPerSeason length of one season in ticks; may be shorter than a day so a year can be watched quickly
 */
public record SeasonClock(long offsetTicks, long ticksPerSeason) {
	public static final long TICKS_PER_DAY = 24000L;
	public static final long TICKS_PER_MINUTE = 1200L;
	public static final long MIN_TICKS_PER_SEASON = TICKS_PER_MINUTE;
	public static final int MIN_DAYS_PER_SEASON = 1;
	public static final int MAX_DAYS_PER_SEASON = 365;
	public static final long MAX_TICKS_PER_SEASON = MAX_DAYS_PER_SEASON * TICKS_PER_DAY;
	public static final int DEFAULT_DAYS_PER_SEASON = 12;
	public static final SeasonClock DEFAULT = ofDays(0L, DEFAULT_DAYS_PER_SEASON);

	public static final Codec<SeasonClock> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.fieldOf("offset_ticks").forGetter(SeasonClock::offsetTicks),
			Codec.LONG.fieldOf("ticks_per_season").forGetter(SeasonClock::ticksPerSeason)
	).apply(instance, SeasonClock::new));

	public static final StreamCodec<ByteBuf, SeasonClock> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.LONG, SeasonClock::offsetTicks,
			ByteBufCodecs.LONG, SeasonClock::ticksPerSeason,
			SeasonClock::new
	);

	public SeasonClock {
		ticksPerSeason = clampTicksPerSeason(ticksPerSeason);
	}

	public static SeasonClock ofDays(long offsetTicks, int daysPerSeason) {
		return new SeasonClock(offsetTicks, daysPerSeason * TICKS_PER_DAY);
	}

	public static long clampTicksPerSeason(long ticks) {
		return Math.max(MIN_TICKS_PER_SEASON, Math.min(MAX_TICKS_PER_SEASON, ticks));
	}

	/** Whole days in a season, never less than 1. */
	public int daysPerSeason() {
		return (int) Math.max(1L, (ticksPerSeason + TICKS_PER_DAY - 1L) / TICKS_PER_DAY);
	}

	public long ticksPerYear() {
		return ticksPerSeason() * 4L;
	}

	private long yearTicks(long dayTime) {
		return Math.floorMod(dayTime + offsetTicks, ticksPerYear());
	}

	public Season season(long dayTime) {
		return Season.byIndex((int) (yearTicks(dayTime) / ticksPerSeason()));
	}

	/** How far through the current season the world is, from 0 (first tick) up to but not including 1. */
	public float progress(long dayTime) {
		return (float) (yearTicks(dayTime) % ticksPerSeason()) / (float) ticksPerSeason();
	}

	/** Day within the current season, starting at 1. */
	public int dayOfSeason(long dayTime) {
		return (int) ((yearTicks(dayTime) % ticksPerSeason()) / TICKS_PER_DAY) + 1;
	}

	/** Year number, starting at 1. */
	public long year(long dayTime) {
		return Math.floorDiv(dayTime + offsetTicks, ticksPerYear()) + 1L;
	}

	/** A clock on which {@code dayTime} is the first tick of {@code season}, in the same year as now. */
	public SeasonClock startingSeason(Season season, long dayTime) {
		long yearStart = (year(dayTime) - 1L) * ticksPerYear();
		return new SeasonClock(yearStart + season.ordinal() * ticksPerSeason - dayTime, ticksPerSeason);
	}

	/** A clock with a new season length that keeps the current year, season and how far through it the world is. */
	public SeasonClock withTicksPerSeason(long ticks, long dayTime) {
		long newTicksPerSeason = clampTicksPerSeason(ticks);
		long intoSeason = (long) ((double) progress(dayTime) * newTicksPerSeason);
		long yearStart = (year(dayTime) - 1L) * newTicksPerSeason * 4L;
		return new SeasonClock(yearStart + season(dayTime).ordinal() * newTicksPerSeason + intoSeason - dayTime, newTicksPerSeason);
	}

	/** A clock shifted so that a jump of {@code jumpTicks} in day time does not move the calendar. */
	public SeasonClock absorbingJump(long jumpTicks) {
		return new SeasonClock(offsetTicks - jumpTicks, ticksPerSeason);
	}
}
