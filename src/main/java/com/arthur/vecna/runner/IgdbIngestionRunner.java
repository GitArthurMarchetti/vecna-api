package com.arthur.vecna.runner;

import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.MediaItemRepository;
import com.arthur.vecna.service.IgdbService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("dev")
public class IgdbIngestionRunner {

    @Bean
    CommandLineRunner ingestIgdb(IgdbService igdbService, MediaItemRepository repository) {
        return args -> {
            // Opção A: roda sempre, mas pula itens que já existem no banco (por externalId + tipo).
            // Útil para buscar jogos novos do IGDB a cada startup, ao custo de chamadas à API toda vez.
            //
            // System.out.println("🎮 Iniciando ingestão de jogos populares do IGDB...");
            // int saved = igdbService.fetchAndSavePopularGames(20);
            // System.out.println("✅ Ingestão IGDB concluída! Jogos novos salvos: " + saved);

            // Opção B: roda apenas se ainda não houver jogos no banco, evitando chamadas desnecessárias à API.
            if (repository.existsByType(MediaType.GAME)) {
                System.out.println("⏭️ Jogos já populados, pulando ingestão do IGDB.");
                return;
            }

            System.out.println("🎮 Iniciando ingestão de jogos populares do IGDB...");
            int saved = igdbService.fetchAndSavePopularGames(20);
            System.out.println("✅ Ingestão IGDB concluída! Jogos novos salvos: " + saved);
        };
    }
}
