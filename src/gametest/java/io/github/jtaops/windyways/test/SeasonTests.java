package io.github.jtaops.windyways.test;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;

import net.fabricmc.fabric.api.gametest.v1.GameTest;

import io.github.jtaops.windyways.season.Season;
import io.github.jtaops.windyways.season.SeasonClock;
import io.github.jtaops.windyways.season.Seasons;

public class SeasonTests {
	private static final long DAY = SeasonClock.TICKS_PER_DAY;

	@GameTest
	public void calendarMath(GameTestHelper helper) {
		SeasonClock clock = SeasonClock.ofDays(0L, 10);

		helper.assertTrue(clock.season(0L) == Season.FALL, "A new world starts in fall");
		helper.assertTrue(clock.dayOfSeason(0L) == 1, "A new world starts on day 1");
		helper.assertTrue(clock.season(10 * DAY - 1) == Season.FALL, "Last tick of fall is still fall");
		helper.assertTrue(clock.season(10 * DAY) == Season.WINTER, "Winter follows fall");
		helper.assertTrue(clock.season(20 * DAY) == Season.SPRING, "Spring follows winter");
		helper.assertTrue(clock.season(30 * DAY) == Season.SUMMER, "Summer follows spring");
		helper.assertTrue(clock.season(40 * DAY - 1) == Season.SUMMER && clock.season(40 * DAY) == Season.FALL, "Summer is followed by fall, never winter");
		helper.assertTrue(Season.SUMMER.next() == Season.FALL && Season.FALL.next() == Season.WINTER && Season.WINTER.next() == Season.SPRING && Season.SPRING.next() == Season.SUMMER,
				"The order is summer, fall, winter, spring");

		// Walk a clock through three years a quarter-day at a time: the season only ever steps to the next one.
		Season previous = clock.season(0L);

		for (long time = 0L; time < 120 * DAY; time += DAY / 4) {
			Season now = clock.season(time);
			helper.assertTrue(now == previous || now == previous.next(), "Seasons must not skip: " + previous + " went to " + now);
			previous = now;
		}

		helper.assertTrue(clock.season(40 * DAY) == Season.FALL, "The year wraps to fall");
		helper.assertTrue(clock.year(40 * DAY) == 2L, "The year wraps to year 2");
		helper.assertTrue(clock.dayOfSeason(13 * DAY + 5) == 4, "Day of season counts from 1");

		long now = 57 * DAY + 1234;
		SeasonClock spring = clock.startingSeason(Season.SPRING, now);
		helper.assertTrue(spring.season(now) == Season.SPRING, "Setting the season takes effect now");
		helper.assertTrue(spring.dayOfSeason(now) == 1, "Setting the season starts at day 1");
		helper.assertTrue(spring.year(now) == clock.year(now), "Setting the season keeps the year");

		SeasonClock longer = clock.withTicksPerSeason(30 * DAY, now);
		helper.assertTrue(longer.season(now) == clock.season(now), "Changing the length keeps the season");
		helper.assertTrue(Math.abs(longer.progress(now) - clock.progress(now)) < 0.001f, "Changing the length keeps progress");
		helper.assertTrue(longer.year(now) == clock.year(now), "Changing the length keeps the year");

		SeasonClock quick = clock.withTicksPerSeason(SeasonClock.TICKS_PER_MINUTE, now);
		helper.assertTrue(quick.season(now) == clock.season(now), "A one-minute season keeps the season");
		helper.assertTrue(quick.season(now + 1200L) == clock.season(now).next() || quick.season(now + 1199L) == clock.season(now), "A one-minute season ends within a minute");
		helper.assertTrue(new SeasonClock(0L, 5L).ticksPerSeason() == SeasonClock.MIN_TICKS_PER_SEASON, "Season length is clamped");

		SeasonClock rewound = clock.absorbingJump(-5000L);
		helper.assertTrue(rewound.season(now - 5000L) == clock.season(now), "A time jump does not move the calendar");
		helper.assertTrue(rewound.dayOfSeason(now - 5000L) == clock.dayOfSeason(now), "A time jump does not move the day");

		helper.succeed();
	}

	@GameTest(maxTicks = 100)
	public void nothingGrowsInWinter(GameTestHelper helper) {
		ServerLevel level = helper.getLevel();
		SeasonClock original = Seasons.clock(level);
		BlockPos wheat = new BlockPos(1, 2, 1);

		helper.setBlock(wheat.below(), Blocks.FARMLAND);
		helper.setBlock(wheat, Blocks.WHEAT);
		helper.setBlock(wheat.east(), Blocks.GLOWSTONE);

		// Give the light from the glowstone a moment to reach the crop.
		helper.runAfterDelay(20, () -> {
			BlockPos pos = helper.absolutePos(wheat);

			try {
				Seasons.setClock(level, original.startingSeason(Season.WINTER, Seasons.dayTime(level)));
				helper.assertTrue(Seasons.is(level, Season.WINTER), "The clock should read winter");

				for (int i = 0; i < 2000; i++) {
					level.getBlockState(pos).randomTick(level, pos, level.getRandom());
				}

				helper.assertTrue(level.getBlockState(pos).getValue(CropBlock.AGE) == 0, "Wheat must not grow in winter");

				Seasons.setClock(level, original.startingSeason(Season.SUMMER, Seasons.dayTime(level)));

				for (int i = 0; i < 2000; i++) {
					level.getBlockState(pos).randomTick(level, pos, level.getRandom());
				}

				helper.assertTrue(level.getBlockState(pos).getValue(CropBlock.AGE) > 0, "Wheat should grow in summer");
			} finally {
				Seasons.setClock(level, original);
			}

			helper.succeed();
		});
	}
}
