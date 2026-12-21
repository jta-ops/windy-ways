package io.github.jtaops.windyways.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Fallen leaves, stacked one to eight layers deep like snow. The wind pushes piles up against walls, and a deep pile
 * breaks a fall.
 */
public class LeafPileBlock extends Block {
	public static final IntegerProperty LAYERS = BlockStateProperties.LAYERS;
	public static final int MAX_LAYERS = 8;

	private static final VoxelShape[] OUTLINES = new VoxelShape[MAX_LAYERS + 1];
	private static final VoxelShape[] COLLISIONS = new VoxelShape[MAX_LAYERS + 1];

	static {
		for (int layers = 0; layers <= MAX_LAYERS; layers++) {
			OUTLINES[layers] = Block.box(0.0, 0.0, 0.0, 16.0, Math.max(1, layers) * 2.0, 16.0);
			// You sink into a pile: it only holds you up a few layers below its surface.
			COLLISIONS[layers] = layers <= 3 ? Shapes.empty() : Block.box(0.0, 0.0, 0.0, 16.0, (layers - 3) * 2.0, 16.0);
		}
	}

	public LeafPileBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(LAYERS, 1));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(LAYERS);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return OUTLINES[state.getValue(LAYERS)];
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return COLLISIONS[state.getValue(LAYERS)];
	}

	@Override
	protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
		BlockPos below = pos.below();
		BlockState support = level.getBlockState(below);
		return support.isFaceSturdy(level, below, net.minecraft.core.Direction.UP)
				|| (support.is(this) && support.getValue(LAYERS) == MAX_LAYERS)
				|| support.getBlock() instanceof CrumblingLeavesBlock
				|| support.is(net.minecraft.tags.BlockTags.LEAVES);
	}

	/** How much fall damage gets through a pile this deep: all of it at one layer, none from five layers up. */
	public static float fallDamageMultiplier(int layers) {
		return Math.max(0.0f, 1.0f - layers * 0.2f);
	}

	@Override
	public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, double fallDistance) {
		entity.causeFallDamage(fallDistance, fallDamageMultiplier(state.getValue(LAYERS)), level.damageSources().fall());
	}
}
