package com.arthur.vecna.service;

import com.arthur.vecna.dto.IgdbGameResponse;
import com.arthur.vecna.dto.IgdbGenreResponse;
import com.arthur.vecna.model.Genre;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.GenreRepository;
import com.arthur.vecna.repo.MediaItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class IgdbService {

    private static final Logger log = LoggerFactory.getLogger(IgdbService.class);

    @Value("${igdb.client-id}")
    private String clientId;

    private final WebClient igdbWebClient;
    private final IgdbTokenService tokenService;
    private final MediaItemRepository repository;
    private final GenreRepository genreRepository;
    private final EmbeddingService embeddingService;

    public IgdbService(WebClient igdbWebClient, IgdbTokenService tokenService,
                       MediaItemRepository repository, GenreRepository genreRepository,
                       EmbeddingService embeddingService) {
        this.igdbWebClient = igdbWebClient;
        this.tokenService = tokenService;
        this.repository = repository;
        this.genreRepository = genreRepository;
        this.embeddingService = embeddingService;
    }

    public int fetchAndSavePopularGames(int limit) {
        List<IgdbGameResponse> games;
        try {
            games = igdbWebClient.post()
                    .uri("/games")
                    .header("Client-ID", clientId)
                    .header("Authorization", "Bearer " + tokenService.getToken())
                    .bodyValue("fields id,name,summary,cover.image_id,rating,first_release_date,genres.name; " +
                               "sort rating desc; where rating > 80 & rating_count > 50; limit " + limit + ";")
                    .retrieve()
                    .bodyToFlux(IgdbGameResponse.class)
                    .collectList()
                    .block();
        } catch (WebClientResponseException e) {
            log.error("Error in the IGDB API: status={} body={}", e.getStatusCode(), e.getResponseBodyAsString());
            return 0;
        } catch (Exception e) {
            log.error("Unexpected error while searching for games on IGDB.: {}", e.getMessage(), e);
            return 0;
        }

        if (games == null || games.isEmpty()) {
            log.warn("No games returned by IGDB.");
            return 0;
        }

        int saved = 0;
        for (IgdbGameResponse game : games) {
            if (repository.existsByExternalIdAndType(game.id(), MediaType.GAME)) continue;

            List<String> genreNames = game.genres() != null
                    ? game.genres().stream().map(IgdbGenreResponse::name).collect(Collectors.toList())
                    : Collections.emptyList();

            Set<Genre> genres = resolveGenres(genreNames);
            String textToEmbed = buildEmbeddingText(genreNames, game.summary(), game.name());

            String posterUrl = game.cover() != null
                    ? "https://images.igdb.com/igdb/image/upload/t_cover_big/" + game.cover().imageId() + ".jpg"
                    : null;

            Integer releaseYear = game.firstReleaseDate() != null
                    ? Instant.ofEpochSecond(game.firstReleaseDate()).atZone(ZoneOffset.UTC).getYear()
                    : null;

            // IGDB usa escala 0-100, normalizamos para 0-10 para consistência com TMDB
            Double normalizedRating = game.rating() != null ? game.rating() / 10.0 : null;

            try {
                repository.save(MediaItem.builder()
                        .externalId(game.id())
                        .type(MediaType.GAME)
                        .title(game.name())
                        .summary(game.summary())
                        .posterUrl(posterUrl)
                        .rating(normalizedRating)
                        .releaseYear(releaseYear)
                        .genres(genres)
                        .embedding(embeddingService.embed(textToEmbed))
                        .build());
                saved++;
            } catch (Exception e) {
                log.error("Error saving game '{}' (externalId={}): {}", game.name(), game.id(), e.getMessage(), e);
            }
        }

        return saved;
    }

    private Set<Genre> resolveGenres(List<String> names) {
        return names.stream()
                .map(name -> genreRepository.findByNameIgnoreCase(name)
                        .orElseGet(() -> genreRepository.saveAndFlush(Genre.builder().name(name).build())))
                .collect(Collectors.toSet());
    }

    private String buildEmbeddingText(List<String> genreNames, String summary, String title) {
        String genrePrefix = genreNames.isEmpty() ? "" : String.join(", ", genreNames) + ". ";
        String body = (summary != null && !summary.isBlank()) ? summary : title;
        return genrePrefix + body;
    }
}
