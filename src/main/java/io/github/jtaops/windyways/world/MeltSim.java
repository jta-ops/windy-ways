package io.github.jtaops.windyways.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.season.Season;

/**
 * The thaw and the dry season. Snow melts where the sun reaches it first, meltwater lies in puddles and fills
 * hollows, rivers spill onto their banks, and in summer the puddles and small ponds dry out.
 */
public final class MeltSim {
	/** Sky light needed to count as standing in the sun. */
	private static final int SUNLIT = 14;
	/** A pond this small or smaller dries up in summer. */
	public static final int SMALL_POND = 20;

	private MeltSim() {
	}

	public static void tick(ServerLevel level, int x, int z, Climate climate, RandomSource random, boolean daytime) {
		int surfaceY = Layers.surfaceY(level, Layers.SNOW, x, z);
		BlockPos surface = new BlockPos(x, surfaceY, z);

		if (climate.isThawed(level, surface)) {
			boolean sunlit = daytime && level.getBrightness(LightLayer.SKY, surface) >= SUNLIT;

			// Snow in sunlight melts first. Snow in shadow stays, and goes four times slower.
			if (Layers.depth(level, Layers.SNOW, x, z) > 0 && (sunlit || random.nextFloat() < 0.25f)) {
				melt(level, x, z, random);
			}
		}

		BlockPos ground = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
		BlockState groundState = level.getBlockState(ground);
		BlockState onGround = level.getBlockState(ground.above());

		if (climate.season() == Season.SPRING) {
			if (IceSim.isOpenWater(level, ground, groundState) && (climate.progress() < 0.7f || climate.event() == WeatherEvent.DOWNPOUR)) {
				floodBanks(level, ground, random);
			} else if (onGround.is(ModBlocks.PUDDLE) && climate.event() == WeatherEvent.DOWNPOUR && random.nextFloat() < 0.5f) {
				floodBanks(level, ground, random);
			}

			if (groundState.is(ModBlocks.BURNED_GROUND) && random.nextFloat() < 0.2f && onGround.isAir()) {
				level.setBlockAndUpdate(ground, Blocks.GRASS_BLOCK.defaultBlockState());
			}

			if (random.nextFloat() < 0.3f) {
				Layers.remove(level, Layers.LEAVES, x, z);
			}
		}

		if (onGround.is(ModBlocks.PUDDLE)) {
			float dry = switch (climate.season()) {
				case SUMMER -> climate.event() == WeatherEvent.HEATWAVE ? 1.0f : 0.6f;
				case FALL -> 0.3f;
				case WINTER -> 1.0f;
				case SPRING -> climate.progress() > 0.8f ? 0.15f : 0.0f;
			};

			if (!level.isRaining() && random.nextFloat() < dry) {
				level.setBlockAndUpdate(ground.above(), Blocks.AIR.defaultBlockState());
			}
		}

		if (climate.season() == Season.SUMMER && !level.isRaining() && IceSim.isOpenWater(level, ground, groundState)) {
			float chance = climate.event() == WeatherEvent.HEATWAVE ? 0.6f : 0.2f;

			if (random.nextFloat() < chance) {
				dryPond(level, ground);
			}
		}
	}

	/** Melts one layer of snow and decides where the water goes. */
	public static void melt(ServerLevel level, int x, int z, RandomSource random) {
		int depthBefore = Layers.depth(level, Layers.SNOW, x, z);

		if (!Layers.remove(level, Layers.SNOW, x, z)) {
			return;
		}

		int surfaceY = Layers.surfaceY(level, Layers.SNOW, x, z);
		BlockPos here = new BlockPos(x, surfaceY, z);

		if (depthBefore == 1) {
			// The last of the snow. In a hollow the meltwater has nowhere to go and stands as a pond.
			if (isHollow(level, here)) {
				level.setBlockAndUpdate(here, Blocks.WATER.defaultBlockState());
			} else {
				placePuddle(level, here);
			}
		} else if (random.nextFloat() < 0.3f) {
			// Meltwater runs off to the lowest ground next to the snow.
			BlockPos lowest = null;

			for (Direction direction : Direction.Plane.HORIZONTAL) {
				int ny = Layers.surfaceY(level, Layers.SNOW, x + direction.getStepX(), z + direction.getStepZ());

				if (ny <= surfaceY && (lowest == null || ny < lowest.getY())) {
					lowest = new BlockPos(x + direction.getStepX(), ny, z + direction.getStepZ());
				}
			}

			if (lowest != null) {
				placePuddle(level, lowest);
			}
		}
	}

	/** True if {@code pos} is an open block walled in on all four sides, so water placed there cannot run away. */
	public static boolean isHollow(ServerLevel level, BlockPos pos) {
		if (!level.getBlockState(pos).isAir() || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)) {
			return false;
		}

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			BlockPos side = pos.relative(direction);
			BlockState state = level.getBlockState(side);

			if (!state.isFaceSturdy(level, side, direction.getOpposite()) && !state.is(Blocks.WATER)) {
				return false;
			}
		}

		return true;
	}

	public static boolean placePuddle(ServerLevel level, BlockPos pos) {
		BlockState puddle = ModBlocks.PUDDLE.defaultBlockState();

		if (level.getBlockState(pos).isAir() && puddle.canSurvive(level, pos) && !level.getBlockState(pos.below()).is(BlockTags.LEAVES)) {
			level.setBlockAndUpdate(pos, puddle);
			return true;
		}

		return false;
	}

	/** Spring flood: water or a puddle at {@code source} spills onto level ground beside it. */
	public static void floodBanks(ServerLevel level, BlockPos source, RandomSource random) {
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			if (random.nextBoolean()) {
				continue;
			}

			// The bank is flooded if its top is level with the water (or the puddle's ground).
			BlockPos bank = source.relative(direction);

			if (level.getBlockState(bank).isFaceSturdy(level, bank, Direction.UP)) {
				placePuddle(level, bank.above());
			}
		}
	}

	/**
	 * Summer drought: a small, shallow pond loses the surface block at {@code pos}. Big bodies of water, anything
	 * more than one block deep and water kept beside farmland are left alone.
	 */
	public static boolean dryPond(ServerLevel level, BlockPos pos) {
		if (level.getBlockState(pos.below()).is(Blocks.WATER) || !IceSim.touchesShoreOrIce(level, pos)) {
			return false;
		}

		if (pondSize(level, pos, SMALL_POND + 1) > SMALL_POND || nearFarmland(level, pos)) {
			return false;
		}

		level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
		return true;
	}

	/** Counts connected surface water blocks, giving up once {@code limit} is reached. */
	public static int pondSize(ServerLevel level, BlockPos start, int limit) {
		java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
		java.util.HashSet<BlockPos> seen = new java.util.HashSet<>();
		queue.add(start);
		seen.add(start);

		while (!queue.isEmpty() && seen.size() < limit) {
			BlockPos pos = queue.poll();

			for (Direction direction : Direction.Plane.HORIZONTAL) {
				BlockPos next = pos.relative(direction);

				if (!seen.contains(next) && level.isLoaded(next) && level.getBlockState(next).is(Blocks.WATER)) {
					seen.add(next);
					queue.add(next);
				}
			}
		}

		return seen.size();
	}

	private static boolean nearFarmland(ServerLevel level, BlockPos pos) {
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-4, 0, -4), pos.offset(4, 0, 4))) {
			if (level.getBlockState(near).is(Blocks.FARMLAND)) {
				return true;
			}
		}

		return false;
	}
}
