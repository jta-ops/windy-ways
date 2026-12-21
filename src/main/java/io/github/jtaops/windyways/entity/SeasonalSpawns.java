package io.github.jtaops.windyways.entity;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.season.Season;

/**
 * Animals follow the seasons. Spring fills the fields with young animals, summer and fall bring their own visitors,
 * and winter is sparse and wild. These are extra spawns on top of whatever the biome already has.
 */
public final class SeasonalSpawns {
	private static final int CHECK_RADIUS = 48;

	private SeasonalSpawns() {
	}

	/** How many animals may be around a player before seasonal spawning stops. Spring is the busiest. */
	public static int cap(Season season) {
		return switch (season) {
			case SPRING -> 16;
			case SUMMER -> 12;
			case FALL -> 10;
			case WINTER -> 6;
		};
	}

	/** The animals a season brings. Repeats make a kind more common. */
	public static List<EntityType<? extends Animal>> visitors(Season season) {
		return switch (season) {
			case SPRING -> List.of(EntityTypes.SHEEP, EntityTypes.COW, EntityTypes.PIG, EntityTypes.CHICKEN, EntityTypes.RABBIT, EntityTypes.RABBIT, EntityTypes.BEE);
			case SUMMER -> List.of(EntityTypes.HORSE, EntityTypes.DONKEY, EntityTypes.COW, EntityTypes.SHEEP, EntityTypes.BEE, EntityTypes.CHICKEN);
			case FALL -> List.of(EntityTypes.FOX, EntityTypes.FOX, EntityTypes.RABBIT, EntityTypes.PIG, EntityTypes.CHICKEN, EntityTypes.GOAT);
			case WINTER -> List.of(EntityTypes.WOLF, EntityTypes.WOLF, EntityTypes.FOX, EntityTypes.RABBIT, EntityTypes.POLAR_BEAR);
		};
	}

	/** Called every so often for each player. Spawns at most one small group. */
	public static int tick(ServerLevel level, ServerPlayer player, Climate climate, RandomSource random) {
		AABB area = player.getBoundingBox().inflate(CHECK_RADIUS, 32, CHECK_RADIUS);

		if (level.getEntitiesOfClass(Animal.class, area).size() >= cap(climate.season())) {
			return 0;
		}

		// Out of sight: 24 to 48 blocks away.
		double angle = random.nextDouble() * Math.PI * 2.0;
		int distance = 24 + random.nextInt(24);
		int x = player.blockPosition().getX() + (int) (Math.cos(angle) * distance);
		int z = player.blockPosition().getZ() + (int) (Math.sin(angle) * distance);
		BlockPos pos = new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);

		if (!level.isLoaded(pos) || !isGoodGround(level, pos)) {
			return 0;
		}

		List<EntityType<? extends Animal>> visitors = visitors(climate.season());
		return spawnGroup(level, visitors.get(random.nextInt(visitors.size())), pos, climate.season(), random);
	}

	public static int spawnGroup(ServerLevel level, EntityType<? extends Animal> type, BlockPos pos, Season season, RandomSource random) {
		int size = season == Season.SPRING ? 2 + random.nextInt(2) : 1 + random.nextInt(2);
		int spawned = 0;

		for (int i = 0; i < size; i++) {
			Entity entity = type.spawn(level, pos, EntitySpawnReason.NATURAL);

			if (entity == null) {
				continue;
			}

			// Spring is the season of young animals: all but the first of each group is a baby.
			if (season == Season.SPRING && i > 0 && entity instanceof AgeableMob young) {
				young.setBaby(true);
			}

			spawned++;
		}

		return spawned;
	}

	private static boolean isGoodGround(ServerLevel level, BlockPos pos) {
		BlockState ground = level.getBlockState(pos.below());
		BlockState here = level.getBlockState(pos);
		return (ground.is(Blocks.GRASS_BLOCK) || ground.is(BlockTags.DIRT) || ground.is(Blocks.SNOW_BLOCK))
				&& here.getFluidState().isEmpty() && here.getCollisionShape(level, pos).isEmpty()
				&& level.getBlockState(pos.above()).isAir();
	}
}
