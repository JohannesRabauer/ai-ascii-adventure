package dev.rabauer.ai_ascii_adventure.ai;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NarrationStreamExtractorTest {
    private static final String JSON = "{\"scene\":{\"background\":\"cave\"},\"narration\":\"You say \\\"hi\\\".\\n"
            + "The caf\\u00e9 is dark.\",\"hp_change\":-3,\"companion_line\":\"not \\\"this\\\"\"}";

    @Test
    void extractsTheNarrationWhateverTheChunkSize() {
        for (int size = 1; size <= JSON.length(); size++) {
            NarrationStreamExtractor extractor = new NarrationStreamExtractor();
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < JSON.length(); i += size) {
                text.append(extractor.feed(JSON.substring(i, Math.min(JSON.length(), i + size))));
            }
            assertEquals("You say \"hi\".\nThe caf\u00e9 is dark.", text.toString(), "chunk size " + size);
        }
    }
}
