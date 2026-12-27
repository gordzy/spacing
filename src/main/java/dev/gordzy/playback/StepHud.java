package dev.gordzy.playback;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** On-screen status while recording, playing or stepping. */
public final class StepHud {
	private static final String[] NAMES = {"W", "A", "S", "D", "JUMP", "SNEAK", "SPRINT"};

	public static void draw(GuiGraphics g) {
		Minecraft mc = Minecraft.getInstance();
		int total = Engine.macro.frames.size();
		switch (Engine.state) {
			case RECORDING -> {
				line(g, mc, 4, String.format(java.util.Locale.ROOT, "\u25cf REC %s  %.1fs", Engine.name, total / 20.0), 0xFFFF5555);
				line(g, mc, 16, "R stop", 0xFFAAAAAA);
			}
			case STARTING, PLAYING, PAUSED -> {
				boolean paused = Engine.state == Engine.State.PAUSED;
				line(g, mc, 4, (paused ? "|| PAUSED " : "\u25b6 PLAYING ") + Engine.name + "  "
						+ Math.max(0, Engine.tick + 1) + " / " + total, 0xFF55FF55);
				line(g, mc, 16, paused ? "B resume  N step  V stop" : "B pause  V stop", 0xFFAAAAAA);
			}
			case STEPPING -> step(g, mc);
			default -> {
			}
		}
	}

	private static void step(GuiGraphics g, Minecraft mc) {
		Macro.Frame f = Engine.draft;
		if (f == null) return;
		StringBuilder inputs = new StringBuilder();
		for (int i = 0; i < NAMES.length; i++) if (f.held[i]) inputs.append(NAMES[i]).append(' ');
		if (f.held[Macro.ATTACK]) inputs.append(f.clicks[Macro.CLICK_ATTACK] > 0 ? "ATTACK-CLICK " : "ATTACK-HOLD ");
		if (f.held[Macro.USE]) inputs.append(f.clicks[Macro.CLICK_USE] > 0 ? "USE-CLICK " : "USE-HOLD ");
		if (f.clicks[Macro.CLICK_DROP] > 0) inputs.append("DROP ");
		if (f.clicks[Macro.CLICK_SWAP] > 0) inputs.append("SWAP ");
		line(g, mc, 4, "EDITING " + Engine.name + "  tick " + (Engine.tick + 2) + " / " + Engine.macro.frames.size(), 0xFFFFFF55);
		line(g, mc, 16, "Next tick: " + (inputs.isEmpty() ? "nothing" : inputs.toString()) + " | slot " + (f.slot + 1), 0xFFFFFFFF);
		line(g, mc, 28, Engine.freecam ? "FREE CAMERA: move with your keys, U to return"
				: "Tap keys to switch them on or off", 0xFFAAAAAA);
		if (!Engine.freecam) line(g, mc, 40, "N forward  J back  U camera  R record  V play  K menu", 0xFFAAAAAA);
	}

	private static void line(GuiGraphics g, Minecraft mc, int y, String text, int color) {
		g.drawString(mc.font, text, 4, y, color);
	}
}
