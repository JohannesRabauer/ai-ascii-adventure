package dev.rabauer.ai_ascii_adventure.game;

/**
 * Keeps the story on a three-act track so that every adventure reaches an ending.
 * Scene 0 is the opening; scene {@link #TOTAL_TURNS} - 1 is the final confrontation.
 */
public final class Director {
    public static final int TOTAL_TURNS = 12;
    private static final int ACT_TWO_STARTS = 4;
    private static final int ACT_THREE_STARTS = 9;

    private Director() {
    }

    public static int actOf(int sceneIndex) {
        if (sceneIndex < ACT_TWO_STARTS) {
            return 1;
        }
        return sceneIndex < ACT_THREE_STARTS ? 2 : 3;
    }

    /** In a climax scene every choice is an attempt to end the story. */
    public static boolean isClimax(int sceneIndex) {
        return sceneIndex >= TOTAL_TURNS - 1;
    }

    /** True when the choices currently on offer belong to the final confrontation. */
    public static boolean decidingClimax(GameState state) {
        return !state.getHistory().isEmpty() && isClimax(state.getHistory().size() - 1);
    }

    public static String actName(int act) {
        return switch (act) {
            case 1 -> "ACT I";
            case 2 -> "ACT II";
            default -> "ACT III";
        };
    }

    /** The instruction that tells the narrator what this scene has to achieve for the plot. */
    public static String beat(int sceneIndex, GameState state) {
        String nemesis = state.getNemesis() == null ? "the nemesis" : state.getNemesis();
        if (isClimax(sceneIndex)) {
            return sceneIndex == TOTAL_TURNS - 1
                    ? "FINAL CONFRONTATION. The hero stands face to face with " + nemesis
                    + ". Describe the nemesis in full menace. Every one of the 4 choices must be a different,"
                    + " decisive way to defeat the nemesis right now. No choice may be safe."
                    : "THE FINAL CONFRONTATION CONTINUES. The fight with " + nemesis + " rages on and the hero is"
                    + " tiring. Every one of the 4 choices must be a different, decisive way to end it now."
                    + " No choice may be safe.";
        }
        return switch (sceneIndex) {
            case 0 -> "OPENING. Start in the middle of a tense moment. Show where the hero is, why the quest matters"
                    + " and a first sign of the nemesis. Introduce the companion.";
            case 1 -> "Act I. The journey begins. Present a first small obstacle on the road.";
            case 2 -> "Act I. Let the hero discover something useful or learn something about the nemesis."
                    + " Move to a new location.";
            case 3 -> "Act I ends. A first real danger blocks the way. End on a cliffhanger.";
            case 4 -> "Act II begins. Raise the stakes: a new and stranger location, the nemesis becomes aware"
                    + " of the hero.";
            case 5 -> "Act II. A servant or creature of the nemesis attacks or sets a trap.";
            case 6 -> "Act II, the twist. Reveal something unexpected: a betrayal, a secret about the quest, or the"
                    + " true nature of the nemesis.";
            case 7 -> "Act II. A moment between the hero and the companion that tests their bond, in the middle"
                    + " of danger. Move to a new location.";
            case 8 -> "Act II ends. The hero suffers a setback or pays a price, and finds the way to the lair of"
                    + " the nemesis.";
            case 9 -> "Act III begins. The hero enters the domain of the nemesis. There is no way back.";
            default -> "Act III. The last obstacle before the nemesis. Offer the hero one chance to prepare"
                    + " or recover.";
        };
    }
}
