package de.viehzucht.test;

import de.viehzucht.data.AnimalInfo;
import de.viehzucht.data.AnimalStore;
import de.viehzucht.data.AutoQuery;
import de.viehzucht.data.Species;
import de.viehzucht.data.Tracker;
import de.viehzucht.Config;
import de.viehzucht.gui.HudPositionScreen;
import de.viehzucht.gui.InfoHud;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;

import java.util.List;

/** Echte Server-Nachrichten aus der Analyse einspielen und das Overlay in allen Zuständen ansehen. */
public class ViehzuchtClientTest implements FabricClientGameTest {
	private static final String DASH = "--------------------------------";

	@Override
	public void runTest(ClientGameTestContext ctx) {
		checkParser();
		registerServerMenu();

		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			world.getServer().runCommand("gamemode creative @a");
			world.getServer().runCommand("time set day");
			world.getServer().runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 0");
			String name = "CustomName:{text:\"Rotvieh Rind\",color:\"gold\"}";
			world.getServer().runCommand("execute as @p at @s run summon cow ^ ^ ^3 {NoAI:1b,Tags:[\"kuh\"]," + name + "}");
			world.getServer().runCommand("execute as @p at @s run summon cow ^2 ^ ^3 {NoAI:1b,Tags:[\"bulle\"]," + name + "}");
			world.getServer().runCommand("execute as @p at @s run summon cow ^-2 ^ ^3 {NoAI:1b,Age:-20000,Tags:[\"kalb\"]," + name + "}");
			world.getServer().runCommand("execute as @p at @s run summon sheep ^4 ^ ^3 {NoAI:1b,Tags:[\"zaupel\"],CustomName:{text:\"Zaupel\",color:\"gold\"}}");
			world.getClientWorld().waitForChunksRender();

			// Noch nie angeklickt: Hinweis und Werte aus der Tabelle
			look(ctx, "kuh");
			ctx.takeScreenshot("viehzucht-1-unbekannt");

			// Kuh mit zu wenig Mast
			click(ctx, "kuh", List.of("- Rotvieh Rind", "⚥  Geschlecht: Kuh (Weiblich)", "🍽 Mast: 65/80",
					"⏲  Mastverlust: in 22m 3s", "🥛 Melkbar: Bereit", "❤ Paarungsbereit: Mast 65/80"));
			ctx.runOnClient(mc -> {
				AnimalInfo.Status st = InfoHud.status(mc.crosshairPickEntity, System.currentTimeMillis());
				if (st.state() != AnimalInfo.State.NEED_MAST) throw new AssertionError("Kuh: " + st);
				AnimalInfo info = AnimalStore.get(mc.crosshairPickEntity.getUUID());
				if (!"w".equals(info.gender) || info.mast != 65 || info.mastMax != 80) throw new AssertionError("Kuh-Werte falsch");
			});
			ctx.takeScreenshot("viehzucht-2-kuh-mast");

			// Bulle bereit
			click(ctx, "bulle", List.of("- Rotvieh Rind", "⚥  Geschlecht: Bulle (Männlich)", "🍽 Mast: 80/80",
					"⏲  Mastverlust: in 2h 10m", "🥛 Melkbar: Nur weiblich", "❤ Paarungsbereit: Bereit"));
			ctx.runOnClient(mc -> {
				AnimalInfo.Status st = InfoHud.status(mc.crosshairPickEntity, System.currentTimeMillis());
				if (st.state() != AnimalInfo.State.READY) throw new AssertionError("Bulle: " + st);
			});
			ctx.takeScreenshot("viehzucht-3-bulle-bereit");

			// Kalb wächst noch
			click(ctx, "kalb", List.of("- Rotvieh Rind", "⚥  Geschlecht: Bulle (Männlich)", "🍽 Mast: 0/80",
					"⏲  Mastverlust: sobald das Tier gefüttert wurde", "🥛 Melkbar: Nur weiblich", "❤ Paarungsbereit: wächst noch 1d 16h | Mast 0/80"));
			ctx.runOnClient(mc -> {
				AnimalInfo.Status st = InfoHud.status(mc.crosshairPickEntity, System.currentTimeMillis());
				if (st.state() != AnimalInfo.State.GROWING || !st.text().startsWith("wächst noch 1d 1")) throw new AssertionError("Kalb: " + st);
			});
			ctx.takeScreenshot("viehzucht-4-kalb");

			// Zaupel nach beobachteter Paarung: geschätzte Wartezeit
			click(ctx, "zaupel", List.of("- Zaupel", "⚥  Geschlecht: Schaf (Weiblich)", "🍽 Mast: 30/30",
					"⏲  Mastverlust: in 40m", "✂ Scherbar: Bereit", "❤ Paarungsbereit: Bereit"));
			ctx.runOnClient(mc -> {
				Entity e = mc.crosshairPickEntity;
				AnimalStore.get(e.getUUID()).bredAt = System.currentTimeMillis();
				AnimalInfo.Status st = InfoHud.status(e, System.currentTimeMillis());
				if (st.state() != AnimalInfo.State.WAIT || !st.estimated()) throw new AssertionError("Zaupel: " + st);
			});
			ctx.waitTicks(8);
			ctx.takeScreenshot("viehzucht-5-zaupel-wartet");

			// Scheren: Klick mit Schere, Server schert das Schaf, dann leuchtet es bis „Scherbar: Bereit“
			ctx.runOnClient(mc -> {
				Entity e = mc.crosshairPickEntity;
				if (de.viehzucht.data.Shearing.glows(e)) throw new AssertionError("Leuchtet schon vor dem Scheren");
				de.viehzucht.data.Shearing.onInteract(e, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHEARS), false);
			});
			world.getServer().runCommand("execute as @e[tag=zaupel] run data merge entity @s {Sheared:1b}");
			ctx.waitTicks(10);
			ctx.runOnClient(mc -> {
				Entity e = mc.crosshairPickEntity;
				if (!de.viehzucht.data.Shearing.glows(e) || !mc.shouldEntityAppearGlowing(e)) throw new AssertionError("Geschorenes Schaf leuchtet nicht");
				if (e.getTeamColor() != de.viehzucht.data.Shearing.COLOR) throw new AssertionError("Farbe: " + Integer.toHexString(e.getTeamColor()));
				long left = AnimalStore.get(e.getUUID()).shearReadyAt() - System.currentTimeMillis();
				if (left < AnimalInfo.SHEAR_MS - 60_000 || left > AnimalInfo.SHEAR_MS) throw new AssertionError("Wartezeit: " + left);
			});
			ctx.takeScreenshot("viehzucht-5b-zaupel-geschoren");
			// Neue Info mit genauer Zeit: leuchtet weiter; „Bereit“: aus
			click(ctx, "zaupel", List.of("- Zaupel", "⚥  Geschlecht: Schaf (Weiblich)", "🍽 Mast: 10/30", "✂ Scherbar: in 5h 59m"));
			ctx.runOnClient(mc -> {
				if (!de.viehzucht.data.Shearing.glows(mc.crosshairPickEntity)) throw new AssertionError("Leuchten nach neuer Info weg");
			});
			click(ctx, "zaupel", List.of("- Zaupel", "⚥  Geschlecht: Schaf (Weiblich)", "🍽 Mast: 30/30", "✂ Scherbar: Bereit"));
			ctx.runOnClient(mc -> {
				if (de.viehzucht.data.Shearing.glows(mc.crosshairPickEntity)) throw new AssertionError("Leuchtet trotz „Scherbar: Bereit“");
			});

			// Gepaarte Kuh leuchtet rosa, bis der Server keine Wartezeit mehr nennt
			look(ctx, "kuh");
			ctx.runOnClient(mc -> {
				Entity e = mc.crosshairPickEntity;
				if (de.viehzucht.data.Breeding.glows(e)) throw new AssertionError("Kuh leuchtet schon vor der Paarung");
				AnimalStore.get(e.getUUID()).bredAt = System.currentTimeMillis();
				if (!de.viehzucht.data.Breeding.glows(e) || !mc.shouldEntityAppearGlowing(e)) throw new AssertionError("Gepaarte Kuh leuchtet nicht");
				if (e.getTeamColor() != de.viehzucht.data.Breeding.COLOR) throw new AssertionError("Kuh-Farbe: " + Integer.toHexString(e.getTeamColor()));
			});
			ctx.takeScreenshot("viehzucht-5c-kuh-gepaart");
			click(ctx, "kuh", List.of("- Rotvieh Rind", "⚥  Geschlecht: Kuh (Weiblich)", "🍽 Mast: 0/80", "❤ Paarungsbereit: in 23h 59m | Mast 0/80"));
			ctx.runOnClient(mc -> {
				if (!de.viehzucht.data.Breeding.glows(mc.crosshairPickEntity)) throw new AssertionError("Kuh-Leuchten nach neuer Info weg");
			});
			click(ctx, "kuh", List.of("- Rotvieh Rind", "⚥  Geschlecht: Kuh (Weiblich)", "🍽 Mast: 10/80", "❤ Paarungsbereit: Mast 10/80"));
			ctx.runOnClient(mc -> {
				if (de.viehzucht.data.Breeding.glows(mc.crosshairPickEntity)) throw new AssertionError("Kuh leuchtet trotz abgelaufener Wartezeit");
			});
			// Paarung nicht gesehen, aber der Server nennt eine Wartezeit: leuchtet auch
			click(ctx, "bulle", List.of("- Rotvieh Rind", "⚥  Geschlecht: Bulle (Männlich)", "🍽 Mast: 0/80", "❤ Paarungsbereit: in 20h 3m | Mast 0/80"));
			ctx.runOnClient(mc -> {
				if (!de.viehzucht.data.Breeding.glows(mc.crosshairPickEntity)) throw new AssertionError("Bulle mit Wartezeit leuchtet nicht");
			});
			click(ctx, "bulle", List.of("- Rotvieh Rind", "⚥  Geschlecht: Bulle (Männlich)", "🍽 Mast: 80/80", "❤ Paarungsbereit: Bereit"));
			// Auch andere Tiere: Schaf nach Paarung rosa, solange es nicht geschoren leuchtet
			click(ctx, "zaupel", List.of("- Zaupel", "⚥  Geschlecht: Schaf (Weiblich)", "🍽 Mast: 0/30", "✂ Scherbar: Bereit", "❤ Paarungsbereit: in 11h 59m | Mast 0/30"));
			ctx.runOnClient(mc -> {
				Entity e = mc.crosshairPickEntity;
				if (!de.viehzucht.data.Breeding.glows(e) || e.getTeamColor() != de.viehzucht.data.Breeding.COLOR) throw new AssertionError("Gepaartes Schaf leuchtet nicht rosa");
			});
			click(ctx, "zaupel", List.of("- Zaupel", "⚥  Geschlecht: Schaf (Weiblich)", "🍽 Mast: 30/30", "✂ Scherbar: Bereit", "❤ Paarungsbereit: Bereit"));
			look(ctx, "kalb");
			ctx.runOnClient(mc -> {
				AnimalStore.getOrCreate(mc.crosshairPickEntity.getUUID()).bredAt = System.currentTimeMillis();
				if (de.viehzucht.data.Breeding.glows(mc.crosshairPickEntity)) throw new AssertionError("Kalb leuchtet");
			});
			// Herzchen als Partikel vom Server zählen als verliebt
			world.getServer().runCommand("execute as @e[tag=kuh] at @s run particle heart ~ ~1.2 ~ 0.3 0.3 0.3 0 3 force");
			ctx.waitTicks(5);
			look(ctx, "kuh");
			ctx.runOnClient(mc -> {
				long loved = AnimalStore.get(mc.crosshairPickEntity.getUUID()).lovedAt;
				if (System.currentTimeMillis() - loved > 5_000) throw new AssertionError("Herzchen-Partikel nicht erkannt");
			});

			// Automatische Abfrage: neues Rind anvisieren, ohne Antwort einmal mit Schleichen nachfassen, dann Ruhe
			world.getServer().runCommand("execute as @p at @s run summon cow ~ ~ ~-3 {NoAI:1b,Tags:[\"neu\"]," + name + "}");
			int[] sentBefore = new int[1];
			ctx.runOnClient(mc -> sentBefore[0] = AutoQuery.sentCount());
			look(ctx, "neu");
			ctx.waitFor(mc -> AutoQuery.sentCount() >= sentBefore[0] + 1, 100);
			ctx.takeScreenshot("viehzucht-6-frage-ab");
			// Nach der Abfrage räumt die Mod das Schleichen auf dem Server auf (Schleichen an, dann aus)
			ctx.waitFor(mc -> !AutoQuery.cleaningUp(), 20);
			ctx.waitTicks(2);
			ctx.runOnClient(mc -> {
				var sp = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
				if (sp.isShiftKeyDown() || sp.getLastClientInput().shift()) throw new AssertionError("Server hält Spieler für schleichend");
				if (mc.player.isShiftKeyDown()) throw new AssertionError("Client schleicht");
			});
			ctx.waitFor(mc -> AutoQuery.sentCount() >= sentBefore[0] + 2, 120);
			ctx.waitTicks(80);
			ctx.runOnClient(mc -> {
				if (AutoQuery.sentCount() != sentBefore[0] + 2) throw new AssertionError("Zu viele Abfragen: " + (AutoQuery.sentCount() - sentBefore[0]));
				if (mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst().isShiftKeyDown()) throw new AssertionError("Schleichen nicht gelöst");
			});

			menuTest(ctx, world, name);

			// Tafel größer und verschoben
			ctx.runOnClient(mc -> {
				Config.get().hudScale = 1.5f;
				Config.get().offsetX = -60;
				Config.get().offsetY = -70;
			});
			look(ctx, "bulle");
			ctx.takeScreenshot("viehzucht-7-gross-verschoben");
			ctx.runOnClient(mc -> {
				int gw = mc.getWindow().getGuiScaledWidth(), gh = mc.getWindow().getGuiScaledHeight();
				int[] p = InfoHud.position(gw, gh, 100, 50);
				if (p[0] != gw / 2 + 14 - 60 || p[1] != gh / 2 - 14 - 70) throw new AssertionError("Position: " + p[0] + "," + p[1]);
				int[] edge = InfoHud.position(gw, gh, 100, 50);
				Config.get().offsetX = 5000;
				edge = InfoHud.position(gw, gh, 100, 50);
				if (edge[0] != gw - 2 - 100) throw new AssertionError("Rand: " + edge[0]);
				Config.get().offsetX = -60;
				mc.setScreen(new HudPositionScreen());
			});
			ctx.waitTicks(3);
			ctx.takeScreenshot("viehzucht-8-anpassen");
			ctx.runOnClient(mc -> mc.setScreen(new de.viehzucht.gui.SettingsScreen(null)));
			ctx.waitTicks(10);
			ctx.takeScreenshot("viehzucht-9-einstellungen");
			ctx.runOnClient(mc -> {
				var s = (de.viehzucht.gui.SettingsScreen) mc.screen;
				for (var c : List.copyOf(s.children()))
					if (c instanceof net.minecraft.client.gui.components.AbstractWidget w && w.getMessage().getString().equals("Allgemein"))
						w.onClick(new net.minecraft.client.input.MouseButtonEvent(w.getX() + 2, w.getY() + 2, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("viehzucht-9b-einstellungen-allgemein");
			ctx.runOnClient(mc -> {
				mc.setScreen(null);
				Config.get().hudScale = 1.0f;
				Config.get().offsetX = 0;
				Config.get().offsetY = 0;
			});

			// Auf dem eigenen Pferd: keine Tafel für das Reittier
			world.getServer().runCommand("execute as @p at @s run summon horse ~ ~ ~ {NoAI:1b,Tame:1b,Tags:[\"ross\"],CustomName:{text:\"Reitpferd\",color:\"gold\"},SaddleItem:{id:\"saddle\",count:1}}");
			world.getServer().runCommand("execute as @p at @s run ride @s mount @e[tag=ross,limit=1,sort=nearest]");
			ctx.waitFor(mc -> mc.player.getVehicle() != null, 60);
			ctx.runOnClient(mc -> {
				mc.crosshairPickEntity = mc.player.getVehicle();
				if (InfoHud.target(mc) != null) throw new AssertionError("Tafel für das eigene Reittier");
			});
			world.getServer().runCommand("execute as @p run ride @s dismount");
			ctx.waitFor(mc -> mc.player.getVehicle() == null, 60);

			// Fremde Nachrichten ohne Klick bleiben unberührt
			ctx.runOnClient(mc -> {
				int before = AnimalStore.size();
				mc.getChatListener().handleSystemMessage(Component.literal(DASH), false);
				mc.getChatListener().handleSystemMessage(Component.literal("⚥  Geschlecht: Kuh (Weiblich)"), false);
				mc.getChatListener().handleSystemMessage(Component.literal(DASH), false);
				if (AnimalStore.size() != before) throw new AssertionError("Nachricht ohne Klick wurde zugeordnet");
			});
		}
	}

	private static volatile int menusOpened, infoClicks;
	private static volatile boolean answerClicks = true;

	/** Wie der Server: Schleichen + Rechtsklick öffnet „Tier“, der Klick auf das Buch schließt es und schickt die Werte. */
	private static void registerServerMenu() {
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() || !entity.getTags().contains("menue") || !player.isShiftKeyDown()
					|| hand != net.minecraft.world.InteractionHand.MAIN_HAND || hit != null) return net.minecraft.world.InteractionResult.PASS;
			var box = new net.minecraft.world.SimpleContainer(9);
			box.setItem(3, item(net.minecraft.world.item.Items.NAME_TAG, "§aName ändern"));
			box.setItem(5, item(net.minecraft.world.item.Items.BOOK, "§eTierinfo einsehen"));
			menusOpened++;
			player.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inv, p) -> new net.minecraft.world.inventory.ChestMenu(
					net.minecraft.world.inventory.MenuType.GENERIC_9x1, id, inv, box, 1) {
				@Override
				public void clicked(int slot, int button, net.minecraft.world.inventory.ClickType type, net.minecraft.world.entity.player.Player who) {
					if (slot != 5) return;
					infoClicks++;
					if (!answerClicks) return;
					((net.minecraft.server.level.ServerPlayer) who).closeContainer();
					for (String l : List.of(DASH, "- Rotvieh Rind", "Tiertyp: Rotvieh Rind", "Name: -", "⚥  Geschlecht: Kuh (Weiblich)", "🍽 Mast: 41/80", "❤ Zuchtbereit: Mast 41/80", DASH))
						who.displayClientMessage(Component.literal(l), false);
				}
			}, Component.literal("§2Tier")));
			return net.minecraft.world.InteractionResult.SUCCESS;
		});
	}

	private static net.minecraft.world.item.ItemStack item(net.minecraft.world.item.Item i, String name) {
		var s = new net.minecraft.world.item.ItemStack(i);
		s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(name));
		return s;
	}

	/** Nur dieses eine Tier wieder unbekannt machen, damit die Mod es neu abfragt. */
	private static void forget(ClientGameTestContext ctx) {
		ctx.runOnClient(mc -> {
			AnimalInfo i = AnimalStore.get(mc.crosshairPickEntity.getUUID());
			i.capturedAt = 0;
			i.mast = -1;
		});
	}

	private static void menuTest(ClientGameTestContext ctx, TestSingleplayerContext world, String name) {
		boolean[] shown = new boolean[1];
		net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen) shown[0] = true;
		});
		world.getServer().runCommand("kill @e[tag=neu]");
		world.getServer().runCommand("execute as @p at @s run summon cow ~ ~ ~-3 {NoAI:1b,Tags:[\"menue\",\"menue1\"]," + name + "}");
		look(ctx, "menue1");
		ctx.waitFor(mc -> AnimalStore.get(mc.crosshairPickEntity.getUUID()) != null && AnimalStore.get(mc.crosshairPickEntity.getUUID()).mast == 41, 160);
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> {
			if (shown[0] || mc.screen != null) throw new AssertionError("Tier-Menü war sichtbar");
			if (infoClicks != 1) throw new AssertionError("Klicks auf die Info: " + infoClicks);
			if (de.viehzucht.data.AnimalMenu.hiddenOpen()) throw new AssertionError("Menü noch offen");
			AnimalInfo i = AnimalStore.get(mc.crosshairPickEntity.getUUID());
			if (!"Rotvieh Rind".equals(i.name) || i.line("Tiertyp", "Name") != null) throw new AssertionError("Neue Zeilen: " + i.name);
			var sp = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
			if (sp.containerMenu != sp.inventoryMenu) throw new AssertionError("Server hält das Menü für offen");
			if (sp.isShiftKeyDown()) throw new AssertionError("Server hält Spieler für schleichend");
			i.mast = -1;
		});
		ctx.takeScreenshot("viehzucht-6b-ohne-menue");
		// Chat aufgemacht, während die Antwort kommt: bleibt offen
		forget(ctx);
		int before = menusOpened;
		ctx.waitFor(mc -> AutoQuery.sentCount() > 0 && menusOpened > before, 160);
		ctx.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.ChatScreen("", false)));
		ctx.waitTicks(20);
		ctx.runOnClient(mc -> {
			if (!(mc.screen instanceof net.minecraft.client.gui.screens.ChatScreen)) throw new AssertionError("Chat wurde geschlossen");
			mc.setScreen(null);
		});
		// Server antwortet nicht auf den Klick: Menü trotzdem schließen
		answerClicks = false;
		forget(ctx);
		int clicks = infoClicks;
		ctx.waitFor(mc -> infoClicks > clicks, 160);
		ctx.waitTicks(45);
		ctx.runOnClient(mc -> {
			var sp = mc.getSingleplayerServer().getPlayerList().getPlayers().getFirst();
			if (shown[0] || sp.containerMenu != sp.inventoryMenu || de.viehzucht.data.AnimalMenu.hiddenOpen()) throw new AssertionError("Menü ohne Antwort nicht geschlossen");
		});
		ctx.waitTicks(30);
		answerClicks = true;
		// Eigener Shift + Rechtsklick: Menü sichtbar, Info zählt auch nach längerem Warten
		ctx.getInput().holdKey(o -> o.keyShift);
		ctx.waitTicks(3);
		look(ctx, "menue1");
		ctx.getInput().pressKey(o -> o.keyUse);
		ctx.waitFor(mc -> mc.screen instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen, 60);
		ctx.getInput().releaseKey(o -> o.keyShift);
		ctx.waitTicks(80);
		ctx.takeScreenshot("viehzucht-6c-eigenes-menue");
		ctx.runOnClient(mc -> mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId, 5, 0, net.minecraft.world.inventory.ClickType.PICKUP, mc.player));
		ctx.waitTicks(10);
		ctx.runOnClient(mc -> {
			if (mc.screen != null) throw new AssertionError("Eigenes Menü nicht zu");
			var i = AnimalStore.get(mc.crosshairPickEntity.getUUID());
			if (i == null || i.mast != 41) throw new AssertionError("Info aus eigenem Menü nicht übernommen");
		});
		world.getServer().runCommand("kill @e[tag=menue]");
	}

	private static void look(ClientGameTestContext ctx, String tag) {
		ctx.waitFor(mc -> {
			for (Entity e : mc.level.entitiesForRendering()) {
				if (tagged(mc, e, tag)) mc.player.lookAt(EntityAnchorArgument.Anchor.EYES, e.getBoundingBox().getCenter());
			}
			return mc.crosshairPickEntity != null && tagged(mc, mc.crosshairPickEntity, tag);
		}, 200);
		// Tafel fertig einblenden lassen
		ctx.waitTicks(8);
	}

	/** Tags kennt nur der Server, deshalb in der Server-Welt nachsehen. */
	private static boolean tagged(Minecraft mc, Entity e, String tag) {
		var server = mc.getSingleplayerServer();
		if (server == null) return false;
		Entity se = server.overworld().getEntity(e.getUUID());
		return se != null && se.getTags().contains(tag);
	}

	private static void click(ClientGameTestContext ctx, String tag, List<String> lines) {
		look(ctx, tag);
		ctx.runOnClient(mc -> {
			Tracker.onInteract(mc.crosshairPickEntity, true);
			mc.getChatListener().handleSystemMessage(Component.literal(DASH), false);
			for (String l : lines) mc.getChatListener().handleSystemMessage(Component.literal(l), false);
			mc.getChatListener().handleSystemMessage(Component.literal(DASH), false);
			if (AnimalStore.get(mc.crosshairPickEntity.getUUID()) == null) throw new AssertionError("Nicht erfasst: " + tag);
		});
		ctx.waitTicks(3);
	}

	private static void checkParser() {
		if (AnimalInfo.parseDuration("in 22m 3s") != 22 * 60_000L + 3000) throw new AssertionError("Dauer 22m 3s");
		if (AnimalInfo.parseDuration("wächst noch 1d 16h | Mast 0/80") != 40 * 3_600_000L) throw new AssertionError("Dauer 1d 16h");
		if (AnimalInfo.parseDuration("Mast 0/80") != -1) throw new AssertionError("Mast ist keine Dauer");
		if (!AnimalInfo.formatDuration(3_600_000L * 25).equals("1d 1h")) throw new AssertionError("Format");
		if (Species.byName("Rotvieh-Rind") == null || Species.byName("Rotvieh Rind").breedMast() != 80) throw new AssertionError("Art");
		AnimalInfo horse = AnimalInfo.parse(List.of("- Reitpferd", "⚥  Geschlecht: Hengst (Männlich)", "💪 Leben: 25",
				"📏 Sprunghöhe: 1.47 Blöcke", "🍽 Mast: 0/100", "❤ Zuchtbereit: Mast 0/100"), 1000);
		if (horse == null || !"Reitpferd".equals(horse.name) || !"m".equals(horse.gender) || !"Hengst".equals(horse.genderWord)
				|| horse.mastMax != 100 || horse.line("Sprunghöhe") == null) throw new AssertionError("Pferd: " + horse);
		AnimalInfo.Status st = horse.breedStatus(2000, Species.byName("Reitpferd"), false);
		if (st.state() != AnimalInfo.State.NEED_MAST || !st.text().equals("braucht Mast 0/100")) throw new AssertionError("Pferd-Status: " + st);
	}
}
