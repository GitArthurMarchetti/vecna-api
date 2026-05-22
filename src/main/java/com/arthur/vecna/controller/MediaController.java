package com.arthur.vecna.controller;

import com.arthur.vecna.dto.RecommendationResponse;
import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.repo.MediaItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/media")
@RequiredArgsConstructor
public class MediaController {

    private final MediaItemRepository repository;

    @GetMapping
    public Page<RecommendationResponse> list(
            @RequestParam(required = false) MediaType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        PageRequest pageable = PageRequest.of(page, Math.min(size, 100), Sort.by("title").ascending());
        if (type != null) {
            return repository.findByType(type, pageable).map(item -> RecommendationResponse.from(item, null));
        }
        return repository.findAll(pageable).map(item -> RecommendationResponse.from(item, null));
    }

    @GetMapping("/search")
    public List<RecommendationResponse> search(@RequestParam String q) {
        if (!StringUtils.hasText(q) || q.trim().length() < 2) return List.of();
        PageRequest pageable = PageRequest.of(0, 20);
        return repository.searchByTitle(q.trim(), pageable)
                .stream()
                .map(item -> RecommendationResponse.from(item, null))
                .toList();
    }

    @GetMapping("/featured")
    public List<RecommendationResponse> featured(@RequestParam(required = false) MediaType type) {
        String seed = LocalDate.now().toString();
        List<MediaItem> items = (type != null)
                ? repository.findFeaturedByType(seed, type.name(), 5)
                : repository.findFeaturedMovies(seed, 5);
        return items.stream().map(item -> RecommendationResponse.from(item, null)).toList();
    }
}
