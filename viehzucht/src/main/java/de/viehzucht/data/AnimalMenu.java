package de.viehzucht.data;

import de.viehzucht.ViehzuchtClient;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.HashedStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.network.protocol.game.ServerboundContainerClosePacket;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/**
 * Das Menü „Tier“, das der Server bei Schleichen + Rechtsklick öffnet. Erst der Klick auf „Tierinfo einsehen“ darin
 * schickt die Werte in den Chat. Kam das Menü durch {@link AutoQuery}, erscheint es nicht: Die Mod klickt den Eintrag
 * selbst an, danach ist es wieder zu. Nach einem eigenen Klick bleibt es ganz normal sichtbar.
 */
public final class AnimalMenu {
	private static final String TITLE = "Tier", INFO = "tierinfo";
	private static final int SIZE = 9, CLICK_DELAY_TICKS = 2;
	/** So lange auf Inhalt bzw. auf das Schließen durch den Server warten. */
	private static final int GIVE_UP_TICKS = 30;

	/** Unsichtbar offenes Menü, -1 = keins. */
	private static int hiddenId = -1;
	private static int lastHiddenId = -1;
	private static int stateId, infoSlot = -1, ticks;
	private static boolean clicked;

	private AnimalMenu() {
	}

	public static boolean hiddenOpen() {
		return hiddenId >= 0;
	}

	public static void reset() {
		hiddenId = lastHiddenId = -1;
	}

	/** @return true, wenn das Menü nicht angezeigt werden soll */
	public static boolean onOpen(int id, MenuType<?> type, Component title) {
		hiddenId = -1; // der Server hat ein vorheriges Menü damit geschlossen
		if (!ViehzuchtClient.isActive() || type != MenuType.GENERIC_9x1 || !plain(title).equals(TITLE)) return false;
		if (!AutoQuery.causedMenu()) {
			Tracker.onOwnMenu();
			return false;
		}
		hiddenId = lastHiddenId = id;
		infoSlot = -1;
		ticks = 0;
		clicked = false;
		if (!AutoQuery.onMenu()) close();
		return true;
	}

	public static void onContent(int id, int state, List<ItemStack> items) {
		if (id != hiddenId) return;
		stateId = state;
		for (int i = 0; i < Math.min(SIZE, items.size()); i++) onItem(i, items.get(i));
	}

	public static void onSlot(int id, int state, int slot, ItemStack item) {
		if (id != hiddenId) return;
		stateId = state;
		if (slot >= 0 && slot < SIZE) onItem(slot, item);
	}

	private static void onItem(int slot, ItemStack item) {
		if (infoSlot >= 0 || item.isEmpty() || !plain(item.getHoverName()).toLowerCase(Locale.ROOT).contains(INFO)) return;
		infoSlot = slot;
		ticks = 0;
	}

	/** @return true, wenn nur das unsichtbare Menü zuging und ein anderes offenes Fenster (Chat …) bleiben soll */
	public static boolean onClose(int id) {
		if (id == hiddenId) hiddenId = -1;
		Minecraft mc = Minecraft.getInstance();
		return id == lastHiddenId && mc.player != null && mc.player.containerMenu.containerId != id;
	}

	public static void tick() {
		if (hiddenId < 0) return;
		ticks++;
		if (infoSlot >= 0 && !clicked && ticks >= CLICK_DELAY_TICKS) {
			ClientPacketListener c = Minecraft.getInstance().getConnection();
			if (c == null) return;
			c.send(new ServerboundContainerClickPacket(hiddenId, stateId, (short) infoSlot, (byte) 0, ClickType.PICKUP,
					new Int2ObjectOpenHashMap<>(), HashedStack.EMPTY));
			clicked = true;
			ticks = 0;
		} else if (ticks >= GIVE_UP_TICKS) {
			close();
		}
	}

	private static void close() {
		ClientPacketListener c = Minecraft.getInstance().getConnection();
		if (c != null) c.send(new ServerboundContainerClosePacket(hiddenId));
		hiddenId = -1;
	}

	private static String plain(Component c) {
		return ChatFormatting.stripFormatting(c.getString()).strip();
	}
}
