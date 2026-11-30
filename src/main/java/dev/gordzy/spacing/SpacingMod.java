package dev.gordzy.spacing;

import com.mojang.brigadier.Command;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.network.chat.Component;

public class SpacingMod implements ClientModInitializer {
	public static final String MOD_ID = "spacingtimer";

	@Override
	public void onInitializeClient() {
		SpacingConfig.load();
		SpacingTracker.init();
		SpacingHud.init();

		// /spacing          open the settings menu
		// /spacing hud      open the drag-to-move HUD editor
		// /spacing toggle   turn the mod on or off
		// /spacing clear    wipe the displayed number
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(ClientCommandManager.literal("spacing")
						.executes(ctx -> {
							SpacingTracker.requestScreen(SettingsScreen::new);
							return Command.SINGLE_SUCCESS;
						})
						.then(ClientCommandManager.literal("hud").executes(ctx -> {
							SpacingTracker.requestScreen(() -> new HudEditScreen(null));
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommandManager.literal("toggle").executes(ctx -> {
							SpacingConfig cfg = SpacingConfig.get();
							cfg.enabled = !cfg.enabled;
							SpacingConfig.save();
							ctx.getSource().sendFeedback(Component.literal(
									"Spacing Timer " + (cfg.enabled ? "enabled" : "disabled")));
							return Command.SINGLE_SUCCESS;
						}))
						.then(ClientCommandManager.literal("clear").executes(ctx -> {
							SpacingTracker.clearResult();
							return Command.SINGLE_SUCCESS;
						}))));
	}
}
