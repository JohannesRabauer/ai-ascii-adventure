package dev.rabauer.ai_ascii_adventure.game;

/**
 * Tags into the ASCII art library, plus the name the narrator gave the creature in its own words
 * ("giant scorpion"). The name is used to look for a drawing in the optional art pack and as the
 * caption under the picture.
 */
public record Scene(String background, String creature, String effect, String creatureName) {
    public Scene(String background, String creature, String effect) {
        this(background, creature, effect, null);
    }
}
