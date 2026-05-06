package com.arthur.vecna.service;

import com.arthur.vecna.dto.RecommendationResponse;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.repo.MediaItemRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RecommendationService {

    private final MediaItemRepository repository;

    public RecommendationService(MediaItemRepository repository) {
        this.repository = repository;
    }

    public List<RecommendationResponse> findSimilar(UUID id, int limit) {
        if (!repository.existsById(id)) {
            throw new IllegalArgumentException("Item não encontrado: " + id);
        }

        // 1. Native query retorna apenas os IDs ordenados por similaridade de cosseno
        List<UUID> orderedIds = repository.findSimilarIds(id.toString(), limit)
                .stream()
                .map(UUID::fromString)
                .toList();

        // 2. Busca os itens completos via JPA (sem tocar na coluna vector)
        Map<UUID, MediaItem> itemMap = repository.findAllById(orderedIds)
                .stream()
                .collect(Collectors.toMap(MediaItem::getId, item -> item));

        // 3. Reconstrói na ordem correta de similaridade
        return orderedIds.stream()
                .map(itemMap::get)
                .filter(item -> item != null)
                .map(RecommendationResponse::from)
                .toList();
    }
}
