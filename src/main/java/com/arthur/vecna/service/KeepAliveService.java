package com.arthur.vecna.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Render's free tier stops the service after 15 minutes without inbound requests, and waking it
 * takes about a minute. Calling the public URL (set by Render) counts as an inbound request.
 */
@Service
@EnableScheduling
@ConditionalOnProperty("RENDER_EXTERNAL_URL")
public class KeepAliveService {

    private static final Logger log = LoggerFactory.getLogger(KeepAliveService.class);

    private final WebClient client;

    public KeepAliveService(@Value("${RENDER_EXTERNAL_URL}") String publicUrl) {
        this.client = WebClient.create(publicUrl);
    }

    @Scheduled(initialDelay = 10, fixedDelay = 10, timeUnit = TimeUnit.MINUTES)
    public void ping() {
        try {
            client.get().uri("/health").retrieve().toBodilessEntity().block(Duration.ofSeconds(60));
        } catch (Exception e) {
            log.warn("Keep-alive ping failed: {}", e.getMessage());
        }
    }
}
