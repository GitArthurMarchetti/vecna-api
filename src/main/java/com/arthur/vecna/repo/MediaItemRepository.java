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

    // Score  Combined score: 70% semantic similarity (embedding with genres) + 30% quality (rating)
    // TODO: when user interactions are implemented, replace the fixed weight of 0.3
    //      with a dynamic weight based on the user's history (e.g., a user who prefers
    //      high scores receives a higher coefficient for the rating factor).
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