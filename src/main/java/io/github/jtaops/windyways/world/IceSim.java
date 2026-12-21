package io.github.jtaops.windyways.world;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.season.Season;

/**
 * Lakes freeze from the shore in. New ice is brittle and breaks under a runner. Close to the shore it thickens into
 * solid ice, so a frozen lake is safe at its edges and treacherous in the middle. In the thaw it all goes quickly.
 */
public final class IceSim {
	/** Ice only thickens this close to land. Further out it stays brittle all winter. */
	public static final int THICK_ICE_REACH = 2;
	/** In summer, at most this many blocks of mountain ice melt in each two-chunk region. */
	public static final int SUMMER_MELT_PER_REGION = 5;

	private static final Map<Long, Integer> SUMMER_MELTS = new HashMap<>();
	private static Season meltSeason = Season.FALL;

	private IceSim() {
	}

	public static void clear() {
		SUMMER_MELTS.clear();
	}

	public static void tick(ServerLevel level, int x, int z, Climate climate, RandomSource random, boolean daytime) {
		// WORLD_SURFACE finds the top block that is not air, which includes this mod's brittle ice.
		BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
		BlockState state = level.getBlockState(top);
		boolean harsh = climate.extreme() == Extreme.HARSH_WINTER;

		if (climate.isFrozen(level, top) && !SnowSim.isHeated(level, top.above())) {
			if (isOpenWater(level, top, state)) {
				// A harsh winter freezes a lake right across; otherwise ice has to grow out from the shore.
				if ((harsh || touchesShoreOrIce(level, top)) && random.nextFloat() < 0.4f) {
					level.setBlockAndUpdate(top, ModBlocks.BRITTLE_ICE.defaultBlockState());
				}
			} else if (state.is(ModBlocks.BRITTLE_ICE) && (harsh || nearShore(level, top)) && random.nextFloat() < 0.3f) {
				level.setBlockAndUpdate(top, Blocks.ICE.defaultBlockState());
			}
		} else if (climate.isThawed(level, top) || SnowSim.isHeated(level, top.above())) {
			if (state.is(ModBlocks.BRITTLE_ICE)) {
				level.setBlockAndUpdate(top, Blocks.WATER.defaultBlockState());
			} else if (state.is(Blocks.ICE) && Climate.isSeasonal(level, top) && random.nextFloat() < 0.75f) {
				level.setBlockAndUpdate(top, Blocks.WATER.defaultBlockState());
			}
		}

		if (climate.season() == Season.SUMMER && daytime && (state.is(Blocks.ICE) || state.is(Blocks.PACKED_ICE)) && random.nextFloat() < 0.05f) {
			meltMountainIce(level, top, climate);
		}
	}

	/**
	 * Summer sun on the ice of the high peaks: now and then a block lets go and runs off down the mountain as water.
	 * Only a handful per region each summer, so glaciers shrink a little and never disappear.
	 */
	public static boolean meltMountainIce(ServerLevel level, BlockPos pos, Climate climate) {
		if (meltSeason != climate.season()) {
			meltSeason = climate.season();
			SUMMER_MELTS.clear();
		}

		if (level.getBrightness(LightLayer.SKY, pos.above()) < 14) {
			return false;
		}

		long region = ((long) (pos.getX() >> 5) << 32) ^ ((pos.getZ() >> 4) & 0xFFFFFFFFL);
		int melted = SUMMER_MELTS.getOrDefault(region, 0);

		if (melted >= SUMMER_MELT_PER_REGION) {
			return false;
		}

		SUMMER_MELTS.put(region, melted + 1);
		level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
		return true;
	}

	public static boolean isOpenWater(ServerLevel level, BlockPos pos, BlockState state) {
		return state.is(Blocks.WATER) && state.getFluidState().isSource() && level.getBlockState(pos.above()).isAir();
	}

	/** Ice needs something to grow from: land, or ice that has already formed. Open water in mid-lake freezes last. */
	public static boolean touchesShoreOrIce(ServerLevel level, BlockPos pos) {
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			if (!level.getBlockState(pos.relative(direction)).is(Blocks.WATER)) {
				return true;
			}
		}

		return false;
	}

	/** True within a couple of blocks of solid land, where the water is shallow and the ice grows thick. */
	public static boolean nearShore(ServerLevel level, BlockPos pos) {
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			for (int distance = 1; distance <= THICK_ICE_REACH; distance++) {
				BlockState state = level.getBlockState(pos.relative(direction, distance));

				if (!state.is(Blocks.WATER) && !state.is(Blocks.ICE) && !state.is(ModBlocks.BRITTLE_ICE)) {
					return true;
				}
			}
		}

		return false;
	}
}
