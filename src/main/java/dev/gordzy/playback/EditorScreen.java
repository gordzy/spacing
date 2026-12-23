package dev.gordzy.playback;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/** Piano roll: one row per input, one column per tick. */
public class EditorScreen extends Screen {
	private static final String[] ROWS = {"Forward", "Left", "Back", "Right", "Jump", "Sneak", "Sprint",
			"Attack hold", "Use hold", "Attack click", "Use click", "Drop", "Swap hands", "Hotbar slot",
			"Yaw 1", "Yaw 2", "Yaw 3", "Pitch 1", "Pitch 2", "Pitch 3"};
	private static final int SLOT_ROW = 13, YAW_ROW = 14, PITCH_ROW = 17;
	private static final int LABEL = 70, CELL = 26, TOP = 14;

	private static final Deque<List<Macro.Frame>> UNDO = new ArrayDeque<>();
	private static Macro undoOwner;

	private static int scroll;
	private static int selected;
	private int rowHeight = 10;
	private boolean painting;
	private boolean paintValue;
	private int paintRow;

	public EditorScreen() {
		super(Component.literal("PlaybackV1 editor"));
	}

	@Override
	protected void init() {
		Engine.stop();
		if (undoOwner != Engine.macro) {
			UNDO.clear();
			undoOwner = Engine.macro;
			scroll = 0;
			selected = 0;
		}
		rowHeight = Math.max(8, Math.min(12, (height - TOP - 62) / ROWS.length));

		addRenderableWidget(Button.builder(Component.literal("Library"), b -> minecraft.setScreen(new LibraryScreen()))
				.bounds(width - 104, 1, 50, 12).build());
		addRenderableWidget(Button.builder(Component.literal("Text"), b -> minecraft.setScreen(new TextScreen()))
				.bounds(width - 52, 1, 50, 12).build());
		int w = Math.min(100, (width - 10) / 4);
		int x = (width - w * 4) / 2;
		int y = height - 44;
		button(x, y, w, "Play all", () -> run(-1, -1));
		button(x + w, y, w, "Play to tick", () -> run(selected, -1));
		button(x + w * 2, y, w, "Record from tick", () -> run(-1, selected));
		button(x + w * 3, y, w, "Undo", this::undo);
		y += 22;
		button(x, y, w, "Insert tick", this::insert);
		button(x + w, y, w, "Delete tick", this::delete);
		addRenderableWidget(Button.builder(Component.literal(smoothLabel()), b -> {
			Engine.perTick = switch (Engine.perTick) {
				case 3 -> 6;
				case 6 -> 12;
				case 12 -> 0;
				default -> 3;
			};
			b.setMessage(Component.literal(smoothLabel()));
		}).bounds(x + w * 2, y, w, 20).build());
		addRenderableWidget(Button.builder(Component.literal(curveLabel()), b -> {
			Engine.curve = !Engine.curve;
			b.setMessage(Component.literal(curveLabel()));
		}).bounds(x + w * 3, y, w, 20).build());
	}

	private static String smoothLabel() {
		return "Camera: " + switch (Engine.perTick) {
			case 3 -> "60 fps";
			case 6 -> "120 fps";
			case 12 -> "240 fps";
			default -> "max";
		};
	}

	private static String curveLabel() {
		return "Curve: " + (Engine.curve ? "smooth" : "straight");
	}

	private void button(int x, int y, int w, String label, Runnable action) {
		addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(x, y, w, 20).build());
	}

	private void run(int pause, int takeover) {
		if (frames().isEmpty()) return;
		onClose();
		Engine.play(pause, takeover);
	}

	private List<Macro.Frame> frames() {
		return Engine.macro.frames;
	}

	private void snapshot() {
		UNDO.push(Engine.macro.copyFrames());
		while (UNDO.size() > 50) UNDO.removeLast();
	}

	private void undo() {
		if (!UNDO.isEmpty()) Engine.macro.frames = UNDO.pop();
		clampView();
	}

	private void insert() {
		snapshot();
		if (frames().isEmpty()) {
			Engine.macro.hasStart = false;
			frames().add(new Macro.Frame());
		} else {
			frames().add(selected, frames().get(selected).copy());
		}
	}

	private void delete() {
		if (frames().isEmpty()) return;
		snapshot();
		frames().remove(selected);
		clampView();
	}

	private int visible() {
		return Math.max(1, (width - LABEL) / CELL);
	}

	private void clampView() {
		selected = Math.max(0, Math.min(selected, frames().size() - 1));
		scroll = Math.max(0, Math.min(scroll, frames().size() - 1));
	}

	private int column(double mouseX) {
		if (mouseX < LABEL) return -1;
		int i = scroll + (int) ((mouseX - LABEL) / CELL);
		return i < frames().size() ? i : -1;
	}

	private int row(double mouseY) {
		if (mouseY < TOP) return -1;
		int r = (int) ((mouseY - TOP) / rowHeight);
		return r < ROWS.length ? r : -1;
	}

	private static boolean isToggle(int row) {
		return row < SLOT_ROW;
	}

	private static boolean get(Macro.Frame f, int row) {
		return row < Macro.HELD ? f.held[row] : f.clicks[row - Macro.HELD] > 0;
	}

	private static void set(Macro.Frame f, int row, boolean value) {
		if (row < Macro.HELD) {
			f.held[row] = value;
		} else {
			f.clicks[row - Macro.HELD] = value ? 1 : 0;
		}
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
		super.render(g, mouseX, mouseY, partialTick);
		if (frames().isEmpty()) {
			g.drawCenteredString(font, "Empty macro. Press Insert tick to start.",
					width / 2, height / 2 - 20, 0xFFFFFFFF);
			return;
		}
		g.drawString(font, "Tick " + (selected + 1) + "/" + frames().size(), 4, 3, 0xFFFFFF55);
		for (int r = 0; r < ROWS.length; r++) {
			g.drawString(font, ROWS[r], 4, TOP + r * rowHeight + (rowHeight - 8) / 2, 0xFFFFFFFF);
		}
		for (int c = 0; c < visible() && scroll + c < frames().size(); c++) {
			int i = scroll + c;
			Macro.Frame f = frames().get(i);
			int x = LABEL + c * CELL;
			if (i % 5 == 0 || i == selected) g.drawString(font, String.valueOf(i + 1), x + 2, 3, 0xFFAAAAAA);
			for (int r = 0; r < ROWS.length; r++) {
				int y = TOP + r * rowHeight;
				int color = i == selected ? 0x80606060 : 0x60303030;
				if (isToggle(r) && get(f, r)) color = r < Macro.HELD ? 0xFF3FA34D : 0xFFD9822B;
				g.fill(x, y, x + CELL - 1, y + rowHeight - 1, color);
				String text = null;
				if (r == SLOT_ROW) text = String.valueOf(f.slot + 1);
				else if (r >= PITCH_ROW) text = String.valueOf(Math.round(f.pitch[r - PITCH_ROW]));
				else if (r >= YAW_ROW) text = String.valueOf(Math.round(wrap(f.yaw[r - YAW_ROW])));
				if (text != null) g.drawCenteredString(font, text, x + CELL / 2, y + (rowHeight - 8) / 2, 0xFFDDDDDD);
			}
		}
	}

	private static float wrap(float degrees) {
		float d = degrees % 360f;
		if (d >= 180f) d -= 360f;
		if (d < -180f) d += 360f;
		return d;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (super.mouseClicked(event, doubleClick)) return true;
		int c = column(event.x());
		if (c < 0) return false;
		selected = c;
		int r = row(event.y());
		if (r >= 0 && isToggle(r)) {
			snapshot();
			painting = true;
			paintRow = r;
			paintValue = !get(frames().get(c), r);
			set(frames().get(c), r, paintValue);
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
		if (painting) {
			int c = column(event.x());
			if (c >= 0) {
				selected = c;
				set(frames().get(c), paintRow, paintValue);
			}
			return true;
		}
		return super.mouseDragged(event, dragX, dragY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		painting = false;
		return super.mouseReleased(event);
	}

	/** Scroll over a slot or camera cell to change it (Shift = fine). Anywhere else scrolls the timeline. */
	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		int c = column(mouseX);
		int r = row(mouseY);
		double amount = scrollY != 0 ? scrollY : scrollX;
		int dir = (int) Math.signum(amount);
		if (dir == 0) return true;
		if (c >= 0 && r >= SLOT_ROW && scrollY != 0) {
			snapshot();
			selected = c;
			Macro.Frame f = frames().get(c);
			float step = minecraft.hasShiftDown() ? 0.1f : 1f;
			if (r == SLOT_ROW) {
				f.slot = Math.floorMod(f.slot - dir, 9);
			} else if (r >= PITCH_ROW) {
				int i = r - PITCH_ROW;
				f.pitch[i] = Math.max(-90f, Math.min(90f, f.pitch[i] + dir * step));
			} else {
				f.yaw[r - YAW_ROW] += dir * step;
			}
		} else {
			scroll -= dir * 3;
			clampView();
		}
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.key();
		if (key == GLFW.GLFW_KEY_Z && event.hasControlDown()) {
			undo();
			return true;
		}
		if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) {
			selected += key == GLFW.GLFW_KEY_LEFT ? -1 : 1;
			selected = Math.max(0, Math.min(selected, frames().size() - 1));
			if (selected < scroll) scroll = selected;
			if (selected >= scroll + visible()) scroll = selected - visible() + 1;
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		Engine.save();
		super.onClose();
	}
}
