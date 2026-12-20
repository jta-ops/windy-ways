package io.github.jtaops.windyways.client.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

import io.github.jtaops.windyways.season.SeasonClock;
import io.github.jtaops.windyways.season.Seasons;
import io.github.jtaops.windyways.settings.Settings;
import io.github.jtaops.windyways.settings.UpdateSettingsPayload;
import io.github.jtaops.windyways.settings.WindySettings;

/**
 * In-game settings: how long a season lasts, how strong the wind is and how fast seasonal effects play out.
 * Nothing changes until Done is pressed, and the server has the final say.
 */
public class SettingsScreen extends Screen {
	private static final int WIDGET_WIDTH = 310;
	private static final int WIDGET_HEIGHT = 20;

	private static final long MINUTE = SeasonClock.TICKS_PER_MINUTE;
	private static final long DAY = SeasonClock.TICKS_PER_DAY;
	/** Season lengths on offer, from a one-minute demo up to a long survival year. */
	static final long[] SEASON_LENGTHS = {
			MINUTE, 2 * MINUTE, 5 * MINUTE, 10 * MINUTE,
			DAY, 2 * DAY, 3 * DAY, 6 * DAY, 12 * DAY, 24 * DAY, 48 * DAY, 96 * DAY
	};
	static final float[] EFFECT_SPEEDS = {0.25f, 0.5f, 1.0f, 2.0f, 3.0f, 5.0f, 10.0f, 20.0f};
	/** Wind strength moves in steps of 10%. */
	private static final int WIND_STEPS = Math.round(WindySettings.MAX_WIND_STRENGTH * 10.0f) + 1;

	private final HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
	private SteppedSlider seasonLength;
	private SteppedSlider windStrength;
	private SteppedSlider effectSpeed;

	public SettingsScreen() {
		super(Component.translatable("windyways.settings.title"));
	}

	@Override
	protected void init() {
		Minecraft client = Minecraft.getInstance();
		SeasonClock clock = client.level == null ? null : Seasons.clock(client.level);
		WindySettings settings = client.level == null ? WindySettings.DEFAULT : Settings.get(client.level);
		long currentLength = clock == null ? SeasonClock.DEFAULT.ticksPerSeason() : clock.ticksPerSeason();

		layout.addTitleHeader(title, font);

		LinearLayout rows = layout.addToContents(LinearLayout.vertical().spacing(8));
		seasonLength = rows.addChild(new SteppedSlider(WIDGET_WIDTH, WIDGET_HEIGHT, SEASON_LENGTHS.length, nearest(SEASON_LENGTHS, currentLength), SettingsScreen::seasonLengthLabel));
		windStrength = rows.addChild(new SteppedSlider(WIDGET_WIDTH, WIDGET_HEIGHT, WIND_STEPS, Math.round(settings.windStrength() * 10.0f), SettingsScreen::windLabel));
		effectSpeed = rows.addChild(new SteppedSlider(WIDGET_WIDTH, WIDGET_HEIGHT, EFFECT_SPEEDS.length, nearest(EFFECT_SPEEDS, settings.effectSpeed()), SettingsScreen::effectSpeedLabel));
		rows.addChild(new StringWidget(WIDGET_WIDTH, WIDGET_HEIGHT, Component.translatable("windyways.settings.hint"), font));

		LinearLayout buttons = layout.addToFooter(LinearLayout.horizontal().spacing(8));
		buttons.addChild(Button.builder(Component.translatable("windyways.settings.reset"), button -> resetToDefaults()).width(150).build());
		buttons.addChild(Button.builder(CommonComponents.GUI_DONE, button -> onClose()).width(150).build());

		layout.visitWidgets(this::addRenderableWidget);
		repositionElements();
	}

	@Override
	protected void repositionElements() {
		layout.arrangeElements();
	}

	@Override
	public boolean isPauseScreen() {
		// Keep the world running so changes can be watched behind the screen.
		return false;
	}

	@Override
	public void onClose() {
		sendIfChanged();
		super.onClose();
	}

	private void resetToDefaults() {
		seasonLength.setIndex(nearest(SEASON_LENGTHS, SeasonClock.DEFAULT.ticksPerSeason()));
		windStrength.setIndex(Math.round(WindySettings.DEFAULT.windStrength() * 10.0f));
		effectSpeed.setIndex(nearest(EFFECT_SPEEDS, WindySettings.DEFAULT.effectSpeed()));
	}

	private void sendIfChanged() {
		Minecraft client = Minecraft.getInstance();

		if (client.level == null || seasonLength == null || !ClientPlayNetworking.canSend(UpdateSettingsPayload.TYPE)) {
			return;
		}

		SeasonClock clock = Seasons.clock(client.level);
		WindySettings before = Settings.get(client.level);
		long chosenLength = SEASON_LENGTHS[seasonLength.index()];
		WindySettings chosen = new WindySettings(windStrength.index() / 10.0f, EFFECT_SPEEDS[effectSpeed.index()]);

		// Leave an off-list season length (set by command) alone unless the slider was actually moved.
		boolean lengthChanged = clock != null && nearest(SEASON_LENGTHS, clock.ticksPerSeason()) != seasonLength.index();
		long lengthToSend = lengthChanged || clock == null ? chosenLength : clock.ticksPerSeason();

		if (lengthChanged || !chosen.equals(before)) {
			ClientPlayNetworking.send(new UpdateSettingsPayload(lengthToSend, chosen.windStrength(), chosen.effectSpeed()));
		}
	}

	static Component seasonLengthLabel(int index) {
		long ticks = SEASON_LENGTHS[index];
		Component length;

		if (ticks < DAY) {
			long minutes = ticks / MINUTE;
			length = Component.translatable(minutes == 1 ? "windyways.settings.minute" : "windyways.settings.minutes", minutes);
		} else {
			long days = ticks / DAY;
			long realMinutes = ticks / MINUTE;
			Component real = realMinutes < 60
					? Component.translatable("windyways.settings.minutes", realMinutes)
					: Component.translatable(realMinutes == 60 ? "windyways.settings.hour" : "windyways.settings.hours", realMinutes / 60);
			length = Component.translatable(days == 1 ? "windyways.settings.day" : "windyways.settings.days", days, real);
		}

		return Component.translatable("windyways.settings.season_length", length);
	}

	static Component windLabel(int index) {
		if (index == 0) {
			return Component.translatable("windyways.settings.wind_strength", Component.translatable("windyways.settings.wind_calm"));
		}

		return Component.translatable("windyways.settings.wind_strength", (index * 10) + "%");
	}

	static Component effectSpeedLabel(int index) {
		float speed = EFFECT_SPEEDS[index];
		String text = speed == Math.rint(speed) ? Integer.toString((int) speed) : Float.toString(speed);
		return Component.translatable("windyways.settings.effect_speed", text + "×");
	}

	private static int nearest(long[] values, long target) {
		int best = 0;

		for (int i = 1; i < values.length; i++) {
			if (Math.abs(values[i] - target) < Math.abs(values[best] - target)) {
				best = i;
			}
		}

		return best;
	}

	private static int nearest(float[] values, float target) {
		int best = 0;

		for (int i = 1; i < values.length; i++) {
			if (Math.abs(values[i] - target) < Math.abs(values[best] - target)) {
				best = i;
			}
		}

		return best;
	}
}
