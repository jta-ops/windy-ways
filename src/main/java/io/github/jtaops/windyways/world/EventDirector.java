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
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.season.SeasonClock;
import io.github.jtaops.windyways.season.Seasons;

/** Starts each day's special weather: tells the players, sets the sky to match, and throws the lightning. */
public final class EventDirector {
	private static long lastSlot = Long.MIN_VALUE;

	private EventDirector() {
	}

	public static void reset() {
		lastSlot = Long.MIN_VALUE;
	}

	public static void tick(ServerLevel level, Climate climate, RandomSource random) {
		SeasonClock clock = Seasons.clock(level);

		if (clock == null) {
			return;
		}

		long slot = Climate.eventSlot(clock, Seasons.dayTime(level));

		if (slot != lastSlot) {
			lastSlot = slot;

			if (climate.event() != WeatherEvent.NONE) {
				begin(level, climate.event(), (int) Climate.eventSlotTicks(clock));
			}
		}

		// Dry lightning: a strike somewhere near each player every ten seconds or so.
		if (climate.event() == WeatherEvent.DRY_LIGHTNING && level.getGameTime() % 200L == 0L) {
			for (ServerPlayer player : level.players()) {
				int x = player.blockPosition().getX() + random.nextInt(97) - 48;
				int z = player.blockPosition().getZ() + random.nextInt(97) - 48;
				BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), z);

				if (level.isLoaded(pos)) {
					EntityTypes.LIGHTNING_BOLT.spawn(level, pos, EntitySpawnReason.EVENT);
				}
			}
		}
	}

	/** Sets the sky the same way the {@code /weather} command does. */
	private static void weather(ServerLevel level, String kind, int ticks) {
		level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withSuppressedOutput(), "weather " + kind + " " + ticks + "t");
	}

	private static void begin(ServerLevel level, WeatherEvent event, int duration) {
		Component message = Component.translatable(event.translationKey() + ".start");

		for (ServerPlayer player : level.players()) {
			player.sendSystemMessage(message);
		}

		switch (event) {
			case BLIZZARD, DOWNPOUR -> weather(level, "rain", duration);
			case HEATWAVE, DRY_LIGHTNING -> weather(level, "clear", duration);
			default -> {
			}
		}
	}
}
