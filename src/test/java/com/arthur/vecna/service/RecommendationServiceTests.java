package com.arthur.vecna.service;

import com.arthur.vecna.dto.RecommendationResponse;
import com.arthur.vecna.dto.SessionRecommendRequest;
import com.arthur.vecna.dto.SessionRecommendResponse;
import com.arthur.vecna.model.Genre;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.GenreRepository;
import com.arthur.vecna.repo.MediaItemRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@Transactional
class RecommendationServiceTests {

    @Autowired
    private MediaItemRepository repository;

    @Autowired
    private GenreRepository genres;

    @Autowired
    private RecommendationService service;

    @Autowired
    private EntityManager entityManager;

    private MediaItem seed;

    @BeforeEach
    void saveFilms() {
        seed = save("Seed", 7.0, 0f, "Space");
        save("Close", 7.0, 0.1f, "Space");
        save("Unrated", 0.0, 0.3f, "Space");
        save("Few Votes", 10.0, 0.3f, "Space");
        save("Good", 8.0, 0.3f, "Space");
        save("Other Genre", 8.0, 0.05f, "Cooking");
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void sessionReturnsOnlyTheLikedGenreAndNeverTheSeed() {
        assertEquals(Set.of("Close", "Unrated", "Few Votes", "Good"), new HashSet<>(titles(recommend(Map.of(), 0.5, 10))));
    }

    @Test
    void sessionFillsTheLimitDespiteFilmsOfOtherGenres() {
        assertEquals(2, recommend(Map.of(), 0.5, 2).items().size());
    }

    @Test
    void ratingsWithoutEnoughVotesRankBelowGoodOnes() {
        List<String> byQuality = titles(recommend(Map.of(), 0.0, 10));

        assertEquals("Good", byQuality.get(0));
        assertTrue(byQuality.indexOf("Few Votes") > byQuality.indexOf("Close"));
    }

    @Test
    void unusualRequestsDoNotFail() {
        assertEquals(4, recommend(Map.of(seed.getId().toString(), 0.0), 0.5, 10).items().size());
        assertEquals(1, recommend(Map.of(), 0.5, -1).items().size());
    }

    @Test
    void sessionWorksWhenTheSeedHasNoGenre() {
        seed = save("No Genre", 7.0, 0f);
        entityManager.flush();
        entityManager.clear();

        assertEquals(6, recommend(Map.of(), 0.5, 10).items().size());
    }

    @Test
    void vectorSpaceListsTheClosestFilmsFirst() {
        var space = service.getVectorSpace(seed.getId(), 2);

        assertEquals("Seed", space.seed().title());
        assertEquals(List.of("Other Genre", "Close"), space.items().stream().map(i -> i.title()).toList());
        assertTrue(space.items().get(0).similarity() > space.items().get(1).similarity());
    }

    @Test
    void catalogListsAGenreFromBestToWorst() {
        var page = repository.findBestRatedByGenre("space", PageRequest.of(0, 2));

        assertEquals(5, page.getTotalElements());
        assertEquals("Good", page.getContent().get(0).getTitle());
        assertEquals(2, page.getContent().size());
        assertEquals(6, repository.findBestRated(PageRequest.of(0, 10)).getTotalElements());
    }

    @Test
    void genresWithoutFilmsAreNotListed() {
        genres.saveAndFlush(Genre.builder().name("Arcade").build());

        assertEquals(List.of("Cooking", "Space"), repository.findGenresWithFilms());
    }

    private SessionRecommendResponse recommend(Map<String, Double> ratings, double w1, int limit) {
        return service.sessionRecommend(new SessionRecommendRequest(
                List.of(seed.getId().toString()), ratings, w1, 1 - w1, limit, null));
    }

    private List<String> titles(SessionRecommendResponse response) {
        return response.items().stream().map(RecommendationResponse::title).toList();
    }

    private MediaItem save(String title, double rating, float offset, String... genreNames) {
        Set<Genre> itemGenres = new HashSet<>();
        for (String name : genreNames) {
            itemGenres.add(genres.findByNameIgnoreCase(name)
                    .orElseGet(() -> genres.saveAndFlush(Genre.builder().name(name).build())));
        }
        float[] vector = new float[384];
        vector[0] = 1;
        vector[1] = offset;
        return repository.saveWithEmbedding(MediaItem.builder().type(MediaType.MOVIE).title(title)
                .rating(rating).releaseYear(2000).posterUrl("https://example.com/p.jpg").genres(itemGenres).build(), vector);
    }
}
