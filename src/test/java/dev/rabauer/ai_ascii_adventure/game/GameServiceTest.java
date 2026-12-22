package dev.rabauer.ai_ascii_adventure.game;

import dev.rabauer.ai_ascii_adventure.ai.Schemas;
import dev.rabauer.ai_ascii_adventure.ai.ScriptedNarrator;
import dev.rabauer.ai_ascii_adventure.art.ArtLibrary;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Plays whole games with the scripted narrator: the rules and the director must end every one of them. */
class GameServiceTest {
    private static final TurnListener SILENT = new TurnListener() {
        @Override
        public void onScene(GameState state, TurnRecord record) {
        }

        @Override
        public void onError(Exception error) {
            throw new IllegalStateException(error);
        }
    };

    @RepeatedTest(20)
    void everyGameEndsAndCanBeLoadedAgain(@TempDir Path saves) {
        ArtLibrary art = new ArtLibrary();
        ScriptedNarrator narrator = new ScriptedNarrator(art);
        narrator.setWordDelayMillis(0);
        GameStore store = new GameStore(saves.toString());
        GameService service = new GameService(narrator, new Schemas(art), art, store);

        GameState state = service.newGame("Hans");
        service.playOpening(state, SILENT);
        assertEquals("The Hollow Crown", state.getTitle());

        int decisions = 0;
        while (!state.finished()) {
            List<Choice> choices = state.currentChoices();
            assertTrue(choices.size() >= 2, "a running game always offers choices");
            if (Director.decidingClimax(state)) {
                assertTrue(choices.stream().noneMatch(choice -> choice.risk() == Risk.SAFE));
            }
            int pick = decisions % choices.size();
            while (choices.get(pick).manaCost() > state.getMana()) {
                pick = (pick + 1) % choices.size();
            }
            service.playChoice(state, pick, SILENT);
            assertTrue(state.getHp() >= 0 && state.getHp() <= GameState.MAX_HP);
            assertTrue(state.getMana() >= 0 && state.getMana() <= GameState.MAX_MANA);
            assertTrue(state.getInventory().size() <= GameState.INVENTORY_SLOTS);
            assertTrue(++decisions < 60, "the game must not go on forever");
        }

        assertTrue(decisions >= 1);
        assertEquals(state.getStatus() == GameStatus.DEAD, state.getHp() == 0);
        assertFalse(state.getLegend().isBlank());
        GameState loaded = store.load(state.getId()).orElseThrow();
        assertEquals(state.getStatus(), loaded.getStatus());
        assertEquals(state.getHistory().size(), loaded.getHistory().size());
        assertEquals(state.getHistory().get(1), loaded.getHistory().get(1));
        assertNotNull(loaded.getFinishedAt());
        assertEquals(state.getCompanion().getFate(), loaded.getCompanion().getFate());
    }
}
