package dev.overview;

import java.util.ArrayList;
import java.util.List;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public final class OverviewClient implements ClientModInitializer {
	/** Wird erst im nächsten Tick geöffnet, damit sich der Chat vorher schließt. */
	private static PlayerInfo pending;

	@Override
	public void onInitializeClient() {
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("overview")
						.executes(ctx -> open(ctx, ctx.getSource().getPlayer().getGameProfile().name()))
						.then(ClientCommands.argument("player", StringArgumentType.word())
								.suggests((ctx, builder) -> SharedSuggestionProvider.suggest(onlineNames(), builder))
								.executes(ctx -> open(ctx, StringArgumentType.getString(ctx, "player"))))));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (pending != null && client.player != null && client.level != null) {
				client.gui.setScreen(new SkinScreen(pending));
				pending = null;
			}
		});
	}

	private static int open(CommandContext<FabricClientCommandSource> ctx, String name) {
		ClientPacketListener connection = Minecraft.getInstance().getConnection();

		if (connection != null) {
			for (PlayerInfo info : connection.getOnlinePlayers()) {
				if (info.getProfile().name().equalsIgnoreCase(name)) {
					pending = info;
					return Command.SINGLE_SUCCESS;
				}
			}
		}

		ctx.getSource().sendError(Component.literal("Spieler \"" + name + "\" ist nicht online."));
		return 0;
	}

	private static List<String> onlineNames() {
		List<String> names = new ArrayList<>();
		ClientPacketListener connection = Minecraft.getInstance().getConnection();

		if (connection != null) {
			for (PlayerInfo info : connection.getOnlinePlayers()) {
				names.add(info.getProfile().name());
			}
		}

		return names;
	}
}
