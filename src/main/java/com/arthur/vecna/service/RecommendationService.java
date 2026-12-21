package com.arthur.vecna.service;

import com.arthur.vecna.dto.RecommendationResponse;
import com.arthur.vecna.dto.SessionRecommendRequest;
import com.arthur.vecna.dto.SessionRecommendResponse;
import com.arthur.vecna.dto.VectorSpaceResponse;
import com.arthur.vecna.dto.VectorSpaceResponse.VectorSpaceItem;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.repo.MediaItemRepository;
import com.arthur.vecna.repo.MediaItemRepository.NeighborResult;
import com.arthur.vecna.repo.MediaItemRepository.SimilarityResult;
import com.arthur.vecna.util.PcaUtils;
import com.arthur.vecna.util.Ratings;
import com.arthur.vecna.util.VectorText;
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

    private static final double LIKED_RATING = 3.5;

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

        Set<UUID> ids = req.itemIds().stream().map(UUID::fromString).collect(Collectors.toSet());
        Map<UUID, float[]> embeddings = repository.findEmbeddings(ids).stream()
                .collect(Collectors.toMap(r -> UUID.fromString(r.getId()), r -> VectorText.parse(r.getEmbedding())));
        List<MediaItem> seeds = repository.findAllById(ids).stream()
                .filter(m -> embeddings.containsKey(m.getId()))
                .toList();

        if (seeds.isEmpty()) {
            throw new IllegalArgumentException("No items with embeddings found");
        }

        Map<String, Double> ratings = req.userRatings() != null ? req.userRatings() : Map.of();

        // Session vector: items rated 5★ pull it 4.6x harder than neutral (cubic scale)
        String vectorStr = VectorText.format(computeWeightedMean(seeds, embeddings, ratings));

        // Franchise tokens from liked seeds drive the title signal in SQL
        String likedTitles = buildLikedTitlesTsquery(seeds, ratings);

        // Genre preference: only highly-rated items define what the user actually likes.
        // Falls back to all seeds when none is rated highly.
        List<MediaItem> likedSeeds = seeds.stream()
                .filter(s -> userRating(s, ratings) >= LIKED_RATING)
                .toList();
        if (likedSeeds.isEmpty()) likedSeeds = seeds;
        List<UUID> genreSeedIds = likedSeeds.stream().map(MediaItem::getId).toList();

        // Fixed signals: title franchise (0.15) + genre preference (0.35)
        // Remaining 0.50 split by user's w1/w2 ratio (embedding vs quality)
        double titleW    = 0.15;
        double genreW    = 0.35;
        double remaining = 1.0 - titleW - genreW;
        double total     = req.w1() + req.w2();
        double ratio     = total > 0 ? req.w1() / total : 0.7;
        double embW      = ratio * remaining;
        double qualW     = (1.0 - ratio) * remaining;

        // Count how many liked seeds contain each genre
        Map<String, Long> genreFrequency = likedSeeds.stream()
                .flatMap(s -> s.getGenres().stream().map(g -> g.getName()))
                .collect(Collectors.groupingBy(g -> g, Collectors.counting()));

        // Required genres = ONLY the genres with the single highest frequency.
        // Example: 3 Romance films tagged [Romance, Drama] each →
        //   Romance:3, Drama:3 → both required (candidate needs Romance OR Drama)
        // Example: 3 Romance films where 2 also have Drama →
        //   Romance:3 (max), Drama:2 → only Romance required → Godfather excluded
        // This deliberately ignores co-genres that appear less often than the primary genre.
        long maxFreq = genreFrequency.values().stream().mapToLong(v -> v).max().orElse(0);
        Set<String> requiredGenres = genreFrequency.entrySet().stream()
                .filter(e -> e.getValue() == maxFreq)
                .map(Map.Entry::getKey)
                .collect(Collectors.toSet());

        // Filtering by genre in SQL keeps the limit exact and loads only the films that are returned.
        // An empty IN list is not valid SQL, hence the placeholder when the seeds have no genre.
        boolean anyGenre = requiredGenres.isEmpty();
        List<SimilarityResult> results = repository.findSimilarToVector(
                vectorStr, genreSeedIds, ids, anyGenre, anyGenre ? Set.of("") : requiredGenres,
                req.filterType(), embW, qualW, genreW, titleW, likedTitles, Math.max(1, Math.min(req.limit(), 200)));

        Map<UUID, MediaItem> itemMap = loadItems(results);

        List<RecommendationResponse> items = new ArrayList<>();
        List<SessionRecommendResponse.MathMetadata> meta = new ArrayList<>();

        for (SimilarityResult r : results) {
            UUID uid  = UUID.fromString(r.getId());
            MediaItem item = itemMap.get(uid);
            if (item == null) continue;

            double similarity = r.getSimilarity();
            double distance   = 1.0 - similarity;
            double normRating = Ratings.quality(item.getRating()) / 10.0;
            double score      = similarity * embW + normRating * qualW;

            items.add(RecommendationResponse.from(item, similarity));
            meta.add(new SessionRecommendResponse.MathMetadata(r.getId(), score, distance, req.w1(), req.w2()));
        }

        return new SessionRecommendResponse(items, meta);
    }

    public VectorSpaceResponse getVectorSpace(UUID id, int limit) {
        MediaItem seed = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Item not found: " + id));

        List<NeighborResult> results = repository.findSeedAndNeighbors(id, limit);
        if (results.isEmpty()) {
            return new VectorSpaceResponse(toSpaceItem(seed, 1.0, new double[2]), List.of());
        }

        float[][] embeddings = results.stream()
                .map(r -> VectorText.parse(r.getEmbedding()))
                .toArray(float[][]::new);
        double[][] coords = PcaUtils.project2D(embeddings);
        Map<UUID, MediaItem> itemMap = loadItems(results);

        List<VectorSpaceItem> items = new ArrayList<>();
        for (int i = 1; i < results.size(); i++) {
            MediaItem item = itemMap.get(UUID.fromString(results.get(i).getId()));
            if (item != null) items.add(toSpaceItem(item, results.get(i).getSimilarity(), coords[i]));
        }

        return new VectorSpaceResponse(toSpaceItem(seed, 1.0, coords[0]), items);
    }

    // ─── helpers ─────────────────────────────────────────────────────────────

    /**
     * Builds a PostgreSQL tsquery (OR-joined tokens) from titles of liked seeds.
     * Used to boost franchise sequels in the session SQL query.
     * If no explicit ratings exist, all seeds are treated as liked.
     */
    private String buildLikedTitlesTsquery(List<MediaItem> seeds, Map<String, Double> userRatings) {
        double threshold = userRatings.isEmpty() ? 0.0 : LIKED_RATING;
        return seeds.stream()
                .filter(item -> userRating(item, userRatings) >= threshold)
                .map(MediaItem::getTitle)
                .flatMap(title -> Arrays.stream(
                        title.toLowerCase().replaceAll("[^a-z0-9 ]", " ").split("\\s+")))
                .filter(w -> w.length() >= 4 && !STOP_WORDS.contains(w))
                .distinct()
                .collect(Collectors.joining(" | "));
    }

    private List<RecommendationResponse> buildResponseList(List<SimilarityResult> results) {
        Map<UUID, MediaItem> itemMap = loadItems(results);
        return results.stream()
                .filter(r -> itemMap.containsKey(UUID.fromString(r.getId())))
                .map(r -> RecommendationResponse.from(itemMap.get(UUID.fromString(r.getId())), r.getSimilarity()))
                .toList();
    }

    private Map<UUID, MediaItem> loadItems(List<? extends SimilarityResult> results) {
        List<UUID> ids = results.stream().map(r -> UUID.fromString(r.getId())).toList();
        return repository.findAllById(ids).stream()
                .collect(Collectors.toMap(MediaItem::getId, item -> item));
    }

    private static VectorSpaceItem toSpaceItem(MediaItem item, double similarity, double[] position) {
        return new VectorSpaceItem(
                item.getId(), item.getTitle(), item.getType(),
                item.getPosterUrl(), item.getRating(), item.getReleaseYear(),
                similarity, position[0], position[1],
                item.getGenres().stream().map(g -> g.getName()).sorted().toList()
        );
    }

    // Unrated favorites count as 4 stars: the user added them intentionally.
    private static double userRating(MediaItem item, Map<String, Double> userRatings) {
        Double rating = userRatings.get(item.getId().toString());
        return rating != null && rating > 0 ? rating : 4.0;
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
     */
    private float[] computeWeightedMean(List<MediaItem> items, Map<UUID, float[]> embeddings,
                                        Map<String, Double> userRatings) {
        int dim = embeddings.get(items.get(0).getId()).length;
        float[] weightedSum = new float[dim];
        double totalWeight  = 0;

        for (MediaItem item : items) {
            double weight = Math.pow(userRating(item, userRatings) / 3.0, 3.0);
            float[] emb   = embeddings.get(item.getId());
            for (int i = 0; i < dim; i++) weightedSum[i] += (float) (emb[i] * weight);
            totalWeight += weight;
        }

        float[] mean = new float[dim];
        for (int i = 0; i < dim; i++) mean[i] = (float) (weightedSum[i] / totalWeight);
        return mean;
    }
}
