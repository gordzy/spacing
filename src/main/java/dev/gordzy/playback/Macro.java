package dev.gordzy.playback;

import java.util.ArrayList;
import java.util.List;

/** A recording. Each frame is one game tick with three camera points. */
public class Macro {
	public static final int UP = 0, LEFT = 1, DOWN = 2, RIGHT = 3, JUMP = 4, SNEAK = 5, SPRINT = 6,
			ATTACK = 7, USE = 8;
	public static final int HELD = 9;
	public static final int CLICK_ATTACK = 0, CLICK_USE = 1, CLICK_DROP = 2, CLICK_SWAP = 3;
	public static final int CLICKS = 4;

	public double x, y, z, vx, vy, vz;
	public String dimension = "";
	/** False for imported text: it plays from wherever you stand. */
	public boolean hasStart = true;
	public List<Frame> frames = new ArrayList<>();

	public static class Frame {
		public boolean[] held = new boolean[HELD];
		public int[] clicks = new int[CLICKS];
		public int slot;
		/** Camera at 0, 1/3 and 2/3 of the tick. Point 0 is what movement uses. */
		public float[] yaw = new float[3];
		public float[] pitch = new float[3];

		public Frame copy() {
			Frame f = new Frame();
			f.held = held.clone();
			f.clicks = clicks.clone();
			f.slot = slot;
			f.yaw = yaw.clone();
			f.pitch = pitch.clone();
			return f;
		}
	}

	public List<Frame> copyFrames() {
		List<Frame> out = new ArrayList<>(frames.size());
		for (Frame f : frames) out.add(f.copy());
		return out;
	}

	private float point(int i, boolean isYaw) {
		int max = frames.size() * 3 - 1;
		i = Math.max(0, Math.min(max, i));
		Frame f = frames.get(i / 3);
		return isYaw ? f.yaw[i % 3] : f.pitch[i % 3];
	}

	/**
	 * Camera at time t (in ticks).
	 * perTick is how many distinct positions per tick (3 = 60 fps, 6 = 120, 12 = 240, 0 = every frame).
	 */
	public float camera(double t, boolean isYaw, int perTick, boolean curve) {
		if (perTick > 0) t = Math.floor(t * perTick + 1e-6) / perTick;
		double p = t * 3;
		int i = (int) Math.floor(p + 1e-6);
		float a = (float) Math.max(0, p - i);
		float p1 = point(i, isYaw), p2 = point(i + 1, isYaw);
		if (!curve) return p1 + (p2 - p1) * a;
		float p0 = point(i - 1, isYaw), p3 = point(i + 2, isYaw);
		float v = 0.5f * (2 * p1 + (p2 - p0) * a + (2 * p0 - 5 * p1 + 4 * p2 - p3) * a * a
				+ (3 * p1 - p0 - 3 * p2 + p3) * a * a * a);
		return isYaw ? v : Math.max(-90f, Math.min(90f, v));
	}
}
