package io.github.jtaops.windyways.season;

import java.util.Locale;

/**
 * The four seasons, in the order a Windy Ways year runs. New worlds begin on the first day of fall.
 */
public enum Season {
	FALL,
	WINTER,
	SPRING,
	SUMMER;

	private static final Season[] VALUES = values();

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	public String translationKey() {
		return "season.windyways." + id();
	}

	public Season next() {
		return VALUES[(ordinal() + 1) % VALUES.length];
	}

	public static Season byIndex(int index) {
		return VALUES[Math.floorMod(index, VALUES.length)];
	}
}
