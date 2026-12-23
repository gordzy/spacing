package dev.gordzy.playback;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Text macros: PlaybackV1 lines, plus a subset of AutoHotkey. */
public final class Script {
	private static final int MAX = 24000;
	private static final String[] HELD = {"w", "a", "s", "d", "jump", "sneak", "sprint", "attack", "use"};
	private static final String[] CLICKS = {"lclick", "rclick", "drop", "swap"};
	private static final Pattern NATIVE = Pattern.compile("^(\\d+)(\\s+.*)?$");
	private static final Pattern SEND = Pattern.compile("^send(?:input|play|event)?\\b[\\s,]*(.*)$", Pattern.CASE_INSENSITIVE);
	private static final Pattern TOKEN = Pattern.compile("\\{([^}]+)\\}|(.)");

	private final Macro macro = new Macro();
	private final Macro.Frame live = new Macro.Frame();
	private double sleepCarry;
	private float yaw, pitch;
	private final float degreesPerPixel;
	public final List<String> skipped = new ArrayList<>();

	private Script(float yaw, float pitch, float degreesPerPixel) {
		this.yaw = yaw;
		this.pitch = pitch;
		this.degreesPerPixel = degreesPerPixel;
		macro.hasStart = false;
	}

	public record Result(Macro macro, List<String> skipped) {
	}

	public static Result parse(String text, float yaw, float pitch, float degreesPerPixel) {
		Script s = new Script(yaw, pitch, degreesPerPixel);
		s.run(text.split("\\R"), 0, text.split("\\R").length);
		for (boolean h : s.live.held) {
			if (h) {
				s.emit(1);
				break;
			}
		}
		if (s.pendingClicks()) s.emit(1);
		return new Result(s.macro, s.skipped);
	}

	private static String clean(String line) {
		int comment = line.startsWith(";") || line.startsWith("#") ? 0 : line.indexOf(" ;");
		return (comment >= 0 ? line.substring(0, comment) : line).trim();
	}

	private void run(String[] lines, int from, int to) {
		for (int i = from; i < to && macro.frames.size() < MAX; i++) {
			String line = clean(lines[i].trim());
			String low = line.toLowerCase(Locale.ROOT);
			if (line.isEmpty() || low.equals("{") || low.equals("}") || low.equals("return")
					|| low.equals("exitapp") || low.endsWith("::")) continue;
			try {
				if (low.startsWith("loop")) {
					String n = low.substring(4).replaceAll("[^0-9]", "");
					int open = low.endsWith("{") ? i : i + 1;
					int depth = 0, end = open;
					for (; end < to; end++) {
						String t = clean(lines[end].trim());
						if (t.endsWith("{")) depth++;
						if (t.equals("}") && --depth == 0) break;
					}
					int times = n.isEmpty() ? 1 : Math.min(1000, Integer.parseInt(n));
					if (n.isEmpty()) skipped.add("endless Loop runs once");
					for (int t = 0; t < times; t++) run(lines, open + 1, end);
					i = end;
				} else {
					statement(line, low);
				}
			} catch (RuntimeException e) {
				skipped.add(line);
			}
		}
	}

	private void statement(String line, String low) {
		Matcher m = NATIVE.matcher(low);
		if (m.matches()) {
			nativeLine(Integer.parseInt(m.group(1)), m.group(2) == null ? "" : m.group(2).trim());
			return;
		}
		Matcher send = SEND.matcher(line);
		if (send.matches()) {
			send(send.group(1).trim().replaceAll("^\\(?\\s*[\"']|[\"']\\s*\\)?$", ""));
		} else if (low.startsWith("sleep")) {
			sleepCarry += Double.parseDouble(low.substring(5).replaceAll("[^0-9.]", "")) / 50.0;
			int ticks = (int) sleepCarry;
			sleepCarry -= ticks;
			if (ticks > 0) emit(ticks);
		} else if (low.startsWith("click")) {
			boolean right = low.contains("right");
			String button = right ? "rbutton" : "lbutton";
			if (low.matches(".*\\bdown\\b.*")) key(button, 1);
			else if (low.matches(".*\\bup\\b.*")) key(button, -1);
			else key(button, 0);
		} else if (low.startsWith("mousemove") || low.startsWith("dllcall(\"mouse_event\"")) {
			if (!low.startsWith("mousemove") || !low.matches(".*\\br\\b.*|.*\"r\".*")) {
				skipped.add(line + " (only relative MouseMove works)");
				return;
			}
			String[] parts = low.substring(9).replaceAll("[()\"]", "").split(",");
			List<Double> numbers = new ArrayList<>();
			for (String p : parts) {
				if (p.trim().matches("-?[0-9.]+")) numbers.add(Double.parseDouble(p.trim()));
			}
			yaw += (float) (numbers.get(0) * degreesPerPixel);
			pitch = clampPitch(pitch + (float) (numbers.get(1) * degreesPerPixel));
		} else {
			skipped.add(line);
		}
	}

	private void send(String keys) {
		Matcher m = TOKEN.matcher(keys);
		while (m.find()) {
			if (m.group(2) != null) {
				key(m.group(2).toLowerCase(Locale.ROOT), 0);
				continue;
			}
			String[] parts = m.group(1).trim().toLowerCase(Locale.ROOT).split("\\s+");
			int mode = 0, repeat = 1;
			if (parts.length > 1) {
				if (parts[1].equals("down")) mode = 1;
				else if (parts[1].equals("up")) mode = -1;
				else repeat = Math.min(1000, Integer.parseInt(parts[1]));
			}
			for (int i = 0; i < repeat; i++) key(parts[0], mode);
		}
	}

	/** mode: 1 down, -1 up, 0 tap for one tick. */
	private void key(String key, int mode) {
		int held = switch (key) {
			case "w" -> 0;
			case "a" -> 1;
			case "s" -> 2;
			case "d" -> 3;
			case "space" -> 4;
			case "shift", "lshift" -> 5;
			case "ctrl", "lctrl", "control" -> 6;
			case "lbutton" -> 7;
			case "rbutton" -> 8;
			default -> -1;
		};
		if (held >= 0) {
			if (mode >= 0) {
				live.held[held] = true;
				if (held == Macro.ATTACK) live.clicks[Macro.CLICK_ATTACK] = 1;
				if (held == Macro.USE) live.clicks[Macro.CLICK_USE] = 1;
			}
			if (mode == 0) emit(1);
			if (mode <= 0) live.held[held] = false;
		} else if (key.matches("[1-9]")) {
			if (mode >= 0) live.slot = Integer.parseInt(key) - 1;
			if (mode == 0) emit(1);
		} else if (key.equals("q") || key.equals("f")) {
			if (mode >= 0) live.clicks[key.equals("q") ? Macro.CLICK_DROP : Macro.CLICK_SWAP] = 1;
			if (mode == 0) emit(1);
		} else {
			skipped.add("key " + key);
		}
	}

	private void nativeLine(int ticks, String rest) {
		boolean[] held = new boolean[Macro.HELD];
		int[] clicks = new int[Macro.CLICKS];
		float[] yaws = null, pitches = null;
		float turnYaw = 0, turnPitch = 0;
		for (String t : rest.split("\\s+")) {
			if (t.isEmpty()) continue;
			int h = List.of(HELD).indexOf(t), c = List.of(CLICKS).indexOf(t);
			if (h >= 0) held[h] = true;
			else if (c >= 0) clicks[c] = 1;
			else if (t.startsWith("slot=")) live.slot = Math.max(1, Math.min(9, Integer.parseInt(t.substring(5)))) - 1;
			else if (t.startsWith("yaw=")) yaws = three(t.substring(4));
			else if (t.startsWith("pitch=")) pitches = three(t.substring(6));
			else if (t.startsWith("turn=")) {
				String[] v = t.substring(5).split(",");
				turnYaw = Float.parseFloat(v[0]);
				turnPitch = v.length > 1 ? Float.parseFloat(v[1]) : 0;
			} else skipped.add("word " + t);
		}
		for (int i = 0; i < ticks && macro.frames.size() < MAX; i++) {
			Macro.Frame f = new Macro.Frame();
			f.held = held.clone();
			f.clicks = clicks.clone();
			f.slot = live.slot;
			for (int p = 0; p < 3; p++) {
				float share = (i + p / 3f) / ticks;
				f.yaw[p] = yaws != null ? yaws[p] : yaw + turnYaw * share;
				f.pitch[p] = clampPitch(pitches != null ? pitches[p] : pitch + turnPitch * share);
			}
			macro.frames.add(f);
		}
		yaw = yaws != null ? yaws[2] : yaw + turnYaw;
		pitch = clampPitch(pitches != null ? pitches[2] : pitch + turnPitch);
	}

	private static float[] three(String s) {
		String[] v = s.split(",");
		float[] out = new float[3];
		for (int i = 0; i < 3; i++) out[i] = Float.parseFloat(v[Math.min(i, v.length - 1)]);
		return out;
	}

	private static float clampPitch(float p) {
		return Math.max(-90f, Math.min(90f, p));
	}

	private boolean pendingClicks() {
		for (int c : live.clicks) if (c > 0) return true;
		return false;
	}

	private void emit(int ticks) {
		for (int i = 0; i < ticks && macro.frames.size() < MAX; i++) {
			Macro.Frame f = live.copy();
			for (int p = 0; p < 3; p++) {
				f.yaw[p] = yaw;
				f.pitch[p] = pitch;
			}
			macro.frames.add(f);
			live.clicks = new int[Macro.CLICKS];
		}
	}

	public static String write(Macro m) {
		StringBuilder out = new StringBuilder("# ticks keys [slot=] [yaw=a,b,c] [pitch=a,b,c] [turn=yaw,pitch]\n");
		String previous = null;
		int count = 0;
		for (Macro.Frame f : m.frames) {
			StringBuilder s = new StringBuilder();
			for (int i = 0; i < HELD.length; i++) if (f.held[i]) s.append(' ').append(HELD[i]);
			for (int i = 0; i < CLICKS.length; i++) if (f.clicks[i] > 0) s.append(' ').append(CLICKS[i]);
			s.append(" slot=").append(f.slot + 1);
			s.append(" yaw=").append(numbers(f.yaw)).append(" pitch=").append(numbers(f.pitch));
			String line = s.toString();
			if (line.equals(previous)) {
				count++;
			} else {
				if (previous != null) out.append(count).append(previous).append('\n');
				previous = line;
				count = 1;
			}
		}
		if (previous != null) out.append(count).append(previous).append('\n');
		return out.toString();
	}

	private static String numbers(float[] v) {
		if (v[0] == v[1] && v[1] == v[2]) return number(v[0]);
		return number(v[0]) + "," + number(v[1]) + "," + number(v[2]);
	}

	private static String number(float f) {
		return String.format(Locale.ROOT, "%.2f", f).replaceAll("\\.?0+$", "");
	}
}
