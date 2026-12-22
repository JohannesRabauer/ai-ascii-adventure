package dev.rabauer.ai_ascii_adventure.game;

import java.util.List;

/**
 * One scene of the story together with the decision that led to it and what it changed.
 *
 * @param chosenAction the action the player picked before this scene, or null for the opening and the epilogue
 * @param roll         the dice roll for that action, or null
 * @param choices      the actions offered at the end of this scene (empty for the epilogue)
 */
public record TurnRecord(
        int act,
        String chosenAction,
        DiceRoll roll,
        String narration,
        String companionLine,
        Scene scene,
        int hpDelta,
        int manaDelta,
        int loyaltyDelta,
        List<Item> itemsGained,
        List<String> itemsLost,
        List<String> notes,
        List<Choice> choices) {
}
