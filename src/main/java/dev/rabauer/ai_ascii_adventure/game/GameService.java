package dev.rabauer.ai_ascii_adventure.game;

import dev.rabauer.ai_ascii_adventure.ai.EpilogueResponse;
import dev.rabauer.ai_ascii_adventure.ai.Narrator;
import dev.rabauer.ai_ascii_adventure.ai.OpeningResponse;
import dev.rabauer.ai_ascii_adventure.ai.PromptBuilder;
import dev.rabauer.ai_ascii_adventure.ai.Schemas;
import dev.rabauer.ai_ascii_adventure.ai.TurnResponse;
import dev.rabauer.ai_ascii_adventure.art.ArtLibrary;
import dev.rabauer.ai_ascii_adventure.game.RulesEngine.HpRange;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs the game loop. One turn is: roll the dice, pay the costs, ask the narrator for one structured
 * scene, check its proposals against the rules, save.
 */
@Service
public class GameService {
    private static final Logger LOG = LoggerFactory.getLogger(GameService.class);
    private static final java.util.regex.Pattern SPILLED_FIELD = java.util.regex.Pattern.compile(
            "(?i)(\\n\\s*\\W{0,3}(hp_change|mana_change|items_gained|items_lost|loyalty_change|companion_line|scene"
                    + "|memory_note|choices)\\b"
                    + "|\\s\\W{0,3}(hp_change|mana_change|items_gained|items_lost|loyalty_change|companion_line"
                    + "|memory_note)\\W{0,3}\\s*[:=])");

    private final Narrator narrator;
    private final Schemas schemas;
    private final ArtLibrary art;
    private final GameStore store;
    private final ExecutorService executor = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "narrator");
        thread.setDaemon(true);
        return thread;
    });

    public GameService(Narrator narrator, Schemas schemas, ArtLibrary art, GameStore store) {
        this.narrator = narrator;
        this.schemas = schemas;
        this.art = art;
        this.store = store;
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }

    public GameState newGame(String heroName) {
        Random random = new Random();
        CompanionArchetype[] archetypes = CompanionArchetype.values();
        String name = heroName == null || heroName.isBlank() ? "Hans" : heroName.strip();
        GameState state = new GameState(UUID.randomUUID().toString().substring(0, 8), name, random.nextLong(),
                new Companion(archetypes[random.nextInt(archetypes.length)]));
        state.getInventory().add(new Item("Iron sword", ItemType.WEAPON));
        state.getInventory().add(new Item("Healing potion", ItemType.POTION));
        state.getInventory().add(new Item("Torch", ItemType.TOOL));
        store.save(state);
        return state;
    }

    /** Writes the opening scene of a fresh game in the background. */
    public void begin(GameState state, TurnListener listener) {
        executor.execute(() -> guarded(listener, () -> {
            listener.onNarrationStart(false);
            listener.onScene(state, playOpening(state, listener));
        }));
    }

    /** Plays the chosen action in the background. */
    public void choose(GameState state, int choiceIndex, TurnListener listener) {
        executor.execute(() -> guarded(listener, () -> playChoice(state, choiceIndex, listener)));
    }

    TurnRecord playOpening(GameState state, TurnListener listener) {
        OpeningResponse opening = narrator.generate(PromptBuilder.system(state, art), PromptBuilder.opening(state),
                schemas.opening(), OpeningResponse.class, text -> listener.onNarration(narration(text)));
        state.setQuest(clean(opening.quest(), "Defeat the darkness that threatens the land."));
        state.setNemesis(clean(opening.nemesis(), "the Shadow King"));
        state.setTitle(clean(opening.title(), state.getTitle()).replaceAll("[\"*#]", ""));
        TurnRecord record = new TurnRecord(1, null, null, story(opening.narration()),
                companionLine(state, opening.companionLine()), art.resolve(opening.scene(), state.getSeed()), 0, 0, 0,
                List.of(), List.of(), List.of(), RulesEngine.sanitizeChoices(opening.choices(), state, false));
        state.getHistory().add(record);
        store.save(state);
        return record;
    }

    /** Plays one decision. It normally produces one scene, and a second one (the epilogue) when the hero dies. */
    void playChoice(GameState state, int choiceIndex, TurnListener listener) {
        List<Choice> offered = state.currentChoices();
        if (choiceIndex < 0 || choiceIndex >= offered.size()) {
            throw new IllegalArgumentException("No such choice: " + choiceIndex);
        }
        Choice choice = offered.get(choiceIndex);
        if (choice.manaCost() > state.getMana()) {
            throw new IllegalArgumentException("Not enough mana for: " + choice.text());
        }
        boolean climaxDecision = Director.decidingClimax(state);
        int sceneIndex = state.getHistory().size();
        Random random = new Random(state.getSeed() + sceneIndex * 7919L);

        DiceRoll roll = Dice.roll(state, choice, random);
        listener.onRoll(choice, roll);

        boolean sacrifice = RulesEngine.companionSacrifice(state, roll.outcome());
        HpRange range = RulesEngine.hpRange(state, choice, roll.outcome(), climaxDecision, sacrifice);
        List<String> itemsLost = new ArrayList<>();
        RulesEngine.payCosts(state, choice, itemsLost);

        if (climaxDecision && roll.outcome().succeeded()) {
            listener.onScene(state, playEpilogue(state, GameStatus.WON, choice, roll, listener));
            return;
        }

        listener.onNarrationStart(false);
        TurnResponse response = narrator.generate(PromptBuilder.system(state, art),
                PromptBuilder.turn(state, choice, roll, range, sacrifice, sceneIndex),
                schemas.turn(), TurnResponse.class, text -> listener.onNarration(narration(text)));

        AppliedEffects applied = RulesEngine.apply(state, choice, roll.outcome(), range, sacrifice,
                response.effects(), itemsLost, random);
        state.remember(response.memoryNote());
        boolean dead = state.getHp() <= 0;
        TurnRecord record = new TurnRecord(Director.actOf(sceneIndex), choice.text(), roll,
                story(response.narration()), companionLine(state, response.companionLine()),
                art.resolve(response.scene(), state.getSeed()), applied.hpDelta(), applied.manaDelta(), applied.loyaltyDelta(),
                applied.itemsGained(), applied.itemsLost(), applied.notes(),
                dead ? List.of()
                        : RulesEngine.sanitizeChoices(response.choices(), state, Director.isClimax(sceneIndex)));
        state.getHistory().add(record);
        store.save(state);
        listener.onScene(state, record);

        if (dead) {
            listener.onScene(state, playEpilogue(state, GameStatus.DEAD, choice, null, listener));
        }
    }

    private TurnRecord playEpilogue(GameState state, GameStatus ending, Choice choice, DiceRoll roll,
                                    TurnListener listener) {
        listener.onNarrationStart(true);
        EpilogueResponse epilogue = narrator.generate(PromptBuilder.system(state, art),
                PromptBuilder.epilogue(state, ending, choice), schemas.epilogue(), EpilogueResponse.class,
                text -> listener.onNarration(narration(text)));
        Scene last = state.lastRecord().map(TurnRecord::scene).orElse(art.resolve(null));
        Scene scene = new Scene(last.background(),
                ending == GameStatus.WON ? ArtLibrary.TROPHY : ArtLibrary.TOMBSTONE,
                ending == GameStatus.WON ? "sparkles" : "rain");
        TurnRecord record = new TurnRecord(3, ending == GameStatus.WON ? choice.text() : null, roll,
                story(epilogue.narration()), "", scene, 0, 0, 0, List.of(), List.of(), List.of(), List.of());
        state.getHistory().add(record);
        state.finish(ending, clean(epilogue.legend(), ""),
                clean(epilogue.epithet(), ending == GameStatus.WON ? "the Victorious" : "the Fallen"));
        store.save(state);
        return record;
    }

    private static String companionLine(GameState state, String line) {
        Companion companion = state.getCompanion();
        if (companion == null || line == null || companion.getFate() == CompanionFate.LEFT) {
            return "";
        }
        return line.strip().replaceAll("^[\"']+|[\"']+$", "");
    }

    /**
     * Small models sometimes keep writing inside the narration and spill the other fields into it as
     * text. Everything from the first such field name on is cut away.
     */
    /** The finished narration: without spilled fields and without a sentence that was cut off. */
    static String story(String text) {
        String story = narration(text);
        if (story.isEmpty() || ".!?\"'\u2019\u201d*".indexOf(story.charAt(story.length() - 1)) >= 0) {
            return story;
        }
        int end = Math.max(story.lastIndexOf(". "), Math.max(story.lastIndexOf("! "), story.lastIndexOf("? ")));
        int paragraph = story.lastIndexOf(".\n");
        end = Math.max(end, paragraph);
        return end > story.length() / 2 ? story.substring(0, end + 1) : story;
    }

    static String narration(String text) {
        String story = clean(text, "");
        java.util.regex.Matcher spill = SPILLED_FIELD.matcher(story);
        return spill.find() ? story.substring(0, spill.start()).strip() : story;
    }

    private static String clean(String text, String fallback) {
        return text == null || text.isBlank() ? fallback : text.strip();
    }

    private void guarded(TurnListener listener, Runnable work) {
        try {
            work.run();
        } catch (Exception e) {
            LOG.error("Turn failed", e);
            listener.onError(e);
        }
    }
}
