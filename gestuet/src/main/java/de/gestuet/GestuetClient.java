package de.gestuet;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import de.gestuet.data.HorseEntry;
import de.gestuet.data.Stable;
import de.gestuet.gui.GuideHud;
import de.gestuet.gui.SettingsScreen;
import de.gestuet.gui.StableScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Gestüt: eigene Namen für Pferde, Stall-Menü mit Pferdepass, Werte-Tafel und Wegweiser. */
public class GestuetClient implements ClientModInitializer {
	public static final String MOD_ID = "gestuet";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
	public static final boolean XAERO = FabricLoader.getInstance().isModLoaded("xaerominimap");
	/** Viehzucht ab 0.1.7 (mit Schnittstelle für die gemeinsame Tafel). */
	public static final boolean VIEHZUCHT = FabricLoader.getInstance().isModLoaded("viehzucht") && hasViehzuchtApi();

	public static KeyMapping openKey;
	private static boolean active;
	private static boolean openStable, openSettings;
	private static int tick;

	@Override
	public void onInitializeClient() {
		Config.load();
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		openKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.gestuet.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, category));

		ClientTickEvents.END_CLIENT_TICK.register(GestuetClient::onTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> {
			Stable.save();
			if (XAERO) de.gestuet.xaero.XaeroWaypoints.clear();
		});
		if (VIEHZUCHT) de.gestuet.compat.ViehzuchtCompat.init();
		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(MOD_ID, "guide"), GuideHud::render);

		ClientCommandRegistrationCallback.EVENT.register((dispatcher, ctx) -> dispatcher.register(
				ClientCommandManager.literal("gestuet")
						.executes(c -> {
							openStable = true;
							return 1;
						})
						.then(ClientCommandManager.literal("einstellungen").executes(c -> {
							openSettings = true;
							return 1;
						}))
						.then(ClientCommandManager.literal("benennen")
								.then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).executes(c -> nameLooked(c.getSource(),
										StringArgumentType.getString(c, "name")))))
						.then(ClientCommandManager.literal("weg")
								.executes(c -> stopGuide(c.getSource()))
								.then(ClientCommandManager.argument("name", StringArgumentType.greedyString()).executes(c -> guideTo(c.getSource(),
										StringArgumentType.getString(c, "name")))))));
	}

	private static boolean hasViehzuchtApi() {
		try {
			Class.forName("de.viehzucht.api.ViehzuchtApi", false, GestuetClient.class.getClassLoader());
			return true;
		} catch (ClassNotFoundException e) {
			return false;
		}
	}

	/** Auf einem Ottonien-Server (oder überall, wenn so eingestellt) und in einer Welt. */
	public static boolean isActive() {
		return active;
	}

	private static void onTick(Minecraft mc) {
		active = mc.level != null && mc.player != null && (!Config.get().onlyOnOttonien || onOttonien(mc));
		if (!active) {
			while (openKey.consumeClick()) ;
			openStable = openSettings = false;
			return;
		}
		ServerData server = mc.getCurrentServer();
		Stable.switchTo(server == null ? "einzelspieler" : server.ip);
		Stable.tick(mc);

		if (openSettings) {
			openSettings = false;
			mc.setScreen(new SettingsScreen(null));
		}
		if (openStable) {
			openStable = false;
			mc.setScreen(new StableScreen(null, null));
		}
		while (openKey.consumeClick()) {
			if (mc.screen == null) mc.setScreen(new StableScreen(null, target(mc)));
		}

		if (++tick % 20 == 0) {
			checkArrival(mc);
			if (XAERO) de.gestuet.xaero.XaeroWaypoints.sync();
		}
	}

	/**
	 * Taste direkt an der Tastatur abfangen, bevor andere Mods sie sehen (z. B. CommandKeys, das auf H „/h“ schickt).
	 * Nur im Spiel ohne offenes Fenster und ohne Strg/Alt, damit Strg + H weiter geht.
	 *
	 * @return true, wenn die Taste verbraucht ist
	 */
	public static boolean onRawKey(int key, int action, int modifiers) {
		Minecraft mc = Minecraft.getInstance();
		if (!active || mc.screen != null || mc.getOverlay() != null) return false;
		if ((modifiers & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_ALT | GLFW.GLFW_MOD_SUPER)) != 0) return false;
		if (openKey.isUnbound() || key != KeyBindingHelper.getBoundKeyOf(openKey).getValue()) return false;
		if (action == GLFW.GLFW_PRESS) mc.setScreen(new StableScreen(null, target(mc)));
		return true;
	}

	/** Das Pferd, das man anschaut, sonst das, auf dem man sitzt. */
	public static AbstractHorse target(Minecraft mc) {
		Entity e = mc.crosshairPickEntity;
		if (e instanceof AbstractHorse h) return h;
		if (mc.player != null && mc.player.getVehicle() instanceof AbstractHorse h) return h;
		return null;
	}

	/** Wegweiser ausschalten, sobald man beim Pferd angekommen ist. */
	private static void checkArrival(Minecraft mc) {
		for (Map.Entry<UUID, HorseEntry> en : Stable.all().entrySet()) {
			HorseEntry e = en.getValue();
			if (!e.guide) continue;
			AbstractHorse h = Stable.loaded(en.getKey());
			if (h == null || mc.player == null) continue;
			if (h.hasIndirectPassenger(mc.player) || mc.player.distanceToSqr(h) < 6 * 6) {
				e.guide = false;
				Stable.markDirty();
				mc.player.displayClientMessage(Component.literal(e.name + " ist hier").withColor(Names.NAME_COLOR), true);
			}
		}
	}

	/** Nur ein Wegweiser zur Zeit. */
	public static void setGuide(UUID id, boolean on) {
		for (Map.Entry<UUID, HorseEntry> en : Stable.all().entrySet()) {
			boolean want = on && en.getKey().equals(id);
			if (en.getValue().guide != want) {
				en.getValue().guide = want;
				Stable.markDirty();
			}
		}
	}

	private static boolean onOttonien(Minecraft mc) {
		ServerData server = mc.getCurrentServer();
		return server != null && server.ip.toLowerCase(Locale.ROOT).contains("ottonien");
	}

	private static void say(FabricClientCommandSource src, String text) {
		src.sendFeedback(Component.literal(text).withStyle(ChatFormatting.GOLD));
	}

	private static int nameLooked(FabricClientCommandSource src, String name) {
		AbstractHorse h = target(Minecraft.getInstance());
		if (h == null) {
			src.sendError(Component.literal("Guck zuerst ein Pferd an."));
			return 0;
		}
		boolean renamed = Stable.isMine(h);
		Stable.name(h, name);
		say(src, renamed ? "Umbenannt in " + name.strip() : name.strip() + " ist jetzt in deinem Gestüt");
		return 1;
	}

	private static int guideTo(FabricClientCommandSource src, String name) {
		String want = name.strip().toLowerCase(Locale.ROOT);
		for (Map.Entry<UUID, HorseEntry> en : Stable.all().entrySet()) {
			if (!en.getValue().name.toLowerCase(Locale.ROOT).equals(want)) continue;
			if (!en.getValue().hasPosition()) {
				src.sendError(Component.literal("Von " + en.getValue().name + " ist noch kein Ort bekannt."));
				return 0;
			}
			setGuide(en.getKey(), true);
			say(src, "Wegweiser zu " + en.getValue().name + " an");
			return 1;
		}
		src.sendError(Component.literal("Kein Pferd namens „" + name.strip() + "“ im Gestüt."));
		return 0;
	}

	private static int stopGuide(FabricClientCommandSource src) {
		setGuide(null, false);
		say(src, "Wegweiser aus");
		return 1;
	}
}
