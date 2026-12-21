package io.github.jtaops.windyways.climate;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;

/**
 * The one piece of season state that vanilla code needs to see. Biomes have no idea which world they are in, so the
 * current temperature shift is kept here for {@code BiomeMixin} to read when the game asks a biome whether it is
 * cold enough to snow. That single answer turns rain into snowfall on screen in winter.
 */
public final class SeasonalClimate {
	private static volatile boolean active;
	private static volatile float tempShift;

	private SeasonalClimate() {
	}

	public static void set(float shift) {
		tempShift = shift;
		active = true;
	}

	public static void clear() {
		active = false;
		tempShift = 0.0f;
	}

	/** True if the season makes this normally mild biome cold enough for snow at height {@code y}. */
	public static boolean makesSnow(Biome biome, int y) {
		if (!active || tempShift >= 0.0f || !biome.hasPrecipitation()) {
			return false;
		}

		float base = biome.getBaseTemperature();
		return base >= Climate.FREEZING && base - Math.max(0, y - Climate.LAPSE_START_Y) * Climate.LAPSE_PER_BLOCK + tempShift < Climate.FREEZING;
	}

	/** What the game itself (with the season applied) says about snow here. */
	public static boolean snowsAt(LevelReader level, BlockPos pos) {
		return level.getBiome(pos).value().coldEnoughToSnow(pos, level.getSeaLevel());
	}
}
