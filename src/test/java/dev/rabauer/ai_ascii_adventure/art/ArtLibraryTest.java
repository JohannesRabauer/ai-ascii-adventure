package dev.rabauer.ai_ascii_adventure.art;

import dev.rabauer.ai_ascii_adventure.game.ItemType;
import dev.rabauer.ai_ascii_adventure.game.Scene;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArtLibraryTest {
    private final ArtLibrary art = new ArtLibrary();
    private final SceneComposer composer = new SceneComposer(art);

    @Test
    void everyPieceFitsItsFrame() {
        assertTrue(art.backgroundTags().size() >= 16);
        for (String tag : art.backgroundTags()) {
            List<String> lines = art.background(tag);
            assertEquals(SceneComposer.HEIGHT, lines.size(), tag);
            lines.forEach(line -> assertTrue(line.length() <= SceneComposer.WIDTH, tag));
        }
        for (String tag : art.creatureTags()) {
            List<String> lines = art.creature(tag);
            assertTrue(lines.size() <= 11, tag);
            lines.forEach(line -> assertTrue(line.length() <= 30, tag));
        }
        for (ItemType type : ItemType.values()) {
            assertFalse(art.itemIcon(type).isEmpty(), type.name());
        }
    }

    @Test
    void everySceneComposesToAFullGrid() {
        for (String background : art.backgroundTags()) {
            for (String creature : art.creatureTags()) {
                String html = composer.compose(new Scene(background, creature, "rain"), "Hans", 7);
                String plain = html.replaceAll("<[^>]+>", "").replace("&lt;", "<").replace("&gt;", ">")
                        .replace("&amp;", "&");
                String[] rows = plain.split("\n", -1);
                assertEquals(SceneComposer.HEIGHT, rows.length, background + "/" + creature);
                for (String row : rows) {
                    assertEquals(SceneComposer.WIDTH, row.length(), background + "/" + creature);
                }
            }
        }
    }

    @Test
    void unknownTagsFallBackToSomethingDrawable() {
        Scene scene = art.resolve(new Scene("Moon Base", "Robot", "confetti"));
        assertTrue(art.backgroundTags().contains(scene.background()));
        assertEquals(ArtLibrary.NONE, scene.creature());
        assertEquals(ArtLibrary.NONE, scene.effect());
    }

    @Test
    void theTombstoneCarriesTheHeroName() {
        String html = composer.compose(new Scene("crypt", ArtLibrary.TOMBSTONE, "none"), "Hans", 1);
        assertTrue(html.contains("Hans"));
        assertTrue(html.contains("R.I.P"));
    }
}
