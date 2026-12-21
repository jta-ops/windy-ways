package io.github.jtaops.windyways.climate;

import java.util.Locale;

import io.github.jtaops.windyways.season.Season;

/** Special weather that has a 10% chance of taking over each day. */
public enum WeatherEvent {
	NONE(1.0f),
	/** Any season. Strips leaves, flattens grass and throws snow and leaf piles around. */
	WINDSTORM(2.6f),
	/** Winter. Heavy snow and wind; being caught outside drains health and hunger. */
	BLIZZARD(2.2f),
	/** Spring. Steady rain: crops race ahead and puddles spread. */
	DOWNPOUR(0.8f),
	/** Summer. Ponds dry quickly and fires spread further. */
	HEATWAVE(0.6f),
	/** Summer. Lightning without rain, which is how wildfires start. */
	DRY_LIGHTNING(1.4f);

	private final float windMultiplier;

	WeatherEvent(float windMultiplier) {
		this.windMultiplier = windMultiplier;
	}

	public float windMultiplier() {
		return windMultiplier;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "event.windyways." + id();
	}

	/** Which event a day gets, given that the 10% roll succeeded. {@code pick} is a uniform value in 0..1. */
	public static WeatherEvent forSeason(Season season, float pick) {
		return switch (season) {
			case FALL -> WINDSTORM;
			case WINTER -> pick < 0.65f ? BLIZZARD : WINDSTORM;
			case SPRING -> pick < 0.6f ? DOWNPOUR : WINDSTORM;
			case SUMMER -> pick < 0.4f ? HEATWAVE : pick < 0.75f ? DRY_LIGHTNING : WINDSTORM;
		};
	}
}
