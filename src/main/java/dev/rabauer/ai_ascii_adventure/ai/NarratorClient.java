package dev.rabauer.ai_ascii_adventure.ai;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.json.JsonMapper;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.StreamingChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import dev.langchain4j.model.chat.request.ResponseFormatType;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.ollama.OllamaStreamingChatModel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/**
 * Talks to the local model through LangChain4j and Ollama. Every call is one request that returns
 * one JSON document in a given schema; the narration inside it is streamed to the caller as it arrives.
 */
@Service
@ConditionalOnProperty(name = "adventure.narrator", havingValue = "ollama", matchIfMissing = true)
public class NarratorClient implements Narrator {
    private static final Logger LOG = LoggerFactory.getLogger(NarratorClient.class);
    private static final Duration TIMEOUT = Duration.ofMinutes(6);
    /** How long to wait for the first word. Longer means the model server is reloading or has crashed. */
    private static final Duration FIRST_WORD_TIMEOUT = Duration.ofSeconds(120);
    /** How long the narrator may fall silent in the middle of an answer. */
    private static final Duration SILENCE_TIMEOUT = Duration.ofSeconds(45);
    private static final int ATTEMPTS = 3;

    private final String baseUrl;
    private final String modelName;
    private final int numCtx;
    private final StreamingChatModel model;
    private final JsonMapper mapper = JsonMapper.builder()
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS)
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)
            .build();

    public NarratorClient(@Value("${ollama.base-url:http://localhost:11435}") String baseUrl,
                          @Value("${ollama.model-name:gemma3:4b}") String modelName,
                          @Value("${ollama.num-ctx:4096}") int numCtx,
                          @Value("${ollama.temperature:0.9}") double temperature,
                          @Value("${ollama.think:}") String think) {
        this.baseUrl = baseUrl;
        this.modelName = modelName;
        this.numCtx = numCtx;
        OllamaStreamingChatModel.OllamaStreamingChatModelBuilder builder = OllamaStreamingChatModel.builder()
                .baseUrl(baseUrl)
                .modelName(modelName)
                .numCtx(numCtx)
                .temperature(temperature)
                .numPredict(1000)
                .timeout(TIMEOUT);
        if (think != null && !think.isBlank()) {
            builder.think(Boolean.parseBoolean(think.strip()));
        }
        this.model = builder.build();
    }

    /**
     * Loads the model into memory as soon as the application is up, so the first turn of the first
     * game does not have to wait for it.
     */
    @EventListener(ApplicationReadyEvent.class)
    public void warmUp() {
        String body = "{\"model\":\"" + modelName + "\",\"keep_alive\":\"30m\",\"options\":{\"num_ctx\":" + numCtx + "}}";
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/generate"))
                .timeout(Duration.ofMinutes(15)).POST(HttpRequest.BodyPublishers.ofString(body)).build();
        HttpClient.newHttpClient().sendAsync(request, HttpResponse.BodyHandlers.discarding())
                .whenComplete((response, error) -> LOG.info(error == null
                        ? "Narrator model " + modelName + " is loaded."
                        : "Narrator is not reachable yet at " + baseUrl + ": " + error.getMessage()));
    }

    @Override
    public String describe() {
        return modelName + " at " + baseUrl;
    }

    @Override
    public <T> T generate(String system, String user, JsonSchema schema, Class<T> type, Consumer<String> onNarration) {
        NarratorException last = null;
        java.util.concurrent.atomic.AtomicBoolean shown = new java.util.concurrent.atomic.AtomicBoolean();
        for (int attempt = 1; attempt <= ATTEMPTS; attempt++) {
            // A retry must not repeat text the player has already seen, so only an attempt that starts
            // before anything was shown may stream.
            Consumer<String> sink = shown.get() ? text -> { } : text -> {
                shown.set(true);
                onNarration.accept(text);
            };
            try {
                String json = complete(system, user, schema, sink);
                return mapper.readValue(json, type);
            } catch (JsonProcessingException e) {
                LOG.warn("Narrator returned unreadable JSON (attempt {}): {}", attempt, e.getOriginalMessage());
                last = new NarratorException("The narrator's answer could not be read.", e);
            } catch (NarratorException e) {
                // Typically the model server crashed or is reloading the model; the next attempt waits for it.
                LOG.warn("Narrator did not answer (attempt {}): {}", attempt, e.getMessage());
                last = e;
            }
        }
        throw last;
    }

    private String complete(String system, String user, JsonSchema schema, Consumer<String> onNarration) {
        ChatRequest request = ChatRequest.builder()
                .messages(SystemMessage.from(system), UserMessage.from(user))
                .responseFormat(ResponseFormat.builder().type(ResponseFormatType.JSON).jsonSchema(schema).build())
                .build();
        CompletableFuture<String> result = new CompletableFuture<>();
        NarrationStreamExtractor extractor = new NarrationStreamExtractor();
        StringBuilder raw = new StringBuilder();
        java.util.concurrent.atomic.AtomicLong lastWord = new java.util.concurrent.atomic.AtomicLong();
        long started = System.nanoTime();
        model.chat(request, new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partial) {
                lastWord.set(System.nanoTime());
                raw.append(partial);
                String text = extractor.feed(partial);
                if (!text.isEmpty()) {
                    onNarration.accept(text);
                }
            }

            @Override
            public void onCompleteResponse(ChatResponse response) {
                String text = response.aiMessage() == null ? null : response.aiMessage().text();
                result.complete(text == null || text.isBlank() ? raw.toString() : text);
            }

            @Override
            public void onError(Throwable error) {
                result.completeExceptionally(error);
            }
        });
        try {
            while (true) {
                try {
                    return result.get(2, TimeUnit.SECONDS);
                } catch (TimeoutException waiting) {
                    long now = System.nanoTime();
                    long last = lastWord.get();
                    if (last == 0 && now - started > FIRST_WORD_TIMEOUT.toNanos()) {
                        throw new NarratorException("The narrator did not start to answer.", waiting);
                    }
                    if (last != 0 && now - last > SILENCE_TIMEOUT.toNanos()) {
                        throw new NarratorException("The narrator fell silent in the middle of the answer.", waiting);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new NarratorException("Interrupted while waiting for the narrator.", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause() == null ? e : e.getCause();
            throw new NarratorException("The narrator could not be reached: " + cause.getMessage(), cause);
        }
    }

    /** Checks whether Ollama answers and has the configured model. Never throws. */
    @Override
    public Status status() {
        try {
            HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
            HttpResponse<String> response = client.send(
                    HttpRequest.newBuilder(URI.create(baseUrl + "/api/tags")).timeout(Duration.ofSeconds(3)).build(),
                    HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return Status.UNREACHABLE;
            }
            return response.body().contains("\"" + modelName + "\"") ? Status.READY : Status.MODEL_MISSING;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Status.UNREACHABLE;
        } catch (Exception e) {
            return Status.UNREACHABLE;
        }
    }

}
