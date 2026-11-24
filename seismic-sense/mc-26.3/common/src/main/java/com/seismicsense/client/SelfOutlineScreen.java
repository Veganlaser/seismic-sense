package com.seismicsense.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Settings page for your own outline: on/off, Locator Bar colour or a custom
 * colour picked with red / green / blue sliders, with a live preview swatch.
 * Opened from the main settings screen.
 */
public class SelfOutlineScreen extends Screen {
	private static final int W = SeismicSettingsScreen.COLUMN_WIDTH;
	private static final int TOP = 40;
	private static final int ROW = 24;

	private final Screen parent;

	public SelfOutlineScreen(Screen parent) {
		super(Component.literal("Your Outline"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int x = this.width / 2 - W / 2;
		int y = TOP;

		addRenderableWidget(SeismicSettingsScreen.toggle(x, y, "Outline yourself",
				() -> SeismicConfig.SELF_OUTLINE, b -> SeismicConfig.SELF_OUTLINE = b));
		y += ROW;
		addRenderableWidget(SeismicSettingsScreen.cycle(x, y, "Color", 2,
				() -> SeismicConfig.SELF_CUSTOM_COLOR ? 1 : 0,
				i -> SeismicConfig.SELF_CUSTOM_COLOR = i == 1,
				i -> i == 1 ? "Custom" : "Locator Bar"));
		y += ROW;
		addRenderableWidget(new SeismicSettingsScreen.Slider(x, y, "Red", 0, 255, 0, "",
				() -> (SeismicConfig.SELF_COLOR >> 16) & 0xFF, v -> setChannel(16, v)));
		y += ROW;
		addRenderableWidget(new SeismicSettingsScreen.Slider(x, y, "Green", 0, 255, 0, "",
				() -> (SeismicConfig.SELF_COLOR >> 8) & 0xFF, v -> setChannel(8, v)));
		y += ROW;
		addRenderableWidget(new SeismicSettingsScreen.Slider(x, y, "Blue", 0, 255, 0, "",
				() -> SeismicConfig.SELF_COLOR & 0xFF, v -> setChannel(0, v)));
		y += ROW + 50;

		addRenderableWidget(Button.builder(Component.literal("Done"), btn -> this.onClose())
				.bounds(x, y, W, 20).build());
	}

	/** Replace one 8-bit channel (shift 16 = red, 8 = green, 0 = blue) of the custom colour. */
	private static void setChannel(int shift, double value) {
		int v = Math.max(0, Math.min(255, (int) Math.round(value)));
		SeismicConfig.SELF_COLOR = (SeismicConfig.SELF_COLOR & ~(0xFF << shift)) | (v << shift);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
		super.extractRenderState(graphics, mouseX, mouseY, delta);

		String title = this.title.getString();
		graphics.text(this.font, title, this.width / 2 - this.font.width(title) / 2, 14, 0xFFFFFFFF, true);

		// Preview swatch under the sliders.
		int x = this.width / 2 - W / 2;
		int y = TOP + ROW * 5 + 2;
		int rgb = SeismicConfig.SELF_COLOR & 0xFFFFFF;
		graphics.fill(x - 1, y - 1, x + W + 1, y + 21, 0xFF000000);
		graphics.fill(x, y, x + W, y + 20, 0xFF000000 | rgb);
		String hex = String.format("#%06X", rgb);
		String note = SeismicConfig.SELF_CUSTOM_COLOR ? hex : hex + " (set Color to Custom to use)";
		graphics.text(this.font, note, this.width / 2 - this.font.width(note) / 2, y + 24, 0xFFAAAAAA, true);
	}

	@Override
	public void onClose() {
		SeismicConfig.save();
		this.minecraft.gui.setScreen(this.parent);
	}
}
