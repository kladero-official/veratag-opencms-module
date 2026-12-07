package com.kladero.veratag.opencms.host;

import com.vaadin.server.ExternalResource;
import com.vaadin.ui.BrowserFrame;
import com.vaadin.ui.Button;
import java.util.List;
import org.opencms.ui.apps.I_CmsAppUIContext;
import org.opencms.ui.apps.I_CmsWorkplaceApp;

public final class WorkplaceApp implements I_CmsWorkplaceApp {
    private record Page(String key, String title) {}

    private final BrowserFrame frame = new BrowserFrame();

    @Override
    public void initUI(I_CmsAppUIContext context) {
        frame.setSizeFull();
        frame.setSource(new ExternalResource(AdminPaths.page("general")));
        context.setAppTitle("vera[tag]");
        context.setAppContent(frame);
        for (var page :
                List.of(
                        new Page("general", "General"),
                        new Page("disclosures", "Content"),
                        new Page("synchronization", "Synchronization"),
                        new Page("settings", "Settings"))) {
            var button = new Button(page.title());
            button.addClickListener(
                    event -> frame.setSource(new ExternalResource(AdminPaths.page(page.key()))));
            context.addToolbarButton(button);
        }
    }

    @Override
    public void onStateChange(String state) {
        if (state.isEmpty()) return;
        if (!List.of("general", "disclosures", "synchronization", "settings").contains(state))
            throw new IllegalArgumentException("Unknown vera[tag] page.");
        frame.setSource(new ExternalResource(AdminPaths.page(state)));
    }
}
