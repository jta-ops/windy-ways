package io.github.jtaops.windyways.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.block.TrickleBlock;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.Extreme;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.season.Season;

/**
 * The thaw, the bloom and the dry season. Snow melts where the sun reaches it first and runs off as trickles of
 * water, hollows fill, flowers come up, and in summer small water left in the sun dries away.
 */
public final class MeltSim {
	/** Sky light needed to count as standing in the sun. */
	public static final int SUNLIT = 14;
	/** A pond this small or smaller dries up in summer. A scorching summer takes bigger ones. */
	public static final int SMALL_POND = 20;
	public static final int DROUGHT_POND = 60;

	private static final Block[] SPRING_FLOWERS = {
			Blocks.DANDELION, Blocks.POPPY, Blocks.AZURE_BLUET, Blocks.OXEYE_DAISY, Blocks.CORNFLOWER, Blocks.ALLIUM,
			Blocks.RED_TULIP, Blocks.ORANGE_TULIP, Blocks.WHITE_TULIP, Blocks.PINK_TULIP, Blocks.LILY_OF_THE_VALLEY
	};

	private MeltSim() {
	}

	public static void tick(ServerLevel level, int x, int z, Climate climate, RandomSource random, boolean daytime) {
		int surfaceY = Layers.surfaceY(level, Layers.SNOW, x, z);
		BlockPos surface = new BlockPos(x, surfaceY, z);
		boolean sunlit = daytime && level.getBrightness(LightLayer.SKY, surface) >= SUNLIT;

		if (climate.isThawed(level, surface) && Layers.depth(level, Layers.SNOW, x, z) > 0) {
			// Snow in sunlight melts first, two layers at a time. Snow in shadow stays, and goes eight times slower.
			if (sunlit) {
				melt(level, x, z, random);
				melt(level, x, z, random);
			} else if (random.nextFloat() < 0.25f) {
				melt(level, x, z, random);
			}
		}

		BlockPos ground = new BlockPos(x, Layers.groundY(level, x, z) - 1, z);
		BlockState groundState = level.getBlockState(ground);
		BlockPos above = ground.above();
		BlockState onGround = level.getBlockState(above);
		boolean grassy = groundState.is(Blocks.GRASS_BLOCK) && onGround.isAir();

		if (climate.season() == Season.SPRING) {
			if (climate.event() == WeatherEvent.DOWNPOUR) {
				// Heavy rain: rivers lap onto their banks and water runs across open ground.
				if (IceSim.isOpenWater(level, ground, groundState)) {
					floodBanks(level, ground, random);
				} else if (level.canSeeSky(above) && random.nextFloat() < 0.04f) {
					TrickleBlock.place(level, above, 3);
				}
			}

			if (groundState.is(ModBlocks.BURNED_GROUND) && onGround.isAir() && random.nextFloat() < 0.2f) {
				level.setBlockAndUpdate(ground, Blocks.GRASS_BLOCK.defaultBlockState());
			}

			// The bloom: once the cold has gone, flowers and fresh grass come up on open, sunlit ground.
			if (grassy && sunlit && climate.progress() > 0.15f && climate.isThawed(level, above)) {
				float roll = random.nextFloat();

				if (roll < 0.08f && !flowerNearby(level, above)) {
					level.setBlockAndUpdate(above, SPRING_FLOWERS[random.nextInt(SPRING_FLOWERS.length)].defaultBlockState());
				} else if (roll < 0.14f) {
					level.setBlockAndUpdate(above, Blocks.SHORT_GRASS.defaultBlockState());
				}
			}
		}

		// Fallen leaves rot away once the growing season starts.
		if ((climate.season() == Season.SPRING && random.nextFloat() < 0.5f) || climate.season() == Season.SUMMER) {
			Layers.remove(level, Layers.LEAVES, x, z);
		}

		if (climate.season() == Season.SUMMER && !level.isRaining()) {
			boolean scorching = climate.extreme() == Extreme.SCORCHING_SUMMER;
			boolean hot = scorching || climate.event() == WeatherEvent.HEATWAVE;

			// Water left out in the sun dries away.
			if (sunlit && IceSim.isOpenWater(level, ground, groundState) && random.nextFloat() < (hot ? 0.8f : 0.35f)) {
				dryPond(level, ground, scorching ? DROUGHT_POND : SMALL_POND);
			}

			// In a scorching summer the grass and flowers die back.
			if (scorching && sunlit && isTender(onGround) && random.nextFloat() < 0.3f) {
				level.setBlockAndUpdate(above, random.nextFloat() < 0.12f ? Blocks.DEAD_BUSH.defaultBlockState() : Blocks.AIR.defaultBlockState());
			}
		}
	}

	private static boolean isTender(BlockState state) {
		return state.is(Blocks.SHORT_GRASS) || state.is(Blocks.FERN) || state.is(BlockTags.SMALL_FLOWERS);
	}

	private static boolean flowerNearby(ServerLevel level, BlockPos pos) {
		for (BlockPos near : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 0, 2))) {
			if (level.getBlockState(near).is(BlockTags.SMALL_FLOWERS)) {
				return true;
			}
		}

		return false;
	}

	/** Melts one layer of snow. The last layer either fills a hollow or, sometimes, runs off as a trickle. */
	public static void melt(ServerLevel level, int x, int z, RandomSource random) {
		int depthBefore = Layers.depth(level, Layers.SNOW, x, z);

		if (!Layers.remove(level, Layers.SNOW, x, z) || depthBefore != 1) {
			return;
		}

		BlockPos here = new BlockPos(x, Layers.surfaceY(level, Layers.SNOW, x, z), z);

		if (isHollow(level, here)) {
			// In a hollow the meltwater has nowhere to go and stands as a pond.
			level.setBlockAndUpdate(here, Blocks.WATER.defaultBlockState());
		} else if (random.nextFloat() < 0.35f) {
			TrickleBlock.place(level, here, 3);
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

	/** Spring flood: water at {@code source} laps onto level ground beside it, as trickles that run on and soak away. */
	public static int floodBanks(ServerLevel level, BlockPos source, RandomSource random) {
		int flooded = 0;

		for (Direction direction : Direction.Plane.HORIZONTAL) {
			BlockPos bank = source.relative(direction);

			if (random.nextFloat() < 0.25f && level.getBlockState(bank).isFaceSturdy(level, bank, Direction.UP) && placeOverflow(level, bank.above())) {
				flooded++;
			}
		}

		return flooded;
	}

	/** Flood water is allowed to sit right beside the river it came from. */
	private static boolean placeOverflow(ServerLevel level, BlockPos pos) {
		BlockState trickle = ModBlocks.TRICKLE.defaultBlockState();

		if (!level.getBlockState(pos).isAir() || !trickle.canSurvive(level, pos)) {
			return false;
		}

		level.setBlockAndUpdate(pos, trickle);
		level.scheduleTick(pos, ModBlocks.TRICKLE, 30);
		return true;
	}

	public static boolean dryPond(ServerLevel level, BlockPos pos) {
		return dryPond(level, pos, SMALL_POND);
	}

	/**
	 * Summer drought: a small, shallow pond loses the surface block at {@code pos}. Big bodies of water, anything
	 * more than one block deep and water kept beside farmland are left alone.
	 */
	public static boolean dryPond(ServerLevel level, BlockPos pos, int largest) {
		if (level.getBlockState(pos.below()).is(Blocks.WATER) || !IceSim.touchesShoreOrIce(level, pos)) {
			return false;
		}

		if (pondSize(level, pos, largest + 1) > largest || nearFarmland(level, pos)) {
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
