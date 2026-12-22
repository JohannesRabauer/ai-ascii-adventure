package dev.rabauer.ai_ascii_adventure.ai;

import dev.langchain4j.model.chat.request.json.JsonArraySchema;
import dev.langchain4j.model.chat.request.json.JsonEnumSchema;
import dev.langchain4j.model.chat.request.json.JsonObjectSchema;
import dev.langchain4j.model.chat.request.json.JsonSchema;
import dev.langchain4j.model.chat.request.json.JsonSchemaElement;
import dev.langchain4j.model.chat.request.json.JsonRawSchema;
import dev.langchain4j.model.chat.request.json.JsonStringSchema;
import dev.rabauer.ai_ascii_adventure.art.ArtLibrary;
import dev.rabauer.ai_ascii_adventure.game.ChoiceKind;
import dev.rabauer.ai_ascii_adventure.game.ItemType;
import dev.rabauer.ai_ascii_adventure.game.Risk;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * The JSON shapes the model must answer in. Ollama enforces them while generating, so the narrator
 * can only pick art that exists and can never return something the engine cannot read.
 * The order of the properties is the order in which the model writes them: first the picture
 * (so the narration describes the place it has just chosen), then the narration, which is streamed
 * to the player, then the effects that follow from it.
 */
@Component
public class Schemas {
    private final ArtLibrary art;

    public Schemas(ArtLibrary art) {
        this.art = art;
    }

    public JsonSchema turn() {
        return JsonSchema.builder().name("scene").rootElement(JsonObjectSchema.builder()
                .addProperty("scene", scene())
                .addProperty("narration", text("The scene, 60 to 100 words, plain text.", 850))
                .addIntegerProperty("hp_change", "Change of the hero's health, inside the allowed range.")
                .addIntegerProperty("mana_change", "Mana restored by resting or drinking, otherwise 0.")
                .addProperty("items_gained", JsonArraySchema.builder().items(item()).build())
                .addProperty("items_lost", JsonArraySchema.builder()
                        .items(JsonStringSchema.builder().build()).build())
                .addIntegerProperty("loyalty_change", "How the companion's loyalty changes, -10 to 10.")
                .addProperty("companion_line", text("One short spoken line of the companion.", 160))
                .addProperty("memory_note", text("One sentence: the most important new fact.", 200))
                .addProperty("choices", JsonArraySchema.builder().items(choice()).build())
                .required("scene", "narration", "hp_change", "mana_change", "items_gained", "items_lost",
                        "loyalty_change", "companion_line", "memory_note", "choices")
                .build()).build();
    }

    public JsonSchema opening() {
        return JsonSchema.builder().name("opening").rootElement(JsonObjectSchema.builder()
                .addProperty("nemesis", text("Name and short description of the villain, max 12 words.", 120))
                .addProperty("quest", text("What the hero must achieve, one sentence.", 200))
                .addProperty("title", text("Title of this adventure, max 5 words.", 60))
                .addProperty("scene", scene())
                .addProperty("narration", text("The opening scene, 70 to 110 words, plain text.", 850))
                .addProperty("companion_line", text("One short spoken line of the companion.", 160))
                .addProperty("choices", JsonArraySchema.builder().items(choice()).build())
                .required("nemesis", "quest", "title", "scene", "narration", "companion_line", "choices")
                .build()).build();
    }

    public JsonSchema epilogue() {
        return JsonSchema.builder().name("epilogue").rootElement(JsonObjectSchema.builder()
                .addProperty("narration", text("The final scene, 60 to 110 words, plain text.", 850))
                .addProperty("legend", text("The whole adventure retold as a legend in 2 or 3 sentences.", 420))
                .addProperty("epithet", text("A byname for the hero, 2 to 4 words, like 'the Dragonbane'.", 40))
                .required("narration", "legend", "epithet")
                .build()).build();
    }

    /**
     * A text field with a hard length limit. The limit becomes part of the grammar the model is held
     * to, so a narrator that rambles is stopped at the source instead of running out of tokens.
     */
    private static JsonSchemaElement text(String description, int maxChars) {
        return JsonRawSchema.from("{\"type\":\"string\",\"description\":\""
                + description.replace("\"", "'") + "\",\"maxLength\":" + maxChars + "}");
    }

    private JsonSchemaElement scene() {
        return JsonObjectSchema.builder()
                .addProperty("background", enumOf(art.backgroundTags(), "Where the scene takes place."))
                .addProperty("creature_name", text("What the hero faces, in 1 or 2 plain words, or none.", 30))
                .addProperty("creature", enumOf(art.creatureTags(), "The most important creature or object, or none."))
                .addProperty("effect", enumOf(art.effectTags(), "Weather or mood."))
                .required("background", "creature_name", "creature", "effect")
                .build();
    }

    private JsonSchemaElement item() {
        return JsonObjectSchema.builder()
                .addProperty("name", text("1 to 3 words.", 40))
                .addProperty("type", enumOf(names(ItemType.values()), "Kind of item."))
                .required("name", "type")
                .build();
    }

    private JsonSchemaElement choice() {
        return JsonObjectSchema.builder()
                .addProperty("text", text("The action, max 9 words, starts with a verb.", 80))
                .addProperty("kind", enumOf(names(ChoiceKind.values()), "Kind of action."))
                .addProperty("risk", enumOf(names(Risk.values()), "How dangerous the action is."))
                .addIntegerProperty("mana_cost", "10 to 30 for magic, otherwise 0.")
                .addProperty("uses_item", text("Exact name of the inventory item used, or empty.", 40))
                .required("text", "kind", "risk", "mana_cost", "uses_item")
                .build();
    }

    private static JsonEnumSchema enumOf(List<String> values, String description) {
        return JsonEnumSchema.builder().enumValues(values).description(description).build();
    }

    private static List<String> names(Enum<?>[] values) {
        return Arrays.stream(values).map(value -> value.name().toLowerCase(Locale.ROOT)).toList();
    }
}
