package dev.gordzy.spacing;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Everything editable lives here. The file is config/spacingtimer.json.
 * Position is stored as a fraction of the screen (0..1) so it survives resolution / GUI scale changes.
 */
public final class SpacingConfig {
	/** Results 0..9 have their own entry, entry 10 is used for 10 ticks and above. */
	public static final int STYLE_COUNT = 11;

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("spacingtimer.json");

	private static SpacingConfig instance = new SpacingConfig();

	/** Sound, volume, pitch and colour for one result. */
	public static class TickStyle {
		/** Sound event id like "minecraft:block.note_block.pling". Empty means no sound. */
		public String sound = "";
		public float volume = 1.0f;
		public float pitch = 1.0f;
		public String color = "#FFFFFF";

		public TickStyle() {}

		public TickStyle(String sound, float volume, float pitch, String color) {
			this.sound = sound;
			this.volume = volume;
			this.pitch = pitch;
			this.color = color;
		}

		public int parsedColor() {
			try {
				String s = color.startsWith("#") ? color.substring(1) : color;
				return 0xFF000000 | Integer.parseInt(s, 16);
			} catch (Exception e) {
				return 0xFFFFFFFF;
			}
		}

		public void copyFrom(TickStyle o) {
			sound = o.sound;
			volume = o.volume;
			pitch = o.pitch;
			color = o.color;
		}
	}

	// --- behaviour ---
	public boolean enabled = true;
	/** Distance (blocks, eye to closest point of the target's hitbox) at which the timer starts. */
	public double range = 3.0;
	/** Attack charge (0..1) required to arm the timer. Vanilla needs more than 0.9 for sprint hits and crits. */
	public double minCharge = 0.9;
	/**
	 * Cut-off: if you haven't hit this many ticks after they entered range, the attempt is dropped.
	 * Nothing is shown and no sound plays for it.
	 */
	public int cutoffTicks = 10;
	public boolean soundEnabled = true;
	/** Internal, used to apply changed defaults once. */
	public int configVersion = 0;

	// --- hud ---
	public float x = 0.5f;
	public float y = 0.62f;
	public float scale = 1.0f;
	/** Show the "Spacing: " label in front of the number. */
	public boolean showLabel = false;
	public String prefix = "Spacing: ";
	public String emptyText = "-";
	public boolean background = false;
	public boolean shadow = true;
	/** Text colour while there is no result yet. */
	public String color = "#FFFFFF";

	/** Per-result sound and colour. Index = ticks, last entry covers everything above. */
	public TickStyle[] ticks = defaultStyles();

	public static SpacingConfig get() {
		return instance;
	}

	public TickStyle styleFor(int result) {
		return ticks[Math.max(0, Math.min(result, STYLE_COUNT - 1))];
	}

	private static TickStyle[] defaultStyles() {
		String[] colors = {"#55FF55", "#55FF55", "#AAFF55", "#FFFF55", "#FFAA00",
				"#FF5555", "#FF5555", "#FF5555", "#FF5555", "#FF5555", "#FF5555"};
		float[] pitches = {2.0f, 1.7f, 1.4f, 1.1f, 0.8f, 0.7f, 0.7f, 0.7f, 0.7f, 0.7f, 0.7f};
		TickStyle[] out = new TickStyle[STYLE_COUNT];
		for (int i = 0; i < STYLE_COUNT; i++) {
			String sound = i <= 4 ? "minecraft:block.note_block.pling" : "minecraft:block.note_block.bass";
			out[i] = new TickStyle(sound, 1.0f, pitches[i], colors[i]);
		}
		return out;
	}

	public static void load() {
		boolean fileExisted = Files.exists(FILE);
		try {
			if (fileExisted) {
				SpacingConfig loaded = GSON.fromJson(Files.readString(FILE), SpacingConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			}
		} catch (Exception e) {
			System.err.println("[spacingtimer] could not read config, using defaults: " + e);
		}
		if (instance.configVersion < 2) {
			// one-time: new defaults are label off, background off
			if (fileExisted) {
				instance.background = false;
				instance.showLabel = false;
			}
			instance.configVersion = 2;
		}
		instance.sanitize();
		save(); // writes defaults / newly added options back out so the file is easy to edit
	}

	public static void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Files.writeString(FILE, GSON.toJson(instance));
		} catch (IOException e) {
			System.err.println("[spacingtimer] could not save config: " + e);
		}
	}

	public static void reset() {
		instance = new SpacingConfig();
		save();
	}

	private void sanitize() {
		x = Math.max(0f, Math.min(1f, x));
		y = Math.max(0f, Math.min(1f, y));
		scale = Math.max(0.25f, Math.min(6f, scale));
		range = Math.max(0.5, Math.min(8.0, range));
		minCharge = Math.max(0.0, Math.min(1.0, minCharge));
		cutoffTicks = Math.max(1, Math.min(40, cutoffTicks));
		if (prefix == null) prefix = "";
		if (emptyText == null) emptyText = "-";
		if (color == null) color = "#FFFFFF";

		TickStyle[] defaults = defaultStyles();
		TickStyle[] fixed = new TickStyle[STYLE_COUNT];
		for (int i = 0; i < STYLE_COUNT; i++) {
			TickStyle s = (ticks != null && i < ticks.length) ? ticks[i] : null;
			if (s == null) {
				s = defaults[i];
			}
			if (s.sound == null) s.sound = "";
			if (s.color == null) s.color = "#FFFFFF";
			s.volume = Math.max(0f, Math.min(1f, s.volume));
			s.pitch = Math.max(0.5f, Math.min(2f, s.pitch));
			fixed[i] = s;
		}
		ticks = fixed;
	}

	/** Parses "#RRGGBB" into an opaque ARGB int. Falls back to white. */
	public int parsedColor() {
		try {
			String s = color.startsWith("#") ? color.substring(1) : color;
			return 0xFF000000 | Integer.parseInt(s, 16);
		} catch (Exception e) {
			return 0xFFFFFFFF;
		}
	}
}
