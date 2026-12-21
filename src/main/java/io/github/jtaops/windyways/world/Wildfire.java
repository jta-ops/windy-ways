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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.climate.Shelter;
import io.github.jtaops.windyways.climate.WeatherEvent;

/**
 * Wildfire. Any fire that takes hold on something that burns (lightning, flint and steel, lava, a house alight)
 * becomes a fire front. It runs with the wind across grass, climbs trees, and leaves charred wood and burned ground
 * behind. It stops at water, bare rock, rain or the end of its fuel. How eagerly it spreads depends on the season.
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

	/** How readily fire spreads right now: 1 in an ordinary summer, more in the heat, little in the cold and wet. */
	public static float heat(Climate climate) {
		float season = switch (climate.season()) {
			case SUMMER -> 1.0f;
			case FALL -> 0.6f;
			case SPRING -> 0.35f;
			case WINTER -> 0.15f;
		};

		if (climate.extreme() == Extreme.SCORCHING_SUMMER) {
			season *= 2.0f;
		} else if (climate.event() == WeatherEvent.HEATWAVE) {
			season *= 1.5f;
		}

		return season;
	}

	/** Called whenever a fire block appears in the world, however it was lit. Fire on fuel joins the wildfire. */
	public static void adopt(ServerLevel level, BlockPos pos) {
		if (CELLS.size() < MAX_CELLS && !CELLS.containsKey(pos) && hasFuel(level, pos)) {
			CELLS.put(pos.immutable(), 0);
		}
	}

	/** Lights {@code pos} as part of a wildfire. Returns false if fire cannot stand there. */
	public static boolean ignite(ServerLevel level, BlockPos pos) {
		if (CELLS.size() >= MAX_CELLS || !canBurn(level, pos)) {
			return false;
		}

		level.setBlockAndUpdate(pos, Blocks.FIRE.defaultBlockState());
		CELLS.put(pos.immutable(), 0);
		return true;
	}

	/** Lightning starts fires easily: the strike lights whatever it hit, or the nearest thing beside it that burns. */
	public static boolean strike(ServerLevel level, BlockPos pos) {
		if (ignite(level, pos)) {
			return true;
		}

		for (Direction direction : Direction.values()) {
			if (ignite(level, pos.relative(direction))) {
				return true;
			}
		}

		return false;
	}

	/** True if something that burns is underneath or beside {@code pos}. */
	public static boolean hasFuel(ServerLevel level, BlockPos pos) {
		for (Direction direction : Direction.values()) {
			if (direction != Direction.UP && level.getBlockState(pos.relative(direction)).is(ModBlocks.WILDFIRE_FUEL)) {
				return true;
			}
		}

		return false;
	}

	/** True if a fire can stand at {@code pos}: open or brushy, touching fuel, and not beside water. */
	public static boolean canBurn(ServerLevel level, BlockPos pos) {
		BlockState here = level.getBlockState(pos);

		if (!(here.isAir() || here.canBeReplaced()) || !here.getFluidState().isEmpty() || here.is(ModBlocks.TRICKLE) || here.is(Blocks.FIRE)) {
			return false;
		}

		if (!hasFuel(level, pos)) {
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
		float heat = heat(climate);
		float push = Math.min(1.0f, (0.25f + climate.windStrength() * 0.35f) * heat);

		for (Map.Entry<BlockPos, Integer> cell : CELLS.entrySet()) {
			BlockPos pos = cell.getKey();

			if (!level.isLoaded(pos) || !level.getBlockState(pos).is(BlockTags.FIRE) || (level.isRaining() && level.canSeeSky(pos))) {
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

			// Fire climbs: up a trunk, into the leaves, up a wooden wall.
			if (random.nextFloat() < 0.5f * heat) {
				spread.add(pos.above());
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

	/** A cell has burned through: the fire goes out and everything it was touching is left charred. */
	private static void burnOut(ServerLevel level, BlockPos pos) {
		CELLS.remove(pos);

		if (!level.isLoaded(pos)) {
			return;
		}

		if (level.getBlockState(pos).is(BlockTags.FIRE)) {
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		}

		for (Direction direction : Direction.values()) {
			if (direction != Direction.UP) {
				char_(level, pos.relative(direction));
			}
		}
	}

	/**
	 * Turns one block into what fire leaves of it: logs and planks into their charred forms, grass and dirt into
	 * burned ground, and leaves and litter into nothing.
	 */
	public static boolean char_(ServerLevel level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		Block charred = ModBlocks.charredFor(state.getBlock());

		if (charred != null) {
			BlockState burned = charred.defaultBlockState();

			if (state.hasProperty(RotatedPillarBlock.AXIS) && burned.hasProperty(RotatedPillarBlock.AXIS)) {
				burned = burned.setValue(RotatedPillarBlock.AXIS, state.getValue(RotatedPillarBlock.AXIS));
			}

			level.setBlockAndUpdate(pos, burned);
			return true;
		}

		if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.PODZOL) || state.is(Blocks.ROOTED_DIRT) || state.is(Blocks.MOSS_BLOCK)) {
			level.setBlockAndUpdate(pos, ModBlocks.BURNED_GROUND.defaultBlockState());
			return true;
		}

		if (Shelter.isLeafy(state) || state.is(ModBlocks.LEAF_PILE)) {
			level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
			return true;
		}

		return false;
	}
}
