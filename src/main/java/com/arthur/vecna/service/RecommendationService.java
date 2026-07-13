package com.arthur.vecna.service;

import com.arthur.vecna.dto.RecommendationResponse;
import com.arthur.vecna.dto.SessionRecommendRequest;
import com.arthur.vecna.dto.SessionRecommendResponse;
import com.arthur.vecna.dto.VectorSpaceResponse;
import com.arthur.vecna.dto.VectorSpaceResponse.VectorSpaceItem;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.repo.MediaItemRepository;
import com.arthur.vecna.repo.MediaItemRepository.SimilarityResult;
import com.arthur.vecna.util.PcaUtils;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class RecommendationService {

    // Words that carry no franchise identity
    private static final Set<String> STOP_WORDS = Set.of(
            "the", "and", "of", "in", "a", "an", "to", "is", "it",
            "for", "with", "that", "this", "from", "are", "was", "not",
            "part", "vol", "volume", "film", "movie"
    );

    private final MediaItemRepository repository;

    public RecommendationService(MediaItemRepository repository) {
        this.repository = repository;
    }

    public List<RecommendationResponse> findSimilar(UUID id, int limit, double w1, double w2) {
        if (!repository.existsById(id)) {
            throw new IllegalArgumentException("Item not found: " + id);
        }

        double[] weights = normalizeForSingleItem(w1, w2);
        List<SimilarityResult> results = repository.findSimilarWithScores(id.toString(), limit, weights[0], weights[1]);

        return buildResponseList(results);
    }

    public SessionRecommendResponse sessionRecommend(SessionRecommendRequest req) {
        if (req.itemIds() == null || req.itemIds().isEmpty()) {
            throw new IllegalArgumentException("itemIds must not be empty");
        }

        List<UUID> ids = req.itemIds().stream().map(UUID::fromString).toList();
        List<MediaItem> seeds = repository.findAllById(ids).stream()
                .filter(m -> m.getEmbedding() != null)
                .toList();

        if (seeds.isEmpty()) {
            throw new IllegalArgumentException("No items with embeddings found");
        }

        Map<String, Double> ratings = req.userRatings() != null ? req.userRatings() : Map.of();

        // Session vector: items rated 5★ pull it 4.6x harder than neutral (cubic scale)
        float[] mean = computeWeightedMean(seeds, ratings);
        String vectorStr = toVectorString(mean);

        // Franchise tokens from liked seeds drive the title signal in SQL
        String likedTitles = buildLikedTitlesTsquery(seeds, ratings);

        // Genre preference: only highly-rated items define what the user actually likes.
        // Falls back to all seeds when no explicit ratings are provided.
        List<String> genreSeedIds = seeds.stream()
                .filter(s -> ratings.getOrDefault(s.getId().toString(), 4.0) >= 3.5)
                .map(s -> s.getId().toString())
                .toList();
        if (genreSeedIds.isEmpty()) {
            genreSeedIds = seeds.stream().map(s -> s.getId().toString()).toList();
        }

        // Fixed signals: title franchise (0.15) + genre preference (0.35)
        // Remaining 0.50 split by user's w1/w2 ratio (embedding vs quality)
        double titleW    = 0.15;
        double genreW    = 0.35;
        double remaining = 1.0 - titleW - genreW;
        double total     = req.w1() + req.w2();
        double ratio     = total > 0 ? req.w1() / total : 0.7;
        double embW      = ratio * remaining;
        double qualW     = (1.0 - ratio) * remaining;

        // Determine which genres the user actually likes from highly-rated seeds.
        List<MediaItem> ratedSeeds = seeds.stream()
                .filter(s -> ratings.getOrDefault(s.getId().toString(), 4.0) >= 3.5)
                .toList();
        if (ratedSeeds.isEmpty()) ratedSeeds = seeds;

        // Count how many rated seeds contain each genre
        Map<String, Long> genreFrequency = ratedSeeds.stream()
                .flatMap(s -> s.getGenres().stream().map(g -> g.getName()))
                .collect(Collectors.groupingBy(g -> g, Collectors.counting()));

        // Required genres = ONLY the genres with the single highest frequency.
        // Example: 3 Romance films tagged [Romance, Drama] each →
        //   Romance:3, Drama:3 → both required (candidate needs Romance OR Drama)
        // Example: 3 Romance films where 2 also have Drama →
        //   Romance:3 (max), Drama:2 → only Romance required → Godfather excluded
        // This deliberately ignores co-genres that appear less often than the primary genre.
        long maxFreq = genreFrequency.values().stream().mapToLong(v -> v).max().orElse(0);

        Set<String> requiredGenres;
        if (maxFreq > 0) {
            requiredGenres = genreFrequency.entrySet().stream()
                    .filter(e -> e.getValue() == maxFreq)
                    .map(Map.Entry::getKey)
                    .collect(Collectors.toSet());
        } else {
            // Fallback: diverse taste with no clear dominant genre — accept any overlap
            requiredGenres = ratedSeeds.stream()
                    .flatMap(s -> s.getGenres().stream().map(g -> g.getName()))
                    .collect(Collectors.toSet());
        }

        Set<String> excludeIds = new HashSet<>(req.itemIds());
        // Fetch extra candidates — the genre hard-filter may discard some
        int fetchLimit = req.limit() * 3 + excludeIds.size() + 10;

        // Fetch all K-NN candidates (no limit yet — genre filter runs after)
        List<SimilarityResult> candidates = repository.findSimilarToVector(
                        vectorStr, genreSeedIds, req.filterType(),
                        embW, qualW, genreW, titleW, likedTitles, fetchLimit)
                .stream()
                .filter(r -> !excludeIds.contains(r.getId()))
                .toList();

        // Load items for all candidates so we can check genre overlap
        List<UUID> candidateIds = candidates.stream().map(r -> UUID.fromString(r.getId())).toList();
        Map<UUID, MediaItem> itemMap = repository.findAllById(candidateIds).stream()
                .collect(Collectors.toMap(MediaItem::getId, item -> item));

        // Hard genre filter: candidates must contain at least one required genre.
        // When the user has a dominant genre (≥50% of favorites), that genre is required.
        // This is intentionally strict: if you love romance, you get romance — not "close enough".
        List<SimilarityResult> filtered = candidates.stream()
                .filter(r -> {
                    MediaItem candidate = itemMap.get(UUID.fromString(r.getId()));
                    if (candidate == null) return false;
                    return candidate.getGenres().stream()
                            .anyMatch(g -> requiredGenres.contains(g.getName()));
                })
                .limit(req.limit())
                .toList();

        List<RecommendationResponse> items = new ArrayList<>();
        List<SessionRecommendResponse.MathMetadata> meta = new ArrayList<>();

        for (SimilarityResult r : filtered) {
            UUID uid  = UUID.fromString(r.getId());
            MediaItem item = itemMap.get(uid);
            if (item == null) continue;

            double similarity = r.getSimilarity();
            double distance   = 1.0 - similarity;
            double normRating = Math.min(item.getRating() != null ? item.getRating() : 5.0, 10.0) / 10.0;
            double score      = similarity * embW + normRating * qualW;

            items.add(RecommendationResponse.from(item, similarity));
            meta.add(new SessionRecommendResponse.MathMetadata(r.getId(), score, distance, req.w1(), req.w2()));
        }

        return new SessionRecommendResponse(items, meta);
    }

    public VectorSpaceResponse getVectorSpace(UUID id, int limit) {
        MediaItem seed = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Item not found: " + id));

        List<SimilarityResult> results = repository.findSimilarWithScores(id.toString(), limit, 0.49, 0.21);

        List<UUID> recIds = results.stream()
                .map(r -> UUID.fromString(r.getId()))
                .toList();

        Map<UUID, Double> similarityMap = results.stream()
                .collect(Collectors.toMap(
                        r -> UUID.fromString(r.getId()),
                        SimilarityResult::getSimilarity
                ));

        // Bypass Hibernate 7's broken @ColumnTransformer + @Convert for vector columns;
        // fetch raw embedding text directly via native SQL using Object[] to avoid proxy type issues.
        List<String> allIdStrs = new ArrayList<>();
        allIdStrs.add(id.toString());
        recIds.forEach(rid -> allIdStrs.add(rid.toString()));

        Map<UUID, float[]> embeddingMap = repository.findRawEmbeddings(allIdStrs).stream()
                .collect(Collectors.toMap(
                        row -> UUID.fromString((String) row[0]),
                        row -> parseEmbedding(row[1] == null ? null : row[1].toString())
                ));

        List<String> seedGenres = seed.getGenres().stream()
                .map(g -> g.getName()).sorted().toList();

        if (!embeddingMap.containsKey(id)) {
            VectorSpaceItem seedItem = new VectorSpaceItem(
                    seed.getId(), seed.getTitle(), seed.getType(),
                    seed.getPosterUrl(), seed.getRating(), seed.getReleaseYear(),
                    1.0, 0.0, 0.0, seedGenres
            );
            return new VectorSpaceResponse(seedItem, List.of());
        }

        List<UUID> validRecIds = recIds.stream()
                .filter(embeddingMap::containsKey)
                .toList();

        List<UUID> orderedIds = new ArrayList<>();
        orderedIds.add(id);
        orderedIds.addAll(validRecIds);

        float[][] embeddings = new float[orderedIds.size()][];
        for (int i = 0; i < orderedIds.size(); i++) {
            embeddings[i] = embeddingMap.get(orderedIds.get(i));
        }

        double[][] coords = PcaUtils.project2D(embeddings);

        Map<UUID, MediaItem> itemMap = repository.findAllById(validRecIds).stream()
                .collect(Collectors.toMap(MediaItem::getId, item -> item));

        VectorSpaceItem seedItem = new VectorSpaceItem(
                seed.getId(), seed.getTitle(), seed.getType(),
                seed.getPosterUrl(), seed.getRating(), seed.getReleaseYear(),
                1.0, coords[0][0], coords[0][1], seedGenres
        );

        List<VectorSpaceItem> items = new ArrayList<>();
        for (int i = 0; i < validRecIds.size(); i++) {
            MediaItem m = itemMap.get(validRecIds.get(i));
            if (m == null) continue;
            List<String> mGenres = m.getGenres().stream()
                    .map(g -> g.getName()).sorted().toList();
            items.add(new VectorSpaceItem(
                    m.getId(), m.getTitle(), m.getType(),
                    m.getPosterUrl(), m.getRating(), m.getReleaseYear(),
                    similarityMap.get(m.getId()),
                    coords[i + 1][0], coords[i + 1][1], mGenres
            ));
        }

        return new VectorSpaceResponse(seedItem, items);
    }

    // ─── helpers ─────────────────────────────────────────────────────────────

    /**
     * Builds a PostgreSQL tsquery (OR-joined tokens) from titles of liked seeds.
     * Used to boost franchise sequels in the session SQL query.
     * If no explicit ratings exist, all seeds are treated as liked.
     */
    private String buildLikedTitlesTsquery(List<MediaItem> seeds, Map<String, Double> userRatings) {
        double threshold = userRatings.isEmpty() ? 0.0 : 3.5;
        return seeds.stream()
                .filter(item -> userRatings.getOrDefault(item.getId().toString(), 4.0) >= threshold)
                .map(MediaItem::getTitle)
                .flatMap(title -> Arrays.stream(
                        title.toLowerCase().replaceAll("[^a-z0-9 ]", " ").split("\\s+")))
                .filter(w -> w.length() >= 4 && !STOP_WORDS.contains(w))
                .distinct()
                .collect(Collectors.joining(" | "));
    }

    private List<RecommendationResponse> buildResponseList(List<SimilarityResult> results) {
        List<UUID> orderedIds = results.stream()
                .map(r -> UUID.fromString(r.getId()))
                .toList();

        Map<UUID, Double> similarityMap = results.stream()
                .collect(Collectors.toMap(
                        r -> UUID.fromString(r.getId()),
                        SimilarityResult::getSimilarity
                ));

        Map<UUID, MediaItem> itemMap = repository.findAllById(orderedIds).stream()
                .collect(Collectors.toMap(MediaItem::getId, item -> item));

        return orderedIds.stream()
                .map(itemMap::get)
                .filter(Objects::nonNull)
                .map(item -> RecommendationResponse.from(item, similarityMap.get(item.getId())))
                .toList();
    }

    // genre=0.20, title=0.15 are fixed; remaining 0.65 split between embedding and quality
    private double[] normalizeForSingleItem(double w1, double w2) {
        double total = w1 + w2;
        double ratio = total > 0 ? w1 / total : 0.7;
        return new double[]{ ratio * 0.65, (1 - ratio) * 0.65 };
    }

    /**
     * Cubic rating scale: 5★ → 4.6x, 4★ → 2.4x, 3★ → 1.0x, 2★ → 0.3x, 1★ → 0.04x.
     * High-rated items dominate the session interest vector; low-rated items barely move it.
     * Items without an explicit rating default to 4.0 (user added them intentionally).
     */
    private float[] computeWeightedMean(List<MediaItem> items, Map<String, Double> userRatings) {
        int dim = items.get(0).getEmbedding().length;
        float[] weightedSum = new float[dim];
        double totalWeight  = 0;

        for (MediaItem item : items) {
            double rating = userRatings.getOrDefault(item.getId().toString(), 4.0);
            double weight = Math.pow(rating / 3.0, 3.0);
            float[] emb   = item.getEmbedding();
            for (int i = 0; i < dim; i++) weightedSum[i] += (float) (emb[i] * weight);
            totalWeight += weight;
        }

        float[] mean = new float[dim];
        for (int i = 0; i < dim; i++) mean[i] = (float) (weightedSum[i] / totalWeight);
        return mean;
    }

    private static float[] parseEmbedding(String raw) {
        if (raw == null) return new float[0];
        String s = raw.trim();
        if (s.startsWith("[")) s = s.substring(1, s.length() - 1);
        String[] parts = s.split(",");
        float[] result = new float[parts.length];
        for (int i = 0; i < parts.length; i++) result[i] = Float.parseFloat(parts[i].trim());
        return result;
    }

    private String toVectorString(float[] embedding) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < embedding.length; i++) {
            if (i > 0) sb.append(",");
            sb.append(embedding[i]);
        }
        sb.append("]");
        return sb.toString();
    }
}
