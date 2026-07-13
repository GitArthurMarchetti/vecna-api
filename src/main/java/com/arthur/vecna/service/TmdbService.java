package com.arthur.vecna.service;

import com.arthur.vecna.dto.TmdbGenreListResponse;
import com.arthur.vecna.dto.TmdbMovieResponse;
import com.arthur.vecna.dto.TmdbPopularResponse;
import com.arthur.vecna.model.Genre;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.GenreRepository;
import com.arthur.vecna.repo.MediaItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Profile("dev")
public class TmdbService {

    private static final Logger log = LoggerFactory.getLogger(TmdbService.class);

    private final WebClient tmdbWebClient;
    private final MediaItemRepository repository;
    private final GenreRepository genreRepository;
    private final EmbeddingService embeddingService;

    public TmdbService(WebClient tmdbWebClient, MediaItemRepository repository,
                       GenreRepository genreRepository, EmbeddingService embeddingService) {
        this.tmdbWebClient = tmdbWebClient;
        this.repository = repository;
        this.genreRepository = genreRepository;
        this.embeddingService = embeddingService;
    }

    public int fetchAndSavePopularMovies(int pages) {
        Map<Integer, String> genreMap = fetchGenreMap();
        log.info("TMDB genre map loaded: {} genres", genreMap.size());

        int saved = 0;
        for (int page = 1; page <= pages; page++) {
            TmdbPopularResponse response;
            try {
                response = tmdbWebClient.get()
                        .uri("/movie/popular?language=en-US&page=" + page)
                        .retrieve()
                        .bodyToMono(TmdbPopularResponse.class)
                        .block();
            } catch (WebClientResponseException e) {
                log.error("TMDB API error — page {}: status={} body={}", page, e.getStatusCode(), e.getResponseBodyAsString());
                break;
            } catch (Exception e) {
                log.error("Unexpected error fetching page {} from TMDB: {}", page, e.getMessage(), e);
                break;
            }

            if (response == null || response.results() == null) {
                log.warn("Empty response from TMDB on page {}", page);
                break;
            }

            for (TmdbMovieResponse movie : response.results()) {
                if (saveMovie(movie, genreMap)) saved++;
            }

            log.info("TMDB — page {}/{} processed. Total saved so far: {}", page, pages, saved);
        }

        return saved;
    }

    /**
     * Ingests movies genre-by-genre via TMDB's /discover endpoint (sorted by popularity),
     * guaranteeing every genre gets its own dedicated pages instead of relying on the
     * "popular" list, which skews toward a handful of genres and starves the rest.
     */
    public int fetchAndSaveMoviesByGenre(int pagesPerGenre) {
        Map<Integer, String> genreMap = fetchGenreMap();
        log.info("TMDB genre map loaded: {} genres", genreMap.size());

        int saved = 0;
        for (Map.Entry<Integer, String> entry : genreMap.entrySet()) {
            int genreId = entry.getKey();
            String genreName = entry.getValue();

            for (int page = 1; page <= pagesPerGenre; page++) {
                TmdbPopularResponse response;
                try {
                    response = tmdbWebClient.get()
                            .uri("/discover/movie?language=en-US&sort_by=popularity.desc&with_genres="
                                    + genreId + "&page=" + page)
                            .retrieve()
                            .bodyToMono(TmdbPopularResponse.class)
                            .block();
                } catch (WebClientResponseException e) {
                    log.error("TMDB discover error — genre {} page {}: status={} body={}",
                            genreName, page, e.getStatusCode(), e.getResponseBodyAsString());
                    break;
                } catch (Exception e) {
                    log.error("Unexpected error fetching genre {} page {}: {}", genreName, page, e.getMessage(), e);
                    break;
                }

                if (response == null || response.results() == null || response.results().isEmpty()) {
                    log.warn("Empty discover response for genre {} page {}", genreName, page);
                    break;
                }

                for (TmdbMovieResponse movie : response.results()) {
                    if (saveMovie(movie, genreMap)) saved++;
                }

                log.info("TMDB discover — genre '{}' page {}/{} processed. Total saved so far: {}",
                        genreName, page, pagesPerGenre, saved);
            }
        }

        return saved;
    }

    private boolean saveMovie(TmdbMovieResponse movie, Map<Integer, String> genreMap) {
        if (repository.existsByExternalIdAndType(movie.id(), MediaType.MOVIE)) return false;

        List<String> genreNames = movie.genreIds() != null
                ? movie.genreIds().stream()
                        .map(genreMap::get)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toList())
                : Collections.emptyList();

        Set<Genre> genres = resolveGenres(genreNames);
        String textToEmbed = buildEmbeddingText(genreNames, movie.overview(), movie.title());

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
                    .genres(genres)
                    .embedding(embeddingService.embed(textToEmbed))
                    .build());
            return true;
        } catch (Exception e) {
            log.error("Error saving movie '{}' (externalId={}): {}", movie.title(), movie.id(), e.getMessage(), e);
            return false;
        }
    }

    private Map<Integer, String> fetchGenreMap() {
        try {
            TmdbGenreListResponse response = tmdbWebClient.get()
                    .uri("/genre/movie/list?language=en-US")
                    .retrieve()
                    .bodyToMono(TmdbGenreListResponse.class)
                    .block();

            if (response == null || response.genres() == null) return Collections.emptyMap();

            return response.genres().stream()
                    .collect(Collectors.toMap(g -> g.id(), g -> g.name()));
        } catch (Exception e) {
            log.error("Error fetching TMDB genre map: {}", e.getMessage(), e);
            return Collections.emptyMap();
        }
    }

    private Set<Genre> resolveGenres(List<String> names) {
        return names.stream()
                .map(name -> genreRepository.findByNameIgnoreCase(name)
                        .orElseGet(() -> genreRepository.saveAndFlush(Genre.builder().name(name).build())))
                .collect(Collectors.toSet());
    }

    private String buildEmbeddingText(List<String> genreNames, String overview, String title) {
        String genrePrefix = genreNames.isEmpty() ? "" : String.join(", ", genreNames) + ". ";
        String body = (overview != null && !overview.isBlank()) ? overview : title;
        return genrePrefix + body;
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
