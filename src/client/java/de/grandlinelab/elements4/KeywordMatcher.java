package de.grandlinelab.elements4;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.Locale;

/**
 * Erkennt Items an einem Stichwort in Name oder Lore (Beschreibungstext).
 *
 * Über die Lore statt nur über den Namen, weil die Items auf dem Server
 * beliebig heißen: Das Autominer-Werkzeug ist z.B. eine "Epische verzauberte
 * Fichtenholzaxt", das Passiv "Autominer" steht in der Lore. So greift eine
 * Funktion automatisch für jede Variante des Items.
 */
final class KeywordMatcher {

	private KeywordMatcher() {
	}

	/** Prüft, ob Name oder Lore des Stacks das Stichwort enthält (Groß-/Kleinschreibung egal). */
	static boolean matches(ItemStack stack, String keyword) {
		if (stack.isEmpty() || keyword.isEmpty()) {
			return false;
		}
		String needle = keyword.toLowerCase(Locale.ROOT);

		if (stack.getHoverName().getString().toLowerCase(Locale.ROOT).contains(needle)) {
			return true;
		}

		ItemLore lore = stack.get(DataComponents.LORE);
		if (lore != null) {
			for (Component line : lore.lines()) {
				if (line.getString().toLowerCase(Locale.ROOT).contains(needle)) {
					return true;
				}
			}
		}
		return false;
	}
}
