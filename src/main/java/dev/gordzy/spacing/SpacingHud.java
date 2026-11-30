package dev.gordzy.spacing;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;

public final class SpacingHud {
	private static final int PAD = 3;

	private SpacingHud() {}

	public static void init() {
		HudElementRegistry.addLast(
				Identifier.fromNamespaceAndPath(SpacingMod.MOD_ID, "spacing_display"),
				SpacingHud::render);
	}

	private static void render(GuiGraphics g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		SpacingConfig cfg = SpacingConfig.get();
		if (!cfg.enabled || mc.options.hideGui || mc.screen instanceof HudEditScreen) {
			return; // the editor draws its own copy
		}
		draw(g, mc.font, SpacingTracker.getLastResult());
	}

	/** Draws the display centred on the configured position. value < 0 means "no result yet". */
	public static void draw(GuiGraphics g, Font font, int value) {
		SpacingConfig cfg = SpacingConfig.get();
		String text = cfg.prefix + (value < 0 ? cfg.emptyText : Integer.toString(value));
		int w = font.width(text);
		int h = font.lineHeight;

		var pose = g.pose();
		pose.pushMatrix();
		pose.translate(cfg.x * g.guiWidth(), cfg.y * g.guiHeight());
		pose.scale(cfg.scale, cfg.scale);

		int left = -(w / 2);
		if (cfg.background) {
			g.fill(left - PAD, -PAD, left + w + PAD, h + PAD, 0x80000000);
		}
		g.drawString(font, text, left, 0, colorFor(cfg, value), cfg.shadow);

		pose.popMatrix();
	}

	private static int colorFor(SpacingConfig cfg, int value) {
		if (!cfg.colorByValue || value < 0) {
			return cfg.parsedColor();
		}
		if (value <= cfg.goodMax) return 0xFF55FF55;
		if (value <= cfg.okMax) return 0xFFFFFF55;
		return 0xFFFF5555;
	}
}
