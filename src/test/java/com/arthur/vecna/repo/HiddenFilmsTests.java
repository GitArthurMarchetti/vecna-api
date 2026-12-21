package com.arthur.vecna.repo;

import com.arthur.vecna.dto.SessionRecommendRequest;
import com.arthur.vecna.model.Genre;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.service.RecommendationService;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class HiddenFilmsTests {

    @Autowired
    private MediaItemRepository repository;

    @Autowired
    private GenreRepository genres;

    @Autowired
    private RecommendationService service;

    @Autowired
    private EntityManager entityManager;

    private Genre genre;
    private MediaItem seed;
    private MediaItem hidden;

    @BeforeEach
    void saveFilms() {
        genre = genres.findByNameIgnoreCase("Romance")
                .orElseGet(() -> genres.saveAndFlush(Genre.builder().name("Romance").build()));
        seed = save(1, "Seed Film", 2014);
        hidden = save(2, "Hotel Desire", 2011);
        save(3, "From Straight A's to XXX", 2017);
        save(4, "Ten Count", null);
        save(5, "Hotel Desire", 1999);
        save(6, "Undated Film", null);
        entityManager.clear();
    }

    @Test
    void hidesFilmsFromCatalogAndSearch() {
        List<MediaItem> films = repository.findByType(MediaType.MOVIE, PageRequest.of(0, 100)).getContent();

        assertEquals(Set.of("Seed Film 2014", "Hotel Desire 1999", "Undated Film null"), names(films));
        assertEquals(Set.of("Hotel Desire 1999"), names(repository.searchByTitle("hotel", PageRequest.of(0, 20))));
    }

    @Test
    void hidesFilmsWhenLoadedById() {
        assertTrue(repository.findById(hidden.getId()).isEmpty());
        assertFalse(repository.existsById(hidden.getId()));
        assertThrows(IllegalArgumentException.class, () -> service.findSimilar(hidden.getId(), 5, 0.7, 0.3));
    }

    @Test
    void recommendationsSkipHiddenFilmsAndStillFillTheLimit() {
        assertEquals(2, service.findSimilar(seed.getId(), 2, 0.7, 0.3).size());
        assertEquals(2, service.getVectorSpace(seed.getId(), 2).items().size());
        assertEquals(2, repository.findSimilarToVector(Arrays.toString(vector(1)), List.of(seed.getId().toString()),
                null, 0.35, 0.15, 0.35, 0.15, "", 100).stream().filter(r -> !r.getId().equals(seed.getId().toString())).count());

        var session = service.sessionRecommend(new SessionRecommendRequest(
                List.of(seed.getId().toString()), Map.of(), 0.7, 0.3, 10, null));
        assertEquals(2, session.items().size());
    }

    @Test
    void ingestionStillSeesHiddenFilms() {
        assertTrue(repository.existsMovie(2));
        assertFalse(repository.existsMovie(99));
    }

    private Set<String> names(List<MediaItem> films) {
        return films.stream().map(f -> f.getTitle() + " " + f.getReleaseYear())
                .collect(java.util.stream.Collectors.toSet());
    }

    private MediaItem save(int externalId, String title, Integer year) {
        return repository.saveAndFlush(MediaItem.builder()
                .type(MediaType.MOVIE).externalId(externalId).title(title).releaseYear(year).rating(7.0)
                .embedding(vector(externalId)).genres(Set.of(genre))
                .build());
    }

    private float[] vector(int i) {
        float[] v = new float[384];
        v[0] = 1;
        v[i] = 0.5f;
        return v;
    }
}
