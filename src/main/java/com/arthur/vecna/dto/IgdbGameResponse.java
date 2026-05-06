package com.arthur.vecna.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record IgdbGameResponse(
        Integer id,
        String name,
        String summary,
        IgdbCoverResponse cover,
        Double rating,
        @JsonProperty("first_release_date") Long firstReleaseDate,
        List<IgdbGenreResponse> genres
) {}
