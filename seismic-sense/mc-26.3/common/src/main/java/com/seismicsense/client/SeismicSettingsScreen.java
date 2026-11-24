package com.seismicsense.client;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * In-game settings for Seismic Sense (default key: O). The stomp key
 * (default G) is set in Options > Controls > Key Binds like any other key. Every change applies
 * immediately so you can see it behind the menu, and is saved to
 * {@code config/seismicsense.json} when you close the screen.
 */
public class SeismicSettingsScreen extends Screen {
	static final int COLUMN_WIDTH = 150;
	private static final int ROW_HEIGHT = 24;
	private static final int TOP = 44;

	private final Screen parent;

	public SeismicSettingsScreen(Screen parent) {
		super(Component.literal("Seismic Sense Settings"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int left = this.width / 2 - COLUMN_WIDTH - 5;
		int right = this.width / 2 + 5;

		// ---- Left column: Look -------------------------------------------------
		int y = TOP;
		addRenderableWidget(cycle(left, y, "Colors", SeismicConfig.THEMES.length,
				() -> SeismicConfig.THEME, i -> SeismicConfig.THEME = i,
				i -> SeismicConfig.THEMES[i].name()));
		y += ROW_HEIGHT;
		addRenderableWidget(new Slider(left, y, "Ring spacing", 0.25, 3.0, 2, " blocks",
				() -> SeismicConfig.RIPPLE_SPACING, v -> SeismicConfig.RIPPLE_SPACING = (float) v));
		y += ROW_HEIGHT;
		addRenderableWidget(new Slider(left, y, "Ripple speed", 0.0, 8.0, 1, " b/s",
				() -> SeismicConfig.RIPPLE_SPEED, v -> SeismicConfig.RIPPLE_SPEED = (float) v));
		y += ROW_HEIGHT;
		addRenderableWidget(toggle(left, y, "Block edges",
				() -> SeismicConfig.PIXEL_EDGES, b -> SeismicConfig.PIXEL_EDGES = b));
		y += ROW_HEIGHT;
		addRenderableWidget(new Slider(left, y, "Surface fill", 0.0, 1.0, 0, "%",
				() -> SeismicConfig.FILL_ALPHA, v -> SeismicConfig.FILL_ALPHA = (float) v).percent());
		y += ROW_HEIGHT;
		addRenderableWidget(new Slider(left, y, "Darkness", 0.5, 1.0, 0, "%",
				() -> SeismicConfig.DARKNESS_ALPHA, v -> SeismicConfig.DARKNESS_ALPHA = (float) v).percent());
		y += ROW_HEIGHT;
		addRenderableWidget(Button.builder(Component.literal("Your outline..."),
				btn -> this.minecraft.gui.setScreen(new SelfOutlineScreen(this)))
				.bounds(left, y, COLUMN_WIDTH, 20).build());

		// ---- Right column: Sense -------------------------------------------------
		y = TOP;
		addRenderableWidget(new Slider(right, y, "Stomp reach", 6, 48, 0, " blocks",
				() -> SeismicConfig.STOMP_RADIUS, v -> SeismicConfig.STOMP_RADIUS = (float) v));
		y += ROW_HEIGHT;
		addRenderableWidget(toggle(right, y, "Crouch to stomp",
				() -> SeismicConfig.CROUCH_STOMP, b -> SeismicConfig.CROUCH_STOMP = b));
		y += ROW_HEIGHT;
		addRenderableWidget(new Slider(right, y, "Vibration speed", 5, 60, 0, " b/s",
				() -> SeismicConfig.PULSE_SPEED, v -> SeismicConfig.PULSE_SPEED = (float) v));
		y += ROW_HEIGHT;
		addRenderableWidget(new Slider(right, y, "Fade time", 0.5, 8.0, 1, " s",
				() -> SeismicConfig.REVEAL_FADE_MS / 1000.0, v -> SeismicConfig.REVEAL_FADE_MS = Math.round(v * 1000)));
		y += ROW_HEIGHT;
		addRenderableWidget(toggle(right, y, "Passive sense",
				() -> SeismicConfig.PASSIVE_SENSE, b -> SeismicConfig.PASSIVE_SENSE = b));
		y += ROW_HEIGHT;
		addRenderableWidget(new Slider(right, y, "Creature range", 6, 48, 0, " blocks",
				() -> SeismicConfig.ENTITY_SENSE_RANGE, v -> SeismicConfig.ENTITY_SENSE_RANGE = v));
		y += ROW_HEIGHT;
		addRenderableWidget(cycle(right, y, "Mob glow", SeismicConfig.MOB_GLOW_NAMES.length,
				() -> SeismicConfig.MOB_GLOW, i -> SeismicConfig.MOB_GLOW = i,
				i -> SeismicConfig.MOB_GLOW_NAMES[i]));

		// ---- Bottom buttons -------------------------------------------------------
		int bottom = TOP + ROW_HEIGHT * 7 + 12;
		addRenderableWidget(Button.builder(Component.literal("Reset to defaults"), btn -> {
			SeismicConfig.resetToDefaults();
			this.clearWidgets();
			this.init();
		}).bounds(left, bottom, COLUMN_WIDTH, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Done"), btn -> this.onClose())
				.bounds(right, bottom, COLUMN_WIDTH, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		String title = this.title.getString();
		graphics.text(this.font, title, this.width / 2 - this.font.width(title) / 2, 14, 0xFFFFFFFF, true);

		int left = this.width / 2 - COLUMN_WIDTH - 5;
		int right = this.width / 2 + 5;
		graphics.text(this.font, "Look", left, TOP - 12, 0xFF6FF2E6, true);
		graphics.text(this.font, "Sense", right, TOP - 12, 0xFF6FF2E6, true);
	}

	@Override
	public void onClose() {
		SeismicConfig.save();
		this.minecraft.gui.setScreen(this.parent);
	}

	// ------------------------------------------------------------------------
	// Small widget helpers
	// ------------------------------------------------------------------------

	interface IntGetter { int get(); }
	interface IntSetter { void set(int value); }
	interface IntLabel { String label(int value); }
	interface BoolGetter { boolean get(); }
	interface BoolSetter { void set(boolean value); }

	/** A button that steps through a list of named choices each click. */
	static Button cycle(int x, int y, String name, int count, IntGetter get, IntSetter set, IntLabel label) {
		return Button.builder(Component.literal(name + ": " + label.label(Math.floorMod(get.get(), count))), btn -> {
			int next = Math.floorMod(get.get() + 1, count);
			set.set(next);
			btn.setMessage(Component.literal(name + ": " + label.label(next)));
		}).bounds(x, y, COLUMN_WIDTH, 20).build();
	}

	/** An ON / OFF button. */
	static Button toggle(int x, int y, String name, BoolGetter get, BoolSetter set) {
		return Button.builder(Component.literal(name + ": " + (get.get() ? "ON" : "OFF")), btn -> {
			boolean next = !get.get();
			set.set(next);
			btn.setMessage(Component.literal(name + ": " + (next ? "ON" : "OFF")));
		}).bounds(x, y, COLUMN_WIDTH, 20).build();
	}

	/** A slider between min and max that writes its value straight into the config. */
	static final class Slider extends AbstractSliderButton {
		private final String name;
		private final double min, max;
		private final int decimals;
		private final String unit;
		private final DoubleConsumer setter;
		private boolean asPercent = false;

		Slider(int x, int y, String name, double min, double max, int decimals, String unit,
				DoubleSupplier getter, DoubleConsumer setter) {
			super(x, y, COLUMN_WIDTH, 20, Component.empty(),
					clamp01((getter.getAsDouble() - min) / (max - min)));
			this.name = name;
			this.min = min;
			this.max = max;
			this.decimals = decimals;
			this.unit = unit;
			this.setter = setter;
			updateMessage();
		}

		/** Show the value as a percentage (for 0-1 settings). */
		Slider percent() {
			this.asPercent = true;
			updateMessage();
			return this;
		}

		private double current() {
			return min + this.value * (max - min);
		}

		@Override
		protected void updateMessage() {
			if (name == null) return; // called by the parent constructor before our fields are set
			double v = current();
			String text = asPercent
					? Math.round(v * 100) + "%"
					: String.format("%." + decimals + "f", v) + unit;
			setMessage(Component.literal(name + ": " + text));
		}

		@Override
		protected void applyValue() {
			setter.accept(current());
		}

		private static double clamp01(double d) {
			return Math.max(0.0, Math.min(1.0, d));
		}
	}
}
