package com.arthur.vecna.runner;

import com.arthur.vecna.service.TmdbService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Adds films from TMDB, skipping the ones already saved. Writes to whatever database .env points to,
 * so it only runs when asked for with INGEST_MOVIES=true. Review HiddenFilms after running it.
 */
@Configuration
@Profile("dev")
@ConditionalOnProperty(name = "INGEST_MOVIES", havingValue = "true")
public class TmdbIngestionRunner {

    private static final Logger log = LoggerFactory.getLogger(TmdbIngestionRunner.class);
    private static final int PAGES_PER_GENRE = 3;

    @Bean
    CommandLineRunner ingestTmdb(TmdbService tmdbService) {
        return args -> {
            log.info("Adding films from TMDB ({} pages per genre)...", PAGES_PER_GENRE);
            int saved = tmdbService.fetchAndSaveMoviesByGenre(PAGES_PER_GENRE);
            log.info("Done. New films saved: {}", saved);
        };
    }
}
