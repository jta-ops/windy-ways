package io.github.jtaops.windyways.client;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import io.github.jtaops.windyways.WindyWays;
import io.github.jtaops.windyways.client.screen.SettingsScreen;
import io.github.jtaops.windyways.season.Seasons;

public class WindyWaysClient implements ClientModInitializer {
	private static KeyMapping openSettingsKey;
	private static boolean openSettingsRequested;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(WindyWays.id("general"));
		openSettingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.windyways.settings", InputConstants.KEY_O, category));

		// /windyways opens the settings screen. The chat screen closes after a command runs, so open on the next tick.
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) ->
				dispatcher.register(ClientCommands.literal("windyways").executes(context -> {
					openSettingsRequested = true;
					return 1;
				})));

		ClientWeather.init();
		ClientTickEvents.END_CLIENT_TICK.register(ClientWeather::tick);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			boolean requested = openSettingsRequested;
			openSettingsRequested = false;

			while (openSettingsKey.consumeClick()) {
				requested = true;
			}

			if (requested) {
				openSettings(client);
			}
		});
	}

	public static void openSettings(Minecraft client) {
		if (client.level == null || client.player == null) {
			return;
		}

		if (!Seasons.hasSeasons(client.level)) {
			client.gui.hud.getChat().addClientSystemMessage(Component.translatable("windyways.settings.overworld_only"));
			return;
		}

		client.gui.setScreen(new SettingsScreen());
	}
}
