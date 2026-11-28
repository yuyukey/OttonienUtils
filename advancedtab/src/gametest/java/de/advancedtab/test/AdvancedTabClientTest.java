package de.advancedtab.test;

import de.advancedtab.Config;
import de.advancedtab.Factions;
import de.advancedtab.TabSort;
import de.advancedtab.gui.SettingsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.resources.Identifier;

import java.util.List;

public class AdvancedTabClientTest implements FabricClientGameTest {
	/** Testspieler: Name und Gefolge (null = keins). */
	record P(String name, String faction) {
	}

	@Override
	public void runTest(ClientGameTestContext ctx) {
		Config.get().onlyOnOttonien = false; // Testwelt ist kein Ottonien-Server
		// Wappen im TAB-Namen erkennen (Kopf-Bild davor wird übersprungen)
		Identifier blocks = Identifier.withDefaultNamespace("blocks");
		Component tabName = Component.object(new AtlasSprite(blocks, Identifier.withDefaultNamespace("block/stone")))
				.append(Component.object(new AtlasSprite(blocks, Identifier.fromNamespaceAndPath("ottonien", "item/gui/wappen_schraegeteilt_rot_silber"))))
				.append(Component.literal(" Freiherr Hans"));
		check("schraegeteilt_rot_silber".equals(Factions.banner(tabName)), "Wappen nicht erkannt: " + Factions.banner(tabName));

		Factions.set("[{\"name\":\"Nordeck\",\"banner\":\"schrägeteilt_rot_silber\",\"rank_priority\":70},"
				+ "{\"name\":\"Greifenwald\",\"banner\":\"z\",\"rank_priority\":60},{\"name\":\"GreifenwaldSüd\",\"banner\":\"z\",\"rank_priority\":70},"
				+ "{\"name\":\"Dragun\",\"banner\":\"d\",\"rank_priority\":50},{\"name\":\"Eden\",\"banner\":\"e\",\"rank_priority\":80},"
				+ "{\"name\":\"Kreuztal\",\"banner\":\"k\",\"rank_priority\":90}]");
		check(Factions.rank("Kreuztal") == 90 && Factions.rank("Greifenwald / GreifenwaldSüd") == 70 && Factions.rank("unbekannt") == -1, "Stand aus der API");
		check("Nordeck".equals(Factions.byBanner().get("schraegeteilt_rot_silber")), "Gefolge-Zuordnung");
		check("Greifenwald / GreifenwaldSüd".equals(Factions.byBanner().get("z")), "Geteiltes Wappen");

		// Ohne Bündnisse: Gefolge nach Anzahl online, dann alphabetisch; Server-Reihenfolge im Gefolge bleibt
		Config.get().groups.clear();
		List<P> players = List.of(new P("a1", "Eden"), new P("n1", null), new P("d1", "Dragun"), new P("k1", "Kreuztal"),
				new P("d2", "Dragun"), new P("e2", "Eden"), new P("d3", "Dragun"), new P("n2", null));
		check(names(TabSort.sort(players, P::faction)).equals("d1 d2 d3 a1 e2 k1 n1 n2"), "Sortierung ohne Bündnis: " + names(TabSort.sort(players, P::faction)));

		// Bündnis aus Eden + Kreuztal (3 online) gleichauf mit Dragun (3): alphabetisch, Bündnis „Bund“ zuerst,
		// darin das größere Gefolge zuerst
		Config.get().groups.add(new Config.Group("Bund", List.of("Eden", "kreuztal")));
		check(names(TabSort.sort(players, P::faction)).equals("a1 e2 k1 d1 d2 d3 n1 n2"), "Sortierung mit Bündnis: " + names(TabSort.sort(players, P::faction)));
		var counts = TabSort.counts(players, P::faction);
		check(counts.getFirst().label().equals("Bund") && counts.getFirst().online() == 3 && counts.getFirst().alliance(), "Zählung Bündnis: " + counts);
		check(counts.getLast().label().equals("ohne Gefolge") && counts.getLast().online() == 2, "Zählung ohne Gefolge: " + counts);

		// Geteiltes Wappen gehört zum Bündnis, in dem eines der Gefolge steht
		Config.Group sued = new Config.Group("Süd", List.of("GreifenwaldSüd"));
		Config.get().groups.add(sued);
		check(Config.get().groupOf("Greifenwald / GreifenwaldSüd") == sued, "Geteiltes Wappen im Bündnis");
		Config.get().groups.remove(sued);

		// Nach Stand: Kreuztal (90) vor Eden (80) vor Dragun (50), auch wenn Dragun die meisten online hat; mit Bündnis
		// zählt dessen höchstes Gefolge, darin das höchste zuerst
		Config.get().sortMode = Config.SortMode.RANK;
		Config.Group bund = Config.get().groups.removeFirst();
		check(names(TabSort.sort(players, P::faction)).equals("k1 a1 e2 d1 d2 d3 n1 n2"), "Nach Stand: " + names(TabSort.sort(players, P::faction)));
		Config.get().groups.add(bund);
		check(names(TabSort.sort(players, P::faction)).equals("k1 a1 e2 d1 d2 d3 n1 n2"), "Nach Stand mit Bündnis: " + names(TabSort.sort(players, P::faction)));
		check(TabSort.counts(players, P::faction).getFirst().label().equals("Bund"), "Zählung nach Stand");
		Config.get().sortMode = Config.SortMode.ONLINE;

		// Bündnis mit 4 → steht vor Dragun
		Config.get().groups.getFirst().factions.add("Nordeck");
		List<P> more = new java.util.ArrayList<>(players);
		more.add(new P("o1", "Nordeck"));
		check(names(TabSort.sort(more, P::faction)).equals("a1 e2 k1 o1 d1 d2 d3 n1 n2"), "Bündnis größer: " + names(TabSort.sort(more, P::faction)));

		// Eigene Reihenfolge: Bündnisse wie in den Einstellungen, auch wenn ein kleineres oben steht
		Config.get().groups.add(new Config.Group("Nordbund", List.of("Dragun")));
		Config.get().sortMode = Config.SortMode.CUSTOM;
		Config.get().groups.add(0, Config.get().groups.removeLast());
		check(names(TabSort.sort(more, P::faction)).equals("d1 d2 d3 a1 e2 k1 o1 n1 n2"), "Eigene Reihenfolge: " + names(TabSort.sort(more, P::faction)));
		check(TabSort.counts(more, P::faction).getFirst().label().equals("Nordbund"), "Zählung eigene Reihenfolge");
		Config.get().groups.add(0, Config.get().groups.removeLast()); // wieder Bund, Nordbund

		// Einstellungen ansehen und Nordbund per Maus über Bund ziehen
		ctx.runOnClient(mc -> mc.setScreen(new SettingsScreen(null)));
		ctx.waitTicks(5);
		ctx.takeScreenshot("advancedtab-einstellungen");
		ctx.runOnClient(mc -> {
			Button from = button(mc, "Nordbund ("), to = button(mc, "Bund (");
			double x = from.getX() + 20, y = from.getY() + 10;
			mc.screen.mouseClicked(new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0)), false);
			mc.screen.mouseDragged(new MouseButtonEvent(x, y - 8, new MouseButtonInfo(0, 0)), 0, -8);
			mc.screen.mouseDragged(new MouseButtonEvent(x, to.getY() + 3, new MouseButtonInfo(0, 0)), 0, to.getY() + 3 - y);
		});
		ctx.waitTicks(2);
		ctx.takeScreenshot("advancedtab-ziehen");
		ctx.runOnClient(mc -> {
			Button to = button(mc, "Bund (");
			mc.screen.mouseReleased(new MouseButtonEvent(to.getX() + 20, to.getY() + 3, new MouseButtonInfo(0, 0)));
		});
		ctx.waitTicks(2);
		check(Config.get().groups.getFirst().name.equals("Nordbund"), "Ziehen: " + Config.get().groups.getFirst().name);
		ctx.runOnClient(mc -> mc.setScreen(null));
		Config.get().sortMode = Config.SortMode.ONLINE;

		// TAB-Liste mit erfundenen Spielern: Bündnis-Rahmen ansehen
		Config.get().groups.clear();
		Config.get().groups.add(new Config.Group("Bund", List.of("Eden", "Kreuztal")));
		Config.get().groups.add(new Config.Group("Nordbund", List.of("Dragun", "Nordeck")));
		try (var world = ctx.worldBuilder().create()) {
			world.getClientWorld().waitForChunksRender();
			ctx.runOnClient(mc -> {
				String[][] fake = {{"Ritter_A", "d"}, {"Vogt_B", "e"}, {"Freiherr_C", "k"}, {"Knecht_D", "d"}, {"Bauer_E", ""},
						{"Kanzler_F", "schraegeteilt_rot_silber"}, {"Spital_G", "z"}, {"Spital_H", "z"}, {"Spital_I", "z"}, {"Koch_J", "e"}};
				for (String[] f : fake) addFakePlayer(mc, f[0], f[1]);
			});
			ctx.getInput().holdKey(o -> o.keyPlayerList);
			ctx.waitTicks(5);
			ctx.takeScreenshot("advancedtab-liste");
			ctx.getInput().releaseKey(o -> o.keyPlayerList);
		}
		Config.get().groups.clear();
		Config.save();
	}

	/** Spieler direkt in die Liste des Clients eintragen (wie vom Server gemeldet), mit Wappen im Namen. */
	@SuppressWarnings("unchecked")
	private static void addFakePlayer(net.minecraft.client.Minecraft mc, String name, String banner) {
		try {
			var connection = mc.getConnection();
			var profile = new com.mojang.authlib.GameProfile(java.util.UUID.nameUUIDFromBytes(name.getBytes()), name);
			var info = new net.minecraft.client.multiplayer.PlayerInfo(profile, false);
			Component display = banner.isEmpty() ? Component.literal(name)
					: Component.object(new AtlasSprite(Identifier.withDefaultNamespace("blocks"), Identifier.fromNamespaceAndPath("ottonien", "item/gui/wappen_" + banner)))
					.append(Component.literal(" " + name));
			info.setTabListDisplayName(display);
			for (var field : connection.getClass().getDeclaredFields()) {
				field.setAccessible(true);
				Object value = field.get(connection);
				if (field.getName().equals("playerInfoMap")) ((java.util.Map<java.util.UUID, net.minecraft.client.multiplayer.PlayerInfo>) value).put(profile.id(), info);
				if (field.getName().equals("listedPlayers")) ((java.util.Set<net.minecraft.client.multiplayer.PlayerInfo>) value).add(info);
			}
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	/** Knopf im offenen Bildschirm, dessen Beschriftung den Text enthält. */
	private static Button button(net.minecraft.client.Minecraft mc, String text) {
		for (var child : mc.screen.children())
			if (child instanceof Button b && b.getMessage().getString().contains(text)) return b;
		throw new AssertionError("Knopf nicht gefunden: " + text);
	}

	private static String names(List<P> list) {
		StringBuilder sb = new StringBuilder();
		for (P p : list) sb.append(sb.isEmpty() ? "" : " ").append(p.name());
		return sb.toString();
	}

	private static void check(boolean ok, String what) {
		if (!ok) throw new AssertionError(what);
	}
}
