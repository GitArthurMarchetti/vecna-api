package com.arthur.vecna.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record IgdbCoverResponse(
        @JsonProperty("image_id") String imageId
) {}
