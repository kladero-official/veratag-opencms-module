package com.kladero.veratag.opencms.http;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Objects;
import java.util.Set;

public final class NetworkTransport implements BackendTransport {
    private final URI base;
    private final HttpClient client =
            HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(10))
                    .followRedirects(HttpClient.Redirect.NEVER)
                    .build();

    public NetworkTransport(URI base) {
        if (!"https".equals(base.getScheme())
                || base.getHost() == null
                || base.getUserInfo() != null
                || base.getRawQuery() != null
                || base.getRawFragment() != null)
            throw new TransportFailure("Invalid configured backend origin.");
        this.base = base;
    }

    @Override
    public BackendResponse execute(BackendRequest request) {
        URI uri = request.uri();
        String prefix = base.getRawPath() + "/cms-integrations/";
        if (!Objects.equals(uri.getScheme(), base.getScheme())
                || !Objects.equals(uri.getRawAuthority(), base.getRawAuthority())
                || uri.getRawFragment() != null
                || uri.getUserInfo() != null
                || !uri.getRawPath().startsWith(prefix)
                || !Set.of(
                                "pull-synchronization",
                                "render-script",
                                "push-api",
                                "push-api/enabled",
                                "visitor-disclosure-language-settings")
                        .contains(uri.getRawPath().substring(prefix.length())))
            throw new TransportFailure("Backend destination is not allowed.");
        try {
            var builder =
                    HttpRequest.newBuilder(uri)
                            .timeout(request.timeout())
                            .method(
                                    request.method(),
                                    request.body().length == 0
                                            ? HttpRequest.BodyPublishers.noBody()
                                            : HttpRequest.BodyPublishers.ofByteArray(
                                                    request.body()));
            request.headers().forEach(builder::header);
            var response = client.send(builder.build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var input = response.body()) {
                byte[] bytes = input.readNBytes(request.maximumBytes() + 1);
                if (bytes.length > request.maximumBytes())
                    throw new TransportFailure("Backend response exceeded allowed size.");
                return new BackendResponse(response.statusCode(), bytes);
            }
        } catch (IOException failure) {
            throw new TransportFailure("Backend transport failed.", failure);
        } catch (InterruptedException failure) {
            Thread.currentThread().interrupt();
            throw new TransportFailure("Backend request interrupted.", failure);
        }
    }
}
