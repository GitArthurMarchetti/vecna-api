package com.arthur.vecna.service;

import com.arthur.vecna.dto.TwitchTokenResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Instant;

@Service
public class IgdbTokenService {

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
        // renova 5 minutos antes de expirar
        tokenExpiry = Instant.now().plusSeconds(response.expiresIn() - 300);
        return cachedToken;
    }
}
