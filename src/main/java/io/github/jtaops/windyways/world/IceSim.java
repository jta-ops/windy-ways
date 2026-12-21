package io.github.jtaops.windyways.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;

/** Lakes freeze from the shore in: first thin ice that cracks under a runner, then thick ice. Both melt in the thaw. */
public final class IceSim {
	private IceSim() {
	}

	public static void tick(ServerLevel level, int x, int z, Climate climate, RandomSource random) {
		// WORLD_SURFACE finds the top block that is not air, which includes this mod's thin ice.
		BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
		BlockState state = level.getBlockState(top);

		if (climate.isFrozen(level, top) && !SnowSim.isHeated(level, top.above())) {
			if (isOpenWater(level, top, state)) {
				if (touchesShoreOrIce(level, top)) {
					level.setBlockAndUpdate(top, ModBlocks.THIN_ICE.defaultBlockState());
				}
			} else if (state.is(ModBlocks.THIN_ICE) && random.nextFloat() < 0.35f) {
				level.setBlockAndUpdate(top, Blocks.ICE.defaultBlockState());
			}
		} else if (climate.isThawed(level, top) || SnowSim.isHeated(level, top.above())) {
			if (state.is(ModBlocks.THIN_ICE)) {
				level.setBlockAndUpdate(top, Blocks.WATER.defaultBlockState());
			} else if (state.is(Blocks.ICE) && Climate.isSeasonal(level, top) && random.nextFloat() < 0.5f) {
				level.setBlockAndUpdate(top, ModBlocks.THIN_ICE.defaultBlockState());
			}
		}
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
}
