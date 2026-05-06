package com.arthur.vecna.runner;

import com.arthur.vecna.repo.MediaItemRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("dev")
public class ConnectionTest {

    private static final Logger log = LoggerFactory.getLogger(ConnectionTest.class);

    @Bean
    CommandLineRunner testDatabaseConnection(MediaItemRepository repository) {
        return args -> {
            try {
                long count = repository.count();
                log.info("Conexão com Supabase estabelecida! Itens no banco: {}", count);
            } catch (Exception e) {
                log.error("Falha ao conectar no banco de dados: {}", e.getMessage(), e);
            }
        };
    }
}
