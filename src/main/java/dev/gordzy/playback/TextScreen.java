package dev.gordzy.playback;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Edit the current macro as text, or paste an AutoHotkey script. */
public class TextScreen extends Screen {
	private MultiLineEditBox box;
	private String text;
	private String status = "";

	public TextScreen() {
		super(Component.literal("Macro text"));
	}

	@Override
	protected void init() {
		if (box != null) text = box.getValue();
		if (text == null) text = Script.write(Engine.macro);
		box = MultiLineEditBox.builder().setX(10).setY(18)
				.build(font, width - 20, height - 62, Component.literal("Macro text"));
		box.setValue(text);
		addRenderableWidget(box);

		int w = Math.min(100, (width - 10) / 3);
		int x = (width - w * 3) / 2;
		addRenderableWidget(Button.builder(Component.literal("Apply"), b -> apply())
				.bounds(x, height - 26, w, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Paste over"), b ->
				box.setValue(minecraft.keyboardHandler.getClipboard()))
				.bounds(x + w, height - 26, w, 20).build());
		addRenderableWidget(Button.builder(Component.literal("Back"), b -> minecraft.setScreen(new LibraryScreen()))
				.bounds(x + w * 2, height - 26, w, 20).build());
	}

	private void apply() {
		status = importText(Engine.name, box.getValue());
	}

	/** Parses the text into the named macro and saves it. */
	static String importText(String name, String source) {
		var mc = net.minecraft.client.Minecraft.getInstance();
		double s = mc.options.sensitivity().get() * 0.6 + 0.2;
		float degrees = (float) (s * s * s * 8 * 0.15);
		Script.Result result = Script.parse(source, mc.player.getYRot(), mc.player.getXRot(), degrees);
		if (result.macro().frames.isEmpty()) return "Nothing usable in that text";
		Macro made = result.macro();
		Macro old = Engine.macro;
		if (name.equals(Engine.name) && old.hasStart && !old.frames.isEmpty()) {
			// Editing this macro: keep where it starts.
			made.hasStart = true;
			made.x = old.x;
			made.y = old.y;
			made.z = old.z;
			made.dimension = old.dimension;
			Engine.stop();
			Engine.macro = made;
			Engine.tick = -1;
		} else {
			Engine.use(name, made);
		}
		Engine.save();
		String status = "Saved " + name + ": " + result.macro().frames.size() + " ticks";
		if (!result.skipped().isEmpty()) {
			status += ", skipped " + result.skipped().size() + " (first: " + result.skipped().get(0) + ")";
		}
		return status;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.render(g, mouseX, mouseY, partialTick);
		g.drawString(font, Engine.name, 10, 6, 0xFFFFFF55);
		g.drawCenteredString(font, status, width / 2, height - 40, 0xFFFFFFFF);
	}
}
