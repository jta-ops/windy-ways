package io.github.jtaops.windyways.climate;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.block.CrumblingLeavesBlock;

/** Wind does not pass through walls. These checks decide what the wind can reach. */
public final class Shelter {
	/** How far behind a wall the air stays still. */
	public static final int WIND_SHADOW = 5;

	private Shelter() {
	}

	/** Leaves of any kind, including ones that are crumbling or bare. */
	public static boolean isLeafy(BlockState state) {
		return state.is(BlockTags.LEAVES) || state.getBlock() instanceof CrumblingLeavesBlock;
	}

	/** True for blocks the wind cannot blow through. Leaves and plants let it pass. */
	public static boolean blocksWind(BlockGetter level, BlockPos pos, BlockState state) {
		return !isLeafy(state) && state.isCollisionShapeFullBlock(level, pos);
	}

	/** True if something solid stands within a few blocks upwind of {@code pos}, at the same height. */
	public static boolean isSheltered(BlockGetter level, BlockPos pos, Climate climate) {
		return isSheltered(level, pos, climate.stepX(), climate.stepZ(), WIND_SHADOW);
	}

	public static boolean isSheltered(BlockGetter level, BlockPos pos, int stepX, int stepZ, int distance) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		for (int i = 1; i <= distance; i++) {
			cursor.set(pos.getX() - stepX * i, pos.getY(), pos.getZ() - stepZ * i);

			if (blocksWind(level, cursor, level.getBlockState(cursor))) {
				return true;
			}
		}

		return false;
	}

	/** True if the block face that looks into the wind is open air, so the wind hits this block directly. */
	public static boolean facesWind(BlockGetter level, BlockPos pos, Climate climate) {
		BlockPos upwind = pos.offset(-climate.stepX(), 0, -climate.stepZ());
		BlockState state = level.getBlockState(upwind);
		return state.getCollisionShape(level, upwind).isEmpty() && !isLeafy(state) && !isSheltered(level, pos, climate);
	}
}
