package dev.rabauer.ai_ascii_adventure.game;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/** Saved games are plain JSON files, one per adventure. No database is needed. */
@Service
public class GameStore {
    private static final Logger LOG = LoggerFactory.getLogger(GameStore.class);

    private final Path directory;
    private final JsonMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(SerializationFeature.INDENT_OUTPUT)
            .build();

    public GameStore(@Value("${adventure.saves-dir:saves}") String directory) {
        this.directory = Path.of(directory);
    }

    public synchronized void save(GameState state) {
        try {
            Files.createDirectories(directory);
            Path target = file(state.getId());
            Path temporary = directory.resolve(state.getId() + ".tmp");
            mapper.writeValue(temporary.toFile(), state);
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save game " + state.getId(), e);
        }
    }

    public synchronized Optional<GameState> load(String id) {
        if (id == null || !id.matches("[A-Za-z0-9-]{1,64}")) {
            return Optional.empty();
        }
        Path file = file(id);
        return Files.isRegularFile(file) ? read(file) : Optional.empty();
    }

    /** All adventures, newest first. */
    public synchronized List<GameState> all() {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        List<GameState> games = new ArrayList<>();
        try (Stream<Path> files = Files.list(directory)) {
            files.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .forEach(path -> read(path).ifPresent(games::add));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        games.sort(Comparator.comparing(GameState::getCreatedAt,
                Comparator.nullsLast(Comparator.naturalOrder())).reversed());
        return games;
    }

    public synchronized void delete(String id) {
        try {
            Files.deleteIfExists(file(id));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Optional<GameState> read(Path file) {
        try {
            return Optional.of(mapper.readValue(file.toFile(), GameState.class));
        } catch (IOException e) {
            LOG.warn("Skipping unreadable save file {}: {}", file, e.getMessage());
            return Optional.empty();
        }
    }

    private Path file(String id) {
        return directory.resolve(id + ".json");
    }
}
