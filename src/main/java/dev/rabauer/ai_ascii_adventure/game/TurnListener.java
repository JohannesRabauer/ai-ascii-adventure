package dev.rabauer.ai_ascii_adventure.game;

/** Callbacks of one turn. They are called from a background thread. */
public interface TurnListener {
    /** The dice have been rolled for the chosen action (not called for the opening). */
    default void onRoll(Choice choice, DiceRoll roll) {
    }

    /** A new piece of text begins: the next scene or the epilogue. */
    default void onNarrationStart(boolean epilogue) {
    }

    /** A few more characters of the narration have arrived. */
    default void onNarration(String text) {
    }

    /** The scene is complete, the rules have been applied and the game is saved. */
    void onScene(GameState state, TurnRecord record);

    void onError(Exception error);
}
