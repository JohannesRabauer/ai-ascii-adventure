package dev.rabauer.ai_ascii_adventure.game;

import dev.rabauer.ai_ascii_adventure.game.RulesEngine.HpRange;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RulesEngineTest {
    private static final Choice ATTACK = new Choice("Attack the goblin", ChoiceKind.FIGHT, Risk.RISKY, 0, "");

    private static GameState newState() {
        GameState state = new GameState("test", "Hans", 1L, new Companion(CompanionArchetype.FOX));
        state.getInventory().add(new Item("Iron sword", ItemType.WEAPON));
        state.getInventory().add(new Item("Healing potion", ItemType.POTION));
        return state;
    }

    private static ProposedEffects proposal(int hp, List<Item> gained, List<String> lost, int loyalty) {
        return new ProposedEffects(hp, 0, gained, lost, loyalty);
    }

    @Test
    void aFailedActionAlwaysHurtsEvenWhenTheNarratorSaysOtherwise() {
        GameState state = newState();
        HpRange range = RulesEngine.hpRange(state, ATTACK, Outcome.FAILURE, false, false);

        AppliedEffects applied = RulesEngine.apply(state, ATTACK, Outcome.FAILURE, range, false,
                proposal(+50, List.of(), List.of(), 0), List.of(), new Random(1));

        assertTrue(applied.hpDelta() <= -8 && applied.hpDelta() >= -25, "damage was " + applied.hpDelta());
        assertEquals(100 + applied.hpDelta(), state.getHp());
    }

    @Test
    void aSuccessCannotKillTheHero() {
        GameState state = newState();
        HpRange range = RulesEngine.hpRange(state, ATTACK, Outcome.SUCCESS, false, false);

        RulesEngine.apply(state, ATTACK, Outcome.SUCCESS, range, false,
                proposal(-100, List.of(), List.of(), 0), List.of(), new Random(1));

        assertTrue(state.getHp() >= 95);
    }

    @Test
    void itemsAreOnlyGainedOnSuccessAndOnlyLostWhenOwned() {
        GameState state = newState();
        List<Item> loot = List.of(new Item("silver key", ItemType.KEY));

        AppliedEffects failed = RulesEngine.apply(state, ATTACK, Outcome.FAILURE, new HpRange(-10, -8), false,
                proposal(-9, loot, List.of("Crown of kings"), 0), List.of(), new Random(1));
        assertTrue(failed.itemsGained().isEmpty());
        assertTrue(failed.itemsLost().isEmpty());

        AppliedEffects succeeded = RulesEngine.apply(state, ATTACK, Outcome.SUCCESS, new HpRange(0, 0), false,
                proposal(0, loot, List.of("iron SWORD"), 0), List.of(), new Random(1));
        assertEquals(List.of(new Item("Silver key", ItemType.KEY)), succeeded.itemsGained());
        assertEquals(List.of("Iron sword"), succeeded.itemsLost());
        assertTrue(state.findItem("Silver key").isPresent());
        assertFalse(state.findItem("Iron sword").isPresent());
    }

    @Test
    void drinkingAPotionConsumesItAndHeals() {
        GameState state = newState();
        state.setHp(40);
        Choice drink = new Choice("Drink the healing potion", ChoiceKind.ITEM, Risk.SAFE, 0, "Healing potion");
        HpRange range = RulesEngine.hpRange(state, drink, Outcome.NO_ROLL, false, false);
        List<String> lost = new ArrayList<>();
        RulesEngine.payCosts(state, drink, lost);

        AppliedEffects applied = RulesEngine.apply(state, drink, Outcome.NO_ROLL, range, false,
                proposal(0, List.of(), List.of(), 0), lost, new Random(1));

        assertTrue(applied.hpDelta() >= 15, "healed " + applied.hpDelta());
        assertEquals(List.of("Healing potion"), applied.itemsLost());
        assertFalse(state.findItem("Healing potion").isPresent());
    }

    @Test
    void aDevotedCompanionDiesInsteadOfTheHero() {
        GameState state = newState();
        state.getCompanion().setLoyalty(80);
        assertTrue(RulesEngine.companionSacrifice(state, Outcome.CRITICAL_FAILURE));
        HpRange range = RulesEngine.hpRange(state, ATTACK, Outcome.CRITICAL_FAILURE, false, true);

        AppliedEffects applied = RulesEngine.apply(state, ATTACK, Outcome.CRITICAL_FAILURE, range, true,
                proposal(-40, List.of(), List.of(), 0), List.of(), new Random(1));

        assertEquals(0, applied.hpDelta());
        assertEquals(CompanionFate.DEAD, state.getCompanion().getFate());
    }

    @Test
    void aCompanionWithoutLoyaltyLeaves() {
        GameState state = newState();
        state.getCompanion().setLoyalty(10);

        RulesEngine.apply(state, ATTACK, Outcome.SUCCESS, new HpRange(0, 0), false,
                proposal(0, List.of(), List.of(), -50), List.of(), new Random(1));

        assertEquals(CompanionFate.LEFT, state.getCompanion().getFate());
    }

    @Test
    void choicesAreCleanedBeforeThePlayerSeesThem() {
        GameState state = newState();
        List<Choice> raw = List.of(
                new Choice("1. Talk to the guard. (safe, mana_cost: 0)", ChoiceKind.TALK, Risk.SAFE, 5, ""),
                new Choice("Rest by the fire", ChoiceKind.EXPLORE, Risk.SAFE, 0, ""),
                new Choice("Cast a fireball", ChoiceKind.MAGIC, Risk.RISKY, 0, "Healing potion"),
                new Choice("Drink the healing potion", ChoiceKind.ITEM, Risk.SAFE, 0, "healing potion"),
                new Choice("One choice too many", ChoiceKind.FIGHT, Risk.DEADLY, 0, ""));

        List<Choice> choices = RulesEngine.sanitizeChoices(raw, state, false);

        assertEquals(4, choices.size());
        assertEquals(new Choice("Talk to the guard", ChoiceKind.TALK, Risk.SAFE, 0, ""), choices.get(0));
        assertEquals(Risk.RISKY, choices.get(1).risk(), "only one free safe choice per scene");
        assertEquals(new Choice("Cast a fireball", ChoiceKind.MAGIC, Risk.RISKY, 15, ""), choices.get(2));
        assertEquals("Healing potion", choices.get(3).usesItem());
    }

    @Test
    void theFinalConfrontationOffersNoSafeWayOut() {
        List<Choice> choices = RulesEngine.sanitizeChoices(
                List.of(new Choice("Wait and see", ChoiceKind.EXPLORE, Risk.SAFE, 0, "")), newState(), true);

        assertTrue(choices.size() >= 2);
        assertTrue(choices.stream().noneMatch(choice -> choice.risk() == Risk.SAFE));
    }

    @Test
    void theStoryHasThreeActsAndAClimax() {
        assertEquals(1, Director.actOf(0));
        assertEquals(2, Director.actOf(4));
        assertEquals(3, Director.actOf(9));
        assertFalse(Director.isClimax(Director.TOTAL_TURNS - 2));
        assertTrue(Director.isClimax(Director.TOTAL_TURNS - 1));
    }

    @Test
    void diceChancesMatchTheRules() {
        GameState state = newState();
        assertEquals(100, Dice.successChance(state, new Choice("Rest", ChoiceKind.EXPLORE, Risk.SAFE, 0, "")));
        assertEquals(60, Dice.successChance(state, ATTACK));
        state.getCompanion().setLoyalty(Companion.HELPFUL_LOYALTY);
        assertEquals(70, Dice.successChance(state, ATTACK));
        for (int seed = 0; seed < 200; seed++) {
            DiceRoll roll = Dice.roll(state, ATTACK, new Random(seed));
            assertTrue(roll.die() >= 1 && roll.die() <= 20);
            assertEquals(roll.die() == 20 || (roll.die() != 1 && roll.die() + roll.modifier() >= 9),
                    roll.outcome().succeeded());
        }
    }

    @org.junit.jupiter.api.Test
    void narrationIsCutWhereTheModelSpillsOtherFields() {
        org.junit.jupiter.api.Assertions.assertEquals("You understand it.",
                GameService.narration("You understand it. Memory_note: The crown whispers."));
        org.junit.jupiter.api.Assertions.assertEquals("The door opens.",
                GameService.narration("The door opens.\nhp_change: -5"));
        org.junit.jupiter.api.Assertions.assertEquals("A quiet scene unfolds.",
                GameService.narration("A quiet scene unfolds."));
    }

    @org.junit.jupiter.api.Test
    void aCutOffSentenceIsDroppedFromTheFinishedStory() {
        org.junit.jupiter.api.Assertions.assertEquals("The knight falls back. You breathe.",
                GameService.story("The knight falls back. You breathe. The drumming that was"));
        org.junit.jupiter.api.Assertions.assertEquals("All is quiet.", GameService.story("All is quiet."));
    }
}
