package com.kladero.veratag.opencms.host;

import com.kladero.veratag.opencms.model.ModelFailure;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;
import org.opencms.file.CmsObject;
import org.opencms.file.CmsProject;
import org.opencms.flex.CmsFlexController;
import org.opencms.i18n.CmsLocaleManager;
import org.opencms.main.OpenCms;
import org.opencms.security.CmsRole;

public final class OpenCmsContext {
    private OpenCmsContext() {}

    public static boolean administrator(CmsObject cms) {
        return OpenCms.getRoleManager().hasRole(cms, CmsRole.ROOT_ADMIN);
    }

    public static CmsObject requireAdministrator(CmsObject cms) {
        if (!administrator(cms))
            throw new ModelFailure("forbidden", 403, "Root administrator access is required.");
        return cms;
    }

    public static Optional<String> publishedLocale(HttpServletRequest request) {
        var cms = CmsFlexController.getCmsObject(request);
        if (cms != null) {
            if (!cms.getRequestContext().getCurrentProject().isOnlineProject())
                return Optional.empty();
            return Optional.of(cms.getRequestContext().getLocale().toLanguageTag());
        }
        // Plain files served straight from the VFS never pass through the flex layer, so no request
        // context exists yet. Such a request is published content unless its visitor holds an
        // OpenCms
        // session in another project (a Workplace preview); the locale is then the system default.
        var session = request.getSession(false);
        var info = session == null ? null : OpenCms.getSessionManager().getSessionInfo(session);
        if (info != null && !CmsProject.ONLINE_PROJECT_ID.equals(info.getProject()))
            return Optional.empty();
        return Optional.of(CmsLocaleManager.getDefaultLocale().toLanguageTag());
    }
}
