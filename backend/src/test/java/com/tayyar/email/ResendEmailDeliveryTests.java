package com.tayyar.email;

import static org.assertj.core.api.Assertions.assertThat;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

class ResendEmailDeliveryTests {
    @Test
    void sendsPrivateTextWithTheDeliveryIdAndHandlesProviderRejection() throws Exception {
        var server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        var key = new AtomicReference<String>();
        var delivery = new AtomicReference<String>();
        var payload = new AtomicReference<String>();
        var responseStatus = new AtomicInteger(200);
        server.createContext("/emails", request -> {
            try (request) {
                key.set(request.getRequestHeaders().getFirst("Authorization"));
                delivery.set(request.getRequestHeaders().getFirst("Idempotency-Key"));
                payload.set(new String(request.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                request.sendResponseHeaders(responseStatus.get(), -1);
            }
        });
        server.start();
        try {
            var json = new ObjectMapper();
            int port = server.getAddress().getPort();
            var endpoint = new URI("http", null, server.getAddress().getAddress().getHostAddress(), port,
                    "/emails", null, null);
            var sender = new ResendEmailDelivery(HttpClient.newHttpClient(), json, endpoint,
                    "synthetic-only", "invitations@example.test");
            var id = UUID.randomUUID();
            var link = "https://tayyar.example.test/staff-invitation#token=synthetic-fragment";
            assertThat(sender.send(id, "staff@example.test", "Staff invitation", link))
                    .isEqualTo(TransactionalEmailDelivery.Outcome.SENT);
            var content = json.readTree(payload.get());
            assertThat(content.get("to").get(0).asText()).isEqualTo("staff@example.test");
            assertThat(content.get("text").asText()).isEqualTo(link);
            assertThat(key.get()).isEqualTo("Bearer synthetic-only");
            assertThat(delivery.get()).isEqualTo(id.toString());

            responseStatus.set(503);
            assertThat(sender.send(UUID.randomUUID(), "staff@example.test", "Staff invitation", link))
                    .isEqualTo(TransactionalEmailDelivery.Outcome.FAILED);
        } finally {
            server.stop(0);
        }
    }
}
