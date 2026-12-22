package dev.rabauer.ai_ascii_adventure.art;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * An optional, much larger collection of drawings that lives next to the game instead of inside it:
 * a file {@code art-pack/pack.json} built by {@code tools/build_art_pack.py}. Its pieces are found
 * by subject ("scorpion", "unicorn"), so the narrator may name any creature and still get a picture.
 * Without the file the pack is simply empty and the built-in library is used alone.
 */
@Component
public class ArtPack {
    /** Prefix of a creature tag that points into the pack instead of the built-in library. */
    public static final String PREFIX = "pack:";
    private static final Logger LOG = LoggerFactory.getLogger(ArtPack.class);

    private final Map<Integer, List<String>> pieces = new HashMap<>();
    private final Map<String, List<Integer>> bySubject = new HashMap<>();

    public ArtPack(@Value("${adventure.art-pack:art-pack/pack.json}") String file) {
        Path path = file == null || file.isBlank() ? null : Path.of(file);
        if (path == null || !Files.isRegularFile(path)) {
            LOG.info("No art pack at {}: using the built-in art library only.", file);
            return;
        }
        try {
            JsonNode root = new ObjectMapper().readTree(path.toFile());
            for (JsonNode piece : root.path("pieces")) {
                List<String> lines = new ArrayList<>();
                piece.path("lines").forEach(line -> lines.add(line.asText()));
                int id = piece.path("id").asInt();
                if (id <= 0 || !fits(lines)) {
                    continue;
                }
                pieces.put(id, List.copyOf(lines));
                piece.path("labels").forEach(label ->
                        bySubject.computeIfAbsent(label.asText(), key -> new ArrayList<>()).add(id));
            }
            LOG.info("Art pack loaded: {} drawings for {} subjects.", pieces.size(), bySubject.size());
        } catch (IOException | RuntimeException e) {
            LOG.warn("The art pack at {} could not be read and is ignored: {}", file, e.getMessage());
            pieces.clear();
            bySubject.clear();
        }
    }

    /** A pack without any drawings. */
    public static ArtPack none() {
        return new ArtPack("");
    }

    public boolean isEmpty() {
        return pieces.isEmpty();
    }

    public int size() {
        return pieces.size();
    }

    /** The drawing behind a {@code pack:<id>} tag, or nothing. */
    public List<String> lines(String tag) {
        if (tag == null || !tag.startsWith(PREFIX)) {
            return List.of();
        }
        try {
            return pieces.getOrDefault(Integer.parseInt(tag.substring(PREFIX.length())), List.of());
        } catch (NumberFormatException e) {
            return List.of();
        }
    }

    /**
     * Finds a drawing for something the narrator named freely, like "giant scorpion". The last word
     * counts most because it is usually the thing itself. The same name and seed always give the same
     * drawing, so a creature keeps its face for a whole adventure.
     */
    public Optional<String> find(String name, long seed) {
        List<String> words = words(name);
        for (int i = words.size() - 1; i >= 0; i--) {
            List<Integer> ids = bySubject.get(words.get(i));
            if (ids != null && !ids.isEmpty()) {
                int pick = Math.floorMod(seed * 31 + words.get(i).hashCode(), ids.size());
                return Optional.of(PREFIX + ids.get(pick));
            }
        }
        return Optional.empty();
    }

    /** The meaningful words of a name, lower case and in singular. */
    static List<String> words(String name) {
        List<String> words = new ArrayList<>();
        if (name == null) {
            return words;
        }
        for (String raw : name.toLowerCase(Locale.ROOT).split("[^a-z]+")) {
            if (raw.length() >= 3) {
                words.add(singular(raw));
            }
        }
        return words;
    }

    private static String singular(String word) {
        return switch (word) {
            case "mice" -> "mouse";
            case "wolves" -> "wolf";
            case "men" -> "man";
            case "dwarves" -> "dwarf";
            case "elves" -> "elf";
            case "thieves" -> "thief";
            default -> {
                if (word.length() > 4 && word.endsWith("ies")) {
                    yield word.substring(0, word.length() - 3) + "y";
                }
                if (word.length() > 4 && (word.endsWith("ches") || word.endsWith("shes") || word.endsWith("xes")
                        || word.endsWith("sses"))) {
                    yield word.substring(0, word.length() - 2);
                }
                if (word.length() > 3 && word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("us")
                        && !word.endsWith("is")) {
                    yield word.substring(0, word.length() - 1);
                }
                yield word;
            }
        };
    }

    private static boolean fits(List<String> lines) {
        if (lines.isEmpty() || lines.size() > SceneComposer.MAX_FIGURE_HEIGHT) {
            return false;
        }
        for (String line : lines) {
            if (line.length() > SceneComposer.MAX_FIGURE_WIDTH
                    || !line.chars().allMatch(c -> c >= 32 && c <= 126)) {
                return false;
            }
        }
        return true;
    }
}
