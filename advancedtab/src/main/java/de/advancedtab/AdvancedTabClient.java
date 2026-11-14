package de.advancedtab;

import de.advancedtab.gui.SettingsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

/** Advanced TAB: TAB-Liste nach Gefolgen und eigenen Bündnissen, mit Anzahl online. */
public class AdvancedTabClient implements ClientModInitializer {
	public static final String MOD_ID = "advancedtab";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	/** Einstellungen erst im nächsten Tick öffnen, sonst schließt der Chat sie gleich wieder. */
	private static boolean openSettings;

	@Override
	public void onInitializeClient() {
		Config.load();
		ClientTickEvents.END_CLIENT_TICK.register(mc -> {
			if (openSettings) {
				openSettings = false;
				mc.setScreen(new SettingsScreen(mc.screen));
			}
		});
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(literal("advancedtab")
				.executes(c -> status(c.getSource()))
				.then(literal("an").executes(c -> set(c.getSource(), cfg -> cfg.enabled = true)))
				.then(literal("aus").executes(c -> set(c.getSource(), cfg -> cfg.enabled = false)))
				.then(literal("einstellungen").executes(c -> {
					openSettings = true;
					return 1;
				}))
				.then(literal("info").executes(c -> {
					var connection = Minecraft.getInstance().getConnection();
					if (connection != null) Factions.dump(connection.getListedOnlinePlayers());
					c.getSource().sendFeedback(Component.literal("TAB-Einträge ins Log geschrieben"));
					return 1;
				}))));
	}

	private static int set(FabricClientCommandSource source, Consumer<Config> change) {
		change.accept(Config.get());
		Config.save();
		return status(source);
	}

	private static int status(FabricClientCommandSource source) {
		Config c = Config.get();
		source.sendFeedback(Component.literal("Advanced TAB").withStyle(ChatFormatting.GOLD)
				.append(Component.literal(" " + (c.enabled ? "an" : "aus") + " · " + c.groups.size() + " Bündnisse · /advancedtab einstellungen"
						+ (c.enabled && c.onlyOnOttonien && !Config.activeHere() ? " (nur auf Ottonien-Servern aktiv)" : ""))
						.withStyle(ChatFormatting.GRAY)));
		return 1;
	}
}
