package dev.gordzy.playback;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public final class Store {
	private static final Gson GSON = new Gson();

	private static Path dir() {
		return FabricLoader.getInstance().getConfigDir().resolve("playbackv1");
	}

	private static Path file(String name) {
		return dir().resolve(name.replaceAll("[^A-Za-z0-9_-]", "_") + ".json");
	}

	public static boolean save(String name, Macro macro) {
		try {
			Files.createDirectories(dir());
			Files.writeString(file(name), GSON.toJson(macro));
			return true;
		} catch (IOException e) {
			return false;
		}
	}

	/** Makes room for a new "last": last becomes last2, and so on up to last5. */
	public static void shiftRecent() {
		for (int i = 4; i >= 1; i--) {
			Path from = file(i == 1 ? "last" : "last" + i);
			if (!Files.exists(from)) continue;
			try {
				Files.move(from, file("last" + (i + 1)), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
		}
	}

	public static Macro load(String name) {
		try {
			return GSON.fromJson(Files.readString(file(name)), Macro.class);
		} catch (Exception e) {
			return null;
		}
	}

	public static void delete(String name) {
		try {
			Files.deleteIfExists(file(name));
		} catch (IOException ignored) {
		}
	}

	public static boolean exists(String name) {
		return Files.exists(file(name));
	}

	/** Drop .txt or .ahk files here to import them. */
	public static Path importDir() {
		Path p = dir().resolve("import");
		try {
			Files.createDirectories(p);
		} catch (IOException ignored) {
		}
		return p;
	}

	public static boolean resetWorld() {
		return Files.exists(dir().resolve("reset-world"));
	}

	public static void setResetWorld(boolean on) {
		try {
			Files.createDirectories(dir());
			if (on) Files.writeString(dir().resolve("reset-world"), "on");
			else Files.deleteIfExists(dir().resolve("reset-world"));
		} catch (IOException ignored) {
		}
	}

	public static String list() {
		try (Stream<Path> files = Files.list(dir())) {
			return files.map(p -> p.getFileName().toString())
					.filter(n -> n.endsWith(".json"))
					.map(n -> n.substring(0, n.length() - 5))
					.sorted()
					.collect(Collectors.joining(", "));
		} catch (IOException e) {
			return "";
		}
	}
}
