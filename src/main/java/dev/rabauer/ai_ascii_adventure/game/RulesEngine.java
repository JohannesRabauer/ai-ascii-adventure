package dev.rabauer.ai_ascii_adventure.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The rules of the game. The narrator proposes, this class decides: health can only move inside the
 * range the dice allow, items must exist to be lost, and choices are cleaned up before the player sees them.
 */
public final class RulesEngine {
    private static final int MAX_ITEMS_PER_TURN = 2;
    private static final int MAX_LOYALTY_GAIN = 10;
    private static final int MAX_LOYALTY_LOSS = 8;
    private static final int MANA_REGENERATION = 3;
    private static final int MAX_SAFE_CHOICES = 1;
    private static final int MAX_CHOICES = 4;
    private static final int MAX_ITEM_NAME = 28;
    private static final int MAX_CHOICE_TEXT = 80;

    private RulesEngine() {
    }

    /** Inclusive range in which health may change this turn. */
    public record HpRange(int min, int max) {
        int clamp(int value, Random random) {
            if (value >= min && value <= max) {
                return value;
            }
            // The narrator ignored the range: pick something inside it instead of always the same edge.
            return min + random.nextInt(max - min + 1);
        }
    }

    public static HpRange hpRange(GameState state, Choice choice, Outcome outcome, boolean climax, boolean sacrifice) {
        if (sacrifice) {
            return new HpRange(0, 0);
        }
        boolean heals = state.findItem(choice.usesItem())
                .map(item -> item.type() == ItemType.POTION || item.type() == ItemType.FOOD)
                .orElse(false);
        return switch (outcome) {
            case CRITICAL_SUCCESS -> heals ? new HpRange(20, 40) : new HpRange(0, 10);
            case SUCCESS -> heals ? new HpRange(15, 35) : new HpRange(-5, 5);
            case NO_ROLL -> heals ? new HpRange(15, 35) : new HpRange(-3, 10);
            case FAILURE -> climax || choice.risk() == Risk.DEADLY ? new HpRange(-35, -15) : new HpRange(-25, -8);
            case CRITICAL_FAILURE -> new HpRange(-45, -22);
        };
    }

    /**
     * A devoted companion throws themself into harm's way when the hero would otherwise be hit badly.
     * Decided before the narrator writes, so that the story can tell it.
     */
    public static boolean companionSacrifice(GameState state, Outcome outcome) {
        Companion companion = state.getCompanion();
        if (companion == null || !companion.devoted()) {
            return false;
        }
        return outcome == Outcome.CRITICAL_FAILURE || (outcome == Outcome.FAILURE && state.getHp() <= 30);
    }

    /** Pays the price of an action before it is narrated: mana and consumable items. */
    public static void payCosts(GameState state, Choice choice, List<String> itemsLost) {
        state.setMana(state.getMana() - choice.manaCost());
        state.findItem(choice.usesItem()).filter(item -> item.type().consumable()).ifPresent(item -> {
            state.getInventory().remove(item);
            itemsLost.add(item.name());
        });
    }

    public static AppliedEffects apply(GameState state, Choice choice, Outcome outcome, HpRange range,
                                       boolean sacrifice, ProposedEffects proposed, List<String> alreadyLost,
                                       Random random) {
        List<String> notes = new ArrayList<>();

        int hpBefore = state.getHp();
        state.setHp(hpBefore + range.clamp(proposed.hpChange(), random));
        int hpDelta = state.getHp() - hpBefore;

        int manaBefore = state.getMana();
        boolean mayRestoreMana = outcome.succeeded() && (choice.risk() == Risk.SAFE || !choice.usesItem().isBlank());
        int restored = mayRestoreMana ? Math.max(0, Math.min(25, proposed.manaChange())) : 0;
        state.setMana(manaBefore + restored + MANA_REGENERATION);
        int manaDelta = state.getMana() - manaBefore - choice.manaCost();

        List<String> lost = new ArrayList<>(alreadyLost);
        for (String name : safe(proposed.itemsLost())) {
            state.findItem(name).ifPresent(item -> {
                state.getInventory().remove(item);
                lost.add(item.name());
            });
        }

        List<Item> gained = new ArrayList<>();
        if (outcome.succeeded()) {
            for (Item item : safe(proposed.itemsGained())) {
                if (gained.size() >= MAX_ITEMS_PER_TURN || item == null) {
                    break;
                }
                String name = cleanItemName(item.name());
                if (name.isEmpty() || state.findItem(name).isPresent()) {
                    continue;
                }
                if (state.getInventory().size() >= GameState.INVENTORY_SLOTS) {
                    notes.add("Your pack is full: you leave the " + name + " behind.");
                    continue;
                }
                Item clean = new Item(name, item.type() == null ? ItemType.TRINKET : item.type());
                state.getInventory().add(clean);
                gained.add(clean);
            }
        }

        int loyaltyDelta = 0;
        Companion companion = state.getCompanion();
        if (companion != null && companion.present()) {
            if (sacrifice) {
                companion.setFate(CompanionFate.DEAD);
                notes.add(companion.getName() + " gave their life to save you.");
                state.remember(companion.getName() + " died saving the hero.");
            } else {
                int before = companion.getLoyalty();
                companion.setLoyalty(before + Math.max(-MAX_LOYALTY_LOSS,
                        Math.min(MAX_LOYALTY_GAIN, proposed.loyaltyChange())));
                loyaltyDelta = companion.getLoyalty() - before;
                if (companion.getLoyalty() <= 5) {
                    companion.setFate(CompanionFate.LEFT);
                    notes.add(companion.getName() + " has had enough and leaves you.");
                    state.remember(companion.getName() + " abandoned the hero.");
                }
            }
        }
        return new AppliedEffects(hpDelta, manaDelta, loyaltyDelta, gained, lost, notes);
    }

    /** Turns the narrator's suggested choices into ones the rules can stand behind. */
    public static List<Choice> sanitizeChoices(List<Choice> proposed, GameState state, boolean climax) {
        List<Choice> choices = new ArrayList<>();
        int safeChoices = 0;
        for (Choice raw : safe(proposed)) {
            if (raw == null || choices.size() >= MAX_CHOICES) {
                continue;
            }
            String text = cleanChoiceText(raw.text());
            if (text.isEmpty() || choices.stream().anyMatch(c -> c.text().equalsIgnoreCase(text))) {
                continue;
            }
            ChoiceKind kind = raw.kind() == null ? ChoiceKind.EXPLORE : raw.kind();
            Risk risk = raw.risk() == null ? Risk.RISKY : raw.risk();
            String usesItem = state.findItem(raw.usesItem())
                    .filter(item -> kind == ChoiceKind.ITEM || mentions(text, item.name()))
                    .map(Item::name).orElse("");
            int manaCost = kind == ChoiceKind.MAGIC ? Math.max(10, Math.min(30, raw.manaCost() == 0 ? 15 : raw.manaCost())) : 0;
            if (risk == Risk.SAFE && (climax || (safeChoices >= MAX_SAFE_CHOICES && kind != ChoiceKind.ITEM))) {
                risk = Risk.RISKY;
            }
            if (risk == Risk.SAFE) {
                safeChoices++;
            }
            choices.add(new Choice(text, kind, risk, manaCost, usesItem));
        }
        boolean nothingAffordable = choices.stream().allMatch(c -> c.manaCost() > state.getMana());
        if (choices.size() < 2 || nothingAffordable) {
            for (Choice fallback : fallbackChoices(climax)) {
                if (choices.size() >= MAX_CHOICES) {
                    choices.remove(choices.size() - 1);
                }
                choices.add(fallback);
            }
        }
        return List.copyOf(choices);
    }

    private static List<Choice> fallbackChoices(boolean climax) {
        return climax
                ? List.of(new Choice("Strike with all your might", ChoiceKind.FIGHT, Risk.RISKY, 0, ""),
                new Choice("Make a desperate, reckless attack", ChoiceKind.FIGHT, Risk.DEADLY, 0, ""))
                : List.of(new Choice("Press on carefully", ChoiceKind.EXPLORE, Risk.SAFE, 0, ""),
                new Choice("Charge ahead, weapon drawn", ChoiceKind.FIGHT, Risk.RISKY, 0, ""));
    }

    /** True when the action text names the item, e.g. "Drink the healing potion" and "Healing potion". */
    private static boolean mentions(String text, String itemName) {
        String lower = text.toLowerCase(Locale.ROOT);
        for (String word : itemName.toLowerCase(Locale.ROOT).split("\\s+")) {
            if (word.length() >= 4 && lower.contains(word)) {
                return true;
            }
        }
        return false;
    }

    private static String cleanChoiceText(String text) {
        if (text == null) {
            return "";
        }
        String clean = text.strip().replaceFirst("^[0-9]+[.):]\\s*", "").replaceAll("\\s+", " ")
                .replaceFirst("(?i)\\s*\\((safe|risky|deadly|mana|uses|kind|risk)\\b.*$", "")
                .replaceFirst("\\s*\\([^)]*\\)?\\s*$", "");
        if (clean.endsWith(".")) {
            clean = clean.substring(0, clean.length() - 1);
        }
        return clean.length() > MAX_CHOICE_TEXT ? clean.substring(0, MAX_CHOICE_TEXT - 3).strip() + "..." : clean;
    }

    private static String cleanItemName(String name) {
        if (name == null) {
            return "";
        }
        String clean = name.strip().replaceAll("\\s+", " ");
        if (clean.length() > MAX_ITEM_NAME) {
            clean = clean.substring(0, MAX_ITEM_NAME).strip();
        }
        return clean.isEmpty() ? clean : clean.substring(0, 1).toUpperCase(Locale.ROOT) + clean.substring(1);
    }

    private static <T> List<T> safe(List<T> list) {
        return list == null ? List.of() : list;
    }
}
