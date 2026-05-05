package com.arthur.vecna.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record TwitchTokenResponse(
        @JsonProperty("access_token") String accessToken,
        @JsonProperty("expires_in") Long expiresIn,
        @JsonProperty("token_type") String tokenType
) {}
