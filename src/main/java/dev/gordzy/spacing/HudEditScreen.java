package dev.gordzy.spacing;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Open with /spacing. Drag anywhere to move the display, scroll to resize it.
 * Everything else is in config/spacingtimer.json.
 */
public class HudEditScreen extends Screen {
	private final Screen parent;

	public HudEditScreen(Screen parent) {
		super(Component.literal("Spacing Timer HUD"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		addRenderableWidget(Button.builder(Component.literal("Reset"), b -> {
			SpacingConfig cfg = SpacingConfig.get();
			SpacingConfig defaults = new SpacingConfig();
			cfg.x = defaults.x;
			cfg.y = defaults.y;
			cfg.scale = defaults.scale;
		}).bounds(width / 2 - 105, height - 30, 100, 20).build());

		addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose())
				.bounds(width / 2 + 5, height - 30, 100, 20).build());
	}

	/** No dim or blur, so you can see exactly where the display sits. */
	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.render(g, mouseX, mouseY, partialTick);
		int shown = SpacingTracker.getLastResult();
		SpacingHud.draw(g, font, shown < 0 ? 1 : shown); // sample number so colours are visible
		g.drawCenteredString(font, Component.literal("Drag to move, scroll to resize"), width / 2, 20, 0xFFFFFFFF);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (super.mouseDragged(event, dragX, dragY)) {
			return true;
		}
		SpacingConfig cfg = SpacingConfig.get();
		cfg.x = clamp01(cfg.x + (float) (dragX / width));
		cfg.y = clamp01(cfg.y + (float) (dragY / height));
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		SpacingConfig cfg = SpacingConfig.get();
		cfg.scale = Math.max(0.25f, Math.min(6f, cfg.scale + (float) scrollY * 0.1f));
		return true;
	}

	@Override
	public void onClose() {
		SpacingConfig.save();
		minecraft.setScreen(parent);
	}

	private static float clamp01(float v) {
		return Math.max(0f, Math.min(1f, v));
	}
}
