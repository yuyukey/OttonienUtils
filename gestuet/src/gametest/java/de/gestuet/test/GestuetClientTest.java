package de.gestuet.test;

import de.gestuet.Config;
import de.gestuet.GestuetClient;
import de.gestuet.Names;
import de.gestuet.data.HorseEntry;
import de.gestuet.data.ServerValues;
import de.viehzucht.api.ViehzuchtApi;
import de.gestuet.data.Stable;
import de.gestuet.gui.SettingsScreen;
import de.gestuet.gui.StableScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

/** Pferd anschauen, benennen, Gestüt und Pass ansehen, Wegweiser und Wegpunkt ausprobieren. */
public class GestuetClientTest implements FabricClientGameTest {
	private static final String DASH = "--------------------------------";

	@Override
	public void runTest(ClientGameTestContext ctx) {
		checkValues();
		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			world.getServer().runCommand("gamemode creative @a");
			world.getServer().runCommand("time set day");
			world.getServer().runCommand("gamerule doDaylightCycle false");
			world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
			String attrs = "attributes:[{id:\"minecraft:movement_speed\",base:0.3d},{id:\"minecraft:jump_strength\",base:0.9d},{id:\"minecraft:max_health\",base:28d}]";
			world.getServer().runCommand("execute as @p at @s run summon horse ^ ^ ^4 {NoAI:1b,Tame:1b,Variant:258,Health:24f,Tags:[\"blitz\"],"
					+ "CustomName:{text:\"Reitpferd\",color:\"gold\"}," + attrs + "}");
			world.getServer().runCommand("execute as @p at @s run summon donkey ^3 ^ ^4 {NoAI:1b,Tame:1b,Tags:[\"esel\"]}");
			world.getClientWorld().waitForChunksRender();

			// Fremdes Pferd anschauen: nur Viehzuchts Tafel, mit Hinweis zum Benennen
			serverInfo(ctx, "blitz", List.of("- Reitpferd", "⚥  Geschlecht: Hengst (Männlich)", "🍽 Mast: 0/100", "💪 Leben: 25",
					"📏 Sprunghöhe: 1.47 Blöcke", "🐎 Geschwindigkeit: 14.97 Blöcke/s", "❤ Zuchtbereit: Mast 0/100"));
			ctx.runOnClient(mc -> {
				Entity h = mc.crosshairPickEntity;
				if (Stable.isMine(h)) throw new AssertionError("Pferd ist schon im Gestüt");
				var ext = ViehzuchtApi.extensions();
				if (ext.isEmpty() || !"[H] benennen".equals(ext.getFirst().hint(h))) throw new AssertionError("Hinweis fehlt");
				// Strg + H bleibt für andere Mods (Hilfe-Chat verlassen)
				if (GestuetClient.onRawKey(GLFW.GLFW_KEY_H, GLFW.GLFW_PRESS, GLFW.GLFW_MOD_CONTROL)) throw new AssertionError("Strg+H abgefangen");
			});
			ctx.takeScreenshot("gestuet-1-tafel-fremd");

			// Taste drücken: Gestüt öffnet mit dem neuen Pferd, Name eintippen, Enter
			ctx.getInput().pressKey(GLFW.GLFW_KEY_H);
			ctx.waitFor(mc -> mc.screen instanceof StableScreen, 40);
			ctx.waitTicks(5);
			ctx.takeScreenshot("gestuet-2-neues-pferd");
			ctx.getInput().typeChars("Blitz");
			ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
			ctx.waitTicks(5);
			UUID[] blitz = new UUID[1];
			ctx.runOnClient(mc -> {
				AbstractHorse h = find(mc, "blitz");
				HorseEntry e = Stable.get(h.getUUID());
				if (e == null || !"Blitz".equals(e.name)) throw new AssertionError("Nicht benannt: " + (e == null ? null : e.name));
				if (!"14.97 Blöcke/s".equals(ServerValues.speed(e)) || !"25".equals(ServerValues.health(e)))
					throw new AssertionError("Werte vom Server fehlen: " + e.values);
				if (!"Blitz".equals(ViehzuchtApi.extensions().getFirst().title(h))) throw new AssertionError("Name nicht auf der Tafel");
				if (!"Reitpferd".equals(e.breed)) throw new AssertionError("Rasse: " + e.breed);
				if (!"Fuchs, weiße Abzeichen".equals(Stable.coat(e))) throw new AssertionError("Fell: " + Stable.coat(e));
				blitz[0] = h.getUUID();
			});
			ctx.takeScreenshot("gestuet-3-pferdepass");
			ctx.runOnClient(mc -> mc.setScreen(null));
			look(ctx, "blitz");
			ctx.takeScreenshot("gestuet-3b-tafel-benannt");

			// Name über dem Pferd, auch ohne es anzuschauen
			ctx.runOnClient(mc -> {
				AbstractHorse h = find(mc, "blitz");
				Component tag = Names.label(h);
				if (tag == null || !tag.getString().equals("Blitz")) throw new AssertionError("Namenszeile: " + (tag == null ? null : tag.getString()));
				if (!Names.forceShow(h)) throw new AssertionError("Name wird nicht gezeigt");
				mc.player.setYRot(25);
			});
			ctx.waitTicks(5);
			ctx.takeScreenshot("gestuet-4-name-ueber-pferd");

			// Esel per Befehl benennen, Pass mit Notizen
			look(ctx, "esel");
			ctx.runOnClient(mc -> mc.player.connection.sendCommand("gestuet benennen Emil"));
			ctx.waitTicks(3);
			ctx.runOnClient(mc -> {
				HorseEntry e = Stable.get(find(mc, "esel").getUUID());
				if (e == null || !"Emil".equals(e.name)) throw new AssertionError("Esel nicht benannt");
				e.notes = "Trägt die Waren zum Markt";
				e.favorite = true;
				mc.setScreen(new StableScreen(null, find(mc, "esel")));
			});
			ctx.waitTicks(8);
			ctx.takeScreenshot("gestuet-5-esel-pass");
			ctx.runOnClient(mc -> mc.setScreen(new StableScreen(null, null)));
			ctx.waitTicks(8);
			ctx.takeScreenshot("gestuet-6-liste");

			// Wegweiser: weggehen, Pfeil zeigt zum Pferd, beim Ankommen geht er aus
			ctx.runOnClient(mc -> {
				mc.setScreen(null);
				GestuetClient.setGuide(blitz[0], true);
			});
			world.getServer().runCommand("execute as @p at @s run tp @s ~-40 ~ ~-30 90 0");
			ctx.waitTicks(30);
			ctx.takeScreenshot("gestuet-7-wegweiser");
			ctx.runOnClient(mc -> {
				if (!Stable.get(blitz[0]).guide) throw new AssertionError("Wegweiser zu früh aus");
			});
			world.getServer().runCommand("execute as @p at @s run tp @s ~40 ~ ~30 0 0");
			ctx.waitFor(mc -> !Stable.get(blitz[0]).guide, 80);

			// Wegpunkt in Xaero's Minimap, wenn sie da ist
			if (FabricLoader.getInstance().isModLoaded("xaerominimap")) {
				ctx.runOnClient(mc -> Stable.get(blitz[0]).waypoint = true);
				ctx.waitFor(mc -> de.gestuet.xaero.XaeroWaypoints.has(blitz[0]), 100);
				ctx.runOnClient(mc -> Stable.get(blitz[0]).waypoint = false);
				ctx.waitFor(mc -> !de.gestuet.xaero.XaeroWaypoints.has(blitz[0]), 60);
			}

			ctx.runOnClient(mc -> mc.setScreen(new SettingsScreen(null)));
			ctx.waitTicks(5);
			ctx.takeScreenshot("gestuet-8-einstellungen");
			ctx.runOnClient(mc -> {
				mc.setScreen(null);
				Stable.markDirty();
				Stable.save();
				var dir = FabricLoader.getInstance().getConfigDir().resolve("gestuet");
				try (var files = Files.list(dir)) {
					if (files.findAny().isEmpty()) throw new AssertionError("Gestüt nicht gespeichert");
				} catch (java.io.IOException ex) {
					throw new AssertionError(ex);
				}
				if (Config.get().onlyOnOttonien) throw new AssertionError("Testkonfiguration fehlt");
			});
		}
	}

	private static void checkValues() {
		HorseEntry e = new HorseEntry();
		e.values.put("Geschwindigkeit", "14.97 Blöcke/s");
		e.values.put("Sprunghöhe", "1.47 Blöcke");
		e.values.put("Leben", "25");
		if (!"14,97 Bl./s".equals(ServerValues.pretty(ServerValues.speed(e)))) throw new AssertionError("Tempo: " + ServerValues.speed(e));
		if (!"1,47 Bl.".equals(ServerValues.pretty(ServerValues.jump(e)))) throw new AssertionError("Sprung");
		if (Math.abs(ServerValues.speedNumber(e) - 14.97) > 1e-9) throw new AssertionError("Tempo-Zahl");
		if (!"–".equals(ServerValues.pretty(ServerValues.health(new HorseEntry())))) throw new AssertionError("Leer");
	}

	/** Info-Nachricht des Servers so einspielen, wie Viehzucht sie bei Shift + Rechtsklick bekommt. */
	private static void serverInfo(ClientGameTestContext ctx, String tag, List<String> lines) {
		look(ctx, tag);
		ctx.runOnClient(mc -> {
			de.viehzucht.data.Tracker.onInteract(mc.crosshairPickEntity, true);
			mc.getChatListener().handleSystemMessage(Component.literal(DASH), false);
			for (String l : lines) mc.getChatListener().handleSystemMessage(Component.literal(l), false);
			mc.getChatListener().handleSystemMessage(Component.literal(DASH), false);
		});
		ctx.waitTicks(15);
	}

	private static AbstractHorse find(Minecraft mc, String tag) {
		for (Entity e : mc.level.entitiesForRendering())
			if (e instanceof AbstractHorse h && tagged(mc, e, tag)) return h;
		throw new AssertionError("Kein Tier mit Tag " + tag);
	}

	private static boolean tagged(Minecraft mc, Entity e, String tag) {
		var server = mc.getSingleplayerServer();
		if (server == null) return false;
		Entity s = server.overworld().getEntity(e.getUUID());
		return s != null && s.getTags().contains(tag);
	}

	private static void look(ClientGameTestContext ctx, String tag) {
		ctx.waitFor(mc -> {
			for (Entity e : mc.level.entitiesForRendering())
				if (tagged(mc, e, tag)) mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, e.getBoundingBox().getCenter());
			return mc.crosshairPickEntity != null && tagged(mc, mc.crosshairPickEntity, tag);
		}, 200);
		ctx.waitTicks(8);
	}
}
