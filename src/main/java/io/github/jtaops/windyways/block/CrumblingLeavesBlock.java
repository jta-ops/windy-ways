package io.github.jtaops.windyways.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * A leaf block coming apart in the wind. There is one of these for every kind of vanilla leaves. A leaf block the
 * wind is hitting is swapped for its crumbling twin, which thins out stage by stage and ends as bare branches. In
 * spring it fills back in and turns into the vanilla leaves again.
 *
 * <p>It carries the vanilla {@code distance} property, frozen at the value the leaves had, so that the ordinary
 * leaves behind it still count as attached to the tree and do not decay.
 */
public class CrumblingLeavesBlock extends Block {
	/** 1 = thinning, 2 = ragged, 3 = nearly gone, 4 = bare branches. */
	public static final IntegerProperty STAGE = IntegerProperty.create("stage", 1, 4);
	public static final IntegerProperty DISTANCE = BlockStateProperties.DISTANCE;
	public static final int BARE = 4;

	private final Block leaves;

	public CrumblingLeavesBlock(Block leaves, Properties properties) {
		super(properties);
		this.leaves = leaves;
		registerDefaultState(stateDefinition.any().setValue(STAGE, 1).setValue(DISTANCE, 7));
	}

	/** The vanilla leaves this block stands in for. */
	public Block leaves() {
		return leaves;
	}

	public static boolean isBare(BlockState state) {
		return state.getValue(STAGE) == BARE;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(STAGE, DISTANCE);
	}
}
