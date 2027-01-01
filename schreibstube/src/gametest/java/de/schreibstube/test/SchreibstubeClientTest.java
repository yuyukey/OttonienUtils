package de.schreibstube.test;

import de.schreibstube.Archive;
import de.schreibstube.Config;
import de.schreibstube.gui.ArchiveScreen;
import de.schreibstube.SchreibstubeClient;
import de.schreibstube.gui.ViewScreen;
import de.schreibstube.gui.ParchmentScreen;
import de.schreibstube.hand.Letters;
import de.schreibstube.gui.LetterScreen;
import de.schreibstube.gui.RecipientScreen;
import de.schreibstube.gui.SettingsScreen;
import de.schreibstube.send.HeldLetter;
import de.schreibstube.send.LetterSender;
import de.schreibstube.text.Courier;
import de.schreibstube.text.RichText;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** Prüft die Nachbildung des Brief-Plugins und macht Screenshots der Schreibstube. */
public class SchreibstubeClientTest implements FabricClientGameTest {
	static final String LETTER = "§6§lAn den edlen Herrn von Geldern§r\n\n"
			+ "Werter Freund, mit großer Freude habe ich Euren letzten Brief empfangen. Die Ernte in §2Merdorf§r war in diesem Jahr "
			+ "reichlich, und die Händler aus dem Süden bringen §oneue Stoffe§r und Gewürze auf den Markt. Ich lade Euch herzlich ein, "
			+ "zum §nErntefest§r am nächsten Sonntag zu kommen. Es wird Musik, Wein und ein großes Turnier geben.\n\n"
			+ "Bitte gebt mir bis Freitag Bescheid, ob Ihr kommen könnt, damit ich ein Zimmer im Gasthaus richten lasse.\n"
			+ "\f§lNachtrag:§r Bringt bitte das Banner Eures Hauses mit.\n\n§oHochachtungsvoll,§r\n§lyuyukey";

	@Override
	public void runTest(ClientGameTestContext ctx) {
		// Der Test soll auf dem Rechner nicht zu hören sein
		ctx.runOnClient(mc -> mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(0.0));
		checkCourier();

		try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
			world.getServer().runCommand("gamemode creative @a");
			world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:phantom_membrane[minecraft:custom_name='Pergament und Feder']");
			world.getClientWorld().waitForChunksRender();

			// Schreibzeug weiter links: Server würde das nehmen, also warnen
			String supply = "minecraft:phantom_membrane[minecraft:custom_name='Pergament und Feder']";
			ctx.runOnClient(mc -> mc.player.getInventory().setSelectedSlot(4));
			world.getServer().runCommand("item replace entity @a hotbar.4 with " + supply);
			ctx.waitTicks(3);
			ctx.runOnClient(mc -> {
				String err = HeldLetter.checkInventory(mc.player);
				if (err == null || !err.contains("Hotbar-Platz 1")) throw new AssertionError("Pergament links nicht erkannt: " + err);
			});
			world.getServer().runCommand("item replace entity @a hotbar.0 with minecraft:air");
			ctx.waitTicks(3);
			ctx.runOnClient(mc -> {
				String err = HeldLetter.checkInventory(mc.player);
				if (err != null) throw new AssertionError("Pergament in der Hand abgelehnt: " + err);
				if (LetterSender.start(List.of("Hallo")) != null) throw new AssertionError("Start abgelehnt");
			});
			// So wie der Server (oder Mouse Wheelie): der Brief landet im Inventar, nicht in der Hand
			ctx.waitTicks(10);
			world.getServer().runCommand("item replace entity @a inventory.3 with minecraft:written_book[minecraft:written_book_content="
					+ "{title:\"§7Brief von §6Player0\",author:\"Player0\",pages:[\"Hallo\"]}]");
			ctx.waitFor(mc -> HeldLetter.isStarted(mc.player.getMainHandItem()), 200);
			ctx.waitFor(mc -> !LetterSender.busy(), 200);
			ctx.runOnClient(mc -> {
				if (!HeldLetter.isStarted(mc.player.getMainHandItem())) throw new AssertionError("Brief nicht zurück in der Hand");
				if (!HeldLetter.isFresh(mc.player.getInventory().getItem(12))) throw new AssertionError("Pergament nicht getauscht");
				if (!HeldLetter.existingPages(mc.player.getMainHandItem()).equals(List.of("Hallo"))) throw new AssertionError("Seiten des Briefs");
				mc.setScreen(null);
			});
			ctx.waitTicks(3);

			// Mouse Wheelie: Server tauscht Pergament gegen Brief in zwei Schritten, 55 Pergamente im Inventar
			mouseWheelie(ctx, world, supply, false);
			mouseWheelie(ctx, world, supply, true);

			// Erhaltenen Brief lesen und mit einem Klick in den Editor holen; der alte Entwurf wird gesichert
			ctx.runOnClient(mc -> de.schreibstube.Drafts.saveCurrent(RichText.parseLegacy("Mein Entwurf", false)));
			world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:written_book[minecraft:written_book_content="
					+ "{title:\"§7Brief von §6Kamerad\",author:\"Kamerad\",pages:[{text:\"Liebe Grüße\",color:\"dark_red\"},\"Seite zwei\"]}]");
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> mc.setScreen(new net.minecraft.client.gui.screens.inventory.BookViewScreen(
					net.minecraft.client.gui.screens.inventory.BookViewScreen.BookAccess.fromItem(mc.player.getMainHandItem()))));
			ctx.waitTicks(5);
			ctx.takeScreenshot("schreibstube-brief-erhalten");
			ctx.runOnClient(mc -> {
				var button = mc.screen.children().stream()
						.filter(w -> w instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().contains("Im Editor öffnen"))
						.map(w -> (net.minecraft.client.gui.components.Button) w).findFirst()
						.orElseThrow(() -> new AssertionError("Knopf „Im Editor öffnen“ fehlt"));
				if (mc.screen.children().stream().anyMatch(w -> w instanceof net.minecraft.client.gui.components.Button b
						&& b.getMessage().getString().contains("Verschicken"))) throw new AssertionError("Verschicken-Knopf bei erhaltenem Brief");
				button.onPress(new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0));
			});
			ctx.waitTicks(5);
			ctx.takeScreenshot("schreibstube-brief-im-editor");
			ctx.runOnClient(mc -> {
				if (!(mc.screen instanceof LetterScreen s)) throw new AssertionError("Editor nicht offen: " + mc.screen);
				RichText t = s.editor().text();
				if (!t.plain().equals("Liebe Grüße" + RichText.PAGE_BREAK + "Seite zwei")) throw new AssertionError("Brieftext: " + t.plain());
				if (RichText.color(t.styleAt(0)) != RichText.colorOf(4)) throw new AssertionError("Farbe verloren: " + t.toLegacy('&'));
				boolean backup = de.schreibstube.Drafts.list().stream().anyMatch(e -> e.name().startsWith("Entwurf vor Brief") && e.preview().equals("Mein Entwurf"));
				if (!backup) throw new AssertionError("Alter Entwurf nicht gesichert: " + de.schreibstube.Drafts.list());
				s.editor().setText(new RichText(), false);
				mc.setScreen(null);
			});
			world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
			ctx.waitTicks(3);

			handwriting(ctx, world);
			archive(ctx, world);

			// Vorschau: Formatierung darf beim Zeilenumbruch nicht verrutschen
			ctx.runOnClient(mc -> {
				String page = "§9§l§oSchreiben klicken und den Brief danach mit Rechtsklick öffnen. Achte §rdabei auf drei Dinge:";
				var lines = mc.font.split(RichText.parseLegacy(page, false).toComponent(true), 114);
				StringBuilder bold = new StringBuilder();
				for (var l : lines) l.accept((i, st, cp) -> {
					if (st.isBold()) bold.appendCodePoint(cp);
					return true;
				});
				if (bold.toString().contains("dabei")) throw new AssertionError("Vorschau verrutscht: " + bold);
			});
			ctx.runOnClient(mc -> mc.setScreen(new LetterScreen(null)));
			ctx.waitTicks(5);
			ctx.runOnClient(mc -> {
				LetterScreen s = (LetterScreen) mc.screen;
				s.editor().setText(RichText.parseLegacy(LETTER, false), false);
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("schreibstube-editor");

			// Tippen, markieren und formatieren wie ein Spieler
			ctx.runOnClient(mc -> ((LetterScreen) mc.screen).editor().setText(new RichText(), false));
			ctx.getInput().typeChars("Hallo Welt");
			ctx.runOnClient(mc -> {
				var ed = ((LetterScreen) mc.screen).editor();
				if (!ed.text().plain().equals("Hallo Welt")) throw new AssertionError("Getippt: " + ed.text().plain());
			});
			// Das Test-Framework schickt keine Strg/Umschalt-Modifikatoren, deshalb direkt
			ctx.runOnClient(mc -> {
				var ed = ((LetterScreen) mc.screen).editor();
				ed.select(10, 6);
				ed.toggleFlag(RichText.BOLD);
				ed.copy(false);
				ed.select(10, 10);
				ed.paste();
			});
			ctx.waitTicks(2);
			ctx.runOnClient(mc -> {
				var ed = ((LetterScreen) mc.screen).editor();
				RichText t = ed.text();
				if (!t.plain().equals("Hallo WeltWelt")) throw new AssertionError("Einfügen: " + t.plain());
				if ((t.styleAt(6) & RichText.BOLD) == 0 || (t.styleAt(5) & RichText.BOLD) != 0 || (t.styleAt(12) & RichText.BOLD) == 0)
					throw new AssertionError("Fett falsch: " + t.toLegacy('&'));
				if (!mc.keyboardHandler.getClipboard().equals("&lWelt")) throw new AssertionError("Zwischenablage: " + mc.keyboardHandler.getClipboard());
			});
			ctx.runOnClient(mc -> {
				var ed = ((LetterScreen) mc.screen).editor();
				ed.undo();
				if (!ed.text().plain().equals("Hallo Welt")) throw new AssertionError("Rückgängig: " + ed.text().plain());
				ed.select(0, 5);
				ed.setColor(RichText.colorOf(4));
				ed.select(0, 10);
			});
			ctx.waitTicks(2);
			ctx.takeScreenshot("schreibstube-markiert");

			// Langer Brief über mehrere Seiten, letzte Seite in der Vorschau
			ctx.runOnClient(mc -> {
				LetterScreen s = (LetterScreen) mc.screen;
				StringBuilder sb = new StringBuilder();
				for (int i = 1; i <= 6; i++) sb.append("§").append("0123456789abcdef".charAt(i)).append("Absatz ").append(i)
						.append(":§r Dies ist ein etwas längerer Absatz, damit der Brief über mehrere Seiten geht und man die Vorschau sieht.\n");
				s.editor().setText(RichText.parseLegacy(sb.toString(), false), false);
				Courier.Plan p = s.plan();
				SchreibstubeClient.LOGGER.info("[Test] Langer Brief: {} Seiten, {} Befehle", p.pages().size(), p.commands().size());
				for (String c : p.commands()) if (c.length() > Courier.MAX_PAYLOAD) throw new AssertionError("Befehl zu lang: " + c.length());
			});
			ctx.waitTicks(10);
			ctx.takeScreenshot("schreibstube-lang");

			ctx.runOnClient(mc -> mc.setScreen(new RecipientScreen(null, null)));
			ctx.waitTicks(5);
			ctx.takeScreenshot("schreibstube-empfaenger");
			ctx.runOnClient(mc -> mc.setScreen(new SettingsScreen(null)));
			ctx.waitTicks(5);
			ctx.takeScreenshot("schreibstube-einstellungen");
			ctx.runOnClient(mc -> mc.setScreen(new LetterScreen(null).openingDrafts()));
			ctx.waitTicks(5);
			ctx.takeScreenshot("schreibstube-entwuerfe");
			ctx.runOnClient(mc -> mc.setScreen(null));
			ctx.waitTicks(2);
		}
	}

	/** Spielt nach, was der Server beim ersten /letter tut. Mit {@code writing} läuft dabei die Schreibstube. */
	private static void mouseWheelie(ClientGameTestContext ctx, TestSingleplayerContext world, String supply, boolean writing) {
		boolean present = net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("mousewheelie");
		SchreibstubeClient.LOGGER.info("[Test] Mouse Wheelie geladen: {}, Schreibstube aktiv: {}", present, writing);
		if (!present) return;
		world.getServer().runCommand("clear @a");
		world.getServer().runCommand("item replace entity @a hotbar.4 with " + supply);
		world.getServer().runCommand("item replace entity @a inventory.5 with " + supply.replace("]", "]") + " 55");
		ctx.waitTicks(5);
		if (writing) ctx.runOnClient(mc -> {
			if (LetterSender.start(List.of("Hallo", "Welt")) != null) throw new AssertionError("Start abgelehnt");
			if (refillEnabled()) throw new AssertionError("Mouse Wheelie füllt beim Schreiben weiter nach");
		});
		ctx.waitTicks(3);
		String letter = "minecraft:written_book[minecraft:written_book_content={title:\"§7Brief von §6Player0\",author:\"Player0\",pages:[\"Hallo\"]}]";
		world.getServer().runCommand("item replace entity @a hotbar.4 with minecraft:air");
		ctx.waitTicks(1);
		world.getServer().runCommand("item replace entity @a hotbar.4 with " + letter);
		ctx.waitTicks(40);
		if (writing) ctx.waitFor(mc -> !LetterSender.busy(), 200);
		ctx.runOnClient(mc -> {
			var carried = mc.player.inventoryMenu.getCarried();
			var hand = mc.player.getMainHandItem();
			SchreibstubeClient.LOGGER.info("[Test] Mouse Wheelie ({}): Hand={} x{}, Mauszeiger={} x{}", writing ? "mit Schreibstube" : "ohne",
					hand.getItem(), hand.getCount(), carried.getItem(), carried.getCount());
			if (writing && !HeldLetter.isStarted(hand)) throw new AssertionError("Brief nicht in der Hand: " + hand + ", Zeiger " + carried);
			if (writing && !carried.isEmpty()) throw new AssertionError("Etwas hängt am Mauszeiger: " + carried);
			if (!refillEnabled()) throw new AssertionError("Nachfüllen von Mouse Wheelie nicht wieder an");
		});
		world.getServer().runCommand("clear @a");
		ctx.waitTicks(3);
	}

	private static final String LONG = "Werter Freund,\\n\\nmit großer Freude habe ich Euren letzten Brief empfangen. Die Ernte war in diesem Jahr reichlich, und die Händler bringen „neue Stoffe“ – auch §4Gewürze§r – auf den Markt.\\n\\nGebt mir bis Freitag Bescheid!";

	/** Brief per Rechtsklick öffnen wie ein Spieler: Siegel, Handschrift, Blättern, gotisch. */
	private static void handwriting(ClientGameTestContext ctx, TestSingleplayerContext world) {
		// Wappen aus dem Namen in der TAB-Liste
		var tab = net.minecraft.network.chat.Component.empty().append(net.minecraft.network.chat.Component.object(new net.minecraft.network.chat.contents.objects.AtlasSprite(
				net.minecraft.resources.Identifier.parse("minecraft:items"), net.minecraft.resources.Identifier.parse("ottonien:item/gui/wappen_probe")))).append("Kamerad");
		if (!"ottonien:textures/item/gui/wappen_probe.png".equals(String.valueOf(Letters.banner(tab)))) throw new AssertionError("Wappen: " + Letters.banner(tab));
		try {
			java.nio.file.Files.createDirectories(Config.dir());
			java.nio.file.Files.writeString(Config.dir().resolve("gelesen.json"), "{\"opened\":[],\"banners\":{\"kamerad\":\"schreibstube-test:textures/item/gui/wappen_probe.png\",\"seehoven\":\"schreibstube-test:textures/item/gui/wappen_probe.png\"}}");
		} catch (java.io.IOException e) {
			throw new AssertionError(e);
		}

		openLetter(ctx, world, "Kamerad", "\"" + LONG + "\",\"Nachtrag: Bringt bitte das Banner Eures Hauses mit.\\n\\n§oHochachtungsvoll§r\\n§lKamerad\"");
		ctx.runOnClient(mc -> {
			if (!parchment(mc).sealed()) throw new AssertionError("Ungelesener Brief ist nicht versiegelt");
			if (!parchment(mc).seal().hasBanner()) throw new AssertionError("Wappen fehlt im Siegel");
		});
		ctx.takeScreenshot("schreibstube-siegel");
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(4);
		ctx.takeScreenshot("schreibstube-siegel-bricht");
		ctx.waitTicks(30);
		ctx.takeScreenshot("schreibstube-pergament");
		ctx.runOnClient(mc -> {
			ParchmentScreen s = parchment(mc);
			if (s.sealed()) throw new AssertionError("Siegel nicht gebrochen");
			if (!s.sheet().fits() || !s.sheet().hasCap()) throw new AssertionError("Blatt: passt=" + s.sheet().fits() + " Initiale=" + s.sheet().hasCap());
		});
		ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT);
		ctx.waitTicks(3);
		ctx.takeScreenshot("schreibstube-pergament-seite2");

		// Zweites Mal: kein Siegel mehr
		ctx.setScreen(() -> null);
		use(ctx);
		ctx.runOnClient(mc -> {
			if (parchment(mc).sealed()) throw new AssertionError("Gelesener Brief ist wieder versiegelt");
		});
		// Ansicht einstellen und zurück zum Brief
		ctx.runOnClient(mc -> mc.setScreen(new ViewScreen(mc.screen)));
		ctx.waitTicks(3);
		ctx.takeScreenshot("schreibstube-briefansicht");
		ctx.runOnClient(mc -> {
			mc.screen.onClose();
			parchment(mc);
		});

		// Echtes Wappen und Siegel ohne Wappen (Anfangsbuchstabe); sehr langes Wort darf nicht hängen
		openLetter(ctx, world, "Seehoven", "\"kurz\"");
		ctx.takeScreenshot("schreibstube-siegel-echt");
		openLetter(ctx, world, "Yuyu_Unbekannt", "\"" + "Donaudampfschifffahrt".repeat(11) + "\"");
		ctx.runOnClient(mc -> {
			if (!parchment(mc).sealed() || parchment(mc).seal().hasBanner()) throw new AssertionError("Siegel mit Buchstaben erwartet");
		});
		ctx.takeScreenshot("schreibstube-siegel-buchstabe");
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30);
		ctx.takeScreenshot("schreibstube-langes-wort");

		// Full HD wie am echten Bildschirm
		ctx.getInput().resizeWindow(1920, 1080);
		openLetter(ctx, world, "Seehoven", "\"kurz und neu\"");
		ctx.takeScreenshot("hd-siegel");
		// Bruch Bild für Bild, Klick links oben aufs Wachs
		java.util.concurrent.atomic.AtomicLong time = new java.util.concurrent.atomic.AtomicLong(1000);
		ctx.runOnClient(mc -> {
			ParchmentScreen.clock = time::get;
			ParchmentScreen s = parchment(mc);
			s.mouseClicked(new net.minecraft.client.input.MouseButtonEvent(s.width / 2.0 - 25, s.height / 2.0 - 10, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
		});
		for (int ms : new int[]{70, 200, 260, 340, 480, 560, 640, 720, 760, 850, 1100}) {
			time.set(1000 + ms);
			ctx.waitTicks(2);
			ctx.takeScreenshot("bruch-" + (1000 + ms));
		}
		ctx.runOnClient(mc -> {
			if (parchment(mc).sealed() || parchment(mc).seal() != null) throw new AssertionError("Siegel nach dem Öffnen nicht weggeräumt");
			ParchmentScreen.clock = net.minecraft.util.Util::getMillis;
		});
		openLetter(ctx, world, "Yuyukey", "\"" + LONG + LONG + "\"");
		ctx.takeScreenshot("hd-siegel-buchstabe");
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30);
		ctx.takeScreenshot("hd-pergament");
		// Jede Größe muss passen; Regler und Strg + Mausrad ändern sie
		for (int size : new int[]{40, 100, 50}) {
			ctx.runOnClient(mc -> {
				Config.get().letterSize = size;
				mc.screen.resize(mc.getWindow().getGuiScaledWidth(), mc.getWindow().getGuiScaledHeight());
			});
			ctx.waitTicks(2);
			ctx.takeScreenshot("hd-groesse-" + size);
			ctx.runOnClient(mc -> {
				if (!parchment(mc).sheet().fits()) throw new AssertionError("Passt nicht bei " + size + " %");
			});
		}
		ctx.getInput().holdControl();
		ctx.getInput().scroll(1);
		ctx.getInput().releaseControl();
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> {
			if (Config.get().letterSize != 55) throw new AssertionError("Strg + Mausrad: " + Config.get().letterSize);
			Config.get().letterSize = 50;
		});
		// Kurzer Text wie im gemeldeten Brief: auch der bekommt den verzierten Anfang
		openLetter(ctx, world, "Yuyukey", "\"Fischers Fritz fischt frische Fische\"");
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30);
		ctx.takeScreenshot("hd-kurz");
		ctx.runOnClient(mc -> {
			if (!parchment(mc).sheet().hasCap()) throw new AssertionError("Kurzer Brief ohne verzierten Anfang");
		});
		// Gemeldeter Brief aus Zierbuchstaben: lesbar, gotisch und mit verziertem Anfang, auch im Editor
		String fancy = "𝒲ℯ𝓇𝓉ℯ𝓇 ℱ𝓇ℯ𝒾𝒽ℯ𝓇𝓇, ℬ𝓇𝒾ℯ𝒻 ℳℴ𝓇ℊℯ𝓃 ℰ𝓊𝒸𝒽 ⨋⨎⨠⨮";
		String plain = "Werter Freiherr, Brief Morgen Euch ⨋⨎⨠⨮";
		openLetter(ctx, world, "Yuyukey", "\"" + fancy + "\"");
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30);
		ctx.takeScreenshot("hd-zierbuchstaben");
		ctx.runOnClient(mc -> {
			if (!parchment(mc).sheet().hasCap()) throw new AssertionError("Zierbuchstaben ohne verzierten Anfang");
			String got = HeldLetter.importable(mc.player.getMainHandItem()).orElseThrow().plain();
			if (!got.equals(plain)) throw new AssertionError("Zierbuchstaben: " + got);
			// Gewöhnliche Sonderzeichen und Stile bleiben
			RichText t = RichText.parseLegacy("½ ™ ß „ä“ …§l𝒲e", false).readable();
			if (!t.toLegacy('§').equals("½ ™ ß „ä“ …§lWe")) throw new AssertionError("Verändert: " + t.toLegacy('§'));
			if (mc.font.width(net.minecraft.network.chat.Component.literal("⨋").withStyle(de.schreibstube.hand.Hand.style(4))) <= 0) throw new AssertionError("Ersatzschrift fehlt");
		});
		openLetter(ctx, world, "Yuyukey", "\"" + LONG + LONG + "\"");
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30);
		ctx.runOnClient(mc -> {
			if (!parchment(mc).sheet().fits()) throw new AssertionError("Lange Seite passt nicht aufs Blatt");
			mc.setScreen(new LetterScreen(null));
			((LetterScreen) mc.screen).editor().setText(RichText.parseLegacy(LETTER, false), false);
		});
		ctx.waitTicks(5);
		ctx.takeScreenshot("hd-vorschau");
		// Anfangsbuchstaben selbst verzieren: drei kurze Absätze hintereinander und einer auf Seite 2
		String[] made = new String[1];
		ctx.runOnClient(mc -> {
			var ed = ((LetterScreen) mc.screen).editor();
			ed.setText(RichText.parseLegacy("Werter Freund,\nhabt Dank für Euren Brief.\nEuer Bote kam gestern.\nGehabt Euch wohl.\fOstern sehen wir uns.", false), false);
			for (String word : new String[]{"Freund", "Bote", "Euch wohl", "sehen"}) {
				int at = ed.text().plain().indexOf(word);
				ed.select(at, at);
				if (ed.decorated()) throw new AssertionError("Schon verziert: " + word);
				if (ed.toggleDecorated() != null || !ed.decorated()) throw new AssertionError("Nicht verziert: " + word);
			}
			// Wegnehmen, rückgängig, und beim Weitertippen läuft die Verzierung nicht mit
			ed.toggleDecorated();
			if (ed.decorated()) throw new AssertionError("Verzierung bleibt");
			ed.undo();
			if (!ed.decorated()) throw new AssertionError("Rückgängig");
			ed.select(1, 1);
			if (ed.currentStyle() != 0) throw new AssertionError("Verzierung läuft mit");
			ed.select(0, 0);
			made[0] = de.schreibstube.text.Courier.plan(ed.text(), List.of()).pages().stream()
					.map(p -> "\"" + p.replace("\n", "\\n") + "\"").collect(java.util.stream.Collectors.joining(","));
			RichText whole = RichText.parseLegacy("§l§nErlass", false);
			if (whole.decorated(0)) throw new AssertionError("Fett unterstrichene Überschrift gilt als verziert");
		});
		ctx.waitTicks(5);
		ctx.takeScreenshot("hd-verzieren-editor");
		// So kommt der Brief beim Empfänger an
		openLetter(ctx, world, "Yuyukey", made[0]);
		ctx.runOnClient(mc -> {
			if (parchment(mc).sealed()) parchment(mc).mouseClicked(new net.minecraft.client.input.MouseButtonEvent(0, 0, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
		});
		ctx.waitTicks(30);
		ctx.takeScreenshot("hd-verzieren-brief");
		ctx.runOnClient(mc -> {
			if (parchment(mc).sheet().caps() != 3 || !parchment(mc).sheet().fits()) throw new AssertionError("Verziert auf Seite 1: " + parchment(mc).sheet().caps());
		});
		ctx.getInput().pressKey(GLFW.GLFW_KEY_RIGHT);
		ctx.waitTicks(5);
		ctx.takeScreenshot("hd-verzieren-seite2");
		ctx.runOnClient(mc -> {
			if (parchment(mc).sheet().caps() != 1) throw new AssertionError("Verziert auf Seite 2: " + parchment(mc).sheet().caps());
			mc.setScreen(new LetterScreen(null));
		});
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> ((LetterScreen) mc.screen).editor().setText(new RichText(), false));
		ctx.getInput().resizeWindow(3840, 2160);
		openLetter(ctx, world, "Yuyukey", "\"" + LONG + "\"");
		ctx.runOnClient(mc -> {
			if (parchment(mc).sealed()) parchment(mc).mouseClicked(new net.minecraft.client.input.MouseButtonEvent(0, 0, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false);
		});
		ctx.waitTicks(30);
		ctx.takeScreenshot("4k-pergament");
		ctx.runOnClient(mc -> mc.setScreen(null));
		ctx.getInput().resizeWindow(854, 480);

		// Anderes Buch und ausgeschaltete Handschrift: gewöhnliches Buch
		ctx.setScreen(() -> null);
		world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:written_book[minecraft:written_book_content={title:\"Chronik\",author:\"Kamerad\",pages:[\"Es war einmal\"]}]");
		use(ctx);
		ctx.runOnClient(mc -> {
			if (!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.BookViewScreen)) throw new AssertionError("Buch öffnet sich als " + mc.screen);
			Config.get().handwriting = false;
		});
		openLetter(ctx, world, "Kamerad", "\"kurz\"");
		ctx.runOnClient(mc -> {
			if (!(mc.screen instanceof net.minecraft.client.gui.screens.inventory.BookViewScreen)) throw new AssertionError("Trotz Aus: " + mc.screen);
			Config.get().handwriting = true;
			mc.setScreen(null);
		});
		world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
		ctx.waitTicks(3);
	}

	/** Briefarchiv: gelesene Briefe landen dort, lassen sich suchen, nachlesen und löschen. */
	private static void archive(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.runOnClient(mc -> {
			try {
				for (var e : Archive.reload()) Archive.delete(e);
			} catch (java.io.IOException e) {
				throw new AssertionError(e);
			}
			Archive.reload();
		});
		// Versiegelt zählt noch nicht als gelesen
		openLetter(ctx, world, "Archivar", "\"Gr\u00fc\u00dfe & \u00a74Segen\u00a7r, &6 bleibt\",\"\",\"Seite drei\"");
		ctx.runOnClient(mc -> {
			if (!parchment(mc).sealed() || !Archive.reload().isEmpty()) throw new AssertionError("Versiegelter Brief schon im Archiv");
		});
		ctx.getInput().pressMouse(GLFW.GLFW_MOUSE_BUTTON_LEFT);
		ctx.waitTicks(30);
		ctx.takeScreenshot("archiv-knopf");
		ctx.runOnClient(mc -> {
			var all = Archive.reload();
			if (all.size() != 1) throw new AssertionError("Archiv: " + all);
			var e = all.getFirst();
			if (!e.sender().equals("Archivar") || !e.recipient().equals("Player0") || e.pages().size() != 3) throw new AssertionError("Archiviert: " + e);
			String got = e.pages().getFirst().toLegacy('§');
			if (!got.equals("Grüße & §4Segen§r, &6 bleibt")) throw new AssertionError("Text im Archiv: " + got);
			// Verdrehte Wörter sind derselbe Brief, anderer Text gleicher Länge ist ein neuer
			for (String t : new String[]{"Kommt heute Abend", "Kmomt huete Abned", "Kommt heute Abend"}) Archive.add(made("Leser", t));
			if (Archive.reload().size() != 2) throw new AssertionError("Verdrehter Brief doppelt: " + Archive.reload());
			Archive.add(made("Leser", "Bleib lieber fort"));
			Archive.add(made("Leser", "Unser Mond lügt !"));
			if (Archive.reload().size() != 4) throw new AssertionError("Anderer Brief überschrieben: " + Archive.reload());
			Config.get().archive = false;
			Archive.add(made("Aus", "Nicht aufheben"));
			Config.get().archive = true;
			if (Archive.reload().size() != 4) throw new AssertionError("Trotz Aus archiviert");
			for (int i = 0; i < 15; i++) Archive.add(made("Händler " + i, "Werter Freund, mit großer Freude melde ich: Die Ladung Nummer " + i + " ist im Hafen von Merdorf angekommen."));
		});
		// Angefangener eigener Brief bleibt draußen, als Buch gezeigter kommt hinein
		world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:written_book[minecraft:written_book_content={title:\"§7Brief von §6Player0\",author:\"Player0\",pages:[\"Angefangen\"]}]");
		ctx.setScreen(() -> null);
		use(ctx);
		ctx.runOnClient(mc -> {
			if (Archive.reload().size() != 19) throw new AssertionError("Angefangener Brief archiviert");
			Config.get().handwriting = false;
		});
		openLetter(ctx, world, "Buchleser", "\"Als Buch gelesen\"");
		ctx.runOnClient(mc -> {
			Config.get().handwriting = true;
			if (Archive.reload().size() != 20) throw new AssertionError("Als Buch gezeigter Brief fehlt im Archiv");
			mc.setScreen(new ArchiveScreen(null));
		});
		ctx.waitTicks(3);
		ctx.takeScreenshot("archiv-liste");
		// „gruesse“ findet „Grüße“, Enter öffnet den Treffer, Esc führt zurück zur Suche
		ctx.getInput().typeChars("gruesse");
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> {
			if (((ArchiveScreen) mc.screen).found() != 1) throw new AssertionError("Suche: " + ((ArchiveScreen) mc.screen).found());
		});
		ctx.takeScreenshot("archiv-suche");
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ENTER);
		ctx.waitTicks(10);
		ctx.takeScreenshot("archiv-brief");
		ctx.runOnClient(mc -> {
			if (parchment(mc).sealed() || !parchment(mc).sheet().fits()) throw new AssertionError("Archivbrief versiegelt oder abgeschnitten");
		});
		ctx.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> {
			if (!(mc.screen instanceof ArchiveScreen s) || s.found() != 1) throw new AssertionError("Zurück zum Archiv: " + mc.screen);
			press(s, "Löschen");
			if (Archive.reload().size() != 20) throw new AssertionError("Ohne Rückfrage gelöscht");
			press(s, "Wirklich?");
			if (Archive.reload().size() != 19 || s.found() != 0) throw new AssertionError("Nicht gelöscht");
			mc.setScreen(null);
		});
		world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:air");
		ctx.waitTicks(3);
	}

	private static HeldLetter.Letter made(String from, String text) {
		return new HeldLetter.Letter(from, "Player0", de.schreibstube.hand.Letters.id(from, "", List.of(text)), List.of(RichText.parseLegacy(text, false)));
	}

	private static void press(net.minecraft.client.gui.screens.Screen s, String label) {
		s.children().stream().filter(w -> w instanceof net.minecraft.client.gui.components.Button b && b.getMessage().getString().equals(label))
				.map(w -> (net.minecraft.client.gui.components.Button) w).findFirst().orElseThrow(() -> new AssertionError("Knopf fehlt: " + label))
				.onPress(new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0));
	}

	private static void openLetter(ClientGameTestContext ctx, TestSingleplayerContext world, String from, String pages) {
		world.getServer().runCommand("item replace entity @a weapon.mainhand with minecraft:written_book[minecraft:lore=[\"§7Zu §6Player0\"],minecraft:written_book_content="
				+ "{title:\"§7Brief von §6" + from + "\",author:\"" + from + "\",pages:[" + pages + "]}]");
		ctx.setScreen(() -> null);
		use(ctx);
	}

	private static void use(ClientGameTestContext ctx) {
		ctx.waitTicks(5);
		ctx.getInput().pressKey(o -> o.keyUse);
		ctx.waitFor(mc -> mc.screen != null, 60);
		ctx.waitTicks(3);
	}

	private static ParchmentScreen parchment(net.minecraft.client.Minecraft mc) {
		if (mc.screen instanceof ParchmentScreen s) return s;
		throw new AssertionError("Kein Pergament: " + mc.screen);
	}

	private static boolean refillEnabled() {
		try {
			Object cfg = Class.forName("de.siphalor.mousewheelie.MouseWheelie").getField("config").get(null);
			Object refill = cfg.getClass().getField("refill").get(cfg);
			return refill.getClass().getField("enable").getBoolean(refill);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static void checkCourier() {
		// Server: Leerzeichen zusammenfassen, \n, &-Codes
		List<String> pages = new ArrayList<>();
		Courier.receive(pages, "Hallo   &lWelt\\nZweite Zeile");
		if (!pages.equals(List.of("Hallo §lWelt\nZweite Zeile "))) throw new AssertionError("Server-Nachbildung: " + pages);

		// Jeder Befehl beginnt eine neue Zeile, die Seite läuft bei 13 Zeilen über
		pages.clear();
		for (int i = 0; i < 14; i++) Courier.receive(pages, "Zeile " + i);
		if (pages.size() != 2) throw new AssertionError("Seitenwechsel: " + pages);

		// Planung: Ergebnis muss dem Text entsprechen
		RichText doc = RichText.parseLegacy(LETTER, false);
		Courier.Plan plan = Courier.plan(doc, List.of());
		String visible = String.join(" ", plan.pages()).replaceAll("§.", "").replaceAll("\\s+", " ").strip();
		String expected = doc.plain().replace(RichText.PAGE_BREAK, ' ').replaceAll("\\s+", " ").strip();
		if (!visible.equals(expected)) throw new AssertionError("Text verändert:\n" + visible + "\n" + expected);
		for (String c : plan.commands()) if (c.length() > Courier.MAX_PAYLOAD) throw new AssertionError("Befehl zu lang: " + c);
		// Seitenumbruch: Nachtrag steht oben auf einer eigenen Seite
		boolean found = false;
		for (String p : plan.pages()) if (p.replaceAll("§.", "").startsWith("Nachtrag:")) found = true;
		if (!found) throw new AssertionError("Seitenumbruch fehlt: " + plan.pages());
		// Formatierung läuft über einen geteilten Absatz weiter
		StringBuilder sb = new StringBuilder("§l");
		for (int i = 0; i < 60; i++) sb.append("Wort").append(i).append(' ');
		Courier.Plan bold = Courier.plan(RichText.parseLegacy(sb.toString(), false), List.of());
		for (String p : bold.pages()) if (!p.startsWith("§l") && !p.startsWith("§r§l")) throw new AssertionError("Fett geht verloren: " + bold.pages());
		// Seitenanfänge im Text: Seite 2 beginnt mit einem Wort, genau dort, wo der Server umbricht
		if (bold.pageStarts().size() != bold.pages().size() - 1) throw new AssertionError("Seitenanfänge: " + bold.pageStarts());
		String boldPlain = RichText.parseLegacy(sb.toString(), false).plain();
		for (var e : bold.pageStarts().entrySet()) {
			String page = bold.pages().get(e.getValue()).replaceAll("§.", "");
			if (!boldPlain.startsWith(page.substring(0, 6), e.getKey())) throw new AssertionError("Seite " + e.getValue() + " beginnt nicht bei " + e.getKey());
		}
		Integer nachtrag = null;
		for (var e : plan.pageStarts().entrySet()) if (doc.plain().startsWith("Nachtrag", e.getKey())) nachtrag = e.getValue();
		if (nachtrag == null) throw new AssertionError("Seitenumbruch vor Nachtrag nicht markiert: " + plan.pageStarts());
		SchreibstubeClient.LOGGER.info("[Test] Brief: {} Seiten, {} Befehle: {}", plan.pages().size(), plan.commands().size(), plan.commands());
	}
}
