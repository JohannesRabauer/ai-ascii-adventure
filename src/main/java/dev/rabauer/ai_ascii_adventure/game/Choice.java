package dev.rabauer.ai_ascii_adventure.game;

/**
 * One action offered to the player.
 *
 * @param usesItem name of the inventory item this action uses, or an empty string
 */
public record Choice(String text, ChoiceKind kind, Risk risk, int manaCost, String usesItem) {
}
