package io.github.jtaops.windyways.entity;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.season.Season;
import io.github.jtaops.windyways.world.Layers;

/**
 * Animals follow the seasons. Spring fills the fields with young animals, summer and fall bring their own visitors,
 * and winter is sparse and wild. Cows, pigs, chickens and wolves arrive as the breed that suits the weather: cold
 * breeds in winter, warm breeds in summer. These are extra spawns on top of whatever the biome already has.
 */
public final class SeasonalSpawns {
	private static final int CHECK_RADIUS = 48;

	/**
	 * @param id      entity id
	 * @param variant the breed to spawn, or {@code null} to let the game choose
	 */
	public record Visitor(String id, String variant) {
		static Visitor of(String id) {
			return new Visitor(id, null);
		}
	}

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
	public static List<Visitor> visitors(Season season) {
		return switch (season) {
			case SPRING -> List.of(Visitor.of("sheep"), new Visitor("cow", "temperate"), new Visitor("pig", "temperate"), new Visitor("chicken", "temperate"),
					Visitor.of("rabbit"), Visitor.of("rabbit"), Visitor.of("bee"));
			case SUMMER -> List.of(Visitor.of("horse"), Visitor.of("donkey"), new Visitor("cow", "warm"), new Visitor("pig", "warm"), new Visitor("chicken", "warm"),
					Visitor.of("bee"), Visitor.of("armadillo"));
			case FALL -> List.of(Visitor.of("fox"), Visitor.of("fox"), Visitor.of("rabbit"), new Visitor("pig", "temperate"), Visitor.of("goat"),
					new Visitor("wolf", "woods"));
			case WINTER -> List.of(new Visitor("wolf", "snowy"), new Visitor("wolf", "snowy"), Visitor.of("fox"), Visitor.of("rabbit"),
					new Visitor("cow", "cold"), new Visitor("chicken", "cold"), Visitor.of("polar_bear"));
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
		BlockPos pos = new BlockPos(x, Layers.groundY(level, x, z), z);

		if (!level.isLoaded(pos) || !isGoodGround(level, pos)) {
			return 0;
		}

		List<Visitor> visitors = visitors(climate.season());
		return spawnGroup(level, visitors.get(random.nextInt(visitors.size())), pos, climate.season(), random);
	}

	/**
	 * Spawns a small group the same way the {@code /summon} command does, which is the simplest way to ask for a
	 * particular breed and age. Returns how many animals appeared.
	 */
	public static int spawnGroup(ServerLevel level, Visitor visitor, BlockPos pos, Season season, RandomSource random) {
		int size = season == Season.SPRING ? 2 + random.nextInt(2) : 1 + random.nextInt(2);
		AABB area = new AABB(pos).inflate(3.0);
		int before = level.getEntitiesOfClass(Animal.class, area).size();

		for (int i = 0; i < size; i++) {
			StringBuilder data = new StringBuilder("{");

			if (visitor.variant() != null) {
				data.append("variant:\"minecraft:").append(visitor.variant()).append("\"");
			}

			// Spring is the season of young animals: all but the first of each group is a baby.
			if (season == Season.SPRING && i > 0) {
				data.append(data.length() > 1 ? "," : "").append("Age:-24000");
			}

			data.append("}");
			String command = "summon minecraft:%s %d %d %d %s".formatted(visitor.id(), pos.getX(), pos.getY(), pos.getZ(), data);
			level.getServer().getCommands().performPrefixedCommand(level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput(), command);
		}

		return level.getEntitiesOfClass(Animal.class, area).size() - before;
	}

	private static boolean isGoodGround(ServerLevel level, BlockPos pos) {
		BlockState ground = level.getBlockState(pos.below());
		BlockState here = level.getBlockState(pos);
		return (ground.is(Blocks.GRASS_BLOCK) || ground.is(BlockTags.DIRT) || ground.is(Blocks.SNOW_BLOCK))
				&& here.getFluidState().isEmpty() && here.getCollisionShape(level, pos).isEmpty()
				&& level.getBlockState(pos.above()).isAir();
	}
}
