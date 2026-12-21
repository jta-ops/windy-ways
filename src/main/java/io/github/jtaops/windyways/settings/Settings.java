package io.github.jtaops.windyways.settings;

import java.util.function.Predicate;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.world.level.Level;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.permission.v1.PermissionContextOwner;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;

import io.github.jtaops.windyways.WindyWays;
import io.github.jtaops.windyways.season.SeasonClock;
import io.github.jtaops.windyways.season.Seasons;
import io.github.jtaops.windyways.world.WorldSim;

/**
 * Where the rest of the mod reads its tuning from, and where changes from the settings screen are checked and applied.
 */
public final class Settings {
	public static final AttachmentType<WindySettings> ATTACHMENT = AttachmentRegistry.<WindySettings>create(
			WindyWays.id("settings"),
			builder -> builder
					.initializer(() -> WindySettings.DEFAULT)
					.persistent(WindySettings.CODEC)
					.syncWith(WindySettings.STREAM_CODEC, AttachmentSyncPredicate.all())
	);

	private static final Predicate<PermissionContextOwner> MAY_CHANGE = PermissionPredicates.require(WindyWays.id("settings/change"), PermissionLevel.GAMEMASTERS);

	private Settings() {
	}

	public static void init() {
		ServerLevelEvents.LOAD.register((server, level) -> {
			if (Seasons.hasSeasons(level)) {
				((AttachmentTarget) level).getAttachedOrCreate(ATTACHMENT);
			}
		});

		PayloadTypeRegistry.serverboundPlay().register(UpdateSettingsPayload.TYPE, UpdateSettingsPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(UpdateSettingsPayload.TYPE, (payload, context) -> {
			MinecraftServer server = context.server();
			ServerPlayer player = context.player();
			server.execute(() -> apply(server, player, payload));
		});
	}

	/** Settings for the world this level belongs to. Other dimensions fall back to the defaults on the client. */
	public static WindySettings get(Level level) {
		if (!Seasons.hasSeasons(level)) {
			return WindySettings.DEFAULT;
		}

		return ((AttachmentTarget) level).getAttachedOrElse(ATTACHMENT, WindySettings.DEFAULT);
	}

	public static void set(ServerLevel overworld, WindySettings settings) {
		((AttachmentTarget) overworld).setAttached(ATTACHMENT, settings);
		WorldSim.invalidate();
	}

	/** Operators may change settings, and so may the owner of a singleplayer world even with cheats off. */
	public static boolean mayChange(MinecraftServer server, ServerPlayer player) {
		return MAY_CHANGE.test((PermissionContextOwner) player) || server.isSingleplayerOwner(player.nameAndId());
	}

	private static void apply(MinecraftServer server, ServerPlayer player, UpdateSettingsPayload payload) {
		if (!mayChange(server, player)) {
			player.sendSystemMessage(Component.translatable("windyways.settings.no_permission"));
			return;
		}

		ServerLevel overworld = server.overworld();
		SeasonClock clock = Seasons.clock(overworld);
		long ticksPerSeason = SeasonClock.clampTicksPerSeason(payload.ticksPerSeason());

		if (clock != null && clock.ticksPerSeason() != ticksPerSeason) {
			Seasons.setClock(overworld, clock.withTicksPerSeason(ticksPerSeason, Seasons.dayTime(overworld)));
		}

		WindySettings settings = get(overworld).withPlayerChoices(payload.windStrength(), payload.effectSpeed(), payload.eventChance(), payload.eventMask());

		if (!settings.equals(get(overworld))) {
			set(overworld, settings);
		}
	}
}
