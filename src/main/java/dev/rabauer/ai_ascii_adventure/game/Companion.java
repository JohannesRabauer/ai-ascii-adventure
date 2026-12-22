package dev.rabauer.ai_ascii_adventure.game;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;

@JsonAutoDetect(fieldVisibility = Visibility.ANY, getterVisibility = Visibility.NONE, isGetterVisibility = Visibility.NONE)
public class Companion {
    public static final int MAX_LOYALTY = 100;
    /** From this loyalty on the companion helps with dice rolls and may sacrifice themself. */
    public static final int HELPFUL_LOYALTY = 60;
    public static final int DEVOTED_LOYALTY = 70;

    private CompanionArchetype archetype;
    private String name;
    private int loyalty = 50;
    private CompanionFate fate = CompanionFate.WITH_HERO;

    public Companion() {
    }

    public Companion(CompanionArchetype archetype) {
        this.archetype = archetype;
        this.name = archetype.defaultName();
    }

    public CompanionArchetype getArchetype() {
        return archetype;
    }

    public String getName() {
        return name;
    }

    public int getLoyalty() {
        return loyalty;
    }

    public void setLoyalty(int loyalty) {
        this.loyalty = Math.max(0, Math.min(MAX_LOYALTY, loyalty));
    }

    public CompanionFate getFate() {
        return fate;
    }

    public void setFate(CompanionFate fate) {
        this.fate = fate;
    }

    public boolean present() {
        return fate == CompanionFate.WITH_HERO;
    }

    public boolean helpful() {
        return present() && loyalty >= HELPFUL_LOYALTY;
    }

    public boolean devoted() {
        return present() && loyalty >= DEVOTED_LOYALTY;
    }
}
