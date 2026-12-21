package io.github.jtaops.windyways.test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import io.github.jtaops.windyways.block.CrumblingLeavesBlock;
import io.github.jtaops.windyways.block.LeafPileBlock;
import io.github.jtaops.windyways.block.ModBlocks;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.SeasonalClimate;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.entity.SeasonalSpawns;
import io.github.jtaops.windyways.season.Season;
import io.github.jtaops.windyways.season.SeasonClock;
import io.github.jtaops.windyways.settings.WindySettings;
import io.github.jtaops.windyways.world.Growth;
import io.github.jtaops.windyways.world.IceSim;
import io.github.jtaops.windyways.world.Layers;
import io.github.jtaops.windyways.world.LeafSim;
import io.github.jtaops.windyways.world.MeltSim;
import io.github.jtaops.windyways.world.SnowSim;
import io.github.jtaops.windyways.world.Wildfire;
import io.github.jtaops.windyways.world.WorldSim;

/**
 * Each test builds a small scene in a 16×10×16 arena and runs one weather rule on it with a hand-made climate, so
 * the rules are checked without waiting for real seasons. The wind blows towards +X in every scene.
 */
public class WeatherTests {
	private static final String ARENA = "windyways-test:arena";

	private static Climate wind(Season season, float progress, WeatherEvent event, float strength) {
		return Climate.fixed(season, progress, event, 1.0f, 0.0f, strength);
	}

	private static final Climate MIDWINTER = wind(Season.WINTER, 0.5f, WeatherEvent.NONE, 1.5f);
	private static final Climate LATE_FALL = wind(Season.FALL, 1.0f, WeatherEvent.NONE, 1.5f);
	private static final Climate LATE_SPRING = wind(Season.SPRING, 1.0f, WeatherEvent.NONE, 1.0f);
	private static final Climate MIDSUMMER = wind(Season.SUMMER, 0.5f, WeatherEvent.NONE, 2.0f);
	private static final Climate SUMMER_STORM = wind(Season.SUMMER, 0.5f, WeatherEvent.WINDSTORM, 2.6f);

	// ------------------------------------------------------------ scene helpers

	private static void floor(GameTestHelper helper, Block block) {
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				helper.setBlock(new BlockPos(x, 0, z), block);
			}
		}
	}

	/** A wall across the arena at {@code x}, from just above the floor up to {@code top}. */
	private static void wall(GameTestHelper helper, int x, int top) {
		for (int z = 0; z < 16; z++) {
			for (int y = 1; y <= top; y++) {
				helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
			}
		}
	}

	private static BlockPos abs(GameTestHelper helper, int x, int y, int z) {
		return helper.absolutePos(new BlockPos(x, y, z));
	}

	private static BlockState at(GameTestHelper helper, int x, int y, int z) {
		return helper.getLevel().getBlockState(abs(helper, x, y, z));
	}

	private static int snow(GameTestHelper helper, int x, int z) {
		BlockPos pos = abs(helper, x, 0, z);
		return Layers.depth(helper.getLevel(), Layers.SNOW, pos.getX(), pos.getZ());
	}

	private static int leaves(GameTestHelper helper, int x, int z) {
		BlockPos pos = abs(helper, x, 0, z);
		return Layers.depth(helper.getLevel(), Layers.LEAVES, pos.getX(), pos.getZ());
	}

	private static void pileSnow(GameTestHelper helper, int x, int z, int layers) {
		BlockPos pos = abs(helper, x, 0, z);

		for (int i = 0; i < layers; i++) {
			helper.assertTrue(Layers.add(helper.getLevel(), Layers.SNOW, pos.getX(), pos.getZ()), "Snow should be able to pile up here");
		}
	}

	/** The test world is void, where it never rains. Scenes that need weather turn their arena into plains first. */
	private static void requireSeasonalBiome(GameTestHelper helper) {
		BlockPos from = abs(helper, 0, 0, 0);
		BlockPos to = abs(helper, 15, 9, 15);
		var server = helper.getLevel().getServer();
		server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(),
				"fillbiome %d %d %d %d %d %d minecraft:plains".formatted(from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ()));
		helper.assertTrue(Climate.isSeasonal(helper.getLevel(), abs(helper, 8, 1, 8)), "The test world must use a temperate biome with rain");
	}

	// ------------------------------------------------------------------- pure rules

	@GameTest
	public void eventsHappenAboutOneDayInTen(GameTestHelper helper) {
		SeasonClock clock = SeasonClock.ofDays(0L, 12);
		int events = 0;
		int days = 20000;

		for (int day = 0; day < days; day++) {
			long time = day * SeasonClock.TICKS_PER_DAY + 100L;
			WeatherEvent event = Climate.eventAt(clock, time);

			if (event != WeatherEvent.NONE) {
				events++;

				Season season = clock.season(time);
				helper.assertTrue(season == Season.WINTER || event != WeatherEvent.BLIZZARD, "Blizzards only happen in winter");
				helper.assertTrue(season == Season.SUMMER || (event != WeatherEvent.HEATWAVE && event != WeatherEvent.DRY_LIGHTNING), "Heat events only happen in summer");
			}
		}

		float rate = events / (float) days;
		helper.assertTrue(rate > 0.08f && rate < 0.12f, "About 10% of days should have an event, got " + rate);

		Climate calm = Climate.at(clock, 100L, new WindySettings(0.0f, 1.0f));
		helper.assertTrue(calm.windStrength() == 0.0f, "Wind strength 0 in settings means no wind");
		helper.succeed();
	}

	@GameTest
	public void heightAndSeasonSetTemperature(GameTestHelper helper) {
		Climate summer = wind(Season.SUMMER, 0.5f, WeatherEvent.NONE, 1.0f);
		Climate winter = MIDWINTER;

		helper.assertTrue(summer.temperature(0.8f, 70) > summer.temperature(0.8f, 200), "Mountains are colder than valleys");
		helper.assertTrue(winter.temperature(0.8f, 70) < Climate.FREEZING, "Plains freeze in midwinter");
		helper.assertTrue(summer.temperature(0.8f, 70) >= Climate.FREEZING, "Plains are warm in summer");

		helper.assertTrue(Growth.byTemperature(winter.temperature(0.8f, 70)) == 0.0f, "Nothing grows on frozen ground");
		helper.assertTrue(Growth.byTemperature(summer.temperature(0.8f, 70)) > Growth.byTemperature(summer.temperature(0.8f, 260)), "A valley farm outgrows a mountaintop one");

		Climate earlyFall = wind(Season.FALL, 0.2f, WeatherEvent.NONE, 1.0f);
		helper.assertTrue(earlyFall.leafTurn(162) > 0.5f, "Mountaintop leaves turn early in fall");
		helper.assertTrue(earlyFall.leafTurn(62) == 0.0f, "Sea-level leaves are still green early in fall");
		helper.assertTrue(LATE_FALL.leafTurn(62) == 1.0f, "Every leaf has turned by the end of fall");

		helper.assertTrue(LeafPileBlock.fallDamageMultiplier(1) > 0.5f, "A thin leaf pile barely softens a fall");
		helper.assertTrue(LeafPileBlock.fallDamageMultiplier(6) == 0.0f, "A deep leaf pile breaks a fall completely");
		helper.succeed();
	}

	// ------------------------------------------------------------------------ winter

	@GameTest(structure = ARENA, skyAccess = true)
	public void snowStacksAndWinterMakesItSnow(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);
		requireSeasonalBiome(helper);
		BlockPos pos = abs(helper, 5, 0, 5);

		for (int i = 0; i < 12; i++) {
			SnowSim.snowOn(level, pos.getX(), pos.getZ());
		}

		helper.assertTrue(snow(helper, 5, 5) == 12, "Twelve snowfalls should stack twelve layers, got " + snow(helper, 5, 5));
		helper.assertTrue(at(helper, 5, 2, 5).is(Blocks.SNOW), "Deep snow should spill into a second block");

		for (int i = 0; i < 20; i++) {
			SnowSim.snowOn(level, pos.getX(), pos.getZ());
		}

		helper.assertTrue(snow(helper, 5, 5) == SnowSim.MAX_FALL_DEPTH, "Snowfall alone stops at two blocks deep");

		SeasonalClimate.set(MIDWINTER.tempShift());
		boolean winterSnow = SeasonalClimate.snowsAt(level, pos.above(2));
		SeasonalClimate.set(MIDSUMMER.tempShift());
		boolean summerSnow = SeasonalClimate.snowsAt(level, pos.above(2));
		helper.assertTrue(winterSnow, "In winter the game should treat a temperate biome as cold enough to snow");
		helper.assertTrue(!summerSnow, "In summer it should rain, not snow");
		helper.succeed();
	}

	@GameTest(structure = ARENA, skyAccess = true, maxTicks = 100)
	public void torchesKeepSnowAway(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);
		requireSeasonalBiome(helper);
		// Two layers: deep enough to see, shallow enough not to slide.
		pileSnow(helper, 5, 5, 2);
		pileSnow(helper, 12, 12, 2);
		helper.setBlock(new BlockPos(6, 1, 5), Blocks.GLOWSTONE);

		// Light takes a moment to spread.
		helper.runAfterDelay(20, () -> {
			BlockPos lit = abs(helper, 5, 0, 5);
			BlockPos dark = abs(helper, 12, 0, 12);
			Climate calmWinter = wind(Season.WINTER, 0.5f, WeatherEvent.NONE, 0.0f);

			for (int i = 0; i < 3; i++) {
				SnowSim.tick(level, lit.getX(), lit.getZ(), calmWinter, level.getRandom());
				SnowSim.tick(level, dark.getX(), dark.getZ(), calmWinter, level.getRandom());
			}

			helper.assertTrue(snow(helper, 5, 5) == 0, "Snow beside a light should melt away");
			helper.assertTrue(snow(helper, 12, 12) == 2, "Snow away from the light should stay, got " + snow(helper, 12, 12));
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, skyAccess = true)
	public void flatRoofBreaksAtEightLayers(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);
		helper.setBlock(new BlockPos(4, 4, 4), Blocks.OAK_PLANKS);
		helper.setBlock(new BlockPos(10, 4, 10), Blocks.STONE);
		BlockPos wood = abs(helper, 4, 0, 4);
		BlockPos stone = abs(helper, 10, 0, 10);

		for (int i = 0; i < 7; i++) {
			SnowSim.snowOn(level, wood.getX(), wood.getZ());
			SnowSim.snowOn(level, stone.getX(), stone.getZ());
		}

		helper.assertTrue(at(helper, 4, 4, 4).is(Blocks.OAK_PLANKS), "Seven layers should not break a roof");

		SnowSim.snowOn(level, wood.getX(), wood.getZ());
		SnowSim.snowOn(level, stone.getX(), stone.getZ());

		helper.assertTrue(at(helper, 4, 4, 4).isAir(), "The eighth layer should break a plank roof");
		helper.assertTrue(at(helper, 4, 1, 4).is(Blocks.SNOW), "The snow should come down with the roof");
		helper.assertTrue(at(helper, 10, 4, 10).is(Blocks.STONE), "A stone roof should hold");
		helper.succeed();
	}

	@GameTest(structure = ARENA, skyAccess = true)
	public void steepRoofDumpsSnowAtTheDoor(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);
		// Stairs climbing towards +X, so snow slides off towards -X.
		BlockState stairs = Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST);
		helper.setBlock(new BlockPos(6, 3, 5), stairs);
		helper.setBlock(new BlockPos(5, 2, 5), stairs);
		BlockPos top = abs(helper, 6, 0, 5);

		for (int i = 0; i < 3; i++) {
			SnowSim.snowOn(level, top.getX(), top.getZ());
		}

		helper.assertTrue(at(helper, 6, 4, 5).isAir() && at(helper, 5, 3, 5).isAir(), "No snow should rest on the stairs");
		helper.assertTrue(snow(helper, 4, 5) == 3, "The snow should land at the foot of the roof, got " + snow(helper, 4, 5));
		helper.succeed();
	}

	@GameTest(structure = ARENA, skyAccess = true)
	public void avalancheSlidesAndTreesHoldIt(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);
		pileSnow(helper, 8, 8, 8);
		BlockPos peak = abs(helper, 8, 0, 8);

		int moved = SnowSim.avalanche(level, peak.getX(), peak.getZ());
		helper.assertTrue(moved > 0, "A tall pile on flat ground should slide");
		helper.assertTrue(snow(helper, 8, 8) < 8, "The pile should be lower after sliding");
		int around = snow(helper, 7, 8) + snow(helper, 9, 8) + snow(helper, 8, 7) + snow(helper, 8, 9);
		helper.assertTrue(around > 0, "The snow should end up on the columns beside it");

		pileSnow(helper, 2, 2, 8);
		helper.setBlock(new BlockPos(3, 1, 2), Blocks.OAK_LOG);
		BlockPos held = abs(helper, 2, 0, 2);
		helper.assertTrue(SnowSim.avalanche(level, held.getX(), held.getZ()) == 0, "Snow beside a tree should not slide");
		helper.assertTrue(snow(helper, 2, 2) == 8, "The held pile should be untouched");
		helper.succeed();
	}

	@GameTest(structure = ARENA, skyAccess = true)
	public void windPilesSnowAgainstAndBehindWalls(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);

		for (int z = 5; z < 16; z++) {
			for (int y = 1; y <= 4; y++) {
				helper.setBlock(new BlockPos(10, y, z), Blocks.STONE);
			}
		}

		pileSnow(helper, 5, 7, 2);
		BlockPos open = abs(helper, 5, 0, 7);

		BlockPos landed = Layers.drift(level, Layers.SNOW, open.getX(), open.getZ(), MIDWINTER);
		helper.assertTrue(landed != null, "Wind should strip snow from open ground");
		helper.assertTrue(snow(helper, 5, 7) == 1, "One layer should have left the open ground");
		helper.assertTrue(snow(helper, 9, 7) == 1, "The snow should stop against the wall's windward face");
		helper.assertTrue(snow(helper, 11, 7) == 0 && snow(helper, 10, 7) == 0, "Snow must not pass through or over a tall wall");

		pileSnow(helper, 12, 7, 2);
		BlockPos lee = abs(helper, 12, 0, 7);
		helper.assertTrue(Layers.drift(level, Layers.SNOW, lee.getX(), lee.getZ(), MIDWINTER) == null, "Snow sheltered behind the wall should stay put");

		// A low wall: snow blows over the top and drops in the still air right behind it.
		helper.setBlock(new BlockPos(8, 1, 2), Blocks.STONE);
		pileSnow(helper, 6, 2, 3);
		BlockPos low = abs(helper, 6, 0, 2);
		BlockPos behind = Layers.drift(level, Layers.SNOW, low.getX(), low.getZ(), MIDWINTER);
		helper.assertTrue(behind != null, "Snow should blow over a low wall");
		helper.assertTrue(snow(helper, 9, 2) == 1, "The drift should form just behind the low wall, got " + snow(helper, 9, 2));
		helper.assertTrue(snow(helper, 10, 2) == 0, "The drift should not carry on past the wall's wind shadow");
		helper.succeed();
	}

	@GameTest(structure = ARENA, skyAccess = true)
	public void lakesFreezeFromTheShoreIn(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);
		requireSeasonalBiome(helper);

		// A 7×7 pond set into a stone slab.
		for (int x = 0; x < 16; x++) {
			for (int z = 0; z < 16; z++) {
				boolean pond = x >= 4 && x <= 10 && z >= 4 && z <= 10;
				helper.setBlock(new BlockPos(x, 1, z), pond ? Blocks.WATER : Blocks.STONE);
			}
		}

		BlockPos middle = abs(helper, 7, 1, 7);
		BlockPos shore = abs(helper, 4, 1, 7);
		BlockPos next = abs(helper, 5, 1, 7);

		IceSim.tick(level, middle.getX(), middle.getZ(), MIDWINTER, level.getRandom());
		helper.assertTrue(level.getBlockState(middle).is(Blocks.WATER), "The middle of the lake should not freeze first");

		IceSim.tick(level, shore.getX(), shore.getZ(), MIDWINTER, level.getRandom());
		helper.assertTrue(level.getBlockState(shore).is(ModBlocks.THIN_ICE), "Water at the shore should freeze to thin ice");

		IceSim.tick(level, next.getX(), next.getZ(), MIDWINTER, level.getRandom());
		helper.assertTrue(level.getBlockState(next).is(ModBlocks.THIN_ICE), "Ice should grow out from ice that has formed");

		for (int i = 0; i < 200 && !level.getBlockState(shore).is(Blocks.ICE); i++) {
			IceSim.tick(level, shore.getX(), shore.getZ(), MIDWINTER, level.getRandom());
		}

		helper.assertTrue(level.getBlockState(shore).is(Blocks.ICE), "Thin ice should thicken into ice in the cold");

		for (int i = 0; i < 200 && !level.getBlockState(shore).is(Blocks.WATER); i++) {
			IceSim.tick(level, shore.getX(), shore.getZ(), LATE_SPRING, level.getRandom());
		}

		helper.assertTrue(level.getBlockState(shore).is(Blocks.WATER), "Ice should melt back to water in the thaw");
		helper.succeed();
	}

	// ------------------------------------------------------------------------ spring

	@GameTest(structure = ARENA, skyAccess = true)
	public void meltwaterMakesPuddlesAndPonds(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);

		pileSnow(helper, 12, 12, 1);
		BlockPos flat = abs(helper, 12, 0, 12);
		MeltSim.melt(level, flat.getX(), flat.getZ(), level.getRandom());
		helper.assertTrue(snow(helper, 12, 12) == 0, "The snow should have melted");
		helper.assertTrue(at(helper, 12, 1, 12).is(ModBlocks.PUDDLE), "The last layer on flat ground should leave a puddle");

		// A one-block hollow.
		for (Direction direction : Direction.Plane.HORIZONTAL) {
			helper.setBlock(new BlockPos(5, 1, 5).relative(direction), Blocks.STONE);
		}

		pileSnow(helper, 5, 5, 1);
		BlockPos hollow = abs(helper, 5, 0, 5);
		MeltSim.melt(level, hollow.getX(), hollow.getZ(), level.getRandom());
		helper.assertTrue(at(helper, 5, 1, 5).is(Blocks.WATER), "Snow melting in a hollow should leave a pond");

		helper.assertTrue(MeltSim.dryPond(level, abs(helper, 5, 1, 5)), "A small pond should dry up in summer");
		helper.assertTrue(at(helper, 5, 1, 5).isAir(), "The dried pond should be empty");

		// A river one block wide, level with its banks.
		for (int x = 0; x < 16; x++) {
			helper.setBlock(new BlockPos(x, 0, 9), Blocks.WATER);
		}

		for (int i = 0; i < 40; i++) {
			MeltSim.floodBanks(level, abs(helper, 8, 0, 9), level.getRandom());
		}

		helper.assertTrue(at(helper, 8, 1, 8).is(ModBlocks.PUDDLE) && at(helper, 8, 1, 10).is(ModBlocks.PUDDLE), "A river in flood should spill onto both banks");
		helper.succeed();
	}

	// -------------------------------------------------------------------------- fall

	@GameTest(structure = ARENA, skyAccess = true)
	public void leavesCrumbleWindwardFirstAndPileAtTheWall(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);
		wall(helper, 11, 6);
		BlockState oak = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
		helper.setBlock(new BlockPos(6, 4, 6), oak);
		helper.setBlock(new BlockPos(6, 4, 5), Blocks.OAK_LOG);
		helper.setBlock(new BlockPos(13, 4, 6), oak);
		helper.setBlock(new BlockPos(6, 4, 12), oak.setValue(LeavesBlock.PERSISTENT, true));
		BlockPos exposed = abs(helper, 6, 4, 6);
		BlockPos sheltered = abs(helper, 13, 4, 6);
		BlockPos placed = abs(helper, 6, 4, 12);

		LeafSim.tick(level, exposed.getX(), exposed.getZ(), LATE_FALL, level.getRandom());
		BlockState first = level.getBlockState(exposed);
		helper.assertTrue(first.getBlock() == ModBlocks.crumblingFor(Blocks.OAK_LEAVES), "Leaves the wind hits should start to crumble");
		helper.assertTrue(first.getValue(CrumblingLeavesBlock.DISTANCE) == 1, "The crumbling block should keep the leaves' distance from the trunk");
		helper.assertTrue(leaves(helper, 10, 6) == 1, "The loose leaves should pile up against the wall, got " + leaves(helper, 10, 6));

		for (int i = 0; i < 200 && !CrumblingLeavesBlock.isBare(level.getBlockState(exposed)); i++) {
			LeafSim.tick(level, exposed.getX(), exposed.getZ(), LATE_FALL, level.getRandom());
		}

		helper.assertTrue(CrumblingLeavesBlock.isBare(level.getBlockState(exposed)), "The block should crumble down to bare branches, got " + level.getBlockState(exposed));
		helper.assertTrue(leaves(helper, 10, 6) == 4, "Each stage should add to the pile at the wall, got " + leaves(helper, 10, 6));

		for (int x = 11; x < 16; x++) {
			helper.assertTrue(leaves(helper, x, 6) == 0, "No leaves may pass through or around the wall");
		}

		// A summer windstorm tears at trees too, but only where the wind reaches.
		for (int i = 0; i < 40; i++) {
			LeafSim.tick(level, sheltered.getX(), sheltered.getZ(), SUMMER_STORM, level.getRandom());
			LeafSim.tick(level, placed.getX(), placed.getZ(), LATE_FALL, level.getRandom());
		}

		helper.assertTrue(level.getBlockState(sheltered).is(Blocks.OAK_LEAVES), "Leaves behind a wall are out of the wind and should be untouched");
		helper.assertTrue(level.getBlockState(placed).is(Blocks.OAK_LEAVES), "Leaves placed by a player should never crumble");

		for (int i = 0; i < 400 && !level.getBlockState(exposed).is(Blocks.OAK_LEAVES); i++) {
			LeafSim.tick(level, exposed.getX(), exposed.getZ(), LATE_SPRING, level.getRandom());
		}

		helper.assertTrue(level.getBlockState(exposed).is(Blocks.OAK_LEAVES), "Bare branches should grow back into leaves in spring");

		// Cut the tree down and the crumbling block, like any leaves, has nothing to hang on to.
		LeafSim.tick(level, exposed.getX(), exposed.getZ(), LATE_FALL, level.getRandom());
		helper.assertTrue(level.getBlockState(exposed).getBlock() instanceof CrumblingLeavesBlock, "Leaves should start crumbling again in fall");
		helper.setBlock(new BlockPos(6, 4, 5), Blocks.AIR);
		LeafSim.tick(level, exposed.getX(), exposed.getZ(), LATE_FALL, level.getRandom());
		helper.assertTrue(level.getBlockState(exposed).isAir(), "Crumbling leaves with no tree left should fall apart");

		for (Block leavesBlock : ModBlocks.leavesWithCrumblingTwin()) {
			helper.assertTrue(ModBlocks.crumblingFor(leavesBlock).leaves() == leavesBlock, "Every kind of leaves needs its own crumbling block");
		}

		helper.succeed();
	}

	@GameTest(structure = ARENA, skyAccess = true)
	public void windstormFlattensExposedGrass(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.GRASS_BLOCK);
		wall(helper, 10, 3);
		helper.setBlock(new BlockPos(6, 1, 5), Blocks.SHORT_GRASS);
		helper.setBlock(new BlockPos(12, 1, 5), Blocks.SHORT_GRASS);
		BlockPos open = abs(helper, 6, 1, 5);
		BlockPos lee = abs(helper, 12, 1, 5);

		for (int i = 0; i < 60; i++) {
			WorldSim.flattenGrass(level, open.getX(), open.getZ(), SUMMER_STORM, level.getRandom());
			WorldSim.flattenGrass(level, lee.getX(), lee.getZ(), SUMMER_STORM, level.getRandom());
		}

		helper.assertTrue(level.getBlockState(open).isAir(), "A windstorm should tear up grass in the open, got " + level.getBlockState(open));
		helper.assertTrue(level.getBlockState(lee).is(Blocks.SHORT_GRASS), "Grass behind a wall should survive");
		helper.succeed();
	}

	// ------------------------------------------------------------------------ summer

	@GameTest(structure = ARENA, skyAccess = true)
	public void wildfireRunsDownwindAndStopsAtWater(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.STONE);

		// A strip of grass along the wind, cut by water at x = 10.
		for (int x = 1; x < 15; x++) {
			helper.setBlock(new BlockPos(x, 0, 8), x == 10 ? Blocks.WATER : Blocks.GRASS_BLOCK);
		}

		Wildfire.clear();
		helper.assertTrue(Wildfire.ignite(level, abs(helper, 2, 1, 8)), "Dry grass should catch");
		helper.assertTrue(!Wildfire.ignite(level, abs(helper, 2, 1, 4)), "Bare stone should not catch");

		boolean reachedMiddle = false;

		for (int step = 0; step < 200 && Wildfire.activeCells() > 0; step++) {
			Wildfire.step(level, MIDSUMMER, level.getRandom());
			reachedMiddle |= at(helper, 6, 1, 8).is(Blocks.FIRE);

			for (int x = 9; x < 16; x++) {
				helper.assertTrue(!at(helper, x, 1, 8).is(Blocks.FIRE), "Fire must not cross or reach the water");
			}

			helper.assertTrue(!at(helper, 1, 1, 8).is(Blocks.FIRE), "Fire should not run upwind");
		}

		helper.assertTrue(reachedMiddle, "The fire should have run downwind along the grass");
		helper.assertTrue(Wildfire.activeCells() == 0, "The fire should burn itself out");
		helper.assertTrue(at(helper, 4, 0, 8).is(ModBlocks.BURNED_GROUND), "Burned ground should be left behind");
		helper.assertTrue(at(helper, 12, 0, 8).is(Blocks.GRASS_BLOCK), "Grass past the water should be untouched");

		BlockState sapling = Blocks.OAK_SAPLING.defaultBlockState();
		helper.setBlock(new BlockPos(4, 1, 8), sapling);
		helper.setBlock(new BlockPos(12, 1, 8), sapling);
		Climate spring = wind(Season.SPRING, 0.9f, WeatherEvent.NONE, 1.0f);
		float burned = Growth.factor(level, abs(helper, 4, 1, 8), sapling, spring);
		float normal = Growth.factor(level, abs(helper, 12, 1, 8), sapling, spring);
		helper.assertTrue(burned > normal * 3.0f, "Trees should grow fastest on burned ground");
		helper.assertTrue(Growth.factor(level, abs(helper, 12, 1, 8), sapling, MIDWINTER) == 0.0f, "Nothing grows in winter");
		helper.succeed();
	}

	// ----------------------------------------------------------------------- animals

	@GameTest(structure = ARENA, skyAccess = true)
	public void springBringsYoungAnimals(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		floor(helper, Blocks.GRASS_BLOCK);
		BlockPos pos = abs(helper, 8, 1, 8);

		int spawned = SeasonalSpawns.spawnGroup(level, EntityTypes.SHEEP, pos, Season.SPRING, level.getRandom());
		helper.assertTrue(spawned >= 2, "Spring should bring a small group");

		long babies = level.getEntitiesOfClass(Animal.class, new AABB(pos).inflate(6.0)).stream().filter(AgeableMob::isBaby).count();
		helper.assertTrue(babies >= 1, "A spring group should include young animals");
		helper.assertTrue(SeasonalSpawns.cap(Season.SPRING) > SeasonalSpawns.cap(Season.WINTER), "Spring should be busier than winter");
		helper.assertTrue(!SeasonalSpawns.visitors(Season.WINTER).equals(SeasonalSpawns.visitors(Season.SUMMER)), "Different seasons bring different animals");
		helper.succeed();
	}
}
