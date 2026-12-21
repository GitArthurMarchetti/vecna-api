package com.arthur.vecna.util;

/**
 * TMDB gives 0 to films without votes, and averages of 9 or more only appear on obscure films with
 * a handful of votes. Neither says anything about quality, so both count as unknown.
 * The SQL and JPQL versions must follow the same rule as {@link #quality}.
 */
public final class Ratings {

    public static final double UNKNOWN = 5.0;

    public static final String SQL = "(CASE WHEN m.rating > 0 AND m.rating < 9 THEN m.rating ELSE 5.0 END)";

    public static final String BEST_FIRST_JPQL = """
             ORDER BY CASE WHEN m.posterUrl IS NOT NULL AND m.rating > 0 AND m.rating < 9 THEN m.rating ELSE 0.0 END DESC, m.id
            """;

    private Ratings() {}

    public static double quality(Double rating) {
        return rating != null && rating > 0 && rating < 9 ? rating : UNKNOWN;
    }
}
