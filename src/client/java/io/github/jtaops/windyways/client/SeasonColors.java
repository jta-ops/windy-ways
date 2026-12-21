package io.github.jtaops.windyways.client;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;

import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.season.Season;

/** Works out the colour of leaves and grass for the time of year. Pure maths, so it is easy to test and tune. */
public final class SeasonColors {
	/** Fall colours a tree can turn. Each leaf block picks one by its position, so a tree is mottled, not flat. */
	private static final int[] FALL_PALETTE = {0xD9772B, 0xC8452A, 0xE2A93B, 0xB5651D, 0xD95B2B, 0xE6C34A};
	private static final int WINTER_LEAF = 0x7A5C3A;
	private static final int DRY_GRASS = 0xC9B458;
	private static final int WINTER_GRASS = 0x8E9466;

	private SeasonColors() {
	}

	public static int leaf(int base, BlockPos pos, @Nullable Climate climate) {
		if (climate == null) {
			return opaque(base);
		}

		float turn = climate.leafTurn(pos.getY());

		if (turn <= 0.0f) {
			return opaque(base);
		}

		int target = FALL_PALETTE[Math.floorMod(hash(pos), FALL_PALETTE.length)];

		if (climate.season() == Season.WINTER) {
			// What is left on the branch in winter is brown.
			target = mix(target, WINTER_LEAF, 0.4f + 0.6f * climate.progress());
		}

		return opaque(mix(base, target, turn));
	}

	/** The colour of a patch of leaf litter: one of the fall colours, picked by where it lies, a little dulled. */
	public static int litter(BlockPos pos) {
		return opaque(mix(FALL_PALETTE[Math.floorMod(hash(pos), FALL_PALETTE.length)], WINTER_LEAF, 0.25f));
	}

	public static int grass(int base, @Nullable Climate climate) {
		if (climate == null) {
			return opaque(base);
		}

		return switch (climate.season()) {
			case SUMMER -> {
				// Greenest at the start, driest at midsummer, and a heatwave bleaches it further.
				float dry = (float) Math.sin(Math.PI * climate.progress()) * 0.7f + (climate.event() == WeatherEvent.HEATWAVE ? 0.25f : 0.0f)
						+ (climate.extreme() == Extreme.SCORCHING_SUMMER ? 0.4f : 0.0f);
				yield opaque(mix(base, DRY_GRASS, Math.min(1.0f, dry)));
			}
			case FALL -> opaque(mix(base, DRY_GRASS, 0.25f * (1.0f - climate.progress()) + 0.15f));
			case WINTER -> opaque(mix(base, WINTER_GRASS, 0.5f));
			case SPRING -> opaque(mix(base, WINTER_GRASS, 0.5f * Math.max(0.0f, 1.0f - climate.progress() * 3.0f)));
		};
	}

	/** Blue for frozen, through green for mild, to red for scorching. Used by the temperature goggles. */
	public static int temperature(float temperature) {
		if (temperature < Climate.FREEZING) {
			return mix(0x2B4CFF, 0x9FE8FF, clamp((temperature + 0.6f) / (0.6f + Climate.FREEZING)));
		} else if (temperature < 0.8f) {
			return mix(0x9FE8FF, 0x5BD64A, clamp((temperature - Climate.FREEZING) / (0.8f - Climate.FREEZING)));
		}

		return mix(0x5BD64A, 0xFF3B1F, clamp((temperature - 0.8f) / 0.9f));
	}

	/** A key that changes whenever colours have moved enough to be worth redrawing the world for. */
	public static int redrawKey(@Nullable Climate climate) {
		if (climate == null) {
			return -1;
		}

		return climate.season().ordinal() * 1000 + (int) (climate.progress() * 24.0f) * 4 + (climate.event() == WeatherEvent.HEATWAVE ? 1 : 0) + climate.extreme().ordinal() * 2;
	}

	public static int mix(int from, int to, float amount) {
		float t = clamp(amount);
		int r = Math.round(((from >> 16) & 0xFF) * (1.0f - t) + ((to >> 16) & 0xFF) * t);
		int g = Math.round(((from >> 8) & 0xFF) * (1.0f - t) + ((to >> 8) & 0xFF) * t);
		int b = Math.round((from & 0xFF) * (1.0f - t) + (to & 0xFF) * t);
		return (r << 16) | (g << 8) | b;
	}

	private static int opaque(int rgb) {
		return 0xFF000000 | rgb;
	}

	private static float clamp(float value) {
		return Math.max(0.0f, Math.min(1.0f, value));
	}

	private static int hash(BlockPos pos) {
		int h = pos.getX() * 73428767 ^ pos.getY() * 9122011 ^ pos.getZ() * 43112609;
		h ^= h >>> 15;
		h *= 0x2C1B3C6D;
		h ^= h >>> 12;
		return h;
	}
}
