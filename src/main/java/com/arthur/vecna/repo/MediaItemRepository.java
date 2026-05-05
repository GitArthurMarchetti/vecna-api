package com.arthur.vecna.repo;

import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface MediaItemRepository extends JpaRepository<MediaItem, UUID> {
    boolean existsByExternalIdAndType(Integer externalId, MediaType type);
    boolean existsByType(MediaType type);
}