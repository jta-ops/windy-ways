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
 * @param offsetTicks   added to the world's day time to get season time
 * @param daysPerSeason length of one season in Minecraft days
 */
public record SeasonClock(long offsetTicks, int daysPerSeason) {
	public static final long TICKS_PER_DAY = 24000L;
	public static final int MIN_DAYS_PER_SEASON = 1;
	public static final int MAX_DAYS_PER_SEASON = 365;
	public static final int DEFAULT_DAYS_PER_SEASON = 12;
	public static final SeasonClock DEFAULT = new SeasonClock(0L, DEFAULT_DAYS_PER_SEASON);

	public static final Codec<SeasonClock> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.LONG.fieldOf("offset_ticks").forGetter(SeasonClock::offsetTicks),
			Codec.intRange(MIN_DAYS_PER_SEASON, MAX_DAYS_PER_SEASON).fieldOf("days_per_season").forGetter(SeasonClock::daysPerSeason)
	).apply(instance, SeasonClock::new));

	public static final StreamCodec<ByteBuf, SeasonClock> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.LONG, SeasonClock::offsetTicks,
			ByteBufCodecs.INT, SeasonClock::daysPerSeason,
			SeasonClock::new
	);

	public long ticksPerSeason() {
		return daysPerSeason * TICKS_PER_DAY;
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
		return new SeasonClock(yearStart + season.ordinal() * ticksPerSeason() - dayTime, daysPerSeason);
	}

	/** A clock with a new season length that keeps the current season and how far through it the world is. */
	public SeasonClock withDaysPerSeason(int days, long dayTime) {
		long newTicksPerSeason = days * TICKS_PER_DAY;
		long intoSeason = (long) (progress(dayTime) * newTicksPerSeason);
		long yearStart = (year(dayTime) - 1L) * newTicksPerSeason * 4L;
		return new SeasonClock(yearStart + season(dayTime).ordinal() * newTicksPerSeason + intoSeason - dayTime, days);
	}

	/** A clock shifted so that a jump of {@code jumpTicks} in day time does not move the calendar. */
	public SeasonClock absorbingJump(long jumpTicks) {
		return new SeasonClock(offsetTicks - jumpTicks, daysPerSeason);
	}
}
