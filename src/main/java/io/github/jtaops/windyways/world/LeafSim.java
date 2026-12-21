package io.github.jtaops.windyways.world;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import io.github.jtaops.windyways.climate.Shelter;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.season.Season;

/**
 * Leaves in the wind. The side of a tree the wind hits crumbles first: each leaf block is swapped for its crumbling
 * twin and thins out stage by stage. Every stage lets go of leaves that fly downwind, stop at anything solid, drop,
 * and build up as piles. In spring the branches fill back in.
 */
public final class LeafSim {
	/** A windstorm outside fall and winter only tears trees this far; they recover afterwards. */
	private static final int STORM_DAMAGE_LIMIT = 2;
	/** Colour of the loose leaves in flight: a dry autumn orange. */
	public static final int LEAF_COLOR = 0xFFC8782A;

	private LeafSim() {
	}

	public static void tick(ServerLevel level, int x, int z, Climate climate, RandomSource random) {
		BlockPos pos = pickLeaves(level, x, z, random);

		if (pos == null) {
			return;
		}

		BlockState state = level.getBlockState(pos);
		boolean shedding = climate.season() == Season.FALL || climate.season() == Season.WINTER;
		boolean storm = climate.event() == WeatherEvent.WINDSTORM;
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
			} else if (!storm && random.nextFloat() < 0.5f && (!shedding || !deciduous)) {
				regrow(level, pos, state, crumbling);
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
			BlockState crumbling = twin.defaultBlockState()
					.setValue(CrumblingLeavesBlock.STAGE, 1)
					.setValue(CrumblingLeavesBlock.DISTANCE, state.getValue(LeavesBlock.DISTANCE));
			// Flag 2 | 16: tell clients, but do not let the neighbouring leaves react as if a block had been removed.
			level.setBlock(pos, crumbling, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			shedLeaves(level, pos, climate, random);
		}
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

	/** Spring: one stage back towards full leaf, ending as the vanilla leaves the tree started with. */
	public static void regrow(ServerLevel level, BlockPos pos, BlockState state, CrumblingLeavesBlock crumbling) {
		int stage = state.getValue(CrumblingLeavesBlock.STAGE);

		if (stage > 1) {
			level.setBlock(pos, state.setValue(CrumblingLeavesBlock.STAGE, stage - 1), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
			return;
		}

		BlockState leaves = crumbling.leaves().defaultBlockState();

		if (leaves.hasProperty(LeavesBlock.DISTANCE)) {
			leaves = leaves.setValue(LeavesBlock.DISTANCE, state.getValue(CrumblingLeavesBlock.DISTANCE));
		}

		level.setBlock(pos, leaves, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
	}

	/** A puff of loose leaves leaves the block; one layer's worth flies off to land somewhere downwind. */
	public static @Nullable BlockPos shedLeaves(ServerLevel level, BlockPos from, Climate climate, RandomSource random) {
		level.sendParticles(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, LEAF_COLOR), from.getX() + 0.5, from.getY() + 0.5, from.getZ() + 0.5, 8, 0.4, 0.4, 0.4, 0.0);
		level.playSound(null, from, SoundEvents.GRASS.breakSound().orElseThrow().value(), SoundSource.BLOCKS, 0.25f, 1.4f);

		BlockPos landing = flightPath(level, from, climate);
		return landing != null && Layers.dropFrom(level, Layers.LEAVES, landing) ? landing : null;
	}

	/**
	 * Follows a leaf from a tree. It rides the wind, sinking one block for every two it travels, and passes through
	 * other leaves. The moment the block ahead is solid it stops and falls straight down, so leaves collect against
	 * the windward face of a wall and never pass through or around it.
	 *
	 * @return the open block the leaf starts falling from, or {@code null} if it left the loaded world
	 */
	public static @Nullable BlockPos flightPath(ServerLevel level, BlockPos from, Climate climate) {
		int stepX = climate.stepX();
		int stepZ = climate.stepZ();
		int reach = Math.max(1, Math.round(3 + climate.windStrength() * 5));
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
