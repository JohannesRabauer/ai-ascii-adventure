package dev.rabauer.ai_ascii_adventure.game;

import java.util.List;

/**
 * @param die           the natural d20 result (0 when nothing was rolled)
 * @param modifierNotes human-readable reasons for the modifier, e.g. "+2 Pip helps"
 */
public record DiceRoll(int die, int modifier, int difficulty, Outcome outcome, List<String> modifierNotes) {
}
