package io.github.jtaops.windyways.settings;

import io.netty.buffer.ByteBuf;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

import io.github.jtaops.windyways.WindyWays;

/** Sent by the settings screen when the player presses Done. The server decides whether to accept it. */
public record UpdateSettingsPayload(long ticksPerSeason, float windStrength, float effectSpeed, float eventChance, int eventMask) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<UpdateSettingsPayload> TYPE = new CustomPacketPayload.Type<>(WindyWays.id("update_settings"));

	public static final StreamCodec<ByteBuf, UpdateSettingsPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.LONG, UpdateSettingsPayload::ticksPerSeason,
			ByteBufCodecs.FLOAT, UpdateSettingsPayload::windStrength,
			ByteBufCodecs.FLOAT, UpdateSettingsPayload::effectSpeed,
			ByteBufCodecs.FLOAT, UpdateSettingsPayload::eventChance,
			ByteBufCodecs.INT, UpdateSettingsPayload::eventMask,
			UpdateSettingsPayload::new
	);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
