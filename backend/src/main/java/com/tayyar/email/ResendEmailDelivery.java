package com.tayyar.email;

import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class ResendEmailDelivery implements TransactionalEmailDelivery {
    private final HttpClient http;
    private final ObjectMapper json;
    private final URI endpoint;
    private final String key;
    private final String sender;

    ResendEmailDelivery(HttpClient http, ObjectMapper json, URI endpoint, String key, String sender) {
        this.http = http;
        this.json = json;
        this.endpoint = endpoint;
        this.key = key;
        this.sender = sender;
    }

    @Override
    public Outcome send(UUID deliveryId, String recipient, String subject, String text) {
        try {
            String payload = json.writeValueAsString(Map.of(
                    "from", sender, "to", List.of(recipient), "subject", subject, "text", text));
            var request = HttpRequest.newBuilder(endpoint).timeout(Duration.ofSeconds(5))
                    .header("Authorization", "Bearer " + key)
                    .header("Idempotency-Key", deliveryId.toString())
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload))
                    .build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            return status >= 200 && status < 300 ? Outcome.SENT : Outcome.FAILED;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return Outcome.FAILED;
        } catch (IOException failure) {
            return Outcome.FAILED;
        }
    }
}
