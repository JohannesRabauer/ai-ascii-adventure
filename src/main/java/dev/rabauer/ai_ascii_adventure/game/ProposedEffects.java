package dev.rabauer.ai_ascii_adventure.game;

import java.util.List;

/** What the narrator would like to happen. Nothing here is applied before {@link RulesEngine} has checked it. */
public record ProposedEffects(int hpChange, int manaChange, List<Item> itemsGained, List<String> itemsLost,
                              int loyaltyChange) {
}
