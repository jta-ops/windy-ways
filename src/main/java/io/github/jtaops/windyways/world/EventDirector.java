package io.github.jtaops.windyways.world;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.levelgen.Heightmap;

import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.season.Season;
import io.github.jtaops.windyways.season.SeasonClock;
import io.github.jtaops.windyways.season.Seasons;

/** Starts each day's special weather: tells the players, sets the sky to match, and throws the lightning. */
public final class EventDirector {
	/** Dry lightning strikes this often near each player. */
	private static final long STRIKE_EVERY = 100L;
	private static final int STRIKE_RANGE = 48;

	private static WeatherEvent lastEvent = WeatherEvent.NONE;
	private static Season lastSeason;

	private EventDirector() {
	}

	public static void reset() {
		lastEvent = WeatherEvent.NONE;
		lastSeason = null;
	}

	public static void tick(ServerLevel level, Climate climate, RandomSource random) {
		SeasonClock clock = Seasons.clock(level);

		if (clock == null) {
			return;
		}

		if (climate.season() != lastSeason) {
			// An extreme season announces itself on its first day.
			if (lastSeason != null && climate.extreme() != Extreme.NONE) {
				tell(level, Component.translatable(climate.extreme().translationKey() + ".start"));
			}

			lastSeason = climate.season();
		}

		if (climate.event() != lastEvent) {
			lastEvent = climate.event();

			if (lastEvent != WeatherEvent.NONE) {
				begin(level, lastEvent, (int) Climate.eventSlotTicks(clock));
			}
		}

		if (climate.event() == WeatherEvent.DRY_LIGHTNING && level.getGameTime() % STRIKE_EVERY == 0L) {
			for (ServerPlayer player : level.players()) {
				BlockPos target = tallestNear(level, player.blockPosition(), random);

				if (target != null) {
					EntityTypes.LIGHTNING_BOLT.spawn(level, target, EntitySpawnReason.EVENT);
				}
			}
		}
	}

	/**
	 * Lightning goes for whatever stands tallest. A dozen random spots around {@code centre} are compared and the
	 * highest one is struck, so hilltops, tall trees and towers take the hits.
	 */
	public static BlockPos tallestNear(ServerLevel level, BlockPos centre, RandomSource random) {
		BlockPos best = null;

		for (int i = 0; i < 12; i++) {
			int x = centre.getX() + random.nextInt(STRIKE_RANGE * 2 + 1) - STRIKE_RANGE;
			int z = centre.getZ() + random.nextInt(STRIKE_RANGE * 2 + 1) - STRIKE_RANGE;
			BlockPos candidate = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);

			if (level.isLoaded(candidate) && (best == null || candidate.getY() > best.getY())) {
				best = candidate;
			}
		}

		return best;
	}

	private static void tell(ServerLevel level, Component message) {
		for (ServerPlayer player : level.players()) {
			player.sendSystemMessage(message);
		}
	}

	/** Sets the sky the same way the {@code /weather} command does. */
	private static void weather(ServerLevel level, String kind, int ticks) {
		level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "weather " + kind + " " + ticks + "t");
	}

	private static void begin(ServerLevel level, WeatherEvent event, int duration) {
		tell(level, Component.translatable(event.translationKey() + ".start"));

		switch (event) {
			case BLIZZARD, DOWNPOUR -> weather(level, "rain", duration);
			case HEATWAVE, DRY_LIGHTNING -> weather(level, "clear", duration);
			default -> {
			}
		}
	}
}
