package com.arthur.vecna.dto;

import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

public record RecommendationResponse(
        UUID id,
        String title,
        MediaType type,
        String summary,
        String posterUrl,
        Double rating,
        Integer releaseYear,
        Set<String> genres,
        Double similarity
) {
    public static RecommendationResponse from(MediaItem item, Double similarity) {
        Set<String> genreNames = item.getGenres() != null
                ? item.getGenres().stream().map(g -> g.getName()).collect(Collectors.toSet())
                : Set.of();

        return new RecommendationResponse(
                item.getId(),
                item.getTitle(),
                item.getType(),
                item.getSummary(),
                item.getPosterUrl(),
                item.getRating(),
                item.getReleaseYear(),
                genreNames,
                similarity
        );
    }
}
