package dev.gordzy.spacing;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.DoubleConsumer;

/**
 * /spacing opens this. General options on top, then one page per result (0..10+) with sound, volume,
 * pitch and colour. Everything saves when you close it.
 */
public class SettingsScreen extends Screen {
	private static final int W = 200;
	private static final int ROW = 22;

	private int selected = 0;
	private int tickRowY;
	private int colourRowY;
	private Button soundButton;

	public SettingsScreen() {
		super(Component.literal("Spacing Timer"));
	}

	@Override
	protected void init() {
		SpacingConfig cfg = SpacingConfig.get();
		SpacingConfig.TickStyle style = cfg.ticks[selected];
		int cx = width / 2;
		int y = Math.max(4, (height - 252) / 2);

		// --- general ---
		addRenderableWidget(Button.builder(onOff("Mod", cfg.enabled), b -> {
			cfg.enabled = !cfg.enabled;
			b.setMessage(onOff("Mod", cfg.enabled));
		}).bounds(cx - 100, y, 98, 20).build());
		addRenderableWidget(Button.builder(onOff("Sounds", cfg.soundEnabled), b -> {
			cfg.soundEnabled = !cfg.soundEnabled;
			b.setMessage(onOff("Sounds", cfg.soundEnabled));
		}).bounds(cx + 2, y, 98, 20).build());
		y += ROW;

		addRenderableWidget(new ValueSlider(cx - 100, y, 98, 20, "Cut-off", " ticks", 1, 40, cfg.cutoffTicks, 1, 0,
				v -> cfg.cutoffTicks = (int) Math.round(v)));
		addRenderableWidget(new ValueSlider(cx + 2, y, 98, 20, "Scale", "", 0.25, 4.0, cfg.scale, 0.05, 2,
				v -> cfg.scale = (float) v));
		y += ROW;

		addRenderableWidget(Button.builder(onOff("Label", cfg.showLabel), b -> {
			cfg.showLabel = !cfg.showLabel;
			b.setMessage(onOff("Label", cfg.showLabel));
		}).bounds(cx - 100, y, 98, 20).build());
		addRenderableWidget(Button.builder(onOff("Shadow", cfg.shadow), b -> {
			cfg.shadow = !cfg.shadow;
			b.setMessage(onOff("Shadow", cfg.shadow));
		}).bounds(cx + 2, y, 98, 20).build());
		y += ROW;

		addRenderableWidget(Button.builder(onOff("Background", cfg.background), b -> {
			cfg.background = !cfg.background;
			b.setMessage(onOff("Background", cfg.background));
		}).bounds(cx - 100, y, 98, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Move HUD"),
				b -> minecraft.setScreen(new HudEditScreen(this))).bounds(cx + 2, y, 98, 20).build());
		y += ROW + 6;

		// --- tick selector ---
		tickRowY = y;
		addRenderableWidget(Button.builder(Component.literal("<"), b -> {
			selected = (selected + SpacingConfig.STYLE_COUNT - 1) % SpacingConfig.STYLE_COUNT;
			rebuildWidgets();
		}).bounds(cx - 100, y, 20, 20).build());
		addRenderableWidget(Button.builder(Component.literal(">"), b -> {
			selected = (selected + 1) % SpacingConfig.STYLE_COUNT;
			rebuildWidgets();
		}).bounds(cx + 80, y, 20, 20).build());
		y += ROW;

		// --- sound ---
		addRenderableWidget(Button.builder(Component.literal("<"), b -> cycleSound(style, -1))
				.bounds(cx - 100, y, 20, 20).build());
		soundButton = addRenderableWidget(Button.builder(soundLabel(style), b -> SpacingSounds.play(style))
				.bounds(cx - 78, y, 156, 20).build());
		addRenderableWidget(Button.builder(Component.literal(">"), b -> cycleSound(style, 1))
				.bounds(cx + 80, y, 20, 20).build());
		y += ROW;

		addRenderableWidget(new ValueSlider(cx - 100, y, W, 20, "Volume", "", 0.0, 1.0, style.volume, 0.05, 2,
				v -> style.volume = (float) v));
		y += ROW;
		addRenderableWidget(new ValueSlider(cx - 100, y, W, 20, "Pitch", "", 0.5, 2.0, style.pitch, 0.05, 2,
				v -> style.pitch = (float) v));
		y += ROW;

		// --- colour ---
		colourRowY = y;
		EditBox hex = new EditBox(font, cx - 100, y, 80, 20, Component.literal("Colour"));
		hex.setMaxLength(7);
		hex.setValue(style.color);
		hex.setResponder(text -> {
			if (text.matches("#?[0-9a-fA-F]{6}")) {
				style.color = text.startsWith("#") ? text : "#" + text;
			}
		});
		addRenderableWidget(hex);
		y += ROW;

		addRenderableWidget(Button.builder(Component.literal("Copy to all later ticks"), b -> {
			for (int i = selected + 1; i < SpacingConfig.STYLE_COUNT; i++) {
				cfg.ticks[i].copyFrom(style);
			}
		}).bounds(cx - 100, y, W, 20).build());
		y += ROW + 6;

		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
				.bounds(cx - 100, y, W, 20).build());
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.render(g, mouseX, mouseY, partialTick);
		int cx = width / 2;
		String label = selected == SpacingConfig.STYLE_COUNT - 1
				? "Hit on tick " + selected + " and later"
				: "Hit on tick " + selected;
		g.drawCenteredString(font, label, cx, tickRowY + 6, 0xFFFFFFFF);

		SpacingConfig.TickStyle style = SpacingConfig.get().ticks[selected];
		g.fill(cx - 14, colourRowY + 2, cx + 6, colourRowY + 18, style.parsedColor());
		g.drawString(font, "hex colour", cx + 12, colourRowY + 6, 0xFFAAAAAA, false);
	}

	@Override
	public void onClose() {
		SpacingConfig.save();
		super.onClose();
	}

	private void cycleSound(SpacingConfig.TickStyle style, int dir) {
		int n = SpacingSounds.PRESETS.length;
		int i = SpacingSounds.indexOf(style.sound);
		int next = i < 0 ? (dir > 0 ? 0 : n - 1) : (i + dir + n) % n;
		style.sound = SpacingSounds.PRESETS[next].id();
		soundButton.setMessage(soundLabel(style));
		SpacingSounds.play(style);
	}

	private static Component soundLabel(SpacingConfig.TickStyle style) {
		return Component.literal("Sound: " + SpacingSounds.nameOf(style.sound));
	}

	private static Component onOff(String name, boolean on) {
		return Component.literal(name + ": " + (on ? "ON" : "OFF"));
	}

	/** Slider with a label, a range and a step. */
	private static class ValueSlider extends AbstractSliderButton {
		private final String label;
		private final String suffix;
		private final double min;
		private final double max;
		private final double step;
		private final int decimals;
		private final DoubleConsumer onChange;

		ValueSlider(int x, int y, int w, int h, String label, String suffix, double min, double max,
					double current, double step, int decimals, DoubleConsumer onChange) {
			super(x, y, w, h, Component.empty(), (current - min) / (max - min));
			this.label = label;
			this.suffix = suffix;
			this.min = min;
			this.max = max;
			this.step = step;
			this.decimals = decimals;
			this.onChange = onChange;
			updateMessage();
		}

		private double actual() {
			double raw = min + value * (max - min);
			double snapped = Math.round(raw / step) * step;
			return Math.max(min, Math.min(max, snapped));
		}

		@Override
		protected void updateMessage() {
			if (label == null) {
				return; // called from the super constructor before our fields exist
			}
			String number = decimals == 0 ? Integer.toString((int) Math.round(actual()))
					: String.format("%." + decimals + "f", actual());
			setMessage(Component.literal(label + ": " + number + suffix));
		}

		@Override
		protected void applyValue() {
			onChange.accept(actual());
		}
	}
}
