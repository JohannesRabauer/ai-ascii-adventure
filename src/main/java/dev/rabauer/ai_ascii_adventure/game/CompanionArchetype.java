package dev.rabauer.ai_ascii_adventure.game;

/** The sidekicks a hero can be paired with. The art tag points to art/companions/&lt;tag&gt;.txt. */
public enum CompanionArchetype {
    FOX("fox", "Pip", "a talking fox spirit",
            "sarcastic and quick-witted, teases the hero, secretly caring"),
    DWARF("dwarf", "Brunhild", "a grumpy dwarf smith",
            "blunt, complains a lot, judges everything by its craftsmanship"),
    RAVEN("raven", "Quill", "a scholarly raven",
            "pedantic, quotes old books, corrects the hero's grammar"),
    SQUIRE("squire", "Tobin", "an overeager young squire",
            "naive, endlessly enthusiastic, calls the hero 'boss'"),
    GOBLIN("goblin", "Snik", "a reformed goblin thief",
            "cowardly and greedy, always suggests running away or stealing"),
    OWL("owl", "Cog", "a clockwork owl",
            "literal-minded, speaks in precise measurements and probabilities");

    private final String artTag;
    private final String defaultName;
    private final String role;
    private final String voice;

    CompanionArchetype(String artTag, String defaultName, String role, String voice) {
        this.artTag = artTag;
        this.defaultName = defaultName;
        this.role = role;
        this.voice = voice;
    }

    public String artTag() {
        return artTag;
    }

    public String defaultName() {
        return defaultName;
    }

    public String role() {
        return role;
    }

    public String voice() {
        return voice;
    }
}
