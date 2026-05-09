package com.arthur.vecna.service;

import com.arthur.vecna.dto.TwitchTokenResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Instant;

@Service
public class IgdbTokenService {

    private static final Logger log = LoggerFactory.getLogger(IgdbTokenService.class);

    @Value("${igdb.client-id}")
    private String clientId;

    @Value("${igdb.client-secret}")
    private String clientSecret;

    private final WebClient twitchWebClient;

    private String cachedToken;
    private Instant tokenExpiry = Instant.EPOCH;

    public IgdbTokenService(WebClient twitchWebClient) {
        this.twitchWebClient = twitchWebClient;
    }

    public String getToken() {
        if (cachedToken != null && Instant.now().isBefore(tokenExpiry)) {
            return cachedToken;
        }

        log.info("Fetching new OAuth token from Twitch for IGDB...");
        try {
            TwitchTokenResponse response = twitchWebClient.post()
                    .uri(uri -> uri
                            .path("/oauth2/token")
                            .queryParam("client_id", clientId)
                            .queryParam("client_secret", clientSecret)
                            .queryParam("grant_type", "client_credentials")
                            .build())
                    .retrieve()
                    .bodyToMono(TwitchTokenResponse.class)
                    .block();

            cachedToken = response.accessToken();
            // renews 5 minutes before expiry
            tokenExpiry = Instant.now().plusSeconds(response.expiresIn() - 300);
            log.info("OAuth token obtained successfully. Expires in {} seconds.", response.expiresIn());
            return cachedToken;
        } catch (WebClientResponseException e) {
            log.error("Failed to obtain OAuth token from Twitch: status={} body={}", e.getStatusCode(), e.getResponseBodyAsString());
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error while obtaining OAuth token from Twitch: {}", e.getMessage(), e);
            throw e;
        }
    }
}
