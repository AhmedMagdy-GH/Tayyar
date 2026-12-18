package com.tayyar.email;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
class EmailDeliveryConfiguration {
    @Bean
    @Profile("!production")
    TransactionalEmailDelivery simulatedEmailDelivery() {
        return (id, recipient, subject, text) -> TransactionalEmailDelivery.Outcome.SIMULATED;
    }

    @Bean
    @Profile("production")
    TransactionalEmailDelivery productionEmailDelivery(ObjectMapper json,
            @Value("${tayyar.email.resend-api-key:}") String key,
            @Value("${tayyar.email.from:}") String sender) {
        if (key.isBlank() || sender.isBlank() || !sender.contains("@"))
            throw new IllegalStateException("Production email requires Resend credentials and a verified sender");
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        return new ResendEmailDelivery(client, json, URI.create("https://api.resend.com/emails"), key, sender);
    }
}
