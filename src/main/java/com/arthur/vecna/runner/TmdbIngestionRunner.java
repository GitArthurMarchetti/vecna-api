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
            // Opção A: roda sempre, mas pula itens que já existem no banco (por externalId + tipo).
            // Útil para buscar itens novos do TMDB a cada startup, ao custo de chamadas à API toda vez.
            //
            // log.info("Iniciando ingestão de filmes populares do TMDB (5 páginas = ~100 filmes)...");
            // int saved = tmdbService.fetchAndSavePopularMovies(5);
            // log.info("Ingestão TMDB concluída! Filmes novos salvos: {}", saved);

            // Opção B: roda apenas se ainda não houver filmes no banco, evitando chamadas desnecessárias à API.
            if (repository.existsByType(MediaType.MOVIE)) {
                log.info("Filmes já populados, pulando ingestão do TMDB.");
                return;
            }

            try {
                log.info("Iniciando ingestão de filmes populares do TMDB (5 páginas = ~100 filmes)...");
                int saved = tmdbService.fetchAndSavePopularMovies(5);
                log.info("Ingestão TMDB concluída! Filmes novos salvos: {}", saved);
            } catch (Exception e) {
                log.error("Falha na ingestão do TMDB: {}", e.getMessage(), e);
            }
        };
    }
}
