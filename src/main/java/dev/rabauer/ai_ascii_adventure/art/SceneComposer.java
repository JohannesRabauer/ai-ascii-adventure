package dev.rabauer.ai_ascii_adventure.art;

import dev.rabauer.ai_ascii_adventure.game.Scene;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Builds the picture of a scene from prepared layers: a background, one figure standing on its
 * ground line and an optional weather effect. The result is HTML for a {@code <pre>} element in
 * which every layer has its own colour class.
 */
@Component
public class SceneComposer {
    public static final int WIDTH = 64;
    public static final int HEIGHT = 16;
    /** The row the feet of a figure stand on (the last row is the ground texture). */
    private static final int GROUND_ROW = HEIGHT - 2;

    private static final byte BACKGROUND = 0;
    /** The largest figure that fits on the stage in front of a background. */
    public static final int MAX_FIGURE_HEIGHT = 11;
    public static final int MAX_FIGURE_WIDTH = 30;
    private static final byte FIGURE = 1;
    private static final byte EFFECT = 2;

    private static final Map<String, String> PALETTES = Map.ofEntries(
            Map.entry("forest", "green"), Map.entry("swamp", "green"), Map.entry("village", "warm"),
            Map.entry("tavern", "warm"), Map.entry("throne_room", "warm"), Map.entry("volcano", "fire"),
            Map.entry("cave", "stone"), Map.entry("dungeon_corridor", "stone"), Map.entry("castle_gate", "stone"),
            Map.entry("ancient_ruins", "stone"), Map.entry("mountain_pass", "stone"),
            Map.entry("rope_bridge", "stone"), Map.entry("crypt", "violet"), Map.entry("wizard_tower", "violet"),
            Map.entry("sea_shore", "cold"), Map.entry("snowy_peak", "cold"));

    private final ArtLibrary art;

    public SceneComposer(ArtLibrary art) {
        this.art = art;
    }

    /** Name of the colour palette of a background, used as a CSS class. */
    public String palette(Scene scene) {
        return PALETTES.getOrDefault(scene.background(), "stone");
    }

    /**
     * @param heroName written onto the tombstone when the scene shows one
     * @param seed     makes the weather effect look the same every time the scene is drawn
     */
    public String compose(Scene scene, String heroName, long seed) {
        char[][] cells = new char[HEIGHT][WIDTH];
        byte[][] layers = new byte[HEIGHT][WIDTH];
        for (char[] row : cells) {
            Arrays.fill(row, ' ');
        }
        draw(cells, layers, art.background(scene.background()), 0, 0, BACKGROUND, false);

        List<String> figure = switch (scene.creature() == null ? "" : scene.creature()) {
            case ArtLibrary.TOMBSTONE -> SpecialArt.tombstone(heroName);
            case ArtLibrary.TROPHY -> SpecialArt.trophy();
            default -> art.creature(scene.creature());
        };
        if (!figure.isEmpty()) {
            int width = figure.stream().mapToInt(String::length).max().orElse(0);
            draw(cells, layers, figure, GROUND_ROW - figure.size() + 1, (WIDTH - width) / 2, FIGURE, true);
        }
        scatterEffect(cells, layers, scene.effect(), new Random(seed));
        return toHtml(cells, layers);
    }

    private static void draw(char[][] cells, byte[][] layers, List<String> lines, int top, int left, byte layer,
                             boolean opaqueInside) {
        for (int i = 0; i < lines.size(); i++) {
            int row = top + i;
            if (row < 0 || row >= HEIGHT) {
                continue;
            }
            String line = lines.get(i);
            int first = 0;
            while (first < line.length() && line.charAt(first) == ' ') {
                first++;
            }
            for (int j = opaqueInside ? first : 0; j < line.length(); j++) {
                int column = left + j;
                if (column < 0 || column >= WIDTH) {
                    continue;
                }
                char c = line.charAt(j);
                if (c < 32 || c > 126) {
                    c = '?';
                }
                if (c != ' ' || opaqueInside) {
                    cells[row][column] = c;
                    layers[row][column] = layer;
                }
            }
        }
    }

    private static void scatterEffect(char[][] cells, byte[][] layers, String effect, Random random) {
        String glyphs;
        double density;
        int fromRow = 0;
        switch (effect == null ? "" : effect) {
            case "rain" -> {
                glyphs = "/'/|";
                density = 0.07;
            }
            case "snow" -> {
                glyphs = "*.*'";
                density = 0.05;
            }
            case "embers" -> {
                glyphs = "'^*.";
                density = 0.04;
                fromRow = 4;
            }
            case "sparkles" -> {
                glyphs = "*+.*";
                density = 0.05;
            }
            case "fog" -> {
                glyphs = "~-~_";
                density = 0.16;
                fromRow = 9;
            }
            default -> {
                return;
            }
        }
        for (int row = fromRow; row <= GROUND_ROW; row++) {
            for (int column = 0; column < WIDTH; column++) {
                if (cells[row][column] == ' ' && layers[row][column] == BACKGROUND && random.nextDouble() < density) {
                    cells[row][column] = glyphs.charAt(random.nextInt(glyphs.length()));
                    layers[row][column] = EFFECT;
                }
            }
        }
    }

    private static String toHtml(char[][] cells, byte[][] layers) {
        StringBuilder html = new StringBuilder(HEIGHT * (WIDTH + 40));
        for (int row = 0; row < HEIGHT; row++) {
            byte open = BACKGROUND;
            for (int column = 0; column < WIDTH; column++) {
                byte layer = layers[row][column];
                if (layer != open) {
                    if (open != BACKGROUND) {
                        html.append("</span>");
                    }
                    if (layer != BACKGROUND) {
                        html.append(layer == FIGURE ? "<span class=\"fig\">" : "<span class=\"fx\">");
                    }
                    open = layer;
                }
                char c = cells[row][column];
                switch (c) {
                    case '<' -> html.append("&lt;");
                    case '>' -> html.append("&gt;");
                    case '&' -> html.append("&amp;");
                    default -> html.append(c);
                }
            }
            if (open != BACKGROUND) {
                html.append("</span>");
            }
            if (row < HEIGHT - 1) {
                html.append('\n');
            }
        }
        return html.toString();
    }
}
