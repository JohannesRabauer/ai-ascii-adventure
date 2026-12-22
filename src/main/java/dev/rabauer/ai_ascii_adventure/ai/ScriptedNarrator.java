package dev.rabauer.ai_ascii_adventure.ai;

import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.rabauer.ai_ascii_adventure.art.ArtLibrary;
import dev.rabauer.ai_ascii_adventure.game.Choice;
import dev.rabauer.ai_ascii_adventure.game.ChoiceKind;
import dev.rabauer.ai_ascii_adventure.game.Item;
import dev.rabauer.ai_ascii_adventure.game.ItemType;
import dev.rabauer.ai_ascii_adventure.game.Risk;
import dev.rabauer.ai_ascii_adventure.game.Scene;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Random;
import java.util.function.Consumer;

/**
 * A narrator without a language model, for working on the game when no graphics card is free.
 * It answers instantly with canned text and random pictures, in the same shapes the real model uses,
 * so the rules, the dice and the whole interface behave exactly as in a real game.
 * Switch it on with {@code adventure.narrator=scripted}.
 */
@Service
@ConditionalOnProperty(name = "adventure.narrator", havingValue = "scripted")
public class ScriptedNarrator implements Narrator {
    private static final List<String> SUCCESS = List.of(
            "It works. Your move lands exactly as you hoped, and for one bright moment the danger falters."
                    + " You catch your breath and take in what lies ahead.",
            "Luck and nerve carry you through. What stood in your way a heartbeat ago now lies behind you.");
    private static final List<String> FAILURE = List.of(
            "It goes wrong. Pain flares hot and sudden as the blow finds you, and you stagger back,"
                    + " tasting iron.",
            "You misjudge it badly. Something strikes you hard from the dark and the world tilts.");
    private static final List<String> SITUATIONS = List.of(
            "Ahead, the path splits. On one side a cold draught carries the smell of rain; on the other,"
                    + " a faint light pulses like a slow heartbeat. Something is waiting for you to choose.",
            "A shape detaches itself from the shadows and blocks your way. It has not seen you yet, but it"
                    + " will, and soon.",
            "The ground trembles. Far below, something old turns in its sleep, and the walls answer with a"
                    + " long, low groan.");
    private static final List<String> COMPANION = List.of(
            "Well, that could have gone worse. Not much worse, mind you.",
            "I have a bad feeling about this, and my bad feelings are never wrong.",
            "After you. I insist.",
            "Remind me why we did not stay at the inn?");

    private final ArtLibrary art;
    private final Random random = new Random();
    private long wordDelayMillis = 35;

    public ScriptedNarrator(ArtLibrary art) {
        this.art = art;
    }

    @Override
    public <T> T generate(String system, String user, JsonSchema schema, Class<T> type, Consumer<String> onNarration) {
        if (type == OpeningResponse.class) {
            String narration = tell("Night has fallen over the ruined keep when the bells begin to ring by"
                    + " themselves. You draw your sword. This is where the trail of the Hollow King ends, and"
                    + " where your quest begins.\n\n" + pick(SITUATIONS), onNarration);
            return type.cast(new OpeningResponse("The Hollow King, a crowned shadow that feeds on memories",
                    "Break the Hollow King's crown before the last memory of the realm is gone.",
                    "The Hollow Crown", narration, pick(COMPANION), scene(), choices(user)));
        }
        if (type == EpilogueResponse.class) {
            boolean won = user.contains("succeeds completely");
            String narration = tell(won
                    ? "The crown cracks from rim to rim. Light pours out of it like water from a broken jar,"
                    + " and with it every stolen memory returns to the land. You stand in the silence, alive."
                    : "Your strength leaves you gently, like a tide. The stones are cold against your cheek."
                    + " Somewhere far away the bells are still ringing, but not for you any more.", onNarration);
            return type.cast(new EpilogueResponse(narration, won
                    ? "They say a lone hero walked into the keep of the Hollow King and walked out at dawn"
                    + " with a broken crown. The realm remembers again, and it remembers that name first."
                    : "They say a hero went into the keep of the Hollow King and did not return. The bells"
                    + " still ring there, and travellers leave flowers at the gate.",
                    won ? "the Crownbreaker" : "the Unreturned"));
        }
        boolean failed = user.contains("FAILURE");
        String narration = tell(pick(failed ? FAILURE : SUCCESS) + "\n\n" + pick(SITUATIONS), onNarration);
        List<Item> loot = !failed && random.nextInt(3) == 0
                ? List.of(pick(List.of(new Item("Silver key", ItemType.KEY), new Item("Mana draught", ItemType.POTION),
                new Item("Old map", ItemType.SCROLL), new Item("Ruby", ItemType.TREASURE))))
                : List.of();
        return type.cast(new TurnResponse(narration, failed ? -15 : 0, 0, loot, List.of(), failed ? -2 : 4,
                pick(COMPANION), scene(), "The hero pressed on towards the Hollow King.", choices(user)));
    }

    /** How long the narrator pauses after each word; 0 for tests. */
    public void setWordDelayMillis(long wordDelayMillis) {
        this.wordDelayMillis = wordDelayMillis;
    }

    @Override
    public Status status() {
        return Status.READY;
    }

    @Override
    public String describe() {
        return "scripted stand-in, no language model";
    }

    private List<Choice> choices(String user) {
        String potion = user.contains("Healing potion") ? "Healing potion" : "";
        return List.of(
                new Choice("Attack with your sword", ChoiceKind.FIGHT, Risk.RISKY, 0, ""),
                new Choice("Hurl a bolt of fire", ChoiceKind.MAGIC, Risk.DEADLY, 20, ""),
                potion.isEmpty() ? new Choice("Talk your way through", ChoiceKind.TALK, Risk.RISKY, 0, "")
                        : new Choice("Drink the healing potion", ChoiceKind.ITEM, Risk.SAFE, 0, potion),
                new Choice("Look around carefully", ChoiceKind.EXPLORE, Risk.SAFE, 0, ""));
    }

    private Scene scene() {
        return new Scene(pick(art.backgroundTags()), pick(art.creatureTags()), pick(art.effectTags()));
    }

    /** Hands the text over word by word, like a model that is still writing. */
    private String tell(String text, Consumer<String> onNarration) {
        for (String word : text.split("(?<= )")) {
            onNarration.accept(word);
            try {
                Thread.sleep(wordDelayMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return text;
    }

    private <T> T pick(List<T> options) {
        return options.get(random.nextInt(options.size()));
    }
}
