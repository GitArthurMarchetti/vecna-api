package com.arthur.vecna.runner;

import com.arthur.vecna.repo.MediaItemRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("dev")
public class ConnectionTest {

    @Bean
    CommandLineRunner testDatabaseConnection(MediaItemRepository repository) {
        return args -> {
            try {
                long count = repository.count();
                System.out.println("✅ Conexão com Supabase estabelecida!");
                System.out.println("📊 Itens encontrados no banco: " + count);
            } catch (Exception e) {
                System.err.println("❌ Erro ao conectar no banco: " + e.getMessage());
            }
        };
    }
}