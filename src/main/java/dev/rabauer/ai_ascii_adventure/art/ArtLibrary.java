package dev.rabauer.ai_ascii_adventure.art;

import dev.rabauer.ai_ascii_adventure.game.ItemType;
import dev.rabauer.ai_ascii_adventure.game.Scene;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * The prepared ASCII art. Every text file under {@code art/} on the classpath is one piece and its
 * file name is its tag. Dropping a new file into {@code art/backgrounds} or {@code art/creatures}
 * is all it takes to teach the narrator a new picture: the tags are handed to the model as the only
 * values it may choose from.
 */
@Component
public class ArtLibrary {
    public static final String NONE = "none";
    public static final String TROPHY = "trophy";
    public static final String TOMBSTONE = "tombstone";
    private static final List<String> EFFECTS = List.of(NONE, "rain", "snow", "embers", "sparkles", "fog", "darkness");

    private final Map<String, List<String>> backgrounds = load("backgrounds");
    private final Map<String, List<String>> creatures = load("creatures");
    private final Map<String, List<String>> companions = load("companions");
    private final Map<String, List<String>> items = load("items");
    private final ArtPack pack;
    private static final java.util.Set<String> NOBODY = java.util.Set.of("none", "nothing", "nobody", "empty",
            "unknown", "null", "n/a", "na", "no one");

    /** The built-in library alone, without an art pack. */
    public ArtLibrary() {
        this(ArtPack.none());
    }

    @org.springframework.beans.factory.annotation.Autowired
    public ArtLibrary(ArtPack pack) {
        this.pack = pack;
    }

    public ArtPack pack() {
        return pack;
    }

    public List<String> backgroundTags() {
        return backgrounds.isEmpty() ? List.of(NONE) : List.copyOf(backgrounds.keySet());
    }

    public List<String> creatureTags() {
        List<String> tags = new ArrayList<>();
        tags.add(NONE);
        tags.addAll(creatures.keySet());
        return tags;
    }

    public List<String> effectTags() {
        return EFFECTS;
    }

    public List<String> background(String tag) {
        return backgrounds.getOrDefault(normalize(tag), List.of());
    }

    public List<String> creature(String tag) {
        if (tag != null && tag.startsWith(ArtPack.PREFIX)) {
            return pack.lines(tag);
        }
        return creatures.getOrDefault(normalize(tag), List.of());
    }

    public List<String> companion(String tag) {
        return companions.getOrDefault(normalize(tag), List.of());
    }

    public List<String> itemIcon(ItemType type) {
        return items.getOrDefault(type.name().toLowerCase(Locale.ROOT), List.of("  ?  "));
    }

    /** The title banner shown on the start page. */
    public List<String> logo() {
        try (var in = getClass().getResourceAsStream("/art/logo.txt")) {
            return in == null ? List.of("AI ASCII ADVENTURE")
                    : new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "").lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Replaces missing or unknown tags by safe defaults so that a scene can always be drawn. */
    public Scene resolve(Scene scene) {
        return resolve(scene, 0);
    }

    /**
     * Like {@link #resolve(Scene)}, and also looks into the art pack: when the narrator names a
     * creature the built-in library has no picture of, a drawing of it from the pack is used.
     * The seed keeps that choice stable for one adventure.
     */
    public Scene resolve(Scene scene, long seed) {
        String background = scene == null ? "" : normalize(scene.background());
        String creature = scene == null ? "" : normalize(scene.creature());
        String effect = scene == null ? "" : normalize(scene.effect());
        String name = scene == null || scene.creatureName() == null ? ""
                : scene.creatureName().strip().replaceAll("\\s+", " ");
        return resolve(backgrounds.containsKey(background) ? background : backgroundTags().get(0), creature,
                EFFECTS.contains(effect) ? effect : NONE, name, seed);
    }

    private Scene resolve(String background, String chosen, String effect, String name, long seed) {
        String creature = chosen;
        if (creature.startsWith(ArtPack.PREFIX)) {
            return pack.lines(creature).isEmpty() ? new Scene(background, NONE, effect)
                    : new Scene(background, creature, effect, name.isEmpty() ? null : name);
        }
        creature = creatures.containsKey(creature) ? creature : NONE;
        if (name.isEmpty() || NOBODY.contains(name.toLowerCase(Locale.ROOT))) {
            return new Scene(background, creature, effect);
        }
        String own = builtInFor(name, creature);
        if (own != null) {
            return new Scene(background, own, effect);
        }
        java.util.Optional<String> drawing = pack.find(name, seed);
        return drawing.map(tag -> new Scene(background, tag, effect, name))
                .orElse(new Scene(background, creature, effect));
    }

    /** The built-in picture of what the narrator named, or null when the library has none. */
    private String builtInFor(String name, String chosenTag) {
        List<String> words = ArtPack.words(name);
        if (words.isEmpty()) {
            return chosenTag;
        }
        String joined = String.join("_", words);
        String thing = words.get(words.size() - 1);
        if (creatures.containsKey(joined)) {
            return joined;
        }
        if (!NONE.equals(chosenTag) && ArtPack.words(chosenTag.replace('_', ' ')).contains(thing)) {
            return chosenTag;
        }
        return creatures.containsKey(thing) ? thing : null;
    }

    private static String normalize(String tag) {
        return tag == null ? "" : tag.strip().toLowerCase(Locale.ROOT);
    }

    private static Map<String, List<String>> load(String folder) {
        Map<String, List<String>> pieces = new TreeMap<>();
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:art/" + folder + "/*.txt");
            for (Resource resource : resources) {
                String fileName = resource.getFilename();
                if (fileName == null) {
                    continue;
                }
                String text = new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                List<String> lines = new ArrayList<>(text.replace("\r", "").replace("\t", "    ").lines()
                        .map(String::stripTrailing).toList());
                while (!lines.isEmpty() && lines.get(lines.size() - 1).isEmpty()) {
                    lines.remove(lines.size() - 1);
                }
                pieces.put(fileName.substring(0, fileName.length() - ".txt".length()).toLowerCase(Locale.ROOT),
                        List.copyOf(lines));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load ASCII art from art/" + folder, e);
        }
        return pieces;
    }
}
