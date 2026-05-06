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

    // Retorna só os IDs para evitar que o driver JDBC tente converter o tipo `vector` para float[]
    @Query(value = """
            SELECT m.id::text FROM media_items m
            WHERE m.id != CAST(:id AS uuid)
              AND m.embedding IS NOT NULL
            ORDER BY m.embedding <=> (
                SELECT embedding FROM media_items WHERE id = CAST(:id AS uuid)
            )
            LIMIT :limit
            """, nativeQuery = true)
    List<String> findSimilarIds(@Param("id") String id, @Param("limit") int limit);
}