package com.kladero.veratag.opencms.host;

import com.kladero.veratag.opencms.model.ModelFailure;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

public final class AdminSession {
    public static final String HEADER = "X-Veratag-CSRF";
    private static final String ATTRIBUTE = AdminSession.class.getName();
    private static final SecureRandom RANDOM = new SecureRandom();

    private record Token(String principal, String sessionId, String value)
            implements java.io.Serializable {}

    private AdminSession() {}

    public static String issueToken(HttpSession session, String principal) {
        synchronized (session) {
            if (session.getAttribute(ATTRIBUTE) instanceof Token token
                    && token.principal().equals(principal)
                    && token.sessionId().equals(session.getId())) return token.value();
            byte[] bytes = new byte[32];
            RANDOM.nextBytes(bytes);
            String value = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            session.setAttribute(ATTRIBUTE, new Token(principal, session.getId(), value));
            return value;
        }
    }

    public static String origin(HttpServletRequest request) {
        String scheme = request.getScheme();
        int port = request.getServerPort();
        return scheme
                + "://"
                + request.getServerName()
                + ((scheme.equals("https") && port == 443) || (scheme.equals("http") && port == 80)
                        ? ""
                        : ":" + port);
    }

    public static void requireToken(HttpServletRequest request, String principal) {
        HttpSession session = request.getSession(false);
        String actual = request.getHeader(HEADER);
        String suppliedOrigin = request.getHeader("Origin");
        String fetchSite = request.getHeader("Sec-Fetch-Site");
        if (session == null
                || actual == null
                || (suppliedOrigin != null && !origin(request).equals(suppliedOrigin))
                || (fetchSite != null && !fetchSite.equals("same-origin"))
                || (!request.getMethod().equals("GET") && suppliedOrigin == null))
            throw forbidden();
        if (!(session.getAttribute(ATTRIBUTE) instanceof Token token)
                || !token.principal().equals(principal)
                || !token.sessionId().equals(session.getId())
                || !MessageDigest.isEqual(
                        actual.getBytes(StandardCharsets.UTF_8),
                        token.value().getBytes(StandardCharsets.UTF_8))) throw forbidden();
    }

    private static ModelFailure forbidden() {
        return new ModelFailure("forbidden", 403, "Invalid admin request origin or session token.");
    }
}
