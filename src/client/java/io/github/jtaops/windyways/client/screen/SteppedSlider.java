package io.github.jtaops.windyways.client.screen;

import java.util.function.IntFunction;

import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.Component;

/** A slider that snaps to a fixed number of steps and labels itself from the chosen step. */
public class SteppedSlider extends AbstractSliderButton {
	private final int steps;
	private final IntFunction<Component> label;
	private int index;

	public SteppedSlider(int width, int height, int steps, int index, IntFunction<Component> label) {
		super(0, 0, width, height, Component.empty(), 0.0);
		this.steps = Math.max(2, steps);
		this.label = label;
		setIndex(index);
	}

	public int index() {
		return index;
	}

	public void setIndex(int newIndex) {
		this.index = Math.max(0, Math.min(steps - 1, newIndex));
		this.value = (double) this.index / (double) (steps - 1);
		updateMessage();
	}

	@Override
	protected void updateMessage() {
		setMessage(label.apply(index));
	}

	@Override
	protected void applyValue() {
		this.index = (int) Math.round(this.value * (steps - 1));
		// Snap the handle to the step so it never rests between two values.
		this.value = (double) this.index / (double) (steps - 1);
	}
}
