package io.github.jtaops.windyways.settings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

import io.github.jtaops.windyways.climate.WeatherEvent;

/**
 * World tuning that players can change from the settings screen. Saved with the overworld and synced to clients.
 *
 * @param windStrength multiplier on wind speed; 0 is dead calm, 1 is normal
 * @param effectSpeed  multiplier on how fast seasonal effects progress
 * @param eventChance  chance that a day has a weather event; 0 turns events off
 * @param eventMask    which events may happen, one bit per {@link WeatherEvent} after NONE
 * @param forcedEvent  ordinal of an event forced by command, or 0 for none
 * @param forcedUntil  day time at which the forced event ends
 */
public record WindySettings(float windStrength, float effectSpeed, float eventChance, int eventMask, int forcedEvent, long forcedUntil) {
	public static final float MIN_WIND_STRENGTH = 0.0f;
	public static final float MAX_WIND_STRENGTH = 3.0f;
	public static final float MIN_EFFECT_SPEED = 0.25f;
	public static final float MAX_EFFECT_SPEED = 20.0f;
	public static final float MAX_EVENT_CHANCE = 0.5f;
	public static final float DEFAULT_EVENT_CHANCE = 0.10f;
	public static final int ALL_EVENTS = (1 << (WeatherEvent.values().length - 1)) - 1;
	public static final WindySettings DEFAULT = new WindySettings(1.0f, 1.0f, DEFAULT_EVENT_CHANCE, ALL_EVENTS, 0, 0L);

	public static final Codec<WindySettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.FLOAT.optionalFieldOf("wind_strength", 1.0f).forGetter(WindySettings::windStrength),
			Codec.FLOAT.optionalFieldOf("effect_speed", 1.0f).forGetter(WindySettings::effectSpeed),
			Codec.FLOAT.optionalFieldOf("event_chance", DEFAULT_EVENT_CHANCE).forGetter(WindySettings::eventChance),
			Codec.INT.optionalFieldOf("event_mask", ALL_EVENTS).forGetter(WindySettings::eventMask),
			Codec.INT.optionalFieldOf("forced_event", 0).forGetter(WindySettings::forcedEvent),
			Codec.LONG.optionalFieldOf("forced_until", 0L).forGetter(WindySettings::forcedUntil)
	).apply(instance, WindySettings::new));

	public static final StreamCodec<ByteBuf, WindySettings> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, WindySettings::windStrength,
			ByteBufCodecs.FLOAT, WindySettings::effectSpeed,
			ByteBufCodecs.FLOAT, WindySettings::eventChance,
			ByteBufCodecs.INT, WindySettings::eventMask,
			ByteBufCodecs.INT, WindySettings::forcedEvent,
			ByteBufCodecs.LONG, WindySettings::forcedUntil,
			WindySettings::new
	);

	public WindySettings {
		windStrength = clamp(windStrength, MIN_WIND_STRENGTH, MAX_WIND_STRENGTH, 1.0f);
		effectSpeed = clamp(effectSpeed, MIN_EFFECT_SPEED, MAX_EFFECT_SPEED, 1.0f);
		eventChance = clamp(eventChance, 0.0f, MAX_EVENT_CHANCE, DEFAULT_EVENT_CHANCE);
		eventMask &= ALL_EVENTS;

		if (forcedEvent < 0 || forcedEvent >= WeatherEvent.values().length) {
			forcedEvent = 0;
		}
	}

	/** Settings as a player may set them from the screen; a forced event is kept as it is. */
	public WindySettings withPlayerChoices(float wind, float speed, float chance, int mask) {
		return new WindySettings(wind, speed, chance, mask, forcedEvent, forcedUntil);
	}

	public WindySettings withForcedEvent(WeatherEvent event, long until) {
		return new WindySettings(windStrength, effectSpeed, eventChance, eventMask, event.ordinal(), until);
	}

	public boolean allows(WeatherEvent event) {
		return event == WeatherEvent.NONE || (eventMask & bit(event)) != 0;
	}

	public static int bit(WeatherEvent event) {
		return event == WeatherEvent.NONE ? 0 : 1 << (event.ordinal() - 1);
	}

	private static float clamp(float value, float min, float max, float fallback) {
		if (!Float.isFinite(value)) {
			return fallback;
		}

		return Math.max(min, Math.min(max, value));
	}
}
