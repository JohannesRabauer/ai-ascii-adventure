package dev.rabauer.ai_ascii_adventure.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.H1;
import com.vaadin.flow.component.html.H3;
import com.vaadin.flow.component.html.Paragraph;
import com.vaadin.flow.component.html.Span;
import com.vaadin.flow.router.PageTitle;
import com.vaadin.flow.router.Route;
import com.vaadin.flow.router.RouterLink;
import dev.rabauer.ai_ascii_adventure.art.SceneComposer;
import dev.rabauer.ai_ascii_adventure.game.Companion;
import dev.rabauer.ai_ascii_adventure.game.GameState;
import dev.rabauer.ai_ascii_adventure.game.GameStatus;
import dev.rabauer.ai_ascii_adventure.game.GameStore;
import dev.rabauer.ai_ascii_adventure.game.TurnRecord;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** The hall of legends and the graveyard: every finished adventure as a one-card legend. */
@Route(value = "chronicle", layout = MainLayout.class)
@PageTitle("Chronicle | AI ASCII Adventure")
public class ChronicleView extends Div {
    private static final DateTimeFormatter DATE =
            DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(ZoneId.systemDefault());

    public ChronicleView(GameStore store, SceneComposer composer) {
        addClassName("chronicle");
        List<GameState> finished = store.all().stream().filter(GameState::finished)
                .sorted(Comparator.comparing(GameState::getFinishedAt,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        long victories = finished.stream().filter(game -> game.getStatus() == GameStatus.WON).count();

        add(new H1("CHRONICLE"));
        long graves = finished.size() - victories;
        Paragraph tally = new Paragraph(count(finished.size(), "adventure", "adventures") + " told  /  "
                + count(victories, "victory", "victories") + "  /  " + count(graves, "grave", "graves"));
        tally.addClassName("tally");
        add(tally);

        if (finished.isEmpty()) {
            Div empty = new Div();
            empty.addClassNames("panel", "empty-state");
            empty.add(new Paragraph("No legends yet. Finish an adventure, in triumph or in a grave,"
                    + " and it will be remembered here."));
            RouterLink start = new RouterLink("Begin an adventure", StartView.class);
            start.addClassName("btn");
            empty.add(start);
            add(empty);
            return;
        }
        Div cards = new Div();
        cards.addClassName("cards");
        finished.forEach(game -> cards.add(card(game, composer)));
        add(cards);
    }

    private RouterLink card(GameState game, SceneComposer composer) {
        boolean won = game.getStatus() == GameStatus.WON;
        RouterLink card = new RouterLink(GameView.class, game.getId());
        card.addClassNames("panel", "card", won ? "won" : "dead");

        game.lastRecord().map(TurnRecord::scene).ifPresent(scene -> {
            SceneScreen screen = new SceneScreen(composer, false);
            screen.show(scene, game.getHeroName(), game.getSeed());
            card.add(screen);
        });

        Span outcome = new Span(won ? "VICTORY" : "FELL IN " + fellIn(game));
        outcome.addClassName("outcome");
        Span hero = new Span(game.getHeroName() + " " + game.getEpithet());
        hero.addClassName("hero");
        Paragraph legend = new Paragraph(game.getLegend());
        legend.addClassName("legend");
        Span meta = new Span(DATE.format(game.getFinishedAt()) + "  /  " + game.decisionsMade() + " decisions  /  "
                + companionFate(game.getCompanion()));
        meta.addClassName("meta");

        card.add(outcome, new H3(game.getTitle()), hero, legend, meta);
        return card;
    }

    private static String count(long number, String one, String many) {
        return number + " " + (number == 1 ? one : many);
    }

    private static String fellIn(GameState game) {
        List<TurnRecord> history = game.getHistory();
        int act = history.size() < 2 ? 1 : history.get(history.size() - 2).act();
        return "ACT " + "I".repeat(act);
    }

    private static String companionFate(Companion companion) {
        if (companion == null) {
            return "travelled alone";
        }
        return switch (companion.getFate()) {
            case WITH_HERO -> "with " + companion.getName() + " to the end";
            case LEFT -> "abandoned by " + companion.getName();
            case DEAD -> companion.getName() + " died on the way";
        };
    }
}
