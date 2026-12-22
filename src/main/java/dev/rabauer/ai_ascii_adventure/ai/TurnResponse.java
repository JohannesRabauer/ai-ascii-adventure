package dev.rabauer.ai_ascii_adventure.ai;

import dev.rabauer.ai_ascii_adventure.game.Choice;
import dev.rabauer.ai_ascii_adventure.game.Item;
import dev.rabauer.ai_ascii_adventure.game.ProposedEffects;
import dev.rabauer.ai_ascii_adventure.game.Scene;

import java.util.List;

/** The narrator's answer for one scene, exactly as the JSON schema in {@link Schemas} describes it. */
public record TurnResponse(
        String narration,
        int hpChange,
        int manaChange,
        List<Item> itemsGained,
        List<String> itemsLost,
        int loyaltyChange,
        String companionLine,
        Scene scene,
        String memoryNote,
        List<Choice> choices) {

    public ProposedEffects effects() {
        return new ProposedEffects(hpChange, manaChange, itemsGained, itemsLost, loyaltyChange);
    }
}
