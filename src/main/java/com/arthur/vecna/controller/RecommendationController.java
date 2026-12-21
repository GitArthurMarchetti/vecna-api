package com.arthur.vecna.controller;

import com.arthur.vecna.dto.RecommendationResponse;
import com.arthur.vecna.dto.SessionRecommendRequest;
import com.arthur.vecna.dto.SessionRecommendResponse;
import com.arthur.vecna.dto.VectorSpaceResponse;
import com.arthur.vecna.service.RecommendationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/recommendations")
public class RecommendationController {

    private static final Logger log = LoggerFactory.getLogger(RecommendationController.class);

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<List<RecommendationResponse>> getRecommendations(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "5") int limit,
            @RequestParam(defaultValue = "0.7") double w1,
            @RequestParam(defaultValue = "0.3") double w2) {
        log.info("Searching {} recommendations for id={} w1={} w2={}", limit, id, w1, w2);
        try {
            List<RecommendationResponse> result = recommendationService.findSimilar(id, clampLimit(limit), w1, w2);
            log.info("Recommendations found: {}", result.size());
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            log.warn("Item not found: id={}", id);
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.error("Error retrieving recommendations for id={}: {}", id, e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/session/recommend")
    public ResponseEntity<SessionRecommendResponse> sessionRecommend(
            @RequestBody SessionRecommendRequest request) {
        log.info("Session recommend: {} seeds, limit={}", request.itemIds().size(), request.limit());
        try {
            return ResponseEntity.ok(recommendationService.sessionRecommend(request));
        } catch (IllegalArgumentException e) {
            log.warn("Session recommend error: {}", e.getMessage());
            return ResponseEntity.badRequest().build();
        } catch (Exception e) {
            log.error("Error computing session recommendations: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/{id}/space")
    public ResponseEntity<VectorSpaceResponse> getVectorSpace(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "20") int limit) {
        log.info("Vector space request for id={} limit={}", id, limit);
        try {
            return ResponseEntity.ok(recommendationService.getVectorSpace(id, clampLimit(limit)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.error("Error computing vector space for id={}: {}", id, e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }

    private static int clampLimit(int limit) {
        return Math.max(1, Math.min(limit, 200));
    }
}
