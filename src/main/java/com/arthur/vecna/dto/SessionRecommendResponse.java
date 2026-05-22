package com.arthur.vecna.dto;

import java.util.List;

public record SessionRecommendResponse(
        List<RecommendationResponse> items,
        List<SessionRecommendResponse.MathMetadata> mathMetadata
) {
    public record MathMetadata(
            String id,
            double score,
            double distance,
            double w1,
            double w2
    ) {}
}
