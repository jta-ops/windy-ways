package io.github.jtaops.windyways.settings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * World tuning that players can change from the settings screen. Saved with the overworld and synced to clients.
 *
 * @param windStrength multiplier on wind speed; 0 is dead calm, 1 is normal
 * @param effectSpeed  multiplier on how fast seasonal effects (snow build-up, melting, leaf fall, fire) progress
 */
public record WindySettings(float windStrength, float effectSpeed) {
	public static final float MIN_WIND_STRENGTH = 0.0f;
	public static final float MAX_WIND_STRENGTH = 3.0f;
	public static final float MIN_EFFECT_SPEED = 0.25f;
	public static final float MAX_EFFECT_SPEED = 20.0f;
	public static final WindySettings DEFAULT = new WindySettings(1.0f, 1.0f);

	public static final Codec<WindySettings> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.FLOAT.optionalFieldOf("wind_strength", DEFAULT.windStrength()).forGetter(WindySettings::windStrength),
			Codec.FLOAT.optionalFieldOf("effect_speed", DEFAULT.effectSpeed()).forGetter(WindySettings::effectSpeed)
	).apply(instance, WindySettings::new));

	public static final StreamCodec<ByteBuf, WindySettings> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.FLOAT, WindySettings::windStrength,
			ByteBufCodecs.FLOAT, WindySettings::effectSpeed,
			WindySettings::new
	);

	public WindySettings {
		windStrength = clamp(windStrength, MIN_WIND_STRENGTH, MAX_WIND_STRENGTH, DEFAULT_WIND);
		effectSpeed = clamp(effectSpeed, MIN_EFFECT_SPEED, MAX_EFFECT_SPEED, DEFAULT_SPEED);
	}

	private static final float DEFAULT_WIND = 1.0f;
	private static final float DEFAULT_SPEED = 1.0f;

	private static float clamp(float value, float min, float max, float fallback) {
		if (!Float.isFinite(value)) {
			return fallback;
		}

		return Math.max(min, Math.min(max, value));
	}
}
