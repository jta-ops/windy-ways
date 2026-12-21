package io.github.jtaops.windyways.season;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

import io.github.jtaops.windyways.WindyWays;

/**
 * Which plants follow the seasons. Blocks in the {@code windyways:winter_dormant} tag stop growing in winter and in
 * the cold, and grow faster in the warm seasons. See {@code Growth} for the rules.
 */
public final class WinterDormancy {
	public static final TagKey<Block> SEASONAL_GROWTH = TagKey.create(Registries.BLOCK, WindyWays.id("winter_dormant"));

	private WinterDormancy() {
	}
}
