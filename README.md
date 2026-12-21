# Vecna API

The recommendation engine behind [Vecna](https://github.com/GitArthurMarchetti/vecna-front) — a movie recommendation service built around real vector embeddings instead of a black-box algorithm.

Every recommendation is backed by a 384-dimensional embedding (`all-MiniLM-L6-v2`, generated via LangChain4j from each title's genres and synopsis), stored in PostgreSQL with the `pgvector` extension and queried with cosine-distance K-NN. The API exposes the underlying math — similarity scores, distances, and a PCA-projected 2D vector space — so the frontend can visualize exactly why a title was recommended.

## Tech stack

| Concern | Choice |
|---|---|
| Runtime | Java 17 / Spring Boot 4 |
| ORM | Spring Data JPA (Hibernate) |
| HTTP client | Spring WebFlux (`WebClient`) |
| Vector search | pgvector (`<=>` cosine distance operator) |
| Embeddings | LangChain4j `AllMiniLmL6V2EmbeddingModel` (384-dim) |
| Database | PostgreSQL (Supabase) |
| Containerization | Docker |
| Hosting | Render |
| Data source | TMDB |

## Endpoints

| Method | Path | Description |
|---|---|---|
| `GET` | `/media` | Paginated catalog, by title, rating or genre |
| `GET` | `/media/genres` | Genre names |
| `GET` | `/media/search?q=` | Title search |
| `GET` | `/media/featured` | Daily-seeded featured picks |
| `GET` | `/recommendations/{id}` | Similar items to a single seed |
| `POST` | `/recommendations/session/recommend` | Recommendations from a whole session of liked items, with `w1`/`w2` bias sliders |
| `GET` | `/recommendations/{id}/space` | PCA-reduced 2D embedding space around a seed item, for Math View |
| `GET` | `/health` | Health check |

See `AGENTS.md` for full request/response contracts and the scoring formula.

## Running locally

```bash
# Docker (recommended)
docker compose up --build

# Or without Docker (requires local PostgreSQL with pgvector)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

Runs on port `8080`. Copy `.env.example` to `.env` and fill in your own Supabase and TMDB credentials.

For a new database, create the tables with `db/schema.sql`, then start once with `INGEST_MOVIES=true` to add films from TMDB.

## Project structure

```
src/main/java/com/arthur/vecna/
  config/       — Spring beans (CORS, WebClient, EmbeddingModel)
  controller/   — REST endpoints
  dto/          — request/response shapes
  model/        — JPA entities
  repo/         — Spring Data repositories + native pgvector queries
  runner/       — dev-only startup data ingestion from TMDB
  service/      — recommendation and embedding logic
```
