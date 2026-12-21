package io.github.jtaops.windyways.client;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;

import io.github.jtaops.windyways.block.CrumblingLeavesBlock;
import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.SeasonalClimate;
import io.github.jtaops.windyways.climate.Shelter;
import io.github.jtaops.windyways.item.ModItems;
import io.github.jtaops.windyways.world.LeafSim;

/**
 * Everything the player sees of the weather: leaves and grass changing colour with the season, loose leaves and
 * blown snow in the air, and what the two pairs of goggles reveal.
 */
public final class ClientWeather {
	/** Vanilla's fixed leaf colours for the trees that ignore the biome. */
	private static final int BIRCH = 0x80A755;
	private static final int SPRUCE = 0x619961;
	private static final int MANGROVE = 0x92C648;
	private static final int DEFAULT_FOLIAGE = 0x48B518;
	private static final int DEFAULT_GRASS = 0x7CBD6B;
	/** Redrawing every chunk is costly, so colours are refreshed at most this often. */
	private static final int MIN_REDRAW_TICKS = 200;
	private static final int REDRAW_CHUNKS = 12;

	private static @Nullable Climate climate;
	private static int redrawKey = -1;
	private static int ticksSinceRedraw;

	private ClientWeather() {
	}

	public static @Nullable Climate climate() {
		return climate;
	}

	public static void init() {
		registerLeaves(-1, Blocks.OAK_LEAVES, Blocks.JUNGLE_LEAVES, Blocks.ACACIA_LEAVES, Blocks.DARK_OAK_LEAVES);
		registerLeaves(BIRCH, Blocks.BIRCH_LEAVES);
		registerLeaves(SPRUCE, Blocks.SPRUCE_LEAVES);
		registerLeaves(MANGROVE, Blocks.MANGROVE_LEAVES);

		BlockTintSource grass = new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return 0xFF000000 | DEFAULT_GRASS;
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				return SeasonColors.grass(level.getBlockTint(pos, BiomeColors.GRASS_COLOR_RESOLVER), climate);
			}
		};
		BlockColorRegistry.register(List.of(grass), Blocks.GRASS_BLOCK, Blocks.SHORT_GRASS, Blocks.FERN);
	}

	/** Gives leaves, and their crumbling twins, a tint that follows the season. {@code fixed} is -1 for biome colour. */
	private static void registerLeaves(int fixed, Block... leaves) {
		BlockTintSource tint = new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return 0xFF000000 | (fixed == -1 ? DEFAULT_FOLIAGE : fixed);
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				int base = fixed == -1 ? level.getBlockTint(pos, BiomeColors.FOLIAGE_COLOR_RESOLVER) : fixed;
				return SeasonColors.leaf(base, pos, climate);
			}
		};

		List<Block> blocks = new ArrayList<>(List.of(leaves));

		for (Block block : leaves) {
			CrumblingLeavesBlock twin = ModBlocks.crumblingFor(block);

			if (twin != null) {
				blocks.add(twin);
			}
		}

		BlockColorRegistry.register(List.of(tint), blocks.toArray(Block[]::new));
	}

	public static void tick(Minecraft client) {
		ClientLevel level = client.level;
		LocalPlayer player = client.player;

		if (level == null || player == null) {
			climate = null;
			redrawKey = -1;
			return;
		}

		climate = Climate.of(level);

		if (climate == null) {
			return;
		}

		// On a server the client has to tell biomes about the season itself; in singleplayer the server already has.
		if (!client.hasSingleplayerServer()) {
			SeasonalClimate.set(climate.tempShift());
		}

		ticksSinceRedraw++;
		int key = SeasonColors.redrawKey(climate);

		if (key != redrawKey && (redrawKey == -1 || ticksSinceRedraw >= MIN_REDRAW_TICKS)) {
			if (redrawKey != -1) {
				// Ask for the chunks around the player to be redrawn with the new colours. They rebuild over the
				// next few frames, the same way they do after a biome change.
				int sectionX = player.blockPosition().getX() >> 4;
				int sectionZ = player.blockPosition().getZ() >> 4;
				level.setSectionRangeDirty(sectionX - REDRAW_CHUNKS, level.getMinSectionY(), sectionZ - REDRAW_CHUNKS, sectionX + REDRAW_CHUNKS, level.getMaxSectionY(), sectionZ + REDRAW_CHUNKS);
			}

			redrawKey = key;
			ticksSinceRedraw = 0;
		}

		if (client.isPaused()) {
			return;
		}

		RandomSource random = level.getRandom();
		ambient(level, player, climate, random);

		if (ModItems.isWearing(player, ModItems.WIND_GOGGLES)) {
			showWind(level, player, climate, random);
		}

		if (ModItems.isWearing(player, ModItems.TEMPERATURE_GOGGLES)) {
			showTemperature(level, player, climate, random);
		}
	}

	/** Leaves coming off the trees and snow blowing along the ground, more of both the harder the wind blows. */
	private static void ambient(ClientLevel level, LocalPlayer player, Climate climate, RandomSource random) {
		BlockPos centre = player.blockPosition();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		int tries = Math.min(40, 4 + Math.round(climate.windStrength() * 10.0f));
		double speed = Math.min(0.6, 0.08 + climate.windStrength() * 0.12);

		for (int i = 0; i < tries; i++) {
			int x = centre.getX() + random.nextInt(33) - 16;
			int z = centre.getZ() + random.nextInt(33) - 16;
			int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);

			// Loose leaves from any block that is shedding.
			int y = top - 1 - random.nextInt(6);
			BlockState state = level.getBlockState(cursor.set(x, y, z));
			boolean shedding = state.getBlock() instanceof CrumblingLeavesBlock && !CrumblingLeavesBlock.isBare(state);

			if (shedding && level.getBlockState(cursor.set(x, y - 1, z)).isAir()) {
				level.addParticle(ColorParticleOption.create(ParticleTypes.TINTED_LEAVES, LeafSim.LEAF_COLOR), x + random.nextDouble(), y - 0.05, z + random.nextDouble(), climate.windX() * speed, -0.02, climate.windZ() * speed);
			}

			// Spindrift: snow lifted off open ground by a strong wind.
			cursor.set(x, top, z);

			if (climate.windStrength() > 0.8f && level.getBlockState(cursor.set(x, top - 1, z)).is(Blocks.SNOW) && !Shelter.isSheltered(level, cursor, climate)) {
				level.addParticle(ParticleTypes.SNOWFLAKE, x + random.nextDouble(), top + 0.1 + random.nextDouble() * 0.4, z + random.nextDouble(), climate.windX() * speed, 0.01, climate.windZ() * speed);
			}
		}
	}

	/** Wind goggles: bright streaks ride the wind wherever it can reach. Behind a wall there are none. */
	private static void showWind(ClientLevel level, LocalPlayer player, Climate climate, RandomSource random) {
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		double speed = Math.min(0.9, 0.1 + climate.windStrength() * 0.2);

		for (int i = 0; i < 30; i++) {
			double x = player.getX() + random.nextDouble() * 24.0 - 12.0;
			double y = player.getEyeY() + random.nextDouble() * 8.0 - 3.0;
			double z = player.getZ() + random.nextDouble() * 24.0 - 12.0;
			cursor.set(x, y, z);

			if (level.getBlockState(cursor).isAir() && !Shelter.isSheltered(level, cursor, climate)) {
				level.addParticle(ParticleTypes.END_ROD, x, y, z, climate.windX() * speed, 0.0, climate.windZ() * speed);
			}
		}
	}

	/** Temperature goggles: coloured motes on the ground, blue where it is freezing through to red where it is hot. */
	private static void showTemperature(ClientLevel level, LocalPlayer player, Climate climate, RandomSource random) {
		BlockPos centre = player.blockPosition();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		for (int i = 0; i < 24; i++) {
			int x = centre.getX() + random.nextInt(21) - 10;
			int z = centre.getZ() + random.nextInt(21) - 10;
			int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
			int color = SeasonColors.temperature(climate.temperature(level, cursor.set(x, y, z)));
			level.addParticle(new DustParticleOptions(color, 1.6f), x + random.nextDouble(), y + 0.3, z + random.nextDouble(), 0.0, 0.0, 0.0);
		}
	}
}
