package de.grandlinelab.elements4;

import net.fabricmc.fabric.api.event.player.AttackBlockCallback;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Funktion 1: Autominer-Cooldown.
 *
 * Sobald du mit einem Werkzeug abbaust, dessen Lore das Stichwort enthält
 * (Standard: "Autominer"), startet ein Timer über
 * {@link Elements4Config.FeatureConfig#cooldownSeconds}. Läuft er ab, meldet
 * {@link Elements4ToolClient}, dass das Werkzeug wieder bereit ist.
 *
 * Cooldowns werden PRO Werkzeug (per Anzeigename) getrennt verfolgt, damit Axt
 * und Spitzhacke unabhängige Timer haben.
 */
final class AutominerReminder {

	/** Präfix der Cooldown-Schlüssel; dahinter steht der Name des Werkzeugs. */
	private static final String KEY_PREFIX = "autominer:";

	private AutominerReminder() {
	}

	static void register() {
		// Linksklick/Abbauen eines Blocks – so wird der Autominer ausgelöst.
		// AttackBlockCallback feuert client-seitig, wenn der Spieler beginnt,
		// einen Block abzubauen (auch auf einem Remote-Server).
		AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
			onMine(player, world, hand);
			return InteractionResult.PASS;
		});
	}

	private static void onMine(Player player, Level world, InteractionHand hand) {
		Elements4Config.FeatureConfig config = Elements4Config.INSTANCE.autominer;
		if (!config.enabled || !world.isClientSide()) {
			return; // nur die Client-Seite auswerten (nicht doppelt)
		}

		ItemStack stack = player.getItemInHand(hand);
		if (!KeywordMatcher.matches(stack, config.keyword)) {
			return;
		}

		String name = stack.getHoverName().getString();
		// Läuft für dieses Werkzeug schon ein Timer? Dann nicht neu starten
		// (verhindert, dass ein Fehlklick während des Cooldowns die Meldung verschiebt).
		if (Cooldowns.isRunning(KEY_PREFIX + name)) {
			return;
		}
		Cooldowns.start(KEY_PREFIX + name, config, stack.copy(), name);
	}
}
