package dev.rabauer.ai_ascii_adventure.art;

import java.util.List;

/** The two figures that are drawn in code because they carry text or mark the end of a game. */
final class SpecialArt {
    private static final int STONE_WIDTH = 13;

    private SpecialArt() {
    }

    static List<String> tombstone(String heroName) {
        String name = heroName == null ? "" : heroName.strip().replaceAll("[^\\x20-\\x7E]", "?");
        if (name.length() > STONE_WIDTH - 2) {
            name = name.substring(0, STONE_WIDTH - 2);
        }
        return List.of(
                "      _.-----._",
                "    .'         '.",
                "   /    R.I.P    \\",
                "   |" + center(name) + "|",
                "   |             |",
                "   |     ~+~     |",
                "   |             |",
                " __|_____________|__",
                " \\|/ ,  \\|/  . \\|/ ,");
    }

    static List<String> trophy() {
        return List.of(
                "    \\    |    /",
                "  '.  _______  .'",
                "  .-=|       |=-.",
                " (  =|   *   |=  )",
                "  '-=|       |=-'",
                "      \\     /",
                "       '. .'",
                "        | |",
                "      __|_|__",
                "     [_______]");
    }

    private static String center(String text) {
        int total = STONE_WIDTH - text.length();
        int left = total / 2;
        return " ".repeat(left) + text + " ".repeat(total - left);
    }
}
