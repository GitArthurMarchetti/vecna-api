package com.arthur.vecna.runner;

import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.MediaItemRepository;
import com.arthur.vecna.service.TmdbService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("dev")
public class TmdbIngestionRunner {

    private static final Logger log = LoggerFactory.getLogger(TmdbIngestionRunner.class);

    @Bean
    CommandLineRunner ingestTmdb(TmdbService tmdbService, MediaItemRepository repository) {
        return args -> {
            // Option A: always runs, but skips items that already exist in the database (by externalId + type).
            // Useful for fetching new items from TMDB at each startup, at the cost of API calls every time.
            //
            // log.info("Starting ingestion of popular movies from TMDB (5 pages = ~100 movies)...");
            // int saved = tmdbService.fetchAndSavePopularMovies(5);
            // log.info("TMDB ingestion complete! New movies saved: {}", saved);

            // Option B: runs only if there are no movies in the database yet, avoiding unnecessary API calls.
            if (repository.existsByType(MediaType.MOVIE)) {
                log.info("Films already populated, skipping TMDB ingestion.");
                return;
            }

            try {
                log.info("Starting to ingest popular movies from TMDB (5 pages = ~100 movies)...");
                int saved = tmdbService.fetchAndSavePopularMovies(5);
                log.info("TMDB ingestion complete! New movies saved: {}", saved);
            } catch (Exception e) {
                log.error("Failure to ingest TMDB: {}", e.getMessage(), e);
            }
        };
    }
}
