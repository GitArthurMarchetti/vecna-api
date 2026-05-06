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

        log.info("Buscando novo token OAuth da Twitch para IGDB...");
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
            // renova 5 minutos antes de expirar
            tokenExpiry = Instant.now().plusSeconds(response.expiresIn() - 300);
            log.info("Token OAuth obtido com sucesso. Expira em {} segundos.", response.expiresIn());
            return cachedToken;
        } catch (WebClientResponseException e) {
            log.error("Falha ao obter token OAuth da Twitch: status={} body={}", e.getStatusCode(), e.getResponseBodyAsString());
            throw e;
        } catch (Exception e) {
            log.error("Erro inesperado ao obter token OAuth da Twitch: {}", e.getMessage(), e);
            throw e;
        }
    }
}
