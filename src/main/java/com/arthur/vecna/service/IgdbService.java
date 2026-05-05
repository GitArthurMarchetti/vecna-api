package com.arthur.vecna.service;

import com.arthur.vecna.dto.IgdbGameResponse;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.MediaItemRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

@Service
public class IgdbService {

    @Value("${igdb.client-id}")
    private String clientId;

    private final WebClient igdbWebClient;
    private final IgdbTokenService tokenService;
    private final MediaItemRepository repository;
    private final EmbeddingService embeddingService;

    public IgdbService(WebClient igdbWebClient, IgdbTokenService tokenService,
                       MediaItemRepository repository, EmbeddingService embeddingService) {
        this.igdbWebClient = igdbWebClient;
        this.tokenService = tokenService;
        this.repository = repository;
        this.embeddingService = embeddingService;
    }

    public int fetchAndSavePopularGames(int limit) {
        List<IgdbGameResponse> games = igdbWebClient.post()
                .uri("/games")
                .header("Client-ID", clientId)
                .header("Authorization", "Bearer " + tokenService.getToken())
                .bodyValue("fields id,name,summary,cover.image_id,rating,first_release_date; " +
                           "sort rating desc; where rating > 80 & rating_count > 50; limit " + limit + ";")
                .retrieve()
                .bodyToFlux(IgdbGameResponse.class)
                .collectList()
                .block();

        if (games == null) return 0;

        int saved = 0;
        for (IgdbGameResponse game : games) {
            if (repository.existsByExternalIdAndType(game.id(), MediaType.GAME)) continue;

            String textToEmbed = (game.summary() != null && !game.summary().isBlank())
                    ? game.summary()
                    : game.name();

            String posterUrl = game.cover() != null
                    ? "https://images.igdb.com/igdb/image/upload/t_cover_big/" + game.cover().imageId() + ".jpg"
                    : null;

            Integer releaseYear = game.firstReleaseDate() != null
                    ? Instant.ofEpochSecond(game.firstReleaseDate()).atZone(ZoneOffset.UTC).getYear()
                    : null;

            repository.save(MediaItem.builder()
                    .externalId(game.id())
                    .type(MediaType.GAME)
                    .title(game.name())
                    .summary(game.summary())
                    .posterUrl(posterUrl)
                    .rating(game.rating())
                    .releaseYear(releaseYear)
                    .embedding(embeddingService.embed(textToEmbed))
                    .build());
            saved++;
        }

        return saved;
    }
}
