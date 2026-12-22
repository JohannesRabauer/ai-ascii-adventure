package dev.rabauer.ai_ascii_adventure.game;

/** How dangerous an action is. The difficulty class is what a d20 roll plus modifiers has to reach. */
public enum Risk {
    SAFE(0), RISKY(9), DEADLY(14);

    private final int difficulty;

    Risk(int difficulty) {
        this.difficulty = difficulty;
    }

    public int difficulty() {
        return difficulty;
    }
}
