package io.github.jtaops.windyways.climate;

/** About one year in four is an extreme one: its winter or its summer is far harsher than usual. */
public enum Extreme {
	NONE,
	/** Bitter cold. Snow lies deeper, every lake freezes solid and blizzards come often. */
	HARSH_WINTER,
	/** Drought. Crops stop, grass and flowers die back, water dries up and fires run further. */
	SCORCHING_SUMMER;

	public String translationKey() {
		return "extreme.windyways." + name().toLowerCase(java.util.Locale.ROOT);
	}
}
