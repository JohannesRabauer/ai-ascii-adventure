package dev.rabauer.ai_ascii_adventure.ai;

import dev.langchain4j.model.chat.request.json.JsonSchema;

import java.util.function.Consumer;

/** Whoever tells the story: the local language model, or a scripted stand-in for development. */
public interface Narrator {

    /**
     * Asks for one document in the given schema. Blocks until it is complete.
     *
     * @param onNarration receives the narration text piece by piece while it is written
     */
    <T> T generate(String system, String user, JsonSchema schema, Class<T> type, Consumer<String> onNarration);

    /** Whether the narrator can be used right now. Never throws. */
    Status status();

    /** One line for the player: which narrator this is. */
    String describe();

    enum Status {
        READY, MODEL_MISSING, UNREACHABLE
    }

    class NarratorException extends RuntimeException {
        public NarratorException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
