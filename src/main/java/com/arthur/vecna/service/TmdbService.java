package com.arthur.vecna.service;

import com.arthur.vecna.dto.TmdbMovieResponse;
import com.arthur.vecna.dto.TmdbPopularResponse;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.MediaItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

@Service
public class TmdbService {

    private static final Logger log = LoggerFactory.getLogger(TmdbService.class);

    private final WebClient tmdbWebClient;
    private final MediaItemRepository repository;
    private final EmbeddingService embeddingService;

    public TmdbService(WebClient tmdbWebClient, MediaItemRepository repository, EmbeddingService embeddingService) {
        this.tmdbWebClient = tmdbWebClient;
        this.repository = repository;
        this.embeddingService = embeddingService;
    }

    public int fetchAndSavePopularMovies(int pages) {
        int saved = 0;

        for (int page = 1; page <= pages; page++) {
            TmdbPopularResponse response;
            try {
                response = tmdbWebClient.get()
                        .uri("/movie/popular?language=pt-BR&page=" + page)
                        .retrieve()
                        .bodyToMono(TmdbPopularResponse.class)
                        .block();
            } catch (WebClientResponseException e) {
                log.error("Erro na API do TMDB — página {}: status={} body={}", page, e.getStatusCode(), e.getResponseBodyAsString());
                break;
            } catch (Exception e) {
                log.error("Erro inesperado ao buscar página {} do TMDB: {}", page, e.getMessage(), e);
                break;
            }

            if (response == null || response.results() == null) {
                log.warn("Resposta vazia do TMDB na página {}", page);
                break;
            }

            for (TmdbMovieResponse movie : response.results()) {
                if (repository.existsByExternalIdAndType(movie.id(), MediaType.MOVIE)) continue;

                String textToEmbed = (movie.overview() != null && !movie.overview().isBlank())
                        ? movie.overview()
                        : movie.title();

                try {
                    repository.save(MediaItem.builder()
                            .externalId(movie.id())
                            .type(MediaType.MOVIE)
                            .title(movie.title())
                            .summary(movie.overview())
                            .posterUrl(movie.posterPath() != null
                                    ? "https://image.tmdb.org/t/p/w500" + movie.posterPath()
                                    : null)
                            .rating(movie.voteAverage())
                            .releaseYear(parseYear(movie.releaseDate()))
                            .embedding(embeddingService.embed(textToEmbed))
                            .build());
                    saved++;
                } catch (Exception e) {
                    log.error("Erro ao salvar filme '{}' (externalId={}): {}", movie.title(), movie.id(), e.getMessage(), e);
                }
            }

            log.info("TMDB — página {}/{} processada. Total salvo até agora: {}", page, pages, saved);
        }

        return saved;
    }

    private Integer parseYear(String releaseDate) {
        if (releaseDate == null || releaseDate.length() < 4) return null;
        try {
            return Integer.parseInt(releaseDate.substring(0, 4));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
