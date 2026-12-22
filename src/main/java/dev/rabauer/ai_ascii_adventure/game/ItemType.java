package dev.rabauer.ai_ascii_adventure.game;

public enum ItemType {
    WEAPON, ARMOR, POTION, KEY, SCROLL, FOOD, TREASURE, TOOL, TRINKET;

    /** Consumables are used up when an action uses them. */
    public boolean consumable() {
        return this == POTION || this == SCROLL || this == FOOD;
    }
}
