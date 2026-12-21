package io.github.jtaops.windyways.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A sliver of meltwater or rainwater: the thinnest layer of water, drawn with the game's own water. It never stays.
 * Every second or two it runs to lower ground or soaks away, it vanishes the moment it reaches real water, and it is
 * always gone within ten seconds. It is not real water, so it cannot wash away crops, torches or redstone.
 *
 * <p>There is no item for it; it only exists as a moment of the thaw.
 */
public class TrickleBlock extends Block {
	/** How many moves a trickle has left before it soaks away. */
	public static final IntegerProperty LIFE = IntegerProperty.create("life", 0, 3);
	/** Ticks between moves. Four moves of at most 50 ticks is the ten-second limit. */
	private static final int MIN_DELAY = 25;
	private static final int MAX_DELAY = 50;
	private static final VoxelShape SHAPE = Block.box(0.0, 0.0, 0.0, 16.0, 1.5, 16.0);

	public TrickleBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LIFE, 3));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LIFE);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockPos below = pos.below();
		return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
	}

	/** Puts a fresh trickle at {@code pos} and starts its clock. Returns false if nothing can lie there. */
	public static boolean place(ServerLevel level, BlockPos pos, int life) {
		BlockState trickle = ModBlocks.TRICKLE.defaultBlockState().setValue(LIFE, Math.max(0, Math.min(3, life)));

		if (!level.getBlockState(pos).isAir() || !trickle.canSurvive(level, pos) || touchesWater(level, pos)) {
			return false;
		}

		level.setBlockAndUpdate(pos, trickle);
		level.scheduleTick(pos, ModBlocks.TRICKLE, MIN_DELAY + level.getRandom().nextInt(MAX_DELAY - MIN_DELAY + 1));
		return true;
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		flow(level, pos, state, random);
	}

	/** One step of a trickle's short life: run downhill if it can, otherwise spread once and thin out. */
	public static void flow(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
		level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		int life = state.getValue(LIFE);

		if (life <= 0 || touchesWater(level, pos)) {
			return;
		}

		// Downhill first: a neighbour whose ground is lower. The water drops off the edge and lands there.
		Direction start = Direction.Plane.HORIZONTAL.getRandomDirection(random);

		for (int i = 0; i < 4; i++) {
			Direction direction = Direction.from2DDataValue((start.get2DDataValue() + i) % 4);
			BlockPos side = pos.relative(direction);

			if (!level.getBlockState(side).isAir()) {
				continue;
			}

			for (int drop = 1; drop <= 3; drop++) {
				BlockPos lower = side.below(drop);

				if (!level.getFluidState(lower).isEmpty()) {
					// It ran into a pond or river and became part of it.
					return;
				}

				if (!level.getBlockState(lower).isAir()) {
					break;
				}

				if (place(level, lower, life - 1)) {
					return;
				}
			}
		}

		// Level ground: creep sideways once, thinner each time.
		for (int i = 0; i < 4; i++) {
			Direction direction = Direction.from2DDataValue((start.get2DDataValue() + i) % 4);

			if (place(level, pos.relative(direction), life - 1)) {
				return;
			}
		}
	}

	public static boolean touchesWater(LevelReader level, BlockPos pos) {
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			BlockPos side = pos.relative(direction);

			// Beside it, or on the bank just above it.
			if (!level.getFluidState(side).isEmpty() || !level.getFluidState(side.below()).isEmpty()) {
				return true;
			}
		}

		return !level.getFluidState(pos.below()).isEmpty();
	}
}
