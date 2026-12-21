package io.github.jtaops.windyways.season;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import io.github.jtaops.windyways.WindyWays;
import io.github.jtaops.windyways.world.WorldSim;

/**
 * Entry point for asking what season it is. Works on both the server and the client.
 *
 * <p>Only the overworld has seasons. The clock is saved with the overworld and synced to every player.
 */
public final class Seasons {
	public static final AttachmentType<SeasonClock> CLOCK = AttachmentRegistry.<SeasonClock>create(
			WindyWays.id("season_clock"),
			builder -> builder
					.initializer(() -> SeasonClock.DEFAULT)
					.persistent(SeasonClock.CODEC)
					.syncWith(SeasonClock.STREAM_CODEC, AttachmentSyncPredicate.all())
	);

	/** A forward step in day time larger than this is a time command, not a night's sleep. */
	private static final long MAX_NATURAL_STEP = SeasonClock.TICKS_PER_DAY;

	private static long lastDayTime = Long.MIN_VALUE;

	private Seasons() {
	}

	public static void init() {
		ServerLevelEvents.LOAD.register((server, level) -> {
			if (hasSeasons(level)) {
				// Make sure the clock exists so it is saved and synced from the first tick.
				((AttachmentTarget) level).getAttachedOrCreate(CLOCK);
				lastDayTime = Long.MIN_VALUE;
			}
		});

		ServerTickEvents.END_LEVEL_TICK.register(Seasons::keepCalendarSteady);
	}

	public static boolean hasSeasons(Level level) {
		return level.dimension() == Level.OVERWORLD;
	}

	/** Total ticks on the level's day clock. Sleeping and time commands move it; it is the base of the calendar. */
	public static long dayTime(Level level) {
		return level.getDefaultClockTime();
	}

	/** The season clock for this level, or {@code null} if the level has no seasons. */
	public static @Nullable SeasonClock clock(Level level) {
		if (!hasSeasons(level)) {
			return null;
		}

		return ((AttachmentTarget) level).getAttachedOrElse(CLOCK, SeasonClock.DEFAULT);
	}

	/** The current season in this level, or {@code null} if the level has no seasons. */
	public static @Nullable Season current(Level level) {
		SeasonClock clock = clock(level);
		return clock == null ? null : clock.season(Seasons.dayTime(level));
	}

	public static boolean is(Level level, Season season) {
		return current(level) == season;
	}

	public static void setClock(ServerLevel level, SeasonClock clock) {
		((AttachmentTarget) level).setAttached(CLOCK, clock);
		WorldSim.invalidate();
	}

	/**
	 * Day time can be rewound or thrown forward by commands. Without this, {@code /time set day} would send the
	 * calendar back to the first year. Sleeping through a night is a normal step and does move the calendar.
	 */
	private static void keepCalendarSteady(ServerLevel level) {
		if (!hasSeasons(level)) {
			return;
		}

		long now = Seasons.dayTime(level);

		if (lastDayTime != Long.MIN_VALUE) {
			long step = now - lastDayTime;

			if (step < 0L || step > MAX_NATURAL_STEP) {
				SeasonClock clock = clock(level);

				if (clock != null) {
					setClock(level, clock.absorbingJump(step - 1L));
				}
			}
		}

		lastDayTime = now;
	}
}
