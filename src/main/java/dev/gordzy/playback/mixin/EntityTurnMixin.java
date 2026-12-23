package dev.gordzy.playback.mixin;

import dev.gordzy.playback.Engine;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityTurnMixin {
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void playback$freecamLook(double yaw, double pitch, CallbackInfo ci) {
		if (!Engine.freecam || (Object) this != Minecraft.getInstance().player) return;
		Engine.camYaw += (float) yaw * 0.15f;
		Engine.camPitch = Math.max(-90f, Math.min(90f, Engine.camPitch + (float) pitch * 0.15f));
		ci.cancel();
	}
}
