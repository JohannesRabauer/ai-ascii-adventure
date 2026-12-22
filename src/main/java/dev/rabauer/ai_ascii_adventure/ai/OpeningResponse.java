package dev.rabauer.ai_ascii_adventure.ai;

import dev.rabauer.ai_ascii_adventure.game.Choice;
import dev.rabauer.ai_ascii_adventure.game.Scene;

import java.util.List;

public record OpeningResponse(
        String nemesis,
        String quest,
        String title,
        String narration,
        String companionLine,
        Scene scene,
        List<Choice> choices) {
}
