package dev.gordzy.playback;

import com.mojang.blaze3d.platform.InputConstants;
import dev.gordzy.playback.mixin.KeyMappingAccessor;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import org.lwjgl.glfw.GLFW;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Recording and playback state. */
public final class Engine {
	public enum State { IDLE, RECORDING, STARTING, PLAYING, PAUSED, STEPPING }

	private static final int SETTLE_TICKS = 10;

	public static State state = State.IDLE;
	public static Macro macro = new Macro();
	/** Index of the frame running in the current tick. */
	public static int tick = -1;
	public static int perTick = 0;
	public static boolean curve = true;
	public static String name = "last";
	/** The current recording is a new entry in the last-5 history. */
	private static boolean toRecent;
	/** On: replay from the recorded spot and undo the last run's world changes. */
	public static boolean resetWorld = Store.resetWorld();
	private static float yawOffset, pitchOffset;
	private static double playX, playY, playZ;
	private static boolean sneakWasOn, sprintWasOn;

	/** Step mode: the inputs the next tick will use. */
	public static Macro.Frame draft;
	public static boolean freecam;
	public static double camX, camY, camZ;
	public static float camYaw, camPitch;
	private static boolean needDraft, wantForward, wantBack;
	private static float draftYaw, draftPitch;
	private static final java.util.Map<KeyMapping, Boolean> wasDown = new java.util.HashMap<>();
	private static long lastNanos;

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
		return (state == State.PAUSED || state == State.STEPPING) && !stepping;
	}

	public static void say(String text) {
		if (mc().player != null) mc().player.displayClientMessage(Component.literal(text), true);
	}

	public static void save() {
		if (!macro.frames.isEmpty()) Store.save(name, macro);
	}

	public static void use(String newName, Macro m) {
		stop();
		World.clear();
		name = newName;
		macro = m;
		tick = -1;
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
		if (state == State.STEPPING) {
			recordFromStep();
			return;
		}
		if (!singleplayer()) return;
		stop();
		LocalPlayer p = mc().player;
		// A new, empty named macro records under its own name. Anything else goes to "last".
		toRecent = !macro.frames.isEmpty() || name.equals("untitled") || name.matches("last[2-5]?");
		if (toRecent) name = "last";
		World.clear();
		macro = new Macro();
		macro.x = p.getX();
		macro.y = p.getY();
		macro.z = p.getZ();
		macro.vx = p.getDeltaMovement().x;
		macro.vy = p.getDeltaMovement().y;
		macro.vz = p.getDeltaMovement().z;
		macro.dimension = mc().level.dimension().identifier().toString();
		World.mark();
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
		if (resetWorld && macro.hasStart && !macro.dimension.equals(mc().level.dimension().identifier().toString())) {
			say("This macro was recorded in " + macro.dimension);
			return;
		}
		pauseAt = pause;
		takeoverAt = takeover;
		state = State.STARTING;
		tick = -1;
		settle = resetWorld ? SETTLE_TICKS : 1;
		yawOffset = pitchOffset = 0;

		lockToggles();
		releaseKeys();

		if (!resetWorld) {
			World.clear();
			return;
		}
		if (!macro.hasStart) setStartHere();
		World.rewindAll(); // undo what the last run changed
		World.mark();
		teleportToStart();
	}

	/** Toggle sneak and sprint would fight recorded key states. */
	private static void lockToggles() {
		Options o = mc().options;
		toggleCrouch = o.toggleCrouch().get();
		toggleSprint = o.toggleSprint().get();
		togglesChanged = true;
		sneakWasOn = o.keyShift.isDown();
		sprintWasOn = o.keySprint.isDown();
		o.toggleCrouch().set(false);
		o.toggleSprint().set(false);
	}

	/** Puts your toggle settings back, including whether sneak and sprint were switched on. */
	private static void unlockToggles() {
		if (!togglesChanged) return;
		togglesChanged = false;
		Options o = mc().options;
		o.toggleCrouch().set(toggleCrouch);
		o.toggleSprint().set(toggleSprint);
		// In toggle mode, setDown(true) flips the state.
		if (toggleCrouch && o.keyShift.isDown() != sneakWasOn) o.keyShift.setDown(true);
		if (toggleSprint && o.keySprint.isDown() != sprintWasOn) o.keySprint.setDown(true);
	}

	public static void toggleResetWorld() {
		resetWorld = !resetWorld;
		Store.setResetWorld(resetWorld);
	}

	private static float clampPitch(float pitch) {
		return Math.max(-90f, Math.min(90f, pitch));
	}

	private static void setStartHere() {
		LocalPlayer p = mc().player;
		macro.x = p.getX();
		macro.y = p.getY();
		macro.z = p.getZ();
		macro.vx = macro.vy = macro.vz = 0;
		macro.dimension = mc().level.dimension().identifier().toString();
	}

	private static void teleportToStart() {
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
		if (state == State.STEPPING) wantForward = true;
	}

	public static void back() {
		if (state == State.STEPPING) wantBack = true;
	}

	/** Edit in the world, one tick at a time. */
	public static void enterStepMode() {
		if (!singleplayer()) return;
		stop();
		if (macro.frames.isEmpty() || !macro.hasStart) setStartHere();
		if (!macro.dimension.equals(mc().level.dimension().identifier().toString())) {
			say("This macro was recorded in " + macro.dimension);
			return;
		}
		World.rewindAll();
		yawOffset = pitchOffset = 0;
		state = State.STEPPING;
		tick = -1;
		needDraft = true;
		wantForward = wantBack = false;
		freezeWorld(true);
		lockToggles();
		releaseKeys();
		LocalPlayer p = mc().player;
		p.setPos(macro.x, macro.y, macro.z);
		p.setDeltaMovement(macro.vx, macro.vy, macro.vz);
		p.setSprinting(false);
		if (!macro.frames.isEmpty()) teleportToStart();
	}

	public static void toggleFreecam() {
		if (state != State.STEPPING) return;
		freecam = !freecam;
		if (freecam) {
			LocalPlayer p = mc().player;
			camX = p.getX();
			camY = p.getEyeY();
			camZ = p.getZ();
			camYaw = p.getYRot();
			camPitch = p.getXRot();
			lastNanos = System.nanoTime();
		}
	}

	private static void pause() {
		state = State.PAUSED;
		releaseKeys();
		freezeWorld(true);
		say("Paused at tick " + (tick + 1) + "/" + macro.frames.size());
	}

	public static void stop() {
		if (state == State.IDLE) return;
		if (state == State.STEPPING) {
			state = State.IDLE;
			freecam = false;
			stepping = false;
			freezeWorld(false);
			releaseKeys();
			KeyMapping.setAll();
			World.pause();
			unlockToggles();
			save();
			say("Left step mode");
			return;
		}
		boolean wasRecording = state == State.RECORDING;
		if (state == State.PAUSED) freezeWorld(false);
		state = State.IDLE;
		stepRequested = false;
		stepping = false;
		releaseKeys();
		KeyMapping.setAll(); // pick up keys you are physically holding
		unlockToggles();
		World.pause();
		if (wasRecording) {
			if (toRecent && !macro.frames.isEmpty()) Store.shiftRecent();
			toRecent = false;
			save();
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

		if (state == State.STEPPING) {
			stepTick();
		} else if (state == State.RECORDING) {
			record();
		} else if (state == State.STARTING) {
			if (--settle <= 0) {
				LocalPlayer p = mc.player;
				if (resetWorld) {
					p.setPos(macro.x, macro.y, macro.z);
					p.setDeltaMovement(macro.vx, macro.vy, macro.vz);
					p.setSprinting(false);
				} else {
					// Play the same turns relative to where you are looking now.
					yawOffset = p.getYRot() - macro.frames.get(0).yaw[0];
					pitchOffset = p.getXRot() - macro.frames.get(0).pitch[0];
				}
				playX = p.getX();
				playY = p.getY();
				playZ = p.getZ();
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

	private static void stepTick() {
		Options o = mc().options;
		LocalPlayer p = mc().player;
		if (needDraft) loadDraft();
		if (wantBack) {
			wantBack = false;
			wantForward = false;
			releaseKeys();
			if (tick >= 0) {
				World.back();
				tick--;
				needDraft = true;
			}
			return;
		}
		if (wantForward) {
			wantForward = false;
			commitDraft();
			World.mark();
			IntegratedServer server = mc().getSingleplayerServer();
			server.execute(() -> server.tickRateManager().stepGameIfPaused(1));
			stepping = true;
			tick++;
			apply(macro.frames.get(tick));
			needDraft = true;
			return;
		}
		if (!freecam) {
			draft.slot = p.getInventory().getSelectedSlot(); // picks up the scroll wheel
			KeyMapping[] held = held(o);
			for (int i = 0; i <= Macro.SPRINT; i++) {
				if (pressed(held[i])) draft.held[i] = !draft.held[i];
			}
			if (pressed(o.keyAttack)) cycle(Macro.ATTACK, Macro.CLICK_ATTACK);
			if (pressed(o.keyUse)) cycle(Macro.USE, Macro.CLICK_USE);
			if (pressed(o.keyDrop)) draft.clicks[Macro.CLICK_DROP] ^= 1;
			if (pressed(o.keySwapOffhand)) draft.clicks[Macro.CLICK_SWAP] ^= 1;
			for (int i = 0; i < o.keyHotbarSlots.length; i++) {
				if (pressed(o.keyHotbarSlots[i])) draft.slot = i;
			}
			p.getInventory().setSelectedSlot(draft.slot);
		}
		releaseKeys();
		for (KeyMapping k : o.keyHotbarSlots) ((KeyMappingAccessor) k).playback$setClickCount(0);
	}

	/** off, then click (press and hold), then hold only, then off. */
	private static void cycle(int held, int click) {
		if (!draft.held[held]) {
			draft.held[held] = true;
			draft.clicks[click] = 1;
		} else if (draft.clicks[click] > 0) {
			draft.clicks[click] = 0;
		} else {
			draft.held[held] = false;
		}
	}

	private static void loadDraft() {
		needDraft = false;
		LocalPlayer p = mc().player;
		int next = tick + 1;
		if (next < macro.frames.size()) {
			draft = macro.frames.get(next).copy();
		} else {
			draft = new Macro.Frame();
			if (tick >= 0 && tick < macro.frames.size()) {
				draft.held = macro.frames.get(tick).held.clone();
			}
			draft.slot = p.getInventory().getSelectedSlot();
			for (int i = 0; i < 3; i++) {
				draft.yaw[i] = p.getYRot();
				draft.pitch[i] = p.getXRot();
			}
		}
		draftYaw = draft.yaw[0];
		draftPitch = draft.pitch[0];
		turn(p, draftYaw, draftPitch);
		p.getInventory().setSelectedSlot(draft.slot);
	}

	private static void commitDraft() {
		LocalPlayer p = mc().player;
		float yaw = p.getYRot(), pitch = p.getXRot();
		if (yaw != draftYaw || pitch != draftPitch) {
			for (int i = 0; i < 3; i++) {
				draft.yaw[i] = yaw;
				draft.pitch[i] = pitch;
			}
			if (tick >= 0) {
				Macro.Frame prev = macro.frames.get(tick);
				for (int i = 1; i < 3; i++) {
					prev.yaw[i] = prev.yaw[0] + (yaw - prev.yaw[0]) * i / 3f;
					prev.pitch[i] = prev.pitch[0] + (pitch - prev.pitch[0]) * i / 3f;
				}
			}
		}
		if (tick + 1 < macro.frames.size()) {
			macro.frames.set(tick + 1, draft.copy());
		} else {
			macro.frames.add(draft.copy());
		}
	}

	/** True once each time a key or mouse button goes down. */
	private static boolean pressed(KeyMapping key) {
		boolean now = down(key);
		Boolean before = wasDown.put(key, now);
		return now && before != null && !before;
	}

	private static boolean down(KeyMapping key) {
		InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(key);
		long window = mc().getWindow().handle();
		if (bound.getValue() < 0) return false;
		if (bound.getType() == InputConstants.Type.MOUSE) {
			return GLFW.glfwGetMouseButton(window, bound.getValue()) == GLFW.GLFW_PRESS;
		}
		return GLFW.glfwGetKey(window, bound.getValue()) == GLFW.GLFW_PRESS;
	}

	/** Record over everything after the current step. */
	private static void recordFromStep() {
		int from = tick;
		stop();
		while (macro.frames.size() > from + 1) macro.frames.remove(macro.frames.size() - 1);
		World.mark();
		beginRecording(from);
		say("Recording from tick " + (from + 2));
	}

	private static void advance() {
		int next = tick + 1;
		if (next == takeoverAt) {
			while (macro.frames.size() > next) macro.frames.remove(macro.frames.size() - 1);
			takeoverAt = -1;
			// Move the kept ticks to match this run, so the new recording lines up with them.
			for (Macro.Frame f : macro.frames) {
				for (int i = 0; i < 3; i++) {
					f.yaw[i] += yawOffset;
					f.pitch[i] = clampPitch(f.pitch[i] + pitchOffset);
				}
			}
			macro.x = playX;
			macro.y = playY;
			macro.z = playZ;
			macro.hasStart = true;
			macro.dimension = mc().level.dimension().identifier().toString();
			yawOffset = pitchOffset = 0;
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
		turn(p, f.yaw[0] + yawOffset, clampPitch(f.pitch[0] + pitchOffset));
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

	private static void moveCamera() {
		Options o = mc().options;
		long now = System.nanoTime();
		double d = Math.min(0.1, (now - lastNanos) / 1e9) * (down(o.keySprint) ? 24 : 8);
		lastNanos = now;
		double yaw = Math.toRadians(camYaw);
		double f = (down(o.keyUp) ? 1 : 0) - (down(o.keyDown) ? 1 : 0);
		double s = (down(o.keyLeft) ? 1 : 0) - (down(o.keyRight) ? 1 : 0);
		camX += (-Math.sin(yaw) * f + Math.cos(yaw) * s) * d;
		camZ += (Math.cos(yaw) * f + Math.sin(yaw) * s) * d;
		camY += ((down(o.keyJump) ? 1 : 0) - (down(o.keyShift) ? 1 : 0)) * d;
	}


	public static void onFrame() {
		Minecraft mc = mc();
		if (freecam && mc.screen == null) moveCamera();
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
			turn(mc.player, macro.camera(now, true, perTick, curve) + yawOffset,
					clampPitch(macro.camera(now, false, perTick, curve) + pitchOffset));
		}
	}
}
