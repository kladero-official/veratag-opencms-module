package com.kladero.veratag.opencms.host;

import com.kladero.veratag.opencms.json.Wire;
import com.kladero.veratag.opencms.model.*;
import com.kladero.veratag.opencms.serving.PageAddress;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import java.net.URI;
import java.nio.charset.Charset;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.opencms.flex.CmsFlexController;

public final class DeliveryFilter implements Filter {
    private static final int LIMIT = 16 * 1024 * 1024;
    private static final String PUSH = "/veratag/v1/push-api/receive";
    private static final String VERIFY = "/.well-known/veratag-verify-";
    private static final String RENDER = "/veratag/v1/render-scripts/";
    private static final AtomicBoolean ACTIVE = new AtomicBoolean();
    private static final Set<String> TUNNELLED = Set.of("PUT", "PATCH", "DELETE");
    private static final String ORIGINAL_METHOD = DeliveryFilter.class.getName() + ".method";

    public static boolean active() {
        return ACTIVE.get();
    }

    @Override
    public void init(FilterConfig configuration) {
        ACTIVE.set(true);
    }

    @Override
    public void destroy() {
        ACTIVE.set(false);
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (!(request instanceof HttpServletRequest http)
                || !(response instanceof HttpServletResponse output)) {
            chain.doFilter(request, response);
            return;
        }
        String path = http.getRequestURI();
        boolean publicRoute =
                path.equals(PUSH)
                        || (path.startsWith(VERIFY) && path.endsWith(".txt"))
                        || path.startsWith(RENDER);
        var available = ModuleLifecycle.available();
        if (available.isEmpty()) {
            if (publicRoute) output.sendError(503);
            else chain.doFilter(request, response);
            return;
        }
        var services = available.orElseThrow();
        // OpenCms and its JSPs accept only GET and POST and answer 405 to the other methods the
        // admin UI
        // uses. Carry those to the admin API as POST; the controller routes on the original method.
        if (path.equals(AdminPaths.api()) && TUNNELLED.contains(http.getMethod())) {
            chain.doFilter(new TunnelledRequest(http), response);
            return;
        }
        URI address = URI.create(http.getRequestURL().toString());
        URI site = services.site();
        try {
            if (!PageAddress.sameOrigin(address, site)) {
                if (publicRoute) output.sendError(404);
                else chain.doFilter(request, response);
                return;
            }
            if (publicRoute) {
                route(services, http, output, path);
                return;
            }
            if (!PageAddress.withinSite(address, site)
                    || !http.getMethod().equals("GET")
                    || path.contains("/system/")
                    || path.contains("/workplace/")) {
                chain.doFilter(request, response);
                return;
            }
            var page = PageAddress.of(address, site);
            if (!services.hasPage(page)) {
                chain.doFilter(request, response);
                return;
            }
            var context = new PublishedRequest(http);
            var captured = new BufferedResponse(output);
            output.setHeader("Cache-Control", "private, no-store");
            output.addHeader("Vary", "Accept-Language");
            chain.doFilter(context, captured);
            if (output.isCommitted()) return;
            byte[] bytes = captured.bytes();
            String contentType = output.getContentType();
            String encoding = output.getHeader("Content-Encoding");
            if (output.getStatus() == 200
                    && contentType != null
                    && contentType.toLowerCase(Locale.ROOT).startsWith("text/html")
                    && (encoding == null || encoding.equalsIgnoreCase("identity"))
                    && context.locale().isPresent()) {
                bytes =
                        services.deliver(
                                bytes,
                                Charset.forName(output.getCharacterEncoding()),
                                page,
                                Optional.ofNullable(http.getHeader("Accept-Language")).orElse(""),
                                context.locale());
            }
            output.setContentLengthLong(bytes.length);
            output.getOutputStream().write(bytes);
        } catch (ModelFailure failure) {
            if (output.isCommitted()) throw new ServletException(failure);
            output.reset();
            output.setHeader("Cache-Control", "no-store");
            if (publicRoute)
                json(
                        services,
                        output,
                        failure.status(),
                        Wire.obj(
                                Map.of(
                                        "code",
                                        Wire.str(failure.code()),
                                        "message",
                                        Wire.str(failure.getMessage()),
                                        "data",
                                        Wire.obj(Map.of("status", Wire.num(failure.status()))))));
            else {
                request.getServletContext()
                        .log("vera[tag] delivery failed: " + failure.code(), failure);
                output.sendError(500);
            }
        }
    }

    private static void route(
            ModuleServices services,
            HttpServletRequest request,
            HttpServletResponse response,
            String path)
            throws IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        String method = path.equals(PUSH) ? "POST" : "GET";
        if (!method.equals(request.getMethod())) {
            response.setHeader("Allow", method);
            response.sendError(405);
            return;
        }
        if (path.equals(PUSH)) {
            byte[] body = request.getInputStream().readNBytes(LIMIT + 1);
            if (body.length > LIMIT)
                throw new ModelFailure(
                        "veratag_push_api_invalid_payload",
                        413,
                        "Push payload exceeds the maximum size.");
            var result =
                    services.push()
                            .receive(
                                    Optional.ofNullable(request.getHeader("Authorization"))
                                            .orElse(""),
                                    body);
            json(services, response, result.status(), result.body());
            return;
        }
        if (path.startsWith(VERIFY)) {
            var result = services.verification().serve(path);
            if (result.isEmpty()) {
                response.sendError(404);
                return;
            }
            response.setContentType("text/plain;charset=UTF-8");
            response.getOutputStream().write(result.orElseThrow());
            return;
        }
        String name = path.substring(RENDER.length());
        if (!name.matches("[A-Za-z0-9][A-Za-z0-9._-]*\\.js") || name.contains("..")) {
            response.sendError(404);
            return;
        }
        var query = request.getParameterMap();
        var versions = query.get("v");
        if (query.size() != 1
                || versions == null
                || versions.length != 1
                || versions[0].isBlank()) {
            response.sendError(404);
            return;
        }
        var result = services.renderers().cached(new RendererRequirement(name, versions[0]));
        if (result.isEmpty()) {
            response.sendError(404);
            return;
        }
        response.setContentType("application/javascript;charset=UTF-8");
        response.getOutputStream().write(result.orElseThrow().content());
    }

    private static void json(
            ModuleServices services, HttpServletResponse response, int status, JsonObject value)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getOutputStream().write(services.codec().encode(value));
    }

    /** The method the browser actually used, which a tunnelled admin request reports as POST. */
    static String requestedMethod(HttpServletRequest request) {
        return request.getAttribute(ORIGINAL_METHOD) instanceof String original
                ? original
                : request.getMethod();
    }

    private static final class TunnelledRequest extends HttpServletRequestWrapper {
        TunnelledRequest(HttpServletRequest request) {
            super(request);
            request.setAttribute(ORIGINAL_METHOD, request.getMethod());
        }

        @Override
        public String getMethod() {
            return "POST";
        }
    }

    private static final class PublishedRequest extends HttpServletRequestWrapper {
        private Optional<String> locale = Optional.empty();
        private static final Set<String> OMIT =
                Set.of(
                        "if-none-match",
                        "if-modified-since",
                        "range",
                        "if-range",
                        "accept-encoding");

        PublishedRequest(HttpServletRequest request) {
            super(request);
            locale = OpenCmsContext.publishedLocale(request);
        }

        Optional<String> locale() {
            return locale;
        }

        @Override
        public void setAttribute(String name, Object value) {
            super.setAttribute(name, value);
            if (value instanceof CmsFlexController controller) {
                var cms = controller.getCmsObject();
                if (cms != null && cms.getRequestContext().getCurrentProject().isOnlineProject())
                    locale = Optional.of(cms.getRequestContext().getLocale().toLanguageTag());
                else locale = Optional.empty();
            }
        }

        @Override
        public @Nullable String getHeader(String name) {
            return OMIT.contains(name.toLowerCase(Locale.ROOT)) ? null : super.getHeader(name);
        }

        @Override
        public Enumeration<String> getHeaders(String name) {
            return OMIT.contains(name.toLowerCase(Locale.ROOT))
                    ? Collections.emptyEnumeration()
                    : super.getHeaders(name);
        }

        @Override
        public Enumeration<String> getHeaderNames() {
            return Collections.enumeration(
                    Collections.list(super.getHeaderNames()).stream()
                            .filter(name -> !OMIT.contains(name.toLowerCase(Locale.ROOT)))
                            .toList());
        }

        @Override
        public long getDateHeader(String name) {
            return OMIT.contains(name.toLowerCase(Locale.ROOT)) ? -1 : super.getDateHeader(name);
        }
    }

    private static final class BufferedResponse extends HttpServletResponseWrapper {
        private final ByteArrayOutputStream data = new ByteArrayOutputStream();
        private Optional<PrintWriter> writer = Optional.empty();
        private boolean streamSelected;
        private final ServletOutputStream stream =
                new ServletOutputStream() {
                    @Override
                    public boolean isReady() {
                        return true;
                    }

                    @Override
                    public void setWriteListener(WriteListener listener) {
                        throw new IllegalStateException(
                                "Asynchronous HTML delivery is unsupported.");
                    }

                    @Override
                    public void write(int value) throws IOException {
                        if (data.size() >= LIMIT)
                            throw new IOException("HTML response exceeds 16 MiB.");
                        data.write(value);
                    }

                    @Override
                    public void write(byte[] bytes, int offset, int length) throws IOException {
                        if (length > LIMIT - data.size())
                            throw new IOException("HTML response exceeds 16 MiB.");
                        data.write(bytes, offset, length);
                    }
                };

        BufferedResponse(HttpServletResponse response) {
            super(response);
        }

        @Override
        public ServletOutputStream getOutputStream() {
            if (writer.isPresent()) throw new IllegalStateException("Writer already selected.");
            streamSelected = true;
            return stream;
        }

        @Override
        public PrintWriter getWriter() {
            if (streamSelected) throw new IllegalStateException("Output stream already selected.");
            if (writer.isEmpty())
                writer =
                        Optional.of(
                                new PrintWriter(
                                        new OutputStreamWriter(
                                                stream, Charset.forName(getCharacterEncoding()))));
            return writer.orElseThrow();
        }

        byte[] bytes() throws IOException {
            flushBuffer();
            return data.toByteArray();
        }

        @Override
        public void flushBuffer() throws IOException {
            if (writer.isPresent() && writer.orElseThrow().checkError())
                throw new IOException("Unable to buffer published HTML.");
        }

        @Override
        public void resetBuffer() {
            if (writer.isPresent()) writer.orElseThrow().flush();
            data.reset();
        }

        @Override
        public void reset() {
            super.reset();
            resetBuffer();
            writer = Optional.empty();
            streamSelected = false;
            super.setHeader("Cache-Control", "private, no-store");
        }

        @Override
        public void setContentLength(int length) {}

        @Override
        public void setContentLengthLong(long length) {}

        private static boolean managed(String name) {
            return Set.of("content-length", "etag", "last-modified", "cache-control", "expires")
                    .contains(name.toLowerCase(Locale.ROOT));
        }

        @Override
        public void setHeader(String name, String value) {
            if (!managed(name)) super.setHeader(name, value);
        }

        @Override
        public void addHeader(String name, String value) {
            if (!managed(name)) super.addHeader(name, value);
        }

        @Override
        public void setDateHeader(String name, long value) {
            if (!managed(name)) super.setDateHeader(name, value);
        }

        @Override
        public void addDateHeader(String name, long value) {
            if (!managed(name)) super.addDateHeader(name, value);
        }

        @Override
        public void setIntHeader(String name, int value) {
            if (!managed(name)) super.setIntHeader(name, value);
        }

        @Override
        public void addIntHeader(String name, int value) {
            if (!managed(name)) super.addIntHeader(name, value);
        }
    }
}
