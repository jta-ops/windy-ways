package io.github.jtaops.windyways.client;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;

import io.github.jtaops.windyways.block.CrumblingLeavesBlock;
import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.client.particle.GustParticle;
import io.github.jtaops.windyways.client.particle.LeafParticle;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.SeasonalClimate;
import io.github.jtaops.windyways.climate.Shelter;
import io.github.jtaops.windyways.item.ModItems;
import io.github.jtaops.windyways.particle.ModParticles;

/**
 * Everything the player sees of the weather: leaves and grass changing colour with the season, loose leaves and
 * streaks of wind in the air, and what the two pairs of goggles reveal.
 */
public final class ClientWeather {
	/** Leaf colours for the trees whose colour does not come from the biome. */
	private static final int BIRCH = 0x80A755;
	private static final int SPRUCE = 0x619961;
	private static final int MANGROVE = 0x92C648;
	private static final int CHERRY = 0xF0A6C4;
	private static final int PALE_OAK = 0x8F958A;
	private static final int AZALEA = 0x6E9440;
	private static final int DEFAULT_FOLIAGE = 0x48B518;
	private static final int DEFAULT_GRASS = 0x7CBD6B;
	/** The soot-dark tint that turns a vanilla texture into its charred version. Matches tools/generate_assets.py. */
	public static final int CHARRED = 0x3A3531;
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
		ParticleProviderRegistry.getInstance().register(ModParticles.LEAF, sprites ->
				(type, level, x, y, z, velocityX, velocityY, velocityZ, random) -> new LeafParticle(level, x, y, z, velocityX, velocityY, velocityZ, sprites.get(random), random));
		ParticleProviderRegistry.getInstance().register(ModParticles.GUST, sprites ->
				(type, level, x, y, z, velocityX, velocityY, velocityZ, random) -> new GustParticle(level, x, y, z, velocityX, velocityY, velocityZ, sprites.get(random), random));

		// Vanilla leaves that take a tint, together with their crumbling twins.
		registerLeaves(-1, true, Blocks.OAK_LEAVES, Blocks.JUNGLE_LEAVES, Blocks.ACACIA_LEAVES, Blocks.DARK_OAK_LEAVES);
		registerLeaves(BIRCH, true, Blocks.BIRCH_LEAVES);
		registerLeaves(SPRUCE, true, Blocks.SPRUCE_LEAVES);
		registerLeaves(MANGROVE, true, Blocks.MANGROVE_LEAVES);
		// These vanilla leaves have their colour painted in, so only their crumbling twins are tinted.
		registerLeaves(CHERRY, false, Blocks.CHERRY_LEAVES);
		registerLeaves(PALE_OAK, false, Blocks.PALE_OAK_LEAVES);
		registerLeaves(AZALEA, false, Blocks.AZALEA_LEAVES, Blocks.FLOWERING_AZALEA_LEAVES);

		BlockColorRegistry.register(List.of(tint(DEFAULT_GRASS, (level, pos) -> SeasonColors.grass(level.getBlockTint(pos, BiomeColors.GRASS_COLOR_RESOLVER), climate))),
				Blocks.GRASS_BLOCK, Blocks.SHORT_GRASS, Blocks.FERN);
		// Litter is the colour of the leaves that made it: a mix of fall colours, never green.
		BlockColorRegistry.register(List.of(tint(0xB5722E, (level, pos) -> SeasonColors.litter(pos))), ModBlocks.LEAF_PILE);
		BlockColorRegistry.register(List.of(tint(0x3F76E4, (level, pos) -> 0xFF000000 | level.getBlockTint(pos, BiomeColors.WATER_COLOR_RESOLVER))), ModBlocks.TRICKLE);

		List<Block> charred = new ArrayList<>();
		charred.add(ModBlocks.BURNED_GROUND);
		ModBlocks.charredBlocks().forEach(charred::add);
		BlockColorRegistry.register(List.of(tint(CHARRED, (level, pos) -> 0xFF000000 | CHARRED)), charred.toArray(Block[]::new));
	}

	private interface WorldTint {
		int color(BlockAndTintGetter level, BlockPos pos);
	}

	private static BlockTintSource tint(int fallback, WorldTint inWorld) {
		return new BlockTintSource() {
			@Override
			public int color(BlockState state) {
				return 0xFF000000 | fallback;
			}

			@Override
			public int colorInWorld(BlockState state, BlockAndTintGetter level, BlockPos pos) {
				return inWorld.color(level, pos);
			}
		};
	}

	/** Gives leaves a tint that follows the season. {@code fixed} is -1 for biome colour. */
	private static void registerLeaves(int fixed, boolean tintVanilla, Block... leaves) {
		BlockTintSource source = tint(fixed == -1 ? DEFAULT_FOLIAGE : fixed, (level, pos) ->
				SeasonColors.leaf(fixed == -1 ? level.getBlockTint(pos, BiomeColors.FOLIAGE_COLOR_RESOLVER) : fixed, pos, climate));
		List<Block> blocks = new ArrayList<>();

		for (Block block : leaves) {
			if (tintVanilla) {
				blocks.add(block);
			}

			CrumblingLeavesBlock twin = ModBlocks.crumblingFor(block);

			if (twin != null) {
				blocks.add(twin);
			}
		}

		BlockColorRegistry.register(List.of(source), blocks.toArray(Block[]::new));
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
			showWind(level, player, climate, random, 8);
		} else if (climate.windStrength() > 1.1f) {
			// A strong wind can be seen without goggles: an occasional streak in the open air.
			showWind(level, player, climate, random, climate.windStrength() > 2.0f ? 2 : 1);
		}

		if (ModItems.isWearing(player, ModItems.TEMPERATURE_GOGGLES)) {
			showTemperature(level, player, climate, random);
		}
	}

	/** A few leaves coming off trees that are shedding, and a little snow lifting off open ground in a strong wind. */
	private static void ambient(ClientLevel level, LocalPlayer player, Climate climate, RandomSource random) {
		BlockPos centre = player.blockPosition();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		int tries = Math.min(6, 1 + Math.round(climate.windStrength() * 2.0f));
		double speed = Math.min(0.6, 0.08 + climate.windStrength() * 0.12);

		for (int i = 0; i < tries; i++) {
			int x = centre.getX() + random.nextInt(33) - 16;
			int z = centre.getZ() + random.nextInt(33) - 16;
			int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);

			int y = top - 1 - random.nextInt(6);
			BlockState state = level.getBlockState(cursor.set(x, y, z));
			boolean shedding = state.getBlock() instanceof CrumblingLeavesBlock && !CrumblingLeavesBlock.isBare(state);

			if (shedding && random.nextFloat() < 0.5f && level.getBlockState(cursor.set(x, y - 1, z)).isAir()) {
				level.addParticle(ModParticles.LEAF, x + random.nextDouble(), y - 0.05, z + random.nextDouble(), 0.0, -0.03, 0.0);
			}

			// Spindrift: snow lifted off open ground by a strong wind.
			if (climate.windStrength() > 0.9f && random.nextFloat() < 0.4f && level.getBlockState(cursor.set(x, top - 1, z)).is(Blocks.SNOW)
					&& !Shelter.isSheltered(level, cursor.set(x, top, z), climate)) {
				level.addParticle(ParticleTypes.SNOWFLAKE, x + random.nextDouble(), top + 0.1 + random.nextDouble() * 0.4, z + random.nextDouble(), climate.windX() * speed, 0.01, climate.windZ() * speed);
			}
		}
	}

	/** Streaks of moving air wherever the wind can reach. Behind a wall there are none. */
	private static void showWind(ClientLevel level, LocalPlayer player, Climate climate, RandomSource random, int count) {
		if (climate.windStrength() < 0.05f) {
			return;
		}

		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
		double speed = Math.min(0.8, 0.08 + climate.windStrength() * 0.18);

		for (int i = 0; i < count; i++) {
			double x = player.getX() + random.nextDouble() * 28.0 - 14.0;
			double y = player.getEyeY() + random.nextDouble() * 9.0 - 3.0;
			double z = player.getZ() + random.nextDouble() * 28.0 - 14.0;
			cursor.set(x, y, z);

			if (level.getBlockState(cursor).isAir() && !Shelter.isSheltered(level, cursor, climate)) {
				level.addParticle(ModParticles.GUST, x, y, z, climate.windX() * speed, 0.0, climate.windZ() * speed);
			}
		}
	}

	/** Temperature goggles: coloured motes on the ground, blue where it is freezing through to red where it is hot. */
	private static void showTemperature(ClientLevel level, LocalPlayer player, Climate climate, RandomSource random) {
		BlockPos centre = player.blockPosition();
		BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

		for (int i = 0; i < 10; i++) {
			int x = centre.getX() + random.nextInt(21) - 10;
			int z = centre.getZ() + random.nextInt(21) - 10;
			int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
			int color = SeasonColors.temperature(climate.temperature(level, cursor.set(x, y, z)));
			level.addParticle(new DustParticleOptions(color, 1.4f), x + random.nextDouble(), y + 0.3, z + random.nextDouble(), 0.0, 0.0, 0.0);
		}
	}
}
