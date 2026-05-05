package com.arthur.vecna.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record IgdbGameResponse(
        Integer id,
        String name,
        String summary,
        IgdbCoverResponse cover,
        Double rating,
        @JsonProperty("first_release_date") Long firstReleaseDate
) {}
