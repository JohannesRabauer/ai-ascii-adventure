package dev.rabauer.ai_ascii_adventure.game;

import dev.rabauer.ai_ascii_adventure.ai.NarratorClient;
import dev.rabauer.ai_ascii_adventure.ai.Schemas;
import dev.rabauer.ai_ascii_adventure.art.ArtLibrary;
import dev.rabauer.ai_ascii_adventure.art.SceneComposer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plays a whole adventure against the real local model and prints it, without the web interface.
 * Not part of the normal test run. Start it with:
 * {@code mvn test -Dtest=PlaythroughIT -Dplaythrough=true -Dsurefire.failIfNoSpecifiedTests=false}
 */
@EnabledIfSystemProperty(named = "playthrough", matches = "true")
class PlaythroughIT {

    @Test
    void everyAdventureReachesAnEnding(@TempDir Path saves) {
        ArtLibrary art = new ArtLibrary(new dev.rabauer.ai_ascii_adventure.art.ArtPack("art-pack/pack.json"));
        SceneComposer composer = new SceneComposer(art);
        NarratorClient narrator = new NarratorClient(
                System.getProperty("ollama.base-url", "http://localhost:11435"),
                System.getProperty("ollama.model-name", "gemma3:4b"), 4096, 0.9, System.getProperty("ollama.think", ""));
        GameStore store = new GameStore(saves.toString());
        GameService service = new GameService(narrator, new Schemas(art), art, store);

        TurnListener printer = new TurnListener() {
            @Override
            public void onRoll(Choice choice, DiceRoll roll) {
                System.out.printf("%n>>> %s  [d20=%d %+d vs %d => %s %s]%n", choice.text(), roll.die(),
                        roll.modifier(), roll.difficulty(), roll.outcome(), roll.modifierNotes());
            }

            @Override
            public void onScene(GameState state, TurnRecord record) {
                System.out.println(composer.compose(record.scene(), state.getHeroName(), state.getSeed())
                        .replaceAll("<[^>]+>", "").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&"));
                System.out.println("[" + record.scene() + "]");
                System.out.println(record.narration());
                System.out.println(state.getCompanion().getName() + ": " + record.companionLine());
                System.out.printf("HP %d (%+d)  MP %d (%+d)  loyalty %d (%+d)  gained %s  lost %s  notes %s%n",
                        state.getHp(), record.hpDelta(), state.getMana(), record.manaDelta(),
                        state.getCompanion().getLoyalty(), record.loyaltyDelta(), record.itemsGained(),
                        record.itemsLost(), record.notes());
                System.out.println("inventory: " + state.getInventory());
                for (Choice choice : record.choices()) {
                    System.out.printf("   - %s  (%s, %s, %d%%, mana %d, item '%s')%n", choice.text(), choice.kind(),
                            choice.risk(), Dice.successChance(state, choice), choice.manaCost(), choice.usesItem());
                }
            }

            @Override
            public void onError(Exception error) {
                throw new IllegalStateException(error);
            }
        };

        GameState state = service.newGame(System.getProperty("hero", "Hans"));
        long started = System.currentTimeMillis();
        printer.onScene(state, service.playOpening(state, printer));
        System.out.println("TITLE: " + state.getTitle() + " | QUEST: " + state.getQuest() + " | NEMESIS: "
                + state.getNemesis());

        Random player = new Random(42);
        int decisions = 0;
        while (!state.finished() && decisions < 40) {
            List<Choice> choices = state.currentChoices();
            int pick;
            do {
                pick = player.nextInt(choices.size());
            } while (choices.get(pick).manaCost() > state.getMana());
            service.playChoice(state, pick, printer);
            decisions++;
        }
        System.out.printf("%nENDED: %s after %d decisions in %d s%nLEGEND: %s%nEPITHET: %s%nFACTS: %s%n",
                state.getStatus(), decisions, (System.currentTimeMillis() - started) / 1000, state.getLegend(),
                state.getEpithet(), state.getFacts());
        assertTrue(state.finished(), "the story director must bring every adventure to an end");
        assertTrue(store.load(state.getId()).isPresent(), "the finished game must be readable from disk");
    }
}
