package dev.rabauer.ai_ascii_adventure.ui;

import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Span;

import java.util.ArrayList;
import java.util.List;

/** A health-bar style meter made of single segments, with a number that floats up when the value changes. */
public class SegmentBar extends Div {
    private final List<Div> segments = new ArrayList<>();
    private final Span value = new Span();
    private final int max;
    private Span delta;

    public SegmentBar(String label, String styleName, int segmentCount, int max) {
        this.max = max;
        addClassNames("bar", styleName);
        getElement().setAttribute("role", "meter");
        getElement().setAttribute("aria-label", label);
        getElement().setAttribute("aria-valuemin", "0");
        getElement().setAttribute("aria-valuemax", String.valueOf(max));

        Span name = new Span(label);
        name.addClassName("label");
        value.addClassName("value");
        Div head = new Div(name, value);
        head.addClassName("head");

        Div track = new Div();
        track.addClassName("track");
        for (int i = 0; i < segmentCount; i++) {
            Div segment = new Div();
            segment.addClassName("seg");
            segments.add(segment);
            track.add(segment);
        }
        add(head, track);
    }

    /**
     * @param change how much the value just changed; 0 shows no floating number
     */
    public void setValue(int current, int change) {
        int filled = current <= 0 ? 0 : Math.max(1, (int) Math.round(current * segments.size() / (double) max));
        for (int i = 0; i < segments.size(); i++) {
            segments.get(i).setClassName("on", i < filled);
        }
        value.setText(current + " / " + max);
        setClassName("low", current > 0 && current * 4 <= max);
        getElement().setAttribute("aria-valuenow", String.valueOf(current));

        if (delta != null) {
            remove(delta);
            delta = null;
        }
        if (change != 0) {
            delta = new Span((change > 0 ? "+" : "") + change);
            delta.addClassNames("delta", change > 0 ? "gain" : "loss");
            delta.getElement().setAttribute("aria-hidden", "true");
            add(delta);
        }
    }
}
