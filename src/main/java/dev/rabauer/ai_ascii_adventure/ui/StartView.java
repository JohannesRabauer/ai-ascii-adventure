package dev.rabauer.ai_ascii_adventure.ui;

import com.vaadin.flow.component.UI;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H2;
import com.vaadin.flow.component.html.Input;
import com.vaadin.flow.component.html.NativeButton;
import com.vaadin.flow.component.html.NativeLabel;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.data.value.ValueChangeMode;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import dev.rabauer.ai_ascii_adventure.ai.Narrator;
import dev.rabauer.ai_ascii_adventure.art.ArtLibrary;
import dev.rabauer.ai_ascii_adventure.game.Director;
import dev.rabauer.ai_ascii_adventure.game.GameService;
import dev.rabauer.ai_ascii_adventure.game.GameState;
import dev.rabauer.ai_ascii_adventure.game.GameStore;

import java.util.List;

/** Title screen: begin a new adventure or continue one. */
@Route(value = "", layout = MainLayout.class)
@PageTitle("AI ASCII Adventure")
public class StartView extends Div {
    private final GameService games;
    private final Input heroName = new Input();

    public StartView(GameService games, GameStore store, Narrator narrator, ArtLibrary art) {
        this.games = games;
        addClassName("start");

        Pre logo = new Pre(String.join("\n", art.logo()));
        logo.addClassNames("ascii", "logo");
        logo.getElement().setAttribute("role", "img");
        logo.getElement().setAttribute("aria-label", "AI ASCII Adventure");
        Paragraph tagline = new Paragraph("A fantasy adventure told by a language model running on your own machine."
                + " Twelve turns, three acts, one companion. The dice decide; the narrator tells.");
        tagline.addClassName("tagline");

        add(logo, tagline, newGamePanel(narrator));

        List<GameState> running = store.all().stream().filter(game -> !game.finished()).toList();
        if (!running.isEmpty()) {
            Div saves = new Div();
            saves.addClassName("saves");
            saves.add(new H2("Continue"));
            running.forEach(game -> saves.add(saveRow(game)));
            add(saves);
        }
    }

    private Div newGamePanel(Narrator narrator) {
        heroName.setId("hero-name");
        heroName.setValue("Hans");
        heroName.setValueChangeMode(ValueChangeMode.EAGER);
        heroName.getElement().setAttribute("maxlength", "24");
        heroName.getElement().setAttribute("autocomplete", "off");
        heroName.getElement().addEventListener("keydown", event -> begin()).setFilter("event.key === 'Enter'");
        NativeLabel label = new NativeLabel("Name your hero");
        label.setFor(heroName);
        label.addClassName("label");
        Div field = new Div(label, heroName);
        field.addClassName("field");

        NativeButton begin = new NativeButton("Begin adventure", event -> begin());
        begin.addClassName("btn");

        Span status = new Span();
        status.addClassName("narrator-status");
        switch (narrator.status()) {
            case READY -> {
                status.addClassName("ok");
                status.setText("Narrator ready: " + narrator.describe());
            }
            case MODEL_MISSING -> {
                status.addClassName("bad");
                status.setText("Ollama answers, but the model is not installed yet (" + narrator.describe()
                        + "). It may still be downloading.");
            }
            case UNREACHABLE -> {
                status.addClassName("bad");
                status.setText("No narrator found (" + narrator.describe()
                        + "). Start it with: docker compose -f Docker/docker-compose.yml up -d");
            }
        }

        Div panel = new Div(field, begin, status);
        panel.addClassNames("panel", "new-game");
        return panel;
    }

    private RouterLink saveRow(GameState game) {
        RouterLink row = new RouterLink(GameView.class, game.getId());
        row.addClassNames("panel", "save-row");
        Span title = new Span(game.getTitle());
        Span progress = new Span("turn " + Math.min(game.getHistory().size(), Director.TOTAL_TURNS) + "/"
                + Director.TOTAL_TURNS);
        progress.addClassName("meta");
        Span health = new Span("HP " + game.getHp());
        health.addClassName("meta");
        row.add(title, progress, health);
        return row;
    }

    private void begin() {
        GameState game = games.newGame(heroName.getValue());
        UI.getCurrent().navigate(GameView.class, game.getId());
    }
}
