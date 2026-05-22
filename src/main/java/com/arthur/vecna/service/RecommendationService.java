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

    private final MediaItemRepository repository;

    public RecommendationService(MediaItemRepository repository) {
        this.repository = repository;
    }

    public List<RecommendationResponse> findSimilar(UUID id, int limit, double w1, double w2) {
        if (!repository.existsById(id)) {
            throw new IllegalArgumentException("Item não encontrado: " + id);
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
        float[] mean = computeWeightedMean(seeds, ratings);
        String vectorStr = toVectorString(mean);

        // genre = 0.30 fixed; remaining 0.70 split by user's w1/w2 ratio
        double genreW = 0.30;
        double total  = req.w1() + req.w2();
        double ratio  = total > 0 ? req.w1() / total : 0.7;
        double embW   = ratio * (1.0 - genreW);
        double qualW  = (1.0 - ratio) * (1.0 - genreW);

        Set<String> excludeIds = new HashSet<>(req.itemIds());
        int fetchLimit = req.limit() + excludeIds.size() + 5;

        List<SimilarityResult> filtered = repository.findSimilarToVector(
                        vectorStr, req.itemIds(), req.filterType(), embW, qualW, genreW, fetchLimit)
                .stream()
                .filter(r -> !excludeIds.contains(r.getId()))
                .limit(req.limit())
                .toList();

        List<UUID> orderedIds = filtered.stream().map(r -> UUID.fromString(r.getId())).toList();
        Map<UUID, MediaItem> itemMap = repository.findAllById(orderedIds).stream()
                .collect(Collectors.toMap(MediaItem::getId, item -> item));

        List<RecommendationResponse> items = new ArrayList<>();
        List<SessionRecommendResponse.MathMetadata> meta = new ArrayList<>();

        for (SimilarityResult r : filtered) {
            UUID uid  = UUID.fromString(r.getId());
            MediaItem item = itemMap.get(uid);
            if (item == null) continue;

            double similarity  = r.getSimilarity();
            double distance    = 1.0 - similarity;
            double normRating  = Math.min(item.getRating() != null ? item.getRating() : 5.0, 10.0) / 10.0;
            double score       = similarity * embW + normRating * qualW;

            items.add(RecommendationResponse.from(item, similarity));
            meta.add(new SessionRecommendResponse.MathMetadata(r.getId(), score, distance, req.w1(), req.w2()));
        }

        return new SessionRecommendResponse(items, meta);
    }

    public VectorSpaceResponse getVectorSpace(UUID id, int limit) {
        MediaItem seed = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Item não encontrado: " + id));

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

        if (!embeddingMap.containsKey(id)) {
            VectorSpaceItem seedItem = new VectorSpaceItem(
                    seed.getId(), seed.getTitle(), seed.getType(),
                    seed.getPosterUrl(), seed.getRating(), seed.getReleaseYear(),
                    1.0, 0.0, 0.0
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
                1.0, coords[0][0], coords[0][1]
        );

        List<VectorSpaceItem> items = new ArrayList<>();
        for (int i = 0; i < validRecIds.size(); i++) {
            MediaItem m = itemMap.get(validRecIds.get(i));
            if (m == null) continue;
            items.add(new VectorSpaceItem(
                    m.getId(), m.getTitle(), m.getType(),
                    m.getPosterUrl(), m.getRating(), m.getReleaseYear(),
                    similarityMap.get(m.getId()),
                    coords[i + 1][0], coords[i + 1][1]
            ));
        }

        return new VectorSpaceResponse(seedItem, items);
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

    // ─── helpers ─────────────────────────────────────────────────────────────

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

    // genre=0.20, title=0.10 are fixed; remaining 0.70 is split between embedding and quality
    private double[] normalizeForSingleItem(double w1, double w2) {
        double total = w1 + w2;
        double ratio = total > 0 ? w1 / total : 0.7;
        return new double[]{ ratio * 0.70, (1 - ratio) * 0.70 };
    }

    private float[] computeWeightedMean(List<MediaItem> items, Map<String, Double> userRatings) {
        int dim = items.get(0).getEmbedding().length;
        float[] weightedSum = new float[dim];
        double totalWeight  = 0;

        for (MediaItem item : items) {
            double rating = userRatings.getOrDefault(item.getId().toString(), 3.0);
            double weight = rating / 3.0;
            float[] emb   = item.getEmbedding();
            for (int i = 0; i < dim; i++) weightedSum[i] += (float) (emb[i] * weight);
            totalWeight += weight;
        }

        float[] mean = new float[dim];
        for (int i = 0; i < dim; i++) mean[i] = (float) (weightedSum[i] / totalWeight);
        return mean;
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
