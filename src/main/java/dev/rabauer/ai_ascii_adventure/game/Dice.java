package dev.rabauer.ai_ascii_adventure.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Rolls a d20 for a chosen action and explains the modifiers. */
public final class Dice {
    private static final int SIDES = 20;

    private Dice() {
    }

    public static DiceRoll roll(GameState state, Choice choice, Random random) {
        if (choice.risk() == Risk.SAFE) {
            return new DiceRoll(0, 0, 0, Outcome.NO_ROLL, List.of());
        }
        List<String> notes = new ArrayList<>();
        int modifier = modifier(state, choice, notes);
        int die = random.nextInt(SIDES) + 1;
        return new DiceRoll(die, modifier, choice.risk().difficulty(), outcome(die, modifier, choice.risk()), notes);
    }

    /** Chance in percent that the action succeeds, shown to the player before they decide. */
    public static int successChance(GameState state, Choice choice) {
        if (choice.risk() == Risk.SAFE) {
            return 100;
        }
        int modifier = modifier(state, choice, new ArrayList<>());
        int successes = 0;
        for (int die = 1; die <= SIDES; die++) {
            if (outcome(die, modifier, choice.risk()).succeeded()) {
                successes++;
            }
        }
        return successes * 100 / SIDES;
    }

    private static Outcome outcome(int die, int modifier, Risk risk) {
        if (die == SIDES) {
            return Outcome.CRITICAL_SUCCESS;
        }
        if (die == 1) {
            return Outcome.CRITICAL_FAILURE;
        }
        return die + modifier >= risk.difficulty() ? Outcome.SUCCESS : Outcome.FAILURE;
    }

    private static int modifier(GameState state, Choice choice, List<String> notes) {
        int modifier = 0;
        Companion companion = state.getCompanion();
        if (companion != null && companion.helpful()) {
            modifier += 2;
            notes.add("+2 " + companion.getName() + " helps");
        }
        if (choice.kind() == ChoiceKind.MAGIC && choice.manaCost() > 0) {
            modifier += 3;
            notes.add("+3 magic");
        }
        if (state.findItem(choice.usesItem()).isPresent()) {
            modifier += 2;
            notes.add("+2 " + choice.usesItem());
        }
        if (state.getHp() < 25) {
            modifier -= 2;
            notes.add("-2 badly wounded");
        }
        return modifier;
    }
}
