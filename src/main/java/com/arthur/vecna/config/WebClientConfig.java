package com.arthur.vecna.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.reactive.function.client.WebClient;

@Configuration
public class WebClientConfig {

    @Value("${tmdb.api.token}")
    private String tmdbApiToken;

    @Bean
    public WebClient tmdbWebClient() {
        return WebClient.builder()
                .baseUrl("https://api.themoviedb.org/3")
                .defaultHeader("Accept", "application/json")
                .defaultHeader("Authorization", "Bearer " + tmdbApiToken)
                .build();
    }

    @Bean
    public WebClient twitchWebClient() {
        return WebClient.builder()
                .baseUrl("https://id.twitch.tv")
                .defaultHeader("Accept", "application/json")
                .build();
    }

    @Bean
    public WebClient igdbWebClient() {
        return WebClient.builder()
                .baseUrl("https://api.igdb.com/v4")
                .defaultHeader("Accept", "application/json")
                .build();
    }
}