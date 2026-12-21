package io.github.jtaops.windyways.block;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.world.WorldSim;

/** A weather vane. Its arrow swings to point where the wind is blowing, so you can read the wind without goggles. */
public class WeatherVaneBlock extends Block {
	/** 0 east, 1 south-east, 2 south, 3 south-west, 4 west, 5 north-west, 6 north, 7 north-east. */
	public static final IntegerProperty WIND = IntegerProperty.create("wind", 0, 7);
	private static final VoxelShape SHAPE = Block.box(6.0, 0.0, 6.0, 10.0, 16.0, 10.0);
	private static final int CHECK_EVERY = 40;

	public WeatherVaneBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(WIND, 6));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(WIND);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected void onPlace(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
		if (!level.isClientSide()) {
			level.scheduleTick(pos, this, 1);
		}
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		swing(level, pos, state);
		level.scheduleTick(pos, this, CHECK_EVERY);
	}

	/** Turns the vane to the current wind. Returns the state it ends up in. */
	public static BlockState swing(ServerLevel level, BlockPos pos, BlockState state) {
		Climate climate = WorldSim.climate(level);

		if (climate == null) {
			return state;
		}

		BlockState turned = state.setValue(WIND, climate.compassIndex());

		if (turned != state) {
			level.setBlock(pos, turned, Block.UPDATE_CLIENTS);
		}

		return turned;
	}
}
