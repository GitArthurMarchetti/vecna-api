package com.arthur.vecna.repo;

import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface MediaItemRepository extends JpaRepository<MediaItem, UUID> {

    boolean existsByExternalIdAndType(Integer externalId, MediaType type);
    boolean existsByType(MediaType type);

    // Score combinado: 70% similaridade semântica (embedding com gêneros) + 30% qualidade (rating)
    // TODO: quando interações de usuário forem implementadas, substituir o peso 0.3 fixo
    //       por um peso dinâmico baseado no histórico do usuário (ex: usuário que prefere
    //       notas altas recebe coeficiente maior para o fator de rating).
    @Query(value = """
            SELECT m.id::text FROM media_items m
            WHERE m.id != CAST(:id AS uuid)
              AND m.embedding IS NOT NULL
            ORDER BY
              (m.embedding <=> (SELECT embedding FROM media_items WHERE id = CAST(:id AS uuid))) * 0.7
              + (1.0 - LEAST(COALESCE(m.rating, 5.0), 10.0) / 10.0) * 0.3
            LIMIT :limit
            """, nativeQuery = true)
    List<String> findSimilarIds(@Param("id") String id, @Param("limit") int limit);
}