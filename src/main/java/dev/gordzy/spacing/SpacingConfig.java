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
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("spacingtimer.json");

	private static SpacingConfig instance = new SpacingConfig();

	// --- behaviour ---
	public boolean enabled = true;
	/** Distance (blocks, eye to closest point of the target's hitbox) at which the timer starts. */
	public double range = 3.0;
	/** Attack charge (0..1) required to arm the timer. Vanilla needs more than 0.9 for sprint hits and crits. */
	public double minCharge = 0.9;
	/** Give up on a measurement after this many ticks without a hit. */
	public int timeoutTicks = 40;

	// --- hud ---
	public float x = 0.5f;
	public float y = 0.62f;
	public float scale = 1.0f;
	public String prefix = "Spacing: ";
	public String emptyText = "-";
	public boolean background = true;
	public boolean shadow = true;
	/** Fixed text colour, used when colorByValue is false. */
	public String color = "#FFFFFF";
	/** Green for fast hits, yellow for ok, red for slow. */
	public boolean colorByValue = true;
	/** Results up to this many ticks are green. */
	public int goodMax = 1;
	/** Results up to this many ticks are yellow, anything above is red. */
	public int okMax = 3;

	public static SpacingConfig get() {
		return instance;
	}

	public static void load() {
		try {
			if (Files.exists(FILE)) {
				SpacingConfig loaded = GSON.fromJson(Files.readString(FILE), SpacingConfig.class);
				if (loaded != null) {
					instance = loaded;
				}
			}
		} catch (Exception e) {
			System.err.println("[spacingtimer] could not read config, using defaults: " + e);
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
		timeoutTicks = Math.max(1, timeoutTicks);
		if (prefix == null) prefix = "";
		if (emptyText == null) emptyText = "-";
		if (color == null) color = "#FFFFFF";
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
