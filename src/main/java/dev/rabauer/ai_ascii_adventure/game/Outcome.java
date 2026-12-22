package dev.rabauer.ai_ascii_adventure.game;

public enum Outcome {
    CRITICAL_SUCCESS, SUCCESS, FAILURE, CRITICAL_FAILURE,
    /** Safe actions are not rolled for. */
    NO_ROLL;

    public boolean succeeded() {
        return this == CRITICAL_SUCCESS || this == SUCCESS || this == NO_ROLL;
    }
}
