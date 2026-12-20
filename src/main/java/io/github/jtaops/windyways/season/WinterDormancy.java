package io.github.jtaops.windyways.season;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.WindyWays;

/**
 * Winter rule: nothing grows. Blocks in the {@code windyways:winter_dormant} tag skip their random ticks in winter.
 */
public final class WinterDormancy {
	public static final TagKey<Block> WINTER_DORMANT = TagKey.create(Registries.BLOCK, WindyWays.id("winter_dormant"));

	private WinterDormancy() {
	}

	public static boolean isDormant(ServerLevel level, BlockState state) {
		return state.is(WINTER_DORMANT) && Seasons.is(level, Season.WINTER);
	}
}
