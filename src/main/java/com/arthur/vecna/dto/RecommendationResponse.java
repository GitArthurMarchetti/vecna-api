package com.arthur.vecna.dto;

import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;

import java.util.UUID;

public record RecommendationResponse(
        UUID id,
        String title,
        MediaType type,
        String summary,
        String posterUrl,
        Double rating,
        Integer releaseYear
) {
    public static RecommendationResponse from(MediaItem item) {
        return new RecommendationResponse(
                item.getId(),
                item.getTitle(),
                item.getType(),
                item.getSummary(),
                item.getPosterUrl(),
                item.getRating(),
                item.getReleaseYear()
        );
    }
}
