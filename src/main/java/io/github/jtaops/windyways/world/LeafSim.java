package io.github.jtaops.windyways.world;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import io.github.jtaops.windyways.block.CrumblingLeavesBlock;
import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.climate.Shelter;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.particle.ModParticles;
import io.github.jtaops.windyways.season.Season;

/**
 * Leaves in the wind. The side of a tree the wind hits crumbles first: each leaf block is swapped for its crumbling
 * twin and thins out stage by stage. Loose leaves fly downwind, stop at anything solid and drop into piles. Litter
 * never strays far from its tree and never lies more than a block deep. In spring the branches fill back in fast.
 */
public final class LeafSim {
	/** A windstorm or drought outside fall and winter only tears trees this far; they recover afterwards. */
	private static final int STORM_DAMAGE_LIMIT = 2;
	/** Leaf litter further than this from any tree breaks up and blows away. */
	public static final int LITTER_RANGE = 10;
	/** Only some of what a tree sheds reaches the ground as litter; the rest is lost on the wind. */
	public static final float LITTER_CHANCE = 0.4f;

	private LeafSim() {
	}

	public static void tick(ServerLevel level, int x, int z, Climate climate, RandomSource random) {
		BlockPos pos = pickLeaves(level, x, z, random);

		if (pos == null) {
			return;
		}

		BlockState state = level.getBlockState(pos);
		boolean shedding = climate.season() == Season.FALL || climate.season() == Season.WINTER;
		boolean storm = climate.event() == WeatherEvent.WINDSTORM || climate.extreme() == Extreme.SCORCHING_SUMMER;
		boolean windy = climate.windStrength() > 0.3f;
		boolean hit = windy && Shelter.facesWind(level, pos, climate);

		if (state.getBlock() instanceof CrumblingLeavesBlock crumbling) {
			state = refreshDistance(level, pos, state);

			if (state == null) {
				return;
			}

			int stage = state.getValue(CrumblingLeavesBlock.STAGE);
			boolean deciduous = crumbling.leaves().defaultBlockState().is(ModBlocks.DECIDUOUS_LEAVES);

			if (shedding && deciduous) {
				// The windward side goes quickly. Sheltered leaves hang on, but all are down by winter.
				float chance = hit ? 0.8f : climate.season() == Season.WINTER ? 0.5f : 0.12f * climate.leafTurn(pos.getY());

				if (stage < CrumblingLeavesBlock.BARE && random.nextFloat() < chance) {
					crumble(level, pos, state, climate, random);
				}
			} else if (storm && hit && stage < STORM_DAMAGE_LIMIT) {
				crumble(level, pos, state, climate, random);
			} else if (!storm) {
				// Out of season the tree recovers, two stages at a visit.
				BlockState grown = regrow(level, pos, state, crumbling);

				if (grown.getBlock() instanceof CrumblingLeavesBlock) {
					regrow(level, pos, grown, crumbling);
				}
			}

			return;
		}

		if (!(state.getBlock() instanceof LeavesBlock) || state.getValue(LeavesBlock.PERSISTENT)) {
			// Leaves a player placed by hand are decoration and are never touched.
			return;
		}

		CrumblingLeavesBlock twin = ModBlocks.crumblingFor(state.getBlock());

		if (twin == null) {
			return;
		}

		boolean start;

		if (shedding && state.is(ModBlocks.DECIDUOUS_LEAVES)) {
			float turn = climate.leafTurn(pos.getY());
			start = turn > 0.3f && random.nextFloat() < (hit ? turn : climate.season() == Season.WINTER ? 0.5f : turn * 0.12f);
		} else {
			start = storm && hit && random.nextFloat() < 0.5f;
		}

		if (start) {
			setCrumbling(level, pos, state, twin, 1);
			shedLeaves(level, pos, climate, random);
		}
	}

	/**
	 * The cheap version for land far from any player. Nothing flies and nothing is animated: trees are simply brought
	 * to roughly the state the season calls for, with a little litter under them, so the distance never shows a hard
	 * line between weathered land and untouched land.
	 */
	public static void farTick(ServerLevel level, int x, int z, Climate climate, RandomSource random) {
		BlockPos pos = pickLeaves(level, x, z, random);

		if (pos == null) {
			return;
		}

		BlockState state = level.getBlockState(pos);
		boolean shedding = climate.season() == Season.FALL || climate.season() == Season.WINTER;
		float turn = climate.leafTurn(pos.getY());

		if (state.getBlock() instanceof CrumblingLeavesBlock crumbling) {
			state = refreshDistance(level, pos, state);

			if (state == null) {
				return;
			}

			if (!shedding || turn < 0.3f) {
				level.setBlock(pos, vanillaLeaves(state, crumbling), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			} else if (climate.season() == Season.WINTER && !CrumblingLeavesBlock.isBare(state)) {
				level.setBlock(pos, state.setValue(CrumblingLeavesBlock.STAGE, CrumblingLeavesBlock.BARE), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			}

			return;
		}

		if (!shedding || !(state.getBlock() instanceof LeavesBlock) || state.getValue(LeavesBlock.PERSISTENT) || !state.is(ModBlocks.DECIDUOUS_LEAVES)) {
			return;
		}

		CrumblingLeavesBlock twin = ModBlocks.crumblingFor(state.getBlock());

		if (twin == null || turn < 0.5f || random.nextFloat() > turn * 0.7f) {
			return;
		}

		// Late in fall most of a distant tree is thin or bare; in winter all of it is.
		int stage = climate.season() == Season.WINTER ? CrumblingLeavesBlock.BARE : 1 + random.nextInt(turn > 0.9f ? 4 : 3);
		setCrumbling(level, pos, state, twin, stage);

		if (random.nextFloat() < 0.15f) {
			addLitter(level, pos.below(), random);
		}
	}

	private static void setCrumbling(ServerLevel level, BlockPos pos, BlockState leaves, CrumblingLeavesBlock twin, int stage) {
		BlockState crumbling = twin.defaultBlockState()
				.setValue(CrumblingLeavesBlock.STAGE, stage)
				.setValue(CrumblingLeavesBlock.DISTANCE, leaves.getValue(LeavesBlock.DISTANCE));
		// Tell clients, but do not let the neighbouring leaves react as if a block had been removed.
		level.setBlock(pos, crumbling, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	/**
	 * Vanilla leaves keep track of how far they are from a log and decay when the tree is cut down. Crumbling leaves
	 * do the same, one visit at a time: the distance is recounted from the neighbours, and a block that is no longer
	 * attached to any tree falls apart.
	 *
	 * @return the updated state, or {@code null} if the block was removed
	 */
	public static @Nullable BlockState refreshDistance(ServerLevel level, BlockPos pos, BlockState state) {
		int distance = 7;

		for (Direction direction : Direction.values()) {
			BlockState neighbour = level.getBlockState(pos.relative(direction));

			if (neighbour.is(BlockTags.LOGS)) {
				distance = 1;
				break;
			} else if (neighbour.hasProperty(CrumblingLeavesBlock.DISTANCE)) {
				distance = Math.min(distance, neighbour.getValue(CrumblingLeavesBlock.DISTANCE) + 1);
			}
		}

		if (distance >= 7) {
			level.destroyBlock(pos, false);
			return null;
		}

		if (distance != state.getValue(CrumblingLeavesBlock.DISTANCE)) {
			state = state.setValue(CrumblingLeavesBlock.DISTANCE, distance);
			level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		}

		return state;
	}

	/** Picks a random leaf block in the top of this column, or {@code null} if the column has none. */
	public static @Nullable BlockPos pickLeaves(ServerLevel level, int x, int z, RandomSource random) {
		// WORLD_SURFACE counts every block that is not air, which is the only heightmap sure to include crumbling leaves.
		int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		BlockPos picked = null;
		int seen = 0;

		for (int y = top; y > top - 10; y--) {
			if (Shelter.isLeafy(level.getBlockState(cursor.set(x, y, z)))) {
				seen++;

				if (random.nextInt(seen) == 0) {
					picked = cursor.immutable();
				}
			}
		}

		return picked;
	}

	/** Moves a crumbling block one stage on and lets its loose leaves go. */
	public static void crumble(ServerLevel level, BlockPos pos, BlockState state, Climate climate, RandomSource random) {
		int stage = state.getValue(CrumblingLeavesBlock.STAGE);

		if (stage >= CrumblingLeavesBlock.BARE) {
			return;
		}

		level.setBlock(pos, state.setValue(CrumblingLeavesBlock.STAGE, stage + 1), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		shedLeaves(level, pos, climate, random);
	}

	/** One stage back towards full leaf, ending as the vanilla leaves the tree started with. Returns the new state. */
	public static BlockState regrow(ServerLevel level, BlockPos pos, BlockState state, CrumblingLeavesBlock crumbling) {
		int stage = state.getValue(CrumblingLeavesBlock.STAGE);
		BlockState next = stage > 1 ? state.setValue(CrumblingLeavesBlock.STAGE, stage - 1) : vanillaLeaves(state, crumbling);
		level.setBlock(pos, next, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
		return next;
	}

	private static BlockState vanillaLeaves(BlockState state, CrumblingLeavesBlock crumbling) {
		BlockState leaves = crumbling.leaves().defaultBlockState();
		return leaves.hasProperty(LeavesBlock.DISTANCE) ? leaves.setValue(LeavesBlock.DISTANCE, state.getValue(CrumblingLeavesBlock.DISTANCE)) : leaves;
	}

	/**
	 * A few loose leaves leave the block and ride off on the wind. Some of the time they come down as litter.
	 *
	 * @return where litter was added, or {@code null} if this lot blew away
	 */
	public static @Nullable BlockPos shedLeaves(ServerLevel level, BlockPos from, Climate climate, RandomSource random) {
		return shedLeaves(level, from, climate, random, random.nextFloat() < LITTER_CHANCE);
	}

	public static @Nullable BlockPos shedLeaves(ServerLevel level, BlockPos from, Climate climate, RandomSource random, boolean litter) {
		level.sendParticles(ModParticles.LEAF, from.getX() + 0.5, from.getY() + 0.5, from.getZ() + 0.5, 3, 0.4, 0.4, 0.4, 0.0);

		if (!litter) {
			return null;
		}

		BlockPos landing = flightPath(level, from, climate);
		return landing != null && addLitter(level, landing, random) ? landing : null;
	}

	/**
	 * Drops one layer of litter from {@code from}. A pile is never more than a block deep: when a full pile gets
	 * more, half the time the extra spills onto a lower pile beside it, and the rest of the time it just breaks up.
	 */
	public static boolean addLitter(ServerLevel level, BlockPos from, RandomSource random) {
		if (Layers.dropFrom(level, Layers.LEAVES, from)) {
			return true;
		}

		if (random.nextBoolean()) {
			Direction start = Direction.Plane.HORIZONTAL.getRandomDirection(random);

			for (int i = 0; i < 4; i++) {
				BlockPos side = from.relative(Direction.from2DDataValue((start.get2DDataValue() + i) % 4));

				if (level.getBlockState(side).getCollisionShape(level, side).isEmpty() && Layers.dropFrom(level, Layers.LEAVES, side)) {
					return true;
				}
			}
		}

		level.sendParticles(ModParticles.LEAF, from.getX() + 0.5, from.getY() + 0.3, from.getZ() + 0.5, 2, 0.3, 0.1, 0.3, 0.0);
		return false;
	}

	/**
	 * Lets the wind move the litter on a column. Litter that ends up further than {@link #LITTER_RANGE} from any tree
	 * breaks up into loose leaves and is gone, so piles stay near the trees they came from.
	 */
	public static void driftLitter(ServerLevel level, int x, int z, Climate climate, RandomSource random) {
		BlockPos landed = Layers.drift(level, Layers.LEAVES, x, z, climate);

		if (landed != null && !nearTree(level, landed)) {
			Layers.remove(level, Layers.LEAVES, landed.getX(), landed.getZ());
			level.sendParticles(ModParticles.LEAF, landed.getX() + 0.5, landed.getY() + 0.3, landed.getZ() + 0.5, 3, 0.3, 0.1, 0.3, 0.0);
		}
	}

	/** True if a tree (leaves, bare branches or a log at the surface) stands within {@link #LITTER_RANGE} blocks. */
	public static boolean nearTree(ServerLevel level, BlockPos pos) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				for (int distance : new int[] {0, 3, 6, LITTER_RANGE}) {
					if ((dx == 0 && dz == 0) != (distance == 0)) {
						continue;
					}

					int x = pos.getX() + dx * distance;
					int z = pos.getZ() + dz * distance;
					BlockState top = level.getBlockState(cursor.set(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z));

					if (Shelter.isLeafy(top) || top.is(BlockTags.LOGS)) {
						return true;
					}
				}
			}
		}

		return false;
	}

	/**
	 * Follows a leaf from a tree. It rides the wind, sinking one block for every two it travels, and passes through
	 * other leaves. The moment the block ahead is solid it stops and falls straight down, so leaves collect against
	 * the windward face of a wall and never pass through or around it. It never travels beyond litter range.
	 *
	 * @return the open block the leaf starts falling from, or {@code null} if it left the loaded world
	 */
	public static @Nullable BlockPos flightPath(ServerLevel level, BlockPos from, Climate climate) {
		int stepX = climate.stepX();
		int stepZ = climate.stepZ();
		int reach = Math.max(1, Math.min(LITTER_RANGE, Math.round(3 + climate.windStrength() * 4)));
		BlockPos.MutableBlockPos cursor = from.mutable();
		BlockPos.MutableBlockPos ahead = new BlockPos.MutableBlockPos();

		for (int i = 0; i < reach; i++) {
			ahead.set(cursor.getX() + stepX, cursor.getY(), cursor.getZ() + stepZ);

			if (!level.isLoaded(ahead)) {
				return null;
			}

			if (Shelter.blocksWind(level, ahead, level.getBlockState(ahead))) {
				break;
			}

			cursor.set(ahead);

			if (i % 2 == 1) {
				ahead.set(cursor.getX(), cursor.getY() - 1, cursor.getZ());
				BlockState below = level.getBlockState(ahead);

				if (below.isAir() || Shelter.isLeafy(below)) {
					cursor.set(ahead);
				}
			}
		}

		// Fall through the canopy until there is open air to drop from.
		for (int i = 0; i < 32 && Shelter.isLeafy(level.getBlockState(cursor)); i++) {
			cursor.move(0, -1, 0);
		}

		BlockState at = level.getBlockState(cursor);
		return at.isAir() || at.canBeReplaced() || at.is(Blocks.SNOW) || at.is(ModBlocks.LEAF_PILE) ? cursor.immutable() : null;
	}
}
