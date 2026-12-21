package com.arthur.vecna.repo;

import com.arthur.vecna.model.HiddenFilms;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface MediaItemRepository extends JpaRepository<MediaItem, UUID> {

    // Native so that hidden films count as already saved and are not ingested twice.
    @Query(value = "SELECT EXISTS (SELECT 1 FROM media_items WHERE external_id = :externalId AND type = 'MOVIE')",
            nativeQuery = true)
    boolean existsMovie(@Param("externalId") Integer externalId);

    boolean existsByType(MediaType type);

    Page<MediaItem> findByType(MediaType type, Pageable pageable);

    @Query("SELECT m FROM MediaItem m WHERE LOWER(m.title) LIKE LOWER(CONCAT('%', :query, '%')) ORDER BY m.title ASC")
    List<MediaItem> searchByTitle(@Param("query") String query, Pageable pageable);

    // Deterministic daily shuffle: seed = current date string (e.g. "2026-05-10").
    // These films fill the home page hero, so only complete, well-rated, broadly suitable ones
    // qualify. TMDB does not flag erotic films as adult, hence the genre and word filters.
    // Ratings above 9 come from obscure films with a handful of votes.
    @Query(value = """
            SELECT * FROM media_items m
            WHERE m.type = 'MOVIE'
              AND m.embedding IS NOT NULL
              AND (m.title, COALESCE(m.release_year, 0)) NOT IN """ + HiddenFilms.LIST + """
              AND m.poster_url IS NOT NULL
              AND m.release_year IS NOT NULL
              AND length(m.summary) >= 60
              AND m.rating BETWEEN 7 AND 9
              AND m.title || ' ' || m.summary !~* '\\y(erotica?|sexy?|sexual|sexually|porn|nude|naked|prostitutes?|seduces?|seductive|carnal|lust|hentai)\\y'
              AND EXISTS (
                SELECT 1 FROM item_genres ig
                JOIN genres g ON g.id = ig.genre_id
                WHERE ig.item_id = m.id
                  AND g.name IN ('Action', 'Adventure', 'Animation', 'Family', 'Fantasy', 'Science Fiction')
              )
            ORDER BY hashtext(m.id::text || cast(:seed as varchar))
            LIMIT :limit
            """, nativeQuery = true)
    List<MediaItem> findFeaturedMovies(@Param("seed") String seed, @Param("limit") int limit);

    interface SimilarityResult {
        String getId();
        Double getSimilarity();
    }

    @Query(value = """
            SELECT m.id::text, m.embedding::text
            FROM media_items m
            WHERE m.id::text IN :ids AND m.embedding IS NOT NULL
            """, nativeQuery = true)
    List<Object[]> findRawEmbeddings(@Param("ids") List<String> ids);

    // embWeight + qualWeight + 0.10 (title) + 0.20 (genre) should sum to 1.0
    @Query(value = """
            WITH seed_genre_ids AS (
                SELECT genre_id FROM item_genres WHERE item_id = CAST(:id AS uuid)
            ),
            seed_genre_count AS (
                SELECT COUNT(*)::float AS cnt FROM seed_genre_ids
            ),
            genre_overlaps AS (
                SELECT ig.item_id, COUNT(*)::float AS shared
                FROM item_genres ig
                JOIN seed_genre_ids sgi ON ig.genre_id = sgi.genre_id
                GROUP BY ig.item_id
            )
            SELECT m.id::text AS id,
                   (1.0 - (m.embedding <=> ref.embedding))::double precision AS similarity
            FROM media_items m
            CROSS JOIN (SELECT embedding, title FROM media_items WHERE id = CAST(:id AS uuid)) AS ref
            CROSS JOIN seed_genre_count
            LEFT JOIN genre_overlaps go ON go.item_id = m.id
            WHERE m.id != CAST(:id AS uuid)
              AND m.embedding IS NOT NULL
              AND (m.title, COALESCE(m.release_year, 0)) NOT IN """ + HiddenFilms.LIST + """
            ORDER BY
              (m.embedding <=> ref.embedding) * :embWeight
              + (1.0 - LEAST(COALESCE(m.rating, 5.0), 10.0) / 10.0) * :qualWeight
              + (1.0 - LEAST(ts_rank(
                    to_tsvector('simple', lower(m.title)),
                    plainto_tsquery('simple', lower(ref.title))
                  ), 1.0)) * 0.10
              + (1.0 - COALESCE(go.shared / NULLIF(seed_genre_count.cnt, 0), 0)) * 0.20
            LIMIT :limit
            """, nativeQuery = true)
    List<SimilarityResult> findSimilarWithScores(
            @Param("id") String id,
            @Param("limit") int limit,
            @Param("embWeight") double embWeight,
            @Param("qualWeight") double qualWeight);

    @Query(value = """
            WITH session_genres AS (
                -- Frequency per genre across liked/favorited items:
                -- Action appearing in 3 items scores 3×, Romance in 1 item scores 1×.
                SELECT genre_id, COUNT(*)::float AS freq
                FROM item_genres
                WHERE item_id::text IN :genreSeedIds
                GROUP BY genre_id
            ),
            session_genre_total AS (
                SELECT COALESCE(SUM(freq), 0) AS total FROM session_genres
            ),
            candidate_genre_fit AS (
                SELECT ig.item_id,
                       COALESCE(SUM(sg.freq), 0)::float AS weighted_shared
                FROM item_genres ig
                LEFT JOIN session_genres sg ON sg.genre_id = ig.genre_id
                GROUP BY ig.item_id
            )
            SELECT m.id::text AS id,
                   (1.0 - (m.embedding <=> CAST(:vector AS vector)))::double precision AS similarity
            FROM media_items m
            LEFT JOIN candidate_genre_fit cgf ON cgf.item_id = m.id
            CROSS JOIN session_genre_total
            WHERE m.embedding IS NOT NULL
              AND (:filterType IS NULL OR CAST(m.type AS varchar) = :filterType)
              AND (m.title, COALESCE(m.release_year, 0)) NOT IN """ + HiddenFilms.LIST + """
            ORDER BY
              (m.embedding <=> CAST(:vector AS vector)) * :embWeight
              + (1.0 - LEAST(COALESCE(m.rating, 5.0), 10.0) / 10.0) * :qualWeight
              + (1.0 - COALESCE(
                    cgf.weighted_shared / NULLIF(session_genre_total.total, 0),
                    0
                )) * :genreWeight
              + CASE WHEN :likedTitles = '' THEN 0.0
                     ELSE (1.0 - LEAST(ts_rank(
                               to_tsvector('simple', lower(m.title)),
                               to_tsquery('simple', :likedTitles)
                           ), 1.0))
                END * :titleWeight
            LIMIT :limit
            """, nativeQuery = true)
    List<SimilarityResult> findSimilarToVector(
            @Param("vector") String vector,
            @Param("genreSeedIds") List<String> genreSeedIds,
            @Param("filterType") String filterType,
            @Param("embWeight") double embWeight,
            @Param("qualWeight") double qualWeight,
            @Param("genreWeight") double genreWeight,
            @Param("titleWeight") double titleWeight,
            @Param("likedTitles") String likedTitles,
            @Param("limit") int limit);
}