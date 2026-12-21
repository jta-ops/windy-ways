package io.github.jtaops.windyways.world;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.climate.WeatherEvent;

/**
 * How fast plants grow. Temperature decides it, and temperature comes from the biome, the height and the season, so
 * a valley farm outgrows a mountain one and nothing grows in the cold.
 */
public final class Growth {
	private Growth() {
	}

	/**
	 * Growth multiplier for a plant at {@code pos}: 0 stops it, 1 is vanilla speed, above 1 gives extra growth ticks.
	 */
	public static float factor(ServerLevel level, BlockPos pos, BlockState plant, Climate climate) {
		// A scorching summer is a drought: nothing grows until it breaks.
		if (climate.extreme() == Extreme.SCORCHING_SUMMER) {
			return 0.0f;
		}

		float factor = byTemperature(climate.temperature(level, pos));

		if (factor <= 0.0f) {
			return 0.0f;
		}

		factor *= switch (climate.season()) {
			case SPRING -> 2.0f;
			case SUMMER -> 1.5f;
			case FALL -> 1.25f;
			case WINTER -> 0.0f;
		};

		if (climate.event() == WeatherEvent.DOWNPOUR) {
			factor *= 1.5f;
		} else if (climate.event() == WeatherEvent.HEATWAVE) {
			factor *= 0.5f;
		}

		// Burned ground grows trees fastest.
		if (plant.is(BlockTags.SAPLINGS) && level.getBlockState(pos.below()).is(ModBlocks.BURNED_GROUND)) {
			factor *= 4.0f;
		}

		return factor;
	}

	/** Frozen ground grows nothing, cool ground grows slowly, warm ground grows at full speed, scorching ground wilts. */
	public static float byTemperature(float temperature) {
		if (temperature < Climate.FREEZING) {
			return 0.0f;
		} else if (temperature < 0.4f) {
			return 0.5f;
		} else if (temperature <= 1.4f) {
			return 1.0f;
		}

		return 0.75f;
	}

	public static String describe(float temperature) {
		if (temperature < Climate.FREEZING) {
			return "goggles.windyways.growth.none";
		} else if (temperature < 0.4f) {
			return "goggles.windyways.growth.slow";
		} else if (temperature <= 1.4f) {
			return "goggles.windyways.growth.good";
		}

		return "goggles.windyways.growth.hot";
	}
}
