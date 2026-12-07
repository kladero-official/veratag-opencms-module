package com.kladero.veratag.opencms.host;

import com.kladero.veratag.opencms.config.GeneratedBuildConfig;
import com.kladero.veratag.opencms.json.Wire;
import com.kladero.veratag.opencms.model.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.*;
import org.opencms.file.CmsObject;

public final class AdminShell {
    private AdminShell() {}

    public static void render(
            CmsObject cms, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "SAMEORIGIN");
        try {
            OpenCmsContext.requireAdministrator(cms);
            if (!request.getMethod().equals("GET")) {
                response.setHeader("Allow", "GET");
                response.sendError(405);
                return;
            }
            String page = Optional.ofNullable(request.getParameter("page")).orElse("general");
            if (!Set.of("general", "disclosures", "synchronization", "settings").contains(page))
                throw new ModelFailure("invalid_page", 400, "Unknown administration page.");
            var services = ModuleLifecycle.require();
            var user = cms.getRequestContext().getCurrentUser();
            String token = AdminSession.issueToken(request.getSession(), user.getName());
            String assets = AdminPaths.assets(), icons = assets + "/icons/l/";
            String channelPath =
                    services.snapshot().channelDetails().paths().channelDashboardPath();
            var config =
                    Wire.obj(
                            Map.ofEntries(
                                    Map.entry(
                                            "channelDashboardUrl",
                                            Wire.str(
                                                    channelPath.isEmpty()
                                                            ? ""
                                                            : GeneratedBuildConfig
                                                                            .DASHBOARD_BASE_URL
                                                                    + channelPath.substring(1))),
                                    Map.entry("currentUserDisplayName", Wire.str(user.getName())),
                                    Map.entry("currentPage", Wire.str(page)),
                                    Map.entry(
                                            "formIcons",
                                            Wire.obj(
                                                    Map.of(
                                                            "selectChevron",
                                                            Wire.str(icons + "chevron-down.svg"),
                                                            "server",
                                                            Wire.str(icons + "server.svg"),
                                                            "userRound",
                                                            Wire.str(icons + "user-round.svg")))),
                                    Map.entry("iconsBaseUrl", Wire.str(assets + "/icons/")),
                                    Map.entry("restApiBaseUrl", Wire.str(AdminPaths.api())),
                                    Map.entry(
                                            "authentication",
                                            Wire.obj(
                                                    Map.of(
                                                            "headerName",
                                                            Wire.str(AdminSession.HEADER),
                                                            "token",
                                                            Wire.str(token)))),
                                    Map.entry(
                                            "settingsPageUrl",
                                            Wire.str(AdminPaths.page("settings"))),
                                    Map.entry(
                                            "statusIcons",
                                            Wire.obj(
                                                    Map.of(
                                                            "failure",
                                                            Wire.str(icons + "circle-x.svg"),
                                                            "success",
                                                            Wire.str(
                                                                    icons
                                                                            + "circle-check-big.svg")))),
                                    Map.entry(
                                            "wordmarkUrl",
                                            Wire.str(
                                                    assets
                                                            + "/logos/veratag/vera-tag-wordmark.svg")),
                                    Map.entry("cmsDisplayName", Wire.str("OpenCms")),
                                    Map.entry("artifactKind", Wire.str("module")),
                                    Map.entry("assetBaseUrl", Wire.str(assets)),
                                    Map.entry(
                                            "userLanguage",
                                            Wire.str(
                                                    cms.getRequestContext()
                                                            .getLocale()
                                                            .toLanguageTag())),
                                    Map.entry("endpointParameter", Wire.str("route"))));
            response.setContentType("text/html;charset=UTF-8");
            response.getWriter()
                    .write(
                            "<!doctype html><html><head><meta charset=\"UTF-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"><title>vera[tag]</title><link rel=\"stylesheet\" href=\""
                                    + assets
                                    + "/admin/veratag-admin-ui.css\"></head><body><div id=\"veratag-admin-root\"></div><script type=\"application/json\" id=\"veratag-admin-config\">"
                                    + services.codec().encodeHtmlSafe(config)
                                    + "</script><script type=\"module\" src=\""
                                    + assets
                                    + "/admin/veratag-admin-ui.js\"></script></body></html>");
        } catch (ModelFailure error) {
            response.sendError(error.status(), error.getMessage());
        }
    }
}
