package dev.gordzy.playback;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Shows what the next tick will do while editing in the world. */
public final class StepHud {
	private static final String[] NAMES = {"W", "A", "S", "D", "JUMP", "SNEAK", "SPRINT"};

	public static void draw(GuiGraphics g) {
		if (Engine.state != Engine.State.STEPPING || Engine.draft == null) return;
		Minecraft mc = Minecraft.getInstance();
		Macro.Frame f = Engine.draft;
		StringBuilder inputs = new StringBuilder();
		for (int i = 0; i < NAMES.length; i++) if (f.held[i]) inputs.append(NAMES[i]).append(' ');
		if (f.held[Macro.ATTACK]) inputs.append(f.clicks[Macro.CLICK_ATTACK] > 0 ? "ATTACK-CLICK " : "ATTACK-HOLD ");
		if (f.held[Macro.USE]) inputs.append(f.clicks[Macro.CLICK_USE] > 0 ? "USE-CLICK " : "USE-HOLD ");
		if (f.clicks[Macro.CLICK_DROP] > 0) inputs.append("DROP ");
		if (f.clicks[Macro.CLICK_SWAP] > 0) inputs.append("SWAP ");
		line(g, mc, 4, Engine.name + "  tick " + (Engine.tick + 2) + " / " + Engine.macro.frames.size(), 0xFFFFFF55);
		line(g, mc, 16, "Next: " + (inputs.isEmpty() ? "nothing" : inputs.toString()) + " | slot " + (f.slot + 1), 0xFFFFFFFF);
		line(g, mc, 28, Engine.freecam ? "FREE CAMERA: move with your keys, U to return"
				: "Tap keys to toggle | N forward  J back  U camera  R record  V play  K exit", 0xFFAAAAAA);
	}

	private static void line(GuiGraphics g, Minecraft mc, int y, String text, int color) {
		g.drawString(mc.font, text, 4, y, color);
	}
}
