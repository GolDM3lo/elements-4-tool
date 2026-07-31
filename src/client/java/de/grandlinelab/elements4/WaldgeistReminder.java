package de.grandlinelab.elements4;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.Locale;

/**
 * Funktion 2: Waldgeist-Cooldown.
 *
 * Der Bernstein-Beutel beschwört an der richtigen Stelle den Waldgeist. Danach
 * läuft auf dem Server ein Cooldown von 60 Sekunden, den man im Spiel nirgends
 * sieht – genau den zeigt diese Funktion an: Ring/Restzeit im HUD, und wenn er
 * durch ist, Meldung und Ton wie beim Autominer.
 *
 * Erkannt wird der Rechtsklick mit dem Beutel (Stichwort in Name oder Lore,
 * Standard "Bernstein"). Der Client kann nicht wissen, ob die Beschwörung
 * wirklich geklappt hat – man kann ja auch an der falschen Stelle klicken.
 * Deshalb:
 *
 * <ul>
 *   <li>Ein <b>geduckter</b> Rechtsklick (Shift) mit dem Beutel bricht einen
 *       laufenden Timer wieder ab – für den Fall, dass der Klick daneben ging.</li>
 *   <li>Schreibt der Server beim Beschwören etwas in den Chat, lässt sich per
 *       {@code waldgeist.trigger=CHAT} bzw. {@code BEIDES} darauf umstellen;
 *       dann zählt nur ein tatsächlicher Spawn (Stichwort:
 *       {@code waldgeist.chatKeyword}).</li>
 * </ul>
 *
 * Wie der Rest der Mod greift auch das nicht ins Spiel ein: es wird nur
 * beobachtet, nie geklickt oder gesendet.
 */
final class WaldgeistReminder {

	/** Es gibt immer nur einen Waldgeist-Cooldown, deshalb ein fester Schlüssel. */
	static final String KEY = "waldgeist";

	/** Zuletzt benutzter Beutel – als Symbol, wenn der Timer per Chat startet. */
	private static ItemStack lastPouch = ItemStack.EMPTY;

	private WaldgeistReminder() {
	}

	static void register() {
		// Rechtsklick in die Luft …
		UseItemCallback.EVENT.register((player, world, hand) -> {
			onUse(player, world, hand);
			return InteractionResult.PASS;
		});

		// … und Rechtsklick auf einen Block. Minecraft nimmt je nach Ziel den einen
		// oder den anderen Weg, deshalb beide. Doppelt ausgelöst schadet nicht:
		// läuft der Timer schon, wird er nicht neu gestartet.
		UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			onUse(player, world, hand);
			return InteractionResult.PASS;
		});

		// Server-Meldungen (Systemnachrichten) als optionale, genauere Quelle.
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> onServerMessage(message));
	}

	private static void onUse(Player player, Level world, InteractionHand hand) {
		Elements4Config config = Elements4Config.INSTANCE;
		Elements4Config.FeatureConfig feature = config.waldgeist;

		if (!feature.enabled || !world.isClientSide()) {
			return;
		}
		if (config.waldgeistTrigger == Elements4Config.Trigger.CHAT) {
			return; // Timer startet dann ausschliesslich ueber die Server-Meldung
		}

		ItemStack stack = player.getItemInHand(hand);
		if (!KeywordMatcher.matches(stack, feature.keyword)) {
			return;
		}
		lastPouch = stack.copy();

		if (Cooldowns.isRunning(KEY)) {
			// Geduckt = "war nichts": Fehlklick an der falschen Stelle wieder aufheben.
			if (player.isShiftKeyDown()) {
				Cooldowns.cancel(KEY);
			}
			return;
		}

		Cooldowns.start(KEY, feature, lastPouch, stack.getHoverName().getString());
	}

	private static void onServerMessage(Component message) {
		Elements4Config config = Elements4Config.INSTANCE;
		Elements4Config.FeatureConfig feature = config.waldgeist;

		if (!feature.enabled || config.waldgeistTrigger == Elements4Config.Trigger.KLICK) {
			return;
		}
		String keyword = config.waldgeistChatKeyword.trim();
		if (keyword.isEmpty()) {
			return;
		}
		if (!message.getString().toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT))) {
			return;
		}

		// Die Meldung kommt vom Server, ist also die verlaessliche Quelle: sie
		// startet den Timer auch dann neu, wenn der Klick ihn schon gestartet hat.
		Cooldowns.start(KEY, feature, icon(feature), feature.title);
	}

	/** Symbol für die Ring-Mitte: der Beutel in der Hand, sonst der zuletzt benutzte. */
	private static ItemStack icon(Elements4Config.FeatureConfig feature) {
		Minecraft client = Minecraft.getInstance();
		if (client.player != null) {
			for (InteractionHand hand : InteractionHand.values()) {
				ItemStack held = client.player.getItemInHand(hand);
				if (KeywordMatcher.matches(held, feature.keyword)) {
					lastPouch = held.copy();
					return lastPouch;
				}
			}
		}
		return lastPouch;
	}
}
