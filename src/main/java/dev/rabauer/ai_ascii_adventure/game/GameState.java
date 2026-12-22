package dev.rabauer.ai_ascii_adventure.game;

import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.JsonAutoDetect.Visibility;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Everything that is true about one adventure. The game engine owns this state: the language model
 * only ever proposes changes, which {@link RulesEngine} validates before they land here.
 */
@JsonAutoDetect(fieldVisibility = Visibility.ANY, getterVisibility = Visibility.NONE, isGetterVisibility = Visibility.NONE)
public class GameState {
    public static final int MAX_HP = 100;
    public static final int MAX_MANA = 100;
    public static final int INVENTORY_SLOTS = 8;
    private static final int MAX_FACTS = 16;

    private String id;
    private String title;
    private String heroName;
    private long seed;
    private Instant createdAt;
    private Instant finishedAt;
    private GameStatus status = GameStatus.PLAYING;

    private int hp = MAX_HP;
    private int mana = MAX_MANA;
    private final List<Item> inventory = new ArrayList<>();
    private Companion companion;

    private String quest;
    private String nemesis;
    private final List<String> facts = new ArrayList<>();
    private final List<TurnRecord> history = new ArrayList<>();

    private String legend;
    private String epithet;

    public GameState() {
    }

    public GameState(String id, String heroName, long seed, Companion companion) {
        this.id = id;
        this.heroName = heroName;
        this.seed = seed;
        this.companion = companion;
        this.createdAt = Instant.now();
        this.title = "The Tale of " + heroName;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getHeroName() {
        return heroName;
    }

    public long getSeed() {
        return seed;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public GameStatus getStatus() {
        return status;
    }

    public boolean finished() {
        return status != GameStatus.PLAYING;
    }

    public void finish(GameStatus status, String legend, String epithet) {
        this.status = status;
        this.legend = legend;
        this.epithet = epithet;
        this.finishedAt = Instant.now();
    }

    public int getHp() {
        return hp;
    }

    public void setHp(int hp) {
        this.hp = Math.max(0, Math.min(MAX_HP, hp));
    }

    public int getMana() {
        return mana;
    }

    public void setMana(int mana) {
        this.mana = Math.max(0, Math.min(MAX_MANA, mana));
    }

    public List<Item> getInventory() {
        return inventory;
    }

    public Optional<Item> findItem(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        String wanted = name.strip();
        return inventory.stream().filter(item -> item.name().equalsIgnoreCase(wanted)).findFirst();
    }

    public Companion getCompanion() {
        return companion;
    }

    public String getQuest() {
        return quest;
    }

    public void setQuest(String quest) {
        this.quest = quest;
    }

    public String getNemesis() {
        return nemesis;
    }

    public void setNemesis(String nemesis) {
        this.nemesis = nemesis;
    }

    public List<String> getFacts() {
        return facts;
    }

    /** Pins a fact so the narrator still knows it many turns later. Old facts fall out at the far end. */
    public void remember(String fact) {
        if (fact == null || fact.isBlank()) {
            return;
        }
        facts.add(fact.strip());
        while (facts.size() > MAX_FACTS) {
            facts.remove(0);
        }
    }

    public List<TurnRecord> getHistory() {
        return history;
    }

    public Optional<TurnRecord> lastRecord() {
        return history.isEmpty() ? Optional.empty() : Optional.of(history.get(history.size() - 1));
    }

    public List<Choice> currentChoices() {
        return finished() ? List.of() : lastRecord().map(TurnRecord::choices).orElse(List.of());
    }

    /** Number of decisions the player has made so far. */
    public int decisionsMade() {
        return Math.max(0, history.size() - 1);
    }

    public String getLegend() {
        return legend;
    }

    public String getEpithet() {
        return epithet;
    }
}
