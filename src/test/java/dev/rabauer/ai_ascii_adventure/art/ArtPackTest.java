package dev.rabauer.ai_ascii_adventure.art;

import dev.rabauer.ai_ascii_adventure.game.Scene;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtPackTest {
    private static final String PACK = """
            {"pieces":[
              {"id":1,"labels":["scorpion"],"lines":[" /_]  [_\\\\ ","  \\\\`-..-'/","    ||"]},
              {"id":2,"labels":["dragon"],"lines":["<dragon from the pack>"]},
              {"id":3,"labels":["cat"],"lines":["this line is far too wide to stand on the stage of a scene"]}
            ]}
            """;

    private static ArtLibrary libraryWithPack(Path folder) throws IOException {
        Path file = folder.resolve("pack.json");
        Files.writeString(file, PACK);
        return new ArtLibrary(new ArtPack(file.toString()));
    }

    @Test
    void aCreatureTheLibraryDoesNotKnowIsTakenFromThePack(@TempDir Path folder) throws IOException {
        ArtLibrary art = libraryWithPack(folder);
        Scene scene = art.resolve(new Scene("crypt", "giant_spider", "none", "Giant Scorpions"), 42);
        assertEquals("pack:1", scene.creature());
        assertEquals("Giant Scorpions", scene.creatureName());
        assertEquals(3, art.creature(scene.creature()).size());
        // the composed picture still is a full grid
        String html = new SceneComposer(art).compose(scene, "Hans", 42);
        assertEquals(SceneComposer.HEIGHT, html.split("\n", -1).length);
        // and a saved scene resolves to itself
        assertEquals(scene, art.resolve(scene, 42));
    }

    @Test
    void theBuiltInPictureWinsWhenItShowsTheSameThing(@TempDir Path folder) throws IOException {
        ArtLibrary art = libraryWithPack(folder);
        assertEquals("dragon", art.resolve(new Scene("cave", "dragon", "none", "red dragon"), 1).creature());
        assertEquals("dragon", art.resolve(new Scene("cave", "none", "none", "Dragon"), 1).creature() );
    }

    @Test
    void unknownNamesAndOversizedDrawingsFallBackToTheLibrary(@TempDir Path folder) throws IOException {
        ArtLibrary art = libraryWithPack(folder);
        Scene unknown = art.resolve(new Scene("cave", "troll", "none", "flumph"), 1);
        assertEquals("troll", unknown.creature());
        assertNull(unknown.creatureName());
        assertEquals("none", art.resolve(new Scene("cave", "none", "none", "cat"), 1).creature());
        assertEquals("none", art.resolve(new Scene("cave", "none", "none", "none"), 1).creature());
        assertEquals("none", art.resolve(new Scene("cave", "pack:999", "none"), 1).creature());
    }

    @Test
    void withoutAPackFileTheGameUsesItsOwnLibrary() {
        ArtPack pack = new ArtPack("does/not/exist.json");
        assertTrue(pack.isEmpty());
        assertFalse(pack.find("scorpion", 1).isPresent());
        assertEquals("wolf", new ArtLibrary(pack).resolve(new Scene("forest", "wolf", "none", "scorpion"), 1).creature());
    }
}
