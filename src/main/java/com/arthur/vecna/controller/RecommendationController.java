package com.arthur.vecna.controller;

import com.arthur.vecna.dto.RecommendationResponse;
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
            @RequestParam(defaultValue = "5") int limit) {
        log.info("Buscando {} recomendações para id={}", limit, id);
        try {
            List<RecommendationResponse> result = recommendationService.findSimilar(id, limit);
            log.info("Recomendações encontradas: {}", result.size());
            return ResponseEntity.ok(result);
        } catch (IllegalArgumentException e) {
            log.warn("Item não encontrado: id={}", id);
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.error("Erro ao buscar recomendações para id={}: {}", id, e.getMessage(), e);
            return ResponseEntity.internalServerError().build();
        }
    }
}
