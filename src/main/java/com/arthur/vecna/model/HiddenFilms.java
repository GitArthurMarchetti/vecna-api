package com.arthur.vecna.model;

/**
 * Erotic films kept in the database but never shown. TMDB does not flag them as adult and word
 * filters also catch films such as "La La Land", so the list was reviewed by hand.
 * Matched by title and release year (0 when unknown), which survives a new ingestion.
 */
public final class HiddenFilms {

    public static final String LIST = """
            (
                ('365 Days: This Day', 2022),
                ('9 Songs', 2004),
                ('A Flame in My Heart', 1987),
                ('A Garden Without Birds', 1992),
                ('A Serbian Film', 2010),
                ('After Porn Ends 2', 2017),
                ('All Things Fair', 1995),
                ('American Swing', 2009),
                ('Balinsasayaw', 2024),
                ('Check-In', 2026),
                ('Chinese Erotic Movies', 1997),
                ('Chinese Four Given Names People Prostitute: Li Xiangjun', 2005),
                ('Crazy Nights', 1978),
                ('Dog Lay Afternoon', 1976),
                ('Door II: Tokyo Diary', 1991),
                ('Erotic Ghost Story III', 1992),
                ('Exploits of a Young Don Juan', 1986),
                ('Fifty Shades Freed', 2018),
                ('Fifty Shades of Grey', 2015),
                ('From Straight A''s to XXX', 2017),
                ('Hot Girls Wanted', 2015),
                ('Hotel Desire', 2011),
                ('Invited Delivery Man 2', 2022),
                ('Lola''s Secret', 1984),
                ('Love Lesson', 2013),
                ('Magistrate Woman Prison Collection II', 1995),
                ('Mai-chan''s Daily Life', 2014),
                ('Melancoly Baby', 1979),
                ('Money Shot: The Pornhub Story', 2023),
                ('Mother-in-law in Love With Son-in-law 4', 2023),
                ('My First 40 Years', 1987),
                ('Nefeli', 1980),
                ('Nymphomaniac: Vol. II', 2013),
                ('Obsessed', 2014),
                ('Only Andy', 2024),
                ('Pillion', 2025),
                ('Poppea''s Hot Nights', 1969),
                ('Rita', 2024),
                ('Room in Rome', 2010),
                ('Sa Bang-ji', 1988),
                ('Spiderbabe', 2003),
                ('swingers ZwingerZ', 2022),
                ('Tayuan 2', 2026),
                ('Tell Me What You Want', 2024),
                ('Ten Count', 0),
                ('That Malicious Age', 1975),
                ('The Nurse on a Military Tour', 1977),
                ('The Trace of Your Lips', 2023),
                ('The Treacherous', 2015),
                ('Virgin', 2024),
                ('Vixen!', 1968),
                ('We', 2018),
                ('Zero Woman 2', 1995)
            )
            """;

    private HiddenFilms() {
    }
}
