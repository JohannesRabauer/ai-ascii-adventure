package dev.rabauer.ai_ascii_adventure.game;

import java.util.List;

/** What actually changed after the rules were applied. */
public record AppliedEffects(int hpDelta, int manaDelta, int loyaltyDelta, List<Item> itemsGained,
                             List<String> itemsLost, List<String> notes) {
}
