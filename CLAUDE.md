@AGENTS.md

---

# Claude Code Instructions — Backend

## Commands

```bash
# Run locally (Docker — recommended)
docker compose up --build          # first run / after code changes
docker compose up                  # subsequent runs (no code change)
docker compose down                # stop

# Run without Docker (requires local PostgreSQL with pgvector)
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev

# Build jar
./mvnw package -DskipTests

# Run tests
./mvnw test
```

The service runs on **port 8080**. The frontend expects `http://localhost:8080`.

After any Java change, rebuild the Docker image (`docker compose up --build`). The dev profile activates ingestion runners and verbose SQL logging.

## File Structure

```
src/main/java/com/arthur/vecna/
  config/       — Spring beans (CORS, WebClient, EmbeddingModel)
  controller/   — REST endpoints (@RestController)
  converter/    — JPA type converters (float[] ↔ vector string)
  dto/          — Request/response shapes (no JPA annotations)
  model/        — JPA entities (@Entity)
  repo/         — Spring Data repositories + native SQL queries
  runner/       — @Profile("dev") startup data ingestion
  service/      — Business logic (no HTTP concerns)
src/main/resources/
  application.properties      — production config (env vars)
  application-dev.properties  — dev overrides (show SQL, ddl-auto=update)
```

## Conventions

- **DTOs live in `dto/`** — never expose `@Entity` classes directly from controllers. Map entities → `RecommendationResponse` (or a new DTO) in the service layer.
- **Native SQL for all vector operations** — use `@Query(nativeQuery = true)` in the repository. Spring JPA cannot generate pgvector queries.
- **No business logic in controllers** — controllers only validate input, delegate to a service, and map the result to HTTP.
- **`@Profile("dev")` for ingestion runners** — never run ingestion on production startup.
- **Lombok** is available — use `@Data`, `@Builder`, `@RequiredArgsConstructor` to reduce boilerplate.
- **No auth, no sessions server-side** — session state is the frontend's responsibility. The backend is fully stateless.

## Adding a New Endpoint — Checklist

1. Add DTO(s) to `dto/` if the request or response shape is new.
2. Add repository query to `MediaItemRepository` if a new DB query is needed (always `nativeQuery = true` for anything involving `embedding`).
3. Add service method to the appropriate service class.
4. Add controller method — annotate with `@GetMapping` / `@PostMapping`, return `ResponseEntity<T>`.
5. Rebuild Docker: `docker compose up --build`.
6. Update `AGENTS.md` endpoint table if the contract changes.

## Next Endpoint to Build

`POST /session/recommend` — see the **"What Is NOT Built Yet"** section in `AGENTS.md` for the full contract, algorithm, and required pieces.

## TypeScript ↔ Java Type Mapping

| Java | TypeScript (frontend `api.ts`) |
|---|---|
| `UUID` | `string` |
| `Double` / `double` | `number \| null` |
| `String` | `string \| null` |
| `MediaType` enum | `"MOVIE" \| "GAME"` |
| `List<T>` | `T[]` |
| `Page<T>` | `{ content: T[], totalElements: number, totalPages: number, number: number }` |

## pgvector Quick Reference

```sql
-- Cosine distance (lower = more similar, range 0–2)
embedding <=> other_embedding

-- Cast a float array literal as vector
CAST('[0.1, 0.2, ...]' AS vector)

-- Read vector as text (for JPA converter)
embedding::text

-- K-NN with a stored vector as reference
SELECT * FROM media_items
ORDER BY embedding <=> (SELECT embedding FROM media_items WHERE id = :id)
LIMIT :limit;

-- K-NN with an inline literal vector (needed for session average)
SELECT * FROM media_items
ORDER BY embedding <=> CAST(:avgVector AS vector)
LIMIT :limit;
```

## CORS

Already configured in `CorsConfig.java`:
- `http://localhost:3000` (frontend dev)
- `https://*.vercel.app` (frontend prod)

Methods allowed: GET, POST. Add PUT/DELETE only if needed.
