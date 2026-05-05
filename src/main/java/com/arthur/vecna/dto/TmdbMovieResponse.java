package com.arthur.vecna.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record TmdbMovieResponse(
        Integer id,
        String title,
        String overview,
        @JsonProperty("poster_path") String posterPath,
        @JsonProperty("vote_average") Double voteAverage,
        @JsonProperty("release_date") String releaseDate
) {}
