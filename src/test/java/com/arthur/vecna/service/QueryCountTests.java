package com.arthur.vecna.service;

import com.arthur.vecna.dto.SessionRecommendRequest;
import com.arthur.vecna.model.Genre;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import com.arthur.vecna.repo.GenreRepository;
import com.arthur.vecna.repo.MediaItemRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

// The number of queries must not grow with the number of films returned.
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@Transactional
class QueryCountTests {

    private static final int MAX_QUERIES = 7;

    @Autowired
    private MediaItemRepository repository;

    @Autowired
    private GenreRepository genres;

    @Autowired
    private RecommendationService service;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    private Statistics statistics;
    private MediaItem seed;

    @BeforeEach
    void saveFilms() {
        Genre genre = genres.saveAndFlush(Genre.builder().name("Query Count").build());
        for (int i = 0; i < 40; i++) {
            float[] vector = new float[384];
            vector[0] = 1;
            vector[i + 1] = 0.5f;
            seed = repository.saveAndFlush(MediaItem.builder().type(MediaType.MOVIE).title("Film " + i)
                    .rating(7.0).releaseYear(2000).embedding(vector).genres(Set.of(genre)).build());
        }
        entityManager.clear();
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
    }

    @Test
    void catalogPage() {
        repository.findByType(MediaType.MOVIE, PageRequest.of(0, 30));
        assertFewQueries("catalog page of 30");
    }

    @Test
    void similarFilms() {
        service.findSimilar(seed.getId(), 30, 0.7, 0.3);
        assertFewQueries("30 similar films");
    }

    @Test
    void sessionRecommendations() {
        service.sessionRecommend(new SessionRecommendRequest(
                List.of(seed.getId().toString()), Map.of(), 0.7, 0.3, 30, null));
        assertFewQueries("30 session recommendations");
    }

    @Test
    void vectorSpace() {
        service.getVectorSpace(seed.getId(), 30);
        assertFewQueries("vector space of 30");
    }

    private void assertFewQueries(String what) {
        long count = statistics.getPrepareStatementCount();
        assertTrue(count <= MAX_QUERIES, what + " took " + count + " queries");
    }
}
