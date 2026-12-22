package dev.rabauer.ai_ascii_adventure.ui;

import com.vaadin.flow.component.HasElement;
import com.vaadin.flow.component.dependency.StyleSheet;
import com.vaadin.flow.component.html.Div;
import com.vaadin.flow.component.html.Header;
import com.vaadin.flow.component.html.Main;
import com.vaadin.flow.component.html.Nav;
import com.vaadin.flow.router.HighlightConditions;
import com.vaadin.flow.router.RouterLayout;
import com.vaadin.flow.router.RouterLink;

/** The frame around every page: a slim top bar and the page itself. */
@StyleSheet("context://adventure.css")
public class MainLayout extends Div implements RouterLayout {
    private final Main content = new Main();

    public MainLayout() {
        addClassName("shell");

        RouterLink brand = new RouterLink("AI ASCII ADVENTURE", StartView.class);
        brand.addClassName("brand");

        RouterLink start = new RouterLink("Adventures", StartView.class);
        start.setHighlightCondition(HighlightConditions.sameLocation());
        RouterLink chronicle = new RouterLink("Chronicle", ChronicleView.class);
        Nav nav = new Nav(start, chronicle);
        nav.getElement().setAttribute("aria-label", "Main");

        Header header = new Header(brand, nav);
        header.addClassName("topbar");

        content.addClassName("content");
        add(header, content);
    }

    @Override
    public void showRouterLayoutContent(HasElement page) {
        content.getElement().removeAllChildren();
        if (page != null) {
            content.getElement().appendChild(page.getElement());
        }
    }
}
