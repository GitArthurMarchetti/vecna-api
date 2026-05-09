package com.arthur.vecna.runner;

import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.MediaItemRepository;
import com.arthur.vecna.service.IgdbService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("dev")
public class IgdbIngestionRunner {

    private static final Logger log = LoggerFactory.getLogger(IgdbIngestionRunner.class);

    @Bean
    CommandLineRunner ingestIgdb(IgdbService igdbService, MediaItemRepository repository) {
        return args -> {
            // Option A: always runs, but skips items that already exist in the database (by externalId + type).
            // Useful for fetching new games from IGDB at each startup, at the cost of API calls every time.
            //
            // log.info("Starting ingestion of popular games from IGDB...");
            // int saved = igdbService.fetchAndSavePopularGames(20);
            // log.info("IGDB ingestion complete! New games saved.: {}", saved);

            // Option B: runs only if there are no games in the database yet, avoiding unnecessary API calls.
            if (repository.existsByType(MediaType.GAME)) {
                log.info("Games already populated, skipping IGDB ingestion.");
                return;
            }

            try {
                log.info("Starting to consume popular games from IGDB...");
                int saved = igdbService.fetchAndSavePopularGames(20);
                log.info("IGDB ingestion complete! New games saved: {}", saved);
            } catch (Exception e) {
                log.error("Failure to ingest IGDB: {}", e.getMessage(), e);
            }
        };
    }
}
