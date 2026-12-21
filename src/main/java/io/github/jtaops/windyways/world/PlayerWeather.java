package io.github.jtaops.windyways.world;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.LightLayer;

import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.climate.Shelter;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.item.ModItems;

/** What the weather does to players: blizzard exposure, and the read-outs the goggles give. */
public final class PlayerWeather {
	private static final String[] COMPASS = {"E", "SE", "S", "SW", "W", "NW", "N", "NE"};

	private PlayerWeather() {
	}

	/** Called once a second for each player. */
	public static void tick(ServerLevel level, ServerPlayer player, Climate climate) {
		if (climate.event() == WeatherEvent.BLIZZARD && isExposedToBlizzard(level, player, climate)) {
			// A blizzard drains your hearts, and your hunger twice as fast.
			player.hurtServer(level, level.damageSources().freeze(), climate.extreme() == Extreme.HARSH_WINTER ? 2.0f : 1.0f);
			player.causeFoodExhaustion(0.6f);
		}

		boolean wind = ModItems.isWearing(player, ModItems.WIND_GOGGLES);
		boolean temperature = ModItems.isWearing(player, ModItems.TEMPERATURE_GOGGLES);

		if (wind || temperature) {
			player.connection.send(new ClientboundSetActionBarTextPacket(wind ? windReadout(level, player, climate) : temperatureReadout(level, player, climate)));
		}
	}

	/** Out in the open, in the cold, with no fire or torch close by. */
	public static boolean isExposedToBlizzard(ServerLevel level, ServerPlayer player, Climate climate) {
		if (player.isCreative() || player.isSpectator()) {
			return false;
		}

		BlockPos pos = player.blockPosition();
		return level.canSeeSky(pos) && climate.isFrozen(level, pos) && level.getBrightness(LightLayer.BLOCK, pos) < 9;
	}

	public static String compass(Climate climate) {
		// Where the wind is blowing towards. Angle 0 is +X (east), turning towards +Z (south).
		return COMPASS[climate.compassIndex()];
	}

	private static Component windReadout(ServerLevel level, ServerPlayer player, Climate climate) {
		boolean sheltered = Shelter.isSheltered(level, player.blockPosition().above(), climate);
		return Component.translatable(
				sheltered ? "goggles.windyways.wind.sheltered" : "goggles.windyways.wind",
				compass(climate),
				Math.round(climate.windStrength() * 100.0f)
		);
	}

	/** Shows temperature on a scale where 0 is freezing, roughly degrees Celsius. */
	public static int degrees(float temperature) {
		return Math.round((temperature - Climate.FREEZING) * 25.0f);
	}

	private static Component temperatureReadout(ServerLevel level, ServerPlayer player, Climate climate) {
		BlockPos pos = player.blockPosition();
		float temperature = climate.temperature(level, pos);
		return Component.translatable(
				"goggles.windyways.temperature",
				degrees(temperature),
				Component.translatable(Growth.describe(temperature))
		);
	}
}
