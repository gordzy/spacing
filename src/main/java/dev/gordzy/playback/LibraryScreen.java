package dev.gordzy.playback;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** The main menu: macros on the left, what you can do with the selected one on the right. */
public class LibraryScreen extends Screen {
	private EditBox nameBox;
	private String status = "Pick a macro, or press Record";
	private int scroll;
	private boolean confirmDelete;

	public LibraryScreen() {
		super(Component.literal("PlaybackV1"));
	}

	private int left() {
		return width / 2 - 158;
	}

	@Override
	protected void init() {
		Engine.stop();
		if (Engine.macro.frames.isEmpty() && Store.exists(Engine.name)) {
			Macro saved = Store.load(Engine.name);
			if (saved != null) Engine.use(Engine.name, saved);
		}
		boolean single = minecraft.getSingleplayerServer() != null;
		boolean has = !Engine.macro.frames.isEmpty();

		// Macro list
		List<String> names = names();
		int rows = rows();
		scroll = Math.max(0, Math.min(scroll, names.size() - rows));
		for (int i = 0; i < rows && scroll + i < names.size(); i++) {
			String name = names.get(scroll + i);
			String label = name.equals(Engine.name) ? "\u00a7e> " + name : name;
			add(left(), 36 + i * 20, 100, label, "Select " + name, () -> {
				Macro loaded = Store.load(name);
				if (loaded == null) return;
				Engine.use(name, loaded);
				status = "Selected " + name;
				rebuildWidgets();
			});
		}

		int x = left() + 108;
		nameBox = new EditBox(font, x, 24, 208, 16, Component.literal("Name"));
		nameBox.setMaxLength(40);
		nameBox.setValue(Engine.name);
		addRenderableWidget(nameBox);

		add(x, 56, 68, "\u00a7cRecord", single ? "Starts straight away. Press R to stop." : "Singleplayer only", () -> {
			onClose();
			Engine.toggleRecord();
		}).active = single;
		add(x + 70, 56, 68, "\u00a7aPlay", single ? "Replay the selected macro (V)" : "Singleplayer only", () -> {
			onClose();
			Engine.togglePlay();
		}).active = single && has;
		add(x + 140, 56, 68, "\u00a7bEdit", single ? "Go through it tick by tick in your world (N forward, J back)"
				: "Timeline editor", () -> {
			if (single) {
				onClose();
				Engine.enterStepMode();
			} else {
				minecraft.setScreen(new EditorScreen());
			}
		});

		add(x, 80, 68, "New", "Start an empty macro", () -> {
			Engine.use(freeName("macro"), new Macro());
			status = "New macro. Type a name and press Rename if you like.";
			rebuildWidgets();
		});
		add(x + 70, 80, 68, "Rename", "Type a new name above, then press this", this::rename);
		add(x + 140, 80, 68, "Duplicate", "Make a copy of this macro", () -> {
			String copy = freeName(Engine.name + "_copy");
			Store.save(copy, Engine.macro);
			Engine.use(copy, Store.load(copy));
			status = "Copied to " + copy;
			rebuildWidgets();
		}).active = has;

		add(x, 104, 68, "Edit text", "See and change the macro as lines of text", () ->
				minecraft.setScreen(new TextScreen()));
		add(x + 70, 104, 68, "Paste in", "Make a new macro from copied text or AHK", () -> {
			status = TextScreen.importText(freeName("pasted"), minecraft.keyboardHandler.getClipboard());
			rebuildWidgets();
		});
		add(x + 140, 104, 68, confirmDelete ? "\u00a7cSure?" : "Delete", "Delete this macro", () -> {
			if (!confirmDelete) {
				confirmDelete = true;
				rebuildWidgets();
				return;
			}
			confirmDelete = false;
			Store.delete(Engine.name);
			status = "Deleted " + Engine.name;
			Engine.use("untitled", new Macro());
			rebuildWidgets();
		}).active = has;

		add(x, 128, 103, "Import files", "Load .txt and .ahk files from the import folder", this::importFiles);
		add(x + 105, 128, 103, "Open folder", "Where to drop files to import", () ->
				Util.getPlatform().openPath(Store.importDir()));

		// Settings
		toggle(x, 154, 208, this::resetLabel,
				"ON: go to the recorded start and undo the last run. OFF: play from where you stand.",
				Engine::toggleResetWorld);
		toggle(x, 176, 103, () -> "Camera: " + switch (Engine.perTick) {
			case 3 -> "60 fps";
			case 6 -> "120 fps";
			case 12 -> "240 fps";
			default -> "max";
		}, "How often the camera moves during playback", () -> Engine.perTick = switch (Engine.perTick) {
			case 3 -> 6;
			case 6 -> 12;
			case 12 -> 0;
			default -> 3;
		});
		toggle(x + 105, 176, 103, () -> "Turns: " + (Engine.curve ? "smooth" : "straight"),
				"Smooth curves the camera between recorded points", () -> Engine.curve = !Engine.curve);

		add(width / 2 - 50, height - 24, 100, "Done", "", this::onClose);
	}

	private String resetLabel() {
		return "Reset world: " + (Engine.resetWorld ? "ON" : "OFF");
	}

	private Button add(int x, int y, int w, String label, String tip, Runnable action) {
		Button.Builder b = Button.builder(Component.literal(label), button -> action.run()).bounds(x, y, w, 18);
		if (!tip.isEmpty()) b.tooltip(Tooltip.create(Component.literal(tip)));
		return addRenderableWidget(b.build());
	}

	private void toggle(int x, int y, int w, java.util.function.Supplier<String> label, String tip, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(label.get()), b -> {
			action.run();
			b.setMessage(Component.literal(label.get()));
		}).bounds(x, y, w, 18).tooltip(Tooltip.create(Component.literal(tip))).build());
	}

	private int rows() {
		return Math.max(1, (height - 80) / 20);
	}

	private static List<String> names() {
		List<String> names = new ArrayList<>(Arrays.asList(Store.list().split(", ")));
		names.removeIf(String::isEmpty);
		return names;
	}

	private static String freeName(String base) {
		if (base.endsWith("_copy") && !Store.exists(base)) return base;
		int i = 1;
		while (Store.exists(base + i)) i++;
		return base + i;
	}

	private void rename() {
		String name = nameBox.getValue().trim().replaceAll("[^A-Za-z0-9_-]", "_");
		if (name.isEmpty() || name.equals(Engine.name) || Store.exists(name)) {
			status = "Type a name that isn't taken, then press Rename";
			return;
		}
		Store.delete(Engine.name);
		Engine.name = name;
		Engine.save();
		status = "Renamed to " + name;
		rebuildWidgets();
	}

	private void importFiles() {
		int count = 0;
		try (Stream<Path> files = Files.list(Store.importDir())) {
			for (Path p : files.toList()) {
				String file = p.getFileName().toString();
				if (!file.matches("(?i).*\\.(txt|ahk)")) continue;
				String name = file.substring(0, file.lastIndexOf('.')).replaceAll("[^A-Za-z0-9_-]", "_");
				if (Store.exists(name)) continue;
				status = TextScreen.importText(name, Files.readString(p));
				count++;
			}
		} catch (IOException e) {
			status = "Could not read the import folder";
			return;
		}
		if (count == 0) status = "No new .txt or .ahk files in the folder";
		rebuildWidgets();
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		if (mouseX < left() + 104) {
			scroll -= (int) Math.signum(scrollY);
			rebuildWidgets();
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.render(g, mouseX, mouseY, partialTick);
		g.drawCenteredString(font, "PlaybackV1", width / 2, 7, 0xFFFFFFFF);
		g.drawString(font, "Your macros", left(), 25, 0xFFAAAAAA);
		if (names().isEmpty()) g.drawString(font, "None yet", left(), 40, 0xFF777777);
		int ticks = Engine.macro.frames.size();
		String info = ticks == 0 ? "Empty" : String.format(Locale.ROOT, "%.1f seconds  (%d ticks)", ticks / 20.0, ticks);
		g.drawString(font, info, left() + 108, 44, 0xFFAAAAAA);
		g.drawCenteredString(font, status, width / 2, height - 36, 0xFFFFFF55);
	}
}
