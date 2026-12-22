package dev.rabauer.ai_ascii_adventure.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Pre;
import com.vaadin.flow.component.html.Span;
import dev.rabauer.ai_ascii_adventure.art.ArtLibrary;
import dev.rabauer.ai_ascii_adventure.art.ArtPack;
import dev.rabauer.ai_ascii_adventure.art.SceneComposer;
import dev.rabauer.ai_ascii_adventure.game.Scene;

import java.util.Locale;

/** The "monitor" that shows the composed ASCII picture of a scene. */
public class SceneScreen extends Div {
    private final SceneComposer composer;
    private final Pre picture = new Pre();
    private final Span place = new Span();
    private final Span subject = new Span();

    public SceneScreen(SceneComposer composer, boolean withCaption) {
        this.composer = composer;
        addClassName("crt");
        picture.addClassNames("ascii", "scene");
        picture.getElement().setAttribute("role", "img");
        add(picture);
        if (withCaption) {
            Div caption = new Div(place, subject);
            caption.addClassName("caption");
            caption.getElement().setAttribute("aria-hidden", "true");
            add(caption);
        }
    }

    public void show(Scene scene, String heroName, long seed) {
        picture.getElement().setProperty("innerHTML", composer.compose(scene, heroName, seed));
        String where = pretty(scene.background());
        String who = ArtLibrary.NONE.equals(scene.creature()) ? ""
                : scene.creature().startsWith(ArtPack.PREFIX)
                        ? (scene.creatureName() == null ? "" : scene.creatureName())
                        : pretty(scene.creature());
        picture.getElement().setAttribute("aria-label",
                "Scene: " + where + (who.isEmpty() ? "" : " with " + who));
        place.setText(where.toUpperCase(Locale.ROOT));
        subject.setText(who.toUpperCase(Locale.ROOT));

        getClassNames().removeIf(name -> name.startsWith("palette-") || name.startsWith("effect-"));
        addClassName("palette-" + composer.palette(scene));
        if (scene.effect() != null && !ArtLibrary.NONE.equals(scene.effect())) {
            addClassName("effect-" + scene.effect());
        }
    }

    /** Shakes the screen and flashes it red: the hero was hit. */
    public void flashHit() {
        getElement().executeJs(
                "this.classList.remove('hit'); void this.offsetWidth; this.classList.add('hit');");
    }

    private static String pretty(String tag) {
        return tag == null ? "" : tag.replace('_', ' ');
    }
}
