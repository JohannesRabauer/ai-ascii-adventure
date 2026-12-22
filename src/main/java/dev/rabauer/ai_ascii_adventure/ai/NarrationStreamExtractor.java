package dev.rabauer.ai_ascii_adventure.ai;

/**
 * Pulls the text of the "narration" field out of a JSON document while it is still being streamed,
 * so the story can appear word by word although the model answers with structured JSON.
 */
public class NarrationStreamExtractor {
    private static final String KEY = "\"narration\"";

    private final StringBuilder buffer = new StringBuilder();
    private int position = -1;
    private boolean done;

    /** Feeds the next chunk of raw JSON and returns the narration text it completed (maybe empty). */
    public String feed(String chunk) {
        if (done || chunk == null || chunk.isEmpty()) {
            return "";
        }
        buffer.append(chunk);
        if (position < 0 && !findStart()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        while (position < buffer.length()) {
            char c = buffer.charAt(position);
            if (c == '"') {
                done = true;
                break;
            }
            if (c != '\\') {
                out.append(c);
                position++;
                continue;
            }
            if (position + 1 >= buffer.length()) {
                break; // escape sequence not complete yet
            }
            char escaped = buffer.charAt(position + 1);
            if (escaped == 'u') {
                if (position + 6 > buffer.length()) {
                    break;
                }
                try {
                    out.append((char) Integer.parseInt(buffer.substring(position + 2, position + 6), 16));
                } catch (NumberFormatException e) {
                    out.append('?');
                }
                position += 6;
                continue;
            }
            out.append(switch (escaped) {
                case 'n' -> '\n';
                case 't' -> ' ';
                case 'r', 'b', 'f' -> ' ';
                default -> escaped;
            });
            position += 2;
        }
        return out.toString();
    }

    private boolean findStart() {
        int key = buffer.indexOf(KEY);
        if (key < 0) {
            return false;
        }
        int colon = buffer.indexOf(":", key + KEY.length());
        if (colon < 0) {
            return false;
        }
        int quote = buffer.indexOf("\"", colon + 1);
        if (quote < 0) {
            return false;
        }
        position = quote + 1;
        return true;
    }
}
