package dev.gordzy.playback;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

/** All your macros. */
public class LibraryScreen extends Screen {
	private EditBox nameBox;
	private String typed;
	private String status = "";
	private int page;

	public LibraryScreen() {
		super(Component.literal("Macro library"));
	}

	@Override
	protected void init() {
		Engine.stop();
		typed = nameBox == null ? Engine.name : nameBox.getValue();
		nameBox = new EditBox(font, width / 2 - 150, 20, 300, 18, Component.literal("Name"));
		nameBox.setMaxLength(40);
		nameBox.setValue(typed);
		addRenderableWidget(nameBox);

		int x = width / 2 - 150;
		button(x, 42, "New", () -> {
			if (free()) switchTo(typedName(), new Macro(), false);
		});
		button(x + 75, 42, "Save as", () -> {
			if (typedName().isEmpty()) return;
			Store.save(typedName(), Engine.macro);
			Engine.name = typedName();
			rebuildWidgets();
		});
		button(x + 150, 42, "Rename", () -> {
			if (!free() || Engine.macro.frames.isEmpty()) return;
			Store.delete(Engine.name);
			Engine.name = typedName();
			Engine.save();
			rebuildWidgets();
		});
		button(x + 225, 42, "Delete", () -> {
			Store.delete(Engine.name);
			switchTo("untitled", new Macro(), true);
		});
		button(x, 64, "Edit as text", () -> minecraft.setScreen(new TextScreen()));
		button(x + 75, 64, "From clipboard", () -> {
			if (free()) {
				status = TextScreen.importText(typedName(), minecraft.keyboardHandler.getClipboard());
				rebuildWidgets();
			}
		});
		button(x + 150, 64, "Import files", this::importFiles);
		button(x + 225, 64, "Open folder", () -> Util.getPlatform().openPath(Store.importDir()));

		List<String> names = new ArrayList<>(Arrays.asList(Store.list().split(", ")));
		names.removeIf(String::isEmpty);
		int rows = Math.max(1, (height - 130) / 22);
		int pages = Math.max(1, (names.size() + rows * 2 - 1) / (rows * 2));
		page = Math.floorMod(page, pages);
		for (int i = 0; i < rows * 2 && page * rows * 2 + i < names.size(); i++) {
			String name = names.get(page * rows * 2 + i);
			String label = name.equals(Engine.name) ? "> " + name + " <" : name;
			addRenderableWidget(Button.builder(Component.literal(label), b -> {
				Macro loaded = Store.load(name);
				if (loaded != null) switchTo(name, loaded, true);
			}).bounds(x + (i % 2) * 150, 90 + (i / 2) * 22, 148, 20).build());
		}
		if (pages > 1) {
			button(x, height - 26, "More (" + (page + 1) + "/" + pages + ")", () -> {
				page++;
				rebuildWidgets();
			});
		}
		button(x + 225, height - 26, "Done", this::onClose);
		addRenderableWidget(Button.builder(Component.literal(resetLabel()), b -> {
			Engine.toggleResetWorld();
			b.setMessage(Component.literal(resetLabel()));
		}).bounds(x + 75, height - 26, 148, 20).build());
	}

	private static String resetLabel() {
		return "Reset world: " + (Engine.resetWorld ? "ON" : "OFF");
	}

	private void button(int x, int y, String label, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, 73, 20).build());
	}

	private String typedName() {
		return nameBox.getValue().trim().replaceAll("[^A-Za-z0-9_-]", "_");
	}

	/** Stops you overwriting a macro by accident. */
	private boolean free() {
		if (typedName().isEmpty() || Store.exists(typedName())) {
			status = "Type a new name in the box first";
			return false;
		}
		return true;
	}

	private void switchTo(String name, Macro macro, boolean keepStatus) {
		Engine.use(name, macro);
		status = keepStatus ? "Selected " + name : "New macro " + name;
		nameBox.setValue(name);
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
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.render(g, mouseX, mouseY, partialTick);
		g.drawCenteredString(font, "Macro library", width / 2, 7, 0xFFFFFFFF);
		g.drawCenteredString(font, status, width / 2, height - 40, 0xFFFFFF55);
	}
}
