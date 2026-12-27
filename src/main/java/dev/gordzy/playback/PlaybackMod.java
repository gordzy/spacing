package dev.gordzy.playback;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class PlaybackMod implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath("playbackv1", "main"));
		KeyMapping record = key("record", GLFW.GLFW_KEY_R, category);
		KeyMapping play = key("play", GLFW.GLFW_KEY_V, category);
		KeyMapping pause = key("pause", GLFW.GLFW_KEY_B, category);
		KeyMapping step = key("step", GLFW.GLFW_KEY_N, category);
		KeyMapping editor = key("editor", GLFW.GLFW_KEY_K, category);

		KeyMapping back = key("back", GLFW.GLFW_KEY_J, category);
		KeyMapping freecam = key("freecam", GLFW.GLFW_KEY_U, category);
		KeyMapping library = key("library", GLFW.GLFW_KEY_SEMICOLON, category);

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("playbackv1", "step"), (g, delta) -> StepHud.draw(g));

		ClientTickEvents.START_CLIENT_TICK.register(client -> {
			while (record.consumeClick()) Engine.toggleRecord();
			while (play.consumeClick()) Engine.togglePlay();
			while (pause.consumeClick()) Engine.togglePause();
			while (step.consumeClick()) Engine.step();
			while (back.consumeClick()) Engine.back();
			while (freecam.consumeClick()) Engine.toggleFreecam();
			while (library.consumeClick()) client.setScreen(new LibraryScreen());
			while (editor.consumeClick()) {
				if (client.getSingleplayerServer() == null) client.setScreen(new EditorScreen());
				else if (Engine.state == Engine.State.STEPPING) Engine.stop();
				else Engine.enterStepMode();
			}
			Engine.onStartTick();
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
			Engine.stop();
			World.clear();
		}));

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
				dispatcher.register(ClientCommandManager.literal("pb")
						.then(ClientCommandManager.literal("save")
								.then(ClientCommandManager.argument("name", StringArgumentType.word()).executes(ctx -> {
									String name = StringArgumentType.getString(ctx, "name");
									boolean ok = Store.save(name, Engine.macro);
									if (ok) Engine.name = name;
									ctx.getSource().sendFeedback(Component.literal(ok ? "Saved " + name : "Save failed"));
									return 1;
								})))
						.then(ClientCommandManager.literal("load")
								.then(ClientCommandManager.argument("name", StringArgumentType.word()).executes(ctx -> {
									String name = StringArgumentType.getString(ctx, "name");
									Macro loaded = Store.load(name);
									if (loaded != null) Engine.use(name, loaded);
									ctx.getSource().sendFeedback(Component.literal(
											loaded != null ? "Loaded " + name : "No macro called " + name));
									return 1;
								})))
						.then(ClientCommandManager.literal("reset").executes(ctx -> {
							Engine.toggleResetWorld();
							ctx.getSource().sendFeedback(Component.literal(
									"Reset world " + (Engine.resetWorld ? "on" : "off")));
							return 1;
						}))
						.then(ClientCommandManager.literal("list").executes(ctx -> {
							ctx.getSource().sendFeedback(Component.literal("Macros: " + Store.list()));
							return 1;
						}))));
	}

	private static KeyMapping key(String name, int code, KeyMapping.Category category) {
		return KeyBindingHelper.registerKeyBinding(new KeyMapping(
				"key.playbackv1." + name, InputConstants.Type.KEYSYM, code, category));
	}
}
