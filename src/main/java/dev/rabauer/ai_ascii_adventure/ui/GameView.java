package dev.rabauer.ai_ascii_adventure.ui;

import com.vaadin.flow.component.Component;
import com.vaadin.flow.component.Key;
import com.vaadin.flow.component.Shortcuts;
import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.BeforeEvent;
import com.vaadin.flow.router.HasDynamicTitle;
import com.vaadin.flow.router.HasUrlParameter;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import com.vaadin.flow.server.Command;
import dev.rabauer.ai_ascii_adventure.art.ArtLibrary;
import dev.rabauer.ai_ascii_adventure.art.SceneComposer;
import dev.rabauer.ai_ascii_adventure.game.Choice;
import dev.rabauer.ai_ascii_adventure.game.Companion;
import dev.rabauer.ai_ascii_adventure.game.CompanionFate;
import dev.rabauer.ai_ascii_adventure.game.Dice;
import dev.rabauer.ai_ascii_adventure.game.DiceRoll;
import dev.rabauer.ai_ascii_adventure.game.Director;
import dev.rabauer.ai_ascii_adventure.game.GameService;
import dev.rabauer.ai_ascii_adventure.game.GameState;
import dev.rabauer.ai_ascii_adventure.game.GameStatus;
import dev.rabauer.ai_ascii_adventure.game.GameStore;
import dev.rabauer.ai_ascii_adventure.game.Item;
import dev.rabauer.ai_ascii_adventure.game.Outcome;
import dev.rabauer.ai_ascii_adventure.game.Risk;
import dev.rabauer.ai_ascii_adventure.game.TurnListener;
import dev.rabauer.ai_ascii_adventure.game.TurnRecord;

import java.util.List;
import java.util.Locale;

/**
 * The game screen. Left: the scene, the hero's bars, the companion and the pack.
 * Right: the story as it is told, the dice, and the choices.
 */
@Route(value = "game", layout = MainLayout.class)
public class GameView extends Div implements HasUrlParameter<String>, HasDynamicTitle, TurnListener {
    private static final int[] ACT_LENGTHS = {4, 5, 3};
    private static final long STREAM_INTERVAL_MS = 70;

    private final GameService games;
    private final GameStore store;
    private final ArtLibrary art;

    private final Span title = new Span();
    private final Div pips = new Div();
    private final SceneScreen screen;
    private final SegmentBar health = new SegmentBar("Health", "hp", 20, GameState.MAX_HP);
    private final SegmentBar mana = new SegmentBar("Mana", "mana", 20, GameState.MAX_MANA);
    private final Div companionPanel = new Div();
    private final Div slots = new Div();
    private final Div log = new Div();
    private final Div actions = new Div();

    private UI ui;
    private GameState state;
    private boolean busy;

    /** The entry that is being written right now, and its parts. */
    private Div liveEntry;
    private Paragraph liveNarration;
    private final StringBuffer liveText = new StringBuffer();
    private volatile long lastStreamPush;

    public GameView(GameService games, GameStore store, ArtLibrary art, SceneComposer composer) {
        this.games = games;
        this.store = store;
        this.art = art;
        this.screen = new SceneScreen(composer, true);
        addClassName("game");

        title.addClassName("game-title");
        pips.addClassName("pips");
        Div acts = new Div(title, pips);
        acts.addClassNames("panel", "acts");

        health.addClassName("panel");
        mana.addClassName("panel");
        Div hud = new Div(health, mana);
        hud.addClassName("hud");

        companionPanel.addClassNames("panel", "companion");

        Span packLabel = new Span("Pack");
        packLabel.addClassName("label");
        slots.addClassName("slots");
        Div inventory = new Div(packLabel, slots);
        inventory.addClassNames("panel", "inventory");

        Div stage = new Div(acts, screen, hud, companionPanel, inventory);
        stage.addClassName("stage");

        log.addClassNames("panel", "log");
        log.getElement().setAttribute("role", "log");
        log.getElement().setAttribute("aria-live", "polite");
        log.getElement().setAttribute("aria-label", "Story");
        log.getElement().setAttribute("tabindex", "0");
        actions.getElement().setAttribute("aria-label", "Your choices");
        Div tale = new Div(log, actions);
        tale.addClassName("tale");

        add(stage, tale);

        Key[] digits = {Key.DIGIT_1, Key.DIGIT_2, Key.DIGIT_3, Key.DIGIT_4};
        for (int i = 0; i < digits.length; i++) {
            int index = i;
            Shortcuts.addShortcutListener(this, () -> choose(index), digits[i]);
        }
    }

    @Override
    public String getPageTitle() {
        return (state == null ? "Adventure" : state.getTitle()) + " | AI ASCII Adventure";
    }

    @Override
    public void setParameter(BeforeEvent event, String gameId) {
        ui = event.getUI();
        state = store.load(gameId).orElse(null);
        if (state == null) {
            removeAll();
            add(notice("This adventure does not exist", "No saved game was found for \"" + gameId + "\".",
                    new RouterLink("Back to the adventures", StartView.class)));
            return;
        }
        showWholeGame();
        if (state.getHistory().isEmpty()) {
            beginAdventure();
        }
    }

    // ------------------------------------------------------------------ drawing the whole state

    private void showWholeGame() {
        log.removeAll();
        liveEntry = null;
        List<TurnRecord> history = state.getHistory();
        for (int i = 0; i < history.size(); i++) {
            Div entry = entry(history.get(i), state.finished() && i == history.size() - 1);
            if (i < history.size() - 1) {
                entry.addClassName("past");
            }
            log.add(entry);
        }
        TurnRecord last = state.lastRecord().orElse(null);
        if (last != null) {
            screen.show(last.scene(), state.getHeroName(), state.getSeed() + history.size());
        } else {
            screen.show(art.resolve(null), state.getHeroName(), state.getSeed());
        }
        health.setValue(state.getHp(), 0);
        mana.setValue(state.getMana(), 0);
        showHeader();
        showCompanion(last == null ? "" : last.companionLine());
        showInventory(List.of());
        showActions();
        scrollLogToEnd();
    }

    private void showHeader() {
        title.setText(state.getTitle());
        pips.removeAll();
        int scenes = state.getHistory().size();
        int current = state.finished() ? Integer.MAX_VALUE : Math.min(scenes - 1, Director.TOTAL_TURNS - 1);
        int currentAct = Director.actOf(Math.max(0, Math.min(scenes - 1, Director.TOTAL_TURNS - 1)));
        int index = 0;
        for (int act = 1; act <= ACT_LENGTHS.length; act++) {
            Div group = new Div();
            group.addClassName("act");
            if (act == currentAct && !state.finished()) {
                group.addClassName("current");
            }
            Span name = new Span(Director.actName(act));
            name.addClassName("name");
            group.add(name);
            for (int i = 0; i < ACT_LENGTHS[act - 1]; i++, index++) {
                Div pip = new Div();
                pip.addClassName("pip");
                if (index < current) {
                    pip.addClassName("done");
                } else if (index == current) {
                    pip.addClassName("now");
                }
                group.add(pip);
            }
            pips.add(group);
        }
        pips.getElement().setAttribute("role", "img");
        pips.getElement().setAttribute("aria-label", state.finished() ? "The story has ended"
                : Director.actName(currentAct) + ", turn " + Math.min(scenes, Director.TOTAL_TURNS) + " of "
                + Director.TOTAL_TURNS);
    }

    private void showCompanion(String line) {
        companionPanel.removeAll();
        Companion companion = state.getCompanion();
        if (companion == null) {
            companionPanel.setVisible(false);
            return;
        }
        boolean gone = !companion.present();
        companionPanel.setClassName("gone", gone);

        Pre portrait = new Pre(String.join("\n", art.companion(companion.getArchetype().artTag())));
        portrait.addClassNames("ascii", "portrait");
        portrait.getElement().setAttribute("aria-hidden", "true");

        Span name = new Span(companion.getName());
        name.addClassName("name");
        Span role = new Span(companion.getArchetype().role());
        role.addClassName("role");
        Div who = new Div(name, role);
        who.addClassName("who");

        SegmentBar loyalty = new SegmentBar("Loyalty", "loyalty", 10, Companion.MAX_LOYALTY);
        loyalty.setValue(gone ? 0 : companion.getLoyalty(), 0);

        String said = switch (companion.getFate()) {
            case WITH_HERO -> line == null || line.isBlank() ? "..." : "\"" + line + "\"";
            case LEFT -> companion.getName() + " has left you.";
            case DEAD -> companion.getName() + " died saving you.";
        };
        Paragraph speech = new Paragraph(said);
        speech.addClassName("speech");

        companionPanel.add(portrait, new Div(who, loyalty, speech));
    }

    private void showInventory(List<Item> justGained) {
        slots.removeAll();
        List<Item> inventory = state.getInventory();
        for (int i = 0; i < GameState.INVENTORY_SLOTS; i++) {
            Div slot = new Div();
            slot.addClassName("slot");
            if (i < inventory.size()) {
                Item item = inventory.get(i);
                Pre icon = new Pre(String.join("\n", art.itemIcon(item.type())));
                icon.addClassName("ascii");
                icon.getElement().setAttribute("aria-hidden", "true");
                Span name = new Span(item.name());
                name.addClassName("item-name");
                slot.add(icon, name);
                slot.getElement().setAttribute("title",
                        item.name() + " (" + item.type().name().toLowerCase(Locale.ROOT) + ")");
                if (justGained.contains(item)) {
                    slot.addClassName("new");
                }
            } else {
                slot.addClassName("empty");
                slot.getElement().setAttribute("aria-label", "Empty slot");
            }
            slots.add(slot);
        }
    }

    private void showActions() {
        actions.removeAll();
        if (state.finished()) {
            actions.add(finale());
            return;
        }
        List<Choice> choices = state.currentChoices();
        if (busy || choices.isEmpty()) {
            return;
        }
        Div list = new Div();
        list.addClassName("choices");
        for (int i = 0; i < choices.size(); i++) {
            list.add(choiceButton(i, choices.get(i)));
        }
        actions.add(list);
    }

    private NativeButton choiceButton(int index, Choice choice) {
        NativeButton button = new NativeButton();
        button.addClassName("choice");

        Span key = new Span(String.valueOf(index + 1));
        key.addClassName("key");
        key.getElement().setAttribute("aria-hidden", "true");
        Span text = new Span(choice.text());
        text.addClassName("text");

        Div tags = new Div();
        tags.addClassName("tags");
        tags.add(tag(choice.kind().name(), ""));
        if (!choice.usesItem().isBlank()) {
            tags.add(tag("USES " + choice.usesItem().toUpperCase(Locale.ROOT), ""));
        }
        if (choice.manaCost() > 0) {
            tags.add(tag("-" + choice.manaCost() + " MANA", "cost"));
        }
        String riskClass = choice.risk().name().toLowerCase(Locale.ROOT);
        tags.add(choice.risk() == Risk.SAFE ? tag("SAFE", riskClass)
                : tag(choice.risk().name() + " " + Dice.successChance(state, choice) + "%", riskClass));

        button.add(key, text, tags);
        if (choice.manaCost() > state.getMana()) {
            button.setEnabled(false);
            button.getElement().setAttribute("title", "Not enough mana");
        }
        button.addClickListener(event -> choose(index));
        return button;
    }

    private Div finale() {
        boolean won = state.getStatus() == GameStatus.WON;
        Div panel = new Div();
        panel.addClassNames("panel", "finale", won ? "won" : "dead");
        panel.add(new H2(won ? "VICTORY" : "YOU HAVE FALLEN"));
        Div epithet = new Div(new Span(state.getHeroName() + " " + state.getEpithet()));
        epithet.addClassName("epithet");
        Paragraph legend = new Paragraph(state.getLegend());
        legend.addClassName("legend");

        NativeButton again = new NativeButton("New adventure",
                event -> ui.navigate(GameView.class, games.newGame(state.getHeroName()).getId()));
        again.addClassName("btn");
        RouterLink chronicle = new RouterLink("Open the chronicle", ChronicleView.class);
        chronicle.addClassNames("btn", "ghost");
        Div buttons = new Div(again, chronicle);
        buttons.addClassName("actions");

        panel.add(epithet, legend, buttons);
        return panel;
    }

    // ------------------------------------------------------------------ story log entries

    private Div entry(TurnRecord record, boolean ending) {
        Div entry = new Div();
        entry.addClassName("entry");
        if (ending) {
            entry.addClassName("ending");
        }
        if (record.chosenAction() != null) {
            entry.add(actionLine(record.chosenAction()));
        }
        if (record.roll() != null && record.roll().outcome() != Outcome.NO_ROLL) {
            entry.add(dice(record.roll(), false));
        }
        Paragraph narration = new Paragraph(record.narration());
        narration.addClassName("narration");
        entry.add(narration);

        Div chips = new Div();
        chips.addClassName("chips");
        if (record.hpDelta() != 0) {
            chips.add(chip(signed(record.hpDelta()) + " health", record.hpDelta() < 0 ? "loss" : "gain"));
        }
        if (record.manaDelta() != 0) {
            chips.add(chip(signed(record.manaDelta()) + " mana", "mana"));
        }
        record.itemsGained().forEach(item -> chips.add(chip("+ " + item.name(), "gain")));
        record.itemsLost().forEach(item -> chips.add(chip("- " + item, "loss")));
        if (record.loyaltyDelta() != 0 && state.getCompanion() != null) {
            chips.add(chip(state.getCompanion().getName() + " " + signed(record.loyaltyDelta()) + " loyalty",
                    record.loyaltyDelta() < 0 ? "loss" : "gain"));
        }
        record.notes().forEach(note -> chips.add(chip(note, "note")));
        if (chips.getComponentCount() > 0) {
            entry.add(chips);
        }
        return entry;
    }

    private static Div actionLine(String action) {
        Div line = new Div(new Span(action));
        line.addClassName("action");
        return line;
    }

    private Div dice(DiceRoll roll, boolean animate) {
        boolean good = roll.outcome().succeeded();
        Div dice = new Div();
        dice.addClassNames("dice", good ? "good" : "bad");

        Span die = new Span(String.valueOf(roll.die()));
        die.addClassName("die");
        Span verdict = new Span(roll.outcome().name().replace('_', ' '));
        verdict.addClassName("verdict");
        String modifier = roll.modifier() == 0 ? "" : " " + signed(roll.modifier());
        String reasons = roll.modifierNotes().isEmpty() ? "" : "  (" + String.join(", ", roll.modifierNotes()) + ")";
        Span math = new Span("  d20: " + roll.die() + modifier + "  needs " + roll.difficulty() + reasons);
        math.addClassName("math");
        Div result = new Div(verdict, math);
        result.addClassName("result");

        dice.add(die, result);
        dice.getElement().setAttribute("role", "img");
        dice.getElement().setAttribute("aria-label", "Dice roll " + roll.die() + modifier + " against "
                + roll.difficulty() + ": " + roll.outcome().name().replace('_', ' ').toLowerCase(Locale.ROOT));
        if (animate) {
            dice.getElement().executeJs("""
                    const box = this, die = box.querySelector('.die'), final = $0;
                    if (matchMedia('(prefers-reduced-motion: reduce)').matches) {
                        box.classList.add('settled');
                        return;
                    }
                    let ticks = 0;
                    const timer = setInterval(() => {
                        die.textContent = 1 + Math.floor(Math.random() * 20);
                        if (++ticks > 13) {
                            clearInterval(timer);
                            die.textContent = final;
                            box.classList.add('settled');
                        }
                    }, 65);
                    """, roll.die());
        } else {
            dice.addClassName("settled");
        }
        return dice;
    }

    // ------------------------------------------------------------------ playing

    private void beginAdventure() {
        busy = true;
        startLiveEntry(null, "The narrator is dreaming up your adventure. The very first answer can take a"
                + " while, because the model has to wake up");
        showActions();
        games.begin(state, this);
    }

    private void choose(int index) {
        if (busy || state == null || state.finished()) {
            return;
        }
        List<Choice> choices = state.currentChoices();
        if (index >= choices.size() || choices.get(index).manaCost() > state.getMana()) {
            return;
        }
        busy = true;
        log.getChildren().forEach(entry -> entry.addClassName("past"));
        startLiveEntry(choices.get(index).text(), "The narrator considers what happens next");
        showActions();
        games.choose(state, index, this);
    }

    private void startLiveEntry(String action, String waitingText) {
        liveText.setLength(0);
        liveEntry = new Div();
        liveEntry.addClassName("entry");
        if (action != null) {
            liveEntry.add(actionLine(action));
        }
        liveNarration = new Paragraph(waitingText);
        liveNarration.addClassNames("narration", "waiting");
        liveEntry.add(liveNarration);
        log.add(liveEntry);
        scrollLogToEnd();
    }

    @Override
    public void onRoll(Choice choice, DiceRoll roll) {
        if (roll.outcome() == Outcome.NO_ROLL) {
            return;
        }
        onUi(() -> {
            if (liveEntry != null) {
                liveEntry.addComponentAtIndex(Math.min(1, liveEntry.getComponentCount()), dice(roll, true));
                scrollLogToEnd();
            }
        });
    }

    @Override
    public void onNarrationStart(boolean epilogue) {
        if (!epilogue) {
            return;
        }
        onUi(() -> {
            if (liveEntry == null) {
                log.getChildren().forEach(entry -> entry.addClassName("past"));
                startLiveEntry(null, "The narrator gathers the threads of your tale");
            }
            liveEntry.addClassName("ending");
        });
    }

    @Override
    public void onNarration(String text) {
        liveText.append(text);
        long now = System.currentTimeMillis();
        if (now - lastStreamPush < STREAM_INTERVAL_MS) {
            return;
        }
        lastStreamPush = now;
        onUi(() -> {
            if (liveNarration != null) {
                liveNarration.removeClassName("waiting");
                liveNarration.addClassName("live");
                liveNarration.setText(liveText.toString());
                scrollLogToEnd();
            }
        });
    }

    @Override
    public void onScene(GameState updated, TurnRecord record) {
        onUi(() -> {
            if (liveEntry != null) {
                log.remove(liveEntry);
                liveEntry = null;
                liveNarration = null;
            }
            // The game goes on unless the hero just died: then the epilogue is still being written.
            busy = !state.finished() && record.choices().isEmpty();
            log.add(entry(record, state.finished()));

            screen.show(record.scene(), state.getHeroName(), state.getSeed() + state.getHistory().size());
            if (record.hpDelta() < 0) {
                screen.flashHit();
            }
            health.setValue(state.getHp(), record.hpDelta());
            mana.setValue(state.getMana(), record.manaDelta());
            showHeader();
            showCompanion(record.companionLine());
            showInventory(record.itemsGained());
            showActions();
            ui.getPage().setTitle(getPageTitle());
            scrollLogToEnd();
        });
    }

    @Override
    public void onError(Exception error) {
        onUi(() -> {
            busy = false;
            // The failed turn may have paid costs already: go back to what is saved on disk.
            state = store.load(state.getId()).orElse(state);
            showWholeGame();
            actions.removeAll();
            NativeButton retry = new NativeButton("Try again", event -> {
                if (state.getHistory().isEmpty()) {
                    beginAdventure();
                } else {
                    showActions();
                }
            });
            retry.addClassName("btn");
            actions.add(notice("The narrator fell silent", error.getMessage()
                    + " Check that Ollama is running (docker compose -f Docker/docker-compose.yml up -d)."
                    + " Your game is saved; nothing was lost.", retry));
        });
    }

    // ------------------------------------------------------------------ helpers

    private void onUi(Command command) {
        UI target = ui;
        if (target == null) {
            return;
        }
        try {
            target.access(command);
        } catch (RuntimeException detached) {
            // The player closed the page. The turn still finishes and is saved.
        }
    }

    private void scrollLogToEnd() {
        // Keep the newest text in view; if the newest entry is taller than the log, show its beginning.
        log.getElement().executeJs("""
                requestAnimationFrame(() => {
                    const entry = this.lastElementChild;
                    if (entry && entry.offsetHeight > this.clientHeight - 24) {
                        this.scrollTop = entry.offsetTop - 12;
                    } else {
                        this.scrollTop = this.scrollHeight;
                    }
                });
                """);
    }

    private static Div notice(String heading, String text, Component action) {
        Div notice = new Div(new H3(heading), new Paragraph(text), action);
        notice.addClassNames("panel", "notice");
        notice.getElement().setAttribute("role", "alert");
        return notice;
    }

    private static Span tag(String text, String styleName) {
        Span tag = new Span(text);
        tag.addClassName("tag");
        if (!styleName.isEmpty()) {
            tag.addClassName(styleName);
        }
        return tag;
    }

    private static Span chip(String text, String styleName) {
        Span chip = new Span(text);
        chip.addClassNames("chip", styleName);
        return chip;
    }

    private static String signed(int number) {
        return (number > 0 ? "+" : "") + number;
    }
}
