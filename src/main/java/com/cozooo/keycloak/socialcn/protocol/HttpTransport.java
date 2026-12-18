package com.cozooo.keycloak.socialcn.protocol;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Injectable transport keeps network behaviour out of the protocol parsers and testable offline. */
public interface HttpTransport {
    Response get(URI uri) throws IOException, InterruptedException;
    record Response(int status, String body) {}

    final class Jdk implements HttpTransport {
        private final HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();

        @Override
        public Response get(URI uri) throws IOException, InterruptedException {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/json, application/x-www-form-urlencoded;q=0.9, */*;q=0.1")
                    .GET().build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            String body = response.body();
            if (body != null && body.length() > 1_000_000) throw new IOException("OAuth response too large");
            return new Response(response.statusCode(), body == null ? "" : body);
        }
    }
}
