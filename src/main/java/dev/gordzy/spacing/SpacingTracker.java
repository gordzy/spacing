package dev.gordzy.spacing;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Supplier;

/**
 * Spacing timer logic.
 *
 * State machine, evaluated once per client tick:
 *   armed    = last tick you were charged AND no enemy player was in range
 *   tracking = an enemy entered range while armed; we are counting ticks until you attack a player
 *
 * The tick the enemy first enters range is tick 0. If you attack on that same tick the result is 0.
 * We run at START_CLIENT_TICK so the state is already updated when this tick's click is processed.
 */
public final class SpacingTracker {
	private static boolean armed = false;
	private static boolean tracking = false;
	private static int ticks = 0;
	/** Last finished measurement, -1 if none yet. Shown on the HUD constantly. */
	private static int lastResult = -1;
	private static Supplier<Screen> pendingScreen = null;

	private SpacingTracker() {}

	public static void init() {
		ClientTickEvents.START_CLIENT_TICK.register(SpacingTracker::onTick);

		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			Minecraft mc = Minecraft.getInstance();
			if (tracking && player == mc.player && entity instanceof Player
					&& player.getAttackStrengthScale(0.5f) > SpacingConfig.get().minCharge) {
				lastResult = ticks;
				tracking = false;
				if (SpacingConfig.get().soundEnabled) {
					SpacingSounds.play(SpacingConfig.get().styleFor(ticks));
				}
			}
			return InteractionResult.PASS;
		});
	}

	public static int getLastResult() {
		return lastResult;
	}

	public static void clearResult() {
		lastResult = -1;
	}

	/** Opens a screen on the next tick, so it isn't immediately closed by the chat screen. */
	public static void requestScreen(Supplier<Screen> screen) {
		pendingScreen = screen;
	}

	private static void onTick(Minecraft mc) {
		if (pendingScreen != null) {
			Supplier<Screen> screen = pendingScreen;
			pendingScreen = null;
			mc.setScreen(screen.get());
		}

		SpacingConfig cfg = SpacingConfig.get();
		LocalPlayer self = mc.player;
		ClientLevel level = mc.level;
		if (self == null || level == null || !cfg.enabled) {
			armed = false;
			tracking = false;
			return;
		}

		boolean inRange = enemyInRange(self, level, cfg.range);
		boolean charged = self.getAttackStrengthScale(0.5f) > cfg.minCharge;

		if (tracking) {
			ticks++;
			// enemy walked out again without being hit, or we hit the cut-off: drop it, keep the old number
			if (!inRange || ticks > cfg.cutoffTicks) {
				tracking = false;
			}
		} else if (armed && inRange) {
			tracking = true;
			ticks = 0;
		}

		armed = charged && !inRange;
	}

	private static boolean enemyInRange(LocalPlayer self, ClientLevel level, double range) {
		Vec3 eye = self.getEyePosition();
		double rangeSq = range * range;
		for (Player other : level.players()) {
			if (other == self || other.isSpectator() || !other.isAlive()) {
				continue;
			}
			if (distanceSqToBox(eye, other.getBoundingBox()) <= rangeSq) {
				return true;
			}
		}
		return false;
	}

	/** Squared distance from a point to the nearest point of a box (0 if inside). Same idea vanilla reach uses. */
	private static double distanceSqToBox(Vec3 p, AABB b) {
		double dx = Math.max(Math.max(b.minX - p.x, 0.0), p.x - b.maxX);
		double dy = Math.max(Math.max(b.minY - p.y, 0.0), p.y - b.maxY);
		double dz = Math.max(Math.max(b.minZ - p.z, 0.0), p.z - b.maxZ);
		return dx * dx + dy * dy + dz * dz;
	}
}
