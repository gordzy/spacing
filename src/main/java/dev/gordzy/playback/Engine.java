package dev.gordzy.playback;

import dev.gordzy.playback.mixin.KeyMappingAccessor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Recording and playback state. */
public final class Engine {
	public enum State { IDLE, RECORDING, STARTING, PLAYING, PAUSED }

	private static final int SETTLE_TICKS = 10;

	public static State state = State.IDLE;
	public static Macro macro = new Macro();
	/** Index of the frame running in the current tick. */
	public static int tick = -1;
	public static int perTick = 0;
	public static boolean curve = true;

	private static int settle;
	private static int pauseAt = -1;
	private static int takeoverAt = -1;
	private static boolean stepRequested;
	private static boolean stepping;
	private static boolean toggleCrouch, toggleSprint, togglesChanged;
	private static float lastYaw, lastPitch;
	private static double lastTime;
	private static int nextPoint;

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	public static boolean isPlaying() {
		return state == State.PLAYING || state == State.PAUSED || state == State.STARTING;
	}

	public static boolean holdPlayer() {
		return state == State.PAUSED && !stepping;
	}

	public static void say(String text) {
		if (mc().player != null) mc().player.displayClientMessage(Component.literal(text), true);
	}

	private static boolean singleplayer() {
		if (mc().getSingleplayerServer() != null) return true;
		say("PlaybackV1 only works in singleplayer");
		return false;
	}

	// ---- controls ----

	public static void toggleRecord() {
		if (state == State.RECORDING) {
			stop();
			return;
		}
		if (!singleplayer()) return;
		stop();
		LocalPlayer p = mc().player;
		macro = new Macro();
		macro.x = p.getX();
		macro.y = p.getY();
		macro.z = p.getZ();
		macro.vx = p.getDeltaMovement().x;
		macro.vy = p.getDeltaMovement().y;
		macro.vz = p.getDeltaMovement().z;
		macro.dimension = mc().level.dimension().identifier().toString();
		beginRecording(-1);
		say("Recording");
	}

	private static void beginRecording(int lastTick) {
		state = State.RECORDING;
		tick = lastTick;
		lastYaw = mc().player.getYRot();
		lastPitch = mc().player.getXRot();
		lastTime = lastTick + 1;
		nextPoint = (lastTick + 1) * 3;
	}

	public static void togglePlay() {
		if (isPlaying()) {
			stop();
		} else {
			play(-1, -1);
		}
	}

	/** Replays from the start. Optionally pause at a tick, or hand control back and record from it. */
	public static void play(int pause, int takeover) {
		if (!singleplayer()) return;
		stop();
		if (macro.frames.isEmpty()) {
			say("Nothing recorded yet");
			return;
		}
		if (!macro.dimension.equals(mc().level.dimension().identifier().toString())) {
			say("This macro was recorded in " + macro.dimension);
			return;
		}
		pauseAt = pause;
		takeoverAt = takeover;
		state = State.STARTING;
		tick = -1;
		settle = SETTLE_TICKS;

		Options o = mc().options;
		toggleCrouch = o.toggleCrouch().get();
		toggleSprint = o.toggleSprint().get();
		togglesChanged = true;
		o.toggleCrouch().set(false);
		o.toggleSprint().set(false);
		releaseKeys();

		IntegratedServer server = mc().getSingleplayerServer();
		java.util.UUID id = mc().player.getUUID();
		double x = macro.x, y = macro.y, z = macro.z;
		float yaw = macro.frames.get(0).yaw[0], pitch = macro.frames.get(0).pitch[0];
		server.execute(() -> {
			ServerPlayer sp = server.getPlayerList().getPlayer(id);
			if (sp != null) sp.connection.teleport(x, y, z, yaw, pitch);
		});
	}

	public static void togglePause() {
		if (state == State.PLAYING) {
			pause();
		} else if (state == State.PAUSED) {
			state = State.PLAYING;
			freezeWorld(false);
			say("Playing");
		}
	}

	public static void step() {
		if (state == State.PAUSED) stepRequested = true;
	}

	private static void pause() {
		state = State.PAUSED;
		releaseKeys();
		freezeWorld(true);
		say("Paused at tick " + (tick + 1) + "/" + macro.frames.size());
	}

	public static void stop() {
		if (state == State.IDLE) return;
		boolean wasRecording = state == State.RECORDING;
		if (state == State.PAUSED) freezeWorld(false);
		state = State.IDLE;
		stepRequested = false;
		stepping = false;
		releaseKeys();
		KeyMapping.setAll(); // pick up keys you are physically holding
		if (togglesChanged) {
			mc().options.toggleCrouch().set(toggleCrouch);
			mc().options.toggleSprint().set(toggleSprint);
			togglesChanged = false;
		}
		if (wasRecording) {
			Store.save("last", macro);
			say("Recorded " + macro.frames.size() + " ticks");
		} else {
			say("Stopped");
		}
	}

	private static void freezeWorld(boolean frozen) {
		IntegratedServer server = mc().getSingleplayerServer();
		if (server != null) server.execute(() -> server.tickRateManager().setFrozen(frozen));
	}

	// ---- per tick ----

	public static void onStartTick() {
		Minecraft mc = mc();
		stepping = false;
		if (state == State.IDLE) return;
		if (mc.player == null || mc.level == null) {
			stop();
			return;
		}
		if (mc.isPaused() || mc.screen != null) return;

		if (state == State.RECORDING) {
			record();
		} else if (state == State.STARTING) {
			if (--settle <= 0) {
				LocalPlayer p = mc.player;
				p.setPos(macro.x, macro.y, macro.z);
				p.setDeltaMovement(macro.vx, macro.vy, macro.vz);
				p.setSprinting(false);
				state = State.PLAYING;
				say("Playing");
				advance();
			}
		} else if (state == State.PLAYING) {
			advance();
		} else if (stepRequested) {
			stepRequested = false;
			IntegratedServer server = mc.getSingleplayerServer();
			server.execute(() -> server.tickRateManager().stepGameIfPaused(1));
			stepping = true;
			advance();
			if (state == State.PAUSED) say("Tick " + (tick + 1) + "/" + macro.frames.size());
		} else {
			releaseKeys();
		}
	}

	private static void advance() {
		int next = tick + 1;
		if (next == takeoverAt) {
			while (macro.frames.size() > next) macro.frames.remove(macro.frames.size() - 1);
			takeoverAt = -1;
			stop();
			beginRecording(next - 1);
			say("Your turn: recording from tick " + (next + 1));
			record();
			return;
		}
		if (next >= macro.frames.size()) {
			stop();
			return;
		}
		if (next == pauseAt && state == State.PLAYING) {
			pauseAt = -1;
			pause();
			return;
		}
		tick = next;
		apply(macro.frames.get(tick));
	}

	private static KeyMapping[] held(Options o) {
		return new KeyMapping[] {o.keyUp, o.keyLeft, o.keyDown, o.keyRight, o.keyJump, o.keyShift,
				o.keySprint, o.keyAttack, o.keyUse};
	}

	private static KeyMapping[] clicked(Options o) {
		return new KeyMapping[] {o.keyAttack, o.keyUse, o.keyDrop, o.keySwapOffhand};
	}

	private static void record() {
		Options o = mc().options;
		LocalPlayer p = mc().player;
		Macro.Frame f = new Macro.Frame();
		KeyMapping[] held = held(o);
		for (int i = 0; i < held.length; i++) f.held[i] = held[i].isDown();
		KeyMapping[] clicked = clicked(o);
		for (int i = 0; i < clicked.length; i++) {
			f.clicks[i] = ((KeyMappingAccessor) clicked[i]).playback$getClickCount();
		}
		f.slot = p.getInventory().getSelectedSlot();
		for (int i = 0; i < o.keyHotbarSlots.length; i++) {
			if (((KeyMappingAccessor) o.keyHotbarSlots[i]).playback$getClickCount() > 0) f.slot = i;
		}
		for (int i = 0; i < 3; i++) {
			f.yaw[i] = p.getYRot();
			f.pitch[i] = p.getXRot();
		}
		macro.frames.add(f);
		tick = macro.frames.size() - 1;
		nextPoint = tick * 3 + 1;
		lastTime = tick;
		lastYaw = p.getYRot();
		lastPitch = p.getXRot();
	}

	private static void apply(Macro.Frame f) {
		Options o = mc().options;
		LocalPlayer p = mc().player;
		KeyMapping[] held = held(o);
		for (int i = 0; i < held.length; i++) held[i].setDown(f.held[i]);
		KeyMapping[] clicked = clicked(o);
		for (int i = 0; i < clicked.length; i++) {
			((KeyMappingAccessor) clicked[i]).playback$setClickCount(f.clicks[i]);
		}
		for (KeyMapping slotKey : o.keyHotbarSlots) ((KeyMappingAccessor) slotKey).playback$setClickCount(0);
		p.getInventory().setSelectedSlot(f.slot);
		turn(p, f.yaw[0], f.pitch[0]);
	}

	private static void releaseKeys() {
		Options o = mc().options;
		for (KeyMapping k : held(o)) k.setDown(false);
		for (KeyMapping k : clicked(o)) ((KeyMappingAccessor) k).playback$setClickCount(0);
	}

	private static void turn(LocalPlayer p, float yaw, float pitch) {
		p.setYRot(yaw);
		p.setXRot(pitch);
		p.yRotO = yaw;
		p.xRotO = pitch;
	}

	// ---- per frame ----

	public static void onFrame() {
		Minecraft mc = mc();
		if (mc.player == null || mc.screen != null || tick < 0 || tick >= macro.frames.size()) return;
		float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		double now = tick + Math.min(partial, 0.999f);

		if (state == State.RECORDING) {
			float yaw = mc.player.getYRot(), pitch = mc.player.getXRot();
			Macro.Frame f = macro.frames.get(tick);
			// Fill every 1/60 s point passed since the last frame.
			while (nextPoint < (tick + 1) * 3 && nextPoint / 3.0 <= now) {
				double at = nextPoint / 3.0;
				float a = now > lastTime ? (float) Math.max(0, (at - lastTime) / (now - lastTime)) : 1f;
				int i = nextPoint % 3;
				f.yaw[i] = lastYaw + (yaw - lastYaw) * a;
				f.pitch[i] = lastPitch + (pitch - lastPitch) * a;
				nextPoint++;
			}
			// Points not reached yet follow the latest camera (covers very low frame rates).
			for (int i = Math.max(1, nextPoint - tick * 3); i < 3; i++) {
				f.yaw[i] = yaw;
				f.pitch[i] = pitch;
			}
			lastYaw = yaw;
			lastPitch = pitch;
			lastTime = now;
		} else if (state == State.PLAYING) {
			turn(mc.player, macro.camera(now, true, perTick, curve), macro.camera(now, false, perTick, curve));
		}
	}
}
