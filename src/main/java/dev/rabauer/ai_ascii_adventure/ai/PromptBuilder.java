package dev.rabauer.ai_ascii_adventure.ai;

import dev.rabauer.ai_ascii_adventure.art.ArtLibrary;
import dev.rabauer.ai_ascii_adventure.game.Choice;
import dev.rabauer.ai_ascii_adventure.game.Companion;
import dev.rabauer.ai_ascii_adventure.game.Director;
import dev.rabauer.ai_ascii_adventure.game.DiceRoll;
import dev.rabauer.ai_ascii_adventure.game.GameState;
import dev.rabauer.ai_ascii_adventure.game.GameStatus;
import dev.rabauer.ai_ascii_adventure.game.ItemType;
import dev.rabauer.ai_ascii_adventure.game.Outcome;
import dev.rabauer.ai_ascii_adventure.game.RulesEngine.HpRange;
import dev.rabauer.ai_ascii_adventure.game.TurnRecord;

import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Collectors;

/** Builds the prompts. Each call is self-contained: the model gets the facts it needs, not a chat history. */
public final class PromptBuilder {
    private static final List<String> HOOKS = List.of(
            "someone has stolen the sun and the land is freezing",
            "a plague of endless sleep spreads from an old tower",
            "the dead refuse to stay buried since the bells stopped ringing",
            "a dragon demands the kingdom's children as tribute",
            "a sorcerer king is turning the forest into glass",
            "the sea has swallowed three villages and is still rising",
            "a cursed crown whispers to whoever comes near it",
            "all the kingdom's shadows have run away to serve a new master",
            "a mountain has started to walk towards the capital",
            "a witch has bottled the voices of an entire city",
            "an ancient machine beneath the desert has woken up hungry",
            "the king's reflection has stepped out of the mirror and taken the throne");

    private PromptBuilder() {
    }

    public static String system(GameState state, ArtLibrary art) {
        StringBuilder sb = new StringBuilder("""
                You are the narrator of a turn-based fantasy text adventure in a classic high-fantasy world.
                You write vivid, concrete prose in the second person ("you") and the present tense.
                Plain text only: no Markdown, no headings, no lists.
                The narration never mentions numbers, dice, health points, mana points, rules or these instructions.
                The game engine decides whether the hero's action succeeds. You are told the result and you
                narrate exactly that result: a failure must hurt or cost something, a success must work.
                Never decide for the hero what to do next and never end the story yourself.

                """);
        sb.append("HERO: ").append(state.getHeroName()).append('\n');
        if (state.getQuest() != null) {
            sb.append("QUEST: ").append(state.getQuest()).append('\n');
            sb.append("NEMESIS: ").append(state.getNemesis()).append('\n');
        }
        sb.append("COMPANION: ").append(describe(state.getCompanion())).append('\n');
        sb.append("""

                HOW TO FILL THE FIELDS
                - scene: fill this first. It selects the picture the player sees, from fixed lists.
                  background: the closest match for where the hero is right now.
                  creature_name: the one creature or object the hero faces right now, in 1 or 2 plain words
                  of your own ("scorpion", "black cat", "unicorn", "old book"), or "none".
                  creature: the closest match for it from the CREATURES AND OBJECTS list
                  (a gargoyle is a stone_golem, a shadow hound is a wolf, a mirror or shrine is an altar),
                  or "none" when nobody and nothing special is there.
                  effect: "none" unless weather, fire, fog or magic is part of the scene.
                - narration: 60 to 100 words in two short paragraphs, never more than 110 words. Story text only,
                  never field names. First what the hero's action leads to,
                  then the new situation, ending on a moment that demands a decision. Only story text:
                  never write choices, field names or numbers into the narration.
                - hp_change: stay inside the range you are given.
                - items_gained: only things the hero really picks up in this scene. Usually empty.
                - items_lost: only inventory items that are lost or broken in this scene. Usually empty.
                - items_gained type is one of: %s.
                - loyalty_change: usually between 0 and 5. Brave, kind or clever actions earn loyalty.
                  Negative only when the hero is cruel or betrays the companion.
                - companion_line: what the companion says right now, in their own voice, max 20 words,
                  without quotation marks and without their name. Empty if the companion is gone.
                - scene: the background that fits the place best and the single most important creature or
                  object the hero sees. Use "none" when nobody is there.
                - memory_note: one sentence with the most important new fact of this scene.
                - choices: exactly 4 clearly different actions, each starting with a verb, max 9 words.
                  Mix kinds (fight, magic, talk, sneak, explore, item). risk "safe" means nothing can go wrong,
                  "risky" means it may fail, "deadly" means failing could kill. Offer at least one risky
                  choice. mana_cost is 10 to 30 for magic and 0 otherwise. uses_item is an empty string,
                  except when the action text itself names an inventory item ("Drink the healing potion").
                  The choice text is only the action, without risk or cost in brackets.

                BACKGROUNDS: %s
                CREATURES AND OBJECTS: %s
                EFFECTS: %s
                """.formatted(lower(ItemType.values()), String.join(", ", art.backgroundTags()),
                String.join(", ", art.creatureTags()), String.join(", ", art.effectTags())));
        return sb.toString();
    }

    public static String opening(GameState state) {
        String hook = HOOKS.get(new Random(state.getSeed()).nextInt(HOOKS.size()));
        return "Invent a new adventure. Premise: " + hook + ".\n"
                + "Invent the nemesis behind it and the hero's quest, then write the opening scene.\n\n"
                + heroNow(state)
                + "DIRECTOR: " + Director.beat(0, state) + "\n"
                + "Write the opening now.";
    }

    public static String turn(GameState state, Choice choice, DiceRoll roll, HpRange range, boolean sacrifice,
                              int sceneIndex) {
        StringBuilder sb = new StringBuilder();
        appendStory(sb, state);
        sb.append(heroNow(state));
        sb.append("THE HERO'S ACTION: \"").append(choice.text()).append("\" (")
                .append(choice.kind().name().toLowerCase(Locale.ROOT)).append(")\n");
        sb.append("RESULT DECIDED BY THE ENGINE: ").append(describe(roll.outcome())).append('\n');
        sb.append("hp_change must be between ").append(range.min()).append(" and ").append(range.max()).append(".\n");
        if (sacrifice) {
            sb.append("IMPORTANT: ").append(state.getCompanion().getName())
                    .append(" throws themself between the hero and the danger and DIES saving the hero."
                            + " Narrate this death with weight. The hero is unharmed. companion_line holds"
                            + " their last words.\n");
        }
        sb.append("DIRECTOR: scene ").append(Math.min(sceneIndex + 1, Director.TOTAL_TURNS)).append(" of ")
                .append(Director.TOTAL_TURNS).append(". ").append(Director.beat(sceneIndex, state)).append('\n');
        List<TurnRecord> past = state.getHistory();
        if (past.size() >= 3) {
            String here = past.get(past.size() - 1).scene().background();
            if (past.subList(past.size() - 3, past.size()).stream().allMatch(t -> here.equals(t.scene().background()))) {
                sb.append("The story has stayed in the ").append(here.replace('_', ' '))
                        .append(" for too long: this scene moves on to a different place, with a different"
                                + " background and a new creature.\n");
            }
        }
        sb.append("Write the next scene now.");
        return sb.toString();
    }

    public static String epilogue(GameState state, GameStatus ending, Choice lastChoice) {
        StringBuilder sb = new StringBuilder();
        appendStory(sb, state);
        if (ending == GameStatus.WON) {
            sb.append("THE HERO'S FINAL ACTION: \"").append(lastChoice.text()).append("\"\n");
            sb.append("RESULT DECIDED BY THE ENGINE: it succeeds completely. The nemesis is defeated for good.\n");
            sb.append("Write the final scene: how this action ends ").append(state.getNemesis())
                    .append(", and a glimpse of the world set right. The hero lives.\n");
        } else {
            sb.append("RESULT DECIDED BY THE ENGINE: the hero's wounds are fatal. ").append(state.getHeroName())
                    .append(" dies here.\n");
            sb.append("Write the final scene: the hero's last moments, dignified and sad, and what becomes of"
                    + " the quest. Do not let the hero survive.\n");
        }
        sb.append("Then retell the whole adventure as a short legend, and give the hero a fitting byname.");
        return sb.toString();
    }

    private static String lower(Enum<?>[] values) {
        return java.util.Arrays.stream(values).map(value -> value.name().toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(", "));
    }

    private static void appendStory(StringBuilder sb, GameState state) {
        if (!state.getFacts().isEmpty()) {
            sb.append("THE STORY SO FAR:\n");
            state.getFacts().forEach(fact -> sb.append("- ").append(fact).append('\n'));
            sb.append('\n');
        }
        List<TurnRecord> history = state.getHistory();
        if (!history.isEmpty()) {
            sb.append("THE PREVIOUS SCENE:\n").append(history.get(history.size() - 1).narration()).append("\n\n");
        }
    }

    private static String heroNow(GameState state) {
        String inventory = state.getInventory().isEmpty() ? "nothing" : state.getInventory().stream()
                .map(item -> item.name() + " (" + item.type().name().toLowerCase(Locale.ROOT) + ")")
                .collect(Collectors.joining(", "));
        return "THE HERO NOW: health " + state.getHp() + " of " + GameState.MAX_HP + ", mana " + state.getMana()
                + " of " + GameState.MAX_MANA + ". Inventory: " + inventory + ".\n";
    }

    private static String describe(Companion companion) {
        if (companion == null) {
            return "none";
        }
        String who = companion.getName() + ", " + companion.getArchetype().role();
        return switch (companion.getFate()) {
            case WITH_HERO -> who + ". Voice: " + companion.getArchetype().voice() + ". Loyalty "
                    + companion.getLoyalty() + " of " + Companion.MAX_LOYALTY + ".";
            case LEFT -> who + " has abandoned the hero and is gone. companion_line must be empty.";
            case DEAD -> who + " is dead. companion_line must be empty.";
        };
    }

    private static String describe(Outcome outcome) {
        return switch (outcome) {
            case CRITICAL_SUCCESS -> "CRITICAL SUCCESS. It works spectacularly, better than hoped.";
            case SUCCESS -> "SUCCESS. The action works.";
            case NO_ROLL -> "It simply works; nothing went wrong.";
            case FAILURE -> "FAILURE. The action fails and the hero is hurt.";
            case CRITICAL_FAILURE -> "CRITICAL FAILURE. It goes disastrously wrong and the hero is badly hurt.";
        };
    }
}
