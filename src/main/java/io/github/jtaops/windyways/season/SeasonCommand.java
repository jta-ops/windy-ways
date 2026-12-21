package io.github.jtaops.windyways.season;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.advancements.predicates.MinMaxBounds;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;

import io.github.jtaops.windyways.WindyWays;
import io.github.jtaops.windyways.climate.Climate;
import io.github.jtaops.windyways.climate.WeatherEvent;
import io.github.jtaops.windyways.settings.Settings;

/**
 * {@code /season} shows the date. {@code /season set <season>} and {@code /season length <days>} change the calendar
 * and need game master permission.
 */
public final class SeasonCommand {
	private SeasonCommand() {
	}

	public static void init() {
		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> {
			LiteralArgumentBuilder<CommandSourceStack> set = literal("set");

			for (Season season : Season.values()) {
				set.then(literal(season.id()).executes(context -> setSeason(context, season)));
			}

			LiteralArgumentBuilder<CommandSourceStack> event = literal("event");
			event.then(literal("clear").executes(context -> forceEvent(context, WeatherEvent.NONE)));

			for (WeatherEvent weather : WeatherEvent.values()) {
				if (weather != WeatherEvent.NONE) {
					event.then(literal(weather.id()).executes(context -> forceEvent(context, weather)));
				}
			}

			dispatcher.register(literal("season")
					.executes(SeasonCommand::query)
					.then(event.requires(PermissionPredicates.require(WindyWays.id("command/season/event"), PermissionLevel.GAMEMASTERS)))
					.then(set.requires(PermissionPredicates.require(WindyWays.id("command/season/set"), PermissionLevel.GAMEMASTERS)))
					.then(literal("length")
							.requires(PermissionPredicates.require(WindyWays.id("command/season/length"), PermissionLevel.GAMEMASTERS))
							.then(argument("days", new IntegerArgument(MinMaxBounds.Bounds.between(SeasonClock.MIN_DAYS_PER_SEASON, SeasonClock.MAX_DAYS_PER_SEASON)).toBrigadier())
									.executes(SeasonCommand::setLength))));
		});
	}

	private static ServerLevel overworld(CommandContext<CommandSourceStack> context) {
		return context.getSource().getServer().getLevel(Level.OVERWORLD);
	}

	private static Component describe(ServerLevel level, SeasonClock clock) {
		long dayTime = Seasons.dayTime(level);
		return Component.translatable(
				"commands.windyways.season.query",
				Component.translatable(clock.season(dayTime).translationKey()),
				clock.dayOfSeason(dayTime),
				clock.daysPerSeason(),
				clock.year(dayTime)
		);
	}

	private static int query(CommandContext<CommandSourceStack> context) {
		ServerLevel level = overworld(context);
		SeasonClock clock = Seasons.clock(level);
		context.getSource().sendSuccess(() -> describe(level, clock), false);
		return clock.season(Seasons.dayTime(level)).ordinal() + 1;
	}

	private static int setSeason(CommandContext<CommandSourceStack> context, Season season) {
		ServerLevel level = overworld(context);
		SeasonClock clock = Seasons.clock(level).startingSeason(season, Seasons.dayTime(level));
		Seasons.setClock(level, clock);
		context.getSource().sendSuccess(() -> Component.translatable("commands.windyways.season.set", Component.translatable(season.translationKey())), true);
		return 1;
	}

	/** Starts an event now, for at least two minutes, or ends the one that is running. */
	private static int forceEvent(CommandContext<CommandSourceStack> context, WeatherEvent event) {
		ServerLevel level = overworld(context);
		long until = event == WeatherEvent.NONE ? 0L : Seasons.dayTime(level) + Math.max(2400L, Climate.eventSlotTicks(Seasons.clock(level)));
		Settings.set(level, Settings.get(level).withForcedEvent(event, until));
		context.getSource().sendSuccess(() -> event == WeatherEvent.NONE
				? Component.translatable("commands.windyways.season.event.clear")
				: Component.translatable("commands.windyways.season.event", Component.translatable(event.translationKey())), true);
		return 1;
	}

	private static int setLength(CommandContext<CommandSourceStack> context) {
		int days = context.getArgument("days", Integer.class);
		ServerLevel level = overworld(context);
		SeasonClock clock = Seasons.clock(level).withTicksPerSeason(days * SeasonClock.TICKS_PER_DAY, Seasons.dayTime(level));
		Seasons.setClock(level, clock);
		context.getSource().sendSuccess(() -> Component.translatable("commands.windyways.season.length", days), true);
		return days;
	}
}
