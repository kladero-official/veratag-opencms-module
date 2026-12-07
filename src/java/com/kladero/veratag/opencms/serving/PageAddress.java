package com.kladero.veratag.opencms.serving;

import com.kladero.veratag.opencms.model.ModelFailure;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Optional;

public record PageAddress(
        URI requestUri, URI siteOrigin, String normalizedAbsolute, String normalizedPath) {
    public static PageAddress of(URI request, URI origin) {
        if (!request.isAbsolute()
                || request.getHost() == null
                || request.getUserInfo() != null
                || !origin.isAbsolute()
                || origin.getHost() == null
                || !sameOrigin(request, origin)
                || !withinSite(request, origin))
            throw new ModelFailure(
                    "foreign_origin", 400, "Request does not belong to the configured site.");
        return new PageAddress(request, origin, originKey(request) + path(request), path(request));
    }

    public static URI storedUri(String value) {
        try {
            URI uri = new URI(value.trim());
            if (uri.isOpaque()
                    || (uri.getRawAuthority() != null && !uri.isAbsolute())
                    || (uri.isAbsolute() && (uri.getHost() == null || uri.getUserInfo() != null))
                    || (!uri.isAbsolute()
                            && (uri.getRawPath() == null || uri.getRawPath().isEmpty())))
                throw new ModelFailure("invalid_page_url", 400, "Invalid page URL.");
            absolute(uri);
            return uri;
        } catch (URISyntaxException failure) {
            throw new ModelFailure("invalid_page_url", 400, "Invalid page URL.", failure);
        }
    }

    public static String path(URI uri) {
        String p = uri.getRawPath();
        if (p == null || p.isEmpty()) return "/";
        while (p.length() > 1 && p.endsWith("/")) p = p.substring(0, p.length() - 1);
        return p.startsWith("/") ? p : "/" + p;
    }

    public static boolean withinSite(URI request, URI origin) {
        String root = path(origin), candidate = path(request);
        return root.equals("/") || candidate.equals(root) || candidate.startsWith(root + "/");
    }

    private static int effectivePort(URI uri) {
        return uri.getPort() == -1
                ? ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80)
                : uri.getPort();
    }

    public static boolean sameOrigin(URI left, URI right) {
        return left.getScheme().equalsIgnoreCase(right.getScheme())
                && left.getHost().equalsIgnoreCase(right.getHost())
                && effectivePort(left) == effectivePort(right);
    }

    private static String originKey(URI uri) {
        String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https"))
            throw new ModelFailure("invalid_page_url", 400, "Unsupported page URL scheme.");
        int port = uri.getPort();
        return scheme
                + "://"
                + uri.getHost().toLowerCase(Locale.ROOT)
                + (port == -1 ? "" : ":" + port);
    }

    public static Optional<String> absolute(URI uri) {
        if (!uri.isAbsolute()) return Optional.empty();
        if (uri.getHost() == null || uri.getUserInfo() != null)
            throw new ModelFailure("invalid_page_url", 400, "Invalid page URL authority.");
        return Optional.of(originKey(uri) + path(uri));
    }

    public boolean matches(URI stored) {
        return absolute(stored)
                .map(normalizedAbsolute::equals)
                .orElseGet(
                        () ->
                                !stored.isAbsolute()
                                        && stored.getRawAuthority() == null
                                        && normalizedPath.equals(path(stored)));
    }
}
