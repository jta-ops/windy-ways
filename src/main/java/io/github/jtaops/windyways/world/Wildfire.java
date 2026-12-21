package io.github.jtaops.windyways.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Shelter;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.season.Season;

/**
 * Summer wildfire. A lightning strike starts a fire front that runs with the wind across grass and brush, leaving
 * burned ground behind, and stops at water, bare rock, rain or the end of its fuel.
 *
 * <p>Only fires this class started are tracked, so a player's fireplace never becomes a wildfire.
 */
public final class Wildfire {
	/** Hard cap on burning cells, so a fire can never run away with the server. */
	public static final int MAX_CELLS = 400;
	/** Steps a cell burns before it goes out. */
	private static final int BURN_STEPS = 6;

	/** Burning cells (the fire block's position) and how many steps each has burned. Not saved: fires end on restart. */
	private static final Map<BlockPos, Integer> CELLS = new HashMap<>();

	private Wildfire() {
	}

	public static int activeCells() {
		return CELLS.size();
	}

	public static void clear() {
		CELLS.clear();
	}

	/** True in the dry season, when lightning can start a wildfire. */
	public static boolean canStart(Climate climate) {
		return climate.season() == Season.SUMMER;
	}

	/** Lights the ground at {@code pos} (the block above the fuel) as the start of a wildfire. */
	public static boolean ignite(ServerLevel level, BlockPos pos) {
		if (CELLS.size() >= MAX_CELLS || !canBurn(level, pos)) {
			return false;
		}

		level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
		CELLS.put(pos.immutable(), 0);
		return true;
	}

	/** True if a fire can stand at {@code pos}: open or brushy, on fuel, and not beside water. */
	public static boolean canBurn(ServerLevel level, BlockPos pos) {
		BlockState here = level.getBlockState(pos);

		if (!(here.isAir() || here.canBeReplaced()) || !here.getFluidState().isEmpty() || here.is(ModBlocks.PUDDLE) || here.is(Blocks.FIRE)) {
			return false;
		}

		if (!level.getBlockState(pos.below()).is(ModBlocks.WILDFIRE_FUEL)) {
			return false;
		}

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			BlockPos side = pos.relative(direction);

			if (!level.getFluidState(side).isEmpty() || !level.getFluidState(side.below()).isEmpty()) {
				return false;
			}
		}

		return true;
	}

	/** Advances every burning cell by one step. Called a couple of times a second. */
	public static void step(ServerLevel level, Climate climate, RandomSource random) {
		if (CELLS.isEmpty()) {
			return;
		}

		List<BlockPos> spread = new ArrayList<>();
		List<BlockPos> finished = new ArrayList<>();
		float heat = climate.event() == WeatherEvent.HEATWAVE ? 1.5f : climate.season() == Season.SUMMER ? 1.0f : 0.3f;
		float push = Math.min(1.0f, 0.25f + climate.windStrength() * 0.35f) * heat;

		for (Map.Entry<BlockPos, Integer> cell : CELLS.entrySet()) {
			BlockPos pos = cell.getKey();

			if (!level.isLoaded(pos) || !level.getBlockState(pos).is(Blocks.FIRE) || (level.isRaining() && level.canSeeSky(pos))) {
				finished.add(pos);
				continue;
			}

			int age = cell.getValue() + 1;
			cell.setValue(age);

			if (random.nextFloat() < push) {
				// Mostly straight downwind, sometimes one block to the side so the front widens.
				int dx = climate.stepX();
				int dz = climate.stepZ();

				if (random.nextFloat() < 0.35f) {
					if (random.nextBoolean()) {
						dx += dz == 0 ? 0 : (random.nextBoolean() ? 1 : -1);
					} else {
						dz += dx == 0 ? 0 : (random.nextBoolean() ? 1 : -1);
					}

					dx = Math.max(-1, Math.min(1, dx));
					dz = Math.max(-1, Math.min(1, dz));
				}

				spread.add(pos.offset(dx, 0, dz));
			}

			if (age >= BURN_STEPS) {
				finished.add(pos);
			}
		}

		for (BlockPos pos : finished) {
			burnOut(level, pos);
		}

		for (BlockPos target : spread) {
			// Fire climbs or drops one block to follow the ground, but a wall stops it.
			for (int dy = 1; dy >= -1; dy--) {
				BlockPos candidate = target.above(dy);

				if (!CELLS.containsKey(candidate) && level.isLoaded(candidate) && !Shelter.blocksWind(level, candidate, level.getBlockState(candidate)) && ignite(level, candidate)) {
					break;
				}
			}
		}
	}

	/** A cell has burned through: the fire goes out and the ground under it is left burned. */
	private static void burnOut(ServerLevel level, BlockPos pos) {
		CELLS.remove(pos);

		if (!level.isLoaded(pos)) {
			return;
		}

		if (level.getBlockState(pos).is(Blocks.FIRE)) {
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}

		BlockState ground = level.getBlockState(pos.below());

		if (ground.is(BlockTags.DIRT) || ground.is(Blocks.GRASS_BLOCK) || ground.is(ModBlocks.LEAF_PILE)) {
			level.setBlockAndUpdate(pos.below(), ModBlocks.BURNED_GROUND.defaultBlockState());
		}
	}
}
