package com.kladero.veratag.opencms.host;

import com.vaadin.server.ExternalResource;
import com.vaadin.server.Resource;
import java.util.Locale;
import org.opencms.file.CmsObject;
import org.opencms.security.CmsRole;
import org.opencms.ui.apps.*;

public final class WorkplaceAppConfiguration implements I_CmsWorkplaceAppConfiguration {
    @Override
    public @Nullable String getAppCategory() {
        return null;
    } // Native API: null means root category.

    @Override
    public I_CmsWorkplaceApp getAppInstance() {
        return new WorkplaceApp();
    }

    @Override
    public String getButtonStyle() {
        return "";
    }

    @Override
    public String getHelpText(Locale locale) {
        return "Language-aware AI content disclosures, synchronized with the vera[tag] platform.";
    }

    @Override
    public Resource getIcon() {
        return new ExternalResource(AdminPaths.assets() + "/logos/veratag/vera-tag-mark.svg");
    }

    @Override
    public String getId() {
        return "veratag";
    }

    @Override
    public String getName(Locale locale) {
        return "vera[tag]";
    }

    @Override
    public int getPriority() {
        return DEFAULT_PRIORIY;
    }

    @Override
    public int getOrder() {
        return 100;
    }

    @Override
    public CmsRole getRequiredRole() {
        return CmsRole.ROOT_ADMIN;
    }

    @Override
    public CmsAppVisibilityStatus getVisibility(CmsObject cms) {
        return OpenCmsContext.administrator(cms)
                ? CmsAppVisibilityStatus.ACTIVE
                : CmsAppVisibilityStatus.INVISIBLE;
    }
}
