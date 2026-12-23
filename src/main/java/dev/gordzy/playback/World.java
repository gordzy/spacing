package dev.gordzy.playback;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Singleplayer rewind. Each checkpoint holds the player and nearby entities as they were,
 * plus every block changed since. Random ticks, scheduled ticks and mob AI memory are not restored.
 */
public final class World {
	private record Change(ServerLevel level, BlockPos pos, BlockState state, CompoundTag data) {
	}

	private static final class Checkpoint {
		final List<Change> changes = new ArrayList<>();
		final Map<UUID, CompoundTag> entities = new HashMap<>();
		final List<ItemStack> items = new ArrayList<>();
		final List<MobEffectInstance> effects = new ArrayList<>();
		Vec3 pos, velocity;
		float yaw, pitch, health, saturation;
		int food, slot;
		double fall;
		boolean filled;
	}

	/** Only touched on the server thread. */
	private static final Deque<Checkpoint> STACK = new ArrayDeque<>();
	private static boolean journaling;
	private static boolean restoring;

	private static void onServer(Runnable task) {
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server != null) server.execute(task);
	}

	public static void clear() {
		onServer(() -> {
			STACK.clear();
			journaling = false;
		});
	}

	public static void pause() {
		onServer(() -> journaling = false);
	}

	public static void mark() {
		LocalPlayer client = Minecraft.getInstance().player;
		UUID id = client.getUUID();
		Vec3 pos = client.position(), velocity = client.getDeltaMovement();
		float yaw = client.getYRot(), pitch = client.getXRot();
		double fall = client.fallDistance;
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		onServer(() -> {
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (p == null) return;
			Checkpoint c = new Checkpoint();
			c.pos = pos;
			c.velocity = velocity;
			c.yaw = yaw;
			c.pitch = pitch;
			c.fall = fall;
			c.health = p.getHealth();
			c.food = p.getFoodData().getFoodLevel();
			c.saturation = p.getFoodData().getSaturationLevel();
			c.slot = p.getInventory().getSelectedSlot();
			for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
				c.items.add(p.getInventory().getItem(i).copy());
			}
			for (MobEffectInstance e : p.getActiveEffects()) c.effects.add(new MobEffectInstance(e));
			for (Entity e : nearby(p)) {
				TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, p.registryAccess());
				if (e.save(out)) c.entities.put(e.getUUID(), out.buildResult());
			}
			c.filled = true;
			STACK.push(c);
			while (STACK.size() > 2400) STACK.removeLast();
			journaling = true;
		});
	}

	public static void beforeChange(ServerLevel level, BlockPos pos, BlockState next) {
		if (!journaling || restoring || STACK.isEmpty()) return;
		if (!level.getServer().isSameThread()) return;
		BlockState old = level.getBlockState(pos);
		if (old == next) return;
		BlockEntity be = level.getBlockEntity(pos);
		CompoundTag data = be == null ? null : be.saveWithFullMetadata(level.registryAccess());
		STACK.peek().changes.add(new Change(level, pos.immutable(), old, data));
	}

	/** Undo one checkpoint. */
	public static void back() {
		restore(false);
	}

	/** Undo everything that was journalled. */
	public static void rewindAll() {
		restore(true);
	}

	private static void restore(boolean all) {
		Minecraft mc = Minecraft.getInstance();
		IntegratedServer server = mc.getSingleplayerServer();
		UUID id = mc.player.getUUID();
		onServer(() -> {
			Checkpoint last = null;
			restoring = true;
			while (!STACK.isEmpty()) {
				last = STACK.pop();
				for (int i = last.changes.size() - 1; i >= 0; i--) putBack(last.changes.get(i));
				if (!all) break;
			}
			ServerPlayer p = server.getPlayerList().getPlayer(id);
			if (last != null && last.filled && p != null) {
				restoreEntities(p, last);
				restorePlayer(p, last, !all);
				Checkpoint c = last;
				mc.execute(() -> {
					if (mc.player == null || all) return; // a full rewind is followed by a teleport to the start
					mc.player.setPos(c.pos);
					mc.player.setDeltaMovement(c.velocity);
					mc.player.setOldPosAndRot();
					mc.player.fallDistance = c.fall;
					mc.player.setSprinting(false);
				});
			}
			restoring = false;
			journaling = false;
		});
	}

	private static void putBack(Change c) {
		// Update clients only: no neighbour updates, drops or placement side effects.
		c.level().setBlock(c.pos(), c.state(), 2 | 16 | 256 | 512);
		BlockEntity be = c.level().getBlockEntity(c.pos());
		if (be != null && c.data() != null) {
			be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, c.level().registryAccess(), c.data()));
			be.setChanged();
		}
	}

	private static List<Entity> nearby(ServerPlayer p) {
		return p.level().getEntities(p, p.getBoundingBox().inflate(64), e -> !(e instanceof Player));
	}

	private static void restoreEntities(ServerPlayer p, Checkpoint c) {
		Map<UUID, CompoundTag> missing = new HashMap<>(c.entities);
		for (Entity e : nearby(p)) {
			CompoundTag tag = missing.remove(e.getUUID());
			if (tag == null) {
				e.discard();
			} else {
				e.load(TagValueInput.create(ProblemReporter.DISCARDING, p.registryAccess(), tag));
			}
		}
		for (CompoundTag tag : missing.values()) {
			EntityType.create(TagValueInput.create(ProblemReporter.DISCARDING, p.registryAccess(), tag),
					p.level(), EntitySpawnReason.LOAD).ifPresent(p.level()::addFreshEntity);
		}
	}

	private static void restorePlayer(ServerPlayer p, Checkpoint c, boolean move) {
		if (move) p.connection.teleport(c.pos.x, c.pos.y, c.pos.z, c.yaw, c.pitch);
		p.setHealth(c.health);
		p.getFoodData().setFoodLevel(c.food);
		p.getFoodData().setSaturation(c.saturation);
		for (int i = 0; i < c.items.size(); i++) p.getInventory().setItem(i, c.items.get(i).copy());
		p.getInventory().setSelectedSlot(c.slot);
		p.removeAllEffects();
		for (MobEffectInstance e : c.effects) p.addEffect(new MobEffectInstance(e));
		p.containerMenu.broadcastChanges();
	}
}
