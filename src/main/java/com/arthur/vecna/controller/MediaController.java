package com.arthur.vecna.controller;

import com.arthur.vecna.dto.RecommendationResponse;
import com.arthur.vecna.model.Genre;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.GenreRepository;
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
    private final GenreRepository genreRepository;

    @GetMapping
    public Page<RecommendationResponse> list(
            @RequestParam(required = false) MediaType type,
            @RequestParam(required = false) String genre,
            @RequestParam(defaultValue = "title") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.max(1, Math.min(size, 100)));
        PageRequest byTitle = pageable.withSort(Sort.by("title").ascending());

        Page<MediaItem> items;
        if (StringUtils.hasText(genre)) items = repository.findBestRatedByGenre(genre.trim(), pageable);
        else if (sort.equals("rating")) items = repository.findBestRated(pageable);
        else if (type != null) items = repository.findByType(type, byTitle);
        else items = repository.findAll(byTitle);
        return items.map(item -> RecommendationResponse.from(item, null));
    }

    @GetMapping("/genres")
    public List<String> genres() {
        return genreRepository.findAll(Sort.by("name")).stream().map(Genre::getName).toList();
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
    public List<RecommendationResponse> featured() {
        String seed = LocalDate.now().toString();
        return repository.findFeaturedMovies(seed, 5)
                .stream()
                .map(item -> RecommendationResponse.from(item, null))
                .toList();
    }
}
