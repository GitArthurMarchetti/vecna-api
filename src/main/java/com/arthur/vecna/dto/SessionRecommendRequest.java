package com.arthur.vecna.dto;

import java.util.List;
import java.util.Map;

public record SessionRecommendRequest(
        List<String> itemIds,
        Map<String, Double> userRatings,
        double w1,
        double w2,
        int limit,
        String filterType
) {}
