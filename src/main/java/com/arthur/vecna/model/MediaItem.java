package com.arthur.vecna.model;

import com.arthur.vecna.converter.FloatArrayVectorConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SQLRestriction;
import org.hibernate.type.SqlTypes;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "media_items")
// Does not reach native queries: those must filter with HiddenFilms.LIST themselves.
@SQLRestriction("(title, COALESCE(release_year, 0)) NOT IN " + HiddenFilms.LIST)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MediaItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "external_id")
    private Integer externalId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MediaType type;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String summary;

    @Column(name = "poster_url")
    private String posterUrl;

    private Double rating;

    @Column(name = "release_year")
    private Integer releaseYear;

    @Convert(converter = FloatArrayVectorConverter.class)
    @ColumnTransformer(read = "embedding::text", write = "CAST(? AS vector)")
    @Column(columnDefinition = "vector(384)")
    private float[] embedding;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
            name = "item_genres",
            joinColumns = @JoinColumn(name = "item_id"),
            inverseJoinColumns = @JoinColumn(name = "genre_id")
    )
    private Set<Genre> genres = new HashSet<>();

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    private String metadata;


}
