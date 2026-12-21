package io.github.jtaops.windyways.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.climate.WeatherEvent;

/** Winter snow: falling, melting near torches, loading roofs, sliding off steep ones, and avalanching. */
public final class SnowSim {
	/** Block light at or above this keeps snow away. A torch gives 14 at its own block, so it clears a few blocks. */
	public static final int HEAT_LIGHT = 11;
	/** Snowfall alone stops at two blocks deep; only drifts and avalanches pile higher. A harsh winter allows three. */
	public static final int MAX_FALL_DEPTH = 2 * Layers.PER_BLOCK;
	public static final int MAX_HARSH_FALL_DEPTH = 3 * Layers.PER_BLOCK;
	/** A flat roof gives way when its snow reaches this many layers. */
	public static final int ROOF_BREAK_LAYERS = 8;
	/** Snow starts to slide when it stands this many layers above the column next to it. */
	public static final int SLIDE_DIFFERENCE = 2;
	/** Thin snow clings; only snow at least this deep slides. */
	public static final int MIN_SLIDE_DEPTH = 3;
	private static final int MAX_AVALANCHE_MOVES = 64;

	private SnowSim() {
	}

	public static void tick(ServerLevel level, int x, int z, Climate climate, RandomSource random) {
		BlockPos surface = new BlockPos(x, Layers.surfaceY(level, Layers.SNOW, x, z), z);

		if (isHeated(level, surface)) {
			Layers.remove(level, Layers.SNOW, x, z);
			return;
		}

		if (!climate.isFrozen(level, surface)) {
			return;
		}

		if (level.isRaining() && level.canSeeSky(surface)) {
			// A blizzard dumps snow three times as fast, and a harsh winter doubles whatever falls.
			boolean harsh = climate.extreme() == Extreme.HARSH_WINTER;
			int flakes = (climate.event() == WeatherEvent.BLIZZARD ? 3 : 1) * (harsh ? 2 : 1);

			for (int i = 0; i < flakes; i++) {
				snowOn(level, x, z, harsh ? MAX_HARSH_FALL_DEPTH : MAX_FALL_DEPTH);
			}
		}

		if (climate.windStrength() > 0.9f && random.nextFloat() < Math.min(1.0f, climate.windStrength() * 0.4f)) {
			Layers.drift(level, Layers.SNOW, x, z, climate);
		}

		avalanche(level, x, z);
	}

	public static boolean isHeated(ServerLevel level, BlockPos pos) {
		return level.getBrightness(LightLayer.BLOCK, pos) >= HEAT_LIGHT;
	}

	/** One snowfall's worth of snow lands on this column. */
	public static void snowOn(ServerLevel level, int x, int z) {
		snowOn(level, x, z, MAX_FALL_DEPTH);
	}

	public static void snowOn(ServerLevel level, int x, int z, int maxDepth) {
		int surfaceY = Layers.surfaceY(level, Layers.SNOW, x, z);
		BlockPos support = new BlockPos(x, surfaceY - 1, z);
		BlockState supportState = level.getBlockState(support);

		if (supportState.getBlock() instanceof StairBlock) {
			shedFromStairs(level, support, supportState);
			return;
		}

		if (Layers.depth(level, Layers.SNOW, x, z) >= maxDepth) {
			return;
		}

		if (Layers.add(level, Layers.SNOW, x, z)) {
			checkRoofLoad(level, x, z);
		}
	}

	/** Snow cannot rest on a steep roof. It slides down the stairs and lands on whatever is past the eave. */
	private static void shedFromStairs(ServerLevel level, BlockPos stairs, BlockState state) {
		Direction downhill = state.getValue(StairBlock.FACING).getOpposite();
		BlockPos.MutableBlockPos cursor = stairs.mutable();

		for (int i = 0; i < 16; i++) {
			cursor.move(downhill);
			int surfaceY = Layers.surfaceY(level, Layers.SNOW, cursor.getX(), cursor.getZ());

			if (level.getBlockState(new BlockPos(cursor.getX(), surfaceY - 1, cursor.getZ())).getBlock() instanceof StairBlock) {
				continue;
			}

			// Anything at or above the stair we came from is a wall or a higher roof; the snow stops there.
			if (surfaceY > stairs.getY() + 1) {
				return;
			}

			Layers.add(level, Layers.SNOW, cursor.getX(), cursor.getZ());
			return;
		}
	}

	/** A weak, flat roof with open space under it collapses once its snow is eight layers deep. */
	public static boolean checkRoofLoad(ServerLevel level, int x, int z) {
		int depth = Layers.depth(level, Layers.SNOW, x, z);

		if (depth < ROOF_BREAK_LAYERS) {
			return false;
		}

		int surfaceY = Layers.surfaceY(level, Layers.SNOW, x, z);
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos(x, surfaceY - 1, z);

		while (Layers.SNOW.isPart(level.getBlockState(cursor)) && cursor.getY() > level.getMinY()) {
			cursor.move(Direction.DOWN);
		}

		BlockPos roof = cursor.immutable();

		if (!level.getBlockState(roof).is(ModBlocks.WEAK_ROOFS) || !level.getBlockState(roof.below()).isAir() || !level.getBlockState(roof.below(2)).isAir()) {
			return false;
		}

		// The roof block breaks, the snow on it goes with it, and half of it ends up on the floor below.
		for (int y = surfaceY - 1; y > roof.getY(); y--) {
			level.setBlockAndUpdate(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
		}

		level.destroyBlock(roof, true);
		level.playSound(null, roof, SoundEvents.SNOW.breakSound().orElseThrow().value(), SoundSource.BLOCKS, 1.0f, 0.6f);

		for (int i = 0; i < depth / 2; i++) {
			if (!Layers.dropFrom(level, Layers.SNOW, roof)) {
				break;
			}
		}

		return true;
	}

	/**
	 * The avalanche rule: snow standing two or more layers above the column beside it slides one layer down. Each
	 * slide can set off the next, so a loaded slope lets go all at once. Trees hold the snow next to them.
	 *
	 * @return how many layers moved
	 */
	public static int avalanche(ServerLevel level, int x, int z) {
		int moves = 0;
		int cx = x;
		int cz = z;

		while (moves < MAX_AVALANCHE_MOVES) {
			if (Layers.depth(level, Layers.SNOW, cx, cz) < MIN_SLIDE_DEPTH) {
				break;
			}

			int height = Layers.height(level, Layers.SNOW, cx, cz);
			int surfaceY = Layers.surfaceY(level, Layers.SNOW, cx, cz);

			if (heldByTree(level, cx, surfaceY - 1, cz)) {
				break;
			}

			Direction best = null;
			int lowest = height - SLIDE_DIFFERENCE + 1;

			for (Direction direction : Direction.Plane.HORIZONTAL) {
				int nx = cx + direction.getStepX();
				int nz = cz + direction.getStepZ();

				if (!level.isLoaded(new BlockPos(nx, surfaceY, nz))) {
					continue;
				}

				int neighbour = Layers.height(level, Layers.SNOW, nx, nz);

				if (neighbour < lowest) {
					lowest = neighbour;
					best = direction;
				}
			}

			if (best == null) {
				break;
			}

			int nx = cx + best.getStepX();
			int nz = cz + best.getStepZ();

			if (!Layers.remove(level, Layers.SNOW, cx, cz)) {
				break;
			}

			if (!Layers.add(level, Layers.SNOW, nx, nz)) {
				// Slid into water or off something it cannot rest on: the snow is gone.
				moves++;
				continue;
			}

			if (moves == 0) {
				level.playSound(null, new BlockPos(cx, surfaceY, cz), SoundEvents.SNOW.breakSound().orElseThrow().value(), SoundSource.BLOCKS, 1.0f, 0.5f);
			}

			moves++;

			// Follow the snow downhill if it can keep going, otherwise keep unloading the column it came from.
			if (Layers.height(level, Layers.SNOW, nx, nz) - SLIDE_DIFFERENCE >= lowestNeighbour(level, nx, nz)) {
				cx = nx;
				cz = nz;
			}
		}

		return moves;
	}

	private static int lowestNeighbour(ServerLevel level, int x, int z) {
		int lowest = Integer.MAX_VALUE;

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			lowest = Math.min(lowest, Layers.height(level, Layers.SNOW, x + direction.getStepX(), z + direction.getStepZ()));
		}

		return lowest;
	}

	/** Trees stop avalanches: snow beside a standing log does not slide. */
	public static boolean heldByTree(ServerLevel level, int x, int y, int z) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			for (int dy = 0; dy <= 1; dy++) {
				if (level.getBlockState(cursor.set(x + direction.getStepX(), y + dy, z + direction.getStepZ())).is(BlockTags.LOGS)) {
					return true;
				}
			}
		}

		return false;
	}
}
