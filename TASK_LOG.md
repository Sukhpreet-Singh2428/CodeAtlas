# CodeAtlas — Task & Approval Log (TASK_LOG.md)

| Chunk | Title | Status | Approval | Local Commit | Notes |
|---|---|---|---|---|---|
| 0 | Repository Audit & Complete Engineering Plan | Completed | Approved | — | Repo kept clean during Chunk 0; 7 planning docs copied into repo in Chunk 1 |
| 1 | Project Foundation & Repository Structure | Completed | Approved | `10cb55f` (pushed) | Planning docs, `.gitignore`, `.env.example`, `DESIGN.md`, Maven multi-module + wrapper, `parser-service`, `frontend` + Stitch tokens, `/api/v1/health` & `/actuator/health` |
| 2 | Java Graph Core (`analysis-core`) | Completed | Approved | `205a8a0` (pushed) | Pure Java dual adjacency lists, iterative BFS, DFS, 3-color cycle detection, iterative Tarjan SCC, Kahn topo sort, reverse-graph BFS impact analyzer + JUnit 5 suite (18 tests incl. 5k-node stress) |
| 3 | JS/TS Parser Component (`parser-service`) | Completed | Approved | `b6154e7` (pushed) | `@babel/parser` batch `stdin`/`stdout` CLI (schema v1.0), 8 extensions, ES/CJS/dynamic/type-only/re-export extraction, exports, error recovery + `node:test` suite (7 tests) |
| 4 | Java Dependency Resolver & Graph Integration | Completed | Approved | `2a81349` (pushed) | `TsConfigPaths`, `DependencyResolver`, `GraphBuilder` (pure Java), `ParserClient`/`SubprocessParserClient`, `commerce-platform-mini` fixture + full end-to-end integration test (25 backend tests passing) |
| 5 | Database & Persistence Layer | Completed (awaiting live DB run) | Approved | `52b1c3d` (pushed) | PostgreSQL 18 + Flyway `V1__initial_schema.sql`, 8 JPA entities + enums + 8 repositories, `SnapshotPersistenceService` (atomic snapshot + `REQUIRES_NEW` progress), schema SQL test + gated live PG integration test |
| 6 | Secure Project Upload & Analysis Pipeline | Completed | Approved | `3685061` (pushed) | `commons-compress` `SafeZipExtractor` (ZIP Slip/symlink/ZIP-bomb), `SourceFileDiscovery` (ignores/globs/SHA-256/unwrap), `TempWorkspaceManager`, bounded executor, 8-stage `AnalysisPipelineService`, `SampleProjectService` + 9 new tests (34/34 passing) |
| 7 | Backend Analysis APIs | Completed | Approved | pending | Springdoc OpenAPI, CORS, `@RestControllerAdvice`, DTOs, `Workspace`/`Project`/`Analysis`/`File`/`Graph` controllers & services, `-parameters` fix + MockMvc/query tests (41/41 passing) |
| 8 | Frontend Foundation & Workspace | Not started | Pending | — | Stitch tokens, shell, routes, Welcome/Dashboard/Create/Overview/Progress/Settings |
| 9 | Dependency Graph Explorer & File Explorer | Not started | Pending | — | React Flow explorer + File Explorer on real API data |
| 10 | Impact Analysis & Cycle Explorer | Not started | Pending | — | Impact UI, Tarjan SCC cards, topo order, Analysis History |
| 11 | Integration, Hardening & Final Quality | Not started | Pending | — | Playwright E2E, security/a11y/responsive checks, benchmark |
| 12 | Documentation, Local Deployment & Final Review | Not started | Pending | — | Final README, `docker-compose.yml`, clean-setup verification, interview guide |

## Open Questions Before Chunk 1 / Chunk 5
1. Confirm copying the 7 planning docs from session artifacts into `d:\CodeAtlas` (`PROJECT_PLAN.md`, `DECISIONS.md`, `TASK_LOG.md`, `docs/*.md`) at the start of Chunk 1.
2. Confirm PostgreSQL 18 local service availability & dev database credentials before Chunk 5 (not blocking Chunks 1–4).
3. Note `JAVA_HOME` is unset and `C:\tools\apache-maven-3.9.6` returned Access Denied in the sandbox; confirm whether we should generate Maven Wrapper (`mvnw`/`mvnw.cmd`) using a network-enabled Maven download or IntelliJ's bundled Maven in Chunk 1.
