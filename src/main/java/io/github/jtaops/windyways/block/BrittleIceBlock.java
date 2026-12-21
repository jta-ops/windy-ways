package io.github.jtaops.windyways.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HalfTransparentBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The thin, cracked ice in the middle of a freezing lake. It holds a careful walker but breaks back into water under
 * anything that runs across it or lands on it. Near the shore it thickens into ordinary ice.
 */
public class BrittleIceBlock extends HalfTransparentBlock {
	public BrittleIceBlock(Properties properties) {
		super(properties);
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		if (level instanceof ServerLevel serverLevel && entity.isSprinting()) {
			crack(serverLevel, pos);
		}

		super.stepOn(level, pos, state, entity);
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
		super.fallOn(level, state, pos, entity, fallDistance);

		if (level instanceof ServerLevel serverLevel && fallDistance > 1.5) {
			crack(serverLevel, pos);
		}
	}

	public static void crack(ServerLevel level, BlockPos pos) {
		level.playSound(null, pos, SoundEvents.GLASS.breakSound().orElseThrow().value(), SoundSource.BLOCKS, 0.8f, 1.2f);
		level.destroyBlock(pos, false);
		level.setBlockAndUpdate(pos, Blocks.WATER.defaultBlockState());
	}
}
