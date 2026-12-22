package dev.rabauer.ai_ascii_adventure;

import dev.rabauer.ai_ascii_adventure.ai.Narrator;
import dev.rabauer.ai_ascii_adventure.ai.ScriptedNarrator;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;

@SpringBootTest(properties = {"adventure.narrator=scripted", "adventure.saves-dir=target/test-saves",
        "vaadin.launch-browser=false"})
class AiAsciiAdventureApplicationTests {

    @Autowired
    private Narrator narrator;

    @Test
    void contextLoadsWithoutALanguageModel() {
        assertInstanceOf(ScriptedNarrator.class, narrator);
    }
}
