package com.arthur.vecna.dto;

import com.arthur.vecna.model.MediaType;

import java.util.List;
import java.util.UUID;

public record VectorSpaceResponse(
        VectorSpaceItem seed,
        List<VectorSpaceItem> items
) {
    public record VectorSpaceItem(
            UUID id,
            String title,
            MediaType type,
            String posterUrl,
            Double rating,
            Integer releaseYear,
            Double similarity,
            double projX,
            double projY,
            List<String> genres
    ) {}
}
