package dev.gordzy.playback.mixin;

import dev.gordzy.playback.World;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Notes what each block was before it changes, so it can be put back. */
@Mixin(Level.class)
public class LevelMixin {
	@Inject(method = "setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",
			at = @At("HEAD"))
	private void playback$journal(BlockPos pos, BlockState state, int flags, int depth,
			CallbackInfoReturnable<Boolean> cir) {
		if ((Object) this instanceof ServerLevel level) World.beforeChange(level, pos, state);
	}
}
