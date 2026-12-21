package com.arthur.vecna.repo;

import com.arthur.vecna.model.Genre;
import com.arthur.vecna.model.MediaItem;
import com.arthur.vecna.model.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Rolled back after each test, so it never leaves rows behind.
@SpringBootTest
@Transactional
class FeaturedMoviesTests {

    private static final String SUMMARY = "A crew of explorers travels through a wormhole in space to save humanity.";

    @Autowired
    private MediaItemRepository repository;

    @Autowired
    private GenreRepository genres;

    @Test
    void keepsWellRatedFilmsInSuitableGenres() {
        save("Featured Space Trip", SUMMARY, 8.5, "Adventure");

        assertTrue(isFeatured("Featured Space Trip"));
    }

    @Test
    void skipsFilmsThatDoNotSuitTheHomePage() {
        save("Hidden Erotic Title", SUMMARY.replace("crew", "erotic crew"), 8.0, "Adventure");
        save("Hidden Drama", SUMMARY, 8.0, "Drama");
        save("Hidden Low Rating", SUMMARY, 6.1, "Adventure");
        save("Hidden Few Votes", SUMMARY, 10.0, "Adventure");
        save("Hidden No Summary", null, 8.0, "Adventure");

        assertFalse(featured("2026-12-20").stream().anyMatch(m -> m.getTitle().startsWith("Hidden ")));
    }

    @Test
    void blocksWholeWordsOnly() {
        save("Featured Sussex Story", SUMMARY.replace("space", "Sussex"), 8.0, "Family");

        assertTrue(isFeatured("Featured Sussex Story"));
    }

    @Test
    void keepsTheSameOrderForTheSameDay() {
        for (int i = 0; i < 8; i++) save("Featured " + i, SUMMARY, 8.0, "Family");

        assertEquals(titles("2026-12-20"), titles("2026-12-20"));
        assertFalse(titles("2026-12-20").equals(titles("2026-12-21")));
    }

    private boolean isFeatured(String title) {
        return titles("2026-12-20").contains(title);
    }

    private List<String> titles(String seed) {
        return featured(seed).stream().map(MediaItem::getTitle).toList();
    }

    private List<MediaItem> featured(String seed) {
        return repository.findFeaturedMovies(seed, 10_000);
    }

    private void save(String title, String summary, double rating, String genreName) {
        Genre genre = genres.findByNameIgnoreCase(genreName)
                .orElseGet(() -> genres.saveAndFlush(Genre.builder().name(genreName).build()));
        repository.saveAndFlush(MediaItem.builder()
                .type(MediaType.MOVIE).title(title).summary(summary).rating(rating)
                .posterUrl("https://example.com/poster.jpg").releaseYear(2014)
                .embedding(new float[384]).genres(Set.of(genre))
                .build());
    }
}
