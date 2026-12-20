package io.github.jtaops.windyways.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import io.github.jtaops.windyways.client.screen.SettingsScreen;
import io.github.jtaops.windyways.season.SeasonClock;
import io.github.jtaops.windyways.season.Seasons;
import io.github.jtaops.windyways.settings.Settings;
import io.github.jtaops.windyways.settings.UpdateSettingsPayload;
import io.github.jtaops.windyways.settings.WindySettings;

/** Opens a real singleplayer world, checks settings travel client → server → client, and photographs the screen. */
public class SettingsScreenTest implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext singleplayer = context.worldBuilder().create()) {
			singleplayer.getConnection().waitForChunksRender();

			context.setScreen(SettingsScreen::new);
			context.waitTicks(5);
			context.takeScreenshot("settings_screen_defaults");
			context.setScreen(() -> null);

			context.runOnClient(client -> ClientPlayNetworking.send(new UpdateSettingsPayload(SeasonClock.TICKS_PER_MINUTE, 2.0f, 5.0f)));
			singleplayer.getConnection().waitForServerboundPackets();
			context.waitTicks(5);

			long serverLength = singleplayer.getServer().computeOnServer(server -> Seasons.clock(server.overworld()).ticksPerSeason());
			WindySettings serverSettings = singleplayer.getServer().computeOnServer(server -> Settings.get(server.overworld()));
			check(serverLength == SeasonClock.TICKS_PER_MINUTE, "Server should accept the season length from the world owner");
			check(serverSettings.windStrength() == 2.0f && serverSettings.effectSpeed() == 5.0f, "Server should accept wind and effect speed");

			singleplayer.getConnection().waitForClientboundPackets();
			context.waitTicks(5);

			long clientLength = context.computeOnClient(client -> Seasons.clock(client.level).ticksPerSeason());
			WindySettings clientSettings = context.computeOnClient(client -> Settings.get(client.level));
			check(clientLength == SeasonClock.TICKS_PER_MINUTE, "Season length should sync back to the client");
			check(clientSettings.equals(serverSettings), "Settings should sync back to the client");

			context.setScreen(SettingsScreen::new);
			context.waitTicks(5);
			context.takeScreenshot("settings_screen_changed");
			context.setScreen(() -> null);
		}
	}

	private static void check(boolean condition, String message) {
		if (!condition) {
			throw new AssertionError(message);
		}
	}
}
